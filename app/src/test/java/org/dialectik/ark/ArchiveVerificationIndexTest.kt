package org.dialectik.ark

import java.io.File
import java.io.RandomAccessFile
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

 @Test fun corruptTrailingAndDeletedIndexesAreRejectedAndCanBeRecreated() {
  val root=storage.root
  val fingerprint=ArchiveFingerprint(10,"f".repeat(64))
  val hashes=List(1) { ByteArray(32) { 7 } }
  assertTrue(ArchiveVerificationIndex.store(root,fingerprint,hashes))
  val file=File(root,"archive-verification/"+fingerprint.sha256+".idx")
  val bytes=file.readBytes()
  file.writeBytes(bytes.copyOf().also { it[0]=(it[0].toInt() xor 0xff).toByte() })
  assertNull(ArchiveVerificationIndex.load(root,fingerprint))
  assertTrue(ArchiveVerificationIndex.store(root,fingerprint,hashes))
  assertNotNull(ArchiveVerificationIndex.load(root,fingerprint))
  file.writeBytes(file.readBytes()+"trailing".toByteArray())
  assertNull(ArchiveVerificationIndex.load(root,fingerprint))
  assertTrue(ArchiveVerificationIndex.delete(root,fingerprint))
  assertNull(ArchiveVerificationIndex.load(root,fingerprint))
  assertTrue(ArchiveVerificationIndex.store(root,fingerprint,hashes))
  assertEquals(1,ArchiveVerificationIndex.load(root,fingerprint)?.size)
 }

 @Test fun withVerifiedArchiveRecoversStaleIndexButRejectsChangedContent() {
  val root=storage.root
  val file=storage.newFile("recover.zim")
  val original=ByteArray(1024*1024+9) { (it%239).toByte() }
  file.writeBytes(original)
  fun <T> readFile(read:(RandomAccessSource)->T):T = RandomAccessFile(file,"r").use { input ->
   read(RandomAccessSource { position,buffer ->
    input.seek(position);input.read(buffer)
   })
  }
  val fingerprint=readFile { source -> BoundZimArchive.open(source).fingerprint }
  val hashes=readFile { source -> BoundZimArchive.open(source,fingerprint).chunkHashesSnapshot() }
  assertTrue(ArchiveVerificationIndex.store(root,fingerprint,hashes))
  val stale=checkNotNull(ArchiveVerificationIndex.load(root,fingerprint)).map { it.copyOf() }.toMutableList()
  stale[1][0]=(stale[1][0].toInt() xor 0x5a).toByte()
  assertTrue(ArchiveVerificationIndex.store(root,fingerprint,stale))
  readFile { source ->
   withVerifiedArchive(root,source,fingerprint) { bound ->
    assertEquals(1,bound.read(1024*1024+1,ByteArray(1)))
   }
  }
  val rebuilt=checkNotNull(ArchiveVerificationIndex.load(root,fingerprint))
  assertArrayEquals(hashes[1],rebuilt[1])

  file.writeBytes(original.copyOf().also { it[0]=(it[0].toInt() xor 0x01).toByte() })
  readFile { source ->
   assertThrows(IllegalArgumentException::class.java) {
    withVerifiedArchive(root,source,fingerprint) { bound -> bound.read(0,ByteArray(1)) }
   }
  }
  assertNull(ArchiveVerificationIndex.load(root,fingerprint))

  file.writeBytes(original)
  readFile { source ->
   withVerifiedArchive(root,source,fingerprint) { bound ->
    assertEquals(1,bound.read(1024*1024+1,ByteArray(1)))
   }
  }
  assertNotNull(ArchiveVerificationIndex.load(root,fingerprint))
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
