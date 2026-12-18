package org.dialectik.ark

import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.*
import org.junit.Test

class RulesetIntegrityVerifierTest {
 private val bytes="{\"schemaVersion\":1,\"rules\":[]}".toByteArray()
 private fun sha(value:ByteArray)=MessageDigest.getInstance("SHA-256").digest(value).joinToString("") { "%02x".format(it) }
 private fun manifest(
  payload:ByteArray=bytes,
  id:String="rules.pack",
  version:String="1",
  digest:String=sha(payload),
  type:PackagePayloadType=PackagePayloadType.RULESET,
  declaredBytes:Long=payload.size.toLong()
 )=PackageManifest(id,version,"Rules","Fixture","https://example.org/rules.json","json",declaredBytes,digest,"test-only",false,listOf("en"),emptyList(),emptyList(),payloadType=type)

 @Test fun exactBytesAndDigestVerify() {
  val result=RulesetIntegrityVerifier.verify(manifest(),bytes)
  assertTrue(result is RulesetIntegrityResult.Verified)
  val verified=(result as RulesetIntegrityResult.Verified).payload
  assertEquals("rules.pack",verified.packageId)
  assertEquals("1",verified.packageVersion)
  assertEquals(sha(bytes),verified.payloadSha256)
  assertArrayEquals(bytes,verified.payloadBytes)
 }

 @Test fun oneByteMutationFails() {
  val mutated=bytes.copyOf().also { it[it.lastIndex]=(it.last()+1).toByte() }
  assertTrue(RulesetIntegrityVerifier.verify(manifest(),mutated) is RulesetIntegrityResult.Rejected)
 }

 @Test fun wrongDigestFails() {
  assertTrue(RulesetIntegrityVerifier.verify(manifest(digest="0".repeat(64)),bytes) is RulesetIntegrityResult.Rejected)
 }

 @Test fun nonRulesetAndInvalidManifestFail() {
  assertTrue(RulesetIntegrityVerifier.verify(manifest(type=PackagePayloadType.KNOWLEDGE),bytes) is RulesetIntegrityResult.Rejected)
  assertTrue(RulesetIntegrityVerifier.verify(manifest(id="INVALID"),bytes) is RulesetIntegrityResult.Rejected)
 }

 @Test fun emptyAndSizeMismatchFailClosed() {
  assertTrue(RulesetIntegrityVerifier.verify(manifest(payload=byteArrayOf(),declaredBytes=1),byteArrayOf()) is RulesetIntegrityResult.Rejected)
  assertTrue(RulesetIntegrityVerifier.verify(manifest(declaredBytes=bytes.size.toLong()+1),bytes) is RulesetIntegrityResult.Rejected)
 }

 @Test fun identityIsBoundToManifestPackageAndVersion() {
  val a=(RulesetIntegrityVerifier.verify(manifest(id="rules.a",version="1"),bytes) as RulesetIntegrityResult.Verified).payload
  val b=(RulesetIntegrityVerifier.verify(manifest(id="rules.b",version="2"),bytes) as RulesetIntegrityResult.Verified).payload
  assertNotEquals(a.packageId,b.packageId)
  assertNotEquals(a.packageVersion,b.packageVersion)
  assertEquals(a.payloadSha256,b.payloadSha256)
 }

 @Test fun equivalentLookingByteDifferentPayloadCannotBorrowIntegrity() {
  val alternate="{ \"schemaVersion\":1,\"rules\":[]}".toByteArray()
  assertNotEquals(sha(bytes),sha(alternate))
  assertTrue(RulesetIntegrityVerifier.verify(manifest(),alternate) is RulesetIntegrityResult.Rejected)
 }

 @Test fun verifiedPayloadDefensivelyCopiesBytes() {
  val mutable=bytes.copyOf()
  val verified=(RulesetIntegrityVerifier.verify(manifest(mutable),mutable) as RulesetIntegrityResult.Verified).payload
  mutable[0]='X'.code.toByte()
  assertArrayEquals(bytes,verified.payloadBytes)
 }

 @Test fun successfulVerificationRetainsTheHashedBytesDuringConcurrentMutation() {
  val input=ByteArray(512*1024)
  val expected=manifest(input)
  val running=AtomicBoolean(true)
  val started=CountDownLatch(1)
  val mutator=Thread {
   started.countDown()
   while(running.get()) {
    input[0]=1
    input[0]=0
   }
  }
  mutator.start()
  try {
   started.await()
   repeat(60) {
    val result=RulesetIntegrityVerifier.verify(expected,input)
    if(result is RulesetIntegrityResult.Verified) {
     val retained=result.payload.payloadBytes
     assertEquals(expected.bytes,retained.size.toLong())
     assertEquals(expected.sha256,sha(retained))
    }
   }
  } finally {
   running.set(false)
   mutator.join()
  }
  val verified=(RulesetIntegrityVerifier.verify(expected,input) as RulesetIntegrityResult.Verified).payload
  assertEquals(expected.sha256,sha(verified.payloadBytes))
 }

 @Test fun verifiedPayloadDoesNotExposeMutableBackingBytes() {
  val verified=(RulesetIntegrityVerifier.verify(manifest(),bytes) as RulesetIntegrityResult.Verified).payload
  val exposed=verified.payloadBytes
  exposed[0]='X'.code.toByte()
  assertArrayEquals(bytes,verified.payloadBytes)
  assertEquals(sha(bytes),verified.payloadSha256)
 }

 @Test fun integrityFactDoesNotEnableSemanticAuthority() {
  assertTrue(RulesetIntegrityVerifier.verify(manifest(),bytes) is RulesetIntegrityResult.Verified)
  val source=SourceRef("knowledge.pack","doc","rev","span")
  val evidence=EvidenceItem("e1","source",source,1.0,"fixture")
  val bundle=EvidenceBundle("test",emptyList(),listOf(evidence),emptyList(),CoverageState.NOT_APPLICABLE,emptyList(),emptyList())
  val detachedManifest=manifest()
  val detachedRule=SemanticEvidenceRule("r1","p1","e1",source,EvidenceSupport.SUPPORTS)
  val out=DeterministicAssessmentProducer.produce("p1",bundle,AvailableRuleset(detachedManifest,PackageState.AVAILABLE,listOf(detachedRule)))
  assertTrue(out.assessments.isEmpty())
  assertEquals(CoverageState.NOT_APPLICABLE,DeterministicCoverageEvaluator.evaluate(bundle,listOf(EvidenceAssessment("e1",EvidenceSupport.SUPPORTS))).coverage)
 }
}
