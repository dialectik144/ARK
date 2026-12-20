package org.dialectik.ark

import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class PropositionResolverTest {
 private val source=SourceRef("knowledge.pack","doc","rev","span")
 private fun authority(propositions:List<String>):RulesetAuthorityPipelineResult {
  val rules=propositions.mapIndexed { i,p -> """{"ruleId":"r$i","propositionId":"$p","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":"span"},"support":"SUPPORTS"}""" }.joinToString(",")
  val bytes="""{"schemaVersion":1,"rules":[$rules]}""".toByteArray()
  val sha=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
  val manifest=PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),sha,"test",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
  val root=java.nio.file.Files.createTempDirectory("ark-proposition-approval").toFile()
  val approval=RulesetApprovalStore.approveExact(root,manifest,bytes,RulesetUserConfirmation.confirmExact(manifest.id,manifest.version,manifest.sha256))
  return RulesetAuthorityPipeline.authorize(manifest,bytes,approval)
 }
 private fun selection()=ExactEvidenceSelection(
  EvidenceBundle("exact",emptyList(),listOf(EvidenceItem("e1","text",source,1.0,"exact")),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList()),
  emptyList(),RetrievalCompleteness.COMPLETE
 )
 @Test fun exactEvidenceResolvesUniqueProposition() {
  assertEquals(PropositionResolution.Resolved("p1"),PropositionResolver.resolve(selection(),listOf(authority(listOf("p1")))))
 }
 @Test fun ambiguousPropositionsFailClosed() {
  assertTrue(PropositionResolver.resolve(selection(),listOf(authority(listOf("p1","p2")))) is PropositionResolution.Unavailable)
 }
 @Test fun missingAuthorityFailsClosed() {
  assertTrue(PropositionResolver.resolve(selection(),emptyList()) is PropositionResolution.Unavailable)
 }
 @Test fun checkedReadyImplementationIsNotPubliclyConstructible() {
  val ready=DeterministicQueryOrchestrator::class.java.declaredClasses.single { it.simpleName=="Ready" }
  assertTrue(java.lang.reflect.Modifier.isPrivate(ready.modifiers))
 }
}

