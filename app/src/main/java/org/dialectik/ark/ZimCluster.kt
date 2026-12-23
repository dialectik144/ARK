package org.dialectik.ark

import com.github.luben.zstd.ZstdInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.tukaani.xz.MemoryLimitException
import org.tukaani.xz.XZInputStream

data class ZimBlobRead(val bytes:ByteArray,val sourceRef:SourceRef,val compression:Int) {
    private fun identityPart(value:String):String = value.length.toString()+":"+value
    private fun nullableIdentityPart(value:String?):String = if(value==null) "N" else "S"+identityPart(value)
    fun evidenceItem(text:String):EvidenceItem = EvidenceItem(
        id="zim|"+listOf(
            identityPart(sourceRef.packageId),
            identityPart(sourceRef.documentId),
            identityPart(sourceRef.revision),
            nullableIdentityPart(sourceRef.spanId)
        ).joinToString("|"),
        text=text,
        source=sourceRef,
        relevanceScore=1.0,
        selectionReason="Direct deterministic archive entry read"
    )
}

object ZimCluster {
    private const val MAX_COMPRESSED_CLUSTER=32*1024*1024
    private const val MAX_DECOMPRESSED_CLUSTER=64*1024*1024
    private const val MAX_XZ_MEMORY_KIB=128*1024
    private const val MAX_ZSTD_WINDOW_LOG=27

    fun readBlob(source:RandomAccessSource,header:ZimHeader,entry:ZimEntry,progress:((Long,Long)->Unit)?=null):ByteArray =
        readBlobWithProvenance(source,header,entry,"unregistered","unknown",progress).bytes

    fun readBlobWithProvenance(
        source:RandomAccessSource,
        header:ZimHeader,
        entry:ZimEntry,
        packageId:String,
        revision:String,
        progress:((Long,Long)->Unit)?=null,
        budget:ZimBodyScanBudget?=null
    ):ZimBlobRead {
        budget?.checkActive()
        require(entry.kind==ZimEntryKind.CONTENT) { "Entry is not content" }
        val clusterIndex=entry.cluster ?: error("Content entry has no cluster")
        val blobIndex=entry.blob ?: error("Content entry has no blob")
        require(clusterIndex in 0 until header.clusters) { "Cluster index is outside the archive" }
        val start=readU64(source,header.clusterPointerPosition+clusterIndex*8)
        val end=clusterEnd(source,header,clusterIndex,start)
        require(end>start+1) { "Cluster boundary is invalid" }
        val info=readExact(source,start,1)[0].toInt() and 0xff
        val compression=info and 0x0f
        val extended=(info and 0x10)!=0
        val bodyLength=end-start-1
        require(bodyLength in 1..MAX_COMPRESSED_CLUSTER.toLong()) { "Compressed cluster exceeds ARK's current safety bound" }
        // The cluster extent is known before any body byte is read, so a
        // budget refuses here, before the body is materialized. For an
        // uncompressed cluster the decompressed size is the same extent.
        if(budget!=null) {
            budget.reserveKnownSizes(bodyLength,if(compression==1) bodyLength else null)
        }
        val body=readExact(source,start+1,bodyLength.toInt(),budget)
        val cluster=when(compression) {
            1 -> body
            2 -> error("Legacy ZIM zip compression (type 2) is not supported")
            3 -> error("Legacy ZIM bzip2 compression (type 3) is not supported")
            4 -> try {
                decompressBounded(XZInputStream(ByteArrayInputStream(body),MAX_XZ_MEMORY_KIB),progress,budget)
            } catch(e:MemoryLimitException) {
                throw IllegalArgumentException("XZ decompressor memory exceeds ARK's "+MAX_XZ_MEMORY_KIB/1024+" MiB safety bound.",e)
            }
            5 -> try {
                decompressBounded(ZstdInputStream(ByteArrayInputStream(body)).setLongMax(MAX_ZSTD_WINDOW_LOG),progress,budget)
            } catch(e:com.github.luben.zstd.ZstdIOException) {
                if(e.message?.contains("too much memory",ignoreCase=true)==true)
                    throw IllegalArgumentException("Zstandard frame window exceeds ARK's bounded decode window.",e)
                throw e
            }
            else -> error("Unsupported ZIM cluster compression type "+compression)
        }
        val blob=extractBlob(cluster,blobIndex,if(extended) 8 else 4)
        val ref=SourceRef(packageId,entry.path.ifBlank { "entry-"+entry.index },revision,"cluster:"+clusterIndex+"/blob:"+blobIndex)
        return ZimBlobRead(blob,ref,compression)
    }
    /**
     * Absolute file position and length of a blob stored in an uncompressed, non-extended cluster,
     * so very large index blobs can be read by position instead of being loaded whole.
     */
    fun uncompressedBlobSpan(source:RandomAccessSource,header:ZimHeader,entry:ZimEntry):Pair<Long,Long>? {
        val clusterIndex=entry.cluster ?: return null
        val blobIndex=entry.blob ?: return null
        require(clusterIndex in 0 until header.clusters) { "Cluster index is outside the archive" }
        val start=readU64(source,header.clusterPointerPosition+clusterIndex*8)
        val info=readExact(source,start,1)[0].toInt() and 0xff
        if((info and 0x0f)!=1 || (info and 0x10)!=0) return null
        val end=clusterEnd(source,header,clusterIndex,start)
        val offsets=readExact(source,start+1,8*1).let { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN) }
        val first=offsets.int.toLong() and 0xffffffffL
        require(first>=8 && first%4==0L && start+1+first<=end) { "Invalid first blob offset" }
        require(blobIndex in 0 until first/4-1) { "Blob index is outside the cluster" }
        val pair=ByteBuffer.wrap(readExact(source,start+1+blobIndex*4,8)).order(ByteOrder.LITTLE_ENDIAN)
        val a=pair.int.toLong() and 0xffffffffL
        val b=pair.int.toLong() and 0xffffffffL
        require(a in first..b && start+1+b<=end) { "Invalid blob bounds" }
        return (start+1+a) to (b-a)
    }

    private fun clusterEnd(source:RandomAccessSource,header:ZimHeader,index:Long,start:Long):Long {
        if(index+1<header.clusters) return readU64(source,header.clusterPointerPosition+(index+1)*8)
        require(header.checksumPosition>start) { "Last cluster boundary is unavailable" }
        return header.checksumPosition
    }

    private fun decompressBounded(
        input:java.io.InputStream,
        progress:((Long,Long)->Unit)?=null,
        budget:ZimBodyScanBudget?=null
    ):ByteArray {
        input.use { stream ->
            val out=ByteArrayOutputStream()
            val buffer=ByteArray(32*1024)
            var total=0
            while(true) {
                if(Thread.currentThread().isInterrupted) throw IOException("Cluster decompression interrupted.")
                budget?.checkActive()
                // With a budget, never ask the decoder to produce more than
                // the remaining budget plus the single byte that proves the
                // limit is crossed, and refuse before writing that chunk.
                val cap=if(budget==null) buffer.size else {
                    val remaining=budget.decompressedRemaining()
                    if(remaining>=buffer.size.toLong()) buffer.size else (remaining+1).toInt()
                }
                val n=stream.read(buffer,0,cap)
                if(n<0) break
                if(n==0) throw IOException("Compressed cluster made no progress")
                total+=n
                require(total<=MAX_DECOMPRESSED_CLUSTER) { "Decompressed cluster exceeds ARK's current safety bound" }
                if(budget!=null && !budget.tryChargeDecompressed(n.toLong())) {
                    throw ZimBodyScanBudgetExceededException(
                        "decompressed bytes",budget.maxDecompressedBytes,budget.decompressedBytesCharged,n.toLong()
                    )
                }
                out.write(buffer,0,n)
                progress?.invoke(total.toLong(),MAX_DECOMPRESSED_CLUSTER.toLong())
            }
            return out.toByteArray()
        }
    }

    internal fun extractBlob(cluster:ByteArray,blobIndex:Long,offsetWidth:Int):ByteArray {
        require(offsetWidth==4 || offsetWidth==8)
        require(cluster.size>=offsetWidth*2) { "Cluster offset table is truncated" }
        val first=readOffset(cluster,0,offsetWidth)
        require(first>=offsetWidth*2L && first<=cluster.size) { "Invalid first blob offset" }
        require(first%offsetWidth==0L) { "Blob offset table is misaligned" }
        val count=first/offsetWidth-1
        require(blobIndex in 0 until count) { "Blob index is outside the cluster" }
        val a=readOffset(cluster,(blobIndex*offsetWidth).toInt(),offsetWidth)
        val b=readOffset(cluster,((blobIndex+1)*offsetWidth).toInt(),offsetWidth)
        require(a in first..b && b<=cluster.size) { "Invalid blob bounds" }
        return cluster.copyOfRange(a.toInt(),b.toInt())
    }

    private fun readOffset(bytes:ByteArray,at:Int,width:Int):Long {
        require(at>=0 && at+width<=bytes.size)
        val b=ByteBuffer.wrap(bytes,at,width).order(ByteOrder.LITTLE_ENDIAN)
        return if(width==4) b.int.toLong() and 0xffffffffL else b.long
    }
    private fun readU64(source:RandomAccessSource,position:Long):Long =
        ByteBuffer.wrap(readExact(source,position,8)).order(ByteOrder.LITTLE_ENDIAN).long
    private fun readExact(
        source:RandomAccessSource,
        position:Long,
        size:Int,
        budget:ZimBodyScanBudget?=null
    ):ByteArray {
        val out=ByteArray(size); var done=0
        while(done<size) {
            budget?.checkActive()
            val part=ByteArray(size-done)
            val n=source.read(position+done,part)
            require(n>0) { "Unexpected end of archive" }
            part.copyInto(out,done,0,n); done+=n
        }
        return out
    }
}
