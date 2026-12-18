package org.dialectik.ark
import org.junit.Assert.*
import org.junit.Test

class DeterministicAssessmentProducerTest {
 private val source=SourceRef("knowledge.pack","doc","rev","span")
 private val evidence=EvidenceItem("e1","source text",source,1.0,"fixture")
 private val bundle=EvidenceBundle("test",emptyList(),listOf(evidence),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
 private val manifest=PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",80,"a".repeat(64),"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
 private fun rule(support:EvidenceSupport=EvidenceSupport.SUPPORTS)=SemanticEvidenceRule("r1","p1","e1",source,support)

 @Test fun callerConstructedAvailableRulesetCannotBorrowManifestAuthority() {
  val detached=AvailableRuleset(manifest,PackageState.AVAILABLE,listOf(rule()))
  val out=DeterministicAssessmentProducer.produce("p1",bundle,detached)
  assertTrue(out.assessments.isEmpty())
  assertTrue(out.uncertaintyFlags.isNotEmpty())
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(bundle,out.assessments).coverage)
 }

 @Test fun callerControlledSemanticSupportCannotBeFabricated() {
  for(support in listOf(EvidenceSupport.SUPPORTS,EvidenceSupport.CONFLICTS,EvidenceSupport.IRRELEVANT)) {
   val detached=AvailableRuleset(manifest,PackageState.AVAILABLE,listOf(rule(support)))
   assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,detached).assessments.isEmpty())
  }
 }

 @Test fun structurallyValidManifestIsNotPackageAuthority() {
  assertTrue(manifest.problems().isEmpty())
  val detached=AvailableRuleset(manifest,PackageState.AVAILABLE,listOf(rule()))
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,detached).assessments.isEmpty())
 }
}
