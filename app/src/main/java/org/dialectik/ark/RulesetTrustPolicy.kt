package org.dialectik.ark

/**
 * Deterministic policy result for one exact lifecycle-registered RULESET.
 *
 * This capability proves only what ARK can currently establish without
 * publisher signatures or another authenticity mechanism: the ruleset is
 * bound to the exact integrity/lifecycle predecessor and its package identity.
 * It is deliberately not semantic-assessment authority.
 */
class PolicyAuthorizedRuleset private constructor(
 private val lifecycleRegistered:LifecycleRegisteredRuleset
) {
 val packageId:String get()=lifecycleRegistered.packageId
 val packageVersion:String get()=lifecycleRegistered.packageVersion
 val payloadSha256:String get()=lifecycleRegistered.payloadSha256
 val policyId:String get()=RulesetTrustPolicy.policyId
 val basis:RulesetTrustBasis get()=RulesetTrustBasis.INTEGRITY_BOUND_IDENTITY
 val publisherAuthenticityEstablished:Boolean get()=false
 val semanticAuthorityEligible:Boolean get()=false

 internal fun exactLifecyclePredecessor():LifecycleRegisteredRuleset=lifecycleRegistered

 companion object {
  internal fun fromEvaluated(lifecycleRegistered:LifecycleRegisteredRuleset):PolicyAuthorizedRuleset =
   PolicyAuthorizedRuleset(lifecycleRegistered)
 }
}

enum class RulesetTrustBasis {
 INTEGRITY_BOUND_IDENTITY
}

sealed interface RulesetTrustPolicyResult {
 data class Authorized(val ruleset:PolicyAuthorizedRuleset):RulesetTrustPolicyResult
 data class Rejected(val reason:String):RulesetTrustPolicyResult
}

/**
 * Minimum trust policy justified by current ARK evidence.
 *
 * No caller-supplied acceptance flag, policy ID, publisher claim or trust level
 * is accepted. The evaluator can certify integrity-bound identity only.
 * Publisher/authorship authenticity and semantic eligibility remain unproven.
 */
object RulesetTrustPolicy {
 const val policyId:String="ark.integrity-bound-identity.v1"

 fun evaluate(
  lifecycleRegistered:LifecycleRegisteredRuleset,
  manifest:PackageManifest
 ):RulesetTrustPolicyResult {
  if(manifest.problems().isNotEmpty() || manifest.payloadType!=PackagePayloadType.RULESET)
   return RulesetTrustPolicyResult.Rejected("RULESET manifest is invalid.")
  if(manifest.id!=lifecycleRegistered.packageId ||
     manifest.version!=lifecycleRegistered.packageVersion ||
     manifest.sha256.lowercase()!=lifecycleRegistered.payloadSha256)
   return RulesetTrustPolicyResult.Rejected("RULESET policy identity does not match lifecycle-registered instance.")
  return RulesetTrustPolicyResult.Authorized(PolicyAuthorizedRuleset.fromEvaluated(lifecycleRegistered))
 }
}
