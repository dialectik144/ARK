package org.dialectik.ark

enum class ModelPrimaryAction { FIND_MODEL, REPAIR_OR_REPLACE, CHECK_INTEGRITY, ASK_ARK, NONE_BUSY }

enum class ModelSecondaryAction { CHANGE_MODEL, CHECK_INTEGRITY, TEST_COMPATIBILITY, IMPORT_MODEL, REMOVE_MODEL, MODEL_DETAILS }

enum class ModelPresentationChipKind { READY, WORKING, BLOCKED, NEUTRAL }

data class ModelScreenPresentation(
 val modelName: String,
 val stateLabel: String,
 val integrityLabel: String,
 val chipLabel: String,
 val chipKind: ModelPresentationChipKind,
 val primaryAction: ModelPrimaryAction,
 val primaryLabel: String,
 val secondaryActions: List<ModelSecondaryAction>,
 val operationStatus: String?,
 val fileBytes: Long?,
 val sha256Short: String?,
 val expectedSha256Short: String?,
 val needsRepair: Boolean,
 val hasModel: Boolean,
 val freeStorageBytes: Long?,
 val runtimeNote: String
)

data class ModelRecommendationPresentation(
 val title: String,
 val bytes: Long,
 val rationale: String,
 val tradeoffNotes: List<String>,
 val fromCache: Boolean
)

data class ModelImportPreflightPresentation(
 val filename: String,
 val reportedBytes: Long?,
 val supportedFormat: Boolean,
 val filenameKnown: Boolean,
 val formatLabel: String,
 val publisherShaLabel: String,
 val explanation: String,
 val canImport: Boolean
)

data class ModelCompatibilitySection(val title: String, val body: String)

data class ModelDownloadPresentation(
 val chipLabel: String,
 val chipKind: ModelPresentationChipKind,
 val showProgress: Boolean,
 val showInstall: Boolean
)

/**
 * Pure presentation for the Offline Intelligence hub. State is derived only from
 * a [ModelStore.inspect] result, any SHA-specific known hash failure, a
 * session-scoped digest verification, and the current busy/operation state.
 * Runtime readiness is never persisted here: an installed model is described
 * as rechecked before use, and metadata alone never implies ready.
 */
object ModelScreenPresenter {

 fun download(progress: ModelDownloadProgress): ModelDownloadPresentation = when (progress.state) {
  ModelDownloadState.QUEUED -> ModelDownloadPresentation("Queued", ModelPresentationChipKind.WORKING, false, false)
  ModelDownloadState.RUNNING -> ModelDownloadPresentation("Downloading", ModelPresentationChipKind.WORKING, true, false)
  ModelDownloadState.PAUSED -> ModelDownloadPresentation("Paused", ModelPresentationChipKind.NEUTRAL, false, false)
  ModelDownloadState.COMPLETE -> ModelDownloadPresentation("Downloaded · ready to verify", ModelPresentationChipKind.NEUTRAL, false, true)
  ModelDownloadState.FAILED -> ModelDownloadPresentation("Download failed", ModelPresentationChipKind.BLOCKED, false, false)
  ModelDownloadState.UNAVAILABLE -> ModelDownloadPresentation("Download state unavailable", ModelPresentationChipKind.NEUTRAL, false, false)
 }

 fun present(
  inspection: InstalledModelInspection,
  checkFailedSha: String?,
  sessionVerifiedSha: String?,
  busy: Boolean,
  operationStatus: String?,
  freeStorageBytes: Long?
 ): ModelScreenPresentation {
  val model = inspection.model
  val knownHashFailure = inspection.state == InstalledModelState.METADATA_ONLY &&
   model != null && model.sha256 == checkFailedSha
  val needsRepair = inspection.state == InstalledModelState.DAMAGED || knownHashFailure
  val digestVerified = !needsRepair && model != null &&
   (inspection.state == InstalledModelState.VERIFIED || model.sha256 == sessionVerifiedSha)

  val modelName: String
  val stateLabel: String
  val integrityLabel: String
  val chipLabel: String
  val chipKind: ModelPresentationChipKind
  val basePrimary: ModelPrimaryAction
  val basePrimaryLabel: String
  val baseSecondary: List<ModelSecondaryAction>
  val runtimeNote: String

  when {
   inspection.state == InstalledModelState.ABSENT -> {
    modelName = "No model installed"
    stateLabel = "Not downloaded yet"
    integrityLabel = "Integrity not checked · no model file is stored"
    chipLabel = "Not installed"
    chipKind = ModelPresentationChipKind.NEUTRAL
    basePrimary = ModelPrimaryAction.FIND_MODEL
    basePrimaryLabel = "Find a model"
    baseSecondary = listOf(
     ModelSecondaryAction.MODEL_DETAILS,
     ModelSecondaryAction.TEST_COMPATIBILITY,
     ModelSecondaryAction.IMPORT_MODEL
    )
    runtimeNote = "A downloaded model is checked against the exact publisher size and SHA-256, then runtime-checked before installation."
   }
   needsRepair -> {
    modelName = model?.originalName ?: "Stored model needs repair"
    stateLabel = "Needs repair"
    integrityLabel = if (knownHashFailure)
     "Integrity check failed · the full SHA-256 did not match the stored digest"
    else
     "Integrity check failed · " + (inspection.reason ?: "stored model digest mismatch")
    chipLabel = "Needs repair"
    chipKind = ModelPresentationChipKind.BLOCKED
    basePrimary = ModelPrimaryAction.REPAIR_OR_REPLACE
    basePrimaryLabel = "Repair or replace offline AI"
    baseSecondary = listOf(
     ModelSecondaryAction.MODEL_DETAILS,
     ModelSecondaryAction.CHECK_INTEGRITY,
     ModelSecondaryAction.TEST_COMPATIBILITY,
     ModelSecondaryAction.IMPORT_MODEL,
     ModelSecondaryAction.REMOVE_MODEL
    )
    runtimeNote = "ARK will not use this model until a replacement passes the full SHA-256 check and local runtime validation."
   }
   digestVerified -> {
    modelName = model.originalName
    stateLabel = if (inspection.state == InstalledModelState.VERIFIED) "Installed and verified" else "Installed · digest verified this session"
    integrityLabel = if (inspection.state == InstalledModelState.VERIFIED)
     "Full SHA-256 verified · matches the stored digest"
    else
     "Digest verified this session · the full SHA-256 matched the stored digest"
    chipLabel = "Installed · digest verified"
    chipKind = ModelPresentationChipKind.READY
    basePrimary = ModelPrimaryAction.ASK_ARK
    basePrimaryLabel = "Ask ARK"
    baseSecondary = listOf(
     ModelSecondaryAction.MODEL_DETAILS,
     ModelSecondaryAction.CHANGE_MODEL,
     ModelSecondaryAction.CHECK_INTEGRITY,
     ModelSecondaryAction.TEST_COMPATIBILITY,
     ModelSecondaryAction.IMPORT_MODEL,
     ModelSecondaryAction.REMOVE_MODEL
    )
    runtimeNote = "The local runtime is rechecked before use; ARK does not store a persistent runtime-ready claim."
   }
   else -> {
    // METADATA_ONLY without a completed full-digest check in this session.
    modelName = model!!.originalName
    stateLabel = "Installed · check needed"
    integrityLabel = "Installed · full SHA-256 not yet checked · checked before use"
    chipLabel = "Installed · check needed"
    chipKind = ModelPresentationChipKind.WORKING
    basePrimary = ModelPrimaryAction.CHECK_INTEGRITY
    basePrimaryLabel = "Check model integrity"
    baseSecondary = listOf(
     ModelSecondaryAction.MODEL_DETAILS,
     ModelSecondaryAction.CHANGE_MODEL,
     ModelSecondaryAction.TEST_COMPATIBILITY,
     ModelSecondaryAction.IMPORT_MODEL,
     ModelSecondaryAction.REMOVE_MODEL
    )
    runtimeNote = "The full SHA-256 and local runtime are checked before use; ARK does not store a persistent runtime-ready claim."
   }
  }

  val effectiveOperation = operationStatus?.takeIf { it.isNotBlank() }
   ?: if (busy) "Working…" else null
  val effectiveChipKind = when {
   !busy -> chipKind
   chipKind == ModelPresentationChipKind.BLOCKED -> ModelPresentationChipKind.BLOCKED
   else -> ModelPresentationChipKind.WORKING
  }

  return ModelScreenPresentation(
   modelName = modelName,
   stateLabel = stateLabel,
   integrityLabel = integrityLabel,
   chipLabel = chipLabel,
   chipKind = effectiveChipKind,
   primaryAction = if (busy) ModelPrimaryAction.NONE_BUSY else basePrimary,
   primaryLabel = if (busy) (effectiveOperation ?: "Working…") else basePrimaryLabel,
   secondaryActions = if (busy) emptyList() else baseSecondary,
   operationStatus = effectiveOperation,
   fileBytes = model?.bytes,
   sha256Short = model?.sha256?.take(12),
   expectedSha256Short = (inspection.expectedSha256 ?: model?.sha256)?.take(12),
   needsRepair = needsRepair,
   hasModel = model != null,
   freeStorageBytes = freeStorageBytes,
   runtimeNote = runtimeNote
  )
 }

 fun labelFor(action: ModelSecondaryAction): String = when (action) {
  ModelSecondaryAction.CHANGE_MODEL -> "Change model"
  ModelSecondaryAction.CHECK_INTEGRITY -> "Check model integrity"
  ModelSecondaryAction.TEST_COMPATIBILITY -> "Test compatibility"
  ModelSecondaryAction.IMPORT_MODEL -> "Import model file"
  ModelSecondaryAction.REMOVE_MODEL -> "Remove offline AI"
  ModelSecondaryAction.MODEL_DETAILS -> "Model details"
 }

 fun contentDescriptionFor(action: ModelSecondaryAction, modelName: String?) : String {
  val subject = modelName?.takeIf { it.isNotBlank() } ?: "the offline AI model"
  return when (action) {
   ModelSecondaryAction.CHANGE_MODEL -> "Change model, currently $subject"
   ModelSecondaryAction.CHECK_INTEGRITY -> "Check the full SHA-256 integrity of $subject"
   ModelSecondaryAction.TEST_COMPATIBILITY -> "Test compatibility of downloaded models with this device"
   ModelSecondaryAction.IMPORT_MODEL -> "Import a model file from this device"
   ModelSecondaryAction.REMOVE_MODEL -> "Remove offline AI model $subject from this device"
   ModelSecondaryAction.MODEL_DETAILS -> "View model details for $subject"
  }
 }

 fun primaryContentDescription(presentation: ModelScreenPresentation): String = when (presentation.primaryAction) {
  ModelPrimaryAction.FIND_MODEL -> "Find a model to download for offline use"
  ModelPrimaryAction.REPAIR_OR_REPLACE -> "Repair or replace offline AI, currently ${presentation.modelName}"
  ModelPrimaryAction.CHECK_INTEGRITY -> "Check the full SHA-256 integrity of ${presentation.modelName}"
  ModelPrimaryAction.ASK_ARK -> "Ask ARK using ${presentation.modelName}"
  ModelPrimaryAction.NONE_BUSY -> presentation.primaryLabel
 }

 /** A recommendation exists only when the planner over live/cache entries produced one. */
 fun recommendation(plan: ModelCatalogPlan?, fromCache: Boolean): ModelRecommendationPresentation? {
  val recommended = plan?.recommended ?: return null
  val option = plan.options.firstOrNull { it.entry == recommended && it.recommended } ?: return null
  return ModelRecommendationPresentation(
   title = recommended.title,
   bytes = recommended.bytes,
   rationale = plan.explanation,
   tradeoffNotes = option.notes,
   fromCache = fromCache
  )
 }

 fun importPreflight(
  filename: String?,
  reportedBytes: Long?,
  hasTrustedPublisherSha: Boolean = false
 ): ModelImportPreflightPresentation {
  val knownName = filename?.trim()?.takeIf { it.isNotEmpty() }
  val supported = knownName?.endsWith(".litertlm", ignoreCase = true) == true
  val formatLabel = when {
   knownName == null -> "Filename unavailable · format support could not be confirmed from the filename; the local runtime check decides before activation"
   supported -> "Supported · .litertlm model bundle"
   else -> "Not supported · a .litertlm model bundle is required"
  }
  return ModelImportPreflightPresentation(
   filename = knownName ?: "Unknown filename",
   reportedBytes = reportedBytes,
   supportedFormat = supported,
   filenameKnown = knownName != null,
   formatLabel = formatLabel,
   publisherShaLabel = if (hasTrustedPublisherSha)
    "Trusted publisher SHA-256: provided"
   else
    "Trusted publisher SHA-256: not provided for this local file",
   explanation = "ARK calculates a full local SHA-256 digest and validates the local runtime, and only then atomically activates the model. " +
    "That self-calculated digest records the stored file's integrity; it is not publisher verification.",
    canImport = supported
  )
 }

 fun compatibilitySections(
  device: DeviceProfile,
  plan: ModelCatalogPlan?,
  hasEntries: Boolean,
  formatBytes: (Long) -> String
 ): List<ModelCompatibilitySection> {
  val planExplanation = plan?.explanation
  val recommendedTitle = plan?.recommended?.title
  val memoryBody = buildString {
   val available = device.availableMemoryBytes
   val total = device.totalMemoryBytes
   if (available == null) append("Available memory was not measured; memory fit remains unverified until installation. ")
   else append("Available memory: ").append(formatBytes(available)).append(". ")
   if (total != null) append("Total memory: ").append(formatBytes(total)).append(".")
  }.trim()
  val storageBody = device.availableStorageBytes?.let { "Free app storage: " + formatBytes(it) + "." }
   ?: "Free app storage is unknown · it was not measured on this device."
  val resultBody = when {
   !hasEntries || plan == null ->
    "No model list is loaded yet. Check available models from the model panel to compare real publisher files for this device."
   else -> planExplanation ?: "No planner result is available."
  }
  val rationaleBody = when {
   recommendedTitle != null -> recommendedTitle + " is suggested. " + (planExplanation ?: "")
   hasEntries -> "No model is recommended yet. " + (planExplanation ?: "Choose a priority to rank the compatible listed models.")
   else -> "No recommendation can be made until real publisher model entries are loaded."
  }
  return listOf(
   ModelCompatibilitySection(
    "Device",
    "Supported processors: " + device.supportedAbis.joinToString(", ").ifBlank { "not reported" } +
     " · Android API " + device.apiLevel + "."
   ),
   ModelCompatibilitySection("Memory", memoryBody),
   ModelCompatibilitySection("Storage", storageBody),
   ModelCompatibilitySection(
    "Android / runtime",
    "Android " + device.apiLevel + " · runtime support is tested by initializing the local runtime during installation and before use. " +
     "It is not inferred from model file size."
   ),
   ModelCompatibilitySection(
    "Requirements",
    "Android 8 (API 26) or newer · a 64-bit arm64-v8a or x86_64 processor · free storage for the download and a verified installed copy " +
     "(the planner requires twice the publisher file size plus a 500 MB working margin) · memory fit is checked at installation."
   ),
   ModelCompatibilitySection("Result", resultBody),
   ModelCompatibilitySection("Recommendation rationale", rationaleBody)
  )
 }
}
