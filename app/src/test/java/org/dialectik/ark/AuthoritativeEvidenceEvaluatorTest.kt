package org.dialectik.ark

import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class AuthoritativeEvidenceEvaluatorTest {
 private val source=SourceRef("knowledge.pack","doc","rev","span")
 private val json="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":"span"},"support":"SUPPORTS"}]}"""
 private val bytes=json.toByteArray()
 private val digest=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 private val manifest=PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),digest,"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)

 private fun authority():SemanticAuthorityRuleset {
  val verified=(RulesetIntegrityVerifier.verify(manifest,bytes) as RulesetIntegrityResult.Verified).payload
  val registered=(RulesetRegistry.register(verified) as RulesetRegistrationResult.Registered).ruleset
  val checked=RulesetLifecycleRegistry.integrityChecked(registered)
  val trusted=(RulesetLifecycleRegistry.trust(checked,manifest,approval()) as RulesetTrustResult.Trusted).ruleset
  val lifecycle=(RulesetLifecycleRegistry.register(trusted) as RulesetLifecycleResult.Registered).ruleset
  val policy=(RulesetTrustPolicy.evaluate(lifecycle,manifest,approval(manifest,bytes)) as RulesetTrustPolicyResult.Authorized).ruleset
  return (SemanticAuthorityPolicy.authorize(policy) as SemanticAuthorityResult.Authorized).ruleset
 }

 private fun selection(item:EvidenceItem=EvidenceItem("e1","text",source,1.0,"exact"))=
  ExactEvidenceSelection(
   EvidenceBundle("exact_article_lookup",emptyList(),listOf(item),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),listOf("Semantic coverage has not been evaluated.")),
   listOf(ArchiveEvidenceOutcome.Match("archive",item)),
   RetrievalCompleteness.COMPLETE
  )
 private fun approval(m:PackageManifest=manifest,payload:ByteArray=bytes):RulesetApproval {
  val root=java.nio.file.Files.createTempDirectory("ark-approval").toFile()
  return RulesetApprovalStore.approveExact(root,m,payload,RulesetUserConfirmation.confirmExact(m.id,m.version,m.sha256))
 }


 @Test fun retrievedEvidenceFlowsThroughAuthorityToSupportedCoverage() {
  val result=AuthoritativeEvidenceEvaluator.evaluate("p1",selection(),authority())
  assertEquals(CoverageState.SUPPORTED,result.bundle.coverage)
  assertEquals(1,result.assessments.size)
  assertFalse(result.bundle.uncertaintyFlags.contains("Semantic coverage has not been evaluated."))
 }

 @Test fun provenanceReplacementCannotGainCoverage() {
  val replaced=EvidenceItem("e1","text",source.copy(revision="other"),1.0,"exact")
  val result=AuthoritativeEvidenceEvaluator.evaluate("p1",selection(replaced),authority())
  assertEquals(CoverageState.MISSING,result.bundle.coverage)
  assertTrue(result.assessments.isEmpty())
 }

 @Test fun retrievalUncertaintySurvivesSemanticEvaluation() {
  val base=selection()
  val partial=base.copy(
   bundle=base.bundle.copy(uncertaintyFlags=base.bundle.uncertaintyFlags+"archive: lookup/read unavailable"),
   retrievalCompleteness=RetrievalCompleteness.PARTIAL
  )
  val result=AuthoritativeEvidenceEvaluator.evaluate("p1",partial,authority())
  assertTrue(result.bundle.uncertaintyFlags.contains("archive: lookup/read unavailable"))
  assertEquals(CoverageState.SUPPORTED,result.bundle.coverage)
 }

 @Test fun ambiguousRetrievedEvidenceFailsClosed() {
  val item=selection().bundle.evidence.single()
  val ambiguous=selection().copy(bundle=selection().bundle.copy(evidence=listOf(item,item.copy(text="other"))))
  val result=AuthoritativeEvidenceEvaluator.evaluate("p1",ambiguous,authority())
  assertEquals(CoverageState.NOT_APPLICABLE,result.bundle.coverage)
  assertTrue(result.assessments.isEmpty())
 }
}
