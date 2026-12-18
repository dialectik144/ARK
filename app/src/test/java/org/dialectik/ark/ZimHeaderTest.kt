package org.dialectik.ark
import org.junit.Test
import org.junit.Assert.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ZimHeaderTest {
 private fun fixture():ByteArray = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN).apply {
  putInt(0,0x044d495a); putShort(4,6.toShort()); putShort(6,1.toShort()); for(i in 8 until 24) put(i,i.toByte()); putInt(24,-1); putLong(72,123456789L)
 }.array()
 @Test fun readsUnsignedCountAndVersion() {
  val h=ZimHeader.parse(fixture()); assertEquals("6.1",h.format); assertEquals(4294967295L,h.entries); assertEquals(123456789L,h.checksumPosition); assertEquals("08090a0b0c0d0e0f1011121314151617",h.archiveId)
 }
 @Test(expected=IllegalArgumentException::class) fun rejectsTruncated() { ZimHeader.parse(ByteArray(79)) }
 @Test(expected=IllegalArgumentException::class) fun rejectsWrongMagic() { ZimHeader.parse(ByteArray(80)) }
 @Test(expected=IllegalArgumentException::class) fun rejectsOversized() { ZimHeader.parse(ByteArray(81)) }
}
