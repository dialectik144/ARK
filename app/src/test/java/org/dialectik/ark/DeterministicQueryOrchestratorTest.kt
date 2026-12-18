package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class DeterministicQueryOrchestratorTest {
 private val empty=ExactEvidenceSelection(
  EvidenceBundle("exact_article_lookup",emptyList(),emptyList(),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList()),
  emptyList(),RetrievalCompleteness.COMPLETE
 )
 @Test fun lookupTextCannotImplicitlyBecomePropositionIdentity() {
  val result=DeterministicQueryOrchestrator.evaluate(null,empty,emptyList())
  assertTrue(result is QueryOrchestrationResult.Unavailable)
  assertTrue((result as QueryOrchestrationResult.Unavailable).reason.contains("proposition ID"))
 }
 @Test fun missingAuthorityFailsClosedAfterPropositionResolution() {
  val result=DeterministicQueryOrchestrator.evaluate("p1",empty,emptyList())
  assertTrue(result is QueryOrchestrationResult.Unavailable)
  assertTrue((result as QueryOrchestrationResult.Unavailable).reason.contains("No installed RULESET"))
 }
 @Test fun rejectedInstalledAuthorityBlocksEvaluation() {
  val result=DeterministicQueryOrchestrator.evaluate("p1",empty,listOf(RulesetAuthorityPipelineResult.Rejected("tampered")))
  assertTrue(result is QueryOrchestrationResult.Unavailable)
 }
}
