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

 @Test fun callerConstructedAssessmentsCannotGrantSemanticAuthority() {
  for(support in EvidenceSupport.values()) {
   val result=DeterministicCoverageEvaluator.evaluate(
    bundle("a"),
    listOf(EvidenceAssessment("a",support))
   )
   assertEquals(CoverageState.NOT_APPLICABLE,result.coverage)
   assertTrue(result.conflicts.isEmpty())
   assertTrue(result.uncertaintyFlags.isNotEmpty())
  }
 }

 @Test fun detachedAssessmentsCannotExploitIdentityOrCompletenessShapes() {
  val cases=listOf(
   listOf(EvidenceAssessment("other",EvidenceSupport.SUPPORTS)),
   listOf(EvidenceAssessment("a",EvidenceSupport.SUPPORTS),EvidenceAssessment("a",EvidenceSupport.CONFLICTS)),
   listOf(EvidenceAssessment("a",EvidenceSupport.SUPPORTS))
  )
  val bundles=listOf(bundle("a"),bundle("a"),bundle("a","b"))
  for(i in cases.indices) {
   assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(bundles[i],cases[i]).coverage)
  }
 }

 @Test fun ambiguousEvidenceIdentityCannotBePromotedByDetachedAssessment() {
  val ambiguous=EvidenceBundle("intent",emptyList(),listOf(item("same"),item("same")),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
  assertEquals(
   CoverageState.NOT_APPLICABLE,
   DeterministicCoverageEvaluator.evaluate(ambiguous,listOf(EvidenceAssessment("same",EvidenceSupport.SUPPORTS))).coverage
  )
 }

 @Test fun noEvidenceRemainsStructurallyMissing() {
  assertEquals(CoverageState.MISSING,DeterministicCoverageEvaluator.evaluate(bundle(),emptyList()).coverage)
  assertEquals(
   CoverageState.MISSING,
   DeterministicCoverageEvaluator.evaluate(bundle(),listOf(EvidenceAssessment("foreign",EvidenceSupport.SUPPORTS))).coverage
  )
 }
}
