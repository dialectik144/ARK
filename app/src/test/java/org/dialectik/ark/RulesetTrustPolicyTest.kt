package org.dialectik.ark

import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class RulesetTrustPolicyTest {
 private val json="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"k","documentId":"d","revision":"r","spanId":null},"support":"SUPPORTS"}]}"""
 private val bytes=json.toByteArray()
 private val digest=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 private fun manifest(id:String="rules.pack",version:String="1",sha:String=digest)=PackageManifest(
  id,version,"Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),sha,
  "test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)

 private fun lifecycleRegistered():LifecycleRegisteredRuleset {
  val verified=(RulesetIntegrityVerifier.verify(manifest(),bytes) as RulesetIntegrityResult.Verified).payload
  val integrity=(RulesetRegistry.register(verified) as RulesetRegistrationResult.Registered).ruleset
  val checked=RulesetLifecycleRegistry.integrityChecked(integrity)
  val trusted=(RulesetLifecycleRegistry.trust(checked,manifest(),approval()) as RulesetTrustResult.Trusted).ruleset
  return (RulesetLifecycleRegistry.register(trusted) as RulesetLifecycleResult.Registered).ruleset
 }
 private fun approval(m:PackageManifest=manifest(),payload:ByteArray=bytes):RulesetApproval {
  val root=java.nio.file.Files.createTempDirectory("ark-approval").toFile()
  return RulesetApprovalStore.approveExact(root,m,payload,RulesetUserConfirmation.confirmExact(m.id,m.version,m.sha256))
 }


 @Test fun deterministicPolicyAuthorizesOnlyIntegrityBoundIdentity() {
  val predecessor=lifecycleRegistered()
  val out=RulesetTrustPolicy.evaluate(predecessor,manifest(),approval())
  assertTrue(out is RulesetTrustPolicyResult.Authorized)
  val cap=(out as RulesetTrustPolicyResult.Authorized).ruleset
  assertEquals("rules.pack",cap.packageId)
  assertEquals("1",cap.packageVersion)
  assertEquals(digest,cap.payloadSha256)
  assertEquals("ark.exact-user-approved-ruleset.v1",cap.policyId)
  assertEquals(RulesetTrustBasis.EXACT_USER_APPROVAL,cap.basis)
  assertFalse(cap.publisherAuthenticityEstablished)
  assertTrue(cap.semanticAuthorityEligible)
  assertSame(predecessor,cap.lifecyclePredecessor())
 }

 @Test fun identitySubstitutionFailsClosed() {
  val registered=lifecycleRegistered()
  assertTrue(RulesetTrustPolicy.evaluate(registered,manifest(id="other.pack"),approval()) is RulesetTrustPolicyResult.Rejected)
  assertTrue(RulesetTrustPolicy.evaluate(registered,manifest(version="2"),approval()) is RulesetTrustPolicyResult.Rejected)
  assertTrue(RulesetTrustPolicy.evaluate(registered,manifest(sha="a".repeat(64)),approval()) is RulesetTrustPolicyResult.Rejected)
 }

 @Test fun policyCapabilityCannotBeReusedAcrossRulesetInstances() {
  val first=lifecycleRegistered()
  val second=lifecycleRegistered()
  val firstCap=(RulesetTrustPolicy.evaluate(first,manifest(),approval()) as RulesetTrustPolicyResult.Authorized).ruleset
  val secondCap=(RulesetTrustPolicy.evaluate(second,manifest(),approval()) as RulesetTrustPolicyResult.Authorized).ruleset
  assertNotSame(firstCap,secondCap)
  assertSame(first,firstCap.lifecyclePredecessor())
  assertSame(second,secondCap.lifecyclePredecessor())
 }

 @Test fun integrityPolicyDoesNotClaimPublisherOrLocalImportAuthenticity() {
  val cap=(RulesetTrustPolicy.evaluate(lifecycleRegistered(),manifest(),approval()) as RulesetTrustPolicyResult.Authorized).ruleset
  assertFalse(cap.publisherAuthenticityEstablished)
  assertTrue(cap.semanticAuthorityEligible)
 }

 @Test fun successfulPolicyEvaluationStillCannotProduceSemanticAuthority() {
  val cap=(RulesetTrustPolicy.evaluate(lifecycleRegistered(),manifest(),approval()) as RulesetTrustPolicyResult.Authorized).ruleset
  assertTrue(cap.semanticAuthorityEligible)
  val source=SourceRef("k","d","r",null)
  val bundle=EvidenceBundle("test",emptyList(),listOf(EvidenceItem("e1","text",source,1.0,"fixture")),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
  val detached=AvailableRuleset(manifest(),PackageState.AVAILABLE,emptyList())
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,detached).assessments.isEmpty())
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(bundle,listOf(EvidenceAssessment("e1",EvidenceSupport.SUPPORTS))).coverage)
 }
}
