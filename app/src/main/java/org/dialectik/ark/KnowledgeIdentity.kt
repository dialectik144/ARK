package org.dialectik.ark

/**
 * Shared knowledge package identity rules. A package ID names an edition or
 * imported archive; the content SHA-256 revision names the exact bytes. Both
 * are required to attribute search, Ask ARK, reading and bookmarks.
 */
object KnowledgeIdentity {
 const val KIWIX_PREFIX = "kiwix."
 const val MANUAL_PREFIX = "zim."
 private val DIGEST = Regex("[a-f0-9]{64}")
 private val EDITION_FILENAME = Regex("^[a-z][a-z0-9-]*_[a-z]{2,3}(?:-[a-z0-9]+)?(?:_[A-Za-z0-9._-]+)*$")

 fun kiwixPackageIdForEdition(edition: String): String {
  require(edition.matches(Regex("[A-Za-z0-9._-]{1,100}"))) { "Kiwix edition identity is invalid." }
  return KIWIX_PREFIX + edition.lowercase()
 }

 fun manualImportPackageId(archiveId: String): String {
  require(archiveId.matches(Regex("[A-Za-z0-9._-]{1,120}"))) { "Archive identifier is invalid." }
  return MANUAL_PREFIX + archiveId
 }

 /** Extracts a Kiwix edition stem from a saved filename; arbitrary names return null. */
 fun kiwixEditionFromArchiveFilename(displayName: String?): String? {
  val leaf = displayName?.substringAfterLast('/')?.substringAfterLast('\\')?.trim().orEmpty()
  if (!leaf.endsWith(".zim", ignoreCase = true)) return null
  val stem = leaf.dropLast(4)
  if (stem.length !in 1..100 || !stem.matches(Regex("[A-Za-z0-9._-]+"))) return null
  return stem.takeIf { it.lowercase().matches(EDITION_FILENAME) }
 }

 /**
  * Manual imports of a Kiwix-named archive get the same edition ID as the
  * catalogue path; other archives fall back to the archive identifier.
  */
 fun importedArchivePackageId(displayName: String?, archiveId: String): String =
  kiwixEditionFromArchiveFilename(displayName)?.let(::kiwixPackageIdForEdition)
   ?: manualImportPackageId(archiveId)

 /** Rewrites a legacy filename-derived manual import identity to its Kiwix edition ID. */
 fun migrateImportedPackageId(packageId: String, displayName: String?, archiveId: String): String? {
  if (!packageId.startsWith(MANUAL_PREFIX)) return null
  val edition = kiwixEditionFromArchiveFilename(displayName) ?: return null
  val inferred = kiwixPackageIdForEdition(edition)
  return inferred.takeIf { it != packageId && archiveId.isNotBlank() }
 }

 fun validRevision(value: String): Boolean = value.matches(DIGEST)

 fun matchesArchive(packageId: String, contentSha256: String, sourcePackageId: String, sourceRevision: String): Boolean =
  packageId.isNotBlank() && validRevision(contentSha256) &&
   packageId == sourcePackageId && contentSha256 == sourceRevision

 /**
  * Maps both compact Kiwix IDs (`kiwix.wikipedia.en`) and filename-derived
  * edition IDs (`kiwix.wikipedia_en_all_nopic_2026-06`) to the same project
  * and language family for preparedness matching.
  */
 fun kiwixFamily(packageId: String): Pair<String, String>? {
  if (!packageId.startsWith(KIWIX_PREFIX)) return null
  val suffix = packageId.removePrefix(KIWIX_PREFIX)
  val tokens = suffix.split('.', '_').filter { it.isNotBlank() }
  if (tokens.size < 2) return null
  val project = tokens[0].lowercase()
  val languageToken = tokens[1].lowercase()
  val language = languageToken.substringBefore('-')
  if (!project.matches(Regex("[a-z][a-z0-9-]*")) || !language.matches(Regex("[a-z]{2}"))) return null
  if (languageToken.contains('-') && !languageToken.matches(Regex("[a-z]{2}-[a-z0-9]+"))) return null
  return project to language
 }

 fun matchesFamily(installedId: String, requiredId: String): Boolean {
  if (installedId == requiredId) return true
  val installed = kiwixFamily(installedId) ?: return false
  val required = kiwixFamily(requiredId) ?: return false
  return installed == required
 }
}
