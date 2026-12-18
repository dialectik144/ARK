package org.dialectik.ark

sealed interface RulesetAuthorityPipelineResult {
 data class Authorized(val ruleset:SemanticAuthorityRuleset):RulesetAuthorityPipelineResult
 data class Rejected(val reason:String):RulesetAuthorityPipelineResult
}

/**
 * Single production boundary from exact RULESET payload bytes to semantic
 * authority. Trust acceptance remains an explicit input from the caller's
 * user/policy decision; payload identity, lifecycle identity and semantic rules
 * cannot be supplied independently or substituted between stages.
 */
object RulesetAuthorityPipeline {
 fun authorize(
  manifest:PackageManifest,
  payloadBytes:ByteArray,
  trustAssessment:RulesetTrustAssessment
 ):RulesetAuthorityPipelineResult {
  val verified=when(val result=RulesetIntegrityVerifier.verify(manifest,payloadBytes)) {
   is RulesetIntegrityResult.Verified -> result.payload
   is RulesetIntegrityResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  val integrityRegistered=when(val result=RulesetRegistry.register(verified)) {
   is RulesetRegistrationResult.Registered -> result.ruleset
   is RulesetRegistrationResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  val integrityChecked=RulesetLifecycleRegistry.integrityChecked(integrityRegistered)
  val trustAssessed=when(val result=RulesetLifecycleRegistry.trust(integrityChecked,manifest,trustAssessment)) {
   is RulesetTrustResult.Trusted -> result.ruleset
   is RulesetTrustResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  val lifecycleRegistered=when(val result=RulesetLifecycleRegistry.register(trustAssessed)) {
   is RulesetLifecycleResult.Registered -> result.ruleset
   is RulesetLifecycleResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  val policyAuthorized=when(val result=RulesetTrustPolicy.evaluate(lifecycleRegistered,manifest)) {
   is RulesetTrustPolicyResult.Authorized -> result.ruleset
   is RulesetTrustPolicyResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  return when(val result=SemanticAuthorityPolicy.authorize(policyAuthorized)) {
   is SemanticAuthorityResult.Authorized -> RulesetAuthorityPipelineResult.Authorized(result.ruleset)
   is SemanticAuthorityResult.Rejected -> RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
 }
}
