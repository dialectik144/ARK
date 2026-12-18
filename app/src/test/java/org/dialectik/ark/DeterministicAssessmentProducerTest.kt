package org.dialectik.ark
import org.junit.Assert.*
import org.junit.Test
class DeterministicAssessmentProducerTest {
 private val source=SourceRef("knowledge.pack","doc","rev","span")
 private val evidence=EvidenceItem("e1","source text",source,1.0,"fixture")
 private val bundle=EvidenceBundle("test",emptyList(),listOf(evidence),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
 private val manifest=PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",80,"a".repeat(64),"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
 private fun rule(id:String="r1",proposition:String="p1",evidenceId:String="e1",ref:SourceRef=source,support:EvidenceSupport=EvidenceSupport.SUPPORTS)=SemanticEvidenceRule(id,proposition,evidenceId,ref,support)
 private fun ruleset(rules:List<SemanticEvidenceRule>,state:PackageState=PackageState.AVAILABLE,m:PackageManifest=manifest)=AvailableRuleset(m,state,rules)
 @Test fun availableRulesetCanProduceExactBoundAssessment() {
  val out=DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule())))
  assertEquals(listOf(EvidenceAssessment("e1",EvidenceSupport.SUPPORTS)),out.assessments)
  assertTrue(out.uncertaintyFlags.isEmpty())
 }
 @Test fun unavailableOrWrongPayloadCannotAssertAuthority() {
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule()),PackageState.REGISTERED)).assessments.isEmpty())
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule()),m=manifest.copy(payloadType=PackagePayloadType.INDEX))).assessments.isEmpty())
 }
 @Test fun sourceOrEvidenceMismatchFailsClosed() {
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule(evidenceId="foreign")))).assessments.isEmpty())
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule(ref=source.copy(revision="other"))))).assessments.isEmpty())
 }
 @Test fun duplicateAuthorityFailsClosed() {
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule(),rule()))).assessments.isEmpty())
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle.copy(evidence=listOf(evidence,evidence)),ruleset(listOf(rule()))).assessments.isEmpty())
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule("r1"),rule("r2",support=EvidenceSupport.CONFLICTS)))).assessments.isEmpty())
 }
 @Test fun unknownOrMissingRulesCannotPromote() {
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule(support=EvidenceSupport.UNKNOWN)))).assessments.isEmpty())
  assertTrue(DeterministicAssessmentProducer.produce("other",bundle,ruleset(listOf(rule()))).assessments.isEmpty())
 }
 @Test fun incompleteAssessmentStillFailsCoverageClosed() {
  val out=DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule())))
  val larger=bundle.copy(evidence=listOf(evidence,EvidenceItem("e2","other",source.copy(spanId="other"),0.5,"fixture")))
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(larger,out.assessments).coverage)
 }
 @Test fun invalidManifestFailsClosed() {
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,ruleset(listOf(rule()),m=manifest.copy(sha256="bad"))).assessments.isEmpty())
 }
}
