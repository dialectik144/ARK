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

/**
 * Semantic assessment authority bound to one exact approved RULESET identity.
 * Instances can only be minted by [SemanticAuthorityPolicy.authorize] after
 * exact approval and policy validation.
 */
class SemanticAuthorityRuleset private constructor(
 policyAuthorized:PolicyAuthorizedRuleset
) {
 private val rules=policyAuthorized.lifecyclePredecessor().rules.toList()
 val packageId:String=policyAuthorized.packageId
 val packageVersion:String=policyAuthorized.packageVersion
 val payloadSha256:String=policyAuthorized.payloadSha256
 val policyId:String=SemanticAuthorityPolicy.policyId
 fun rulesForAssessment():List<SemanticEvidenceRule> = rules.toList()

 companion object {
  private fun create(policyAuthorized:PolicyAuthorizedRuleset):SemanticAuthorityRuleset {
   require(policyAuthorized.semanticAuthorityEligible &&
    policyAuthorized.basis==RulesetTrustBasis.EXACT_USER_APPROVAL &&
    !policyAuthorized.publisherAuthenticityEstablished) {
    "RULESET is not eligible for semantic authority."
   }
   return SemanticAuthorityRuleset(policyAuthorized)
  }
  fun authorize(policyAuthorized:PolicyAuthorizedRuleset):SemanticAuthorityResult {
   if(!policyAuthorized.semanticAuthorityEligible)
    return SemanticAuthorityResult.Rejected("RULESET is not eligible for semantic authority.")
   if(policyAuthorized.basis!=RulesetTrustBasis.EXACT_USER_APPROVAL)
    return SemanticAuthorityResult.Rejected("RULESET trust basis is unsupported for semantic authority.")
   if(policyAuthorized.publisherAuthenticityEstablished)
    return SemanticAuthorityResult.Rejected("Unexpected publisher-authenticity claim is not supported by this policy.")
   return SemanticAuthorityResult.Authorized(create(policyAuthorized))
  }
 }
}

sealed interface SemanticAuthorityResult {
 data class Authorized(val ruleset:SemanticAuthorityRuleset):SemanticAuthorityResult
 data class Rejected(val reason:String):SemanticAuthorityResult
}

object SemanticAuthorityPolicy {
 const val policyId="ark.semantic.exact-user-approved-rules.v1"

 fun authorize(policyAuthorized:PolicyAuthorizedRuleset):SemanticAuthorityResult =
  SemanticAuthorityRuleset.authorize(policyAuthorized)
}

object DeterministicAssessmentProducer {
 fun produce(propositionId:String,bundle:EvidenceBundle,ruleset:AvailableRuleset):AssessmentProduction =
  AssessmentProduction(emptyList(),listOf("Semantic assessment authority requires a policy-authorised RULESET capability."))

 fun produce(
  propositionId:String,
  bundle:EvidenceBundle,
  authority:SemanticAuthorityRuleset
 ):AssessmentProduction {
  val evidenceById=bundle.evidence.groupBy { it.id }
  val ambiguous=evidenceById.filterValues { it.size!=1 }.keys
  val assessments=bundle.evidence.asSequence()
   .filter { it.id !in ambiguous }
   .mapNotNull { EvidenceAssessment.checked(propositionId,it,authority) }
   .toList()
  val uncertainty=buildList {
   if(ambiguous.isNotEmpty()) add("Ambiguous evidence identities were excluded from semantic assessment.")
   if(assessments.isEmpty()) add("No authorised RULESET rule matched the proposition and exact evidence source.")
  }
  return AssessmentProduction(assessments,uncertainty)
 }
}
