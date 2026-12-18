package org.dialectik.ark

/**
 * Small, platform-neutral boundary for probing a ZIM without loading it into memory.
 * A future Android FileChannel/SAF adapter can implement this interface.
 */
fun interface RandomAccessSource {
    fun read(position:Long, destination:ByteArray):Int
}

data class ZimAccessReport(
    val header:ZimHeader,
    val randomAccess:Boolean,
    val offsetsInRange:Boolean,
    val reason:String
)

object ZimArchiveProbe {
    private const val HEADER_BYTES = 80
    fun probe(source:RandomAccessSource, length:Long? = null):ZimAccessReport {
        val bytes=ByteArray(HEADER_BYTES)
        val count=source.read(0,bytes)
        require(count==HEADER_BYTES) { "Incomplete ZIM header" }
        val header=ZimHeader.parse(bytes)
        val offsets=listOf(header.urlPointerPosition,header.titlePointerPosition,header.clusterPointerPosition,header.mimeListPosition)
        val inRange=offsets.all { it>=0 && (length==null || it<length) }
        return ZimAccessReport(
            header=header,
            randomAccess=true,
            offsetsInRange=inRange,
            reason=when {
                !inRange -> "One or more directory offsets are outside the reported file."
                else -> "Header and directory offsets are readable."
            }
        )
    }
}
