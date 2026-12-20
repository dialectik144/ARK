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
}
