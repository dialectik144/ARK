package org.dialectik.ark

import java.io.File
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

 private fun <T> readFile(file:File,read:(RandomAccessSource)->T):T =
  RandomAccessFile(file,"r").use { input ->
   read(RandomAccessSource { position,buffer ->
    input.seek(position)
    input.read(buffer)
   })
  }
}
