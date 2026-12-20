package org.dialectik.ark

/**
 * Instance-bound lifecycle evidence for one integrity-registered RULESET.
 * Construction starts only from the integrity-registered capability and each
 * transition returns the next private capability for the same identity.
 */
class IntegrityCheckedRuleset private constructor(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 private val registered:IntegrityRegisteredRuleset
) {
 companion object {
  fun from(integrityRegistered:IntegrityRegisteredRuleset):IntegrityCheckedRuleset =
   IntegrityCheckedRuleset(
    integrityRegistered.packageId,
    integrityRegistered.packageVersion,
    integrityRegistered.payloadSha256,
    integrityRegistered
   )
 }

 internal fun rulesForTrustedCapability():List<SemanticEvidenceRule> = registered.rules

 fun trust(
  manifest:PackageManifest,
  approval:RulesetApproval
 ):RulesetTrustResult =
  TrustAssessedRuleset.assess(this,manifest,approval)
}

class TrustAssessedRuleset private constructor(
 private val integrityChecked:IntegrityCheckedRuleset,
 val trustPolicyId:String
) {
 val packageId:String get()=integrityChecked.packageId
 val packageVersion:String get()=integrityChecked.packageVersion
 val payloadSha256:String get()=integrityChecked.payloadSha256

 init { require(trustPolicyId.isNotBlank()) }

 companion object {
  fun assess(
   integrityChecked:IntegrityCheckedRuleset,
   manifest:PackageManifest,
   approval:RulesetApproval
  ):RulesetTrustResult {
   if(manifest.problems().isNotEmpty() || manifest.payloadType!=PackagePayloadType.RULESET)
    return RulesetTrustResult.Rejected("RULESET manifest is invalid.")
   if(manifest.id!=integrityChecked.packageId ||
      manifest.version!=integrityChecked.packageVersion ||
      manifest.sha256.lowercase()!=integrityChecked.payloadSha256)
    return RulesetTrustResult.Rejected("RULESET trust identity does not match integrity-checked instance.")
   if(!approval.explicitlyConfirmed || approval.policyId!=RulesetApprovalStore.USER_APPROVAL_POLICY || !approval.matches(manifest))
    return RulesetTrustResult.Rejected("Exact user approval for this RULESET identity is required.")
   if(!PackageLifecycle.allows(PackageState.INTEGRITY_CHECKED,PackageState.TRUST_ASSESSED))
    return RulesetTrustResult.Rejected("RULESET trust transition is unavailable.")
   return RulesetTrustResult.Trusted(TrustAssessedRuleset(integrityChecked,approval.policyId))
  }
 }

 fun register():RulesetLifecycleResult {
  if(!PackageLifecycle.allows(PackageState.TRUST_ASSESSED,PackageState.REGISTERED))
   return RulesetLifecycleResult.Rejected("RULESET registration transition is unavailable.")
  return LifecycleRegisteredRuleset.fromTrusted(this)
 }

 internal fun rulesForRegisteredCapability():List<SemanticEvidenceRule> =
  integrityChecked.rulesForTrustedCapability()
}

class LifecycleRegisteredRuleset private constructor(
 private val trustAssessed:TrustAssessedRuleset
) {
 val packageId:String get()=trustAssessed.packageId
 val packageVersion:String get()=trustAssessed.packageVersion
 val payloadSha256:String get()=trustAssessed.payloadSha256
 val trustPolicyId:String get()=trustAssessed.trustPolicyId
 val rules:List<SemanticEvidenceRule> get()=trustAssessed.rulesForRegisteredCapability()

 companion object {
  fun fromTrusted(trustAssessed:TrustAssessedRuleset):RulesetLifecycleResult =
   RulesetLifecycleResult.Registered(LifecycleRegisteredRuleset(trustAssessed))
 }
}

/**
 * Legacy inert input retained only so the deprecated boolean-trust overload
 * can reject explicitly. It no longer advances lifecycle or semantic authority.
 */
data class RulesetTrustAssessment(val accepted:Boolean,val policyId:String) {
 init { require(policyId.isNotBlank()) }
}

sealed interface RulesetTrustResult {
 data class Trusted(val ruleset:TrustAssessedRuleset):RulesetTrustResult
 data class Rejected(val reason:String):RulesetTrustResult
}

sealed interface RulesetLifecycleResult {
 data class Registered(val ruleset:LifecycleRegisteredRuleset):RulesetLifecycleResult
 data class Rejected(val reason:String):RulesetLifecycleResult
}

object RulesetLifecycleRegistry {
 fun integrityChecked(integrityRegistered:IntegrityRegisteredRuleset):IntegrityCheckedRuleset =
  IntegrityCheckedRuleset.from(integrityRegistered)

 fun trust(
  integrityChecked:IntegrityCheckedRuleset,
  manifest:PackageManifest,
  approval:RulesetApproval
 ):RulesetTrustResult = integrityChecked.trust(manifest,approval)

 fun register(trustAssessed:TrustAssessedRuleset):RulesetLifecycleResult =
  trustAssessed.register()
}
