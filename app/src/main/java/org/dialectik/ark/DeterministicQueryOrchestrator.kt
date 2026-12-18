package org.dialectik.ark

sealed interface QueryOrchestrationResult {
 data class Unavailable(val reason:String,val evidence:ExactEvidenceSelection):QueryOrchestrationResult
}

internal data class CheckedQuerySnapshot(
 val propositionId:String,val evidence:ExactEvidenceSelection,val evaluation:AuthoritativeEvidenceEvaluation,val authority:SemanticAuthorityRuleset
)

object DeterministicQueryOrchestrator {
 private class Ready(
  val propositionId:String,val evidence:ExactEvidenceSelection,val evaluation:AuthoritativeEvidenceEvaluation,val authority:SemanticAuthorityRuleset
 ):QueryOrchestrationResult

 fun evaluate(propositionId:String?,evidence:ExactEvidenceSelection,installedAuthorities:List<RulesetAuthorityPipelineResult>):QueryOrchestrationResult {
  val id=propositionId
  if(id.isNullOrBlank() || id!=id.trim()) return QueryOrchestrationResult.Unavailable(
   "Semantic coverage requires an exact canonical proposition ID.",evidence)
  val authorized=installedAuthorities.filterIsInstance<RulesetAuthorityPipelineResult.Authorized>()
  val rejected=installedAuthorities.filterIsInstance<RulesetAuthorityPipelineResult.Rejected>()
  if(rejected.isNotEmpty()) return QueryOrchestrationResult.Unavailable("At least one installed RULESET failed authority reconstruction.",evidence)
  if(authorized.size!=1) return QueryOrchestrationResult.Unavailable(
   if(authorized.isEmpty()) "No installed RULESET authority is available." else "Multiple RULESET authorities require an explicit selection policy.",evidence)
  val authority=authorized.single().ruleset
  val evaluation=AuthoritativeEvidenceEvaluator.evaluate(id,evidence,authority)
  return Ready(id,evidence,evaluation,authority)
 }

 internal fun checkedSnapshot(result:QueryOrchestrationResult):CheckedQuerySnapshot? =
  (result as? Ready)?.let { CheckedQuerySnapshot(it.propositionId,it.evidence,it.evaluation,it.authority) }
}
