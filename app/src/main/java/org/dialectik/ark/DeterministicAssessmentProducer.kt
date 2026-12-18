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

/**
 * Structural candidate only. It is deliberately not an authority token:
 * callers can construct it without proving that [rules] were parsed from the
 * integrity-checked payload identified by [manifest].
 */
data class AvailableRuleset(val manifest:PackageManifest,val state:PackageState,val rules:List<SemanticEvidenceRule>)
data class AssessmentProduction(val assessments:List<EvidenceAssessment>,val uncertaintyFlags:List<String>)

object DeterministicAssessmentProducer {
 /**
  * Fail closed until RULESET parsing/registration can supply a non-forgeable
  * integrity-bound authority derived from the checked package payload.
  */
 fun produce(propositionId:String,bundle:EvidenceBundle,ruleset:AvailableRuleset):AssessmentProduction =
  AssessmentProduction(
   emptyList(),
   listOf("Semantic assessment authority is unavailable until rules are integrity-bound to trusted RULESET registration.")
  )
}
