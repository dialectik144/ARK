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
    private const val TITLE_POINTER_BYTES = 4L

    fun probe(source:RandomAccessSource, length:Long? = null):ZimAccessReport {
        val bytes=ByteArray(HEADER_BYTES.toInt())
        val count=source.read(0,bytes)
        require(count==HEADER_BYTES.toInt()) { "Incomplete ZIM header" }
        val header=ZimHeader.parse(bytes)
        val tables=listOfNotNull(
            header.urlPointerPosition to tableBytes(header.entries,POINTER_BYTES),
            (header.titlePointerPosition to tableBytes(header.entries,TITLE_POINTER_BYTES)).takeIf { header.hasLegacyTitleTable },
            header.clusterPointerPosition to tableBytes(header.clusters,POINTER_BYTES)
        )
        val checksum=header.checksumPosition
        val trailerValid=checksum<=0 || (
            (length==null || fits(checksum,16,length)) && checksum>=HEADER_BYTES &&
            header.mimeListPosition<=checksum &&
            tables.all { (start, size) -> size!=null && fits(start,size,checksum) })
        val offsetsValid=tables.all { (start, size) -> start>=HEADER_BYTES && size!=null && fits(start,size,length) } &&
            header.mimeListPosition>=HEADER_BYTES && (length==null || header.mimeListPosition<length) &&
            trailerValid
        return ZimAccessReport(
            header=header,
            randomAccess=true,
            offsetsInRange=offsetsValid,
            reason=when {
                !offsetsValid -> "The archive directory is incomplete or outside the reported file "+
                    "(file length ${length ?: "unknown"} bytes; URL table ${header.urlPointerPosition}; "+
                    "cluster table ${header.clusterPointerPosition}; MIME list ${header.mimeListPosition}; "+
                    "checksum ${header.checksumPosition}). The download may be incomplete."
                else -> "Archive header and directory tables are structurally readable."
            }
        )
    }

    private fun tableBytes(count:Long,width:Long):Long? =
        if(count<0 || count>Long.MAX_VALUE/width) null else count*width

    private fun fits(start:Long, size:Long, length:Long?):Boolean {
        if(start<0 || size<0) return false
        if(length==null) return true
        return start<=length && size<=length-start
    }
}
