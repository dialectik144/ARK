package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class ExactEvidenceSelectorTest {
 private fun read(packageId:String,documentId:String,text:String,revision:String="rev",spanId:String="cluster:1/blob:2")=ZimBlobRead(
  text.toByteArray(Charsets.UTF_8),
  SourceRef(packageId,documentId,revision,spanId),
  1
 )
 private fun readBytes(bytes:ByteArray)=ZimBlobRead(bytes,SourceRef("pkg","doc","rev","cluster:1/blob:2"),1)

 @Test fun exactReadsBecomeProvenanceBearingEvidenceWithoutClaimingCoverage() {
  val selection=ExactEvidenceSelector.select("Water",listOf(
   ExactEvidenceArchive("A") { read("pkg.a","water","Boil water.") },
   ExactEvidenceArchive("B") { null }
  ))
  assertEquals(CoverageState.NOT_APPLICABLE,selection.bundle.coverage)
  assertEquals(1,selection.bundle.evidence.size)
  assertEquals(SourceRef("pkg.a","water","rev","cluster:1/blob:2"),selection.bundle.evidence.single().source)
  assertEquals("Boil water.",selection.bundle.evidence.single().text)
  assertTrue(selection.bundle.uncertaintyFlags.any { it.contains("Semantic coverage") })
  assertTrue(selection.outcomes[0] is ArchiveEvidenceOutcome.Match)
  assertTrue(selection.outcomes[1] is ArchiveEvidenceOutcome.NoMatch)
  assertEquals(RetrievalCompleteness.COMPLETE,selection.retrievalCompleteness)
 }

 @Test fun readFailureRemainsExplicitUncertaintyAndDoesNotBecomeEvidence() {
  val selection=ExactEvidenceSelector.select("Water",listOf(
   ExactEvidenceArchive("broken") { error("cluster failed") }
  ))
  assertTrue(selection.bundle.evidence.isEmpty())
  assertTrue(selection.outcomes.single() is ArchiveEvidenceOutcome.Unavailable)
  assertTrue(selection.bundle.uncertaintyFlags.any { it.contains("cluster failed") })
  assertEquals(CoverageState.NOT_APPLICABLE,selection.bundle.coverage)
  assertEquals(RetrievalCompleteness.UNAVAILABLE,selection.retrievalCompleteness)
 }

 @Test fun retrievalCompletenessDoesNotPretendToBeSemanticCoverage() {
  val partial=ExactEvidenceSelector.select("Water",listOf(
   ExactEvidenceArchive("A") { read("pkg.a","water","Boil water.") },
   ExactEvidenceArchive("broken") { error("cannot read") }
  ))
  assertEquals(RetrievalCompleteness.PARTIAL,partial.retrievalCompleteness)
  assertEquals(CoverageState.NOT_APPLICABLE,partial.bundle.coverage)
  assertTrue(partial.bundle.uncertaintyFlags.any { it.contains("Retrieval is partial") })

  val empty=ExactEvidenceSelector.select("Water",listOf(
   ExactEvidenceArchive("A") { null },
   ExactEvidenceArchive("B") { null }
  ))
  assertEquals(RetrievalCompleteness.EMPTY,empty.retrievalCompleteness)
  assertEquals(CoverageState.NOT_APPLICABLE,empty.bundle.coverage)
 }

 @Test fun evidenceIsBoundedAndCrossArchiveIdsRemainDistinct() {
  val long="x".repeat(ExactEvidenceSelector.MAX_EVIDENCE_CHARS+5)
  val selection=ExactEvidenceSelector.select("Same",listOf(
   ExactEvidenceArchive("A") { read("pkg.a","same",long) },
   ExactEvidenceArchive("B") { read("pkg.b","same","other") }
  ))
  assertEquals(ExactEvidenceSelector.MAX_EVIDENCE_CHARS,selection.bundle.evidence.first().text.length)
  assertEquals(2,selection.bundle.evidence.map { it.id }.toSet().size)
  assertTrue(selection.bundle.uncertaintyFlags.any { it.contains("truncated") })
 }

 @Test fun evidenceIdentityIncludesRevisionAndCannotCollideThroughDelimiters() {
  val reads=listOf(
   read("a:b","c","one",revision="r"),
   read("a","b:c","two",revision="r"),
   read("a:b","c","three",revision="r2")
  )
  val ids=reads.map { it.evidenceItem("text").id }
  assertEquals(ids.size,ids.toSet().size)
 }

 @Test fun malformedOrControlBearingPayloadCannotBecomeSemanticEvidenceText() {
  val malformed=ExactEvidenceSelector.select("Bad",listOf(
   ExactEvidenceArchive("binary") { readBytes(byteArrayOf(0xC3.toByte(),0x28)) }
  ))
  assertEquals(RetrievalCompleteness.UNAVAILABLE,malformed.retrievalCompleteness)
  assertTrue(malformed.bundle.evidence.isEmpty())

  val controls=ExactEvidenceSelector.select("Bad",listOf(
   ExactEvidenceArchive("binary") { readBytes(byteArrayOf('o'.code.toByte(),0,'k'.code.toByte())) }
  ))
  assertEquals(RetrievalCompleteness.UNAVAILABLE,controls.retrievalCompleteness)
  assertTrue(controls.bundle.evidence.isEmpty())
 }
}
