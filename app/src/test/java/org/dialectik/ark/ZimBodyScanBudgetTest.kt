package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ZimBodyScanBudgetTest {
    private class CountingSource(private val data:ByteArray):RandomAccessSource {
        var readCalls=0
        var bodyBytes=0L
        val positions=mutableListOf<Long>()
        override fun read(position:Long,destination:ByteArray):Int {
            readCalls++
            positions.add(position)
            if(position<0 || position>=data.size) return -1
            val n=minOf(destination.size,data.size-position.toInt())
            data.copyInto(destination,0,position.toInt(),position.toInt()+n)
            if(position>=257) bodyBytes+=n
            return n
        }
    }

    private fun source(data:ByteArray)=CountingSource(data)
    private fun header(checksum:Long)=ZimHeader(6,1,1,1,80,96,112,128,checksumPosition=checksum)
    private fun entry(blob:Long=0)=ZimEntry(0,ZimEntryKind.CONTENT,'A',0,"hello","Hello",cluster=0,blob=blob)
    private fun budget(
        maxEntries:Long=100,
        maxCompressed:Long=Long.MAX_VALUE/4,
        maxDecompressed:Long=Long.MAX_VALUE/4,
        cancelled:AtomicBoolean?=null
    )=ZimBodyScanBudget(
        maxEntries,maxCompressed,maxDecompressed,
        isCancelled={ cancelled?.get()==true || Thread.currentThread().isInterrupted }
    )

    // ---- pure budget primitive ----

    @Test fun entryReservationRefusesDeterministicallyWithoutCharging() {
        val budget=budget(maxEntries=1)
        budget.reserveEntry()
        val failure=assertThrows(ZimBodyScanBudgetExceededException::class.java) { budget.reserveEntry() }
        assertEquals("entries",failure.dimension)
        assertEquals(1L,budget.entriesCharged)
    }

    @Test fun knownSizesCommitTogetherOrNeither() {
        val budget=budget(maxCompressed=100,maxDecompressed=5)
        val failure=assertThrows(ZimBodyScanBudgetExceededException::class.java) {
            budget.reserveKnownSizes(10,10)
        }
        assertEquals("decompressed bytes",failure.dimension)
        assertEquals(0L,budget.compressedBytesCharged)
        assertEquals(0L,budget.decompressedBytesCharged)
        budget.reserveKnownSizes(10,5)
        assertEquals(10L,budget.compressedBytesCharged)
        assertEquals(5L,budget.decompressedBytesCharged)
        budget.reserveKnownSizes(1,null)
        assertEquals(11L,budget.compressedBytesCharged)
        assertEquals(5L,budget.decompressedBytesCharged)
    }

    @Test fun streamedChargeRefusesTheChunkThatCrossesTheLimit() {
        val budget=budget(maxDecompressed=5)
        assertTrue(budget.tryChargeDecompressed(5))
        assertFalse(budget.tryChargeDecompressed(1))
        assertEquals(5L,budget.decompressedBytesCharged)
        assertEquals(0L,budget.decompressedRemaining())
    }

    @Test fun cancellationRefusesBeforeAnyCharge() {
        val cancelled=AtomicBoolean(true)
        val budget=budget(cancelled=cancelled)
        assertThrows(ZimBodyScanCancelledException::class.java) { budget.reserveEntry() }
        assertThrows(ZimBodyScanCancelledException::class.java) { budget.reserveKnownSizes(1,1) }
        assertEquals(0L,budget.entriesCharged)
        assertEquals(0L,budget.compressedBytesCharged)
        assertEquals(0L,budget.decompressedBytesCharged)
    }

    @Test fun negativeLimitsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { ZimBodyScanBudget(-1,0,0) }
        assertThrows(IllegalArgumentException::class.java) { ZimBodyScanBudget(0,-1,0) }
        assertThrows(IllegalArgumentException::class.java) { ZimBodyScanBudget(0,0,-1) }
    }

    // ---- budgeted blob reads ----

    @Test fun compressedBudgetRefusesBeforeTheBodyIsRead() {
        // Two-entry generated archive: one uncompressed cluster of 22 bytes at 256.
        val data=twoEntryArchive()
        val src=source(data)
        val budget=budget(maxCompressed=21)
        val failure=assertThrows(ZimBodyScanBudgetExceededException::class.java) {
            ZimCluster.readBlobWithProvenance(src,parsedHeader(data),directoryEntry(data,0),"kiwix.test","sha256:test",budget=budget)
        }
        assertEquals("compressed bytes",failure.dimension)
        assertEquals(0L,src.bodyBytes)
        assertEquals(0L,budget.compressedBytesCharged)
    }

    @Test fun uncompressedDecompressedBudgetRefusesSecondReadBeforeItsBody() {
        val data=twoEntryArchive()
        val src=source(data)
        val budget=budget(maxDecompressed=22)
        val header=parsedHeader(data)
        val first=ZimCluster.readBlobWithProvenance(src,header,directoryEntry(data,0),"kiwix.test","sha256:test",budget=budget)
        assertEquals("hello",String(first.bytes))
        assertEquals(22L,budget.decompressedBytesCharged)
        src.bodyBytes=0
        val failure=assertThrows(ZimBodyScanBudgetExceededException::class.java) {
            ZimCluster.readBlobWithProvenance(src,header,directoryEntry(data,1),"kiwix.test","sha256:test",budget=budget)
        }
        assertEquals("decompressed bytes",failure.dimension)
        assertEquals(0L,src.bodyBytes)
        assertEquals(22L,budget.decompressedBytesCharged)
        assertEquals(22L,budget.compressedBytesCharged)
    }

    @Test fun zstdStreamingRefusesBeforeRetainingTheCrossingChunk() {
        val compressed=hex("28b52ffd240d690000080000000d00000068656c6c6f49cf91d9")
        val data=archive(5,compressed)
        // The decompressed cluster is 13 bytes (8-byte offset table + "hello").
        val refusing=budget(maxDecompressed=12)
        val failure=assertThrows(ZimBodyScanBudgetExceededException::class.java) {
            ZimCluster.readBlobWithProvenance(source(data),header((257+compressed.size).toLong()),entry(),"kiwix.test","sha256:test",budget=refusing)
        }
        assertEquals("decompressed bytes",failure.dimension)
        assertEquals(0L,refusing.decompressedBytesCharged)
        val exact=budget(maxDecompressed=13)
        val read=ZimCluster.readBlobWithProvenance(source(data),header((257+compressed.size).toLong()),entry(),"kiwix.test","sha256:test",budget=exact)
        assertEquals("hello",String(read.bytes))
        assertEquals(13L,exact.decompressedBytesCharged)
        // Cumulative: the same budget refuses a second read of the same cluster.
        assertThrows(ZimBodyScanBudgetExceededException::class.java) {
            ZimCluster.readBlobWithProvenance(source(data),header((257+compressed.size).toLong()),entry(),"kiwix.test","sha256:test",budget=exact)
        }
        assertEquals(13L,exact.decompressedBytesCharged)
    }

    @Test fun xzStreamingRefusesBeforeRetainingTheCrossingChunk() {
        val compressed=hex("fd377a585a000004e6d6b44604c0110d2101160000000000000000008888cd6801000c080000000d00000068656c6c6f000000002fd93d46cd3f871700012d0d79931d7e1fb6f37d010000000004595a")
        val data=archive(4,compressed)
        val refusing=budget(maxDecompressed=12)
        assertThrows(ZimBodyScanBudgetExceededException::class.java) {
            ZimCluster.readBlobWithProvenance(source(data),header((257+compressed.size).toLong()),entry(),"kiwix.test","sha256:test",budget=refusing)
        }
        assertEquals(0L,refusing.decompressedBytesCharged)
    }

    @Test fun cancelledBudgetAbortsReadBeforeTheBodyIsRead() {
        val compressed=hex("28b52ffd240d690000080000000d00000068656c6c6f49cf91d9")
        val data=archive(5,compressed)
        val src=source(data)
        val budget=budget(cancelled=AtomicBoolean(true))
        assertThrows(ZimBodyScanCancelledException::class.java) {
            ZimCluster.readBlobWithProvenance(src,header((257+compressed.size).toLong()),entry(),"kiwix.test","sha256:test",budget=budget)
        }
        assertEquals(0L,src.bodyBytes)
        assertEquals(0L,budget.decompressedBytesCharged)
    }

    // ---- scanner seam ----

    @Test fun scanAccountingAndSourceRefs() {
        val data=twoEntryArchive()
        val budget=budget()
        val texts=mutableListOf<String>()
        val refs=mutableListOf<SourceRef>()
        val summary=ZimBodyScan.scan(source(data),parsedHeader(data),"kiwix.test","sha256:test",budget) { read ->
            texts.add(String(read.bytes)); refs.add(read.sourceRef)
        }
        assertEquals(listOf("hello","world"),texts)
        assertEquals(ZimBodyScanSummary(2,2,44,44),summary)
        assertEquals(
            listOf(
                SourceRef("kiwix.test","hello","sha256:test","cluster:0/blob:0"),
                SourceRef("kiwix.test","world","sha256:test","cluster:0/blob:1")
            ),refs
        )
    }

    @Test fun scanWithZeroEntryBudgetReadsNothing() {
        val data=twoEntryArchive()
        val src=source(data)
        var visited=0
        assertThrows(ZimBodyScanBudgetExceededException::class.java) {
            ZimBodyScan.scan(src,parsedHeader(data),"kiwix.test","sha256:test",budget(maxEntries=0)) { visited++ }
        }
        assertEquals(0,visited)
        assertEquals(0,src.readCalls)
    }

    @Test fun scanEntryBudgetRefusesBeforeReadingTheNextEntry() {
        val data=twoEntryArchive()
        val src=source(data)
        val texts=mutableListOf<String>()
        val budget=budget(maxEntries=1)
        val failure=assertThrows(ZimBodyScanBudgetExceededException::class.java) {
            ZimBodyScan.scan(src,parsedHeader(data),"kiwix.test","sha256:test",budget) { texts.add(String(it.bytes)) }
        }
        assertEquals("entries",failure.dimension)
        assertEquals(listOf("hello"),texts)
        assertEquals(1L,budget.entriesCharged)
        // Entry 1's URL pointer (offset 88) was never read.
        assertFalse(src.positions.contains(88L))
    }

    @Test fun scanCancellationByVisitorStopsBeforeTheNextEntry() {
        val data=twoEntryArchive()
        val cancelled=AtomicBoolean(false)
        val texts=mutableListOf<String>()
        val budget=budget(cancelled=cancelled)
        assertThrows(ZimBodyScanCancelledException::class.java) {
            ZimBodyScan.scan(source(data),parsedHeader(data),"kiwix.test","sha256:test",budget) {
                texts.add(String(it.bytes)); cancelled.set(true)
            }
        }
        assertEquals(listOf("hello"),texts)
        assertEquals(1L,budget.entriesCharged)
    }

    @Test fun scanProgressIsMonotonicBoundedAndMatchesSummary() {
        val data=twoEntryArchive()
        val snapshots=mutableListOf<ZimBodyScanProgress>()
        val summary=ZimBodyScan.scan(
            source(data),parsedHeader(data),"kiwix.test","sha256:test",budget(),
            onProgress={ snapshots.add(it) }
        ) { }
        // At most one snapshot per directory entry, carrying charged counters only.
        assertTrue(snapshots.size in 1..2)
        assertEquals(2L,snapshots.last().totalEntries)
        for (index in 1 until snapshots.size) {
            val previous=snapshots[index-1]
            val current=snapshots[index]
            assertTrue(current.entriesScanned>=previous.entriesScanned)
            assertTrue(current.contentBlobsVisited>=previous.contentBlobsVisited)
            assertTrue(current.compressedBytesCharged>=previous.compressedBytesCharged)
            assertTrue(current.decompressedBytesCharged>=previous.decompressedBytesCharged)
        }
        val last=snapshots.last()
        assertEquals(summary.entriesScanned,last.entriesScanned)
        assertEquals(summary.contentBlobsVisited,last.contentBlobsVisited)
        assertEquals(summary.compressedBytesCharged,last.compressedBytesCharged)
        assertEquals(summary.decompressedBytesCharged,last.decompressedBytesCharged)
        assertTrue(snapshots.all { it.entriesScanned<=it.totalEntries })
    }

    @Test fun scanProgressCallbackCancellationStopsBeforeNextEntry() {
        val data=twoEntryArchive()
        val cancelled=AtomicBoolean(false)
        val texts=mutableListOf<String>()
        assertThrows(ZimBodyScanCancelledException::class.java) {
            ZimBodyScan.scan(
                source(data),parsedHeader(data),"kiwix.test","sha256:test",budget(cancelled=cancelled),
                onProgress={ if(it.entriesScanned>=1L) cancelled.set(true) }
            ) { texts.add(String(it.bytes)) }
        }
        assertEquals(listOf("hello"),texts)
    }

    @Test fun scanThroughBoundArchivePreservesExactFingerprintSha() {
        val data=twoEntryArchive()
        val expectedSha=MessageDigest.getInstance("SHA-256").digest(data)
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        val texts=mutableListOf<String>()
        val refs=mutableListOf<SourceRef>()
        val summary=BoundZimArchive.open(source(data)).let { bound ->
            assertEquals(expectedSha,bound.fingerprint.sha256)
            ZimBodyScan.scan(bound,bound.header,"zim.testbound",bound.fingerprint.sha256,budget()) { read ->
                texts.add(String(read.bytes)); refs.add(read.sourceRef)
            }
        }
        assertEquals(listOf("hello","world"),texts)
        assertEquals(ZimBodyScanSummary(2,2,44,44),summary)
        assertTrue(refs.all { it.packageId=="zim.testbound" && it.revision==expectedSha })
    }

    // ---- generated fixtures ----

    private fun parsedHeader(data:ByteArray):ZimHeader=ZimHeader.parse(data.copyOfRange(0,80))

    private fun directoryEntry(data:ByteArray,index:Long):ZimEntry=
        ZimDirectory.readEntry(source(data),parsedHeader(data),index)

    /** Valid 400-byte ZIM: two content entries in one uncompressed cluster at 256. */
    private fun twoEntryArchive():ByteArray {
        val data=ByteArray(400)
        val b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(0,0x044d495a); b.putShort(4,6); b.putShort(6,0)
        b.putInt(24,2); b.putInt(28,1)
        b.putLong(32,80); b.putLong(40,-1); b.putLong(48,96); b.putLong(56,104); b.putLong(72,279)
        b.putLong(80,300); b.putLong(88,340)
        b.putLong(96,256)
        data[256]=1
        b.putInt(257,12); b.putInt(261,17); b.putInt(265,22)
        "hello".toByteArray().copyInto(data,269)
        "world".toByteArray().copyInto(data,274)
        record(data,300,0,"hello","Hello")
        record(data,340,1,"world","World")
        return data
    }

    private fun record(data:ByteArray,at:Int,blob:Int,path:String,title:String) {
        val b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(at,0)
        data[at+2]=0; data[at+3]='C'.code.toByte()
        b.putInt(at+8,0); b.putInt(at+12,blob)
        path.toByteArray().copyInto(data,at+16)
        title.toByteArray().copyInto(data,at+16+path.length+1)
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
