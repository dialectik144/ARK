package org.dialectik.ark

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class RulesetInstallerTest {
 private val json="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":"span"},"support":"SUPPORTS"}]}"""
 private val bytes=json.toByteArray()
 private fun manifest():PackageManifest {
  val digest=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
  return PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),digest,"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
 }
 private fun root():File=java.nio.file.Files.createTempDirectory("ark-ruleset").toFile().apply { deleteOnExit() }
 private fun approval(m:PackageManifest=manifest(),payload:ByteArray=bytes):RulesetApproval {
  val root=java.nio.file.Files.createTempDirectory("ark-approval").toFile()
  return RulesetApprovalStore.approveExact(root,m,payload,RulesetUserConfirmation.confirmExact(m.id,m.version,m.sha256))
 }


 @Test fun installSnapshotsExactBytesAndReconstructsAuthority() {
  val result=RulesetInstaller.install(root(),manifest(),bytes,approval())
  assertTrue(result is RulesetInstallResult.Installed)
  val record=(result as RulesetInstallResult.Installed).record
  assertArrayEquals(bytes,record.payloadFile.readBytes())
  assertTrue(RulesetInstaller.loadAuthority(record) is RulesetAuthorityPipelineResult.Authorized)
 }

 @Test fun callerMutationAfterInstallCannotChangeStoredPayload() {
  val mutable=bytes.copyOf()
  val result=RulesetInstaller.install(root(),manifest(),mutable,approval()) as RulesetInstallResult.Installed
  mutable[0]=' '.code.toByte()
  assertArrayEquals(bytes,result.record.payloadFile.readBytes())
  assertTrue(RulesetInstaller.loadAuthority(result.record) is RulesetAuthorityPipelineResult.Authorized)
 }

 @Test fun tamperedStoredBytesFailAuthorityReconstruction() {
  val result=RulesetInstaller.install(root(),manifest(),bytes,approval()) as RulesetInstallResult.Installed
  result.record.payloadFile.appendText(" ")
  assertTrue(RulesetInstaller.loadAuthority(result.record) is RulesetAuthorityPipelineResult.Rejected)
 }

 @Test fun rejectedTrustIsNotInstalled() {
  val root=root()
  val result=RulesetAuthorityPipeline.authorize(manifest(),bytes,RulesetTrustAssessment(false,"explicit-test-policy"))
  assertTrue(result is RulesetAuthorityPipelineResult.Rejected)
  assertFalse(File(root,"rulesets").listFiles()?.any() ?: false)
 }

 @Test fun malformedRulesetIsNotApprovedOrInstalledDespiteMatchingManifest() {
  val malformed="{}".toByteArray()
  val digest=MessageDigest.getInstance("SHA-256").digest(malformed).joinToString(""){"%02x".format(it)}
  val bad=manifest().copy(bytes=malformed.size.toLong(),sha256=digest)
  val root=root()
  assertThrows(IllegalArgumentException::class.java) { approval(bad,malformed) }
  val result=RulesetInstaller.install(root,bad,malformed,approval())
  assertTrue(result is RulesetInstallResult.Rejected)
  assertFalse(File(root,"rulesets").listFiles()?.any() ?: false)
 }
}
