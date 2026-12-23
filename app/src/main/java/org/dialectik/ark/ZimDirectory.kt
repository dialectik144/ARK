package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

enum class ZimEntryKind(val label:String) {
    CONTENT("Content"), REDIRECT("Redirect"), LINK_TARGET("Link"), DELETED("Deleted")
}

data class ZimEntry(
    val index:Long,
    val kind:ZimEntryKind,
    val namespace:Char,
    val mimeType:Int,
    val path:String,
    val title:String,
    val cluster:Long? = null,
    val blob:Long? = null,
    val redirectIndex:Long? = null
)

/**
 * Reads bounded directory records. It never reads article payloads or decodes
 * clusters; that is a separate layer.
 */
object ZimDirectory {
    private const val POINTER_BYTES=8L
    private const val REDIRECT_MIME=0xffff
    private const val LINK_TARGET_MIME=0xfffe
    private const val DELETED_MIME=0xfffd
    private const val MAX_RECORD_BYTES=8192

    fun preview(source:RandomAccessSource, header:ZimHeader, limit:Int):List<ZimEntry> =
        (0 until min(header.entries,limit.toLong())).map { readEntry(source,header,it) }

    fun readEntry(source:RandomAccessSource, header:ZimHeader, index:Long):ZimEntry {
        require(index in 0 until header.entries) { "Entry index is outside this archive." }
        val pointerPosition=checkedAdd(header.urlPointerPosition,checkedMultiply(index,POINTER_BYTES))
        val pointerBytes=ByteArray(POINTER_BYTES.toInt())
        require(source.read(pointerPosition,pointerBytes)==POINTER_BYTES.toInt()) { "Could not read archive index." }
        val recordPosition=ByteBuffer.wrap(pointerBytes).order(ByteOrder.LITTLE_ENDIAN).long
        require(recordPosition>=0) { "Archive entry offset is unsupported." }
        val record=ByteArray(MAX_RECORD_BYTES)
        val read=source.read(recordPosition,record)
        require(read>0) { "Could not read archive entry." }
        return parse(record.copyOf(read),index)
    }


    /** Namespaces holding reader-visible articles: `C` in current archives, `A` in legacy ones. */
    private val CONTENT_NAMESPACES=charArrayOf('C','A')
    private const val TITLE_LISTING_PATH="listing/titleOrdered/v1"

    /** Fixed small cap for related-title results; callers may request fewer, never more. */
    const val MAX_RELATED_TITLE_RESULTS=5

    /** Bounds raw title-index entries scanned per query variant when resolving a prefix range. */
    private const val MAX_RELATED_TITLE_SCAN=64

    fun findExact(
        source:RandomAccessSource,
        header:ZimHeader,
        query:String,
        progress:((Long,Long)->Unit)?=null
    ):ZimEntry? {
        val needle=query.trim()
        if(needle.isEmpty()) return null
        val variants=listOf(needle,needle.replace(' ','_'),needle.replaceFirstChar { it.titlecase() },needle.lowercase(),needle.lowercase().replace(' ','_'))
            .distinct()
        for(variant in variants) findByPath(source,header,variant)?.let { return it }
        val titleVariants=listOf(needle,needle.replaceFirstChar { it.titlecase() },needle.lowercase()).distinct()
        if(header.hasLegacyTitleTable) {
            for(variant in titleVariants) findByTitle(source,header,variant)?.let { return it }
        } else {
            // Resolve and decompress the title listing once per query instead of once per variant.
            val order=modernTitleOrder(source,header,progress) ?: return null
            for(variant in titleVariants) findInTitleOrder(order,variant)?.let { return it }
        }
        return null
    }

    /**
     * Related titles are strict title-prefix hits in the archive's own title
     * order (legacy title pointer table, or `X/listing/titleOrdered/v1` in
     * current archives). This is a bounded prefix range, not fuzzy or
     * semantic retrieval: titles that merely contain the query do not qualify,
     * and an exactly titled entry belongs to the exact result, not here.
     *
     * Hits are resolved through redirects to content entries in a content
     * namespace, de-duplicated by resolved entry, capped at
     * [MAX_RELATED_TITLE_RESULTS], and ordered by resolved title then path in
     * UTF-8 byte order. Redirects that cannot resolve and non-content entries
     * are skipped. A malformed title index throws, so callers can keep an
     * unavailable related-title lookup distinct from a genuine no-match; an
     * absent modern title listing throws a related-index error (exact path
     * lookup is unaffected).
     */
    fun findRelatedByTitle(
        source:RandomAccessSource,
        header:ZimHeader,
        query:String,
        limit:Int=MAX_RELATED_TITLE_RESULTS,
        progress:((Long,Long)->Unit)?=null
    ):List<ZimEntry> {
        val needle=query.trim()
        if(needle.isEmpty() || limit<=0 || header.entries<=0) return emptyList()
        val effectiveLimit=min(limit,MAX_RELATED_TITLE_RESULTS)
        val order=if(header.hasLegacyTitleTable) legacyTitleOrder(source,header)
            else modernTitleOrder(source,header,progress)
                ?: throw IllegalStateException("Modern archive is missing the title index required for related-title search.")
        val variants=listOf(needle,needle.replaceFirstChar { it.titlecase() },needle.lowercase()).distinct()
        val resolvedByIndex=LinkedHashMap<Long,ZimEntry>()
        val seenRawIndexes=mutableSetOf<Long>()
        for(variant in variants) {
            if(resolvedByIndex.size>=effectiveLimit) break
            var position=titleLowerBound(order,variant)
            var scanned=0
            var contributed=0
            while(position<order.count && contributed<effectiveLimit && scanned<MAX_RELATED_TITLE_SCAN) {
                val raw=order.entryAt(position)
                position++; scanned++
                if(!hasUtf8Prefix(raw.title,variant)) break
                if(raw.title==variant) continue
                if(!seenRawIndexes.add(raw.index)) continue
                val resolved=try { resolveRedirect(source,header,raw) } catch(_:Exception) { continue }
                if(resolved.kind!=ZimEntryKind.CONTENT || resolved.namespace !in CONTENT_NAMESPACES) continue
                if(resolvedByIndex.putIfAbsent(resolved.index,resolved)==null) contributed++
            }
        }
        return resolvedByIndex.values.sortedWith(Comparator<ZimEntry> { a,b ->
            val byTitle=compareUtf8(a.title,b.title)
            if(byTitle!=0) byTitle else {
                val byPath=compareUtf8(a.path,b.path)
                if(byPath!=0) byPath else a.index.compareTo(b.index)
            }
        }).take(effectiveLimit)
    }

    fun findByPath(source:RandomAccessSource,header:ZimHeader,path:String):ZimEntry? {
        for(namespace in CONTENT_NAMESPACES) findByPath(source,header,namespace,path)?.let { return it }
        return null
    }

    /** Binary search ordered by namespace then UTF-8 path bytes, as the ZIM directory is stored. */
    fun findByPath(source:RandomAccessSource,header:ZimHeader,namespace:Char,path:String):ZimEntry? {
        var low=0L; var high=header.entries-1
        while(low<=high) {
            val mid=low+(high-low)/2
            val entry=readEntry(source,header,mid)
            val comparison=if(entry.namespace!=namespace) entry.namespace.compareTo(namespace) else compareUtf8(entry.path,path)
            when {
                comparison<0 -> low=mid+1
                comparison>0 -> high=mid-1
                else -> return entry
            }
        }
        return null
    }

    /** Finds content entries whose stored path starts with the given exact-case prefix; spaces become underscores. */
    fun findPathPrefix(source:RandomAccessSource,header:ZimHeader,namespace:Char,prefix:String,limit:Int):List<ZimEntry> {
        if(prefix.isBlank() || limit<=0 || header.entries<=0) return emptyList()
        val wanted=prefix.replace(' ','_')
        var low=0L; var high=header.entries-1; var start=header.entries
        while(low<=high) {
            val mid=low+(high-low)/2
            val entry=readEntry(source,header,mid)
            val comparison=if(entry.namespace!=namespace) entry.namespace.compareTo(namespace) else compareUtf8(entry.path,wanted)
            if(comparison<0) low=mid+1 else { start=mid; high=mid-1 }
        }
        val results=mutableListOf<ZimEntry>()
        var index=start
        while(index<header.entries && results.size<limit) {
            val entry=readEntry(source,header,index)
            if(entry.namespace!=namespace || !entry.path.startsWith(wanted)) break
            results.add(entry); index++
        }
        return results
    }

    fun findByTitle(
        source:RandomAccessSource,
        header:ZimHeader,
        title:String,
        progress:((Long,Long)->Unit)?=null
    ):ZimEntry? =
        if(header.hasLegacyTitleTable) findByLegacyTitleTable(source,header,title)
        else findByTitleListing(source,header,title,progress)

    /** Entries in title order, from whichever title index this archive carries. */
    private class TitleOrder(val count:Long,val entryAt:(Long)->ZimEntry)

    private fun legacyTitleOrder(source:RandomAccessSource,header:ZimHeader):TitleOrder =
        TitleOrder(header.entries) { position -> readEntry(source,header,titleIndexEntry(source,header,position)) }

    private fun findByLegacyTitleTable(source:RandomAccessSource,header:ZimHeader,title:String):ZimEntry? =
        findInTitleOrder(legacyTitleOrder(source,header),title)

    private fun titleIndexEntry(source:RandomAccessSource,header:ZimHeader,position:Long):Long {
        val pointer=ByteArray(4)
        val at=checkedAdd(header.titlePointerPosition,checkedMultiply(position,4L))
        require(source.read(at,pointer)==4) { "Could not read title index." }
        val entryIndex=ByteBuffer.wrap(pointer).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
        require(entryIndex<header.entries) { "Title index points outside the archive." }
        return entryIndex
    }

    /** Current archives list article entry numbers in title order inside `X/listing/titleOrdered/v1`. */
    private fun findByTitleListing(
        source:RandomAccessSource,
        header:ZimHeader,
        title:String,
        progress:((Long,Long)->Unit)?=null
    ):ZimEntry? {
        val order=modernTitleOrder(source,header,progress) ?: return null
        return findInTitleOrder(order,title)
    }

    private fun modernTitleOrder(
        source:RandomAccessSource,
        header:ZimHeader,
        progress:((Long,Long)->Unit)?=null
    ):TitleOrder? {
        val listing=loadTitleListing(source,header,progress) ?: return null
        return TitleOrder(listing.count) { position ->
            val entryIndex=listing.entryIndexAt(position)
            require(entryIndex<header.entries) { "Title listing points outside the archive." }
            readEntry(source,header,entryIndex)
        }
    }

    private class TitleListing(val source:RandomAccessSource,val span:Pair<Long,Long>?,val blob:ByteArray?,val count:Long) {
        fun entryIndexAt(position:Long):Long {
            val bytes=if(span!=null)
                ByteArray(4).also { require(source.read(span.first+position*4,it)==4) { "Could not read title listing." } }
            else blob!!.copyOfRange((position*4).toInt(),(position*4).toInt()+4)
            return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
        }
    }

    private fun loadTitleListing(
        source:RandomAccessSource,
        header:ZimHeader,
        progress:((Long,Long)->Unit)?=null
    ):TitleListing? {
        val listing=findByPath(source,header,'X',TITLE_LISTING_PATH) ?: return null
        require(listing.kind==ZimEntryKind.CONTENT) { "Title listing is not content." }
        val span=ZimCluster.uncompressedBlobSpan(source,header,listing)
        val blob=if(span==null) ZimCluster.readBlob(source,header,listing,progress) else null
        val size=span?.second ?: blob!!.size.toLong()
        require(size%4L==0L) { "Title listing size is invalid." }
        val count=size/4
        require(count<=header.entries) { "Title listing exceeds the archive entry count." }
        if(span!=null) progress?.invoke(size,size)
        return TitleListing(source,span,blob,count)
    }

    private fun findInTitleOrder(order:TitleOrder,title:String):ZimEntry? {
        var low=0L; var high=order.count-1
        while(low<=high) {
            val mid=low+(high-low)/2
            val entry=order.entryAt(mid)
            val comparison=compareUtf8(entry.title,title)
            when {
                comparison<0 -> low=mid+1
                comparison>0 -> high=mid-1
                else -> return entry
            }
        }
        return null
    }

    /** First title-order position whose title is not before [title] in UTF-8 byte order. */
    private fun titleLowerBound(order:TitleOrder,title:String):Long {
        var low=0L; var high=order.count
        while(low<high) {
            val mid=low+(high-low)/2
            if(compareUtf8(order.entryAt(mid).title,title)<0) low=mid+1 else high=mid
        }
        return low
    }

    private fun hasUtf8Prefix(value:String,prefix:String):Boolean {
        val valueBytes=value.toByteArray(Charsets.UTF_8); val prefixBytes=prefix.toByteArray(Charsets.UTF_8)
        if(prefixBytes.size>valueBytes.size) return false
        for(i in prefixBytes.indices) if(valueBytes[i]!=prefixBytes[i]) return false
        return true
    }

    /** The ZIM directory orders text by UTF-8 bytes (code-point order), not by UTF-16 units. */
    internal fun compareUtf8(a:String,b:String):Int {
        val x=a.toByteArray(Charsets.UTF_8); val y=b.toByteArray(Charsets.UTF_8)
        for(i in 0 until min(x.size,y.size)) {
            val d=(x[i].toInt() and 0xff)-(y[i].toInt() and 0xff)
            if(d!=0) return d
        }
        return x.size-y.size
    }

    fun resolveRedirect(source:RandomAccessSource, header:ZimHeader, entry:ZimEntry, maxHops:Int=16):ZimEntry {
        var current=entry
        val seen=mutableSetOf<Long>()
        repeat(maxHops) {
            if(current.kind!=ZimEntryKind.REDIRECT) return current
            val next=current.redirectIndex ?: error("Redirect has no destination.")
            require(seen.add(next)) { "Redirect loop detected." }
            current=readEntry(source,header,next)
        }
        error("Redirect chain is too deep.")
    }

    private fun parse(bytes:ByteArray,index:Long):ZimEntry {
        require(bytes.size>=12) { "Archive entry is too short." }
        val data=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val mime=data.getShort(0).toInt() and 0xffff
        val extra=data.get(2).toInt() and 0xff
        val namespace=data.get(3).toInt().toChar()
        val kind=when(mime) {
            REDIRECT_MIME -> ZimEntryKind.REDIRECT
            LINK_TARGET_MIME -> ZimEntryKind.LINK_TARGET
            DELETED_MIME -> ZimEntryKind.DELETED
            else -> ZimEntryKind.CONTENT
        }
        val fixed=if(kind==ZimEntryKind.CONTENT) 16 else 12
        require(bytes.size>=fixed) { "Archive entry is incomplete." }
        val pathEnd=cStringEnd(bytes,fixed,extra)
        val titleStart=pathEnd+1
        val titleEnd=cStringEnd(bytes,titleStart,extra)
        require(titleEnd+1+extra<=bytes.size) { "Archive entry parameters are incomplete." }
        val path=String(bytes,fixed,pathEnd-fixed,Charsets.UTF_8)
        val title=String(bytes,titleStart,titleEnd-titleStart,Charsets.UTF_8).ifEmpty { path }
        return when(kind) {
            ZimEntryKind.REDIRECT -> ZimEntry(index,kind,namespace,mime,path,title,redirectIndex=u32(data,8))
            ZimEntryKind.CONTENT -> ZimEntry(index,kind,namespace,mime,path,title,cluster=u32(data,8),blob=u32(data,12))
            else -> ZimEntry(index,kind,namespace,mime,path,title)
        }
    }

    private fun cStringEnd(bytes:ByteArray,start:Int,extra:Int):Int {
        val endLimit=bytes.size-extra
        for(i in start until endLimit) if(bytes[i].toInt()==0) return i
        error("Archive entry text is too large or incomplete.")
    }
    private fun u32(data:ByteBuffer,offset:Int):Long = data.getInt(offset).toLong() and 0xffffffffL
    private fun checkedAdd(a:Long,b:Long):Long = try { Math.addExact(a,b) } catch(_:ArithmeticException) { error("Archive index is too large.") }
    private fun checkedMultiply(a:Long,b:Long):Long = try { Math.multiplyExact(a,b) } catch(_:ArithmeticException) { error("Archive index is too large.") }
}
