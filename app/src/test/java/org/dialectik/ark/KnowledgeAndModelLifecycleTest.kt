package org.dialectik.ark

import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

/**
 * Deterministic end-to-end lifecycle over ARK's bundled OpenZIM fixture and
 * model store. This exercises binding, index reuse, exact lookup, reading,
 * identity-bound continuity and damaged-model repair without holder downloads.
 */
class KnowledgeAndModelLifecycleTest {
 @Test fun importedKnowledgeIdentitySupportsSearchReadAndContinuityRecovery() {
  val root=Files.createTempDirectory("ark-lifecycle").toFile()
  try {
   val fixture=File(checkNotNull(javaClass.classLoader?.getResource("official-openzim-small.zim")).toURI()).readBytes()
   val archive=File(root,"ark-lifecycle.zim").apply { writeBytes(fixture) }
   val digest=MessageDigest.getInstance("SHA-256").digest(fixture).joinToString(""){"%02x".format(it)}
   val packageId=KnowledgeIdentity.importedArchivePackageId("wikipedia_en_all_nopic_2026-06.zim","ignored")
   assertEquals("kiwix.wikipedia_en_all_nopic_2026-06",packageId)
   assertNotEquals(
    packageId,
    KnowledgeIdentity.importedArchivePackageId("wikipedia_en_all_maxi_2026-08.zim","ignored")
   )

   fun readWithIndex(block:(BoundZimArchive,ZimHeader)->Unit) {
    RandomAccessFile(archive,"r").use { file ->
     val source=RandomAccessSource { position,buffer ->
      file.seek(position);file.read(buffer)
     }
     withVerifiedArchive(root,source,ArchiveFingerprint(archive.length(),digest)) { bound ->
      block(bound,bound.header)
     }
    }
   }

   assertNull(ArchiveVerificationIndex.load(root,ArchiveFingerprint(archive.length(),digest)))
   var documentId=""
   readWithIndex { bound,header ->
    val found=checkNotNull(ZimDirectory.findExact(bound,header,"Language"))
    assertEquals("Language",found.title)
    documentId=found.path
    val resolved=ZimDirectory.resolveRedirect(bound,header,found)
    val blob=ZimCluster.readBlobWithProvenance(bound,header,resolved,packageId,bound.fingerprint.sha256)
    assertTrue(blob.bytes.isNotEmpty())
    assertTrue(KnowledgeIdentity.matchesArchive(packageId,digest,blob.sourceRef.packageId,blob.sourceRef.revision))
   }
   assertNotNull(ArchiveVerificationIndex.load(root,ArchiveFingerprint(archive.length(),digest)))

   val identity=ReaderArchiveIdentity(packageId,digest)
   val mark=ReadingMark("https://ark.reader/A/"+documentId,140,"Language")
   assertEquals(mark,ReaderContinuity.decodeHistory(ReaderContinuity.encodeHistory(mark)))
   val bookmarks=ReaderContinuity.decodeBookmarks(ReaderContinuity.encodeBookmarks(listOf(mark)))
   assertTrue(ReaderContinuity.bookmarked(bookmarks,mark.url))
   assertNotEquals(identity.storageKey(),ReaderArchiveIdentity(packageId,"0".repeat(64)).storageKey())

   // Corrupting the persisted chunk identity must not wedge a later read: the
   // bound archive discards the stale index, rescans and only accepts matching bytes.
   val index=File(root,"archive-verification/"+digest+".idx")
   val bytes=index.readBytes()
   index.writeBytes(bytes.copyOf().also { it[24+7]=(it[24+7].toInt() xor 0x5a).toByte() })
   readWithIndex { bound,header ->
    assertNotNull(ZimDirectory.findExact(bound,header,"Language"))
   }
   assertArrayEquals(bytes,index.readBytes())
  } finally { root.deleteRecursively() }
 }

 @Test fun legacyManualIdentityMigratesWithoutChangingBoundRevisionOrBlobExactMatch() {
  val root=Files.createTempDirectory("ark-legacy-migration").toFile()
  try {
   val fixture=File(checkNotNull(javaClass.classLoader?.getResource("official-openzim-small.zim")).toURI()).readBytes()
   val archive=File(root,"ark-legacy-migration.zim").apply { writeBytes(fixture) }
   val digest=MessageDigest.getInstance("SHA-256").digest(fixture).joinToString(""){"%02x".format(it)}
   RandomAccessFile(archive,"r").use { file ->
    val source=RandomAccessSource { position,buffer ->
     file.seek(position);file.read(buffer)
    }
    withVerifiedArchive(root,source,ArchiveFingerprint(archive.length(),digest)) { bound ->
     // Structural verification is bound to the exact bytes and is independent of package identity.
     assertEquals(ArchiveFingerprint(archive.length(),digest),bound.fingerprint)
     val legacyPackageId=KnowledgeIdentity.manualImportPackageId(bound.header.archiveId)
     val normalization=KnowledgeIdentity.normalizeArchiveIdentity(
      legacyPackageId,digest,"wikipedia_en_all_nopic_2026-06.zim",bound.header.archiveId
     )
     val migrated=(normalization as ArchiveIdentityNormalization.Migrated)
     assertEquals(legacyPackageId,migrated.previousPackageId)
     assertEquals(digest,migrated.identity.revision)
     assertEquals("kiwix.wikipedia_en_all_nopic_2026-06",migrated.identity.packageId)
     val found=checkNotNull(ZimDirectory.findExact(bound,bound.header,"Language"))
     val resolved=ZimDirectory.resolveRedirect(bound,bound.header,found)
     // Search/Reader reads derive the package ID from the migrated archive record.
     val blob=ZimCluster.readBlobWithProvenance(bound,bound.header,resolved,migrated.identity.packageId,bound.fingerprint.sha256)
     assertEquals(migrated.identity.packageId,blob.sourceRef.packageId)
     assertEquals(digest,blob.sourceRef.revision)
     assertEquals(found.path,blob.sourceRef.documentId)
     assertTrue(KnowledgeIdentity.matchesArchive(migrated.identity.packageId,digest,blob.sourceRef.packageId,blob.sourceRef.revision))
     assertFalse(KnowledgeIdentity.matchesArchive(legacyPackageId,digest,blob.sourceRef.packageId,blob.sourceRef.revision))
     assertEquals(
      ReaderArchiveIdentity(migrated.identity.packageId,digest),
      ReaderArchiveIdentity(blob.sourceRef.packageId,blob.sourceRef.revision)
     )
    }
   }
  } finally { root.deleteRecursively() }
 }

 @Test fun modelLifecycleReportsMetadataThenDetectsTamperingAndRepairsExactModel() {
  val root=Files.createTempDirectory("ark-model-lifecycle").toFile()
  try {
   val modelBytes="model-bytes-verified".toByteArray()
   val installed=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream(modelBytes)) { }
   assertEquals(InstalledModelState.METADATA_ONLY,ModelStore.inspect(root,verifyDigest=false).state)
   assertEquals(InstalledModelState.VERIFIED,ModelStore.inspect(root,verifyDigest=true).state)
   assertNotNull(ModelStore.active(root))

   installed.file.writeBytes("tamper-bytes-verifie".toByteArray())
   val metadata=ModelStore.inspect(root,verifyDigest=false)
   assertEquals(InstalledModelState.METADATA_ONLY,metadata.state)
   assertEquals(installed.sha256,metadata.model?.sha256)
   val damaged=ModelStore.inspect(root,verifyDigest=true)
   assertEquals(InstalledModelState.DAMAGED,damaged.state)
   assertEquals(installed.sha256,damaged.expectedSha256)
   assertEquals(installed.sha256,ModelStore.installedMetadata(root)?.sha256)
   assertNull(ModelStore.active(root))

   val repaired=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream(modelBytes)) { }
   assertEquals(installed.sha256,repaired.sha256)
   assertEquals(InstalledModelState.VERIFIED,ModelStore.inspect(root,verifyDigest=true).state)
   assertEquals(installed.sha256,ModelStore.active(root)?.sha256)
  } finally { root.deleteRecursively() }
 }
}
