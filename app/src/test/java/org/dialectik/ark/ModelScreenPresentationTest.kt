package org.dialectik.ark

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelScreenPresentationTest {
 private val shaA = "a".repeat(64)
 private val shaB = "b".repeat(64)
 private val model = InstalledSynthesisModel(File("model.litertlm"), "field-model.litertlm", 1_500_000_000L, shaA)

 private fun present(
  inspection: InstalledModelInspection,
  checkFailedSha: String? = null,
  sessionVerifiedSha: String? = null,
  busy: Boolean = false,
  operationStatus: String? = null,
  freeStorageBytes: Long? = 9_000_000_000L
 ) = ModelScreenPresenter.present(inspection, checkFailedSha, sessionVerifiedSha, busy, operationStatus, freeStorageBytes)

 private fun entry(title: String, bytes: Long, filename: String) = ModelCatalogEntry(
  title + "-id", title, "description", "repo/" + title, filename, bytes, shaB,
  "https://huggingface.co/repo/" + title + "/resolve/" + "b".repeat(40) + "/" + filename + "?download=true", false
 )

 @Test fun downloadStagesStayDistinctAndOnlyCompletionOffersVerification() {
  val queued = ModelScreenPresenter.download(ModelDownloadProgress("Download queued.", ModelDownloadState.QUEUED))
  assertEquals("Queued", queued.chipLabel)
  assertTrue(queued.showProgress.not())
  assertFalse(queued.showInstall)

  val running = ModelScreenPresenter.download(ModelDownloadProgress("Downloading 37%", ModelDownloadState.RUNNING))
  assertEquals("Downloading", running.chipLabel)
  assertTrue(running.showProgress)
  assertFalse(running.showInstall)

  val paused = ModelScreenPresenter.download(ModelDownloadProgress("Waiting for Wi-Fi.", ModelDownloadState.PAUSED))
  assertEquals("Paused", paused.chipLabel)
  assertFalse(paused.showProgress)
  assertFalse(paused.showInstall)

  val complete = ModelScreenPresenter.download(ModelDownloadProgress("Downloaded · ready to verify.", ModelDownloadState.COMPLETE))
  assertEquals("Downloaded · ready to verify", complete.chipLabel)
  assertEquals(ModelPresentationChipKind.NEUTRAL, complete.chipKind)
  assertTrue(complete.showInstall)

  val failed = ModelScreenPresenter.download(ModelDownloadProgress("Download failed · no space.", ModelDownloadState.FAILED))
  assertEquals("Download failed", failed.chipLabel)
  assertEquals(ModelPresentationChipKind.BLOCKED, failed.chipKind)
  assertFalse(failed.showInstall)

  val unavailable = ModelScreenPresenter.download(ModelDownloadProgress("Download record unavailable.", ModelDownloadState.UNAVAILABLE))
  assertEquals("Download state unavailable", unavailable.chipLabel)
  assertEquals(ModelPresentationChipKind.NEUTRAL, unavailable.chipKind)
 }

 @Test fun absentInvitesFindingAModelAndNeverClaimsIntegrity() {
  val p = present(InstalledModelInspection(InstalledModelState.ABSENT))
  assertEquals(ModelPrimaryAction.FIND_MODEL, p.primaryAction)
  assertEquals("Find a model", p.primaryLabel)
  assertEquals("No model installed", p.modelName)
  assertEquals(ModelPresentationChipKind.NEUTRAL, p.chipKind)
  assertTrue(p.integrityLabel.contains("not checked"))
  assertFalse(p.integrityLabel.contains("verified"))
  assertTrue(ModelSecondaryAction.TEST_COMPATIBILITY in p.secondaryActions)
  assertTrue(ModelSecondaryAction.IMPORT_MODEL in p.secondaryActions)
  assertFalse(ModelSecondaryAction.REMOVE_MODEL in p.secondaryActions)
  assertFalse(ModelSecondaryAction.CHECK_INTEGRITY in p.secondaryActions)
  assertFalse(ModelSecondaryAction.CHANGE_MODEL in p.secondaryActions)
 }

 @Test fun metadataOnlyRequiresIntegrityCheckBeforeAskArk() {
  val p = present(InstalledModelInspection(InstalledModelState.METADATA_ONLY, model, expectedSha256 = shaA))
  assertEquals(ModelPrimaryAction.CHECK_INTEGRITY, p.primaryAction)
  assertEquals("Check model integrity", p.primaryLabel)
  assertEquals("field-model.litertlm", p.modelName)
  assertEquals(1_500_000_000L, p.fileBytes)
  assertEquals(shaA.take(12), p.sha256Short)
  assertTrue(p.integrityLabel.contains("not yet checked"))
  assertTrue(p.integrityLabel.contains("checked before use"))
  assertFalse(p.stateLabel.contains("ready", ignoreCase = true))
  // Check is the primary here, so it is not duplicated in the actions sheet.
  assertFalse(ModelSecondaryAction.CHECK_INTEGRITY in p.secondaryActions)
  assertTrue(ModelSecondaryAction.CHANGE_MODEL in p.secondaryActions)
  assertTrue(ModelSecondaryAction.REMOVE_MODEL in p.secondaryActions)
 }

 @Test fun sessionVerifiedDigestAllowsAskArkWithoutPersistentRuntimeClaim() {
  val p = present(
   InstalledModelInspection(InstalledModelState.METADATA_ONLY, model, expectedSha256 = shaA),
   sessionVerifiedSha = shaA
  )
  assertEquals(ModelPrimaryAction.ASK_ARK, p.primaryAction)
  assertEquals("Ask ARK", p.primaryLabel)
  assertEquals(ModelPresentationChipKind.READY, p.chipKind)
  assertTrue(p.integrityLabel.contains("this session"))
  assertTrue(p.runtimeNote.contains("rechecked before use"))
  assertTrue(p.runtimeNote.contains("does not store a persistent runtime-ready"))
  assertTrue(ModelSecondaryAction.CHECK_INTEGRITY in p.secondaryActions)
 }

 @Test fun verifiedInspectionFromFullCheckAllowsAskArk() {
  val p = present(InstalledModelInspection(InstalledModelState.VERIFIED, model, expectedSha256 = shaA))
  assertEquals(ModelPrimaryAction.ASK_ARK, p.primaryAction)
  assertTrue(p.integrityLabel.contains("Full SHA-256 verified"))
 }

 @Test fun verificationForADifferentShaDoesNotUnlockAskArk() {
  val p = present(
   InstalledModelInspection(InstalledModelState.METADATA_ONLY, model, expectedSha256 = shaA),
   sessionVerifiedSha = shaB
  )
  assertEquals(ModelPrimaryAction.CHECK_INTEGRITY, p.primaryAction)
 }

 @Test fun busyStateShowsProgressNotReadyAndNoSecondaryActions() {
  val p = present(
   InstalledModelInspection(InstalledModelState.METADATA_ONLY, model, expectedSha256 = shaA),
   sessionVerifiedSha = shaA,
   busy = true,
   operationStatus = "Checking the stored model's full SHA-256…"
  )
  assertEquals(ModelPrimaryAction.NONE_BUSY, p.primaryAction)
  assertTrue(p.secondaryActions.isEmpty())
  assertNotEquals(ModelPresentationChipKind.READY, p.chipKind)
  assertEquals("Checking the stored model's full SHA-256…", p.operationStatus)
  // Identity remains visible behind the operation status.
  assertEquals("field-model.litertlm", p.modelName)
 }

 @Test fun operationFailureDoesNotMaskCurrentModelIdentity() {
  val p = present(
   InstalledModelInspection(InstalledModelState.METADATA_ONLY, model, expectedSha256 = shaA),
   operationStatus = "Import failed · your existing model was not replaced."
  )
  assertEquals("field-model.litertlm", p.modelName)
  assertEquals(shaA.take(12), p.sha256Short)
  assertTrue(p.operationStatus!!.contains("Import failed"))
  assertEquals(ModelPrimaryAction.CHECK_INTEGRITY, p.primaryAction)
 }

 @Test fun knownHashFailureNeedsRepairEvenWhenMetadataIsPresent() {
  val p = present(
   InstalledModelInspection(InstalledModelState.METADATA_ONLY, model, expectedSha256 = shaA),
   checkFailedSha = shaA
  )
  assertTrue(p.needsRepair)
  assertEquals(ModelPrimaryAction.REPAIR_OR_REPLACE, p.primaryAction)
  assertEquals(ModelPresentationChipKind.BLOCKED, p.chipKind)
  assertTrue(p.integrityLabel.contains("did not match"))
  assertEquals("field-model.litertlm", p.modelName)
  assertTrue(ModelSecondaryAction.REMOVE_MODEL in p.secondaryActions)
  assertTrue(ModelSecondaryAction.IMPORT_MODEL in p.secondaryActions)
 }

 @Test fun damagedModelNeedsRepairAndShowsExpectedDigestOnly() {
  val p = present(
   InstalledModelInspection(InstalledModelState.DAMAGED, null, "Stored model digest mismatch.", shaB)
  )
  assertEquals(ModelPrimaryAction.REPAIR_OR_REPLACE, p.primaryAction)
  assertEquals(ModelPresentationChipKind.BLOCKED, p.chipKind)
  assertEquals("Stored model needs repair", p.modelName)
  assertTrue(p.integrityLabel.contains("Stored model digest mismatch."))
  assertEquals(shaB.take(12), p.expectedSha256Short)
  assertEquals(null, p.fileBytes)
  assertTrue(ModelSecondaryAction.REMOVE_MODEL in p.secondaryActions)
  assertTrue(p.runtimeNote.contains("will not use"))
 }

 @Test fun unknownFreeStorageStaysUnknown() {
  val p = present(InstalledModelInspection(InstalledModelState.ABSENT), freeStorageBytes = null)
  assertEquals(null, p.freeStorageBytes)
 }

 @Test fun primaryAndSecondaryLabelsAreUniqueAndDescribed() {
  val verified = present(
   InstalledModelInspection(InstalledModelState.METADATA_ONLY, model, expectedSha256 = shaA),
   sessionVerifiedSha = shaA
  )
  val labels = listOf(verified.primaryLabel) + verified.secondaryActions.map { ModelScreenPresenter.labelFor(it) }
  assertEquals(labels.toSet().size, labels.size)
  val descriptions = verified.secondaryActions.map { ModelScreenPresenter.contentDescriptionFor(it, verified.modelName) }
  assertEquals(descriptions.toSet().size, descriptions.size)
  assertTrue(descriptions.all { it.isNotBlank() })
  assertTrue(ModelScreenPresenter.primaryContentDescription(verified).contains("field-model.litertlm"))

  val unchecked = present(InstalledModelInspection(InstalledModelState.METADATA_ONLY, model, expectedSha256 = shaA))
  val uncheckedLabels = listOf(unchecked.primaryLabel) + unchecked.secondaryActions.map { ModelScreenPresenter.labelFor(it) }
  assertEquals(uncheckedLabels.toSet().size, uncheckedLabels.size)
 }

 @Test fun recommendationUsesOnlyPlannerOutputOverRealEntries() {
  val small = entry("Lightweight offline AI", 304_005_120L, "small.litertlm")
  val medium = entry("Balanced offline AI", 1_730_949_280L, "medium.litertlm")
  val device = DeviceProfile(12_000_000_000L, 6_000_000_000L, 20_000_000_000L, listOf("arm64-v8a"), 35)
  val plan = ModelCatalogPlanner.plan(listOf(medium, small), device, ModelPreference.SPEED)
  val recommendation = ModelScreenPresenter.recommendation(plan, fromCache = true)
  assertEquals("Lightweight offline AI", recommendation!!.title)
  assertEquals(304_005_120L, recommendation.bytes)
  assertTrue(recommendation.rationale.contains("speed"))
  assertTrue(recommendation.tradeoffNotes.isNotEmpty())
  assertTrue(recommendation.fromCache)

  assertNull(ModelScreenPresenter.recommendation(ModelCatalogPlanner.plan(listOf(small), device, null), false))
  assertNull(ModelScreenPresenter.recommendation(ModelCatalogPlanner.plan(emptyList(), device, ModelPreference.SPEED), false))
  assertNull(ModelScreenPresenter.recommendation(null, false))
 }

 @Test fun importPreflightDisclosesLocalDigestAndMissingPublisherSha() {
  val supported = ModelScreenPresenter.importPreflight("field-model.litertlm", 42L)
  assertTrue(supported.supportedFormat)
  assertTrue(supported.canImport)
  assertEquals("field-model.litertlm", supported.filename)
  assertEquals(42L, supported.reportedBytes)
  assertTrue(supported.publisherShaLabel.contains("not provided"))
  assertTrue(supported.formatLabel.contains("Supported"))
  assertTrue(supported.explanation.contains("self-calculated digest"))
  assertTrue(supported.explanation.contains("not publisher verification"))
  assertTrue(supported.explanation.contains("atomically activates"))

  val unsupported = ModelScreenPresenter.importPreflight("archive.zip", 42L)
  assertFalse(unsupported.supportedFormat)
  assertFalse(unsupported.canImport)
  assertTrue(unsupported.formatLabel.contains("Not supported"))

   val unknown = ModelScreenPresenter.importPreflight(null, null)
   assertEquals("Unknown filename", unknown.filename)
   assertFalse(unknown.filenameKnown)
   assertFalse(unknown.canImport)
   assertTrue(unknown.formatLabel.contains("could not be confirmed"))

  val trusted = ModelScreenPresenter.importPreflight("field-model.litertlm", 1L, hasTrustedPublisherSha = true)
  assertTrue(trusted.publisherShaLabel.contains("provided"))
  assertFalse(trusted.publisherShaLabel.contains("not provided"))
 }

 @Test fun compatibilitySectionsAreOrderedAndKeepUnknownsUnknown() {
  val unknown = DeviceProfile(null, null, null, listOf("arm64-v8a"), 35)
  val sections = ModelScreenPresenter.compatibilitySections(unknown, null, hasEntries = false) { it.toString() }
  assertEquals(
   listOf("Device", "Memory", "Storage", "Android / runtime", "Requirements", "Result", "Recommendation rationale"),
   sections.map { it.title }
  )
  val byTitle = sections.associateBy { it.title }
  assertTrue(byTitle.getValue("Device").body.contains("arm64-v8a"))
  assertTrue(byTitle.getValue("Memory").body.contains("not measured"))
  assertTrue(byTitle.getValue("Storage").body.contains("unknown"))
  assertTrue(byTitle.getValue("Android / runtime").body.contains("not inferred from model file size"))
  assertTrue(byTitle.getValue("Requirements").body.contains("500 MB"))
  assertTrue(byTitle.getValue("Result").body.contains("No model list is loaded yet"))
  assertTrue(byTitle.getValue("Recommendation rationale").body.contains("No recommendation"))
 }

 @Test fun compatibilitySectionsUsePlannerResultWhenEntriesExist() {
  val small = entry("Lightweight offline AI", 304_005_120L, "small.litertlm")
  val device = DeviceProfile(12_000_000_000L, 6_000_000_000L, 20_000_000_000L, listOf("arm64-v8a"), 35)
  val plan = ModelCatalogPlanner.plan(listOf(small), device, ModelPreference.SPEED)
  val sections = ModelScreenPresenter.compatibilitySections(device, plan, hasEntries = true) { it.toString() }
  val byTitle = sections.associateBy { it.title }
  assertEquals(plan.explanation, byTitle.getValue("Result").body)
  assertTrue(byTitle.getValue("Recommendation rationale").body.contains("Lightweight offline AI is suggested"))
  assertTrue(byTitle.getValue("Storage").body.contains("20000000000"))
 }
}
