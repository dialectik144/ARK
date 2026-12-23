package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchPresentationTest {
 private fun source(
  packageId: String = "kiwix.wikipedia_en_all_nopic_2026-06",
  documentId: String = "Boil_water_advisory",
  revision: String = "a".repeat(64),
  spanId: String? = "cluster:0/blob:0"
 ) = SourceRef(packageId, documentId, revision, spanId)

 @Test fun distinctTitleIsShownWhileDocumentIdRemainsTheExactPath() {
  assertEquals("Boil water advisory", searchDisplayTitle("Boil water advisory", "Boil_water_advisory"))
  val titles = SearchDisplayTitles()
  val source = source()
  titles.replace(mapOf(source to "Boil water advisory"))
  assertEquals("Boil water advisory", titles.titleFor(source))
  assertEquals("Boil_water_advisory", source.documentId)
 }

 @Test fun blankTitleFallsBackToTheOriginalPath() {
  assertEquals("Boil_water_advisory", searchDisplayTitle("", "Boil_water_advisory"))
  assertEquals("Boil_water_advisory", searchDisplayTitle("  ", "Boil_water_advisory"))
  assertEquals("Boil_water_advisory", searchDisplayTitle(null, "Boil_water_advisory"))
  val titles = SearchDisplayTitles()
  val source = source()
  titles.replace(mapOf(source to ""))
  assertEquals("Boil_water_advisory", titles.titleFor(source))
  // No recorded title at all also falls back to the path.
  assertEquals("Boil_water_advisory", SearchDisplayTitles().titleFor(source))
 }

 @Test fun newSearchClearsStaleTitlesAndTitlesDoNotCrossSourceIdentity() {
  val first = source()
  val otherPackage = source(packageId = "kiwix.wikivoyage_en_all_nopic_2026-06")
  val otherRevision = source(revision = "b".repeat(64))
  val titles = SearchDisplayTitles()
  titles.replace(mapOf(first to "Boil water advisory"))
  assertEquals("Boil water advisory", titles.titleFor(first))
  assertEquals("Boil_water_advisory", titles.titleFor(otherPackage))
  assertEquals("Boil_water_advisory", titles.titleFor(otherRevision))

  titles.clear()
  assertEquals("Boil_water_advisory", titles.titleFor(first))

  titles.replace(mapOf(first to "Boil water advisory"))
  titles.replace(emptyMap())
  assertEquals("Boil_water_advisory", titles.titleFor(first))

  titles.replace(mapOf(first to "Boil water advisory"))
  titles.replace(mapOf(otherPackage to "Boil water advisory"))
  assertEquals("Boil_water_advisory", titles.titleFor(first))
  assertEquals("Boil water advisory", titles.titleFor(otherPackage))
 }
}
