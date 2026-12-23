package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyPlanTest {
 @Test fun emptyPlanIsNeverClaimedReady() {
  val status = EmergencyPlanRules.status(EmergencyPlan())
  assertEquals(0, status.recordedFields)
  assertEquals(4, status.totalFields)
  assertFalse(status.ready)
  assertEquals("No emergency plan yet", status.headline)
  assertEquals(listOf("Meeting place", "Out-of-area contact", "Local emergency contact", "Medical or access needs"), status.missing)
  assertEquals("No plan yet · add contacts and a meeting place.", EmergencyPlanRules.summary(EmergencyPlan()))
 }

 @Test fun partialPlanListsMissingFieldsHonestly() {
  val status = EmergencyPlanRules.status(EmergencyPlan(
   meetingPlace = "Community hall",
   localContact = "Alex 0400 000 000"
  ))
  assertEquals(2, status.recordedFields)
  assertFalse(status.ready)
  assertEquals("Emergency plan started · 2 of 4 recorded", status.headline)
  assertEquals(listOf("Out-of-area contact", "Medical or access needs"), status.missing)
  assertEquals("Plan started · 1 of 4 fields recorded.", EmergencyPlanRules.summary(EmergencyPlan(meetingPlace = "Hall")))
 }

 @Test fun completePlanRequiresEveryCoreField() {
  val plan = EmergencyPlan(
   meetingPlace = "Community hall",
   outOfAreaContact = "Sam 0400 111 222",
   localContact = "Alex 0400 000 000",
   medicalNeeds = "No known needs",
   evacuationNotes = "Northern route"
  )
  val status = EmergencyPlanRules.status(plan)
  assertTrue(status.ready)
  assertEquals(4, status.recordedFields)
  assertEquals("Household emergency plan ready", status.headline)
  assertEquals("Plan saved · meeting place and contacts recorded.", EmergencyPlanRules.summary(plan))
 }

 @Test fun fieldCleaningCollapsesWhitespaceAndBoundsLength() {
  assertEquals("Community hall", EmergencyPlanRules.cleanField("  Community   hall \n"))
  assertEquals("abc", EmergencyPlanRules.cleanField("abcdef", 3))
  assertEquals("", EmergencyPlanRules.cleanField("   "))
 }

 @Test fun notesPreserveLinesButCollapseRunawayBlankLines() {
  assertEquals(
   "Route north\n\nAlternate: bridge",
   EmergencyPlanRules.cleanNotes("Route north  \r\n\n\n\nAlternate: bridge\n")
  )
  assertEquals(5, EmergencyPlanRules.cleanNotes("123456789", 5).length)
 }

 @Test fun planReadsFromAdditivePreferenceKeysOnly() {
  val values = mapOf(
   EmergencyPlanRules.KEY_MEETING_PLACE to " Hall ",
   EmergencyPlanRules.KEY_OUT_OF_AREA_CONTACT to "Sam  0400",
   EmergencyPlanRules.KEY_LOCAL_CONTACT to "",
   EmergencyPlanRules.KEY_MEDICAL_NEEDS to "Insulin",
   EmergencyPlanRules.KEY_EVACUATION_NOTES to "Line one\nLine two"
  )
  val plan = EmergencyPlanRules.fromPrefs({ values[it] }, 1234L)
  assertEquals("Hall", plan.meetingPlace)
  assertEquals("Sam 0400", plan.outOfAreaContact)
  assertEquals("", plan.localContact)
  assertEquals("Insulin", plan.medicalNeeds)
  assertEquals("Line one\nLine two", plan.evacuationNotes)
  assertEquals(1234L, plan.updatedAt)
  // Unknown keys are ignored, never invented into user values.
  val missing = EmergencyPlanRules.fromPrefs({ null })
  assertEquals(EmergencyPlan(), missing)
 }

 @Test fun sanitizedPlanAppliesAllBoundaries() {
  val clean = EmergencyPlanRules.sanitized(
   EmergencyPlan(meetingPlace = "  A   B  ", outOfAreaContact = "x".repeat(400), medicalNeeds = "\n  \n"),
   99L
  )
  assertEquals("A B", clean.meetingPlace)
  assertEquals(EmergencyPlanRules.MAX_FIELD_LENGTH, clean.outOfAreaContact.length)
  assertEquals("", clean.medicalNeeds)
  assertEquals(99L, clean.updatedAt)
 }
}
