package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class SynthesisOutputValidatorTest {
 private val source=SourceRef("knowledge.pack","doc","rev","span")
 private fun packet(
  conflicts:List<String> = emptyList(),
  uncertainty:List<String> = emptyList()
 )=BoundedSynthesisPacket(
  "p1",CoverageState.SUPPORTED,
  listOf(SynthesisEvidence("E1","e1","bounded fact",source,EvidenceSupport.SUPPORTS)),
  conflicts,uncertainty,"rules.pack","1","abc","policy"
 )

 @Test fun acceptsOnlyKnownCitedOutputAndResolvesExactSource() {
  val result=SynthesisOutputValidator.validate(packet(),"The bounded fact is reported. [E1]")
  assertTrue(result is SynthesisValidationResult.Accepted)
  val accepted=result as SynthesisValidationResult.Accepted
  assertEquals(source,accepted.output.lines.single().citations.single().source)
  assertTrue(accepted.output.modelGenerated)
 }

 @Test fun rejectsUnknownCitation() {
  val result=SynthesisOutputValidator.validate(packet(),"Claim. [E2]")
  assertTrue(result is SynthesisValidationResult.Rejected)
 }

 @Test fun rejectsUncitedSubstantiveLine() {
  val result=SynthesisOutputValidator.validate(packet(),"Claim without evidence.")
  assertTrue(result is SynthesisValidationResult.Rejected)
 }

 @Test fun rejectsSilentConflict() {
  val result=SynthesisOutputValidator.validate(packet(conflicts=listOf("sources disagree")),"Claim. [E1]")
  assertTrue(result is SynthesisValidationResult.Rejected)
 }

 @Test fun rejectsSilentUncertainty() {
  val result=SynthesisOutputValidator.validate(packet(uncertainty=listOf("coverage limited")),"Claim. [E1]")
  assertTrue(result is SynthesisValidationResult.Rejected)
 }

 @Test fun acceptsExplicitConflictAndUncertaintyAcknowledgement() {
  val result=SynthesisOutputValidator.validate(
   packet(conflicts=listOf("sources disagree"),uncertainty=listOf("coverage limited")),
   "Evidence is conflicting and the conclusion remains uncertain. [E1]"
  )
  assertTrue(result is SynthesisValidationResult.Accepted)
 }

 @Test fun emptyOutputFailsClosed() {
  assertTrue(SynthesisOutputValidator.validate(packet(),"   ") is SynthesisValidationResult.Rejected)
 }
}
