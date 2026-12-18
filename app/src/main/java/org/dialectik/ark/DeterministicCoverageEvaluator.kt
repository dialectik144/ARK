package org.dialectik.ark

enum class EvidenceSupport { SUPPORTS, CONFLICTS, IRRELEVANT, UNKNOWN }

/**
 * Public constructor remains a detached, non-authoritative assessment shape.
 * Only the private authority field created by [authorized] can affect coverage.
 */
class EvidenceAssessment private constructor(
 val evidenceId:String,val support:EvidenceSupport,private val source:SourceRef?,private val textDigest:String?,private val authority:SemanticAuthorityRuleset?
) {
 constructor(evidenceId:String,support:EvidenceSupport):this(evidenceId,support,null,null,null)
 init { require(evidenceId.isNotBlank()) }
 internal fun isAuthorizedFor(item:EvidenceItem,authority:SemanticAuthorityRuleset):Boolean =
  this.authority===authority && source==item.source && textDigest==digest(item.text)
 companion object {
  internal fun checked(propositionId:String,item:EvidenceItem,authority:SemanticAuthorityRuleset):EvidenceAssessment? {
   val matches=authority.rulesForAssessment().filter { it.propositionId==propositionId && it.evidenceId==item.id && it.source==item.source }
   if(matches.size!=1) return null
   return EvidenceAssessment(item.id,matches.single().support,item.source,digest(item.text),authority)
  }
  private fun digest(text:String)=java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString(""){"%02x".format(it)}
 }
}ackage org.dialectik.ark

enum class EvidenceSupport { SUPPORTS, CONFLICTS, IRRELEVANT, UNKNOWN }

/**
 * Public constructor remains a detached, non-authoritative assessment shape.
 * Only the private authority field created by [authorized] can affect coverage.
 */
class EvidenceAssessment(
 val evidenceId:String,
 val support:EvidenceSupport,
 private val authority:SemanticAuthorityRuleset?=null
) {
 init { require(evidenceId.isNotBlank()) }

 internal fun isAuthorizedBy(authority:SemanticAuthorityRuleset):Boolean=this.authority===authority

 companion object {
  internal fun authorized(
   evidenceId:String,
   support:EvidenceSupport,
   authority:SemanticAuthorityRuleset
  ):EvidenceAssessment=EvidenceAssessment(evidenceId,support,authority)
 }
}

data class CoverageEvaluation(
 val coverage:CoverageState,
 val conflicts:List<String>,
 val uncertaintyFlags:List<String>
)

object DeterministicCoverageEvaluator {
 /**
  * Legacy caller-constructible assessments remain fail-closed.
  */
 fun evaluate(bundle:EvidenceBundle,assessments:List<EvidenceAssessment>):CoverageEvaluation {
  if(bundle.evidence.isEmpty()) return CoverageEvaluation(
   CoverageState.MISSING,emptyList(),listOf("No evidence was selected.")
  )
  return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,
   emptyList(),
   listOf("Semantic coverage authority requires assessments bound to a non-forgeable RULESET authority capability.")
  )
 }

 /**
  * Authoritative coverage path. Every assessment must have been minted for
  * this exact authority and must map unambiguously to evidence in the bundle.
  */
 fun evaluate(
  bundle:EvidenceBundle,
  assessments:List<EvidenceAssessment>,
  authority:SemanticAuthorityRuleset
 ):CoverageEvaluation {
  if(bundle.evidence.isEmpty()) return CoverageEvaluation(
   CoverageState.MISSING,emptyList(),listOf("No evidence was selected.")
  )
  val counts=bundle.evidence.groupingBy { it.id }.eachCount()
  if(counts.any { it.value!=1 }) return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,emptyList(),listOf("Ambiguous evidence identity prevents authoritative semantic coverage.")
  )
  if(assessments.any { assessment ->\n   val item=bundle.evidence.singleOrNull { it.id==assessment.evidenceId }\n   item==null || !assessment.isAuthorizedFor(item,authority)\n  }) return CoverageEvaluation(
   CoverageState.NOT_APPLICABLE,emptyList(),listOf("Detached or foreign semantic assessment was rejected.")
  )
  if(assessments.isEmpty()) return CoverageEvaluation(
   CoverageState.MISSING,emptyList(),listOf("No authorised semantic assessment matched selected evidence.")
  )
  val conflicts=assessments.filter { it.support==EvidenceSupport.CONFLICTS }.map { it.evidenceId }.distinct()
  val supported=assessments.any { it.support==EvidenceSupport.SUPPORTS }
  val unknown=assessments.any { it.support==EvidenceSupport.UNKNOWN }
  val coverage=when {
   conflicts.isNotEmpty() -> CoverageState.CONFLICTED
   supported && unknown -> CoverageState.PARTIAL
   supported -> CoverageState.SUPPORTED
   else -> CoverageState.MISSING
  }
  return CoverageEvaluation(coverage,conflicts,emptyList())
 }
}
