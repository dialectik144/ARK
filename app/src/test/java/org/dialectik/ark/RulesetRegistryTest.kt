package org.dialectik.ark

import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class RulesetRegistryTest {
 private fun sha(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
 private fun verifiedBytes(bytes:ByteArray):VerifiedRulesetPayload {
  val manifest=PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",bytes.size.toLong(),sha(bytes),"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
  return (RulesetIntegrityVerifier.verify(manifest,bytes) as RulesetIntegrityResult.Verified).payload
 }
 private fun verified(json:String)=verifiedBytes(json.toByteArray(Charsets.UTF_8))
 private val valid="""{"schemaVersion":1,"rules":[{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"knowledge.pack","documentId":"doc","revision":"rev","spanId":null},"support":"SUPPORTS"}]}"""

 @Test fun verifiedBytesParseIntoIntegrityBoundRegistration() {
  val out=RulesetRegistry.register(verified(valid))
  assertTrue(out is RulesetRegistrationResult.Registered)
  val registered=(out as RulesetRegistrationResult.Registered).ruleset
  assertEquals("rules.pack",registered.packageId); assertEquals("1",registered.packageVersion)
  assertEquals(sha(valid.toByteArray()),registered.payloadSha256)
  assertEquals("r1",registered.rules.single().ruleId)
 }
 @Test fun duplicateJsonKeysFailClosed() {
  assertTrue(RulesetRegistry.register(verified("""{"schemaVersion":1,"schemaVersion":1,"rules":[]}""")) is RulesetRegistrationResult.Rejected)
 }
 @Test fun unknownAndMissingFieldsFailClosed() {
  assertTrue(RulesetRegistry.register(verified("""{"schemaVersion":1,"rules":[],"extra":true}""")) is RulesetRegistrationResult.Rejected)
  assertTrue(RulesetRegistry.register(verified("""{"schemaVersion":1}""")) is RulesetRegistrationResult.Rejected)
 }
 @Test fun duplicateRuleIdsFailClosed() {
  val rule="""{"ruleId":"r1","propositionId":"p1","evidenceId":"e1","source":{"packageId":"k","documentId":"d","revision":"r","spanId":null},"support":"SUPPORTS"}"""
  assertTrue(RulesetRegistry.register(verified("""{"schemaVersion":1,"rules":[$rule,$rule]}""")) is RulesetRegistrationResult.Rejected)
 }
 @Test fun invalidSupportAndBlankIdentityFailClosed() {
  assertTrue(RulesetRegistry.register(verified(valid.replace("\"SUPPORTS\"","\"YES\""))) is RulesetRegistrationResult.Rejected)
  assertTrue(RulesetRegistry.register(verified(valid.replace("\"r1\"","\" \""))) is RulesetRegistrationResult.Rejected)
 }
 @Test fun trailingDataFractionalAndLeadingZeroSchemaFailClosed() {
  assertTrue(RulesetRegistry.register(verified(valid+" null")) is RulesetRegistrationResult.Rejected)
  assertTrue(RulesetRegistry.register(verified(valid.replace("\"schemaVersion\":1","\"schemaVersion\":1.0"))) is RulesetRegistrationResult.Rejected)
  assertTrue(RulesetRegistry.register(verified(valid.replace("\"schemaVersion\":1","\"schemaVersion\":01"))) is RulesetRegistrationResult.Rejected)
 }
 @Test fun malformedUtf8FailsClosedAfterByteIntegrity() {
  val bytes=byteArrayOf('{'.code.toByte(),0xC3.toByte(),0x28.toByte(),'}'.code.toByte())
  assertTrue(RulesetRegistry.register(verifiedBytes(bytes)) is RulesetRegistrationResult.Rejected)
 }
 @Test fun unpairedEscapedSurrogateFailsClosed() {
  val json="""{"schemaVersion":1,"rules":[{"ruleId":"\uD800","propositionId":"p","evidenceId":"e","source":{"packageId":"k","documentId":"d","revision":"r","spanId":null},"support":"SUPPORTS"}]}"""
  assertTrue(RulesetRegistry.register(verified(json)) is RulesetRegistrationResult.Rejected)
 }
 @Test fun validSupplementaryUnicodeSurvives() {
  val json=valid.replace("\"r1\"","\"r😀\"")
  val rule=(RulesetRegistry.register(verified(json)) as RulesetRegistrationResult.Registered).ruleset.rules.single()
  assertEquals("r😀",rule.ruleId)
 }
 @Test fun asciiHexDigitsDecodeIncludingEscapedSurrogatePair() {
  val json=valid.replace("\"r1\"",""" "\u00aF\uD83d\uDe00" """.trim())
  val rule=(RulesetRegistry.register(verified(json)) as RulesetRegistrationResult.Registered).ruleset.rules.single()
  assertEquals("¯😀",rule.ruleId)
 }
 @Test fun unicodeHexDigitsFailInBothPartsOfAnEscape() {
  for(escape in listOf("""\u００41""","""\u00Ａ1""","""\u00ｆ1""","""\u٠٠41""","""\uD83D\uＤE00""")) {
   val result=RulesetRegistry.register(verified(valid.replace("\"r1\"","\"$escape\"")))
   assertEquals(escape,RulesetRegistrationResult.Rejected("Invalid Unicode escape."),result)
  }
 }
 @Test fun schemaDepthFourRegistersButEitherFifthContainerIsRejected() {
  assertTrue(RulesetRegistry.register(verified(valid)) is RulesetRegistrationResult.Registered)
  for(container in listOf("[]","{}")) {
   val result=RulesetRegistry.register(verified(valid.replace("\"spanId\":null","\"spanId\":$container")))
   assertEquals(RulesetRegistrationResult.Rejected("RULESET JSON nesting limit exceeded."),result)
  }
 }
 @Test fun excessiveNestingReturnsTypedRejection() {
  val nested="[".repeat(20_000)+"null"+"]".repeat(20_000)
  val result=RulesetRegistry.register(verified(valid.replace("\"spanId\":null","\"spanId\":$nested")))
  assertEquals(RulesetRegistrationResult.Rejected("RULESET JSON nesting limit exceeded."),result)
 }
 @Test fun nullAndEmptySpanRemainDistinct() {
  val empty=valid.replace("\"spanId\":null","\"spanId\":\"\"")
  val a=(RulesetRegistry.register(verified(valid)) as RulesetRegistrationResult.Registered).ruleset.rules.single().source
  val b=(RulesetRegistry.register(verified(empty)) as RulesetRegistrationResult.Registered).ruleset.rules.single().source
  assertNull(a.spanId); assertEquals("",b.spanId)
 }
 @Test fun registrationStillCannotGrantSemanticAuthority() {
  val registered=(RulesetRegistry.register(verified(valid)) as RulesetRegistrationResult.Registered).ruleset
  val source=SourceRef("knowledge.pack","doc","rev",null)
  val evidence=EvidenceItem("e1","source",source,1.0,"fixture")
  val bundle=EvidenceBundle("test",emptyList(),listOf(evidence),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
  val detached=AvailableRuleset(
   PackageManifest("rules.pack","1","Rules","Fixture","https://example.org/rules.json","json",1,"0".repeat(64),"test",false,listOf("en"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET),
   PackageState.AVAILABLE,registered.rules)
  assertTrue(DeterministicAssessmentProducer.produce("p1",bundle,detached).assessments.isEmpty())
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(bundle,listOf(EvidenceAssessment("e1",EvidenceSupport.SUPPORTS))).coverage)
 }
}
