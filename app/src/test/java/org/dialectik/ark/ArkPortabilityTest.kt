package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class ArkPortabilityTest {

 private val sampleProfile = UserProfile(
  region = "Australia · New South Wales",
  householdContext = "Two adults and one child",
  environmentContext = "Creek near back fence",
  updatedAt = 1_700_000_000_000L,
  domainPriorities = listOf(ReadinessArea.WATER, ReadinessArea.HEALTH)
 )

 private val samplePlan = EmergencyPlan(
  meetingPlace = "Community Hall, 42 Main St",
  outOfAreaContact = "Aunt Pat 0400-111-222",
  localContact = "Sam Neighbour 0400-333-444",
  medicalNeeds = "Asthma inhaler",
  evacuationNotes = "Take northern ridge road\nAvoid low bridge",
  updatedAt = 1_700_000_001_000L
 )

 private val sampleSituation = SituationRecord(
  event = "Storm warning",
  observation = "Power flickered twice",
  uncertainty = "Road flood depth unknown",
  region = "Australia · New South Wales",
  recordedAt = 1_700_000_002_000L
 )

 private val sampleSupplies = listOf(
  SupplyItem("Water", 20.0, "L", SupplyCategory.WATER, "2027-06-01", "Garage shelf"),
  SupplyItem("Torch", 2.0, "items", SupplyCategory.POWER, "", "Hall cupboard")
 )

 private val sampleSourceBinding = ActionSourceBinding(
  packageId = "kiwix:water_en_2026-01",
  revision = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
  documentId = "A/Water_purification",
  articleTitle = "Water purification",
  span = "cluster:1:blob:0"
 )

 private val sampleActions = listOf(
  PreparednessActionRules.markCompleted(
   listOf(
    PreparednessActionRules.createConfirmed(
     id = "act-water",
     title = "Boil drinking water",
     notes = "Private note: use camping stove in shed",
     domain = PreparednessDomain.WATER,
     source = sampleSourceBinding,
     confirmedAt = 1_700_000_003_000L
    )!!
   ),
   "act-water",
   1_700_000_004_000L
  ).single()
 )

 private val sampleSavedSources = listOf(
  SavedSource("Water purification", "kiwix:water_en_2026-01", "Boil water for one minute.\nLet cool.", 1_700_000_005_000L)
 )

 @Test
 fun shareableTemplateExcludesAllPrivateHouseholdDataByDefault() {
  val exported = ArkPortability.export(
   scope = PortabilityScope.SHAREABLE_TEMPLATE,
   exportedAt = 1_700_000_010_000L,
   appVersionName = "0.4.2-phase1d",
   profile = sampleProfile,
   readinessProfileId = "power_outage",
   householdSize = 3,
   emergencyPlan = samplePlan,
   situationRecord = sampleSituation,
   supplies = sampleSupplies,
   confirmedActions = sampleActions,
   savedSources = sampleSavedSources,
   allowedRegions = KnowledgeCatalog.regions.toSet()
  )

  // No private household strings may appear anywhere in a shareable template.
  for (secret in listOf(
   "Community Hall", "Aunt Pat", "Sam Neighbour", "Asthma inhaler", "northern ridge",
   "Storm warning", "Power flickered", "Two adults", "Creek near",
   "Garage shelf", "Hall cupboard", "Private note: use camping stove"
  )) {
   assertFalse("Leaked private data: $secret", exported.contains(secret))
  }

  val preview = ArkPortability.preview(exported, KnowledgeCatalog.regions.toSet())
  assertTrue(preview is PortabilityPreviewResult.Valid)
  val valid = preview as PortabilityPreviewResult.Valid
  assertEquals(PortabilityScope.SHAREABLE_TEMPLATE, valid.bundle.scope)
  assertFalse(valid.summary.containsPrivateHouseholdData)
  assertEquals("Australia · New South Wales", valid.bundle.profile.region)
  assertEquals("", valid.bundle.profile.householdContext)
  assertEquals("", valid.bundle.profile.environmentContext)
  assertEquals(listOf(ReadinessArea.WATER, ReadinessArea.HEALTH), valid.bundle.profile.domainPriorities)
  assertEquals("power_outage", valid.bundle.readinessProfileId)
  assertEquals(3, valid.bundle.householdSize)
  assertNull(valid.bundle.emergencyPlan)
  assertNull(valid.bundle.situationRecord)
  assertTrue(valid.bundle.supplies.isEmpty())
  assertTrue(valid.bundle.savedSources.isEmpty())
  assertEquals(1, valid.bundle.confirmedActions.size)
  assertEquals("Boil drinking water", valid.bundle.confirmedActions.single().title)
  assertEquals("", valid.bundle.confirmedActions.single().notes)
  assertEquals(PreparednessActionStatus.CONFIRMED, valid.bundle.confirmedActions.single().status)
  assertNull(valid.bundle.confirmedActions.single().completedAt)
  assertEquals(sampleSourceBinding, valid.bundle.confirmedActions.single().source)
  assertTrue(valid.summary.displayText().contains("Excluded (safe to share)"))
  assertTrue(valid.summary.displayText().contains("RULESET approvals are never restored"))
 }

 @Test
 fun fullMigrationBackupRoundTripsAllUserContinuityStateLosslessly() {
  val exported = ArkPortability.export(
   scope = PortabilityScope.FULL_MIGRATION_BACKUP,
   exportedAt = 1_700_000_020_000L,
   appVersionName = "0.4.2-phase1d",
   profile = sampleProfile,
   readinessProfileId = "power_outage",
   householdSize = 3,
   emergencyPlan = samplePlan,
   situationRecord = sampleSituation,
   supplies = sampleSupplies,
   confirmedActions = sampleActions,
   savedSources = sampleSavedSources,
   allowedRegions = KnowledgeCatalog.regions.toSet()
  )

  val preview = ArkPortability.preview(exported, KnowledgeCatalog.regions.toSet())
  assertTrue(preview is PortabilityPreviewResult.Valid)
  val valid = preview as PortabilityPreviewResult.Valid
  assertEquals(PortabilityScope.FULL_MIGRATION_BACKUP, valid.bundle.scope)
  assertTrue(valid.summary.containsPrivateHouseholdData)
  assertEquals(sampleProfile, valid.bundle.profile)
  assertEquals(samplePlan, valid.bundle.emergencyPlan)
  assertEquals(sampleSituation, valid.bundle.situationRecord)
  assertEquals(sampleSupplies, valid.bundle.supplies)
  assertEquals(sampleActions, valid.bundle.confirmedActions)
  assertEquals(sampleSavedSources, valid.bundle.savedSources)
  assertEquals(5, valid.summary.emergencyPlanFieldCount)
  assertTrue(valid.summary.hasSituationRecord)
  assertTrue(valid.summary.hasProfileContext)
  assertEquals(2, valid.summary.supplyCount)
  assertEquals(1, valid.summary.confirmedActionCount)
  assertEquals(1, valid.summary.savedSourceCount)
  assertTrue(valid.summary.displayText().contains("Included (do not share publicly)"))
 }

 @Test
 fun tamperedPayloadOrInvalidEnvelopeIsRejected() {
  val exported = ArkPortability.export(
   scope = PortabilityScope.FULL_MIGRATION_BACKUP,
   exportedAt = 1_700_000_020_000L,
   appVersionName = "0.4.2-phase1d",
   profile = sampleProfile,
   readinessProfileId = "general",
   householdSize = 4,
   emergencyPlan = samplePlan,
   situationRecord = sampleSituation,
   supplies = sampleSupplies,
   confirmedActions = sampleActions,
   savedSources = sampleSavedSources,
   allowedRegions = KnowledgeCatalog.regions.toSet()
  )

  val tampered = exported.replace("Community Hall", "Community Mall")
  val tamperedResult = ArkPortability.preview(tampered)
  assertTrue(tamperedResult is PortabilityPreviewResult.Rejected)
  assertTrue((tamperedResult as PortabilityPreviewResult.Rejected).reason.contains("SHA-256 mismatch"))

  assertTrue(ArkPortability.preview(null) is PortabilityPreviewResult.Rejected)
  assertTrue(ArkPortability.preview("") is PortabilityPreviewResult.Rejected)
  assertTrue(ArkPortability.preview("ark-portability-v99\nsha256=${"0".repeat(64)}\nmeta\tSHAREABLE_TEMPLATE\t1\t1.0\n") is PortabilityPreviewResult.Rejected)
 }

 @Test
 fun craftedShareableTemplateWithSmuggledPrivateLinesStillDropsPrivateData() {
  val payload = listOf(
   "meta\tSHAREABLE_TEMPLATE\t100\t0.4.2-phase1d",
   "profile\tAustralia\tSecret family\tSecret house\t100\tWATER",
   "readiness\tgeneral\t2",
   "plan\tSecret hall\tSecret contact\t\t\t\t100",
   "supply\tWater\t10.0\tL\twater\t\tSecret shed"
  ).joinToString("\n") + "\n"
  val digest = MessageDigest.getInstance("SHA-256")
   .digest(payload.toByteArray(Charsets.UTF_8))
   .joinToString("") { "%02x".format(it) }
  val crafted = "${ArkPortability.FORMAT_HEADER}\nsha256=$digest\n$payload"

  val result = ArkPortability.preview(crafted, KnowledgeCatalog.regions.toSet())
  assertTrue(result is PortabilityPreviewResult.Valid)
  val valid = result as PortabilityPreviewResult.Valid
  assertNull(valid.bundle.emergencyPlan)
  assertNull(valid.bundle.situationRecord)
  assertTrue(valid.bundle.supplies.isEmpty())
  assertEquals("", valid.bundle.profile.householdContext)
  assertEquals("", valid.bundle.profile.environmentContext)
 }

 @Test
 fun mergeTemplateActionsPreservesExistingUserActionsWithoutDuplicates() {
  val existing = sampleActions
  val duplicate = PreparednessActionRules.createConfirmed("act-water", "Template overwrite attempt", domain = PreparednessDomain.WATER)!!
  val fresh = PreparednessActionRules.createConfirmed("act-radio", "Test battery radio", domain = PreparednessDomain.COMMUNICATIONS)!!

  val merged = ArkPortability.mergeTemplateActions(existing, listOf(duplicate, fresh))
  assertEquals(2, merged.size)
  assertEquals("Private note: use camping stove in shed", merged[0].notes)
  assertEquals(PreparednessActionStatus.COMPLETED, merged[0].status)
  assertEquals("act-radio", merged[1].id)
 }
}
