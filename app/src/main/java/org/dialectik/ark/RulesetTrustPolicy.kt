package org.dialectik.ark

class PolicyAuthorizedRuleset private constructor(
 private val lifecycleRegistered:LifecycleRegisteredRuleset,
 private val approval:RulesetApproval
) {
 val packageId get()=lifecycleRegistered.packageId
 val packageVersion get()=lifecycleRegistered.packageVersion
 val payloadSha256 get()=lifecycleRegistered.payloadSha256
 val policyId get()=RulesetTrustPolicy.policyId
 val basis get()=RulesetTrustBasis.EXACT_USER_APPROVAL
 val publisherAuthenticityEstablished get()=false
 val semanticAuthorityEligible get()=approval.matchesIdentity(packageId,packageVersion,payloadSha256)
 internal fun exactLifecyclePredecessor()=lifecycleRegistered
 companion object {
  fun evaluate(lifecycleRegistered:LifecycleRegisteredRuleset,manifest:PackageManifest,approval:RulesetApproval):RulesetTrustPolicyResult =
  PolicyAuthorizedRuleset.evaluate(lifecycleRegistered,manifest,approval)
}
enum class RulesetTrustBasis { EXACT_USER_APPROVAL }
sealed interface RulesetTrustPolicyResult {
 data class Authorized(val ruleset:PolicyAuthorizedRuleset):RulesetTrustPolicyResult
 data class Rejected(val reason:String):RulesetTrustPolicyResult
}
object RulesetTrustPolicy {
 const val policyId="ark.exact-user-approved-ruleset.v1"
 fun evaluate(lifecycleRegistered:LifecycleRegisteredRuleset,manifest:PackageManifest,approval:RulesetApproval):RulesetTrustPolicyResult {
  if(manifest.problems().isNotEmpty() || manifest.payloadType!=PackagePayloadType.RULESET)
   return RulesetTrustPolicyResult.Rejected("RULESET manifest is invalid.")
  if(manifest.id!=lifecycleRegistered.packageId || manifest.version!=lifecycleRegistered.packageVersion ||
   manifest.sha256.lowercase()!=lifecycleRegistered.payloadSha256)
   return RulesetTrustPolicyResult.Rejected("RULESET policy identity does not match lifecycle-registered instance.")
  if(!approval.matches(manifest)) return RulesetTrustPolicyResult.Rejected("RULESET approval is not bound to this exact package identity.")
  return RulesetTrustPolicyResult.Authorized(PolicyAuthorizedRuleset.checked(lifecycleRegistered,approval))
 }
}
