package org.dialectik.ark

enum class EvidenceSupport { SUPPORTS, CONFLICTS, IRRELEVANT, UNKNOWN }

data class EvidenceAssessment(val evidenceId:String,val support:EvidenceSupport) {
 init { require(evidenceId.isNotBlank()) }
}

data class CoverageEvaluation(
 val coverage:CoverageState,
 val conflicts:List<String>,
 val uncertaintyFlags:List<String>
)

/**
 * Computes semantic coverage only from explicit deterministic assessments.
 * It never infers support from article text, retrieval success, or model output.
 */
object DeterministicCoverageEvaluator {
 fun evaluate(bundle:EvidenceBundle,assessments:List<EvidenceAssessment>):CoverageEvaluation {
  val evidenceIds=bundle.evidence.map { it.id }
  if(evidenceIds.size!=evidenceIds.toSet().size) return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,emptyList(),listOf("Semantic coverage cannot be evaluated because evidence IDs are ambiguous.")
  )
  val counts=assessments.groupingBy { it.evidenceId }.eachCount()
  val invalid=assessments.filter { it.evidenceId !in evidenceIds || counts[it.evidenceId] != 1 }
  if(invalid.isNotEmpty()) return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,emptyList(),listOf("Semantic coverage assessments are incomplete or ambiguous.")
  )
  val byId=assessments.associate { it.evidenceId to it.support }
  if(evidenceIds.any { it !in byId }) return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,emptyList(),listOf("Semantic coverage assessments are incomplete or ambiguous.")
  )
  if(evidenceIds.isEmpty()) return CoverageEvaluation(
   CoverageState.MISSING,emptyList(),listOf("No evidence was selected.")
  )
  if(byId.values.any { it==EvidenceSupport.UNKNOWN }) return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,emptyList(),listOf("At least one evidence item has unknown semantic support.")
  )
  val supporting=byId.filterValues { it==EvidenceSupport.SUPPORTS }.keys
  val conflicting=byId.filterValues { it==EvidenceSupport.CONFLICTS }.keys
  return when {
   supporting.isNotEmpty() && conflicting.isNotEmpty() -> CoverageEvaluation(
    CoverageState.CONFLICTED,conflicting.sorted(),emptyList()
   )
   conflicting.isNotEmpty() -> CoverageEvaluation(
    CoverageState.CONFLICTED,conflicting.sorted(),listOf("Selected evidence conflicts with the assessed proposition and no supporting evidence was assessed.")
   )
   supporting.isNotEmpty() -> CoverageEvaluation(CoverageState.SUPPORTED,emptyList(),emptyList())
   else -> CoverageEvaluation(CoverageState.MISSING,emptyList(),listOf("Selected evidence was assessed as irrelevant to the proposition."))
  }
 }
}
