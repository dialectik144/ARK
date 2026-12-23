package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

 @Test fun relatedHitKeepsOriginalPathSeparateFromDisplayTitleAndIdentity() {
  val relatedSource = SourceRef(
   "kiwix.wikipedia_en_all_nopic_2026-06", "\uD83D\uDFFFsymbol", "a".repeat(64), "cluster:0/blob:4"
  )
  val hit = RelatedArticleHit("Wikipedia (en)", relatedSource, "Symbol", "A symbol article excerpt.")
  // Reader handoff uses documentId as the entry path; the title stays separate.
  assertEquals("\uD83D\uDFFFsymbol", hit.source.documentId)
  assertEquals("Symbol", hit.displayTitle)
  assertEquals("Symbol", searchDisplayTitle(hit.displayTitle, hit.source.documentId))
  assertEquals("Wikipedia (en)", hit.archiveName)

  val titles = SearchDisplayTitles()
  titles.replace(mapOf(relatedSource to hit.displayTitle))
  assertEquals("Symbol", titles.titleFor(relatedSource))
  // A related title cannot leak across package revision identity.
  val otherRevision = relatedSource.copy(revision = "b".repeat(64))
  assertEquals("\uD83D\uDFFFsymbol", titles.titleFor(otherRevision))
  titles.clear()
  assertEquals("\uD83D\uDFFFsymbol", titles.titleFor(relatedSource))
 }

 @Test fun relatedSelectionExcludesTheResolvedExactEntryAndDuplicates() {
  fun entry(index: Long) = ZimEntry(index, ZimEntryKind.CONTENT, 'C', 0, "p$index", "T$index", cluster = 0, blob = index)
  val entries = listOf(entry(1), entry(2), entry(2), entry(3))
  assertEquals(listOf(2L, 3L), RelatedArticleSearch.excludeExact(entries, 1).map { it.index })
  assertEquals(listOf(1L, 2L, 3L), RelatedArticleSearch.excludeExact(entries, null).map { it.index })
  assertEquals(listOf(1L, 2L, 3L), RelatedArticleSearch.excludeExact(entries, 99).map { it.index })
 }

 @Test fun relatedExcerptIsBoundedAndDoesNotSplitSurrogatePairs() {
  assertEquals("short", RelatedArticleSearch.relatedExcerpt("short"))
  val long = RelatedArticleSearch.relatedExcerpt("x".repeat(300))
  assertEquals(RelatedArticleSearch.MAX_EXCERPT_CHARS + 1, long.length)
  assertTrue(long.endsWith("\u2026"))

  val split = RelatedArticleSearch.relatedExcerpt("x".repeat(239) + "\uD83D\uDE42tail")
  assertEquals(240, split.length)
  assertFalse(Character.isHighSurrogate(split[split.lastIndex - 1]))
  assertTrue(split.endsWith("\u2026"))
 }
}
