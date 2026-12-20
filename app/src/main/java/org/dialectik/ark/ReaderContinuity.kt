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
 * Durable reader continuity rules. A mark is only valid for a real article URL
 * inside the offline reader, never for the contents index or an error page.
 */
object ReaderContinuity {
 const val READER_ROOT = "https://ark.reader/"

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

 private fun b64(value: String): String =
  Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

 private fun unb64(value: String): String? = runCatching {
  String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
 }.getOrNull()
}
