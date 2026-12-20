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
