package org.dialectik.ark

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class RulesetCatalogueTest {
 private val bytes="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":"span"},"support":"SUPPORTS"}]}""".toByteArray()
 private fun manifest():PackageManifest {
  val sha=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
  return PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),sha,"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
 }
 private fun root():File=java.nio.file.Files.createTempDirectory("ark-catalogue").toFile().apply{deleteOnExit()}
 private fun installed(root:File):InstalledRulesetRecord =
  (RulesetInstaller.install(root,manifest(),bytes,manifest().let { _m -> RulesetApprovalStore.approveExact(root,_m,bytes,RulesetUserConfirmation.confirmExact(_m.id,_m.version,_m.sha256)) }) as RulesetInstallResult.Installed).record
 private fun approval(m:PackageManifest=manifest(),payload:ByteArray=bytes):RulesetApproval {
  val root=java.nio.file.Files.createTempDirectory("ark-approval").toFile()
  return RulesetApprovalStore.approveExact(root,m,payload,RulesetUserConfirmation.confirmExact(m.id,m.version,m.sha256))
 }


 @Test fun catalogueSurvivesReloadAndReconstructsAuthority() {
  val root=root(); val record=installed(root)
  assertTrue(RulesetCatalogue.record(root,record) is RulesetCatalogueResult.Loaded)
  val loaded=RulesetCatalogue.load(root) as RulesetCatalogueResult.Loaded
  assertEquals(1,loaded.entries.size)
  assertEquals(manifest().sha256,loaded.entries.single().manifest.sha256)
  assertTrue(RulesetCatalogue.loadAuthorities(root).single() is RulesetAuthorityPipelineResult.Authorized)
 }

 @Test fun tamperedPayloadCannotBorrowPersistedIdentity() {
  val root=root(); val record=installed(root); RulesetCatalogue.record(root,record)
  record.payloadFile.appendText(" ")
  assertTrue(RulesetCatalogue.loadAuthorities(root).single() is RulesetAuthorityPipelineResult.Rejected)
 }

 @Test fun corruptCatalogueFailsClosed() {
  val root=root(); val record=installed(root); RulesetCatalogue.record(root,record)
  File(root,"rulesets/catalogue.properties").writeText("count=1\n0.id=../../escape")
  assertTrue(RulesetCatalogue.load(root) is RulesetCatalogueResult.Rejected)
 }

 @Test fun catalogueDoesNotPersistAuthorityCapability() {
  val root=root(); RulesetCatalogue.record(root,installed(root))
  val text=File(root,"rulesets/catalogue.properties").readText()
  assertFalse(text.contains("SemanticAuthorityRuleset"))
  assertFalse(text.contains("PolicyAuthorizedRuleset"))
 }
 @Test fun replacementWithSameLineageLeavesOneActiveEntry() {
  val root=root()
  val first=installed(root)
  assertTrue(RulesetCatalogue.record(root,first) is RulesetCatalogueResult.Loaded)
  val secondBytes=bytes.clone()
  val secondManifest=manifest().copy(version="2")
  val secondApproval=RulesetApprovalStore.approveExact(root,secondManifest,secondBytes,RulesetUserConfirmation.confirmExact(secondManifest.id,secondManifest.version,secondManifest.sha256))
  val second=(RulesetInstaller.install(root,secondManifest,secondBytes,secondApproval) as RulesetInstallResult.Installed).record
  assertTrue(RulesetCatalogue.record(root,second) is RulesetCatalogueResult.Loaded)
  val loaded=RulesetCatalogue.load(root) as RulesetCatalogueResult.Loaded
  assertEquals(1,loaded.entries.size)
  assertEquals("2",loaded.entries.single().manifest.version)
  assertTrue(RulesetCatalogue.loadAuthorities(root).single() is RulesetAuthorityPipelineResult.Authorized)
 }
}
