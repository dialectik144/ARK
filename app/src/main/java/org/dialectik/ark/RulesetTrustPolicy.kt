package org.dialectik.ark

/**
 * Policy-authorized RULESET capability bound to one exact lifecycle instance.
 * It can only be created by [RulesetTrustPolicy.evaluate] after identity and
 * approval validation; callers cannot implement or construct one directly.
 */
class PolicyAuthorizedRuleset private constructor(
 private val lifecycle:LifecycleRegisteredRuleset,
 private val approval:RulesetApproval
) {
 val packageId:String get()=lifecycle.packageId
 val packageVersion:String get()=lifecycle.packageVersion
 val payloadSha256:String get()=lifecycle.payloadSha256
 val policyId:String get()=RulesetTrustPolicy.policyId
 val basis:RulesetTrustBasis get()=RulesetTrustBasis.EXACT_USER_APPROVAL
 val publisherAuthenticityEstablished:Boolean get()=false
 val semanticAuthorityEligible:Boolean
  get()=approval.explicitlyConfirmed &&
   approval.matchesIdentity(packageId,packageVersion,payloadSha256) &&
   approval.policyId==RulesetApprovalStore.USER_APPROVAL_POLICY
 fun lifecyclePredecessor():LifecycleRegisteredRuleset=lifecycle

 companion object {
  private fun create(lifecycle:LifecycleRegisteredRuleset,approval:RulesetApproval):PolicyAuthorizedRuleset {
   require(approval.explicitlyConfirmed &&
    approval.matchesIdentity(lifecycle.packageId,lifecycle.packageVersion,lifecycle.payloadSha256) &&
    approval.policyId==RulesetApprovalStore.USER_APPROVAL_POLICY) {
    "Exact user approval is required for this RULESET identity."
   }
   return PolicyAuthorizedRuleset(lifecycle,approval)
  }

  fun evaluate(
   lifecycleRegistered:LifecycleRegisteredRuleset,
   manifest:PackageManifest,
   approval:RulesetApproval
  ):RulesetTrustPolicyResult {
   if(manifest.problems().isNotEmpty() || manifest.payloadType!=PackagePayloadType.RULESET)
    return RulesetTrustPolicyResult.Rejected("RULESET manifest is invalid.")
   if(manifest.id!=lifecycleRegistered.packageId ||
    manifest.version!=lifecycleRegistered.packageVersion ||
    manifest.sha256.lowercase()!=lifecycleRegistered.payloadSha256)
    return RulesetTrustPolicyResult.Rejected("RULESET policy identity does not match lifecycle-registered instance.")
   if(!approval.explicitlyConfirmed || approval.policyId!=RulesetApprovalStore.USER_APPROVAL_POLICY || !approval.matches(manifest))
    return RulesetTrustPolicyResult.Rejected("RULESET approval is not bound to this exact package identity.")
   if(!approval.matchesIdentity(lifecycleRegistered.packageId,lifecycleRegistered.packageVersion,lifecycleRegistered.payloadSha256))
    return RulesetTrustPolicyResult.Rejected("RULESET approval is not bound to this exact lifecycle instance.")
   val capability=runCatching { create(lifecycleRegistered,approval) }.getOrElse {
    return RulesetTrustPolicyResult.Rejected(it.message ?: "RULESET policy capability could not be created.")
   }
   return RulesetTrustPolicyResult.Authorized(capability)
  }
 }
}

enum class RulesetTrustBasis { EXACT_USER_APPROVAL }

sealed interface RulesetTrustPolicyResult {
 data class Authorized(val ruleset:PolicyAuthorizedRuleset):RulesetTrustPolicyResult
 data class Rejected(val reason:String):RulesetTrustPolicyResult
}

object RulesetTrustPolicy {
 const val policyId="ark.exact-user-approved-ruleset.v1"

 fun evaluate(
  lifecycleRegistered:LifecycleRegisteredRuleset,
  manifest:PackageManifest,
  approval:RulesetApproval
 ):RulesetTrustPolicyResult = PolicyAuthorizedRuleset.evaluate(lifecycleRegistered,manifest,approval)
}
