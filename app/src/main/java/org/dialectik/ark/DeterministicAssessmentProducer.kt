package org.dialectik.ark

data class SemanticEvidenceRule(
 val ruleId:String,
 val propositionId:String,
 val evidenceId:String,
 val source:SourceRef,
 val support:EvidenceSupport
) {
 init { require(ruleId.isNotBlank() && propositionId.isNotBlank() && evidenceId.isNotBlank()) }
}
data class AvailableRuleset(val manifest:PackageManifest,val state:PackageState,val rules:List<SemanticEvidenceRule>)
data class AssessmentProduction(val assessments:List<EvidenceAssessment>,val uncertaintyFlags:List<String>)

object DeterministicAssessmentProducer {
 fun produce(propositionId:String,bundle:EvidenceBundle,ruleset:AvailableRuleset):AssessmentProduction {
  if(propositionId.isBlank()) return unavailable("Semantic proposition identity is missing.")
  val manifest=ruleset.manifest
  if(manifest.payloadType!=PackagePayloadType.RULESET || ruleset.state!=PackageState.AVAILABLE || manifest.problems().isNotEmpty())
   return unavailable("Semantic assessment ruleset is not an available valid RULESET package.")
  val relevant=ruleset.rules.filter { it.propositionId==propositionId }
  if(relevant.isEmpty()) return unavailable("No authoritative semantic rules exist for the proposition.")
  val ruleIds=relevant.map { it.ruleId }
  if(ruleIds.size!=ruleIds.toSet().size) return unavailable("Semantic rule identity is ambiguous.")
  val evidenceById=bundle.evidence.groupBy { it.id }
  if(evidenceById.any { (_,items) -> items.size!=1 }) return unavailable("Evidence identity is ambiguous.")
  if(relevant.any { it.support==EvidenceSupport.UNKNOWN }) return unavailable("Authoritative semantic rules cannot assert UNKNOWN support.")
  val assessments=mutableListOf<EvidenceAssessment>()
  for(rule in relevant) {
   val item=evidenceById[rule.evidenceId]?.singleOrNull()
    ?: return unavailable("A semantic rule does not bind to exactly one selected evidence item.")
   if(item.source!=rule.source) return unavailable("A semantic rule source does not match selected evidence provenance.")
   assessments += EvidenceAssessment(item.id,rule.support)
  }
  if(assessments.map { it.evidenceId }.distinct().size!=assessments.size)
   return unavailable("Multiple semantic rules attempt to assess the same evidence item.")
  return AssessmentProduction(assessments,emptyList())
 }
 private fun unavailable(reason:String)=AssessmentProduction(emptyList(),listOf(reason))
}
