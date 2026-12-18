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
 * Legacy structural candidate only. It remains deliberately non-authoritative.
 * Callers can construct it and therefore it can never mint semantic support.
 */
data class AvailableRuleset(val manifest:PackageManifest,val state:PackageState,val rules:List<SemanticEvidenceRule>)
data class AssessmentProduction(val assessments:List<EvidenceAssessment>,val uncertaintyFlags:List<String>)

/**
 * Non-forgeable semantic authority for one exact policy-authorised RULESET.
 * The constructor is private and the exact policy predecessor is retained.
 */
class SemanticAuthorityRuleset private constructor(
 private val policyAuthorized:PolicyAuthorizedRuleset,
 private val rules:List<SemanticEvidenceRule>
) {
 val packageId:String get()=policyAuthorized.packageId
 val packageVersion:String get()=policyAuthorized.packageVersion
 val payloadSha256:String get()=policyAuthorized.payloadSha256
 val policyId:String get()=policyAuthorized.policyId
 internal fun rulesForAssessment():List<SemanticEvidenceRule> = rules.toList()
 internal fun exactPolicyPredecessor():PolicyAuthorizedRuleset = policyAuthorized

 companion object {
  internal fun fromPolicy(policyAuthorized:PolicyAuthorizedRuleset):SemanticAuthorityRuleset =
   SemanticAuthorityRuleset(
    policyAuthorized,
    policyAuthorized.exactLifecyclePredecessor().rules.toList()
   )
 }
}

sealed interface SemanticAuthorityResult {
 data class Authorized(val ruleset:SemanticAuthorityRuleset):SemanticAuthorityResult
 data class Rejected(val reason:String):SemanticAuthorityResult
}

/**
 * Explicit bridge from the minimum deterministic trust policy to semantic
 * assessment authority. It accepts no detached rules, manifests, booleans,
 * trust levels or caller-provided package identity.
 */
object SemanticAuthorityPolicy {
 const val policyId:String="ark.semantic.integrity-bound-rules.v1"

 fun authorize(policyAuthorized:PolicyAuthorizedRuleset):SemanticAuthorityResult {
  if(!policyAuthorized.semanticAuthorityEligible)\n   return SemanticAuthorityResult.Rejected("RULESET is not eligible for semantic authority.")\n  if(policyAuthorized.basis!=RulesetTrustBasis.INTEGRITY_BOUND_IDENTITY)
   return SemanticAuthorityResult.Rejected("RULESET trust basis is unsupported for semantic authority.")
  if(policyAuthorized.publisherAuthenticityEstablished)
   return SemanticAuthorityResult.Rejected("Unexpected publisher-authenticity claim is not supported by this policy.")
  return SemanticAuthorityResult.Authorized(SemanticAuthorityRuleset.fromPolicy(policyAuthorized))
 }
}

object DeterministicAssessmentProducer {
 /**
  * Caller-constructible structural candidates remain fail-closed.
  */
 fun produce(propositionId:String,bundle:EvidenceBundle,ruleset:AvailableRuleset):AssessmentProduction =
  AssessmentProduction(
   emptyList(),
   listOf("Semantic assessment authority requires a non-forgeable policy-authorised RULESET capability.")
  )

 /**
  * Authoritative production path. A rule applies only when proposition,
  * evidence identity and exact SourceRef all match evidence in this bundle.
  * Ambiguous evidence IDs fail closed.
  */
 fun produce(
  propositionId:String,
  bundle:EvidenceBundle,
  authority:SemanticAuthorityRuleset
 ):AssessmentProduction {
  val evidenceById=bundle.evidence.groupBy { it.id }
  val ambiguous=evidenceById.filterValues { it.size!=1 }.keys
  val assessments=authority.rulesForAssessment().asSequence()
   .filter { it.propositionId==propositionId }
   .filter { it.evidenceId !in ambiguous }
   .filter { rule ->
    val item=evidenceById[rule.evidenceId]?.singleOrNull()
    item!=null && item.source==rule.source
   }
   .map { EvidenceAssessment.authorized(it.evidenceId,it.support,authority) }
   .toList()
  val uncertainty=buildList {
   if(ambiguous.isNotEmpty()) add("Ambiguous evidence identities were excluded from semantic assessment.")
   if(assessments.isEmpty()) add("No authorised RULESET rule matched the proposition and exact evidence source.")
  }
  return AssessmentProduction(assessments,uncertainty)
 }
}
