package org.dialectik.ark

import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class SemanticAuthorityBridgeTest {
 private val source=SourceRef("knowledge.pack","doc","rev","span")
 private val json="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":"span"},"support":"SUPPORTS"}]}"""
 private val bytes=json.toByteArray()
 private val digest=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 private val manifest=PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),digest,"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
 private fun authority():SemanticAuthorityRuleset {
  val verified=(RulesetIntegrityVerifier.verify(manifest,bytes) as RulesetIntegrityResult.Verified).payload
  val registered=(RulesetRegistry.register(verified) as RulesetRegistrationResult.Registered).ruleset
  val checked=RulesetLifecycleRegistry.integrityChecked(registered)
  val trusted=(RulesetLifecycleRegistry.trust(checked,manifest,approval(manifest,bytes)) as RulesetTrustResult.Trusted).ruleset
  val lifecycle=(RulesetLifecycleRegistry.register(trusted) as RulesetLifecycleResult.Registered).ruleset
  val policy=(RulesetTrustPolicy.evaluate(lifecycle,manifest,approval(manifest,bytes)) as RulesetTrustPolicyResult.Authorized).ruleset
  return (SemanticAuthorityPolicy.authorize(policy) as SemanticAuthorityResult.Authorized).ruleset
 }
 private fun bundle(sourceRef:SourceRef=source)=EvidenceBundle("test",emptyList(),listOf(EvidenceItem("e1","text",sourceRef,1.0,"fixture")),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
 private fun approval(m:PackageManifest=manifest,payload:ByteArray=bytes):RulesetApproval {
  val root=java.nio.file.Files.createTempDirectory("ark-approval").toFile()
  return RulesetApprovalStore.approveExact(root,m,payload,RulesetUserConfirmation.confirmExact(m.id,m.version,m.sha256))
 }


 @Test fun exactAuthorityProducesAssessmentAndCoverage() {
  val authority=authority()
  val production=DeterministicAssessmentProducer.produce("p1",bundle(),authority)
  assertEquals(1,production.assessments.size)
  assertEquals(EvidenceSupport.SUPPORTS,production.assessments.single().support)
  assertEquals(CoverageState.SUPPORTED,DeterministicCoverageEvaluator.evaluate("p1",bundle(),production.assessments,authority).coverage)
 }

 @Test fun detachedAvailableRulesetAndAssessmentRemainFailClosed() {
  val detached=AvailableRuleset(manifest,PackageState.AVAILABLE,listOf(SemanticEvidenceRule("x","p1","e1",source,EvidenceSupport.SUPPORTS)))
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle(),detached).assessments.isEmpty())
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(bundle(),listOf(EvidenceAssessment("e1",EvidenceSupport.SUPPORTS))).coverage)
 }

 @Test fun exactSourceBindingPreventsEvidenceIdentityBorrowing() {
  val authority=authority()
  val replacement=SourceRef("knowledge.pack","doc","different-revision","span")
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle(replacement),authority).assessments.isEmpty())
 }

 @Test fun authorityAndAssessmentCannotBeSwappedAcrossInstances() {
  val first=authority()
  val second=authority()
  val assessments=DeterministicAssessmentProducer.produce("p1",bundle(),first).assessments
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate("p1",bundle(),assessments,second).coverage)
 }

 @Test fun ambiguousEvidenceIdentityFailsClosed() {
  val authority=authority()
  val item=EvidenceItem("e1","text",source,1.0,"fixture")
  val ambiguous=EvidenceBundle("test",emptyList(),listOf(item,item.copy(text="other")),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
  val production=DeterministicAssessmentProducer.produce("p1",ambiguous,authority)
  assertTrue(production.assessments.isEmpty())
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate("p1",ambiguous,production.assessments,authority).coverage)
 }
 @Test fun assessmentCannotReplayAgainstChangedTextWithSameIdAndSource() {
  val authority=authority()
  val original=bundle()
  val assessments=DeterministicAssessmentProducer.produce("p1",original,authority).assessments
  val changed=original.copy(evidence=listOf(original.evidence.single().copy(text="changed text")))
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate("p1",changed,assessments,authority).coverage)
 }
 @Test fun assessmentCannotReplayForDifferentProposition() {
  val authority=authority()
  val original=bundle()
  val assessments=DeterministicAssessmentProducer.produce("p1",original,authority).assessments
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate("p2",original,assessments,authority).coverage)
 }
 @Test fun unassessedSelectedEvidenceCannotBeReportedAsFullySupported() {
  val authority=authority()
  val base=bundle()
  val two=base.copy(evidence=base.evidence+EvidenceItem("e2","text",source.copy(documentId="doc2"),1.0,"fixture"))
  val production=DeterministicAssessmentProducer.produce("p1",two,authority)
  assertEquals(1,production.assessments.size)
  val evaluation=DeterministicCoverageEvaluator.evaluate("p1",two,production.assessments,authority)
  assertEquals(CoverageState.PARTIAL,evaluation.coverage)
  assertTrue(evaluation.uncertaintyFlags.any { it.contains("no authorised semantic assessment") })
 }
}

