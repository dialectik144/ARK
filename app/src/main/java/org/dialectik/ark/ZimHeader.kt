package org.dialectik.ark

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ZimHeader(
    val major:Int,
    val minor:Int,
    val entries:Long,
    val clusters:Long = 0,
    val urlPointerPosition:Long = 0,
    val titlePointerPosition:Long = 0,
    val clusterPointerPosition:Long = 0,
    val mimeListPosition:Long = 0,
    val checksumPosition:Long = 0,
    val archiveId:String = "unknown"
) {
    val format:String get() = "$major.$minor"

    /**
     * Modern archives (ZIM 6.x written by current libzim) store no legacy title pointer table:
     * the header field holds all ones and titles are listed in `X/listing/titleOrdered/v1`.
     */
    val hasLegacyTitleTable:Boolean get() = titlePointerPosition!=ABSENT_POSITION

    companion object {
        const val ABSENT_POSITION:Long = -1L
        fun parse(bytes:ByteArray):ZimHeader {
            require(bytes.size==80) { "Incomplete or oversized header" }
            val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(b.getInt(0)==0x044d495a) { "Not a recognised ZIM header" }
            return ZimHeader(
                major=b.getShort(4).toInt() and 65535,
                minor=b.getShort(6).toInt() and 65535,
                entries=u32(b,24),
                clusters=u32(b,28),
                urlPointerPosition=u64(b,32),
                titlePointerPosition=u64(b,40),
                clusterPointerPosition=u64(b,48),
                mimeListPosition=u64(b,56),
                checksumPosition=u64(b,72),
                archiveId=bytes.copyOfRange(8,24).joinToString("") { "%02x".format(it.toInt() and 255) }
            )
        }
        private fun u32(b:ByteBuffer, offset:Int):Long = b.getInt(offset).toLong() and 0xffffffffL
        private fun u64(b:ByteBuffer, offset:Int):Long = b.getLong(offset)
    }
}
