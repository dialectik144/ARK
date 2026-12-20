package org.dialectik.ark
import org.junit.Test
import org.junit.Assert.*
class PackageIntegrityTest {
 private val bytes="abc".toByteArray()
 private val hash="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
 @Test fun valid() { assertEquals(IntegrityResult.MATCH,PackageIntegrity.verify(bytes.inputStream(),3,hash)) }
 @Test fun truncated() { assertEquals(IntegrityResult.SIZE_MISMATCH,PackageIntegrity.verify(bytes.inputStream(),4,hash)) }
 @Test fun oversized() { assertEquals(IntegrityResult.SIZE_MISMATCH,PackageIntegrity.verify(bytes.inputStream(),2,hash)) }
 @Test fun changed() { assertEquals(IntegrityResult.HASH_MISMATCH,PackageIntegrity.verify("abd".byteInputStream(),3,hash)) }
 @Test fun cancelled() { assertEquals(IntegrityResult.CANCELLED,PackageIntegrity.verify(bytes.inputStream(),3,hash){true}) }
 @Test fun invalid() { assertEquals(IntegrityResult.INVALID_EXPECTATION,PackageIntegrity.verify(bytes.inputStream(),3,"bad")) }
 @Test fun completedDownloadSizeIsCheckedOnlyAgainstExactMetadata() {
  assertEquals(DownloadSizeState.UNKNOWN,downloadSizeState(null,123))
  assertEquals(DownloadSizeState.UNKNOWN,downloadSizeState(123,null))
  assertEquals(DownloadSizeState.UNKNOWN,downloadSizeState(0,0))
  assertEquals(DownloadSizeState.UNKNOWN,downloadSizeState(123,-1))
  assertEquals(DownloadSizeState.MATCHES,downloadSizeState(123,123))
  assertEquals(DownloadSizeState.MISMATCH,downloadSizeState(123,122))
  assertEquals(DownloadSizeState.MISMATCH,downloadSizeState(123,124))
 }
 @Test fun hashOnlyVerificationRecordsTheMeasuredSize() {
  val check=verifyHash(bytes.inputStream(),hash)
  assertEquals(IntegrityResult.MATCH,check.result)
  assertEquals(3,check.bytes)
  assertEquals(IntegrityResult.HASH_MISMATCH,verifyHash("abd".byteInputStream(),hash).result)
  assertEquals(IntegrityResult.INVALID_EXPECTATION,verifyHash(bytes.inputStream(),"bad").result)
  assertEquals(IntegrityResult.CANCELLED,verifyHash(bytes.inputStream(),hash){true}.result)
 }
}
