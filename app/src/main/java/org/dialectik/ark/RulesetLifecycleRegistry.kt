package org.dialectik.ark

/**
 * Non-forgeable lifecycle capability for one integrity-registered RULESET.
 * This proves only that ARK's lifecycle gate was traversed for the exact
 * package/version/digest identity. It does not itself decide publisher trust
 * and is not semantic authority.
 */
class LifecycleRegisteredRuleset private constructor(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 private val registered:IntegrityRegisteredRuleset
) {
 val rules:List<SemanticEvidenceRule> get()=registered.rules

 companion object {
  fun register(
   integrityRegistered:IntegrityRegisteredRuleset,
   manifest:PackageManifest,
   trustAssessment:RulesetTrustAssessment
  ):RulesetLifecycleResult {
   if(manifest.problems().isNotEmpty() || manifest.payloadType!=PackagePayloadType.RULESET)
    return RulesetLifecycleResult.Rejected("RULESET manifest is invalid.")
   if(manifest.id!=integrityRegistered.packageId ||
      manifest.version!=integrityRegistered.packageVersion ||
      manifest.sha256.lowercase()!=integrityRegistered.payloadSha256)
    return RulesetLifecycleResult.Rejected("RULESET lifecycle identity does not match integrity registration.")
   if(!trustAssessment.accepted)
    return RulesetLifecycleResult.Rejected("RULESET trust assessment did not accept the package.")
   if(!PackageLifecycle.allows(PackageState.INTEGRITY_CHECKED,PackageState.TRUST_ASSESSED) ||
      !PackageLifecycle.allows(PackageState.TRUST_ASSESSED,PackageState.REGISTERED))
    return RulesetLifecycleResult.Rejected("RULESET lifecycle transition is unavailable.")
   return RulesetLifecycleResult.Registered(
    LifecycleRegisteredRuleset(manifest.id,manifest.version,integrityRegistered.payloadSha256,integrityRegistered)
   )
  }
 }
}

/**
 * Explicit deterministic trust input. It is intentionally not yet a semantic
 * authority token. The caller must identify the policy that accepted/rejected
 * the package; a later slice can replace/strengthen policy evaluation without
 * weakening identity binding.
 */
data class RulesetTrustAssessment(val accepted:Boolean,val policyId:String) {
 init { require(policyId.isNotBlank()) }
}

sealed interface RulesetLifecycleResult {
 data class Registered(val ruleset:LifecycleRegisteredRuleset):RulesetLifecycleResult
 data class Rejected(val reason:String):RulesetLifecycleResult
}

object RulesetLifecycleRegistry {
 fun register(
  integrityRegistered:IntegrityRegisteredRuleset,
  manifest:PackageManifest,
  trustAssessment:RulesetTrustAssessment
 ):RulesetLifecycleResult =
  LifecycleRegisteredRuleset.register(integrityRegistered,manifest,trustAssessment)
}
