package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Bounded reader for uncompressed ZIM clusters. Compressed codecs are rejected
 * explicitly until they are provided by a reviewed native implementation.
 */
object ZimCluster {
    private const val POINTER_BYTES=8L
    private const val INFO_BYTES=1L
    private const val MAX_BLOB_BYTES=2*1024*1024

    fun readBlob(source:RandomAccessSource, header:ZimHeader, entry:ZimEntry):ByteArray {
        require(entry.kind==ZimEntryKind.CONTENT) { "Only content entries have data." }
        val cluster=entry.cluster ?: error("Content entry has no cluster.")
        val blob=entry.blob ?: error("Content entry has no blob.")
        require(cluster<header.clusters) { "Entry points outside the archive clusters." }
        val clusterPointer=readU64(source,checkedAdd(header.clusterPointerPosition,checkedMultiply(cluster,POINTER_BYTES)))
        require(clusterPointer>=0) { "Cluster offset is unsupported." }
        val info=ByteArray(1)
        require(source.read(clusterPointer,info)==1) { "Could not read cluster information." }
        val compression=info[0].toInt() and 0x0f
        require(compression==0) { compressionMessage(compression) }
        val width=if((info[0].toInt() and 0x10)!=0) 8 else 4
        val first=readOffset(source,clusterPointer+INFO_BYTES,width)
        require(first>=2L*width && first%width==0L) { "Cluster offset table is invalid." }
        require(first<=65536L*width) { "Cluster has too many items for this preview." }
        val table=ByteArray(first.toInt())
        require(source.read(clusterPointer+INFO_BYTES,table)==table.size) { "Could not read cluster offsets." }
        val offsets=(0 until (first/width).toInt()).map { offsetFrom(table,it*width,width) }
        require(blob>=0 && blob+1<offsets.size) { "Entry points outside this cluster." }
        val start=offsets[blob.toInt()]
        val end=offsets[blob.toInt()+1]
        require(end>=start) { "Cluster offsets are not ordered." }
        val bytes=end-start
        require(bytes<=MAX_BLOB_BYTES) { "Entry is larger than the safe preview limit." }
        val result=ByteArray(bytes.toInt())
        require(source.read(clusterPointer+INFO_BYTES+start,result)==result.size) { "Could not read complete entry data." }
        return result
    }

    private fun compressionMessage(code:Int):String = when(code) {
        1 -> "This entry uses zlib compression, which is not enabled yet."
        2 -> "This entry uses bzip2 compression, which is not enabled yet."
        4 -> "This entry uses LZMA compression, which is not enabled yet."
        5 -> "This entry uses zstd compression, which is not enabled yet."
        else -> "This entry uses an unsupported compression method."
    }
    private fun readU64(source:RandomAccessSource,position:Long):Long {
        val bytes=ByteArray(8); require(source.read(position,bytes)==8) { "Could not read archive pointer." }
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).long
    }
    private fun readOffset(source:RandomAccessSource,position:Long,width:Int):Long {
        val bytes=ByteArray(width); require(source.read(position,bytes)==width) { "Could not read cluster offset." }
        return offsetFrom(bytes,0,width)
    }
    private fun offsetFrom(bytes:ByteArray,index:Int,width:Int):Long =
        ByteBuffer.wrap(bytes,index,width).order(ByteOrder.LITTLE_ENDIAN).let { if(width==8) it.long else it.int.toLong() and 0xffffffffL }
    private fun checkedAdd(a:Long,b:Long):Long = try { Math.addExact(a,b) } catch(_:ArithmeticException) { error("Archive offset is too large.") }
    private fun checkedMultiply(a:Long,b:Long):Long = try { Math.multiplyExact(a,b) } catch(_:ArithmeticException) { error("Archive offset is too large.") }
}
