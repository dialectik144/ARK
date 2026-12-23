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
 // Canonical package IDs are exactly the values the producers below can emit: a Kiwix edition is
 // lowercased before the prefix is added, while a manual archive identifier keeps its case.
 // No further structural tightening is applied, so existing producer output stays canonical.
 private val KIWIX_EDITION_INPUT = Regex("[A-Za-z0-9._-]{1,100}")
 private val CANONICAL_KIWIX_SUFFIX = Regex("[a-z0-9._-]{1,100}")
 private val MANUAL_ARCHIVE_ID = Regex("[A-Za-z0-9._-]{1,120}")

 fun kiwixPackageIdForEdition(edition: String): String {
  require(edition.matches(KIWIX_EDITION_INPUT)) { "Kiwix edition identity is invalid." }
  return KIWIX_PREFIX + edition.lowercase()
 }

 fun manualImportPackageId(archiveId: String): String {
  require(archiveId.matches(MANUAL_ARCHIVE_ID)) { "Archive identifier is invalid." }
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

 /**
  * Legacy migration policy, preserved: only a manual-import prefix is eligible, a Kiwix edition
  * must be inferred from the archive filename, and a nonblank archive identifier is required.
  * The current manual ID is deliberately not required to be canonical here, because this
  * migration is the repair path for legacy manual IDs; the inferred Kiwix ID must be canonical.
  */
 fun normalizeImportedArchiveIdentity(packageId: String, displayName: String?, archiveId: String): ImportedArchiveIdentityNormalization {
  if (!packageId.startsWith(MANUAL_PREFIX)) return ImportedArchiveIdentityNormalization.NoMigration
  val edition = kiwixEditionFromArchiveFilename(displayName) ?: return ImportedArchiveIdentityNormalization.NoMigration
  if (archiveId.isBlank()) return ImportedArchiveIdentityNormalization.NoMigration
  val inferred = kiwixPackageIdForEdition(edition)
  if (inferred == packageId || !isCanonicalPackageId(inferred)) return ImportedArchiveIdentityNormalization.NoMigration
  return ImportedArchiveIdentityNormalization.Migrated(inferred, packageId)
 }

 /** Rewrites a legacy filename-derived manual import identity to its Kiwix edition ID. */
 fun migrateImportedPackageId(packageId: String, displayName: String?, archiveId: String): String? =
  (normalizeImportedArchiveIdentity(packageId, displayName, archiveId) as? ImportedArchiveIdentityNormalization.Migrated)?.packageId

 /**
  * Supported canonical archive package IDs are only the two producer forms. Other nonblank IDs
  * remain usable as [SourceRef] package IDs elsewhere, but they are not canonical identities of
  * a registered archive and are never repaired except by the manual-import migration above.
  */
 fun isCanonicalPackageId(value: String): Boolean = when {
  value.startsWith(KIWIX_PREFIX) -> value.removePrefix(KIWIX_PREFIX).matches(CANONICAL_KIWIX_SUFFIX)
  value.startsWith(MANUAL_PREFIX) -> value.removePrefix(MANUAL_PREFIX).matches(MANUAL_ARCHIVE_ID)
  else -> false
 }

 fun canonicalArchiveIdentity(packageId: String, revision: String): CanonicalArchiveIdentity? =
  if (isCanonicalPackageId(packageId) && validRevision(revision)) CanonicalArchiveIdentity(packageId, revision) else null

 /**
  * Normalizes a stored archive package ID plus content revision into the canonical identity
  * contract. A legacy manual ID migrates to its Kiwix edition ID with the revision unchanged;
  * an already-canonical ID is returned as-is; anything else is [ArchiveIdentityNormalization.Unsupported].
  */
 fun normalizeArchiveIdentity(packageId: String, revision: String, displayName: String?, archiveId: String): ArchiveIdentityNormalization {
  if (!validRevision(revision)) return ArchiveIdentityNormalization.Unsupported
  val normalized = normalizeImportedArchiveIdentity(packageId, displayName, archiveId)
  val effective = (normalized as? ImportedArchiveIdentityNormalization.Migrated)?.packageId ?: packageId
  val identity = canonicalArchiveIdentity(effective, revision) ?: return ArchiveIdentityNormalization.Unsupported
  return if (normalized is ImportedArchiveIdentityNormalization.Migrated)
   ArchiveIdentityNormalization.Migrated(identity, normalized.previousPackageId)
  else ArchiveIdentityNormalization.Canonical(identity)
 }

 /** Canonical archive revision: exactly 64 lowercase hex characters (a SHA-256 digest). */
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

/**
 * Canonical identity of a registered archive: a producer-emitted package ID plus the exact
 * lowercase SHA-256 digest of its bytes. A title or filename is never an archive identity.
 */
data class CanonicalArchiveIdentity(val packageId: String, val revision: String) {
 init {
  require(KnowledgeIdentity.isCanonicalPackageId(packageId)) { "Archive package identity is not canonical." }
  require(KnowledgeIdentity.validRevision(revision)) { "Archive revision is not a lowercase SHA-256 digest." }
 }
}

sealed interface ImportedArchiveIdentityNormalization {
 data class Migrated(val packageId: String, val previousPackageId: String) : ImportedArchiveIdentityNormalization
 data object NoMigration : ImportedArchiveIdentityNormalization
}

sealed interface ArchiveIdentityNormalization {
 data class Canonical(val identity: CanonicalArchiveIdentity) : ArchiveIdentityNormalization
 data class Migrated(val identity: CanonicalArchiveIdentity, val previousPackageId: String) : ArchiveIdentityNormalization
 data object Unsupported : ArchiveIdentityNormalization
}
