package org.dialectik.ark

sealed interface RulesetAuthorityPipelineResult {
 data class Authorized(val ruleset:SemanticAuthorityRuleset):RulesetAuthorityPipelineResult
 data class Rejected(val reason:String):RulesetAuthorityPipelineResult
}

object RulesetAuthorityPipeline {
 fun authorize(manifest:PackageManifest,payloadBytes:ByteArray,approval:RulesetApproval?):RulesetAuthorityPipelineResult {
  if(approval==null || !approval.matches(manifest))
   return RulesetAuthorityPipelineResult.Rejected("Exact user approval is required for semantic RULESET authority.")
  val verified=when(val result=RulesetIntegrityVerifier.verify(manifest,payloadBytes)) {
   is RulesetIntegrityResult.Verified -> result.payload
   is RulesetIntegrityResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  val integrityRegistered=when(val result=RulesetRegistry.register(verified)) {
   is RulesetRegistrationResult.Registered -> result.ruleset
   is RulesetRegistrationResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  val integrityChecked=RulesetLifecycleRegistry.integrityChecked(integrityRegistered)
  val trustAssessed=when(val result=RulesetLifecycleRegistry.trust(integrityChecked,manifest,RulesetTrustAssessment(true,approval.policyId))) {
   is RulesetTrustResult.Trusted -> result.ruleset
   is RulesetTrustResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  val lifecycleRegistered=when(val result=RulesetLifecycleRegistry.register(trustAssessed)) {
   is RulesetLifecycleResult.Registered -> result.ruleset
   is RulesetLifecycleResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  val policyAuthorized=when(val result=RulesetTrustPolicy.evaluate(lifecycleRegistered,manifest,approval)) {
   is RulesetTrustPolicyResult.Authorized -> result.ruleset
   is RulesetTrustPolicyResult.Rejected -> return RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
  return when(val result=SemanticAuthorityPolicy.authorize(policyAuthorized)) {
   is SemanticAuthorityResult.Authorized -> RulesetAuthorityPipelineResult.Authorized(result.ruleset)
   is SemanticAuthorityResult.Rejected -> RulesetAuthorityPipelineResult.Rejected(result.reason)
  }
 }

 @Deprecated("Caller trust booleans cannot mint semantic authority.")
 fun authorize(manifest:PackageManifest,payloadBytes:ByteArray,trustAssessment:RulesetTrustAssessment):RulesetAuthorityPipelineResult =
  RulesetAuthorityPipelineResult.Rejected("Caller-supplied trust assessment cannot mint semantic authority.")
}
