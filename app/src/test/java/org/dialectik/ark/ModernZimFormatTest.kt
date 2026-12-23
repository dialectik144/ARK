package org.dialectik.ark

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * `ark-modern-libzim-small.zim` was written by current libzim (ZIM 6.3, zstd clusters, no legacy title
 * table, `X/listing/titleOrdered/v1`). Regression for: "The archive directory is incomplete or outside
 * the reported file." on real downloaded Kiwix archives.
 */
class ModernZimFormatTest {
    private fun load(bytes:ByteArray)=RandomAccessSource { position,destination ->
        if(position<0 || position>=bytes.size) -1 else {
            val count=minOf(destination.size,bytes.size-position.toInt())
            bytes.copyInto(destination,0,position.toInt(),position.toInt()+count); count
        }
    }
    private val bytes by lazy { File(checkNotNull(javaClass.classLoader?.getResource("ark-modern-libzim-small.zim")).toURI()).readBytes() }
    private val source by lazy { load(bytes) }

    @Test fun probeAcceptsArchiveWithoutLegacyTitleTable() {
        val report=ZimArchiveProbe.probe(source,bytes.size.toLong())
        assertTrue(report.reason,report.offsetsInRange)
        assertEquals(false,report.header.hasLegacyTitleTable)
        assertEquals("6.3",report.header.format)
    }

    @Test fun findsByPathAndTitleAndReadsZstdBlob() {
        val header=ZimArchiveProbe.probe(source,bytes.size.toLong()).header
        val byPath=ZimDirectory.findExact(source,header,"water")!!
        assertEquals("Water",byPath.title)
        val text=String(ZimCluster.readBlob(source,header,ZimDirectory.resolveRedirect(source,header,byPath)))
        assertTrue(text,text.contains("one gallon per person"))
        // typed as a person would type it
        assertEquals("Boil_water_advisory",ZimDirectory.findExact(source,header,"Boil water advisory")?.path)
        assertEquals("water",ZimDirectory.findExact(source,header,"Water")?.path)
        val progress=mutableListOf<Pair<Long,Long>>()
        assertNull(ZimDirectory.findExact(source,header,"no such article") { read,total -> progress.add(read to total) })
        assertTrue(progress.isNotEmpty())
    }

    @Test fun relatedTitlesFromRealTitleListingAreBoundedOrderedAndExcludeExact() {
        val header=ZimArchiveProbe.probe(source,bytes.size.toLong()).header
        val related=ZimDirectory.findRelatedByTitle(source,header,"Filler")
        assertEquals(listOf("Filler 00","Filler 01","Filler 02","Filler 03","Filler 04"),related.map { it.title })
        assertEquals(listOf("filler00","filler01","filler02","filler03","filler04"),related.map { it.path })
        assertEquals(related,ZimDirectory.findRelatedByTitle(source,header,"Filler"))
        assertEquals(ZimDirectory.MAX_RELATED_TITLE_RESULTS,related.size)

        // The exact "Water" title is the exact result, never also a related hit.
        val exactWater=ZimDirectory.findExact(source,header,"Water")!!
        assertEquals("Water",exactWater.title)
        assertTrue(ZimDirectory.findRelatedByTitle(source,header,"Water").isEmpty())

        val boil=ZimDirectory.findRelatedByTitle(source,header,"Boil")
        assertEquals(listOf("Boil water advisory"),boil.map { it.title })
        assertEquals(listOf("Boil_water_advisory"),boil.map { it.path })

        // Prefix only: nothing contains-matches, and unknown prefixes stay empty.
        assertTrue(ZimDirectory.findRelatedByTitle(source,header,"no such prefix").isEmpty())
        assertTrue(ZimDirectory.findRelatedByTitle(source,header,"iller").isEmpty())
    }

    @Test fun relatedArticleSearchReadsRealHitsWithSourceIdentityAndExcludesExact() {
        val header=ZimArchiveProbe.probe(source,bytes.size.toLong()).header
        val symbol=RelatedArticleSearch.searchArchive(
            "Modern fixture",source,header,"kiwix.test","rev-modern","Sym",null
        )
        assertTrue(symbol.problems.isEmpty())
        val hit=symbol.hits.single()
        assertEquals("kiwix.test",hit.source.packageId)
        assertEquals("rev-modern",hit.source.revision)
        // Original resolved path stays the document identity; title is separate.
        assertEquals("🝿symbol",hit.source.documentId)
        assertEquals("Symbol",hit.displayTitle)
        assertTrue(hit.excerpt.isNotBlank())

        val filler00=ZimDirectory.findExact(source,header,"Filler 00")!!
        val related=RelatedArticleSearch.searchArchive(
            "Modern fixture",source,header,"kiwix.test","rev-modern","Filler",filler00.index
        )
        assertTrue(related.problems.isEmpty())
        assertEquals(listOf("Filler 01","Filler 02","Filler 03","Filler 04"),related.hits.map { it.displayTitle })
        assertTrue(related.hits.none { it.source.documentId==filler00.path })
    }

    @Test fun orderingFollowsUtf8BytesNotUtf16Units() {
        val header=ZimArchiveProbe.probe(source,bytes.size.toLong()).header
        // U+FF46 sorts before U+1F77F by code point; UTF-16 surrogates would invert them.
        assertEquals("ｆullwidth",ZimDirectory.findExact(source,header,"ｆullwidth")?.path)
        assertEquals("🝿symbol",ZimDirectory.findExact(source,header,"🝿symbol")?.path)
        assertEquals("Émile",ZimDirectory.findExact(source,header,"Émile")?.path)
        assertTrue(ZimDirectory.compareUtf8("ｆ","🝿")<0)
    }

    /** Optional local check against a downloaded archive: ARK_REAL_ZIM=/path/to/file.zim gradle testDebugUnitTest */
    @Test fun optionalRealDownloadedArchive() {
        val path=System.getenv("ARK_REAL_ZIM"); assumeTrue(path!=null)
        val real=File(path!!).readBytes(); val src=load(real)
        val header=ZimArchiveProbe.probe(src,real.size.toLong()).also { assertTrue(it.reason,it.offsetsInRange) }.header
        for(word in listOf("dog","water","Dog","!")) {
            val entry=ZimDirectory.findExact(src,header,word)!!
            val blob=ZimCluster.readBlob(src,header,ZimDirectory.resolveRedirect(src,header,entry))
            assertTrue(blob.isNotEmpty())
        }
    }
}
