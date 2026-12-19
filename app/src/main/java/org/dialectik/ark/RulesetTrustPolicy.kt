package org.dialectik.ark

interface PolicyAuthorizedRuleset {
 val packageId:String
 val packageVersion:String
 val payloadSha256:String
 val policyId:String
 val basis:RulesetTrustBasis
 val publisherAuthenticityEstablished:Boolean
 val semanticAuthorityEligible:Boolean
 fun lifecyclePredecessor():LifecycleRegisteredRuleset
}

private class ExactPolicyAuthorizedRuleset(
 private val lifecycle:LifecycleRegisteredRuleset,
 private val approval:RulesetApproval
):PolicyAuthorizedRuleset {
 override val packageId get()=lifecycle.packageId
 override val packageVersion get()=lifecycle.packageVersion
 override val payloadSha256 get()=lifecycle.payloadSha256
 override val policyId get()=RulesetTrustPolicy.policyId
 override val basis get()=RulesetTrustBasis.EXACT_USER_APPROVAL
 override val publisherAuthenticityEstablished get()=false
 override val semanticAuthorityEligible get()=approval.matchesIdentity(packageId,packageVersion,payloadSha256)
 override fun lifecyclePredecessor()=lifecycle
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
 ):RulesetTrustPolicyResult {
  if(manifest.problems().isNotEmpty() || manifest.payloadType!=PackagePayloadType.RULESET)
   return RulesetTrustPolicyResult.Rejected("RULESET manifest is invalid.")
  if(manifest.id!=lifecycleRegistered.packageId ||
   manifest.version!=lifecycleRegistered.packageVersion ||
   manifest.sha256.lowercase()!=lifecycleRegistered.payloadSha256)
   return RulesetTrustPolicyResult.Rejected("RULESET policy identity does not match lifecycle-registered instance.")
  if(approval.policyId!=RulesetApprovalStore.USER_APPROVAL_POLICY || !approval.matches(manifest))
   return RulesetTrustPolicyResult.Rejected("RULESET approval is not bound to this exact package identity.")
  val capability=ExactPolicyAuthorizedRuleset(lifecycleRegistered,approval)
  return if(capability.semanticAuthorityEligible) RulesetTrustPolicyResult.Authorized(capability)
  else RulesetTrustPolicyResult.Rejected("RULESET is not eligible for semantic authority.")
 }
}
