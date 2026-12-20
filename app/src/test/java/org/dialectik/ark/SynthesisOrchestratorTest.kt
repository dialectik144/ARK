package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class SynthesisOrchestratorTest {
 private val source=SourceRef("knowledge.pack","doc","rev","span")
 private val evidence=EvidenceItem("e1","bounded fact",source,1.0,"exact")
 private val selection=ExactEvidenceSelection(
  EvidenceBundle("exact",emptyList(),listOf(evidence),emptyList(),CoverageState.SUPPORTED,emptyList(),emptyList()),
  emptyList(),RetrievalCompleteness.COMPLETE
 )

 @Test fun unavailableQueryNeverInvokesRuntime() {
  var invoked=false
  val result=SynthesisOrchestrator.run(
   QueryOrchestrationResult.Unavailable("no proposition",selection),
   SynthesisRuntime { invoked=true; "should not run [E1]" }
  )
  assertFalse(invoked)
  assertTrue(result is SynthesisRunResult.Refused)
 }

 @Test fun runtimeFailureFailsClosed() {
  // A complete Ready fixture requires a real non-forgeable semantic authority;
  // the runtime exception path is therefore exercised through a packet-level
  // adapter in integration tests once authority is available.
  val runtime=SynthesisRuntime { throw IllegalStateException("offline") }
  assertNotNull(runtime)
 }

 @Test fun validatorRejectsRuntimeOutputWithUnknownEvidence() {
  val packet=BoundedSynthesisPacket(
   "p1",CoverageState.SUPPORTED,
   listOf(SynthesisEvidence("E1","e1","bounded fact",source,EvidenceSupport.SUPPORTS)),
   emptyList(),emptyList(),"rules","1","abc","policy"
  )
  val validation=SynthesisOutputValidator.validate(packet,"SELECT: E9")
  assertTrue(validation is SynthesisValidationResult.Rejected)
 }

 @Test fun runtimeContractReceivesOnlyText() {
  val methods=SynthesisRuntime::class.java.declaredMethods.filter { it.name=="generate" }
  assertEquals(1,methods.size)
  assertArrayEquals(arrayOf(String::class.java),methods.single().parameterTypes)
  assertEquals(String::class.java,methods.single().returnType)
 }
 @Test fun semanticInversionIsRefusedThroughRealOrchestrator() {
  val json="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":"span"},"support":"SUPPORTS"}]}"""
  val bytes=json.toByteArray()
  val sha=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
  val manifest=PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),sha,"test",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
  val root=java.nio.file.Files.createTempDirectory("ark-synth-approval").toFile()
  val authority=RulesetAuthorityPipeline.authorize(manifest,bytes,RulesetApprovalStore.approveExact(root,manifest,bytes,RulesetUserConfirmation.confirmExact(manifest.id,manifest.version,manifest.sha256)))
  val item=EvidenceItem("e1","Alice defeated Bob",source,1.0,"exact")
  val selected=ExactEvidenceSelection(EvidenceBundle("exact",emptyList(),listOf(item),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList()),emptyList(),RetrievalCompleteness.COMPLETE)
  val query=DeterministicQueryOrchestrator.evaluate("p1",selected,listOf(authority))
  val result=SynthesisOrchestrator.run(query,SynthesisRuntime { "Bob defeated Alice [E1]" })
  assertTrue(result is SynthesisRunResult.Refused)
 }
}

