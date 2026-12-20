package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class ReaderContinuityTest {
 private val id=ReaderArchiveIdentity("kiwix.wikipedia_en_all_nopic_2026-06","a".repeat(64))
 private val other=ReaderArchiveIdentity("kiwix.wikipedia_en_all_maxi_2026-08","b".repeat(64))
 private val article=ReadingMark("https://ark.reader/A/Language",120,"Language")
 private val index=ReadingMark("https://ark.reader/",0,"Contents")

 @Test fun historyRoundTripsGenuineArticleAndRejectsIndex() {
  val encoded=ReaderContinuity.encodeHistory(article)
  assertEquals(article,ReaderContinuity.decodeHistory(encoded))
  assertNull(ReaderContinuity.decodeHistory(ReaderContinuity.encodeHistory(index)))
  assertNull(ReaderContinuity.decodeHistory("https://ark.reader/"))
  assertNull(ReaderContinuity.canonicalArticlePath("https://ark.reader/"))
 }

 @Test fun bookmarksExcludeContentsAndDeduplicateByDocumentPath() {
  val second=article.copy(url="https://ark.reader/A/Language?x=1")
  val marks=listOf(article,index,second,ReadingMark("https://ark.reader/C/Other",0,"Other"))
  val encoded=ReaderContinuity.encodeBookmarks(marks)
  val decoded=ReaderContinuity.decodeBookmarks(encoded)
  assertEquals(listOf("A/Language","C/Other"),decoded.map { ReaderContinuity.canonicalArticlePath(it.url) })
  assertTrue(ReaderContinuity.bookmarked(decoded,article.url))
  assertFalse(ReaderContinuity.bookmarked(decoded,index.url))
 }

 @Test fun toggleAddsRemovesAndNeverBookmarksTransientPages() {
  val added=ReaderContinuity.toggleBookmark(emptyList(),article.url,article.title)
  assertEquals(listOf(article.copy(scroll=0)),added)
  assertTrue(ReaderContinuity.bookmarked(added,article.url))
  val removed=ReaderContinuity.toggleBookmark(added,article.url,article.title)
  assertTrue(removed.isEmpty())
  assertEquals(emptyList<ReadingMark>(),ReaderContinuity.toggleBookmark(emptyList(),index.url,"Contents"))
  assertEquals(emptyList<ReadingMark>(),ReaderContinuity.toggleBookmark(emptyList(),"https://example.org/A/x","x"))
 }

 @Test fun continuityKeysDependOnExactPackageAndContentIdentity() {
  assertEquals(id,ReaderArchiveIdentity("kiwix.wikipedia_en_all_nopic_2026-06","a".repeat(64)))
  assertNotEquals(id.storageKey(),other.storageKey())
  assertNotEquals(id.storageKey(),ReaderArchiveIdentity(id.packageId,"c".repeat(64)).storageKey())
  assertThrows(IllegalArgumentException::class.java) { ReaderArchiveIdentity("",id.contentSha256) }
  assertThrows(IllegalArgumentException::class.java) { ReaderArchiveIdentity(id.packageId,"not-a-digest") }
 }

 @Test fun legacyReaderRecordsOnlyMigrateGenuineArticles() {
  val legacy="https://ark.reader/A/Language\n55\nLanguage"
  assertEquals(ReadingMark("https://ark.reader/A/Language",55,"Language"),ReaderContinuity.legacyHistory(legacy))
  assertNull(ReaderContinuity.legacyHistory("https://ark.reader/\n0\nContents"))
  val marks=ReaderContinuity.legacyBookmarks("https://ark.reader/A/Language\tLanguage\nhttps://ark.reader/\tContents\nhttps://example.org/x\tExternal")
  assertEquals(listOf("A/Language"),marks.map { ReaderContinuity.canonicalArticlePath(it.url) })
 }
}
