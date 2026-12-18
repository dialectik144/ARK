package org.dialectik.ark

sealed interface PropositionResolution {
 data class Resolved(val propositionId:String):PropositionResolution
 data class Unavailable(val reason:String):PropositionResolution
}

/**
 * Resolves proposition identity only from exact evidence identity/source pairs
 * already selected from installed knowledge and the one reconstructed authority.
 * Query wording is never treated as proposition authority.
 */
object PropositionResolver {
 fun resolve(
  evidence:ExactEvidenceSelection,
  installedAuthorities:List<RulesetAuthorityPipelineResult>
 ):PropositionResolution {
  if(evidence.bundle.evidence.isEmpty()) return PropositionResolution.Unavailable("No local evidence is available for proposition resolution.")
  if(installedAuthorities.any { it is RulesetAuthorityPipelineResult.Rejected })
   return PropositionResolution.Unavailable("At least one installed RULESET failed authority reconstruction.")
  val authorized=installedAuthorities.filterIsInstance<RulesetAuthorityPipelineResult.Authorized>()
  if(authorized.size!=1) return PropositionResolution.Unavailable(
   if(authorized.isEmpty()) "No installed RULESET authority is available."
   else "Multiple RULESET authorities require an explicit selection policy."
  )
  val exact=evidence.bundle.evidence.map { it.id to it.source }.toSet()
  val propositions=authorized.single().ruleset.rulesForAssessment()
   .filter { (it.evidenceId to it.source) in exact }
   .map { it.propositionId }.distinct()
  return when(propositions.size) {
   1 -> PropositionResolution.Resolved(propositions.single())
   0 -> PropositionResolution.Unavailable("No authorised RULESET proposition matches the exact selected evidence.")
   else -> PropositionResolution.Unavailable("Selected evidence maps to multiple propositions; explicit proposition selection is required.")
  }
 }
}
