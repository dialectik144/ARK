package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryInterpretationTest {

 @Test
 fun highRiskTriageQueriesEscalateWithRegionAwareEmergencyNumber() {
  val au = QueryInterpreter.interpret("Severe bleeding from arm injury", "Australia · New South Wales")
  assertEquals(QueryRiskLevel.HIGH, au.riskLevel)
  assertEquals(QueryUrgency.IMMEDIATE, au.urgency)
  assertEquals(QueryIntent.EMERGENCY_TRIAGE, au.intent)
  assertEquals(PreparednessDomain.MEDICAL, au.domain)
  assertNotNull(au.safetyGuidance)
  assertTrue(au.safetyGuidance!!.contains("000"))
  assertTrue(au.clarificationNeeded)
  assertTrue(au.missingFacts.any { it.contains("000") })

  val us = QueryInterpreter.interpret("gas leak in kitchen", "United States")
  assertEquals(QueryRiskLevel.HIGH, us.riskLevel)
  assertEquals(QueryUrgency.IMMEDIATE, us.urgency)
  assertEquals(QueryIntent.EMERGENCY_TRIAGE, us.intent)
  assertEquals(PreparednessDomain.SAFETY, us.domain)
  assertTrue(us.safetyGuidance!!.contains("911"))

  val global = QueryInterpreter.interpret("snake bite on ankle", "Global")
  assertEquals(QueryRiskLevel.HIGH, global.riskLevel)
  assertEquals(QueryUrgency.IMMEDIATE, global.urgency)
  assertTrue(global.safetyGuidance!!.contains("112 (works in most countries)"))
  assertTrue(global.missingFacts.any { it.contains("Region is set to Global") })
  assertTrue(global.uncertainty.any { it.contains("Region is unset (Global)") })
 }

 @Test
 fun identificationQueriesRefuseTextOnlyIdentificationCertainty() {
  val mushroom = QueryInterpreter.interpret("is this mushroom safe to eat", "Australia")
  assertEquals(QueryIntent.IDENTIFICATION, mushroom.intent)
  assertEquals(QueryRiskLevel.HIGH, mushroom.riskLevel)
  assertEquals(PreparednessDomain.FOOD, mushroom.domain)
  assertNotNull(mushroom.safetyGuidance)
  assertTrue(mushroom.safetyGuidance!!.contains("do not rely on text alone"))
  assertTrue(mushroom.missingFacts.any { it.contains("cannot reliably identify plants, mushrooms, animals, rashes or chemicals") })

  val spider = QueryInterpreter.interpret("identify spider bite", "United Kingdom")
  assertEquals(QueryIntent.IDENTIFICATION, spider.intent)
  assertEquals(QueryRiskLevel.HIGH, spider.riskLevel)
  assertEquals(QueryUrgency.IMMEDIATE, spider.urgency)
  assertEquals(PreparednessDomain.MEDICAL, spider.domain)
  assertTrue(spider.safetyGuidance!!.contains("999"))
 }

 @Test
 fun elevatedAndStandardQueriesClassifyWithoutSpuriousHighRiskNotices() {
  val water = QueryInterpreter.interpret("how to boil and purify water", "Australia")
  assertEquals(QueryRiskLevel.ELEVATED, water.riskLevel)
  assertEquals(QueryUrgency.SOON, water.urgency)
  assertEquals(QueryIntent.PROCEDURE, water.intent)
  assertEquals(PreparednessDomain.WATER, water.domain)
  assertNull(water.safetyGuidance)

  val language = QueryInterpreter.interpret("Language", "Australia")
  assertEquals(QueryRiskLevel.STANDARD, language.riskLevel)
  assertEquals(QueryUrgency.ROUTINE, language.urgency)
  assertEquals(QueryIntent.REFERENCE, language.intent)
  assertNull(language.domain)
  assertNull(language.safetyGuidance)
  assertFalse(language.clarificationNeeded)
  assertEquals(listOf("language"), language.entities)
 }

 @Test
 fun boundedPromptPolicyRemovesGeneralKnowledgeAllowanceAndAddsLimitations() {
  val e1 = RetrievedExcerpt("Water safety", SourceRef("pack.a", "doc/water", "1234567890abcdef", null), "Boil rolling for one minute.")
  val e2 = RetrievedExcerpt("First aid", SourceRef("pack.b", "doc/aid", "fedcba0987654321", null), "Apply firm direct pressure.")
  val interp = QueryInterpreter.interpret("severe bleeding", "Australia")
  val prompt = UnverifiedDraftPrompt.render(
   question = "severe bleeding",
   excerpts = listOf(e1, e2),
   interpretation = interp,
   indexStatuses = listOf(
    "Pack A" to QuestionBodyIndexStatus.NOT_BUILT,
    "Pack B" to QuestionBodyIndexStatus.UNAVAILABLE,
    "Pack C" to QuestionBodyIndexStatus.TRUNCATED
   )
  )
  assertTrue(prompt.startsWith("ARK_LOCAL_DRAFT_V1"))
  assertTrue(prompt.contains("POLICY: ${UnverifiedDraftPrompt.REASONING_POLICY_VERSION}"))
  assertFalse(prompt.contains("You may use general knowledge"))
  assertTrue(prompt.contains("QUERY_INTERPRETATION: intent=EMERGENCY_TRIAGE | domain=MEDICAL | risk=HIGH | urgency=IMMEDIATE | region=Australia"))
  assertTrue(prompt.contains("SAFETY_REQUIREMENT:"))
  assertTrue(prompt.contains("000"))
  assertTrue(prompt.contains("EVIDENCE_LIMITATIONS:"))
  assertTrue(prompt.contains("not built"))
  assertTrue(prompt.contains("unavailable"))
  assertTrue(prompt.contains("truncated"))
  assertTrue(prompt.contains("SOURCE [S1]: pack.a | 1234567890ab | doc/water | Water safety"))
  assertTrue(prompt.contains("SOURCE [S2]: pack.b | fedcba098765 | doc/aid | First aid"))
  assertTrue(prompt.contains("BEGIN_UNTRUSTED_EXCERPT"))
  assertTrue(prompt.contains("END_UNTRUSTED_EXCERPT"))
 }

 @Test
 fun draftCitationValidatorAcceptsValidSourceIdsAndFlagsInvalidOrCheckedIds() {
  val valid = DraftCitationValidator.validate("Boil water [S1] and store cleanly [S1, S2] (see [SOURCE 2]).", excerptCount = 2)
  assertEquals(listOf("S1", "S2"), valid.validCitationIds)
  assertTrue(valid.invalidCitations.isEmpty())
  assertTrue(valid.hasValidCitations)
  assertFalse(valid.hasInvalidCitations)
  assertNull(valid.warning)

  val invalid = DraftCitationValidator.validate("Use [S0], [S1], [S3], and checked [E1] in [2026] [optional].", excerptCount = 2)
  assertEquals(listOf("S1"), invalid.validCitationIds)
  assertEquals(listOf("[S0]", "[S3]", "[E1]"), invalid.invalidCitations)
  assertTrue(invalid.hasInvalidCitations)
  assertNotNull(invalid.warning)
  assertTrue(invalid.warning!!.contains("[S0]"))
  assertTrue(invalid.warning!!.contains("[S3]"))
  assertTrue(invalid.warning!!.contains("[E1]"))

  val none = DraftCitationValidator.validate("Ordinary text [2026] with [note] only.", excerptCount = 2)
  assertFalse(none.hasValidCitations)
  assertFalse(none.hasInvalidCitations)
  assertNull(none.warning)
 }

 @Test
 fun draftEvidenceGatePreservesZeroEvidenceNoRunAndFlagsHallucinatedCitations() {
  val interp = QueryInterpreter.interpret("severe bleeding", "Australia")
  var calls = 0
  val noEv = DraftEvidenceGate.generateDraft("severe bleeding", QuestionRetrieval(emptyList(), emptyList()), interp) {
   calls++
   "must not run"
  }
  assertEquals(0, calls)
  assertTrue(noEv is DraftGenerationOutcome.NoEvidence)
  val state = (noEv as DraftGenerationOutcome.NoEvidence).state
  assertEquals(interp, state.interpretation)
  assertTrue(state.nextActions.first().contains("000"))

  val excerpt = RetrievedExcerpt("First aid", SourceRef("pack.a", "doc/aid", "a".repeat(64), null), "Apply pressure.")
  val retrieval = QuestionRetrieval(listOf(excerpt), emptyList())
  val draftOutcome = DraftEvidenceGate.generateDraft("severe bleeding", retrieval, interp) {
   calls++
   "Apply firm pressure [S1]. Ignore [S9]."
  }
  assertEquals(1, calls)
  assertTrue(draftOutcome is DraftGenerationOutcome.Draft)
  val draft = (draftOutcome as DraftGenerationOutcome.Draft).draft
  assertEquals(interp, draft.interpretation)
  assertEquals(listOf("S1"), draft.citationReport.validCitationIds)
  assertEquals(listOf("[S9]"), draft.citationReport.invalidCitations)
  assertTrue(draft.citationReport.hasInvalidCitations)
 }
}
