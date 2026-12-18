package org.dialectik.ark

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class RealZimIntegrationTest {
    @Test fun readsContentFromOfficialOpenZimFixture() {
        val resource=checkNotNull(javaClass.classLoader?.getResource("official-openzim-small.zim"))
        val bytes=File(resource.toURI()).readBytes()
        val source=RandomAccessSource { position,destination ->
            if(position<0 || position>=bytes.size) 0 else {
                val count=minOf(destination.size,bytes.size-position.toInt())
                bytes.copyInto(destination,0,position.toInt(),position.toInt()+count)
                count
            }
        }
        val report=ZimArchiveProbe.probe(source,bytes.size.toLong())
        assertTrue(report.offsetsInRange)
        val entries=ZimDirectory.preview(source,report.header,minOf(report.header.entries,5000).toInt())
        val reads=entries.asSequence()
            .filter { it.kind==ZimEntryKind.CONTENT }
            .mapNotNull { runCatching { ZimCluster.readBlobWithProvenance(source,report.header,it,"test.openzim",report.header.archiveId) }.getOrNull() }
            .toList()
        assertTrue("Expected at least one readable content entry in official OpenZIM fixture",reads.isNotEmpty())
        assertTrue("Expected real fixture to exercise compressed ZIM decoding",reads.any { it.compression==4 || it.compression==5 })
        assertTrue(reads.any { it.bytes.isNotEmpty() })
        assertTrue(reads.all { it.sourceRef.packageId=="test.openzim" && it.sourceRef.revision==report.header.archiveId })
    }
}
