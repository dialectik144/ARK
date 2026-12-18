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

 fun trust(
  manifest:PackageManifest,
  assessment:RulesetTrustAssessment
 ):RulesetTrustResult {
  if(manifest.problems().isNotEmpty() || manifest.payloadType!=PackagePayloadType.RULESET)
   return RulesetTrustResult.Rejected("RULESET manifest is invalid.")
  if(manifest.id!=packageId || manifest.version!=packageVersion ||
     manifest.sha256.lowercase()!=payloadSha256)
   return RulesetTrustResult.Rejected("RULESET trust identity does not match integrity-checked instance.")
  if(!assessment.accepted)
   return RulesetTrustResult.Rejected("RULESET trust assessment did not accept the package.")
  if(!PackageLifecycle.allows(PackageState.INTEGRITY_CHECKED,PackageState.TRUST_ASSESSED))
   return RulesetTrustResult.Rejected("RULESET trust transition is unavailable.")
  return RulesetTrustResult.Trusted(
   TrustAssessedRuleset(packageId,packageVersion,payloadSha256,registered,assessment.policyId)
  )
 }
}

class TrustAssessedRuleset internal constructor(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 private val registered:IntegrityRegisteredRuleset,
 val trustPolicyId:String
) {
 init { require(trustPolicyId.isNotBlank()) }

 fun register():RulesetLifecycleResult {
  if(!PackageLifecycle.allows(PackageState.TRUST_ASSESSED,PackageState.REGISTERED))
   return RulesetLifecycleResult.Rejected("RULESET registration transition is unavailable.")
  return RulesetLifecycleResult.Registered(
   LifecycleRegisteredRuleset(packageId,packageVersion,payloadSha256,registered,trustPolicyId)
  )
 }
}

class LifecycleRegisteredRuleset internal constructor(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 private val registered:IntegrityRegisteredRuleset,
 val trustPolicyId:String
) {
 val rules:List<SemanticEvidenceRule> get()=registered.rules
}

/**
 * Explicit deterministic trust input, not publisher/signature trust and not
 * semantic authority. It can advance only an existing integrity-checked
 * instance capability; it cannot create lifecycle history by itself.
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
  trustAssessment:RulesetTrustAssessment
 ):RulesetTrustResult = integrityChecked.trust(manifest,trustAssessment)

 fun register(trustAssessed:TrustAssessedRuleset):RulesetLifecycleResult =
  trustAssessed.register()
}
