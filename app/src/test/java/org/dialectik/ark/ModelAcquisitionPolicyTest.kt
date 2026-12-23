package org.dialectik.ark

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAcquisitionPolicyTest {
 private val revision = "b".repeat(40)
 private fun entry(title: String, filename: String, bytes: Long = 123, recommended: Boolean = false) = ModelCatalogEntry(
  id = title.lowercase().replace(' ', '-'),
  title = title,
  description = "Publisher metadata for $title",
  repository = "litert-community/SmolLM2-135M-Instruct",
  filename = filename,
  bytes = bytes,
  sha256 = "a".repeat(64),
  downloadUrl = modelDownloadUrl("litert-community/SmolLM2-135M-Instruct", revision, filename)!!,
  recommended = recommended
 )

 @Test fun initialModelDownloadsMustUseTheExactPinnedPublisherShape() {
  val valid = entry("Lightweight offline AI", "SmolLM2_135M_Instruct.litertlm")
  assertTrue(modelDownloadUrlAllowed(valid.downloadUrl))
  assertFalse(modelDownloadUrlAllowed(valid.downloadUrl.replace("https://", "http://")))
  assertFalse(modelDownloadUrlAllowed(valid.downloadUrl.replace("huggingface.co", "huggingface.co.evil.example")))
  assertFalse(modelDownloadUrlAllowed(valid.downloadUrl.replace("download=true", "download=false")))
  assertFalse(modelDownloadUrlAllowed(valid.downloadUrl.replace(revision, "main")))
  assertFalse(modelDownloadUrlAllowed(valid.downloadUrl.replace(".litertlm", ".gguf")))
 }

 @Test fun modelRedirectsMustRemainPublicHttpsWithoutCredentials() {
  assertTrue(safeModelSourceUrl("https://cdn-lfs.huggingface.co/model.litertlm?sig=abc"))
  assertTrue(safeModelSourceUrl("https://8.8.8.8/model.litertlm"))
  assertFalse(safeModelSourceUrl("http://cdn-lfs.huggingface.co/model.litertlm"))
  assertFalse(safeModelSourceUrl("https://user:pass@cdn-lfs.huggingface.co/model.litertlm"))
  assertFalse(safeModelSourceUrl("https://localhost/model.litertlm"))
  assertFalse(safeModelSourceUrl("https://127.0.0.1/model.litertlm"))
  assertFalse(safeModelSourceUrl("https://10.0.0.2/model.litertlm"))
  assertFalse(safeModelSourceUrl("https://169.254.10.20/model.litertlm"))
  assertFalse(safeModelSourceUrl("https://192.168.1.2/model.litertlm"))
 }

 @Test fun resolvedModelCatalogueCacheSurvivesRestartAndRejectsCorruption() {
  val root = java.nio.file.Files.createTempDirectory("ark-model-cache-test").toFile()
  try {
   val small = entry("Lightweight offline AI", "SmolLM2_135M_Instruct.litertlm", 142_819_328)
   val medium = entry("Balanced offline AI", "SmolLM2-1_7B-Instruct_dynamic_wi8_afp32.litertlm", 1_730_949_280, true)
   assertTrue(ModelCatalogueCache.save(root, listOf(small, medium)))
   assertEquals(listOf(small, medium), ModelCatalogueCache.load(root))

   val replacement = small.copy(description = "Updated publication metadata — still not evidence")
   assertTrue(ModelCatalogueCache.save(root, listOf(replacement)))
   assertEquals(listOf(replacement), ModelCatalogueCache.load(root))

   val bad = small.copy(downloadUrl = "https://example.org/model.litertlm")
   assertTrue(ModelCatalogueCache.save(root, listOf(bad)))
   assertTrue(ModelCatalogueCache.load(root).isEmpty())

   val wrongRepository = small.copy(repository = "someone-else/other-model")
   assertTrue(ModelCatalogueCache.save(root, listOf(wrongRepository)))
   assertTrue(ModelCatalogueCache.load(root).isEmpty())

   File(root, "model-catalogue.properties").writeText("not a properties catalogue")
   assertTrue(ModelCatalogueCache.load(root).isEmpty())
  } finally { root.deleteRecursively() }
 }
}
