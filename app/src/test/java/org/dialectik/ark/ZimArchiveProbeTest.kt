package org.dialectik.ark

import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ZimArchiveProbeTest {
    private fun fixture():ByteArray = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN).apply {
        putInt(0,0x044d495a); putShort(4,6.toShort()); putShort(6,1.toShort())
        putInt(24,12); putInt(28,3)
        putLong(32,80); putLong(40,200); putLong(48,320); putLong(56,500)
    }.array()

    @Test fun reportsDirectoryOffsets() {
        val data=fixture()
        val report=ZimArchiveProbe.probe(RandomAccessSource { position, destination ->
            data.copyInto(destination,0,position.toInt(),position.toInt()+destination.size); destination.size
        }, 1000)
        assertTrue(report.offsetsInRange)
        assertEquals(80L,report.header.urlPointerPosition)
        assertEquals(3L,report.header.clusters)
    }

    @Test fun rejectsDirectoryTablePastFile() {
        val data=fixture()
        val report=ZimArchiveProbe.probe(RandomAccessSource { _, destination -> data.copyInto(destination); destination.size }, 250)
        assertFalse(report.offsetsInRange)
        assertTrue(report.reason.contains("file length 250"))
    }

    @Test fun rejectsChecksumPastFileAndReportsMeasuredBoundaries() {
        val data=fixture()
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putLong(72,900)
        val report=ZimArchiveProbe.probe(RandomAccessSource { _, destination -> data.copyInto(destination); destination.size }, 800)
        assertFalse(report.offsetsInRange)
        assertTrue(report.reason,report.reason.contains("checksum 900"))
        assertTrue(report.reason,report.reason.contains("file length 800"))
    }

    @Test fun rejectsChecksumBeforeTheDirectoryTablesEnd() {
        val data=fixture()
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putLong(72,340)
        val report=ZimArchiveProbe.probe(RandomAccessSource { _, destination -> data.copyInto(destination); destination.size }, 1000)
        assertFalse(report.offsetsInRange)
    }

    @Test fun rejectsATrailingChecksumThatDoesNotFitTheFile() {
        val data=fixture()
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putLong(72,990)
        val report=ZimArchiveProbe.probe(RandomAccessSource { _, destination -> data.copyInto(destination); destination.size }, 1000)
        assertFalse(report.offsetsInRange)
    }

    @Test fun rejectsShortRandomAccessRead() {
        assertThrows(IllegalArgumentException::class.java) {
            ZimArchiveProbe.probe(RandomAccessSource { _, _ -> 79 }, 1000)
        }
    }
}
