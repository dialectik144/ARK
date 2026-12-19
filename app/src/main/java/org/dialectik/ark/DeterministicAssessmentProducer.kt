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

interface SemanticAuthorityRuleset {
 val packageId:String
 val packageVersion:String
 val payloadSha256:String
 val policyId:String
 fun rulesForAssessment():List<SemanticEvidenceRule>
}

private class ExactSemanticAuthorityRuleset(
 private val policyAuthorized:PolicyAuthorizedRuleset
):SemanticAuthorityRuleset {
 private val rules=policyAuthorized.lifecyclePredecessor().rules.toList()
 override val packageId get()=policyAuthorized.packageId
 override val packageVersion get()=policyAuthorized.packageVersion
 override val payloadSha256 get()=policyAuthorized.payloadSha256
 override val policyId get()=SemanticAuthorityPolicy.policyId
 override fun rulesForAssessment()=rules.toList()
}

sealed interface SemanticAuthorityResult {
 data class Authorized(val ruleset:SemanticAuthorityRuleset):SemanticAuthorityResult
 data class Rejected(val reason:String):SemanticAuthorityResult
}

object SemanticAuthorityPolicy {
 const val policyId="ark.semantic.exact-user-approved-rules.v1"

 fun authorize(policyAuthorized:PolicyAuthorizedRuleset):SemanticAuthorityResult {
  if(!policyAuthorized.semanticAuthorityEligible)
   return SemanticAuthorityResult.Rejected("RULESET is not eligible for semantic authority.")
  if(policyAuthorized.basis!=RulesetTrustBasis.EXACT_USER_APPROVAL)
   return SemanticAuthorityResult.Rejected("RULESET trust basis is unsupported for semantic authority.")
  if(policyAuthorized.publisherAuthenticityEstablished)
   return SemanticAuthorityResult.Rejected("Unexpected publisher-authenticity claim is not supported by this policy.")
  return SemanticAuthorityResult.Authorized(ExactSemanticAuthorityRuleset(policyAuthorized))
 }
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
