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
        b.put(256,1)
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

    /** Regression: frames declaring a window above 8 MiB (windowLog 27 here) must decode, not fail as unsupported. */
    @Test fun readsZstdClusterDeclaringLargeWindow() {
        val compressed=hex("28b52ffd04889d0100a402080000008808000041524b206c617267652d77696e646f77207a7374642072656772657373696f6e2e200100da42f155192a5f8865")
        assertEquals(0x88,compressed[5].toInt() and 0xff)
        val data=archive(5,compressed)
        val text=String(ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry()))
        assertEquals("ARK large-window zstd regression. ".repeat(64),text)
    }

    @Test fun readsXzCompressedBlob() {
        val compressed=hex("fd377a585a000004e6d6b44604c0110d2101160000000000000000008888cd6801000c080000000d00000068656c6c6f000000002fd93d46cd3f871700012d0d79931d7e1fb6f37d010000000004595a")
        val data=archive(4,compressed)
        assertEquals("hello",String(ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry())))
    }

    @Test fun rejectsLegacyCompressionByName() {
        for(type in listOf(2,3)) {
            val data=ByteArray(270)
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).putLong(112,256)
            data[256]=type.toByte()
            val error=runCatching { ZimCluster.readBlob(source(data),header(270),entry()) }.exceptionOrNull()
            val expected=if(type==2) "zip" else "bzip2"
            assert(error?.message?.contains(expected)==true)
        }
    }

    @Test fun rejectsZstdFrameWindowBeyondBoundedDecodeLimit() {
        val compressed=hex("28b52ffd04889d0100a402080000008808000041524b206c617267652d77696e646f77207a7374642072656772657373696f6e2e200100da42f155192a5f8865")
        compressed[5]=0x90.toByte()
        val data=archive(5,compressed)
        val error=runCatching { ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry()) }.exceptionOrNull()
        assert(error?.message?.contains("window")==true) { "Expected a bounded zstd window failure, got $error" }
    }

    @Test fun rejectsXzStreamWhoseDecompressorMemoryExceedsBoundedLimit() {
        val compressed=hex("fd377a585a000004e6d6b44604c0110d210120000000000000000000f77a200d01000c080000000d00000068656c6c6f000000002fd93d46cd3f871700012d0d79931d7e1fb6f37d010000000004595a")
        val data=archive(4,compressed)
        val error=runCatching { ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry()) }.exceptionOrNull()
        assert(error?.message?.contains("XZ decompressor memory")==true) { "Expected a bounded xz memory failure, got $error" }
    }

    @Test fun compressedReadReportsProgressAndHonoursInterruption() {
        val compressed=hex("fd377a585a000004e6d6b44604c0110d2101160000000000000000008888cd6801000c080000000d00000068656c6c6f000000002fd93d46cd3f871700012d0d79931d7e1fb6f37d010000000004595a")
        val data=archive(4,compressed)
        val progress=mutableListOf<Pair<Long,Long>>()
        assertEquals("hello",String(ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry()) { read,total ->
            progress.add(read to total)
        }))
        assert(progress.isNotEmpty())
        Thread.currentThread().interrupt()
        try {
            val error=runCatching { ZimCluster.readBlob(source(data),header((257+compressed.size).toLong()),entry()) }.exceptionOrNull()
            assert(error?.message?.contains("interrupted")==true) { "Expected interruption failure, got $error" }
        } finally { Thread.interrupted() }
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

    @Test fun readsExtendedClusterWithEightByteOffsets() {
        val data=ByteArray(257+16+5+16)
        val b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        b.putLong(112,256); data[256]=0x11
        b.putLong(257,16); b.putLong(265,21)
        "hello".toByteArray().copyInto(data,273)
        assertEquals("hello",String(ZimCluster.readBlob(source(data),header(278),entry())))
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
