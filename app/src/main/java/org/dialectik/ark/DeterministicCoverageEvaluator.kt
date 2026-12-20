package org.dialectik.ark

import java.security.MessageDigest

enum class EvidenceSupport { SUPPORTS, CONFLICTS, IRRELEVANT, UNKNOWN }

class EvidenceAssessment private constructor(
 val evidenceId:String,
 val support:EvidenceSupport,
 private val propositionId:String?,
 private val source:SourceRef?,
 private val textDigest:String?,
 private val authority:SemanticAuthorityRuleset?
) {
 constructor(evidenceId:String,support:EvidenceSupport):this(evidenceId,support,null,null,null,null)
 init { require(evidenceId.isNotBlank()) }

 internal fun isAuthorizedFor(
  expectedPropositionId:String,
  item:EvidenceItem,
  expectedAuthority:SemanticAuthorityRuleset
 ) = propositionId==expectedPropositionId &&
  authority===expectedAuthority &&
  source==item.source &&
  textDigest==digest(item.text)

 companion object {
  internal fun checked(
   propositionId:String,
   item:EvidenceItem,
   authority:SemanticAuthorityRuleset
  ):EvidenceAssessment? {
   val matches=authority.rulesForAssessment().filter {
    it.propositionId==propositionId && it.evidenceId==item.id && it.source==item.source
   }
   if(matches.size!=1) return null
   return EvidenceAssessment(item.id,matches.single().support,propositionId,item.source.copy(),digest(item.text),authority)
  }

  private fun digest(text:String)=MessageDigest.getInstance("SHA-256")
   .digest(text.toByteArray()).joinToString(""){"%02x".format(it)}
 }
}

data class CoverageEvaluation(
 val coverage:CoverageState,
 val conflicts:List<String>,
 val uncertaintyFlags:List<String>
)

object DeterministicCoverageEvaluator {
 fun evaluate(bundle:EvidenceBundle,assessments:List<EvidenceAssessment>):CoverageEvaluation =
  if(bundle.evidence.isEmpty()) CoverageEvaluation(CoverageState.MISSING,emptyList(),listOf("No evidence was selected."))
  else CoverageEvaluation(CoverageState.NOT_APPLICABLE,emptyList(),listOf("Semantic coverage authority requires checked assessments."))

 @Deprecated("Production evaluation must supply the exact proposition identity.")
 fun evaluate(
  bundle:EvidenceBundle,
  assessments:List<EvidenceAssessment>,
  authority:SemanticAuthorityRuleset
 ):CoverageEvaluation =
  CoverageEvaluation(CoverageState.NOT_APPLICABLE,emptyList(),listOf("Semantic coverage requires the exact proposition identity."))

 fun evaluate(
  propositionId:String,
  bundle:EvidenceBundle,
  assessments:List<EvidenceAssessment>,
  authority:SemanticAuthorityRuleset
 ):CoverageEvaluation {
  if(bundle.evidence.isEmpty()) return CoverageEvaluation(CoverageState.MISSING,emptyList(),listOf("No evidence was selected."))
  val counts=bundle.evidence.groupingBy { it.id }.eachCount()
  if(counts.any { it.value!=1 }) return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,emptyList(),listOf("Ambiguous evidence identity prevents authoritative semantic coverage.")
  )
  if(assessments.any { assessment ->
    val item=bundle.evidence.singleOrNull { it.id==assessment.evidenceId }
    item==null || !assessment.isAuthorizedFor(propositionId,item,authority)
   }) return CoverageEvaluation(
    CoverageState.NOT_APPLICABLE,emptyList(),listOf("Detached, foreign, stale, or proposition-mismatched semantic assessment was rejected.")
   )
  if(assessments.isEmpty()) return CoverageEvaluation(
   CoverageState.MISSING,emptyList(),listOf("No authorised semantic assessment matched selected evidence.")
  )
  val assessedIds=assessments.map { it.evidenceId }.toSet()
  val unassessed=bundle.evidence.count { it.id !in assessedIds }
  val conflicts=assessments.filter { it.support==EvidenceSupport.CONFLICTS }.map { it.evidenceId }.distinct()
  val supported=assessments.any { it.support==EvidenceSupport.SUPPORTS }
  val unknown=assessments.any { it.support==EvidenceSupport.UNKNOWN }
  val coverage=when {
   conflicts.isNotEmpty()->CoverageState.CONFLICTED
   supported&&(unknown || unassessed>0)->CoverageState.PARTIAL
   supported->CoverageState.SUPPORTED
   else->CoverageState.MISSING
  }
  val uncertainty=if(unassessed>0)
   listOf("Some selected evidence has no authorised semantic assessment; coverage is not complete.")
  else emptyList()
  return CoverageEvaluation(coverage,conflicts,uncertainty)
 }
}
