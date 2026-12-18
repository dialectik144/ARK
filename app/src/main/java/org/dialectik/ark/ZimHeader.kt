package org.dialectik.ark
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ZimHeader(val major:Int,val minor:Int,val entries:Long) {
 val format:String get() = "$major.$minor"
 companion object {
  fun parse(bytes:ByteArray):ZimHeader {
   require(bytes.size==80) { "Incomplete or oversized header" }
   val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
   require(b.getInt(0)==0x044d495a) { "Not a recognised ZIM header" }
   return ZimHeader(b.getShort(4).toInt() and 65535,b.getShort(6).toInt() and 65535,b.getInt(24).toLong() and 0xffffffffL)
  }
 }
}
