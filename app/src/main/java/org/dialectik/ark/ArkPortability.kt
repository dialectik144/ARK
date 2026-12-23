package org.dialectik.ark

import java.security.MessageDigest

/**
 * Versioned, SHA-256-verified portability export and validated preview/restore
 * for user-authored ARK continuity state.
 *
 * Privacy and trust invariants:
 * - [PortabilityScope.SHAREABLE_TEMPLATE] excludes private household data by
 *   default (emergency plan contacts/medical needs, situation observations,
 *   personal profile context, supplies inventory, saved excerpts, and personal
 *   action notes/completion state).
 * - [PortabilityScope.FULL_MIGRATION_BACKUP] is opt-in for device migration
 *   and explicitly flagged as containing private household data.
 * - Knowledge pack SAF bindings, installed AI models, and RULESET approvals
 *   are NEVER exported or restored: packs/models must be re-verified on the
 *   target device and RULESETs require fresh explicit user confirmation.
 * - Pure Kotlin (no Android or org.json dependencies) for JVM unit testing.
 */
enum class PortabilityScope(val label: String) {
 SHAREABLE_TEMPLATE("Shareable preparedness template"),
 FULL_MIGRATION_BACKUP("Full device migration backup (private)")
}

data class PortabilityBundle(
 val scope: PortabilityScope,
 val exportedAt: Long,
 val appVersionName: String,
 val profile: UserProfile,
 val readinessProfileId: String,
 val householdSize: Int,
 val emergencyPlan: EmergencyPlan? = null,
 val situationRecord: SituationRecord? = null,
 val supplies: List<SupplyItem> = emptyList(),
 val confirmedActions: List<PreparednessAction> = emptyList(),
 val savedSources: List<SavedSource> = emptyList()
) {
 val containsPrivateHouseholdData: Boolean
  get() = scope == PortabilityScope.FULL_MIGRATION_BACKUP
}

data class PortabilityPreviewSummary(
 val scope: PortabilityScope,
 val containsPrivateHouseholdData: Boolean,
 val exportedAt: Long,
 val appVersionName: String,
 val region: String,
 val householdSize: Int,
 val hasProfileContext: Boolean,
 val emergencyPlanFieldCount: Int,
 val hasSituationRecord: Boolean,
 val supplyCount: Int,
 val confirmedActionCount: Int,
 val savedSourceCount: Int,
 val excludedNote: String
) {
 fun displayText(): String = buildString {
  appendLine("Package type: ${scope.label}")
  appendLine("Private household data: " + if (containsPrivateHouseholdData) "Included (do not share publicly)" else "Excluded (safe to share)")
  if (appVersionName.isNotBlank()) appendLine("Exported from ARK: $appVersionName")
  appendLine("Region: $region · Household size: $householdSize")
  if (containsPrivateHouseholdData) {
   appendLine("Profile context: " + if (hasProfileContext) "Included" else "None recorded")
   appendLine("Emergency plan fields: $emergencyPlanFieldCount")
   appendLine("Situation report: " + if (hasSituationRecord) "Included" else "None recorded")
   appendLine("Supplies: $supplyCount")
   appendLine("Saved sources: $savedSourceCount")
  } else {
   appendLine("Existing private emergency plan, situation report, supplies and saved sources on this device will be kept untouched.")
  }
  appendLine("Confirmed actions: $confirmedActionCount")
  appendLine()
  append(excludedNote)
 }
}

sealed class PortabilityPreviewResult {
 data class Valid(val bundle: PortabilityBundle, val summary: PortabilityPreviewSummary) : PortabilityPreviewResult()
 data class Rejected(val reason: String) : PortabilityPreviewResult()
}

object ArkPortability {
 const val FORMAT_HEADER = "ark-portability-v1"
 const val MAX_INPUT_BYTES = 1_048_576
 const val MAX_SUPPLIES = 500
 const val MAX_SAVED_SOURCES = 50
 const val EXCLUDED_NOTE =
  "Knowledge packs, AI models and RULESET approvals are never restored from backup; re-import packs/models and re-confirm any RULESET on this device."

 private const val DIGEST_PREFIX = "sha256="

 fun export(
  scope: PortabilityScope,
  exportedAt: Long,
  appVersionName: String,
  profile: UserProfile,
  readinessProfileId: String,
  householdSize: Int,
  emergencyPlan: EmergencyPlan,
  situationRecord: SituationRecord,
  supplies: List<SupplyItem>,
  confirmedActions: List<PreparednessAction>,
  savedSources: List<SavedSource>,
  allowedRegions: Set<String>? = null
 ): String {
  val cleanProfile = UserProfileRules.sanitized(profile, profile.updatedAt, allowedRegions)
  val exportedProfile = if (scope == PortabilityScope.SHAREABLE_TEMPLATE) {
   UserProfile(
    region = cleanProfile.region,
    householdContext = "",
    environmentContext = "",
    updatedAt = 0L,
    domainPriorities = cleanProfile.domainPriorities
   )
  } else cleanProfile

  val exportedActions = confirmedActions.take(PreparednessActionRules.MAX_ACTIONS).mapNotNull { action ->
   val base = PreparednessActionRules.createConfirmed(
    id = action.id,
    title = action.title,
    notes = if (scope == PortabilityScope.SHAREABLE_TEMPLATE) "" else action.notes,
    domain = action.domain,
    source = action.source,
    confirmedAt = if (scope == PortabilityScope.SHAREABLE_TEMPLATE) 0L else action.confirmedAt
   ) ?: return@mapNotNull null
   if (scope == PortabilityScope.FULL_MIGRATION_BACKUP && action.status == PreparednessActionStatus.COMPLETED) {
    base.copy(status = PreparednessActionStatus.COMPLETED, completedAt = (action.completedAt ?: 0L).coerceAtLeast(0L))
   } else base
  }

  val payload = buildString {
   appendLine(fields("meta", scope.name, exportedAt.coerceAtLeast(0L).toString(), EmergencyPlanRules.cleanField(appVersionName, 80)))
   appendLine(
    fields(
     "profile",
     exportedProfile.region,
     exportedProfile.householdContext,
     exportedProfile.environmentContext,
     exportedProfile.updatedAt.coerceAtLeast(0L).toString(),
     UserProfileRules.encodeDomainPriorities(exportedProfile.domainPriorities)
    )
   )
   appendLine(fields("readiness", EmergencyPlanRules.cleanField(readinessProfileId, 64).ifBlank { "general" }, householdSize.coerceIn(1, 20).toString()))

   if (scope == PortabilityScope.FULL_MIGRATION_BACKUP) {
    val cleanPlan = EmergencyPlanRules.sanitized(emergencyPlan, emergencyPlan.updatedAt.coerceAtLeast(0L))
    appendLine(
     fields(
      "plan",
      cleanPlan.meetingPlace,
      cleanPlan.outOfAreaContact,
      cleanPlan.localContact,
      cleanPlan.medicalNeeds,
      cleanPlan.evacuationNotes,
      cleanPlan.updatedAt.toString()
     )
    )
    val cleanSituation = SituationRecordRules.sanitized(situationRecord, situationRecord.recordedAt, allowedRegions)
    appendLine(
     fields(
      "situation",
      cleanSituation.event,
      cleanSituation.observation,
      cleanSituation.uncertainty,
      cleanSituation.region,
      cleanSituation.recordedAt.toString()
     )
    )
    supplies.take(MAX_SUPPLIES).forEach { item ->
     val cleanName = EmergencyPlanRules.cleanField(item.name, 120)
     if (cleanName.isNotBlank() && item.quantity.isFinite() && item.quantity >= 0.0) {
      appendLine(
       fields(
        "supply",
        cleanName,
        item.quantity.toString(),
        EmergencyPlanRules.cleanField(item.unit, 32).ifBlank { "items" },
        item.category.id,
        EmergencyPlanRules.cleanField(item.expiry, 32),
        EmergencyPlanRules.cleanField(item.location, 120)
       )
      )
     }
    }
    savedSources.take(MAX_SAVED_SOURCES).forEach { saved ->
     val title = EmergencyPlanRules.cleanField(saved.title, 200)
     val text = saved.text.take(20_000)
     if (title.isNotBlank() && text.isNotBlank()) {
      appendLine(
       fields(
        "saved",
        title,
        EmergencyPlanRules.cleanField(saved.source, 200),
        text,
        saved.savedAt.coerceAtLeast(0L).toString()
       )
      )
     }
    }
   }

   exportedActions.forEach { action ->
    val src = PreparednessActionRules.cleanSource(action.source)
    appendLine(
     fields(
      "action",
      action.id,
      action.title,
      action.notes,
      action.domain.name,
      action.status.name,
      action.confirmedAt.coerceAtLeast(0L).toString(),
      if (action.status == PreparednessActionStatus.COMPLETED) (action.completedAt ?: 0L).coerceAtLeast(0L).toString() else "",
      if (src != null) "1" else "0",
      src?.packageId.orEmpty(),
      src?.revision.orEmpty(),
      src?.documentId.orEmpty(),
      src?.articleTitle.orEmpty(),
      src?.span.orEmpty()
     )
    )
   }
  }
  val digest = sha256Hex(payload)
  return "$FORMAT_HEADER\n$DIGEST_PREFIX$digest\n$payload"
 }

 fun preview(raw: String?, allowedRegions: Set<String>? = null): PortabilityPreviewResult {
  if (raw.isNullOrBlank()) return PortabilityPreviewResult.Rejected("Backup file is empty.")
  val bytes = raw.toByteArray(Charsets.UTF_8)
  if (bytes.size > MAX_INPUT_BYTES) {
   return PortabilityPreviewResult.Rejected("Backup file exceeds the ${MAX_INPUT_BYTES / 1024} KB limit.")
  }
  val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
  val firstBreak = normalized.indexOf('\n')
  if (firstBreak <= 0) return PortabilityPreviewResult.Rejected("Backup header is missing or malformed.")
  val header = normalized.substring(0, firstBreak)
  if (header != FORMAT_HEADER) {
   return PortabilityPreviewResult.Rejected("Unsupported backup format ($header). Expected $FORMAT_HEADER.")
  }
  val secondBreak = normalized.indexOf('\n', firstBreak + 1)
  if (secondBreak <= firstBreak + 1) return PortabilityPreviewResult.Rejected("Backup integrity digest is missing.")
  val digestLine = normalized.substring(firstBreak + 1, secondBreak)
  if (!digestLine.startsWith(DIGEST_PREFIX)) {
   return PortabilityPreviewResult.Rejected("Backup integrity digest line is malformed.")
  }
  val expectedDigest = digestLine.removePrefix(DIGEST_PREFIX).trim().lowercase()
  if (expectedDigest.length != 64 || !expectedDigest.all { it in '0'..'9' || it in 'a'..'f' }) {
   return PortabilityPreviewResult.Rejected("Backup SHA-256 digest is not a valid 64-character hex value.")
  }
  val payload = normalized.substring(secondBreak + 1)
  val actualDigest = sha256Hex(payload)
  if (actualDigest != expectedDigest) {
   return PortabilityPreviewResult.Rejected("Backup integrity check failed (SHA-256 mismatch). The file may be corrupted or modified.")
  }

  var scope: PortabilityScope? = null
  var exportedAt = 0L
  var appVersionName = ""
  var profile = UserProfile()
  var readinessProfileId = "general"
  var householdSize = 4
  var emergencyPlan: EmergencyPlan? = null
  var situationRecord: SituationRecord? = null
  val supplies = mutableListOf<SupplyItem>()
  val actions = mutableListOf<PreparednessAction>()
  val seenActionIds = LinkedHashSet<String>()
  val savedSources = mutableListOf<SavedSource>()

  for (line in payload.lines()) {
   if (line.isBlank()) continue
   val parts = line.split('\t').map(::unescape)
   when (parts.firstOrNull()) {
    "meta" -> {
     if (parts.size != 4) return PortabilityPreviewResult.Rejected("Malformed metadata line in backup.")
     scope = runCatching { PortabilityScope.valueOf(parts[1]) }.getOrNull()
      ?: return PortabilityPreviewResult.Rejected("Unsupported backup scope: ${parts[1]}.")
     exportedAt = parts[2].toLongOrNull()?.coerceAtLeast(0L)
      ?: return PortabilityPreviewResult.Rejected("Invalid export timestamp in backup.")
     appVersionName = EmergencyPlanRules.cleanField(parts[3], 80)
    }
    "profile" -> {
     if (parts.size != 6) return PortabilityPreviewResult.Rejected("Malformed profile line in backup.")
     profile = UserProfileRules.sanitized(
      UserProfile(
       region = parts[1],
       householdContext = parts[2],
       environmentContext = parts[3],
       updatedAt = parts[4].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
       domainPriorities = UserProfileRules.decodeDomainPriorities(parts[5])
      ),
      parts[4].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
      allowedRegions
     )
    }
    "readiness" -> {
     if (parts.size != 3) return PortabilityPreviewResult.Rejected("Malformed readiness line in backup.")
     readinessProfileId = EmergencyPlanRules.cleanField(parts[1], 64).ifBlank { "general" }
     householdSize = parts[2].toIntOrNull()?.coerceIn(1, 20)
      ?: return PortabilityPreviewResult.Rejected("Invalid household size in backup.")
    }
    "plan" -> {
     if (parts.size != 7) return PortabilityPreviewResult.Rejected("Malformed emergency plan line in backup.")
     emergencyPlan = EmergencyPlanRules.sanitized(
      EmergencyPlan(
       meetingPlace = parts[1],
       outOfAreaContact = parts[2],
       localContact = parts[3],
       medicalNeeds = parts[4],
       evacuationNotes = parts[5]
      ),
      parts[6].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
     )
    }
    "situation" -> {
     if (parts.size != 6) return PortabilityPreviewResult.Rejected("Malformed situation line in backup.")
     situationRecord = SituationRecordRules.sanitized(
      SituationRecord(
       event = parts[1],
       observation = parts[2],
       uncertainty = parts[3],
       region = parts[4]
      ),
      parts[5].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
      allowedRegions
     )
    }
    "supply" -> {
     if (parts.size != 7) return PortabilityPreviewResult.Rejected("Malformed supply line in backup.")
     if (supplies.size >= MAX_SUPPLIES) continue
     val name = EmergencyPlanRules.cleanField(parts[1], 120)
     val qty = parts[2].toDoubleOrNull()
     val category = SupplyCatalog.category(parts[4])
     if (name.isBlank() || qty == null || !qty.isFinite() || qty < 0.0 || category == null) {
      return PortabilityPreviewResult.Rejected("Invalid supply entry in backup.")
     }
     supplies += SupplyItem(
      name = name,
      quantity = qty,
      unit = EmergencyPlanRules.cleanField(parts[3], 32).ifBlank { "items" },
      category = category,
      expiry = EmergencyPlanRules.cleanField(parts[5], 32),
      location = EmergencyPlanRules.cleanField(parts[6], 120)
     )
    }
    "action" -> {
     if (parts.size != 14) return PortabilityPreviewResult.Rejected("Malformed confirmed-action line in backup.")
     if (actions.size >= PreparednessActionRules.MAX_ACTIONS) continue
     val id = parts[1].trim()
     if (id.isBlank() || !seenActionIds.add(id)) continue
     val domain = runCatching { PreparednessDomain.valueOf(parts[4]) }.getOrNull()
      ?: return PortabilityPreviewResult.Rejected("Invalid action domain in backup.")
     val status = runCatching { PreparednessActionStatus.valueOf(parts[5]) }.getOrNull()
      ?: return PortabilityPreviewResult.Rejected("Invalid action status in backup.")
     val confirmedAt = parts[6].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
     val completedAt = if (status == PreparednessActionStatus.COMPLETED) {
      parts[7].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
     } else null
     val source = if (parts[8] == "1") {
      PreparednessActionRules.cleanSource(
       ActionSourceBinding(
        packageId = parts[9],
        revision = parts[10],
        documentId = parts[11],
        articleTitle = parts[12],
        span = parts[13].ifBlank { null }
       )
      )
     } else null
     val created = PreparednessActionRules.createConfirmed(
      id = id,
      title = parts[2],
      notes = parts[3],
      domain = domain,
      source = source,
      confirmedAt = confirmedAt
     ) ?: return PortabilityPreviewResult.Rejected("Blank action title in backup.")
     actions += if (status == PreparednessActionStatus.COMPLETED) {
      created.copy(status = PreparednessActionStatus.COMPLETED, completedAt = completedAt)
     } else created
    }
    "saved" -> {
     if (parts.size != 5) return PortabilityPreviewResult.Rejected("Malformed saved-source line in backup.")
     if (savedSources.size >= MAX_SAVED_SOURCES) continue
     val title = EmergencyPlanRules.cleanField(parts[1], 200)
     val text = parts[3].take(20_000)
     if (title.isBlank() || text.isBlank()) continue
     savedSources += SavedSource(
      title = title,
      source = EmergencyPlanRules.cleanField(parts[2], 200),
      text = text,
      savedAt = parts[4].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
     )
    }
    else -> return PortabilityPreviewResult.Rejected("Unrecognised record type in backup: ${parts.firstOrNull()}.")
   }
  }

  val resolvedScope = scope ?: return PortabilityPreviewResult.Rejected("Backup metadata record is missing.")
  val finalBundle = if (resolvedScope == PortabilityScope.SHAREABLE_TEMPLATE) {
   // Enforce privacy boundary on import as well: a shareable template never carries private sections.
   PortabilityBundle(
    scope = resolvedScope,
    exportedAt = exportedAt,
    appVersionName = appVersionName,
    profile = UserProfile(
     region = profile.region,
     householdContext = "",
     environmentContext = "",
     updatedAt = 0L,
     domainPriorities = profile.domainPriorities
    ),
    readinessProfileId = readinessProfileId,
    householdSize = householdSize,
    emergencyPlan = null,
    situationRecord = null,
    supplies = emptyList(),
    confirmedActions = actions.map {
     it.copy(notes = "", status = PreparednessActionStatus.CONFIRMED, completedAt = null)
    },
    savedSources = emptyList()
   )
  } else {
   PortabilityBundle(
    scope = resolvedScope,
    exportedAt = exportedAt,
    appVersionName = appVersionName,
    profile = profile,
    readinessProfileId = readinessProfileId,
    householdSize = householdSize,
    emergencyPlan = emergencyPlan,
    situationRecord = situationRecord,
    supplies = supplies,
    confirmedActions = actions,
    savedSources = savedSources
   )
  }

  val planFields = finalBundle.emergencyPlan?.let { EmergencyPlanRules.display(it).fields.size } ?: 0
  val hasSituation = finalBundle.situationRecord?.let { !SituationRecordRules.isEmpty(it) } ?: false
  val summary = PortabilityPreviewSummary(
   scope = finalBundle.scope,
   containsPrivateHouseholdData = finalBundle.containsPrivateHouseholdData,
   exportedAt = finalBundle.exportedAt,
   appVersionName = finalBundle.appVersionName,
   region = finalBundle.profile.region,
   householdSize = finalBundle.householdSize,
   hasProfileContext = finalBundle.profile.householdContext.isNotBlank() || finalBundle.profile.environmentContext.isNotBlank(),
   emergencyPlanFieldCount = planFields,
   hasSituationRecord = hasSituation,
   supplyCount = finalBundle.supplies.size,
   confirmedActionCount = finalBundle.confirmedActions.size,
   savedSourceCount = finalBundle.savedSources.size,
   excludedNote = EXCLUDED_NOTE
  )
  return PortabilityPreviewResult.Valid(finalBundle, summary)
 }

 /** Merges template actions into existing actions without deleting existing user actions. */
 fun mergeTemplateActions(
  existing: List<PreparednessAction>,
  templateActions: List<PreparednessAction>,
  cap: Int = PreparednessActionRules.MAX_ACTIONS
 ): List<PreparednessAction> {
  val existingIds = existing.map { it.id }.toSet()
  val additions = templateActions.filterNot { it.id in existingIds }
  return (existing + additions).take(cap.coerceAtLeast(1))
 }

 private fun fields(vararg values: String): String = values.joinToString("\t") { escape(it) }

 private fun sha256Hex(payload: String): String =
  MessageDigest.getInstance("SHA-256")
   .digest(payload.toByteArray(Charsets.UTF_8))
   .joinToString("") { "%02x".format(it) }

 private fun escape(value: String): String = buildString(value.length) {
  value.forEach { ch ->
   when (ch) {
    '\\' -> append("\\\\")
    '\t' -> append("\\t")
    '\n' -> append("\\n")
    '\r' -> append("\\r")
    else -> append(ch)
   }
  }
 }

 private fun unescape(value: String): String = buildString(value.length) {
  var i = 0
  while (i < value.length) {
   val ch = value[i]
   if (ch == '\\' && i + 1 < value.length) {
    when (value[i + 1]) {
     '\\' -> { append('\\'); i += 2 }
     't' -> { append('\t'); i += 2 }
     'n' -> { append('\n'); i += 2 }
     'r' -> { append('\r'); i += 2 }
     else -> { append(ch); i += 1 }
    }
   } else {
    append(ch)
    i += 1
   }
  }
 }
}
