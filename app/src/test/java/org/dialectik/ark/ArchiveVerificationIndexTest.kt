package org.dialectik.ark

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveVerificationIndexTest {
 @get:Rule val storage=TemporaryFolder()

 @Test fun roundTripsOnlyForTheExactFingerprint() {
  val root=storage.root
  val fingerprint=ArchiveFingerprint(1024*1024L+1,"a".repeat(64))
  val hashes=List(2) { index -> ByteArray(32) { (index+it).toByte() } }
  assertNull(ArchiveVerificationIndex.load(root,fingerprint))
  assertTrue(ArchiveVerificationIndex.store(root,fingerprint,hashes))
  val loaded=checkNotNull(ArchiveVerificationIndex.load(root,fingerprint))
  assertEquals(2,loaded.size)
  assertArrayEquals(hashes[0],loaded[0])
  assertArrayEquals(hashes[1],loaded[1])
  assertNull(ArchiveVerificationIndex.load(root,ArchiveFingerprint(fingerprint.bytes,"b".repeat(64))))
  assertNull(ArchiveVerificationIndex.load(root,ArchiveFingerprint(fingerprint.bytes+1,fingerprint.sha256)))
 }

 @Test fun rejectsWrongChunkCountAndTruncatedIndex() {
  val root=storage.root
  val fingerprint=ArchiveFingerprint(1024*1024L*2,"c".repeat(64))
  assertFalse(ArchiveVerificationIndex.store(root,fingerprint,listOf(ByteArray(32))))
  assertTrue(ArchiveVerificationIndex.store(root,fingerprint,List(2) { ByteArray(32) }))
  val file=File(root,"archive-verification/"+fingerprint.sha256+".idx")
  file.writeBytes(file.readBytes().copyOf(file.length().toInt()-5))
  assertNull(ArchiveVerificationIndex.load(root,fingerprint))
 }

 @Test fun deleteRemovesOnlyThatContentIdentity() {
  val root=storage.root
  val first=ArchiveFingerprint(10,"d".repeat(64))
  val second=ArchiveFingerprint(10,"e".repeat(64))
  assertTrue(ArchiveVerificationIndex.store(root,first,List(1) { ByteArray(32) }))
  assertTrue(ArchiveVerificationIndex.store(root,second,List(1) { ByteArray(32) }))
  assertTrue(ArchiveVerificationIndex.delete(root,first))
  assertNull(ArchiveVerificationIndex.load(root,first))
  assertNotNull(ArchiveVerificationIndex.load(root,second))
 }
}
