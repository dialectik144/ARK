package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class ZimClusterTest {
    private fun source(data:ByteArray)=RandomAccessSource { position,destination ->
        if(position<0 || position>=data.size) -1 else {
            val n=minOf(destination.size,data.size-position.toInt())
            data.copyInto(destination,0,position.toInt(),position.toInt()+n); n
        }
    }
    private fun header()=ZimHeader(6,1,1,1,80,96,112,128)

    @Test fun readsUncompressedBlob() {
        val data=ByteArray(512)
        val b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(112,256) // first cluster pointer
        b.put(256,0) // no compression, 32-bit offsets
        b.putInt(257,8); b.putInt(261,13)
        "hello".toByteArray().copyInto(data,265)
        val entry=ZimEntry(0,ZimEntryKind.CONTENT,'A',0,"hello","Hello",cluster=0,blob=0)
        assertEquals("hello",String(ZimCluster.readBlob(source(data),header(),entry)))
    }

    @Test(expected=IllegalArgumentException::class) fun rejectsCompressedCluster() {
        val data=ByteArray(512)
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putLong(112,256)
        data[256]=5 // zstd
        val entry=ZimEntry(0,ZimEntryKind.CONTENT,'A',0,"x","X",cluster=0,blob=0)
        ZimCluster.readBlob(source(data),header(),entry)
    }
}
