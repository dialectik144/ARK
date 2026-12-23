package org.dialectik.ark

/**
 * Offline household emergency plan. This is user-entered continuity state
 * stored only on this device: ARK never invents contacts, infers a meeting
 * place or claims the plan is complete without the user recording it.
 * No Android dependencies so every rule is testable on the JVM.
 */
data class EmergencyPlan(
 val meetingPlace: String = "",
 val outOfAreaContact: String = "",
 val localContact: String = "",
 val medicalNeeds: String = "",
 val evacuationNotes: String = "",
 val updatedAt: Long = 0L
)

data class EmergencyPlanDisplayField(
 val label: String,
 val value: String
)

data class EmergencyPlanDisplay(
 val fields: List<EmergencyPlanDisplayField>
) {
 val isEmpty: Boolean get() = fields.isEmpty()
}

data class EmergencyPlanStatus(
 val recordedFields: Int,
 val totalFields: Int,
 val missing: List<String>,
 val headline: String,
 val detail: String
) {
 val ready: Boolean get() = recordedFields == totalFields && missing.isEmpty()
}

object EmergencyPlanRules {
 const val MAX_FIELD_LENGTH = 240
 const val MAX_NOTES_LENGTH = 600

 const val KEY_MEETING_PLACE = "plan_meeting_place"
 const val KEY_OUT_OF_AREA_CONTACT = "plan_out_of_area_contact"
 const val KEY_LOCAL_CONTACT = "plan_local_contact"
 const val KEY_MEDICAL_NEEDS = "plan_medical_needs"
 const val KEY_EVACUATION_NOTES = "plan_evacuation_notes"
 const val KEY_UPDATED_AT = "plan_updated_at"

 /** One-line field normalisation: trim, collapse runs of whitespace, bound length. */
 fun cleanField(value: String, maxLength: Int = MAX_FIELD_LENGTH): String =
  value.trim().replace(Regex("\\s+"), " ").take(maxLength.coerceAtLeast(0))

 /** Multi-line notes: trim each line end, bound repeated blank lines and total length. */
 fun cleanNotes(value: String, maxLength: Int = MAX_NOTES_LENGTH): String {
  val lines = value.replace("\r\n", "\n").replace('\r', '\n').lines().map { it.trimEnd() }
  val builder = StringBuilder()
  var previousBlank = false
  lines.forEach { line ->
   val blank = line.isBlank()
   if (blank && previousBlank) return@forEach
   if (builder.isNotEmpty()) builder.append('\n')
   builder.append(if (blank) "" else line)
   previousBlank = blank
  }
  return builder.toString().trim().take(maxLength.coerceAtLeast(0)).trimEnd()
 }

 fun fromPrefs(get: (String) -> String?, updatedAt: Long = 0L): EmergencyPlan = EmergencyPlan(
  meetingPlace = cleanField(get(KEY_MEETING_PLACE).orEmpty()),
  outOfAreaContact = cleanField(get(KEY_OUT_OF_AREA_CONTACT).orEmpty()),
  localContact = cleanField(get(KEY_LOCAL_CONTACT).orEmpty()),
  medicalNeeds = cleanField(get(KEY_MEDICAL_NEEDS).orEmpty()),
  evacuationNotes = cleanNotes(get(KEY_EVACUATION_NOTES).orEmpty()),
  updatedAt = updatedAt
 )

 fun status(plan: EmergencyPlan): EmergencyPlanStatus {
  val fields = listOf(
   "Meeting place" to cleanField(plan.meetingPlace),
   "Out-of-area contact" to cleanField(plan.outOfAreaContact),
   "Local emergency contact" to cleanField(plan.localContact),
   "Medical or access needs" to cleanField(plan.medicalNeeds)
  )
  val missing = fields.filter { it.second.isBlank() }.map { it.first }
  val recorded = fields.size - missing.size
  val headline = when {
   recorded == 0 -> "No emergency plan yet"
   missing.isEmpty() -> "Household emergency plan ready"
   else -> "Emergency plan started · $recorded of ${fields.size} recorded"
  }
  val detail = when {
   recorded == 0 -> "Record a meeting place, contacts and any medical or access needs so they are available offline."
   missing.isEmpty() -> "Meeting place, contacts and medical or access needs are saved on this device."
   else -> "Still to record: " + missing.joinToString(", ") + ". Stored only on this device."
  }
  return EmergencyPlanStatus(recorded, fields.size, missing, headline, detail)
 }

 /** Short honest line for Home, Emergency and Preparedness cards. */
 fun summary(plan: EmergencyPlan): String {
  val status = status(plan)
  return when {
   status.ready -> "Plan saved · meeting place and contacts recorded."
   status.recordedFields > 0 -> "Plan started · ${status.recordedFields} of ${status.totalFields} fields recorded."
   else -> "No plan yet · add contacts and a meeting place."
  }
 }

 /**
  * Read-only projection for the Emergency surface: only fields the user
  * actually entered (after the same cleaning applied on save), in stable
  * label order. Blank fields and unentered notes are omitted; nothing is
  * invented from defaults.
  */
 fun display(plan: EmergencyPlan): EmergencyPlanDisplay {
  val candidates = listOf(
   "Meeting place" to cleanField(plan.meetingPlace),
   "Out-of-area contact" to cleanField(plan.outOfAreaContact),
   "Local emergency contact" to cleanField(plan.localContact),
   "Medical or access needs" to cleanField(plan.medicalNeeds),
   "Evacuation notes" to cleanNotes(plan.evacuationNotes)
  )
  return EmergencyPlanDisplay(
   candidates.filter { it.second.isNotBlank() }
    .map { EmergencyPlanDisplayField(it.first, it.second) }
  )
 }

 fun sanitized(plan: EmergencyPlan, updatedAt: Long): EmergencyPlan = EmergencyPlan(
  meetingPlace = cleanField(plan.meetingPlace),
  outOfAreaContact = cleanField(plan.outOfAreaContact),
  localContact = cleanField(plan.localContact),
  medicalNeeds = cleanField(plan.medicalNeeds),
  evacuationNotes = cleanNotes(plan.evacuationNotes),
  updatedAt = updatedAt
 )
}
