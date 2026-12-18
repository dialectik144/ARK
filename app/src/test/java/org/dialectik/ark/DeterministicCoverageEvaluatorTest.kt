package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class DeterministicCoverageEvaluatorTest {
 private fun item(id:String)=EvidenceItem(id,"text",SourceRef("pkg","doc-"+id,"1"),1.0,"test")
 private fun bundle(vararg ids:String)=EvidenceBundle("intent",emptyList(),ids.map(::item),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())

 @Test fun retrievalAloneCannotBecomeSemanticSupport() {
  val result=DeterministicCoverageEvaluator.evaluate(bundle("a"),emptyList())
  assertEquals(CoverageState.NOT_APPLICABLE,result.coverage)
  assertTrue(result.uncertaintyFlags.isNotEmpty())
 }

 @Test fun explicitSupportCanEstablishSupportedCoverage() {
  val result=DeterministicCoverageEvaluator.evaluate(bundle("a","b"),listOf(
   EvidenceAssessment("a",EvidenceSupport.SUPPORTS),
   EvidenceAssessment("b",EvidenceSupport.IRRELEVANT)
  ))
  assertEquals(CoverageState.SUPPORTED,result.coverage)
  assertTrue(result.conflicts.isEmpty())
 }

 @Test fun supportAndConflictRemainVisible() {
  val result=DeterministicCoverageEvaluator.evaluate(bundle("a","b"),listOf(
   EvidenceAssessment("a",EvidenceSupport.SUPPORTS),
   EvidenceAssessment("b",EvidenceSupport.CONFLICTS)
  ))
  assertEquals(CoverageState.CONFLICTED,result.coverage)
  assertEquals(listOf("b"),result.conflicts)
 }

 @Test fun unknownInvalidOrDuplicateAssessmentsCannotPromoteCoverage() {
  val unknown=DeterministicCoverageEvaluator.evaluate(bundle("a"),listOf(EvidenceAssessment("a",EvidenceSupport.UNKNOWN)))
  assertEquals(CoverageState.NOT_APPLICABLE,unknown.coverage)

  val foreign=DeterministicCoverageEvaluator.evaluate(bundle("a"),listOf(EvidenceAssessment("other",EvidenceSupport.SUPPORTS)))
  assertEquals(CoverageState.NOT_APPLICABLE,foreign.coverage)

  val duplicate=DeterministicCoverageEvaluator.evaluate(bundle("a"),listOf(
   EvidenceAssessment("a",EvidenceSupport.SUPPORTS),EvidenceAssessment("a",EvidenceSupport.IRRELEVANT)
  ))
  assertEquals(CoverageState.NOT_APPLICABLE,duplicate.coverage)
 }

 @Test fun noEvidenceOrAllIrrelevantIsMissing() {
  assertEquals(CoverageState.MISSING,DeterministicCoverageEvaluator.evaluate(bundle(),emptyList()).coverage)
  assertEquals(CoverageState.MISSING,DeterministicCoverageEvaluator.evaluate(
   bundle("a"),listOf(EvidenceAssessment("a",EvidenceSupport.IRRELEVANT))
  ).coverage)
 }

 @Test fun ambiguousEvidenceIdsCannotBeAssessed() {
  val ambiguous=EvidenceBundle("intent",emptyList(),listOf(item("same"),item("same")),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
  val result=DeterministicCoverageEvaluator.evaluate(ambiguous,listOf(EvidenceAssessment("same",EvidenceSupport.SUPPORTS)))
  assertEquals(CoverageState.NOT_APPLICABLE,result.coverage)
 }
}
