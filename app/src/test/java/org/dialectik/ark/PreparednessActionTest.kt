package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreparednessActionTest {

 @Test
 fun createConfirmedRejectsBlankTitleOrIdAndStartsOpen() {
  assertNull(PreparednessActionRules.createConfirmed("id-1", "   "))
  assertNull(PreparednessActionRules.createConfirmed("   ", "Boil water"))

  val action = PreparednessActionRules.createConfirmed(
   id = "act-1",
   title = "  Store   extra   water  ",
   notes = "Line 1  \r\n\r\n\r\nLine 2  ",
   domain = PreparednessDomain.WATER,
   confirmedAt = 1_700_000_000_000L
  )
  assertNotNull(action)
  assertEquals("Store extra water", action!!.title)
  assertEquals("Line 1\n\nLine 2", action.notes)
  assertEquals(PreparednessActionStatus.CONFIRMED, action.status)
  assertNull(action.completedAt)
  assertNull(action.source)
 }

 @Test
 fun sourceFromExcerptPreservesExactSourceIdentityAndRejectsIncompleteBindings() {
  val excerpt = RetrievedExcerpt(
   articleTitle = "Water purification",
   source = SourceRef(
    packageId = "kiwix:water_en_2026-01",
    revision = "abc123def456",
    documentId = "A/Water_purification",
    spanId = "cluster:2:blob:1"
   ),
   text = "Boil water for one minute.",
   foundViaBodyIndex = true
  )
  val binding = PreparednessActionRules.sourceFromExcerpt(excerpt)
  assertNotNull(binding)
  assertEquals("kiwix:water_en_2026-01", binding!!.packageId)
  assertEquals("abc123def456", binding.revision)
  assertEquals("A/Water_purification", binding.documentId)
  assertEquals("Water purification", binding.articleTitle)
  assertEquals("cluster:2:blob:1", binding.span)

  // Missing revision or documentId must not fabricate a partial source binding.
  assertNull(PreparednessActionRules.cleanSource(binding.copy(revision = "   ")))
  assertNull(PreparednessActionRules.cleanSource(binding.copy(documentId = "")))
  assertNull(PreparednessActionRules.cleanSource(binding.copy(packageId = "")))
 }

 @Test
 fun lifecycleTransitionsUpdateOnlyTargetActionAndNeverInferCompletion() {
  val a1 = PreparednessActionRules.createConfirmed("1", "Check torch batteries", domain = PreparednessDomain.POWER, confirmedAt = 100L)!!
  val a2 = PreparednessActionRules.createConfirmed("2", "Pack first aid kit", domain = PreparednessDomain.MEDICAL, confirmedAt = 200L)!!

  var list = PreparednessActionRules.add(emptyList(), a1)
  list = PreparednessActionRules.add(list, a2)
  assertEquals(listOf("2", "1"), list.map { it.id })

  list = PreparednessActionRules.markCompleted(list, "1", 500L)
  assertEquals(PreparednessActionStatus.CONFIRMED, list.first { it.id == "2" }.status)
  assertEquals(PreparednessActionStatus.COMPLETED, list.first { it.id == "1" }.status)
  assertEquals(500L, list.first { it.id == "1" }.completedAt)

  list = PreparednessActionRules.markConfirmed(list, "1")
  assertEquals(PreparednessActionStatus.CONFIRMED, list.first { it.id == "1" }.status)
  assertNull(list.first { it.id == "1" }.completedAt)

  list = PreparednessActionRules.remove(list, "2")
  assertEquals(listOf("1"), list.map { it.id })
 }

 @Test
 fun encodeDecodeRoundTripPreservesSpecialCharactersSourceIdentityAndState() {
  val source = ActionSourceBinding(
   packageId = "kiwix:medical\tpack",
   revision = "deadbeef0123456789",
   documentId = "A/First\\Aid",
   articleTitle = "First Aid: Bandages",
   span = "cluster:0:blob:3"
  )
  val open = PreparednessActionRules.createConfirmed(
   id = "id-open",
   title = "Review: First Aid",
   notes = "Check gauze\nand\ttape \\ strips",
   domain = PreparednessDomain.MEDICAL,
   source = source,
   confirmedAt = 1_700_000_001_000L
  )!!
  val completed = PreparednessActionRules.markCompleted(
   listOf(
    PreparednessActionRules.createConfirmed(
     id = "id-done",
     title = "Store 20L water",
     notes = "Garage shelf",
     domain = PreparednessDomain.WATER,
     source = null,
     confirmedAt = 1_700_000_000_000L
    )!!
   ),
   "id-done",
   1_700_000_005_000L
  ).single()

  val encoded = PreparednessActionRules.encode(listOf(open, completed))
  val decoded = PreparednessActionRules.decode(encoded)

  assertEquals(2, decoded.size)
  assertEquals(open, decoded[0])
  assertEquals(completed, decoded[1])
 }

 @Test
 fun decodeToleratesMissingCorruptOrUnknownHeaderWithoutFabricatingState() {
  assertEquals(emptyList<PreparednessAction>(), PreparednessActionRules.decode(null))
  assertEquals(emptyList<PreparednessAction>(), PreparednessActionRules.decode(""))
  assertEquals(emptyList<PreparednessAction>(), PreparednessActionRules.decode("wrong-header\na\tb"))

  val valid = PreparednessActionRules.createConfirmed("ok", "Test radio", domain = PreparednessDomain.COMMUNICATIONS, confirmedAt = 10L)!!
  val validLine = PreparednessActionRules.encode(listOf(valid)).lines()[1]
  val mixed = listOf(
   "ark-confirmed-actions-v1",
   "too\tfew\tfields",
   "bad-domain\tTitle\t\tUNKNOWN_DOMAIN\tCONFIRMED\t1\t\t0\t\t\t\t\t",
   validLine,
   validLine // duplicate id must be dropped
  ).joinToString("\n")

  val decoded = PreparednessActionRules.decode(mixed)
  assertEquals(listOf(valid), decoded)
 }

 @Test
 fun summaryAndDomainPreparednessStayHonestWithoutImplyingSuppliesOrPlanReadiness() {
  val emptySummary = PreparednessActionRules.summarize(emptyList())
  assertEquals("No confirmed actions yet", emptySummary.headline)
  assertEquals(0, emptySummary.total)

  val waterAction = PreparednessActionRules.createConfirmed("w1", "Fill water jerrycans", domain = PreparednessDomain.WATER, confirmedAt = 1L)!!
  val safetyAction = PreparednessActionRules.createConfirmed("s1", "Confirm meeting place", domain = PreparednessDomain.SAFETY, confirmedAt = 2L)!!
  val actions = PreparednessActionRules.markCompleted(listOf(waterAction, safetyAction), "w1", 3L)

  val summary = PreparednessActionRules.summarize(actions)
  assertEquals(2, summary.total)
  assertEquals(1, summary.openCount)
  assertEquals(1, summary.completedCount)
  assertEquals("1 open · 1 completed", summary.headline)

  val states = preparednessStates(
   supplies = emptyList(),
   installedPackNames = emptyList(),
   emergencyPlan = EmergencyPlan(),
   actions = actions
  )
  val waterState = states.first { it.domain == PreparednessDomain.WATER }
  assertEquals(0, waterState.recordedSupplies)
  assertEquals(0, waterState.openActions)
  assertEquals(1, waterState.completedActions)
  assertTrue(waterState.label.contains("1 completed action"))
  assertFalse(waterState.label.contains("Supplies recorded"))

  val safetyState = states.first { it.domain == PreparednessDomain.SAFETY }
  assertFalse(safetyState.planReady)
  assertEquals(1, safetyState.openActions)
  assertTrue(safetyState.label.contains("No emergency plan yet"))
  assertTrue(safetyState.label.contains("1 open action"))
 }

 @Test
 fun suggestedDomainForMapsKnownKeywordsAndFallsBackToSafety() {
  assertEquals(PreparednessDomain.WATER, PreparednessActionRules.suggestedDomainFor("Water purification", "wiki"))
  assertEquals(PreparednessDomain.MEDICAL, PreparednessActionRules.suggestedDomainFor("First aid basics", "wiki"))
  assertEquals(PreparednessDomain.SAFETY, PreparednessActionRules.suggestedDomainFor("General reference", "wiki"))
 }
}
