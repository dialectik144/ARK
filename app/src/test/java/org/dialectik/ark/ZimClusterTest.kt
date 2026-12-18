package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ZimClusterTest {
    private fun source(data:ByteArray)=RandomAccessSource { position,destination ->
        if(position<0 || position>=data.size) -1 else {
            val n=minOf(destination.size,data.size-position.toInt())
            data.copyInto(destination,0,position.toInt(),position.toInt()+n); n
        }
    }
    private fun header(checksum:Long)=ZimHeader(6,1,1,1,80,96,112,128,checksumPosition=checksum)
    private fun entry()=ZimEntry(0,ZimEntryKind.CONTENT,'A',0,"hello","Hello",cluster=0,blob=0)

    @Test fun readsUncompressedBlob() {
        val data=ByteArray(300)
        val b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(112,256)
        b.put(256,0)
        b.putInt(257,8); b.putInt(261,13)
        "hello".toByteArray().copyInto(data,265)
        assertEquals("hello",String(ZimCluster.readBlob(source(data),header(270),entry())))
    }

    @Test fun readsZstdCompressedBlob() {
        val compressed=hex("28b52ffd240d690000080000000d00000068656c6c6f49cf91d9")
        val data=archive(5,compressed)
        val read=ZimCluster.readBlobWithProvenance(source(data),header((257+compressed.size).toLong()),entry(),"kiwix.test","sha256:test")
        assertEquals("hello",String(read.bytes))
        assertEquals(5,read.compression)
        assertEquals(SourceRef("kiwix.test","hello","sha256:test","cluster:0/blob:0"),read.sourceRef)
    }

    @Test fun readsXzCompressedBlob() {
        val compressed=hex("fd377a585a000004e6d6b44604c0110d2101160000000000000000008888cd6801000c080000000d00000068656c6c6f000000002fd93d46cd3f871700012d0d79931d7e1fb6f37d010000000004595a")
        val data=archive(4,compressed)
        assertEquals("hello",String(ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry())))
    }

    @Test fun rejectsLegacyCompressionByName() {
        for(type in listOf(1,2)) {
            val data=ByteArray(270)
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putLong(112,256)
            data[256]=type.toByte()
            val error=runCatching { ZimCluster.readBlob(source(data),header(270),entry()) }.exceptionOrNull()
            val expected=if(type==1) "zlib" else "bzip2"
            assert(error?.message?.contains(expected)==true)
        }
    }

    @Test fun corruptedZstdFailsBoundedly() {
        val compressed=hex("28b52ffd240d690000080000000d00000068656c6c6f49cf91d9")
        compressed[compressed.lastIndex]=(compressed.last().toInt() xor 0x7f).toByte()
        val data=archive(5,compressed)
        val error=runCatching { ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry()) }.exceptionOrNull()
        assert(error!=null)
    }

    @Test fun truncatedZstdFailsBoundedly() {
        val compressed=hex("28b52ffd240d690000080000000d00000068656c6c6f49cf91d9").copyOf(12)
        val data=archive(5,compressed)
        val error=runCatching { ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry()) }.exceptionOrNull()
        assert(error!=null)
    }

    @Test(expected=IllegalArgumentException::class) fun rejectsExtendedCluster() {
        val data=ByteArray(300)
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putLong(112,256)
        data[256]=0x15
        ZimCluster.readBlob(source(data),header(270),entry())
    }

    private fun archive(type:Int,compressed:ByteArray):ByteArray {
        val data=ByteArray(257+compressed.size)
        ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putLong(112,256)
        data[256]=type.toByte()
        compressed.copyInto(data,257)
        return data
    }
    private fun hex(value:String)=ByteArray(value.length/2) { i -> value.substring(i*2,i*2+2).toInt(16).toByte() }
}
