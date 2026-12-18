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


    fun findExact(source:RandomAccessSource,header:ZimHeader,query:String):ZimEntry? {
        val needle=query.trim()
        if(needle.isEmpty()) return null
        return findByPath(source,header,needle) ?: findByTitle(source,header,needle)
    }

    fun findByPath(source:RandomAccessSource,header:ZimHeader,path:String):ZimEntry? {
        var low=0L; var high=header.entries-1
        while(low<=high) {
            val mid=low+(high-low)/2
            val entry=readEntry(source,header,mid)
            val comparison=entry.path.compareTo(path)
            when {
                comparison<0 -> low=mid+1
                comparison>0 -> high=mid-1
                else -> return entry
            }
        }
        return null
    }

    fun findByTitle(source:RandomAccessSource,header:ZimHeader,title:String):ZimEntry? {
        var low=0L; var high=header.entries-1
        while(low<=high) {
            val mid=low+(high-low)/2
            val pointer=ByteArray(4)
            val at=checkedAdd(header.titlePointerPosition,checkedMultiply(mid,4L))
            require(source.read(at,pointer)==4) { "Could not read title index." }
            val entryIndex=ByteBuffer.wrap(pointer).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
            require(entryIndex<header.entries) { "Title index points outside the archive." }
            val entry=readEntry(source,header,entryIndex)
            val comparison=entry.title.compareTo(title)
            when {
                comparison<0 -> low=mid+1
                comparison>0 -> high=mid-1
                else -> return entry
            }
        }
        return null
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
        val title=String(bytes,titleStart,titleEnd-titleStart,Charsets.UTF_8)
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
