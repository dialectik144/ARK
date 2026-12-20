package org.dialectik.ark

import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class RulesetAuthorityPipelineTest {
 private val source=SourceRef("knowledge.pack","doc","rev","span")
 private val json="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":"span"},"support":"SUPPORTS"}]}"""
 private val bytes=json.toByteArray()
 private fun manifest(payload:ByteArray=bytes):PackageManifest {
  val digest=MessageDigest.getInstance("SHA-256").digest(payload).joinToString(""){"%02x".format(it)}
  return PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",payload.size.toLong(),digest,"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
 }
 private fun approval(m:PackageManifest=manifest(),payload:ByteArray=bytes):RulesetApproval {
  val root=java.nio.file.Files.createTempDirectory("ark-approval").toFile()
  return RulesetApprovalStore.approveExact(root,m,payload,RulesetUserConfirmation.confirmExact(m.id,m.version,m.sha256))
 }


 @Test fun exactPayloadCanReachSemanticAuthorityThroughSinglePipeline() {
  val result=RulesetAuthorityPipeline.authorize(manifest(),bytes,approval())
  assertTrue(result is RulesetAuthorityPipelineResult.Authorized)
  val authority=(result as RulesetAuthorityPipelineResult.Authorized).ruleset
  assertEquals("rules.pack",authority.packageId)
  assertEquals(manifest().sha256,authority.payloadSha256)
 }

 @Test fun rejectedTrustCannotReachSemanticAuthority() {
  val result=RulesetAuthorityPipeline.authorize(manifest(),bytes,RulesetTrustAssessment(false,"explicit-test-policy"))
  assertTrue(result is RulesetAuthorityPipelineResult.Rejected)
 }

 @Test fun changedPayloadCannotBorrowManifestIdentity() {
  val changed=bytes+" ".toByteArray()
  val result=RulesetAuthorityPipeline.authorize(manifest(),changed,approval())
  assertTrue(result is RulesetAuthorityPipelineResult.Rejected)
 }

 @Test fun nonRulesetManifestCannotEnterPipeline() {
  val m=manifest().copy(payloadType=PackagePayloadType.KNOWLEDGE)
  val result=RulesetAuthorityPipeline.authorize(m,bytes,null)
  assertTrue(result is RulesetAuthorityPipelineResult.Rejected)
 }

 @Test fun pipelineAuthorityDrivesRetrievedEvidenceWithoutDetachedRules() {
  val authority=(RulesetAuthorityPipeline.authorize(manifest(),bytes,approval()) as RulesetAuthorityPipelineResult.Authorized).ruleset
  val item=EvidenceItem("e1","text",source,1.0,"exact")
  val selection=ExactEvidenceSelection(
   EvidenceBundle("exact_article_lookup",emptyList(),listOf(item),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),listOf("Semantic coverage has not been evaluated.")),
   listOf(ArchiveEvidenceOutcome.Match("archive",item)),
   RetrievalCompleteness.COMPLETE
  )
  val evaluated=AuthoritativeEvidenceEvaluator.evaluate("p1",selection,authority)
  assertEquals(CoverageState.SUPPORTED,evaluated.bundle.coverage)
 }
}
