package org.dialectik.ark

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class ModelStoreTest {
 @Test fun installsAndReloadsExactLocalBundleMetadata() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val installed=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  val loaded=ModelStore.active(root)
  assertNotNull(loaded); assertEquals(installed.sha256,loaded!!.sha256); assertEquals(11,loaded.bytes)
 }
 @Test(expected=IllegalArgumentException::class)
 fun rejectsWrongModelExtension() {
  val root=Files.createTempDirectory("ark-model").toFile()
  ModelStore.install(root,"fixture.gguf",ByteArrayInputStream(byteArrayOf(1))) { }
 }
 @Test fun sameLengthTamperingFailsReload() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val installed=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  installed.file.writeBytes("tampr-bytes".toByteArray())
  assertNull(ModelStore.active(root))
 }
 @Test fun failedCandidateValidationPreservesPreviousModel() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val first=ModelStore.install(root,"first.litertlm",ByteArrayInputStream("first-model".toByteArray())) { }
  assertThrows(IllegalArgumentException::class.java) {
   ModelStore.install(root,"bad.litertlm",ByteArrayInputStream("bad-model!!".toByteArray())) { throw IllegalArgumentException("malformed") }
  }
  val active=ModelStore.active(root)
  assertNotNull(active);assertEquals(first.sha256,active!!.sha256)
 }
 @Test fun replacingModelPrunesThePreviousGeneration() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val first=ModelStore.install(root,"first.litertlm",ByteArrayInputStream("first-model".toByteArray())) { }
  val second=ModelStore.install(root,"second.litertlm",ByteArrayInputStream("second-model".toByteArray())) { }
  assertEquals(second.sha256,ModelStore.active(root)!!.sha256)
  assertFalse(File(root,"models/generations/"+first.sha256).exists())
  assertEquals(listOf(second.sha256),File(root,"models/generations").listFiles()!!.map { it.name })
 }
 @Test fun removesActiveModelAndAllGenerations() {
  val root=Files.createTempDirectory("ark-model").toFile()
  ModelStore.install(root,"first.litertlm",ByteArrayInputStream("first-model".toByteArray())) { }
  ModelStore.install(root,"second.litertlm",ByteArrayInputStream("second-model".toByteArray())) { }
  assertTrue(ModelStore.remove(root))
  assertNull(ModelStore.active(root))
  assertNull(ModelStore.installedMetadata(root))
  assertEquals(0,File(root,"models/generations").listFiles()!!.size)
  assertFalse(ModelStore.remove(root))
 }
 @Test fun displayMetadataSkipsExpensiveHashButActiveVerificationStillFailsClosed() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val installed=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  assertEquals(installed.sha256,ModelStore.installedMetadata(root)?.sha256)
  installed.file.writeBytes("tampr-bytes".toByteArray())
  assertEquals(installed.sha256,ModelStore.installedMetadata(root)?.sha256)
  assertNull(ModelStore.active(root))
 }
}


