package org.dialectik.ark

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LocalAssistantTest {
 private fun load(bytes:ByteArray)=RandomAccessSource { position,destination ->
  if(position<0 || position>=bytes.size) -1 else {
   val count=minOf(destination.size,bytes.size-position.toInt())
   bytes.copyInto(destination,0,position.toInt(),position.toInt()+count); count
  }
 }
 private val bytes by lazy { File(checkNotNull(javaClass.classLoader?.getResource("ark-modern-libzim-small.zim")).toURI()).readBytes() }
 private val source by lazy { load(bytes) }

 @Test fun questionTokensDropFillerAndKeepDistinctMeaningfulTerms() {
  assertEquals(listOf("water","store"),QuestionRetriever.tokens("How much water should I store?"))
  assertEquals(listOf("boil","water","advisory"),QuestionRetriever.tokens("boil water advisory"))
  assertEquals(listOf("istanbul"),QuestionRetriever.tokens("İSTANBUL"))
  assertEquals(listOf("οσ"),QuestionRetriever.tokens("ΟΣ"))
  assertTrue(QuestionRetriever.tokens("What is it?").isEmpty())
 }

 @Test fun retrievesRealModernArchiveExcerptByTitleAndPath() {
  val header=ZimArchiveProbe.probe(source,bytes.size.toLong()).header
  val archive=QuestionArchive("Modern fixture") { fullQuery,terms ->
   QuestionRetriever.searchArchive(source,header,"test.pack","a".repeat(64),fullQuery,terms,3)
  }
  val retrieval=QuestionRetriever.retrieve("How much water should I store?",listOf(archive))
  assertTrue(retrieval.unavailable.isEmpty())
  val water=retrieval.excerpts.firstOrNull { it.articleTitle.contains("water",ignoreCase=true) }
  assertNotNull(retrieval.excerpts.toString(),water)
  assertTrue(water!!.text.contains("one gallon per person"))
  assertEquals("test.pack",water.source.packageId)
  assertEquals("a".repeat(64),water.source.revision)
 }

 @Test fun unreadableArchiveIsReportedInsteadOfPretendingSuccess() {
  val retrieval=QuestionRetriever.retrieve("water",listOf(QuestionArchive("Broken pack") { _, _ -> error("corrupt archive") }))
  assertTrue(retrieval.excerpts.isEmpty())
  assertTrue(retrieval.unavailable.single().startsWith("Broken pack:"))
 }

 @Test fun unreadableMatchedEntriesAreReportedRatherThanCalledAbsent() {
  val retrieval=QuestionRetriever.retrieve("water",listOf(QuestionArchive("Pack") { _, _ ->
   ArchiveSearchResult(emptyList(),listOf("Water: content is not readable text."))
  }))
  assertTrue(retrieval.excerpts.isEmpty())
  assertEquals(listOf("Pack: Water: content is not readable text."),retrieval.unavailable)
 }

 @Test fun readableTextAcceptsCrlfButRejectsBinaryOrMalformedPayloads() {
  assertEquals("a\nb",QuestionRetriever.decodeReadableText("a\r\nb".toByteArray()))
  assertEquals("a\nb",QuestionRetriever.decodeReadableText("a\rb".toByteArray()))
  assertNull(QuestionRetriever.decodeReadableText(byteArrayOf(0x61,0x00,0x62)))
  assertNull(QuestionRetriever.decodeReadableText(byteArrayOf(0x61,0x07,0x62)))
  assertNull(QuestionRetriever.decodeReadableText(byteArrayOf(0xC3.toByte())))
 }

 @Test fun truncationNeverSplitsASurrogatePair() {
  assertEquals("ab","ab\uD83D\uDE00cd".takeUnicodeScalars(3))
  assertEquals("ab\uD83D\uDE00","ab\uD83D\uDE00cd".takeUnicodeScalars(4))
  assertEquals("","abc".takeUnicodeScalars(0))
 }

 @Test fun draftPromptMarksExcerptsUntrustedAndOutputIsBoundedVisibly() {
  val excerpt=RetrievedExcerpt("Water",SourceRef("pack","doc","b".repeat(64),null),"Store one gallon per person per day.")
  val prompt=UnverifiedDraftPrompt.render("How much water?",listOf(excerpt))
  assertTrue(prompt.contains("ARK_LOCAL_DRAFT_V1"))
  assertTrue(prompt.contains("BEGIN_UNTRUSTED_EXCERPT"))
  assertTrue(prompt.contains("Store one gallon per person per day."))
  assertTrue(prompt.length<=120_000)

  val sanitized=UnverifiedDraftPrompt.sanitizeOutput("ok\u0000\u0007 reply\u0001",4000)
  assertEquals("ok reply",sanitized)
  assertEquals("ab…",UnverifiedDraftPrompt.sanitizeOutput("ab\uD83D\uDE00cd",3))
  assertFalse(UnverifiedDraftPrompt.sanitizeOutput("ab\uD83D\uDE00cd",3).contains('\uFFFD'))

  val draft=UnverifiedDraftPrompt.format("Use stored water.","How much water?",QuestionRetrieval(listOf(excerpt),emptyList()))
  assertEquals("Use stored water.",draft?.answer)
  assertEquals("How much water?",draft?.question)
  assertEquals(1,draft?.retrieval?.excerpts?.size)
  assertNull(UnverifiedDraftPrompt.format(" \u0000 ", "q", QuestionRetrieval(emptyList(),emptyList())))
 }

 @Test fun cleanNoMatchIsDistinctFromUnreadableOrUnavailableRetrieval() {
  val clean = DraftEvidenceGate.noEvidenceState(
   QuestionRetrieval(emptyList(),emptyList(),listOf("Pack" to QuestionBodyIndexStatus.COMPLETED_NO_MATCH))
  )
  assertEquals(NoEvidenceKind.CLEAN_NO_MATCH,clean?.kind)
  assertTrue(clean!!.message.contains("was not run"))
  assertTrue(clean.nextActions.any { it.contains("broader question") })
  assertTrue(clean.nextActions.any { it.contains("offline knowledge") })
  assertTrue(clean.unavailable.isEmpty())
  val unreadable = DraftEvidenceGate.noEvidenceState(
   QuestionRetrieval(emptyList(),listOf("Pack: could not be read."),listOf("Pack" to QuestionBodyIndexStatus.NOT_ATTEMPTED))
  )
  assertEquals(NoEvidenceKind.RETRIEVAL_ISSUES,unreadable?.kind)
  assertEquals(listOf("Pack: could not be read."),unreadable!!.unavailable)
  val notBuilt=DraftEvidenceGate.noEvidenceState(
    QuestionRetrieval(emptyList(),emptyList(),listOf("Pack" to QuestionBodyIndexStatus.NOT_BUILT))
  )
  assertEquals(NoEvidenceKind.INDEX_NOT_BUILT,notBuilt?.kind)
  assertFalse(notBuilt!!.message.contains("unreadable",ignoreCase=true))
  assertFalse(notBuilt.message.contains("could not be read",ignoreCase=true))
  for (status in listOf(QuestionBodyIndexStatus.UNAVAILABLE,QuestionBodyIndexStatus.TRUNCATED,QuestionBodyIndexStatus.COMPLETED_WITH_HITS)) {
    val state = DraftEvidenceGate.noEvidenceState(QuestionRetrieval(emptyList(),emptyList(),listOf("Pack" to status)))
   assertEquals(status.toString(),NoEvidenceKind.INDEX_INCOMPLETE,state?.kind)
   assertEquals(listOf("Pack" to status),state!!.archiveBodyIndexStatuses)
  }
  val excerpt = RetrievedExcerpt("Water",SourceRef("pack","doc","b".repeat(64),null),"Store water.")
  assertNull(DraftEvidenceGate.noEvidenceState(QuestionRetrieval(listOf(excerpt),listOf("Pack: unreadable."))))
 }

 @Test fun noEvidenceNeverInvokesGenerationAndEvidencePathGeneratesOnce() {
  var calls = 0
  val generator: () -> String = { calls++; "generated draft" }
  val cleanOutcome = DraftEvidenceGate.generateDraft("unmatched question",QuestionRetrieval(emptyList(),emptyList()),generator)
  assertTrue(cleanOutcome is DraftGenerationOutcome.NoEvidence)
  assertEquals(NoEvidenceKind.CLEAN_NO_MATCH,(cleanOutcome as DraftGenerationOutcome.NoEvidence).state.kind)
  assertEquals(0,calls)
  val brokenRetrieval = QuestionRetriever.retrieve("water",listOf(QuestionArchive("Broken pack") { _, _ -> error("corrupt archive") }))
  val unavailableOutcome = DraftEvidenceGate.generateDraft("water",brokenRetrieval,generator)
  assertTrue(unavailableOutcome is DraftGenerationOutcome.NoEvidence)
  assertEquals(NoEvidenceKind.RETRIEVAL_ISSUES,(unavailableOutcome as DraftGenerationOutcome.NoEvidence).state.kind)
  assertEquals(0,calls)
  val excerpt = RetrievedExcerpt("Water",SourceRef("pack","doc","b".repeat(64),null),"Store one gallon per person per day.")
  val retrieval = QuestionRetrieval(listOf(excerpt),emptyList())
  val draftOutcome = DraftEvidenceGate.generateDraft("How much water?",retrieval,generator)
  assertEquals(1,calls)
  assertTrue(draftOutcome is DraftGenerationOutcome.Draft)
  val draft = (draftOutcome as DraftGenerationOutcome.Draft).draft
  assertEquals("generated draft",draft.answer)
  assertEquals(retrieval,draft.retrieval)
  try {
   DraftEvidenceGate.generateDraft("How much water?",retrieval) { "  " }
   fail("empty model output with evidence must still fail")
  } catch (expected: IllegalStateException) {
   assertEquals("The local model returned an empty draft.",expected.message)
  }
 }

 @Test fun realArchiveNoMatchIsCleanNoEvidence() {
  val header = ZimArchiveProbe.probe(source,bytes.size.toLong()).header
  val archive = QuestionArchive("Modern fixture") { fullQuery,terms ->
   QuestionRetriever.searchArchive(source,header,"test.pack","a".repeat(64),fullQuery,terms,3)
  }
  val retrieval = QuestionRetriever.retrieve("zxqvbnkj",listOf(archive))
  assertTrue(retrieval.excerpts.isEmpty())
  assertTrue(retrieval.unavailable.isEmpty())
  var calls = 0
  val outcome = DraftEvidenceGate.generateDraft("zxqvbnkj",retrieval) { calls++; "must not run" }
  assertTrue(outcome is DraftGenerationOutcome.NoEvidence)
  assertEquals(NoEvidenceKind.CLEAN_NO_MATCH,(outcome as DraftGenerationOutcome.NoEvidence).state.kind)
  assertEquals(0,calls)
 }
}
