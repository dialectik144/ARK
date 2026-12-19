package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class SynthesisPresentationTest {
 private fun evidence(citation:String,evidenceId:String,text:String,support:EvidenceSupport=EvidenceSupport.SUPPORTS)=
  SynthesisEvidence(citation,evidenceId,text,SourceRef("pack","doc-$citation","rev","span-$citation"),support)

 @Test fun eachOutputLineKeepsItsExactSourceControls() {
  val first=evidence("E1","one","first quotation")
  val second=evidence("E2","two","second quotation")
  val output=ValidatedSynthesisOutput(
   "first quotation\nsecond quotation",
   listOf(ValidatedSynthesisLine(first.text,listOf(first)),ValidatedSynthesisLine(second.text,listOf(second)))
  )

  val lines=SynthesisPresentation.lines(output)

  assertEquals(listOf("first quotation","second quotation"),lines.map { it.displayText })
  assertEquals(listOf("E1"),lines[0].citationControls.map { it.citationId })
  assertEquals("doc-E1",lines[0].citationControls.single().source.documentId)
  assertEquals(listOf("E2"),lines[1].citationControls.map { it.citationId })
  assertEquals("doc-E2",lines[1].citationControls.single().source.documentId)
 }

 @Test fun citationLikeSourceTextNeverCreatesAControl() {
  val actual=evidence("E1","one","literal [E9] source text")
  val lines=SynthesisPresentation.lines(ValidatedSynthesisOutput(actual.text,listOf(ValidatedSynthesisLine(actual.text,listOf(actual)))))

  assertEquals("literal [E9] source text",lines.single().displayText)
  assertEquals(listOf("E1"),lines.single().citationControls.map { it.citationId })
 }

 @Test fun conflictLineKeepsBothAssessedSidesAndSources() {
  val support=evidence("E1","support","position one")
  val conflict=evidence("E2","conflict","position two",EvidenceSupport.CONFLICTS)
  val line=ValidatedSynthesisLine("Conflicting evidence is present",listOf(support,conflict))

  val displayed=SynthesisPresentation.lines(ValidatedSynthesisOutput(line.text,listOf(line))).single()

  assertEquals(listOf("E1","E2"),displayed.citationControls.map { it.citationId })
  assertEquals(listOf(EvidenceSupport.SUPPORTS,EvidenceSupport.CONFLICTS),displayed.citationControls.map { it.support })
  assertEquals(listOf("doc-E1","doc-E2"),displayed.citationControls.map { it.source.documentId })
 }
}
