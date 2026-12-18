package org.dialectik.ark

/**
 * Small, platform-neutral boundary for probing a ZIM without loading it into memory.
 * A future reader can reuse this parser while adding directory lookup and decoding.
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
    private const val HEADER_BYTES = 80L
    private const val POINTER_BYTES = 8L

    fun probe(source:RandomAccessSource, length:Long? = null):ZimAccessReport {
        val bytes=ByteArray(HEADER_BYTES.toInt())
        val count=source.read(0,bytes)
        require(count==HEADER_BYTES.toInt()) { "Incomplete ZIM header" }
        val header=ZimHeader.parse(bytes)
        val tables=listOf(
            header.urlPointerPosition to tableBytes(header.entries),
            header.titlePointerPosition to tableBytes(header.entries),
            header.clusterPointerPosition to tableBytes(header.clusters)
        )
        val offsetsValid=tables.all { (start, size) -> start>=HEADER_BYTES && size!=null && fits(start,size,length) } &&
            header.mimeListPosition>=HEADER_BYTES && (length==null || header.mimeListPosition<length)
        return ZimAccessReport(
            header=header,
            randomAccess=true,
            offsetsInRange=offsetsValid,
            reason=when {
                !offsetsValid -> "The archive directory is incomplete or outside the reported file."
                else -> "Archive header and directory tables are structurally readable."
            }
        )
    }

    private fun tableBytes(count:Long):Long? =
        if(count<0 || count>Long.MAX_VALUE/POINTER_BYTES) null else count*POINTER_BYTES

    private fun fits(start:Long, size:Long, length:Long?):Boolean {
        if(start<0 || size<0) return false
        if(length==null) return true
        return start<=length && size<=length-start
    }
}
