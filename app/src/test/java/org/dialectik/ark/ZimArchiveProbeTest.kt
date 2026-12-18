package org.dialectik.ark

import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ZimArchiveProbeTest {
    private fun fixture():ByteArray = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN).apply {
        putInt(0,0x044d495a); putShort(4,6.toShort()); putShort(6,1.toShort())
        putInt(24,12); putInt(28,3)
        putLong(32,80); putLong(40,160); putLong(48,240); putLong(56,320)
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

    @Test fun rejectsOffsetsPastFile() {
        val data=fixture()
        val report=ZimArchiveProbe.probe(RandomAccessSource { _, destination -> data.copyInto(destination); destination.size }, 100)
        assertFalse(report.offsetsInRange)
    }
}
