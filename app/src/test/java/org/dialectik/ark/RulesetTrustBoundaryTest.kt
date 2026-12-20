package org.dialectik.ark

import java.io.File
import java.lang.reflect.Modifier
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Properties
import org.junit.Assert.*
import org.junit.Test

class RulesetTrustBoundaryTest {
 private val json="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":null},"support":"SUPPORTS"}]}"""
 private val bytes=json.toByteArray()
 private fun digest(payload:ByteArray=bytes)=MessageDigest.getInstance("SHA-256").digest(payload).joinToString(""){"%02x".format(it)}
 private fun manifest(id:String="rules.pack",version:String="1",payload:ByteArray=bytes)=PackageManifest(
  id,version,"Rules","Fixture","https://example.org/rules.json","json",payload.size.toLong(),digest(payload),
  "test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
 private fun root():File=Files.createTempDirectory("ark-ruleset-boundary").toFile()

 private fun confirm(m:PackageManifest=manifest())=
  RulesetUserConfirmation.confirmExact(m.id,m.version,m.sha256)

 @Test fun approvalPolicyAndSemanticAuthorityAreNonForgeableCapabilities() {
  listOf(RulesetApproval::class.java,PolicyAuthorizedRuleset::class.java,SemanticAuthorityRuleset::class.java).forEach { type ->
   assertTrue(type.name+" must not be an open interface",!type.isInterface)
   assertTrue(type.name+" must be final",Modifier.isFinal(type.modifiers))
   val declared=type.declaredConstructors.filterNot { it.isSynthetic }
   assertTrue(type.name+" must declare its private constructor",declared.isNotEmpty())
   assertTrue(type.name+" must not expose a public constructor",
    declared.all { Modifier.isPrivate(it.modifiers) })
  }
 }

 @Test fun caseA_verifiedAndStructurallyValidButUnconfirmedCreatesNoApproval() {
  val root=root()
  val m=manifest()
  // Confirm manifest, exact-byte integrity, and structural registration all succeed independently.
  val verified=(RulesetIntegrityVerifier.verify(m,bytes) as RulesetIntegrityResult.Verified).payload
  assertTrue(RulesetRegistry.register(verified) is RulesetRegistrationResult.Registered)

  // Missing confirmation must fail closed and persist nothing.
  assertThrows(IllegalArgumentException::class.java) {
   RulesetApprovalStore.approveExact(root,m,bytes,null)
  }
  assertNull(RulesetApprovalStore.loadExact(root,m))

  // Explicit decline (confirmed = false) must fail closed and persist nothing.
  val declined=RulesetUserConfirmation.declineExact(m.id,m.version,m.sha256)
  assertThrows(IllegalArgumentException::class.java) {
   RulesetApprovalStore.approveExact(root,m,bytes,declined)
  }
  assertNull(RulesetApprovalStore.loadExact(root,m))
 }

 @Test fun caseB_verifiedAndExplicitlyConfirmedConstructsApprovalAndAuthorizes() {
  val root=root()
  val m=manifest()
  val approved=RulesetApprovalStore.approveExact(root,m,bytes,confirm(m))
  assertTrue(approved.explicitlyConfirmed)
  assertTrue(approved.matches(m))
  assertEquals(RulesetApprovalStore.USER_APPROVAL_POLICY,approved.policyId)
  val authorized=RulesetAuthorityPipeline.authorize(m,bytes,approved)
  assertTrue(authorized is RulesetAuthorityPipelineResult.Authorized)
 }

 @Test fun caseC_confirmationIdentityMismatchIsRejected() {
  val root=root()
  val manifestA=manifest(id="rules.a")
  val manifestB=manifest(id="rules.b")
  val confirmationForA=confirm(manifestA)
  assertThrows(IllegalArgumentException::class.java) {
   RulesetApprovalStore.approveExact(root,manifestB,bytes,confirmationForA)
  }
  assertNull(RulesetApprovalStore.loadExact(root,manifestB))

  val wrongPolicy=RulesetUserConfirmation.confirmExact(manifestB.id,manifestB.version,manifestB.sha256,"other.policy")
  assertThrows(IllegalArgumentException::class.java) {
   RulesetApprovalStore.approveExact(root,manifestB,bytes,wrongPolicy)
  }
  assertNull(RulesetApprovalStore.loadExact(root,manifestB))
 }

 @Test fun caseD_digestChangeAfterConfirmationIsRejected() {
  val root=root()
  val originalManifest=manifest()
  val confirmationForOriginal=confirm(originalManifest)
  val modifiedBytes=(json+" ").toByteArray()
  val modifiedManifest=manifest(payload=modifiedBytes)

  // Candidate bytes changed while manifest stayed original -> integrity fails.
  assertThrows(IllegalArgumentException::class.java) {
   RulesetApprovalStore.approveExact(root,originalManifest,modifiedBytes,confirmationForOriginal)
  }
  // Candidate manifest and bytes both updated to new digest, but confirmation is for old digest -> rejected.
  assertThrows(IllegalArgumentException::class.java) {
   RulesetApprovalStore.approveExact(root,modifiedManifest,modifiedBytes,confirmationForOriginal)
  }
  assertNull(RulesetApprovalStore.loadExact(root,modifiedManifest))
 }

 @Test fun caseE_versionMismatchConfirmationIsRejected() {
  val root=root()
  val v1=manifest(version="1")
  val v2=manifest(version="2")
  val confirmationForV1=confirm(v1)
  assertThrows(IllegalArgumentException::class.java) {
   RulesetApprovalStore.approveExact(root,v2,bytes,confirmationForV1)
  }
  assertNull(RulesetApprovalStore.loadExact(root,v2))
 }

 @Test fun caseF_persistedApprovalRetainsConfirmationAndIdentityBindingAcrossReload() {
  val root=root()
  val m=manifest()
  val approved=RulesetApprovalStore.approveExact(root,m,bytes,confirm(m))
  val reloaded=RulesetApprovalStore.loadExact(root,m)
  assertNotNull(reloaded)
  assertTrue(reloaded!!.explicitlyConfirmed)
  assertEquals(approved.packageId,reloaded.packageId)
  assertEquals(approved.packageVersion,reloaded.packageVersion)
  assertEquals(approved.payloadSha256,reloaded.payloadSha256)
  assertEquals(approved.policyId,reloaded.policyId)
  assertTrue(RulesetAuthorityPipeline.authorize(m,bytes,reloaded) is RulesetAuthorityPipelineResult.Authorized)

  // Persisted approval without explicitlyConfirmed=true must fail closed on reload.
  val file=File(root,"ruleset-approvals").listFiles()!!.single { it.name.endsWith(".properties") }
  val original=Properties().also { file.inputStream().use(it::load) }
  val missingConfirmation=Properties().apply { putAll(original); remove("explicitlyConfirmed") }
  file.outputStream().use { missingConfirmation.store(it,"missing confirmation") }
  assertNull(RulesetApprovalStore.loadExact(root,m))

  val falseConfirmation=Properties().apply { putAll(original); setProperty("explicitlyConfirmed","false") }
  file.outputStream().use { falseConfirmation.store(it,"false confirmation") }
  assertNull(RulesetApprovalStore.loadExact(root,m))
 }

 @Test fun caseG_unconfirmedMissingAndLegacyCallerTrustNeverAuthorize() {
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(),bytes,null) is RulesetAuthorityPipelineResult.Rejected)
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(),bytes,RulesetTrustAssessment(false,"legacy")) is RulesetAuthorityPipelineResult.Rejected)
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(),bytes,RulesetTrustAssessment(true,"legacy")) is RulesetAuthorityPipelineResult.Rejected)
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(),bytes,RulesetTrustAssessment(true,RulesetApprovalStore.USER_APPROVAL_POLICY)) is RulesetAuthorityPipelineResult.Rejected)
 }

 @Test fun approvalForOnePackageCannotAuthorizeAnotherIdentityOrChangedPayload() {
  val m=manifest()
  val approved=RulesetApprovalStore.approveExact(root(),m,bytes,confirm(m))
  val otherId=manifest(id="other.pack")
  val otherVersion=manifest(version="2")
  val changedPayload=bytes+" ".toByteArray()
  assertTrue(RulesetAuthorityPipeline.authorize(otherId,bytes,approved) is RulesetAuthorityPipelineResult.Rejected)
  assertTrue(RulesetAuthorityPipeline.authorize(otherVersion,bytes,approved) is RulesetAuthorityPipelineResult.Rejected)
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(),changedPayload,approved) is RulesetAuthorityPipelineResult.Rejected)
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(payload=changedPayload),changedPayload,approved) is RulesetAuthorityPipelineResult.Rejected)
 }

 @Test fun persistedApprovalTamperingIsRejectedOnReload() {
  val root=root()
  val m=manifest()
  RulesetApprovalStore.approveExact(root,m,bytes,confirm(m))
  val files=File(root,"ruleset-approvals").listFiles()!!.filter { it.name.endsWith(".properties") }
  assertEquals(1,files.size)
  val file=files.single()
  val original=Properties().also { file.inputStream().use(it::load) }
  listOf("id" to "other.pack","version" to "2","sha256" to "f".repeat(64),"policyId" to "other.policy","explicitlyConfirmed" to "false").forEach { (key,value) ->
   val tampered=Properties().apply { putAll(original); setProperty(key,value) }
   file.outputStream().use { tampered.store(it,"tampered") }
   assertNull(key, RulesetApprovalStore.loadExact(root,m))
  }
 }

 @Test fun approvalValidationRejectsMalformedPayloadEvenIfManifestMatches() {
  val root=root()
  val malformed="{}".toByteArray()
  val m=manifest(payload=malformed)
  assertThrows(IllegalArgumentException::class.java) { RulesetApprovalStore.approveExact(root,m,malformed,confirm(m)) }
  assertNull(RulesetApprovalStore.loadExact(root,m))
 }

 @Test fun approvalPolicyRequiresExactUserPolicyForLifecycleAndPolicy() {
  val root=root()
  val m=manifest()
  val approval=RulesetApprovalStore.approveExact(root,m,bytes,confirm(m))
  val verified=(RulesetIntegrityVerifier.verify(m,bytes) as RulesetIntegrityResult.Verified).payload
  val registered=(RulesetRegistry.register(verified) as RulesetRegistrationResult.Registered).ruleset
  val checked=RulesetLifecycleRegistry.integrityChecked(registered)
  val trusted=(RulesetLifecycleRegistry.trust(checked,m,approval) as RulesetTrustResult.Trusted).ruleset
  val lifecycle=(RulesetLifecycleRegistry.register(trusted) as RulesetLifecycleResult.Registered).ruleset
  val policy=(RulesetTrustPolicy.evaluate(lifecycle,m,approval) as RulesetTrustPolicyResult.Authorized).ruleset
  assertEquals(m.id,policy.packageId); assertEquals(m.version,policy.packageVersion); assertEquals(m.sha256,policy.payloadSha256)
  val otherLifecycle=(RulesetLifecycleRegistry.register(
   (RulesetLifecycleRegistry.trust(
    RulesetLifecycleRegistry.integrityChecked(
     (RulesetRegistry.register(
      (RulesetIntegrityVerifier.verify(m,bytes) as RulesetIntegrityResult.Verified).payload
     ) as RulesetRegistrationResult.Registered).ruleset
    ),m,approval
   ) as RulesetTrustResult.Trusted).ruleset
  ) as RulesetLifecycleResult.Registered).ruleset
  val authorized=(SemanticAuthorityPolicy.authorize(policy) as SemanticAuthorityResult.Authorized).ruleset
  assertNotSame(lifecycle,otherLifecycle)
  assertTrue(authorized.rulesForAssessment().size==1)
 }
}
