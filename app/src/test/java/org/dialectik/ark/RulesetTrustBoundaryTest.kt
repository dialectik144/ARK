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

 @Test fun unconfirmedMissingAndLegacyCallerTrustNeverAuthorize() {
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(),bytes,null) is RulesetAuthorityPipelineResult.Rejected)
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(),bytes,RulesetTrustAssessment(false,"legacy")) is RulesetAuthorityPipelineResult.Rejected)
  assertTrue(RulesetAuthorityPipeline.authorize(manifest(),bytes,RulesetTrustAssessment(true,"legacy")) is RulesetAuthorityPipelineResult.Rejected)
 }

 @Test fun approvalForOnePackageCannotAuthorizeAnotherIdentityOrChangedPayload() {
  val approved=RulesetApprovalStore.approveExact(root(),manifest(),bytes)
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
  RulesetApprovalStore.approveExact(root,m,bytes)
  val files=File(root,"ruleset-approvals").listFiles()!!.filter { it.name.endsWith(".properties") }
  assertEquals(1,files.size)
  val file=files.single()
  val original=Properties().also { file.inputStream().use(it::load) }
  listOf("id" to "other.pack","version" to "2","sha256" to "f".repeat(64),"policyId" to "other.policy").forEach { (key,value) ->
   val tampered=Properties().apply { putAll(original); setProperty(key,value) }
   file.outputStream().use { tampered.store(it,"tampered") }
   assertNull(key, RulesetApprovalStore.loadExact(root,m))
  }
 }

 @Test fun approvalValidationRejectsMalformedPayloadEvenIfManifestMatches() {
  val root=root()
  val malformed="{}".toByteArray()
  val m=manifest(payload=malformed)
  assertThrows(IllegalArgumentException::class.java) { RulesetApprovalStore.approveExact(root,m,malformed) }
  assertNull(RulesetApprovalStore.loadExact(root,m))
 }

 @Test fun approvalPolicyRequiresExactUserPolicyForLifecycleAndPolicy() {
  val root=root()
  val m=manifest()
  val approval=RulesetApprovalStore.approveExact(root,m,bytes)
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
