package org.dialectik.ark

import java.net.URI
import java.util.Base64

/** Identity of the exact installed archive edition a reading position belongs to. */
data class ReaderArchiveIdentity(val packageId: String, val contentSha256: String) {
 init {
  require(packageId.isNotBlank()) { "Reader archive package identity is required." }
  require(contentSha256.matches(Regex("[a-f0-9]{64}"))) { "Reader archive content digest is invalid." }
 }

 fun storageKey(): String =
  "v2." + Base64.getUrlEncoder().withoutPadding()
   .encodeToString(packageId.toByteArray(Charsets.UTF_8)) + "." + contentSha256
}

data class ReadingMark(val url: String, val scroll: Int, val title: String)

/**
 * Distinguishes continuity bound to an exact installed archive identity from
 * historical URI-only records whose exact archive ownership is unknown.
 */
sealed interface ReaderContinuityOwnership {
 data class Exact(val identity: ReaderArchiveIdentity) : ReaderContinuityOwnership
 data class LegacyUnbound(val legacyUri: String) : ReaderContinuityOwnership {
  init {
   require(legacyUri.isNotBlank()) { "Legacy reader URI is required." }
  }
 }
}

data class ReaderContinuityEntry(
 val mark: ReadingMark,
 val ownership: ReaderContinuityOwnership
)

data class ReaderContinuityState(
 val exactHistory: ReaderContinuityEntry?,
 val exactBookmarks: List<ReaderContinuityEntry>,
 val legacyUnboundHistory: ReaderContinuityEntry?,
 val legacyUnboundBookmarks: List<ReaderContinuityEntry>
)

interface ReaderContinuityStorage {
 fun getString(key: String): String?
 fun putString(key: String, value: String)
 fun remove(key: String)
}

/**
 * Durable reader continuity rules. A mark is only valid for a real article URL
 * inside the offline reader, never for the contents index or an error page.
 */
object ReaderContinuity {
 const val READER_ROOT = "https://ark.reader/"

 fun exactHistoryKey(identity: ReaderArchiveIdentity): String = "last." + identity.storageKey()

 fun exactBookmarksKey(identity: ReaderArchiveIdentity): String = "bookmarks." + identity.storageKey()

 fun legacyUnboundHistoryKey(legacyUri: String): String = "legacy.last." + legacyUriKey(legacyUri)

 fun legacyUnboundBookmarksKey(legacyUri: String): String = "legacy.bookmarks." + legacyUriKey(legacyUri)

 fun canonicalArticlePath(url: String): String? {
  val uri = runCatching { URI(url) }.getOrNull() ?: return null
  if (uri.scheme != "https" || uri.host != "ark.reader" || uri.userInfo != null) return null
  if (uri.port != -1 && uri.port != 443) return null
  val path = (uri.path ?: "").trim('/')
  if (path.isBlank()) return null
  return path
 }

 fun validArticleMark(mark: ReadingMark): Boolean =
  canonicalArticlePath(mark.url) != null && mark.scroll >= 0

 fun encodeHistory(mark: ReadingMark): String =
  "v1." + b64(mark.url) + "." + mark.scroll.coerceAtLeast(0) + "." + b64(mark.title)

 fun decodeHistory(raw: String?): ReadingMark? {
  if (raw.isNullOrBlank()) return null
  val parts = raw.split('.', limit = 4)
  if (parts.size != 4 || parts[0] != "v1") return null
  val url = unb64(parts[1]) ?: return null
  val scroll = parts[2].toIntOrNull() ?: return null
  val title = unb64(parts[3]) ?: return null
  return ReadingMark(url, scroll, title.replace('\n', ' ')).takeIf(::validArticleMark)
 }

 fun encodeBookmarks(marks: List<ReadingMark>): String =
  marks.filter(::validArticleMark).distinctBy { canonicalArticlePath(it.url) }
   .joinToString("\n") { "v1." + b64(it.url) + "." + b64(it.title.replace('\n', ' ')) }

 fun decodeBookmarks(raw: String?): List<ReadingMark> {
  if (raw.isNullOrBlank()) return emptyList()
  return raw.split('\n').mapNotNull { line ->
   val parts = line.split('.', limit = 3)
   if (parts.size != 3 || parts[0] != "v1") return@mapNotNull null
   val url = unb64(parts[1]) ?: return@mapNotNull null
   val title = unb64(parts[2]) ?: return@mapNotNull null
   ReadingMark(url, 0, title).takeIf(::validArticleMark)
  }.distinctBy { canonicalArticlePath(it.url) }
 }

 fun legacyHistory(raw: String?): ReadingMark? {
  if (raw.isNullOrBlank()) return null
  val parts = raw.split('\n', limit = 3)
  if (parts.size < 2) return null
  val scroll = parts[1].toIntOrNull() ?: 0
  return ReadingMark(parts[0], scroll.coerceAtLeast(0), parts.getOrElse(2) { "Continue reading" })
   .takeIf(::validArticleMark)
 }

 fun legacyBookmarks(raw: String?): List<ReadingMark> {
  if (raw.isNullOrBlank()) return emptyList()
  return raw.split('\n').filter { it.isNotBlank() }.mapNotNull { line ->
   val parts = line.split('\t', limit = 2)
   if (parts.size < 2) null else ReadingMark(parts[0], 0, parts[1])
  }.filter(::validArticleMark)
 }

 /**
  * Migrates URI-only legacy records into explicitly unbound historical storage.
  * Legacy URI-only storage contains no archive package ID or content digest, so
  * migration never attributes legacy records to an exact archive identity.
  */
 fun migrateLegacyUri(storage: ReaderContinuityStorage, legacyUri: String) {
  if (legacyUri.isBlank()) return
  val rawHistoryKey = "last:" + legacyUri
  val rawBookmarksKey = "bookmarks:" + legacyUri
  val rawHistory = storage.getString(rawHistoryKey)
  if (rawHistory != null) {
   val unboundHistoryKey = legacyUnboundHistoryKey(legacyUri)
   if (storage.getString(unboundHistoryKey) == null) {
    legacyHistory(rawHistory)?.let { storage.putString(unboundHistoryKey, encodeHistory(it)) }
   }
   storage.remove(rawHistoryKey)
  }
  val rawBookmarks = storage.getString(rawBookmarksKey)
  if (rawBookmarks != null) {
   val migrated = legacyBookmarks(rawBookmarks)
   if (migrated.isNotEmpty()) {
    val unboundBookmarksKey = legacyUnboundBookmarksKey(legacyUri)
    val existing = decodeBookmarks(storage.getString(unboundBookmarksKey))
    storage.putString(unboundBookmarksKey, encodeBookmarks(existing + migrated))
   }
   storage.remove(rawBookmarksKey)
  }
 }

 fun loadExactHistory(storage: ReaderContinuityStorage, identity: ReaderArchiveIdentity): ReaderContinuityEntry? =
  decodeHistory(storage.getString(exactHistoryKey(identity)))
   ?.let { ReaderContinuityEntry(it, ReaderContinuityOwnership.Exact(identity)) }

 fun saveExactHistory(storage: ReaderContinuityStorage, identity: ReaderArchiveIdentity, mark: ReadingMark): Boolean {
  if (!validArticleMark(mark)) return false
  storage.putString(exactHistoryKey(identity), encodeHistory(mark))
  return true
 }

 fun loadExactBookmarks(storage: ReaderContinuityStorage, identity: ReaderArchiveIdentity): List<ReaderContinuityEntry> =
  decodeBookmarks(storage.getString(exactBookmarksKey(identity)))
   .map { ReaderContinuityEntry(it, ReaderContinuityOwnership.Exact(identity)) }

 fun toggleExactBookmark(
  storage: ReaderContinuityStorage,
  identity: ReaderArchiveIdentity,
  url: String,
  title: String
 ): List<ReaderContinuityEntry> {
  val current = decodeBookmarks(storage.getString(exactBookmarksKey(identity)))
  val next = toggleBookmark(current, url, title)
  storage.putString(exactBookmarksKey(identity), encodeBookmarks(next))
  return next.map { ReaderContinuityEntry(it, ReaderContinuityOwnership.Exact(identity)) }
 }

 fun loadLegacyUnboundHistory(storage: ReaderContinuityStorage, legacyUri: String): ReaderContinuityEntry? {
  if (legacyUri.isBlank()) return null
  return decodeHistory(storage.getString(legacyUnboundHistoryKey(legacyUri)))
   ?.let { ReaderContinuityEntry(it, ReaderContinuityOwnership.LegacyUnbound(legacyUri)) }
 }

 fun loadLegacyUnboundBookmarks(storage: ReaderContinuityStorage, legacyUri: String): List<ReaderContinuityEntry> {
  if (legacyUri.isBlank()) return emptyList()
  return decodeBookmarks(storage.getString(legacyUnboundBookmarksKey(legacyUri)))
   .map { ReaderContinuityEntry(it, ReaderContinuityOwnership.LegacyUnbound(legacyUri)) }
 }

 fun loadState(
  storage: ReaderContinuityStorage,
  identity: ReaderArchiveIdentity?,
  legacyUri: String?
 ): ReaderContinuityState = ReaderContinuityState(
  exactHistory = identity?.let { loadExactHistory(storage, it) },
  exactBookmarks = identity?.let { loadExactBookmarks(storage, it) }.orEmpty(),
  legacyUnboundHistory = legacyUri?.takeIf { it.isNotBlank() }?.let { loadLegacyUnboundHistory(storage, it) },
  legacyUnboundBookmarks = legacyUri?.takeIf { it.isNotBlank() }?.let { loadLegacyUnboundBookmarks(storage, it) }.orEmpty()
 )

 /** Deduplicates continuity entries within the same ownership boundary only. */
 fun deduplicateEntries(entries: List<ReaderContinuityEntry>): List<ReaderContinuityEntry> =
  entries.filter { validArticleMark(it.mark) }
   .distinctBy { it.ownership to canonicalArticlePath(it.mark.url) }

 fun bookmarked(marks: List<ReadingMark>, url: String): Boolean {
  val path = canonicalArticlePath(url) ?: return false
  return marks.any { canonicalArticlePath(it.url) == path }
 }

 fun toggleBookmark(marks: List<ReadingMark>, url: String, title: String): List<ReadingMark> {
  val path = canonicalArticlePath(url) ?: return marks.filter(::validArticleMark)
  val existing = marks.filter(::validArticleMark)
  return if (existing.any { canonicalArticlePath(it.url) == path })
   existing.filterNot { canonicalArticlePath(it.url) == path }
  else existing + ReadingMark(url, 0, title.replace('\n', ' '))
 }

 private fun legacyUriKey(legacyUri: String): String {
  require(legacyUri.isNotBlank()) { "Legacy reader URI is required." }
  return "u1." + b64(legacyUri)
 }

 private fun b64(value: String): String =
  Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

 private fun unb64(value: String): String? = runCatching {
  String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
 }.getOrNull()
}
