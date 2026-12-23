package org.dialectik.ark

import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/**
 * Last successfully resolved publisher model metadata, kept only so the model
 * chooser and recommendation survive a process restart without network access.
 * This is a derived cache, not source evidence: every download source is
 * re-checked live and every installed model is verified byte-for-byte.
 */
internal object ModelCatalogueCache {
 private const val FILE_NAME = "model-catalogue.properties"
 private const val MAX_CACHE_BYTES = 1_000_000L
 private val repositoryPattern = Regex("[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+")
 private val shaPattern = Regex("[0-9a-f]{64}")

 fun load(root: File): List<ModelCatalogEntry> {
  val file = File(root, FILE_NAME)
  if (!file.isFile || file.length() <= 0 || file.length() > MAX_CACHE_BYTES) return emptyList()
  val properties = runCatching { Properties().also { file.inputStream().use(it::load) } }.getOrNull()
   ?: return emptyList()
  if (properties.getProperty("version") != "1") return emptyList()
  val count = properties.getProperty("count")?.toIntOrNull() ?: return emptyList()
  if (count !in 1..32) return emptyList()
  val entries = ArrayList<ModelCatalogEntry>(count)
  for (index in 0 until count) {
   val prefix = "entry.$index."
   fun field(name: String): String? = properties.getProperty(prefix + name)
   val id = field("id")?.takeIf { it.isNotBlank() } ?: return emptyList()
   val title = field("title")?.takeIf { it.isNotBlank() } ?: return emptyList()
   val description = field("description") ?: return emptyList()
   val repository = field("repository")?.takeIf { repositoryPattern.matches(it) } ?: return emptyList()
   val filename = field("filename")?.takeIf { it.matches(Regex("[A-Za-z0-9._-]+\\.litertlm")) } ?: return emptyList()
   val bytes = field("bytes")?.toLongOrNull()?.takeIf { it > 0 } ?: return emptyList()
   val sha256 = field("sha256")?.takeIf { shaPattern.matches(it) } ?: return emptyList()
   val downloadUrl = field("downloadUrl")
    ?.takeIf { urlMatchesEntry(it, repository, filename) } ?: return emptyList()
   val recommended = field("recommended")?.toBooleanStrictOrNull() ?: return emptyList()
   entries.add(ModelCatalogEntry(id, title, description, repository, filename, bytes, sha256, downloadUrl, recommended))
  }
  if (entries.map { it.id }.distinct().size != entries.size) return emptyList()
  return entries
 }

 fun save(root: File, entries: List<ModelCatalogEntry>): Boolean {
  if (entries.isEmpty()) return false
  val properties = Properties().apply {
   setProperty("version", "1")
   setProperty("count", entries.size.toString())
   entries.forEachIndexed { index, entry ->
    val prefix = "entry.$index."
    setProperty(prefix + "id", entry.id)
    setProperty(prefix + "title", entry.title)
    setProperty(prefix + "description", entry.description)
    setProperty(prefix + "repository", entry.repository)
    setProperty(prefix + "filename", entry.filename)
    setProperty(prefix + "bytes", entry.bytes.toString())
    setProperty(prefix + "sha256", entry.sha256)
    setProperty(prefix + "downloadUrl", entry.downloadUrl)
    setProperty(prefix + "recommended", entry.recommended.toString())
   }
  }
  val target = File(root, FILE_NAME)
  val temp = File(root, FILE_NAME + ".tmp")
  return runCatching {
   if (!root.exists() && !root.mkdirs()) error("Catalogue cache directory could not be created.")
   FileOutputStream(temp).use { output ->
    properties.store(output, "ARK cached model catalogue metadata (not source evidence)")
    output.fd.sync()
   }
   try {
    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
   } catch (_: AtomicMoveNotSupportedException) {
    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
   }
   true
  }.getOrElse {
   temp.delete()
   false
  }
 }

 private fun urlMatchesEntry(url: String, repository: String, filename: String): Boolean {
  if (!modelDownloadUrlAllowed(url)) return false
  val prefix = "https://huggingface.co/$repository/resolve/"
  val suffix = "/$filename?download=true"
  if (!url.startsWith(prefix) || !url.endsWith(suffix)) return false
  val revision = url.removePrefix(prefix).removeSuffix(suffix)
  return Regex("[0-9a-f]{40}").matches(revision)
 }
}
