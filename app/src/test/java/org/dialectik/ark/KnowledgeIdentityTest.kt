package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class KnowledgeIdentityTest {
 @Test fun kiwixEditionIdentityIsStableAndDistinctPerArchiveFilename() {
  assertEquals("kiwix.wikipedia_en_all_nopic_2026-06",KnowledgeIdentity.kiwixPackageIdForEdition("Wikipedia_en_all_nopic_2026-06"))
  assertEquals("kiwix.wiktionary_en-simple_all_maxi_2026-09",KnowledgeIdentity.kiwixPackageIdForEdition("wiktionary_en-simple_all_maxi_2026-09"))
  assertNotEquals(
   KnowledgeIdentity.kiwixPackageIdForEdition("wikipedia_en_all_nopic_2026-06"),
   KnowledgeIdentity.kiwixPackageIdForEdition("wikipedia_en_all_maxi_2026-08")
  )
  assertThrows(IllegalArgumentException::class.java) { KnowledgeIdentity.kiwixPackageIdForEdition("bad edition/name") }
 }

 @Test fun manualImportIdentityUsesArchiveIdentifierNotTransientPath() {
  assertEquals("zim.abc123",KnowledgeIdentity.manualImportPackageId("abc123"))
  assertThrows(IllegalArgumentException::class.java) { KnowledgeIdentity.manualImportPackageId("") }
  assertThrows(IllegalArgumentException::class.java) { KnowledgeIdentity.manualImportPackageId("a/b") }
 }

 @Test fun sourceIdentityRequiresBothExactPackageAndContentRevision() {
  val sha="c".repeat(64)
  assertTrue(KnowledgeIdentity.matchesArchive("kiwix.wikipedia.en",sha,"kiwix.wikipedia.en",sha))
  assertFalse(KnowledgeIdentity.matchesArchive("kiwix.wikipedia.en",sha,"kiwix.wikipedia.en","d".repeat(64)))
  assertFalse(KnowledgeIdentity.matchesArchive("kiwix.wikipedia.en",sha,"kiwix.wikipedia.fr",sha))
  assertFalse(KnowledgeIdentity.matchesArchive("kiwix.wikipedia.en","not-a-digest","kiwix.wikipedia.en","not-a-digest"))
 }

 @Test fun readinessFamilyMatchesCompactAndFilenameDerivedKiwixIdsButNotOtherProjects() {
  assertTrue(KnowledgeIdentity.matchesFamily("kiwix.wikipedia_en_all_nopic_2026-06","kiwix.wikipedia.en"))
  assertTrue(KnowledgeIdentity.matchesFamily("kiwix.wikipedia.en","kiwix.wikipedia_en_all_maxi_2026-08"))
  assertFalse(KnowledgeIdentity.matchesFamily("kiwix.wiktionary_en_all_maxi_2026-09","kiwix.wikipedia.en"))
  assertFalse(KnowledgeIdentity.matchesFamily("kiwix.wikipedia.fr_all_maxi_2026-09","kiwix.wikipedia.en"))
  assertFalse(KnowledgeIdentity.matchesFamily("zim.wikipedia.en","kiwix.wikipedia.en"))
 }

 @Test fun readinessTreatsEquivalentEnglishEditionAsPreparedAndKeepsOtherProjects() {
  val plan=ReadinessEngine.plan(ReadinessCatalog.profile("general"),setOf("kiwix.wikipedia.en_all_nopic_2026-06"))
  assertFalse(plan.recommendations.any { it.packageId=="kiwix.wikipedia.en" })
  val other=ReadinessEngine.plan(ReadinessCatalog.profile("general"),setOf("kiwix.wiktionary_en_all_maxi_2026-09"))
  assertTrue(other.recommendations.any { it.packageId=="kiwix.wikipedia.en" })
 }

 @Test fun canonicalPackageIdsAcceptKiwixAndManualProducerForms() {
  assertTrue(KnowledgeIdentity.isCanonicalPackageId("kiwix.wikipedia_en_all_nopic_2026-06"))
  assertTrue(KnowledgeIdentity.isCanonicalPackageId("kiwix.wiktionary_en-simple_all_maxi_2026-09"))
  assertTrue(KnowledgeIdentity.isCanonicalPackageId("kiwix.wikipedia.en"))
  assertTrue(KnowledgeIdentity.isCanonicalPackageId("kiwix.sample"))
  assertTrue(KnowledgeIdentity.isCanonicalPackageId("zim.0123456789abcdef0123456789abcdef"))
  assertTrue(KnowledgeIdentity.isCanonicalPackageId("zim.unknown"))
  assertTrue(KnowledgeIdentity.isCanonicalPackageId("zim.abc123"))
  // The manual producer preserves archive-identifier case, so this output is canonical too.
  assertTrue(KnowledgeIdentity.isCanonicalPackageId("zim.ABC123"))
  assertTrue(KnowledgeIdentity.isCanonicalPackageId(KnowledgeIdentity.kiwixPackageIdForEdition("Wikipedia_en_all_nopic_2026-06")))
  assertTrue(KnowledgeIdentity.isCanonicalPackageId(KnowledgeIdentity.manualImportPackageId("abc123")))
 }

 @Test fun canonicalPackageIdsRejectInvalidAndNoncanonicalForms() {
  val invalid=listOf(
   "", "wikipedia_en_all_nopic_2026-06", "kiwix.", "zim.",
   "KIWIX.wikipedia_en_all_nopic_2026-06", "Kiwix.wikipedia.en",
   "kiwix.Wikipedia_en_all_nopic_2026-06", "kiwix.wikipedia en", "kiwix.wikipedia/en",
   "kiwix."+"a".repeat(101), "zim."+"a".repeat(121), "zim.abc/def", "zim.abc def",
   "test.openzim"
  )
  invalid.forEach { assertFalse("expected noncanonical: $it",KnowledgeIdentity.isCanonicalPackageId(it)) }
 }

 @Test fun canonicalArchiveIdentityRequiresCanonicalPackageAndLowercaseDigestRevision() {
  val digest="a".repeat(64)
  val identity=CanonicalArchiveIdentity("kiwix.wikipedia.en",digest)
  assertEquals(identity,KnowledgeIdentity.canonicalArchiveIdentity("kiwix.wikipedia.en",digest))
  val invalidRevisions=listOf(
   "A".repeat(64), "aB".repeat(32), "a".repeat(63), "a".repeat(65), "g".repeat(64), "",
   "sha256:"+digest, "0123456789abcdef0123456789abcdef"
  )
  invalidRevisions.forEach { revision ->
   assertNull("expected unsupported revision: $revision",KnowledgeIdentity.canonicalArchiveIdentity("kiwix.wikipedia.en",revision))
   assertThrows(IllegalArgumentException::class.java) { CanonicalArchiveIdentity("kiwix.wikipedia.en",revision) }
  }
  assertNull(KnowledgeIdentity.canonicalArchiveIdentity("kiwix.Wikipedia_en_all_nopic_2026-06",digest))
  assertNull(KnowledgeIdentity.canonicalArchiveIdentity("test.openzim",digest))
  assertThrows(IllegalArgumentException::class.java) { CanonicalArchiveIdentity("kiwix.Wikipedia_en_all_nopic_2026-06",digest) }
  assertThrows(IllegalArgumentException::class.java) { CanonicalArchiveIdentity("test.openzim",digest) }
 }

 @Test fun importedArchiveMigrationIsDeterministicAndIdempotent() {
  val archiveId="0123456789abcdef0123456789abcdef"
  val legacy=KnowledgeIdentity.manualImportPackageId(archiveId)
  val expected=ImportedArchiveIdentityNormalization.Migrated("kiwix.wikipedia_en_all_nopic_2026-06",legacy)
  assertEquals(expected,KnowledgeIdentity.normalizeImportedArchiveIdentity(legacy,"wikipedia_en_all_nopic_2026-06.zim",archiveId))
  assertEquals(expected,KnowledgeIdentity.normalizeImportedArchiveIdentity(legacy,"wikipedia_en_all_nopic_2026-06.zim",archiveId))
  assertEquals("kiwix.wikipedia_en_all_nopic_2026-06",KnowledgeIdentity.migrateImportedPackageId(legacy,"wikipedia_en_all_nopic_2026-06.zim",archiveId))
  // Edition extraction lowercases the filename stem, matching the Kiwix producer.
  assertEquals(expected,KnowledgeIdentity.normalizeImportedArchiveIdentity(legacy,"Wikipedia_en_all_nopic_2026-06.zim",archiveId))
  // Re-running on the migrated ID must not migrate again.
  assertEquals(ImportedArchiveIdentityNormalization.NoMigration,KnowledgeIdentity.normalizeImportedArchiveIdentity("kiwix.wikipedia_en_all_nopic_2026-06","wikipedia_en_all_nopic_2026-06.zim",archiveId))
  assertNull(KnowledgeIdentity.migrateImportedPackageId("kiwix.wikipedia_en_all_nopic_2026-06","wikipedia_en_all_nopic_2026-06.zim",archiveId))
 }

 @Test fun importedArchiveMigrationPreservesLegacyNoMigrationCases() {
  val archiveId="0123456789abcdef0123456789abcdef"
  val legacy=KnowledgeIdentity.manualImportPackageId(archiveId)
  // A filename without a Kiwix edition stem keeps the manual identity.
  assertEquals(ImportedArchiveIdentityNormalization.NoMigration,KnowledgeIdentity.normalizeImportedArchiveIdentity(legacy,"ark-smoke-fixture.zim",archiveId))
  assertNull(KnowledgeIdentity.migrateImportedPackageId(legacy,"ark-smoke-fixture.zim",archiveId))
  assertEquals(ImportedArchiveIdentityNormalization.NoMigration,KnowledgeIdentity.normalizeImportedArchiveIdentity(legacy,null,archiveId))
  // The preserved policy requires a nonblank archive identifier.
  assertEquals(ImportedArchiveIdentityNormalization.NoMigration,KnowledgeIdentity.normalizeImportedArchiveIdentity(legacy,"wikipedia_en_all_nopic_2026-06.zim",""))
  assertEquals(ImportedArchiveIdentityNormalization.NoMigration,KnowledgeIdentity.normalizeImportedArchiveIdentity(legacy,"wikipedia_en_all_nopic_2026-06.zim","   "))
  assertNull(KnowledgeIdentity.migrateImportedPackageId(legacy,"wikipedia_en_all_nopic_2026-06.zim",""))
  // Only the manual prefix is eligible for migration.
  assertEquals(ImportedArchiveIdentityNormalization.NoMigration,KnowledgeIdentity.normalizeImportedArchiveIdentity("kiwix.wikipedia.en","wikipedia_en_all_nopic_2026-06.zim",archiveId))
  assertEquals(ImportedArchiveIdentityNormalization.NoMigration,KnowledgeIdentity.normalizeImportedArchiveIdentity("test.openzim","wikipedia_en_all_nopic_2026-06.zim",archiveId))
  // Migration is the repair path for legacy manual IDs, so even an empty manual suffix migrates.
  assertEquals(
   ImportedArchiveIdentityNormalization.Migrated("kiwix.wikipedia_en_all_nopic_2026-06","zim."),
   KnowledgeIdentity.normalizeImportedArchiveIdentity("zim.","wikipedia_en_all_nopic_2026-06.zim",archiveId)
  )
 }

 @Test fun archiveIdentityNormalizationClassifiesCanonicalMigratedAndUnsupported() {
  val revision="0123456789abcdef".repeat(4)
  val archiveId="0123456789abcdef0123456789abcdef"
  val legacy=KnowledgeIdentity.manualImportPackageId(archiveId)
  assertEquals(
   ArchiveIdentityNormalization.Canonical(CanonicalArchiveIdentity("kiwix.wikipedia.en",revision)),
   KnowledgeIdentity.normalizeArchiveIdentity("kiwix.wikipedia.en",revision,"wikipedia_en_all_nopic_2026-06.zim",archiveId)
  )
  assertEquals(
   ArchiveIdentityNormalization.Canonical(CanonicalArchiveIdentity(legacy,revision)),
   KnowledgeIdentity.normalizeArchiveIdentity(legacy,revision,"ark-smoke-fixture.zim",archiveId)
  )
  assertEquals(
   ArchiveIdentityNormalization.Migrated(CanonicalArchiveIdentity("kiwix.wikipedia_en_all_nopic_2026-06",revision),legacy),
   KnowledgeIdentity.normalizeArchiveIdentity(legacy,revision,"wikipedia_en_all_nopic_2026-06.zim",archiveId)
  )
  // A noncanonical revision cannot form a canonical identity, even when migration is available.
  assertEquals(
   ArchiveIdentityNormalization.Unsupported,
   KnowledgeIdentity.normalizeArchiveIdentity(legacy,"A".repeat(64),"wikipedia_en_all_nopic_2026-06.zim",archiveId)
  )
  // Non-manual noncanonical IDs are unsupported; only manual imports are repaired by migration.
  assertEquals(
   ArchiveIdentityNormalization.Unsupported,
   KnowledgeIdentity.normalizeArchiveIdentity("kiwix.Wikipedia_en_all_nopic_2026-06",revision,"wikipedia_en_all_nopic_2026-06.zim",archiveId)
  )
  assertEquals(
   ArchiveIdentityNormalization.Unsupported,
   KnowledgeIdentity.normalizeArchiveIdentity("test.openzim",revision,"wikipedia_en_all_nopic_2026-06.zim",archiveId)
  )
 }

 @Test fun migrationRetainsExactSearchReaderMatchAndRevision() {
  val archiveId="0123456789abcdef0123456789abcdef"
  val legacyPackageId=KnowledgeIdentity.manualImportPackageId(archiveId)
  val revision="0123456789abcdef".repeat(4)
  val normalization=KnowledgeIdentity.normalizeArchiveIdentity(legacyPackageId,revision,"wikipedia_en_all_nopic_2026-06.zim",archiveId)
  val migrated=(normalization as ArchiveIdentityNormalization.Migrated)
  assertEquals(legacyPackageId,migrated.previousPackageId)
  assertEquals(revision,migrated.identity.revision)
  // The normalization contract carries only package identity and revision. It neither takes
  // nor returns a verification status, so a stored archive rewrite can replace only packageId.
  val sourceRef=SourceRef(migrated.identity.packageId,"Language",migrated.identity.revision,"cluster:0/blob:0")
  assertTrue(KnowledgeIdentity.matchesArchive(migrated.identity.packageId,migrated.identity.revision,sourceRef.packageId,sourceRef.revision))
  assertFalse(KnowledgeIdentity.matchesArchive(legacyPackageId,revision,sourceRef.packageId,sourceRef.revision))
  val readerIdentity=ReaderArchiveIdentity(migrated.identity.packageId,migrated.identity.revision)
  assertEquals(migrated.identity.packageId,readerIdentity.packageId)
  assertEquals(revision,readerIdentity.contentSha256)
  // Normalizing the migrated record again is stable and keeps the exact same identity.
  assertEquals(
   ArchiveIdentityNormalization.Canonical(migrated.identity),
   KnowledgeIdentity.normalizeArchiveIdentity(migrated.identity.packageId,revision,"wikipedia_en_all_nopic_2026-06.zim",archiveId)
  )
 }
}
