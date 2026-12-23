package org.dialectik.ark

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BoundZimArchiveTest {
 @get:Rule val storage=TemporaryFolder()

 @Test fun sameUriAndSameHeaderCannotLendProvenanceToReplacementBytes() {
  val fixture=checkNotNull(javaClass.classLoader?.getResource("official-openzim-small.zim"))
  val file=storage.newFile("installed.zim")
  val bytes=fixture.openStream().use { it.readBytes() }
  file.writeBytes(bytes)
  val uri=file.toURI()
  val (fingerprint,archiveId)=readFile(file) { source ->
   val installed=BoundZimArchive.open(source)
   installed.fingerprint to installed.header.archiveId
  }
  val savedBinding=ArchiveFingerprint(fingerprint.bytes,fingerprint.sha256)
  val packageId="zim."+archiveId
  val verifiedRead=readFile(File(uri)) { source ->
   val bound=BoundZimArchive.open(source,savedBinding)
   val header=bound.header
   val entry=ZimDirectory.preview(bound,header,1).single()
   ZimCluster.readBlobWithProvenance(bound,header,entry,packageId,bound.fingerprint.sha256)
  }
  assertEquals(packageId,verifiedRead.sourceRef.packageId)
  assertEquals(fingerprint.sha256,verifiedRead.sourceRef.revision)

  // Preserve length and all ZIM identity/header fields.
  val pathOffset=bytes.toString(Charsets.ISO_8859_1).indexOf("favicon.png")
  assertTrue(pathOffset>80)
  bytes[pathOffset]='g'.code.toByte()
  file.writeBytes(bytes)
  readFile(File(uri)) { source ->
   val header=ZimArchiveProbe.probe(source,bytes.size.toLong()).header
   assertEquals(archiveId,header.archiveId)
   assertEquals("gavicon.png",ZimDirectory.preview(source,header,1).single().path)
   val selection=ExactEvidenceSelector.select("entry",listOf(ExactEvidenceArchive("Installed") {
    BoundZimArchive.open(source,savedBinding)
    error("Replacement passed the installed-content gate.")
   }))
   assertEquals(RetrievalCompleteness.UNAVAILABLE,selection.retrievalCompleteness)
   assertTrue(selection.bundle.evidence.isEmpty())
   assertEquals(BoundZimArchive.REVALIDATION_REQUIRED,(selection.outcomes.single() as ArchiveEvidenceOutcome.Unavailable).reason)
  }
 }

 @Test fun mutationAfterOpenCannotBeReadThroughVerifiedSource() {
  val file=storage.newFile("live.zim")
  val boundary=1024*1024L
  file.writeBytes(ByteArray(boundary.toInt()+2) { 1 })
  val fingerprint=readFile(file) { BoundZimArchive.open(it).fingerprint }
  readFile(file) { source ->
   val bound=BoundZimArchive.open(source,fingerprint)
   assertEquals(1,bound.read(boundary-1,ByteArray(1)))
   RandomAccessFile(file,"rw").use {
    it.seek(boundary)
    it.write(2)
   }
   val failure=assertThrows(IllegalArgumentException::class.java) { bound.read(boundary-1,ByteArray(2)) }
   assertEquals(BoundZimArchive.REVALIDATION_REQUIRED,failure.message)
  }
 }

 @Test fun cachedChunkIdentitySkipsTheScanButStillChecksEveryRead() {
  val file=storage.newFile("cached.zim")
  val bytes=ByteArray(1024*1024+7) { (it%251).toByte() }
  file.writeBytes(bytes)
  val first=readFile(file) { source -> BoundZimArchive.open(source) }
  val hashes=first.chunkHashesSnapshot()
  var readBytes=0L
  readFile(file) { source ->
   val counted=RandomAccessSource { position,buffer ->
    source.read(position,buffer).also { if(it>0) readBytes+=it }
   }
   val bound=BoundZimArchive.open(counted,first.fingerprint,hashes)
   assertEquals(0L,readBytes)
   assertEquals(16,bound.read(0,ByteArray(16)))
   assertTrue(readBytes<=1024*1024L)
  }
 }

 @Test fun cachedChunkIdentityStillRejectsChangedContent() {
  val file=storage.newFile("changed.zim")
  file.writeBytes(ByteArray(1024*1024+7) { 1 })
  val first=readFile(file) { source -> BoundZimArchive.open(source) }
  val hashes=first.chunkHashesSnapshot()
  RandomAccessFile(file,"rw").use { it.seek(0);it.write(2) }
  readFile(file) { source ->
   val bound=BoundZimArchive.open(source,first.fingerprint,hashes)
   val failure=assertThrows(IllegalArgumentException::class.java) { bound.read(0,ByteArray(1)) }
   assertEquals(BoundZimArchive.REVALIDATION_REQUIRED,failure.message)
  }
 }

 @Test fun cachedIdentityWithTheWrongChunkCountIsRejected() {
  val file=storage.newFile("count.zim")
  file.writeBytes(ByteArray(1024*1024+7) { 3 })
  val first=readFile(file) { source -> BoundZimArchive.open(source) }
  val hashes=first.chunkHashesSnapshot()
  readFile(file) { source ->
   assertThrows(IllegalArgumentException::class.java) { BoundZimArchive.open(source,first.fingerprint,hashes.dropLast(1)) }
   assertThrows(IllegalArgumentException::class.java) { BoundZimArchive.open(source,null,hashes) }
  }
 }

 @Test fun cancellingProgressCallbackAbortsScanAndProducesNoArchive() {
  val file=storage.newFile("cancel.zim")
  file.writeBytes(ByteArray(17*1024*1024+7) { 1 })
  val fingerprint=readFile(file) { BoundZimArchive.open(it).fingerprint }
  val seen=mutableListOf<Pair<Long,Long>>()
  readFile(file) { source ->
   val failure=assertThrows(IOException::class.java) {
    BoundZimArchive.open(source,fingerprint,null) { position,total ->
     seen+=position to total
     position==0L
    }
   }
   assertEquals("Archive validation cancelled.",failure.message)
  }
  assertEquals(listOf(0L to fingerprint.bytes,16*1024*1024L to fingerprint.bytes),seen)
 }

 private fun <T> readFile(file:File,read:(RandomAccessSource)->T):T =
  RandomAccessFile(file,"r").use { input ->
   read(RandomAccessSource { position,buffer ->
    input.seek(position)
    input.read(buffer)
   })
  }
}
