package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldDeskTest {
 @Test fun domainsComeFromRealTitlesWithSpecificTopicsWinning() {
  assertEquals(KnowledgeDomain.MEDICAL, knowledgeDomainFor("Merck Manual of Medical Information"))
  assertEquals(KnowledgeDomain.MEDICAL, knowledgeDomainFor("Australian First Aid Handbook"))
  assertEquals(KnowledgeDomain.SURVIVAL, knowledgeDomainFor("SAS Survival Handbook"))
  assertEquals(KnowledgeDomain.FOOD, knowledgeDomainFor("Permaculture Food Gardens"))
  assertEquals(KnowledgeDomain.ENGINEERING, knowledgeDomainFor("Car Electrical Repair Manual"))
  assertEquals(KnowledgeDomain.AUSTRALIA, knowledgeDomainFor("Australian Maps Collection"))
  assertEquals(KnowledgeDomain.GENERAL, knowledgeDomainFor("Wikipedia, the free encyclopedia"))
  assertEquals(KnowledgeDomain.GENERAL, knowledgeDomainFor("Wiktionary"))
 }

 @Test fun sourceStateNeverClaimsReadyWithoutAccessAndBinding() {
  assertEquals(SourceStateKind.NEEDS_RECONNECT, sourceStateForPack(false, true, true))
  assertEquals(SourceStateKind.NEEDS_REBIND, sourceStateForPack(true, false, true))
  assertEquals(SourceStateKind.READY, sourceStateForPack(true, true, false))
  assertEquals(SourceStateKind.VERIFIED_READY, sourceStateForPack(true, true, true))
 }

 @Test fun summaryIsHonestAboutMissingModelPacksAndRegion() {
  val summary = fieldDeskSummary(FieldDeskInput(
   readyPacks = 0, verifiedPacks = 0, packsNeedingAttention = 0,
   activeDownloads = 0, blockedDownloads = 0, completedUnverifiedDownloads = 0,
   modelAbsent = true, modelDamaged = false, regionConfigured = false, checkingAvailable = false))
  assertEquals("Set up your field desk", summary.headline)
  assertTrue(summary.detail.contains("No knowledge packs ready offline"))
  assertTrue(summary.detail.contains("AI model not installed"))
  assertTrue(summary.detail.contains("Set your region"))
  assertEquals(1, summary.needsAttentionCount)
 }

 @Test fun summaryReadyOnlyWhenPacksAndModelAreReallyPresent() {
  val ready = fieldDeskSummary(FieldDeskInput(
   readyPacks = 3, verifiedPacks = 2, packsNeedingAttention = 0,
   activeDownloads = 0, blockedDownloads = 0, completedUnverifiedDownloads = 0,
   modelAbsent = false, modelDamaged = false, regionConfigured = true, checkingAvailable = true))
  assertEquals("Field desk ready", ready.headline)
  assertTrue(ready.detail.contains("3 packs ready offline · 2 verified"))
  assertEquals(0, ready.needsAttentionCount)

  val packsOnly = fieldDeskSummary(FieldDeskInput(
   readyPacks = 1, verifiedPacks = 0, packsNeedingAttention = 0,
   activeDownloads = 0, blockedDownloads = 0, completedUnverifiedDownloads = 0,
   modelAbsent = true, modelDamaged = false, regionConfigured = true, checkingAvailable = false))
  assertEquals("Library ready offline", packsOnly.headline)
 }

 @Test fun blockedDownloadsSurfaceInSummaryAndAttention() {
  val summary = fieldDeskSummary(FieldDeskInput(
   readyPacks = 0, verifiedPacks = 0, packsNeedingAttention = 1,
   activeDownloads = 0, blockedDownloads = 2, completedUnverifiedDownloads = 1,
   modelAbsent = false, modelDamaged = true, regionConfigured = true, checkingAvailable = false))
  assertTrue(summary.detail.contains("2 download blocked"))
  assertTrue(summary.detail.contains("AI model needs repair"))
  assertEquals(1 + 2 + 1 + 1, summary.needsAttentionCount)
 }

 @Test fun emergencyNumbersFollowRegion() {
  assertEquals("000", emergencyNumberForRegion("Australia · New South Wales"))
  assertEquals("911", emergencyNumberForRegion("United States · California"))
  assertEquals("911", emergencyNumberForRegion("Canada"))
  assertEquals("999", emergencyNumberForRegion("United Kingdom"))
  assertEquals("112", emergencyNumberForRegion("Global"))
  assertEquals("112", emergencyNumberForRegion("Europe"))
 }

 @Test fun preparednessStatesDoNotInventSuppliesOrKnowledge() {
  val supplies = listOf(
   SupplyItem("Water", 12.0, "L", SupplyCategory.WATER),
   SupplyItem("First aid kit", 1.0, "items", SupplyCategory.HEALTH),
   SupplyItem("Soap", 2.0, "items", SupplyCategory.HYGIENE)
  )
  val states = preparednessStates(supplies, listOf("Wikipedia", "First Aid Handbook"))
  val byDomain = states.associateBy { it.domain }
  assertEquals("Supplies recorded · no matching knowledge pack", byDomain.getValue(PreparednessDomain.WATER).label)
  assertEquals("Supplies recorded · knowledge installed", byDomain.getValue(PreparednessDomain.MEDICAL).label)
  assertEquals(listOf("First Aid Handbook"), byDomain.getValue(PreparednessDomain.MEDICAL).installedSources)
  assertEquals("Not recorded yet", byDomain.getValue(PreparednessDomain.NAVIGATION).label)
  assertEquals(0, byDomain.getValue(PreparednessDomain.COMMUNICATIONS).recordedSupplies)
 }

 @Test fun safetyReflectsCompletePlanEvenWithNoDocumentsOrPacks() {
  val plan = EmergencyPlan(
   meetingPlace = "Community hall",
   outOfAreaContact = "Sam 0400 111 222",
   localContact = "Alex 0400 000 000",
   medicalNeeds = "No known needs"
  )
  val states = preparednessStates(emptyList(), emptyList(), plan)
  val safety = states.first { it.domain == PreparednessDomain.SAFETY }
  assertEquals("Emergency plan ready · 4 of 4 recorded", safety.label)
  assertTrue(safety.planReady)
  assertEquals("Open emergency plan", safety.planActionLabel)
  assertEquals(0, safety.recordedSupplies)
  assertTrue(safety.installedSources.isEmpty())
  // Plan state belongs to Safety only, never to other domains.
  assertEquals(null, states.first { it.domain == PreparednessDomain.WATER }.emergencyPlanStatus)
 }

 @Test fun safetyPartialPlanShowsExactCountMissingFieldsAndContinueAction() {
  val plan = EmergencyPlan(meetingPlace = "Community hall", localContact = "Alex 0400 000 000")
  val supplies = listOf(SupplyItem("Documents", 1.0, "items", SupplyCategory.DOCUMENTS))
  val safety = preparednessStates(supplies, listOf("Emergency Preparedness Handbook"), plan)
   .first { it.domain == PreparednessDomain.SAFETY }
  assertEquals(
   "Emergency plan started · 2 of 4 recorded · Still to record: Out-of-area contact, Medical or access needs" +
    " · Supplies recorded · knowledge installed",
   safety.label
  )
  assertFalse(safety.planReady)
  assertEquals("Continue emergency plan", safety.planActionLabel)
  assertEquals(listOf("Out-of-area contact", "Medical or access needs"), safety.emergencyPlanStatus?.missing)
  assertEquals(2, safety.emergencyPlanStatus?.recordedFields)
 }

 @Test fun safetyEmptyOrNotesOnlyPlanAndSuppliesOrPacksAloneNeverClaimReady() {
  val supplies = listOf(SupplyItem("Documents", 1.0, "items", SupplyCategory.DOCUMENTS))
  val packs = listOf("Emergency Preparedness Handbook")
  // Notes are optional and never count as a core field.
  val notesOnly = preparednessStates(emptyList(), emptyList(), EmergencyPlan(evacuationNotes = "Northern route"))
   .first { it.domain == PreparednessDomain.SAFETY }
  assertEquals("No emergency plan yet", notesOnly.label)
  assertFalse(notesOnly.planReady)
  assertEquals(0, notesOnly.emergencyPlanStatus?.recordedFields)
  assertEquals("Create emergency plan", notesOnly.planActionLabel)

  val emptyWithSignals = preparednessStates(supplies, packs, EmergencyPlan())
   .first { it.domain == PreparednessDomain.SAFETY }
  assertEquals("No emergency plan yet · Supplies recorded · knowledge installed", emptyWithSignals.label)
  assertFalse(emptyWithSignals.planReady)
  assertFalse(emptyWithSignals.label.contains("Emergency plan ready"))

  // Without a supplied plan, supplies/packs keep their old useful label but never mark ready.
  val legacy = preparednessStates(supplies, packs).first { it.domain == PreparednessDomain.SAFETY }
  assertEquals("Supplies recorded · knowledge installed", legacy.label)
  assertFalse(legacy.planReady)
  assertEquals(null, legacy.planActionLabel)
 }

 @Test fun savedSourcesDeduplicateCapAndFilter() {
  var list = emptyList<SavedSource>()
  list = addSavedSource(list, SavedSource("Water", "WHO", "Clean water…", 100))
  list = addSavedSource(list, SavedSource("Water", "WHO", "Updated…", 200))
  list = addSavedSource(list, SavedSource("Food", "FAO", "Storage…", 150))
  assertEquals(2, list.size)
  assertEquals("Water", list[0].title)
  assertEquals(1, filterSavedSources(list, "storage").size)
  assertEquals(2, filterSavedSources(list, "").size)
  assertTrue(filterSavedSources(list, "absent").isEmpty())
 }

 @Test fun recentsAreNewestFirstDedupedAndCapped() {
  var list = emptyList<String>()
  list = updatedRecents(list, "Water")
  list = updatedRecents(list, "First aid")
  list = updatedRecents(list, "water")
  assertEquals(listOf("water", "First aid"), list)
  repeat(6) { list = updatedRecents(list, "q$it") }
  assertEquals(5, list.size)
  assertFalse(list.contains("water"))
 }

 @Test fun packQueryMatchesAllTokensCaseInsensitively() {
  assertTrue(packMatchesQuery("Wikipedia English", "wiki ENG"))
  assertTrue(packMatchesQuery("Anything", ""))
  assertFalse(packMatchesQuery("Wikipedia English", "wiki french"))
 }

 @Test fun fieldDeskSummarySurfacesOpenConfirmedActionsWithoutInflatingAttentionCount() {
  val base = FieldDeskInput(
   readyPacks = 1, verifiedPacks = 1, packsNeedingAttention = 0,
   activeDownloads = 0, blockedDownloads = 0, completedUnverifiedDownloads = 0,
   modelAbsent = false, modelDamaged = false, regionConfigured = true, checkingAvailable = false,
   openConfirmedActions = 2
  )
  val summary = fieldDeskSummary(base)
  assertEquals(0, summary.needsAttentionCount)
  assertTrue(summary.detail.contains("2 confirmed actions open"))

  val single = fieldDeskSummary(base.copy(openConfirmedActions = 1))
  assertTrue(single.detail.contains("1 confirmed action open"))

  val none = fieldDeskSummary(base.copy(openConfirmedActions = 0))
  assertFalse(none.detail.contains("confirmed action"))
 }

 @Test fun fieldDeskPreparednessSubtitleCombinesSuppliesOpenActionsAndPlanHonestly() {
  val emptyPlan = EmergencyPlanRules.status(EmergencyPlan())
  assertEquals("No emergency plan yet", fieldDeskPreparednessSubtitle(0, emptyPlan, 0))
  assertEquals("3 supplies · 2 open actions · No emergency plan yet", fieldDeskPreparednessSubtitle(3, emptyPlan, 2))
  assertEquals("1 open action · No emergency plan yet", fieldDeskPreparednessSubtitle(0, emptyPlan, 1))
 }
}
