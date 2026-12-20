package org.dialectik.ark

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Properties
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
 @Test fun migratesVerifiedLegacyModelWithoutLosingIt() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val models=File(root,"models").apply { mkdirs() }
  val content="legacy-model".toByteArray()
  val sha=MessageDigest.getInstance("SHA-256").digest(content).joinToString(""){"%02x".format(it)}
  File(models,"active.litertlm").writeBytes(content)
  Properties().apply {
   setProperty("originalName","legacy.litertlm");setProperty("bytes",content.size.toString());setProperty("sha256",sha)
  }.store(File(models,"active.properties").outputStream(),"legacy layout")
  assertEquals(sha,ModelStore.installedMetadata(root)?.sha256)
  assertTrue(File(models,"active.litertlm").exists())
  assertEquals(sha,ModelStore.active(root)?.sha256)
  assertFalse(File(models,"active.litertlm").exists())
  val migrated=File(models,"generations/$sha/model.litertlm")
  assertTrue(migrated.isFile)
  assertEquals(migrated.canonicalFile,ModelStore.active(root)?.file?.canonicalFile)
 }
 @Test fun unverifiedLegacyModelIsNeverMigrated() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val models=File(root,"models").apply { mkdirs() }
  File(models,"active.litertlm").writeBytes("legacy-model".toByteArray())
  Properties().apply {
   setProperty("originalName","legacy.litertlm");setProperty("bytes","12")
   setProperty("sha256",MessageDigest.getInstance("SHA-256").digest("different!!!".toByteArray()).joinToString(""){"%02x".format(it)})
  }.store(File(models,"active.properties").outputStream(),"legacy layout")
  assertNull(ModelStore.active(root))
  assertTrue(File(models,"active.litertlm").exists())
  assertFalse(File(models,"generations").exists())
 }
 @Test fun adoptsAGenerationLeftByAnInterruptedMigration() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val models=File(root,"models").apply { mkdirs() }
  val content="legacy-model".toByteArray()
  val sha=MessageDigest.getInstance("SHA-256").digest(content).joinToString(""){"%02x".format(it)}
  val generation=File(models,"generations/$sha").apply { mkdirs() }
  File(generation,"model.litertlm").writeBytes(content)
  Properties().apply {
   setProperty("originalName","legacy.litertlm");setProperty("bytes",content.size.toString());setProperty("sha256",sha)
  }.store(File(models,"active.properties").outputStream(),"legacy layout")
  assertEquals(sha,ModelStore.active(root)?.sha256)
  assertTrue(File(generation,"metadata.properties").isFile)
  assertEquals(sha,ModelStore.active(root)?.sha256)
 }
 @Test fun removalReclaimsOrphanGenerationsAndLegacyFiles() {  val root=Files.createTempDirectory("ark-model").toFile()
  val generation=File(root,"models/generations/"+"a".repeat(64)).apply { mkdirs() }
  File(generation,"model.litertlm").writeBytes("orphan".toByteArray())
  File(root,"models/active.litertlm").writeBytes("legacy".toByteArray())
  assertTrue(ModelStore.remove(root))
  assertFalse(generation.exists())
  assertFalse(File(root,"models/active.litertlm").exists())
  assertFalse(ModelStore.remove(root))
 }
 @Test fun reinstallingSameModelReplacesCorruptGeneration() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val first=ModelStore.install(root,"same.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  first.file.writeBytes("tampr-bytes".toByteArray())
  assertNull(ModelStore.active(root))
  val again=ModelStore.install(root,"same.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  assertEquals(first.sha256,again.sha256)
  assertEquals(first.sha256,ModelStore.active(root)?.sha256)
 }

 @Test fun metadataInspectionIsDistinctFromFullDigestVerification() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val installed=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  val metadata=ModelStore.inspect(root,verifyDigest=false)
  assertEquals(InstalledModelState.METADATA_ONLY,metadata.state)
  assertEquals(installed.sha256,metadata.model?.sha256)
  val verified=ModelStore.inspect(root,verifyDigest=true)
  assertEquals(InstalledModelState.VERIFIED,verified.state)
  assertEquals(installed.sha256,verified.model?.sha256)
 }

 @Test fun structurallyDamagedInstallationIsReportedForRepairAndReplaced() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val installed=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  installed.file.delete()
  val damaged=ModelStore.inspect(root,verifyDigest=false)
  assertEquals(InstalledModelState.DAMAGED,damaged.state)
  assertNull(damaged.model)
  assertEquals(installed.sha256,damaged.expectedSha256)
  assertTrue(damaged.reason?.contains("incomplete")==true || damaged.reason?.contains("missing")==true)
  assertNull(ModelStore.installedMetadata(root))
  assertNull(ModelStore.active(root))
  val repaired=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  assertEquals(installed.sha256,repaired.sha256)
  assertEquals(InstalledModelState.VERIFIED,ModelStore.inspect(root,verifyDigest=true).state)
 }

 @Test fun sameLengthTamperingIsDamagedAtVerificationTimeAndRepairable() {
  val root=Files.createTempDirectory("ark-model").toFile()
  val installed=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  installed.file.writeBytes("tampr-bytes".toByteArray())
  assertEquals(InstalledModelState.METADATA_ONLY,ModelStore.inspect(root,verifyDigest=false).state)
  val checked=ModelStore.inspect(root,verifyDigest=true)
  assertEquals(InstalledModelState.DAMAGED,checked.state)
  assertEquals(installed.sha256,checked.expectedSha256)
  assertTrue(checked.reason?.contains("digest")==true)
  assertNull(ModelStore.active(root))
  val repaired=ModelStore.install(root,"fixture.litertlm",ByteArrayInputStream("model-bytes".toByteArray())) { }
  assertEquals(installed.sha256,repaired.sha256)
  assertEquals(InstalledModelState.VERIFIED,ModelStore.inspect(root,verifyDigest=true).state)
 }
}


