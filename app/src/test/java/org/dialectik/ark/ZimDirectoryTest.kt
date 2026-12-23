package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZimDirectoryTest {
    private val bytes=ByteArray(1024)

    private fun source()=RandomAccessSource { position,destination ->
        if(position<0 || position>=bytes.size) -1
        else {
            val count=minOf(destination.size,bytes.size-position.toInt())
            bytes.copyInto(destination,0,position.toInt(),position.toInt()+count)
            count
        }
    }

    private fun header()=ZimHeader(6,1,2,1,80,96,112,128)

    private fun putEntry(offset:Int,mime:Int,path:String,title:String,cluster:Int=0,blob:Int=0,redirect:Int=0) {
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(offset,mime.toShort()); b.put(offset+2,0); b.put(offset+3,'A'.code.toByte()); b.putInt(offset+4,0)
        if(mime==0xffff) b.putInt(offset+8,redirect) else { b.putInt(offset+8,cluster); b.putInt(offset+12,blob) }
        val start=if(mime==0xffff) offset+12 else offset+16
        val pathBytes=path.toByteArray(); pathBytes.copyInto(bytes,start); bytes[start+pathBytes.size]=0
        val titleBytes=title.toByteArray(); titleBytes.copyInto(bytes,start+pathBytes.size+1); bytes[start+pathBytes.size+1+titleBytes.size]=0
    }

    @Test fun readsContentEntryFromPointerTable() {
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putLong(80,256)
        putEntry(256,0,"water","Water")
        val entry=ZimDirectory.readEntry(source(),header(),0)
        assertEquals(ZimEntryKind.CONTENT,entry.kind)
        assertEquals("water",entry.path)
        assertEquals(0L,entry.cluster)
    }

    @Test fun resolvesRedirectToContent() {
        val pointers=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        pointers.putLong(80,256); pointers.putLong(88,384)
        putEntry(256,0xffff,"old-water","Old water",redirect=1)
        putEntry(384,0,"water","Water",cluster=4,blob=2)
        val resolved=ZimDirectory.resolveRedirect(source(),header(),ZimDirectory.readEntry(source(),header(),0))
        assertEquals("water",resolved.path)
        assertEquals(4L,resolved.cluster)
    }


    @Test fun findsExactPathAndTitleDeterministically() {
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(80,256); b.putLong(88,384)
        b.putInt(96,0); b.putInt(100,1)
        putEntry(256,0,"alpha","Alpha")
        putEntry(384,0,"zeta","Zeta")
        assertEquals("zeta",ZimDirectory.findByPath(source(),header(),"zeta")?.path)
        assertEquals("Alpha",ZimDirectory.findByTitle(source(),header(),"Alpha")?.title)
        assertEquals(null,ZimDirectory.findExact(source(),header(),"missing"))
    }

    @Test(expected=IllegalArgumentException::class) fun rejectsEntryOutsideIndex() {
        ZimDirectory.readEntry(source(),header(),2)
    }

    @Test fun exactSearchDistinguishesMatchMissAndUnreadableIndex() {
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(80,256); b.putLong(88,384)
        b.putInt(96,0); b.putInt(100,1)
        putEntry(256,0,"alpha","Alpha")
        putEntry(384,0,"zeta","Zulu sample")
        fun find(query:String)=ZimDirectory.findExact(source(),header(),query)?.let {
            ZimDirectory.resolveRedirect(source(),header(),it)
        }
        val match=ExactArticleSearch.lookup("readable") { find("Alpha") }
        assertTrue(match is ArchiveLookupOutcome.Match)
        assertEquals("alpha",(match as ArchiveLookupOutcome.Match).entry.path)
        assertEquals(ArchiveLookupOutcome.NoMatch("readable"),ExactArticleSearch.lookup("readable") { find("missing") })
        b.putInt(100,99)
        val unavailable=ExactArticleSearch.lookup("broken") { find("Zulu sample") }
        assertTrue(unavailable is ArchiveLookupOutcome.Unavailable)
        assertEquals("broken",unavailable.archiveName)
    }

    @Test fun nonContentAndRedirectCyclesAreNotUsableMatches() {
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(80,256); b.putLong(88,384)
        putEntry(256,0xffff,"alpha","Alpha",redirect=0)
        putEntry(384,0,"zeta","Zeta")
        val cycle=ExactArticleSearch.lookup("cycle") {
            ZimDirectory.findExact(source(),header(),"alpha")?.let { ZimDirectory.resolveRedirect(source(),header(),it) }
        }
        assertTrue(cycle is ArchiveLookupOutcome.Unavailable)
        val nonContent=ExactArticleSearch.lookup("link") { ZimEntry(0,ZimEntryKind.LINK_TARGET,'A',0,"link","Link") }
        assertTrue(nonContent is ArchiveLookupOutcome.Unavailable)
    }

    @Test fun relatedTitlesAreBoundedDeterministicAndKeepExactSeparate() {
        val specs=listOf(Spec(path="water",title="Water"))+
            ('A'..'G').map { Spec(path="water-$it",title="Water $it") }+
            listOf(Spec(path="boil-water",title="Boil water"))
        val (data,header)=syntheticArchive(specs,modern=false,articleBlobs=listOf("text".toByteArray()))
        val src=sourceOf(data)
        val exact=ZimDirectory.findExact(src,header,"Water")!!
        assertEquals("Water",exact.title)
        val related=ZimDirectory.findRelatedByTitle(src,header,"Water")
        assertEquals(listOf("Water A","Water B","Water C","Water D","Water E"),related.map { it.title })
        assertEquals(listOf("water-A","water-B","water-C","water-D","water-E"),related.map { it.path })
        assertFalse(related.any { it.index==exact.index })
        assertEquals(related,ZimDirectory.findRelatedByTitle(src,header,"Water"))
        assertEquals(listOf("Water A","Water B"),ZimDirectory.findRelatedByTitle(src,header,"Water",limit=2).map { it.title })
        assertEquals(ZimDirectory.MAX_RELATED_TITLE_RESULTS,ZimDirectory.findRelatedByTitle(src,header,"Water",limit=100).size)
        assertEquals(related.map { it.title },ZimDirectory.findRelatedByTitle(src,header,"water").map { it.title })
        // A query contained in titles but not a title prefix is not a related hit.
        assertTrue(ZimDirectory.findRelatedByTitle(src,header,"ater").isEmpty())
    }

    @Test fun relatedTitlesResolveRedirectsAndSkipNonContentAndLoops() {
        val specs=listOf(
            Spec(path="water-guide",title="Water guide"),
            Spec(path="water-quality",title="Water quality"),
            Spec(path="water-q-old",title="Water Q old",mime=0xffff,redirectTargetPath="water-quality"),
            Spec(path="water-q-older",title="Water Q older",mime=0xffff,redirectTargetPath="water-quality"),
            Spec(path="water-loop",title="Water loop",mime=0xffff,redirectTargetPath="water-loop"),
            Spec(path="water-link",title="Water link",mime=0xfffe),
            Spec(path="water-gone",title="Water gone",mime=0xfffd),
            Spec(namespace='M',path="water-meta",title="Water meta")
        )
        val (data,header)=syntheticArchive(specs,modern=false,articleBlobs=listOf("text".toByteArray()))
        val related=ZimDirectory.findRelatedByTitle(sourceOf(data),header,"Water")
        assertEquals(listOf("Water guide","Water quality"),related.map { it.title })
        assertEquals(listOf("water-guide","water-quality"),related.map { it.path })
        assertTrue(related.all { it.kind==ZimEntryKind.CONTENT })
        assertEquals(2,related.map { it.index }.toSet().size)
    }

    @Test fun relatedTitlesReturnEmptyForNoMatchOrBlankAndReportAbsentModernListingUnavailable() {
        val specs=listOf(Spec(path="water",title="Water"),Spec(path="water-a",title="Water A"))
        val (legacyData,legacyHeader)=syntheticArchive(specs,modern=false,articleBlobs=listOf("text".toByteArray()))
        val legacy=sourceOf(legacyData)
        assertTrue(ZimDirectory.findRelatedByTitle(legacy,legacyHeader,"Zebra").isEmpty())
        assertTrue(ZimDirectory.findRelatedByTitle(legacy,legacyHeader,"").isEmpty())
        assertTrue(ZimDirectory.findRelatedByTitle(legacy,legacyHeader,"   ").isEmpty())

        val modernSpecs=specs.map { it.copy(namespace='C') }
        val (modernData,modernHeader)=syntheticArchive(
            modernSpecs,modern=true,articleBlobs=listOf("water text".toByteArray()),includeListing=false
        )
        val modern=sourceOf(modernData)
        val missingIndex=runCatching {
            ZimDirectory.findRelatedByTitle(modern,modernHeader,"Water")
        }.exceptionOrNull()
        assertTrue(missingIndex is IllegalStateException)
        assertTrue(missingIndex?.message?.contains("missing the title index")==true)
        // Exact path lookup does not depend on the absent title listing.
        assertEquals("water",ZimDirectory.findExact(modern,modernHeader,"water")!!.path)
        val absent=RelatedArticleSearch.searchArchive("Modern pack",modern,modernHeader,"pkg.modern","rev","Water",null)
        assertTrue(absent.hits.isEmpty())
        assertEquals(1,absent.problems.size)
        assertTrue(absent.problems.single().contains("missing the title index"))
    }

    @Test fun malformedTitleIndexesThrowAndSurfaceAsArchiveProblemsNotNoMatch() {
        val specs=listOf(Spec(path="water",title="Water"),Spec(path="water-a",title="Water A"))
        val (legacyData,legacyHeader)=syntheticArchive(specs,modern=false,articleBlobs=listOf("text".toByteArray()))
        val b=ByteBuffer.wrap(legacyData).order(ByteOrder.LITTLE_ENDIAN)
        for(i in 0 until legacyHeader.entries) b.putInt((legacyHeader.titlePointerPosition+i*4).toInt(),99)
        val legacyError=runCatching {
            ZimDirectory.findRelatedByTitle(sourceOf(legacyData),legacyHeader,"Water")
        }.exceptionOrNull()
        assertTrue(legacyError is IllegalArgumentException)
        assertTrue(legacyError?.message?.contains("outside")==true)

        val modernSpecs=specs.map { it.copy(namespace='C') }
        val (modernData,modernHeader)=syntheticArchive(
            modernSpecs,modern=true,articleBlobs=listOf("text".toByteArray()),listingIndices=listOf(99)
        )
        val modern=sourceOf(modernData)
        val modernError=runCatching {
            ZimDirectory.findRelatedByTitle(modern,modernHeader,"Water")
        }.exceptionOrNull()
        assertTrue(modernError is IllegalArgumentException)
        assertTrue(modernError?.message?.contains("outside")==true)

        val outcome=RelatedArticleSearch.searchArchive("Broken pack",modern,modernHeader,"pkg.modern","rev","Water",null)
        assertTrue(outcome.hits.isEmpty())
        assertEquals(1,outcome.problems.size)
        assertTrue(outcome.problems.single().startsWith("Broken pack:"))
        assertTrue(outcome.problems.single().contains("outside"))
    }

    @Test fun modernRelatedTitlesComeFromTitleListingAndReadWithProvenance() {
        val specs=listOf(
            Spec(namespace='C',path="water",title="Water",blob=1),
            Spec(namespace='C',path="water-a",title="Water A",blob=2),
            Spec(namespace='C',path="boil",title="Boil water",blob=3),
            Spec(namespace='C',path="eclair",title="Éclair",blob=4)
        )
        val blobs=listOf("water text","water a text","boil text","eclair text").map { it.toByteArray() }
        val (data,header)=syntheticArchive(specs,modern=true,articleBlobs=blobs)
        val src=sourceOf(data)
        assertEquals("Water",ZimDirectory.findExact(src,header,"Water")!!.title)
        assertEquals(listOf("Water A"),ZimDirectory.findRelatedByTitle(src,header,"Water").map { it.title })
        assertEquals(listOf("boil"),ZimDirectory.findRelatedByTitle(src,header,"Boil").map { it.path })
        assertEquals(listOf("Éclair"),ZimDirectory.findRelatedByTitle(src,header,"É").map { it.title })

        val outcome=RelatedArticleSearch.searchArchive("Modern pack",src,header,"pkg.modern","rev-modern","Water",null)
        assertTrue(outcome.problems.isEmpty())
        val hit=outcome.hits.single()
        assertEquals(SourceRef("pkg.modern","water-a","rev-modern","cluster:0/blob:2"),hit.source)
        assertEquals("Water A",hit.displayTitle)
        assertEquals("water a text",hit.excerpt)
    }

    @Test fun relatedAssemblyReportsUnreadableEntriesSeparatelyFromNoMatch() {
        val specs=listOf(
            Spec(path="water-good",title="Water good",blob=0),
            Spec(path="water-badcluster",title="Water badcluster",blob=0,cluster=9)
        )
        val (data,header)=syntheticArchive(specs,modern=false,articleBlobs=listOf("good text".toByteArray()))
        val src=sourceOf(data)
        val outcome=RelatedArticleSearch.searchArchive("Legacy pack",src,header,"pkg.legacy","rev-legacy","Water",null)
        assertEquals(listOf("Water good"),outcome.hits.map { it.displayTitle })
        assertEquals("water-good",outcome.hits.single().source.documentId)
        assertEquals(1,outcome.problems.size)
        assertTrue(outcome.problems.single().startsWith("Legacy pack: Water badcluster:"))
        assertTrue(outcome.problems.single().contains("outside"))

        val noMatch=RelatedArticleSearch.searchArchive("Legacy pack",src,header,"pkg.legacy","rev-legacy","Zebra",null)
        assertTrue(noMatch.hits.isEmpty())
        assertTrue(noMatch.problems.isEmpty())
    }

    private data class Spec(
        val namespace:Char='A',
        val mime:Int=0,
        val path:String,
        val title:String="",
        val cluster:Int=0,
        val blob:Int=0,
        val redirectTargetPath:String?=null,
        val redirectTargetNamespace:Char?=null
    )

    private fun sourceOf(data:ByteArray)=RandomAccessSource { position,destination ->
        if(position<0 || position>=data.size) -1
        else {
            val count=minOf(destination.size,data.size-position.toInt())
            data.copyInto(destination,0,position.toInt(),position.toInt()+count)
            count
        }
    }

    /**
     * Builds a minimal in-memory archive. Entries are stored in URL order
     * (namespace, then UTF-8 path). Legacy archives get a title pointer table
     * sorted by title; modern archives get an uncompressed cluster whose
     * blob 0 is the `X/listing/titleOrdered/v1` contents (entry numbers in
     * title order), followed by [articleBlobs].
     */
    private fun syntheticArchive(
        specs:List<Spec>,
        modern:Boolean,
        articleBlobs:List<ByteArray>,
        includeListing:Boolean=true,
        listingIndices:List<Int>?=null
    ):Pair<ByteArray,ZimHeader> {
        val allSpecs=if(modern && includeListing)
            specs+Spec(namespace='X',path="listing/titleOrdered/v1",title="",cluster=0,blob=0)
        else specs
        val ordered=allSpecs.sortedWith(Comparator<Spec> { a,b ->
            val byNamespace=a.namespace.compareTo(b.namespace)
            if(byNamespace!=0) byNamespace else ZimDirectory.compareUtf8(a.path,b.path)
        })
        val indexByKey=ordered.withIndex().associate { (index,spec) -> (spec.namespace to spec.path) to index.toLong() }
        fun titleKey(spec:Spec)=spec.title.ifEmpty { spec.path }
        fun byTitle(a:Spec,b:Spec):Int {
            val byTitle=ZimDirectory.compareUtf8(titleKey(a),titleKey(b))
            return if(byTitle!=0) byTitle else ZimDirectory.compareUtf8(a.path,b.path)
        }
        val titleOrderedIndexes=ordered.withIndex()
            .sortedWith(Comparator<IndexedValue<Spec>> { x,y ->
                val compared=byTitle(x.value,y.value)
                if(compared!=0) compared else x.index.compareTo(y.index)
            }).map { it.index }
        val listingIndexes=listingIndices ?: ordered.withIndex()
            .filter { it.value.namespace=='C' || it.value.namespace=='A' }
            .sortedWith(Comparator<IndexedValue<Spec>> { x,y ->
                val compared=byTitle(x.value,y.value)
                if(compared!=0) compared else x.index.compareTo(y.index)
            }).map { it.index }
        val listingBytes=ByteArray(listingIndexes.size*4).also { out ->
            val buffer=ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
            listingIndexes.forEachIndexed { position,value -> buffer.putInt(position*4,value) }
        }
        val effectiveBlobs=if(modern && includeListing) listOf(listingBytes)+articleBlobs else articleBlobs

        val entries=ordered.size.toLong()
        val urlPointerPosition=80L
        val titlePointerPosition=if(modern) ZimHeader.ABSENT_POSITION else urlPointerPosition+8*entries
        val clusterPointerPosition=if(modern) urlPointerPosition+8*entries else titlePointerPosition+4*entries
        var cursor=(clusterPointerPosition+8).toInt()
        val recordOffsets=ordered.map { spec ->
            val at=cursor
            val fixed=if(spec.mime==0xffff || spec.mime==0xfffe || spec.mime==0xfffd) 12 else 16
            cursor+=fixed+spec.path.toByteArray().size+1+spec.title.toByteArray().size+1
            cursor=(cursor+7)/8*8
            at
        }
        val clusterStart=cursor
        val firstOffset=(effectiveBlobs.size+1)*4
        val clusterBody=ByteArray(firstOffset+effectiveBlobs.sumOf { it.size })
        run {
            val buffer=ByteBuffer.wrap(clusterBody).order(ByteOrder.LITTLE_ENDIAN)
            var at=firstOffset
            effectiveBlobs.forEachIndexed { blobIndex,blob ->
                buffer.putInt(blobIndex*4,at)
                blob.copyInto(clusterBody,at)
                at+=blob.size
            }
            buffer.putInt(effectiveBlobs.size*4,at)
        }
        val clusterBytes=ByteArray(clusterBody.size+1).also {
            it[0]=1
            clusterBody.copyInto(it,1)
        }
        val data=ByteArray(clusterStart+clusterBytes.size+16)
        val buffer=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        ordered.forEachIndexed { index,_ -> buffer.putLong((urlPointerPosition+index*8L).toInt(),recordOffsets[index].toLong()) }
        if(!modern) titleOrderedIndexes.forEachIndexed { position,entryIndex ->
            buffer.putInt((titlePointerPosition+position*4L).toInt(),entryIndex)
        }
        buffer.putLong(clusterPointerPosition.toInt(),clusterStart.toLong())
        ordered.forEachIndexed { index,spec ->
            val offset=recordOffsets[index]
            buffer.putShort(offset,spec.mime.toShort())
            buffer.put(offset+2,0)
            buffer.put(offset+3,spec.namespace.code.toByte())
            val pathStart=when(spec.mime) {
                0xffff -> {
                    val targetPath=checkNotNull(spec.redirectTargetPath) { "Redirect spec needs a target." }
                    val target=indexByKey[(spec.redirectTargetNamespace ?: spec.namespace) to targetPath]
                        ?: error("Redirect target is not in the synthetic archive.")
                    buffer.putInt(offset+8,target.toInt())
                    offset+12
                }
                0xfffe,0xfffd -> offset+12
                else -> {
                    buffer.putInt(offset+8,spec.cluster)
                    buffer.putInt(offset+12,spec.blob)
                    offset+16
                }
            }
            val pathBytes=spec.path.toByteArray()
            pathBytes.copyInto(data,pathStart)
            data[pathStart+pathBytes.size]=0
            val titleBytes=spec.title.toByteArray()
            titleBytes.copyInto(data,pathStart+pathBytes.size+1)
            data[pathStart+pathBytes.size+1+titleBytes.size]=0
        }
        clusterBytes.copyInto(data,clusterStart)
        val header=ZimHeader(
            6,if(modern) 3 else 1,entries,1,
            urlPointerPosition,titlePointerPosition,clusterPointerPosition,0,
            checksumPosition=(clusterStart+clusterBytes.size).toLong()
        )
        return data to header
    }
}
