package org.dialectik.ark

enum class EvidenceSupport { SUPPORTS, CONFLICTS, IRRELEVANT, UNKNOWN }

/**
 * Structural candidate only. Constructing an assessment does not grant semantic
 * authority; future trusted RULESET registration must supply a non-forgeable
 * authority path before assessments can affect coverage.
 */
data class EvidenceAssessment(val evidenceId:String,val support:EvidenceSupport) {
 init { require(evidenceId.isNotBlank()) }
}

data class CoverageEvaluation(
 val coverage:CoverageState,
 val conflicts:List<String>,
 val uncertaintyFlags:List<String>
)

/**
 * Semantic coverage is deliberately fail-closed until assessment authority is
 * bound to an integrity/trust-checked RULESET payload. Ordinary Kotlin objects
 * must never be sufficient to manufacture SUPPORTS/CONFLICTS/IRRELEVANT.
 */
object DeterministicCoverageEvaluator {
 fun evaluate(bundle:EvidenceBundle,assessments:List<EvidenceAssessment>):CoverageEvaluation {
  if(bundle.evidence.isEmpty()) return CoverageEvaluation(
   CoverageState.MISSING,emptyList(),listOf("No evidence was selected.")
  )
  return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,
   emptyList(),
   listOf("Semantic coverage authority is unavailable until assessments are integrity-bound to trusted RULESET registration.")
  )
 }
}
