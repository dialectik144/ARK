package org.dialectik.ark

import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class RulesetLifecycleRegistryTest {
 private val json="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"k","documentId":"d","revision":"r","spanId":null},"support":"SUPPORTS"}]}"""
 private val bytes=json.toByteArray()
 private val digest=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 private fun manifest(id:String="rules.pack",version:String="1",sha:String=digest)=PackageManifest(
  id,version,"Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),sha,
  "test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
 private fun registered():IntegrityRegisteredRuleset {
  val verified=(RulesetIntegrityVerifier.verify(manifest(),bytes) as RulesetIntegrityResult.Verified).payload
  return (RulesetRegistry.register(verified) as RulesetRegistrationResult.Registered).ruleset
 }

 @Test fun exactIdentityAndAcceptedTrustCanTraverseLifecycleGate() {
  val out=RulesetLifecycleRegistry.register(registered(),manifest(),RulesetTrustAssessment(true,"test-policy-v1"))
  assertTrue(out is RulesetLifecycleResult.Registered)
  val cap=(out as RulesetLifecycleResult.Registered).ruleset
  assertEquals("rules.pack",cap.packageId); assertEquals("1",cap.packageVersion); assertEquals(digest,cap.payloadSha256)
  assertEquals("r1",cap.rules.single().ruleId)
 }

 @Test fun rejectedTrustFailsClosed() {
  assertTrue(RulesetLifecycleRegistry.register(registered(),manifest(),RulesetTrustAssessment(false,"test-policy-v1")) is RulesetLifecycleResult.Rejected)
 }

 @Test fun packageVersionAndDigestSubstitutionFailClosed() {
  val reg=registered()
  assertTrue(RulesetLifecycleRegistry.register(reg,manifest(id="other.pack"),RulesetTrustAssessment(true,"p")) is RulesetLifecycleResult.Rejected)
  assertTrue(RulesetLifecycleRegistry.register(reg,manifest(version="2"),RulesetTrustAssessment(true,"p")) is RulesetLifecycleResult.Rejected)
  assertTrue(RulesetLifecycleRegistry.register(reg,manifest(sha="a".repeat(64)),RulesetTrustAssessment(true,"p")) is RulesetLifecycleResult.Rejected)
 }

 @Test fun lifecycleCapabilityStillDoesNotGrantSemanticAuthority() {
  val cap=(RulesetLifecycleRegistry.register(registered(),manifest(),RulesetTrustAssessment(true,"p")) as RulesetLifecycleResult.Registered).ruleset
  assertEquals(1,cap.rules.size)
  val source=SourceRef("k","d","r",null)
  val bundle=EvidenceBundle("test",emptyList(),listOf(EvidenceItem("e1","text",source,1.0,"fixture")),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
  val detached=AvailableRuleset(manifest(),PackageState.AVAILABLE,cap.rules)
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,detached).assessments.isEmpty())
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(bundle,listOf(EvidenceAssessment("e1",EvidenceSupport.SUPPORTS))).coverage)
 }
}
