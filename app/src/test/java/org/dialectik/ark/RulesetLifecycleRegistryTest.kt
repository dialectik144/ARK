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
 private fun integrityRegistered():IntegrityRegisteredRuleset {
  val verified=(RulesetIntegrityVerifier.verify(manifest(),bytes) as RulesetIntegrityResult.Verified).payload
  return (RulesetRegistry.register(verified) as RulesetRegistrationResult.Registered).ruleset
 }
 private fun integrityChecked()=RulesetLifecycleRegistry.integrityChecked(integrityRegistered())
 private fun approval(m:PackageManifest=manifest()):RulesetApproval {
  val root=java.nio.file.Files.createTempDirectory("ark-approval").toFile()
  return RulesetApprovalStore.approveExact(root,m,bytes,RulesetUserConfirmation.confirmExact(m.id,m.version,m.sha256))
 }

 @Test fun sameInstanceCapabilityTraversesIntegrityTrustAndRegistration() {
  val trusted=RulesetLifecycleRegistry.trust(integrityChecked(),manifest(),approval())
  assertTrue(trusted is RulesetTrustResult.Trusted)
  val out=RulesetLifecycleRegistry.register((trusted as RulesetTrustResult.Trusted).ruleset)
  assertTrue(out is RulesetLifecycleResult.Registered)
  val cap=(out as RulesetLifecycleResult.Registered).ruleset
  assertEquals("rules.pack",cap.packageId); assertEquals("1",cap.packageVersion); assertEquals(digest,cap.payloadSha256)
  assertEquals(RulesetApprovalStore.USER_APPROVAL_POLICY,cap.trustPolicyId); assertEquals("r1",cap.rules.single().ruleId)
 }

 @Test fun missingExactApprovalCannotAdvanceInstance() {
  val wrongManifest=manifest(id="other.pack")
  assertTrue(RulesetLifecycleRegistry.trust(integrityChecked(),manifest(),approval(wrongManifest)) is RulesetTrustResult.Rejected)
  val wrongVersion=manifest(version="2")
  assertTrue(RulesetLifecycleRegistry.trust(integrityChecked(),manifest(),approval(wrongVersion)) is RulesetTrustResult.Rejected)
 }

 @Test fun packageVersionAndDigestSubstitutionFailAtTrustTransition() {
  val checked=integrityChecked()
  val originalApproval=approval()
  assertTrue(RulesetLifecycleRegistry.trust(checked,manifest(id="other.pack"),originalApproval) is RulesetTrustResult.Rejected)
  assertTrue(RulesetLifecycleRegistry.trust(checked,manifest(version="2"),originalApproval) is RulesetTrustResult.Rejected)
  assertTrue(RulesetLifecycleRegistry.trust(checked,manifest(sha="a".repeat(64)),originalApproval) is RulesetTrustResult.Rejected)
 }

 @Test fun lifecycleCapabilityStillDoesNotGrantSemanticAuthority() {
  val trusted=(RulesetLifecycleRegistry.trust(integrityChecked(),manifest(),approval()) as RulesetTrustResult.Trusted).ruleset
  val cap=(RulesetLifecycleRegistry.register(trusted) as RulesetLifecycleResult.Registered).ruleset
  val source=SourceRef("k","d","r",null)
  val bundle=EvidenceBundle("test",emptyList(),listOf(EvidenceItem("e1","text",source,1.0,"fixture")),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
  val detached=AvailableRuleset(manifest(),PackageState.AVAILABLE,cap.rules)
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,detached).assessments.isEmpty())
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(bundle,listOf(EvidenceAssessment("e1",EvidenceSupport.SUPPORTS))).coverage)
 }
}
