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

 private class MemoryStorage(val data:MutableMap<String,String> = linkedMapOf()):ReaderContinuityStorage {
  override fun getString(key:String):String?=data[key]
  override fun putString(key:String,value:String) { data[key]=value }
  override fun remove(key:String) { data.remove(key) }
 }

 @Test fun modernExactContinuityRemainsBoundToCreatingArchiveIdentity() {
  val storage=MemoryStorage()
  assertTrue(ReaderContinuity.saveExactHistory(storage,id,article))
  val bookmarks=ReaderContinuity.toggleExactBookmark(storage,id,article.url,article.title)
  assertEquals(listOf(ReaderContinuityEntry(article.copy(scroll=0),ReaderContinuityOwnership.Exact(id))),bookmarks)
  val loaded=ReaderContinuity.loadState(storage,id,"content://docs/pack.zim")
  assertEquals(ReaderContinuityEntry(article,ReaderContinuityOwnership.Exact(id)),loaded.exactHistory)
  assertEquals(bookmarks,loaded.exactBookmarks)
  assertNull(loaded.legacyUnboundHistory)
  assertTrue(loaded.legacyUnboundBookmarks.isEmpty())
  val otherLoaded=ReaderContinuity.loadState(storage,other,"content://docs/pack.zim")
  assertNull(otherLoaded.exactHistory)
  assertTrue(otherLoaded.exactBookmarks.isEmpty())
 }

 @Test fun legacyUriOnlyContinuityIsPreservedAsExplicitlyUnboundNotExact() {
  val uri="content://com.android.externalstorage.documents/document/primary%3Apack.zim"
  val storage=MemoryStorage(linkedMapOf(
   "last:$uri" to "https://ark.reader/A/Language\n75\nLanguage",
   "bookmarks:$uri" to "https://ark.reader/A/Language\tLanguage\nhttps://ark.reader/C/Water\tWater\nhttps://ark.reader/\tContents"
  ))
  ReaderContinuity.migrateLegacyUri(storage,uri)
  assertNull("raw legacy history key should be migrated",storage.getString("last:$uri"))
  assertNull("raw legacy bookmarks key should be migrated",storage.getString("bookmarks:$uri"))
  val state=ReaderContinuity.loadState(storage,id,uri)
  assertNull("legacy URI-only history must not become exact history",state.exactHistory)
  assertTrue("legacy URI-only bookmarks must not become exact bookmarks",state.exactBookmarks.isEmpty())
  assertEquals(
   ReaderContinuityEntry(ReadingMark("https://ark.reader/A/Language",75,"Language"),ReaderContinuityOwnership.LegacyUnbound(uri)),
   state.legacyUnboundHistory
  )
  assertEquals(
   listOf(
    ReaderContinuityEntry(ReadingMark("https://ark.reader/A/Language",0,"Language"),ReaderContinuityOwnership.LegacyUnbound(uri)),
    ReaderContinuityEntry(ReadingMark("https://ark.reader/C/Water",0,"Water"),ReaderContinuityOwnership.LegacyUnbound(uri))
   ),
   state.legacyUnboundBookmarks
  )
 }

 @Test fun sameUriDifferentArchiveCannotInheritLegacyOrExactContinuity() {
  val sharedUri="content://docs/shared.zim"
  val storage=MemoryStorage(linkedMapOf(
   "last:$sharedUri" to "https://ark.reader/A/Language\n42\nLanguage",
   "bookmarks:$sharedUri" to "https://ark.reader/A/Language\tLanguage"
  ))
  ReaderContinuity.migrateLegacyUri(storage,sharedUri)
  val archiveAState=ReaderContinuity.loadState(storage,id,sharedUri)
  assertNull(archiveAState.exactHistory)
  assertTrue(archiveAState.exactBookmarks.isEmpty())
  assertEquals(ReaderContinuityOwnership.LegacyUnbound(sharedUri),archiveAState.legacyUnboundHistory?.ownership)

  // Archive A creates its own exact continuity; replacement archive B at the same URI must not inherit A's exact or legacy ownership.
  val archiveAMark=ReadingMark("https://ark.reader/C/Water",180,"Water")
  ReaderContinuity.saveExactHistory(storage,id,archiveAMark)
  ReaderContinuity.toggleExactBookmark(storage,id,archiveAMark.url,archiveAMark.title)

  val replacementB=ReaderArchiveIdentity("kiwix.wikipedia_en_all_nopic_2026-06","c".repeat(64))
  ReaderContinuity.migrateLegacyUri(storage,sharedUri)
  val archiveBState=ReaderContinuity.loadState(storage,replacementB,sharedUri)
  assertNull("replacement archive must not inherit prior exact or legacy history",archiveBState.exactHistory)
  assertTrue("replacement archive must not inherit prior exact or legacy bookmarks",archiveBState.exactBookmarks.isEmpty())
  assertEquals(ReaderContinuityOwnership.LegacyUnbound(sharedUri),archiveBState.legacyUnboundHistory?.ownership)
  assertEquals(1,archiveBState.legacyUnboundBookmarks.size)
 }

 @Test fun migrationAndReloadAreIdempotentAndPreserveOwnershipClassification() {
  val uri="content://docs/restart.zim"
  val storage=MemoryStorage(linkedMapOf(
   "last:$uri" to "https://ark.reader/A/Language\n90\nLanguage",
   "bookmarks:$uri" to "https://ark.reader/A/Language\tLanguage"
  ))
  ReaderContinuity.migrateLegacyUri(storage,uri)
  val snapshotAfterFirst=storage.data.toMap()
  val stateAfterFirst=ReaderContinuity.loadState(storage,id,uri)

  // Simulate repeated restarts and re-migration.
  repeat(3) { ReaderContinuity.migrateLegacyUri(storage,uri) }
  val reloadedStorage=MemoryStorage(storage.data.toMutableMap())
  val stateAfterRestart=ReaderContinuity.loadState(reloadedStorage,id,uri)

  assertEquals(snapshotAfterFirst,reloadedStorage.data)
  assertEquals(stateAfterFirst,stateAfterRestart)
  assertNull(stateAfterRestart.exactHistory)
  assertTrue(stateAfterRestart.exactBookmarks.isEmpty())
  assertEquals(ReaderContinuityOwnership.LegacyUnbound(uri),stateAfterRestart.legacyUnboundHistory?.ownership)
  assertEquals(listOf(ReaderContinuityOwnership.LegacyUnbound(uri)),stateAfterRestart.legacyUnboundBookmarks.map { it.ownership })
 }

 @Test fun deduplicationNeverCollapsesUnboundLegacyIntoExactRecords() {
  val uri="content://docs/dedup.zim"
  val exactEntry=ReaderContinuityEntry(article.copy(scroll=0),ReaderContinuityOwnership.Exact(id))
  val exactDuplicate=ReaderContinuityEntry(article.copy(url="https://ark.reader/A/Language?q=1",scroll=0),ReaderContinuityOwnership.Exact(id))
  val legacyEntry=ReaderContinuityEntry(article.copy(scroll=0),ReaderContinuityOwnership.LegacyUnbound(uri))
  val legacyDuplicate=ReaderContinuityEntry(article.copy(url="https://ark.reader/A/Language?q=2",scroll=0),ReaderContinuityOwnership.LegacyUnbound(uri))
  val otherExactEntry=ReaderContinuityEntry(article.copy(scroll=0),ReaderContinuityOwnership.Exact(other))

  val deduped=ReaderContinuity.deduplicateEntries(listOf(exactEntry,exactDuplicate,legacyEntry,legacyDuplicate,otherExactEntry))
  assertEquals(listOf(exactEntry,legacyEntry,otherExactEntry),deduped)
 }
}
