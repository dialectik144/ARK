package org.dialectik.ark

sealed interface QueryOrchestrationResult {
 data class Ready(
  val propositionId:String,
  val evidence:ExactEvidenceSelection,
  val evaluation:AuthoritativeEvidenceEvaluation,
  val authority:SemanticAuthorityRuleset
 ):QueryOrchestrationResult
 data class Unavailable(val reason:String,val evidence:ExactEvidenceSelection):QueryOrchestrationResult
}

/**
 * Pre-synthesis deterministic boundary.
 * Article lookup text is deliberately separate from proposition identity.
 * Semantic assessment is permitted only when the caller supplies an explicit,
 * non-blank proposition ID and exactly one installed RULESET authority reloads.
 */
object DeterministicQueryOrchestrator {
 fun evaluate(
  propositionId:String?,
  evidence:ExactEvidenceSelection,
  installedAuthorities:List<RulesetAuthorityPipelineResult>
 ):QueryOrchestrationResult {
  val id=propositionId?.trim()
  if(id.isNullOrEmpty()) return QueryOrchestrationResult.Unavailable(
   "Semantic coverage requires an explicitly resolved proposition ID.",evidence
  )
  val authorized=installedAuthorities.filterIsInstance<RulesetAuthorityPipelineResult.Authorized>()
  val rejected=installedAuthorities.filterIsInstance<RulesetAuthorityPipelineResult.Rejected>()
  if(rejected.isNotEmpty()) return QueryOrchestrationResult.Unavailable(
   "At least one installed RULESET failed authority reconstruction.",evidence
  )
  if(authorized.size!=1) return QueryOrchestrationResult.Unavailable(
   if(authorized.isEmpty()) "No installed RULESET authority is available."
   else "Multiple RULESET authorities require an explicit selection policy.",
   evidence
  )
  val authority=authorized.single().ruleset
  val evaluation=AuthoritativeEvidenceEvaluator.evaluate(id,evidence,authority)
  return QueryOrchestrationResult.Ready(id,evidence,evaluation,authority)
 }
}
