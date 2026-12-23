package org.dialectik.ark

/**
 * Explicit user-confirmed preparedness action stored only on this device.
 *
 * Actions are created only after explicit user review and confirmation,
 * optionally bound to the exact [SourceRef] identity of a retrieved library
 * excerpt. Local AI drafts never create, modify or complete actions
 * automatically, and saving an action never implies supplies exist or an
 * emergency plan is ready.
 *
 * Pure Kotlin (no Android or org.json dependencies) so every rule and
 * serialization round-trip is unit-testable on the JVM.
 */
enum class PreparednessActionStatus { CONFIRMED, COMPLETED }

/**
 * Exact evidence identity carried from a retrieved [SourceRef].
 * [documentId] is the canonical article path; [articleTitle] is display metadata.
 */
data class ActionSourceBinding(
 val packageId: String,
 val revision: String,
 val documentId: String,
 val articleTitle: String,
 val span: String? = null
)

data class PreparednessAction(
 val id: String,
 val title: String,
 val notes: String = "",
 val domain: PreparednessDomain = PreparednessDomain.SAFETY,
 val status: PreparednessActionStatus = PreparednessActionStatus.CONFIRMED,
 val source: ActionSourceBinding? = null,
 val confirmedAt: Long = 0L,
 val completedAt: Long? = null
)

data class PreparednessActionSummary(
 val total: Int,
 val openCount: Int,
 val completedCount: Int,
 val headline: String,
 val detail: String
)

object PreparednessActionRules {
 const val MAX_TITLE_LENGTH = 160
 const val MAX_NOTES_LENGTH = 500
 const val MAX_ACTIONS = 100
 const val KEY_ACTIONS = "confirmed_actions_v1"
 private const val FORMAT_HEADER = "ark-confirmed-actions-v1"
 private const val FIELD_COUNT = 13

 fun cleanTitle(value: String): String =
  EmergencyPlanRules.cleanField(value, MAX_TITLE_LENGTH)

 fun cleanNotes(value: String): String =
  EmergencyPlanRules.cleanNotes(value, MAX_NOTES_LENGTH)

 fun cleanSource(source: ActionSourceBinding?): ActionSourceBinding? {
  if (source == null) return null
  val packageId = source.packageId.trim()
  val revision = source.revision.trim()
  val documentId = source.documentId.trim()
  if (packageId.isBlank() || revision.isBlank() || documentId.isBlank()) return null
  val articleTitle = EmergencyPlanRules.cleanField(source.articleTitle, MAX_TITLE_LENGTH)
  val span = source.span?.trim()?.takeIf { it.isNotBlank() }
  return ActionSourceBinding(
   packageId = packageId,
   revision = revision,
   documentId = documentId,
   articleTitle = articleTitle.ifBlank { documentId },
   span = span
  )
 }

 fun sourceFromExcerpt(excerpt: RetrievedExcerpt): ActionSourceBinding? =
  cleanSource(
   ActionSourceBinding(
    packageId = excerpt.source.packageId,
    revision = excerpt.source.revision,
    documentId = excerpt.source.documentId,
    articleTitle = excerpt.articleTitle,
    span = excerpt.source.spanId
   )
  )

 /**
  * Creates a newly confirmed (open) action. Returns null when the cleaned
  * title or id is blank so empty actions are never persisted.
  */
 fun createConfirmed(
  id: String,
  title: String,
  notes: String = "",
  domain: PreparednessDomain = PreparednessDomain.SAFETY,
  source: ActionSourceBinding? = null,
  confirmedAt: Long = 0L
 ): PreparednessAction? {
  val cleanId = id.trim()
  val cleanedTitle = cleanTitle(title)
  if (cleanId.isBlank() || cleanedTitle.isBlank()) return null
  return PreparednessAction(
   id = cleanId,
   title = cleanedTitle,
   notes = cleanNotes(notes),
   domain = domain,
   status = PreparednessActionStatus.CONFIRMED,
   source = cleanSource(source),
   confirmedAt = confirmedAt.coerceAtLeast(0L),
   completedAt = null
  )
 }

 /** Prepends [action], deduplicates by id, and bounds list length. */
 fun add(
  list: List<PreparednessAction>,
  action: PreparednessAction,
  cap: Int = MAX_ACTIONS
 ): List<PreparednessAction> =
  (listOf(action) + list.filterNot { it.id == action.id }).take(cap.coerceAtLeast(1))

 fun markCompleted(
  list: List<PreparednessAction>,
  id: String,
  completedAt: Long
 ): List<PreparednessAction> =
  list.map { item ->
   if (item.id == id) item.copy(
    status = PreparednessActionStatus.COMPLETED,
    completedAt = completedAt.coerceAtLeast(0L)
   ) else item
  }

 fun markConfirmed(
  list: List<PreparednessAction>,
  id: String
 ): List<PreparednessAction> =
  list.map { item ->
   if (item.id == id) item.copy(
    status = PreparednessActionStatus.CONFIRMED,
    completedAt = null
   ) else item
  }

 fun remove(list: List<PreparednessAction>, id: String): List<PreparednessAction> =
  list.filterNot { it.id == id }

 /**
  * Editable UI default for the confirmation sheet only. Never saves
  * automatically and can always be changed by the user before confirmation.
  */
 fun suggestedDomainFor(title: String, packageName: String): PreparednessDomain {
  val text = (title + " " + packageName).lowercase()
  return PreparednessDomain.entries.firstOrNull { domain ->
   domain.packKeywords.any { text.contains(it) }
  } ?: PreparednessDomain.SAFETY
 }

 fun summarize(actions: List<PreparednessAction>): PreparednessActionSummary {
  val open = actions.count { it.status == PreparednessActionStatus.CONFIRMED }
  val completed = actions.count { it.status == PreparednessActionStatus.COMPLETED }
  val headline = when {
   actions.isEmpty() -> "No confirmed actions yet"
   open > 0 && completed > 0 -> "$open open · $completed completed"
   open > 0 -> "$open confirmed " + if (open == 1) "action open" else "actions open"
   else -> "$completed confirmed " + if (completed == 1) "action completed" else "actions completed"
  }
  val detail = when {
   actions.isEmpty() -> "Save a user-confirmed action from Ask ARK or add one here. ARK never invents or completes actions for you."
   open > 0 -> "User-confirmed actions stored only on this device. Review linked sources and mark items completed only when done."
   else -> "All recorded actions are marked completed by you on this device."
  }
  return PreparednessActionSummary(actions.size, open, completed, headline, detail)
 }

 /** Honest domain status fragment; returns null when no actions exist in this domain. */
 fun domainLabelFragment(openCount: Int, completedCount: Int): String? {
  val parts = buildList {
   if (openCount > 0) add("$openCount open " + if (openCount == 1) "action" else "actions")
   if (completedCount > 0) add("$completedCount completed " + if (completedCount == 1) "action" else "actions")
  }
  return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
 }

 fun encode(actions: List<PreparednessAction>): String {
  val builder = StringBuilder(FORMAT_HEADER)
  actions.take(MAX_ACTIONS).forEach { action ->
   val src = cleanSource(action.source)
   val fields = listOf(
    action.id.trim(),
    cleanTitle(action.title),
    cleanNotes(action.notes),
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
   builder.append('\n')
   builder.append(fields.joinToString("\t") { escape(it) })
  }
  return builder.toString()
 }

 fun decode(raw: String?): List<PreparednessAction> {
  if (raw.isNullOrBlank()) return emptyList()
  val lines = raw.replace("\r\n", "\n").replace('\r', '\n').lines()
  if (lines.firstOrNull() != FORMAT_HEADER) return emptyList()
  val seen = LinkedHashSet<String>()
  val result = mutableListOf<PreparednessAction>()
  for (index in 1 until lines.size) {
   val line = lines[index]
   if (line.isBlank()) continue
   val parts = line.split('\t')
   if (parts.size != FIELD_COUNT) continue
   val id = unescape(parts[0]).trim()
   val title = cleanTitle(unescape(parts[1]))
   if (id.isBlank() || title.isBlank() || !seen.add(id)) continue
   val notes = cleanNotes(unescape(parts[2]))
   val domain = runCatching { PreparednessDomain.valueOf(unescape(parts[3])) }.getOrNull() ?: continue
   val status = runCatching { PreparednessActionStatus.valueOf(unescape(parts[4])) }.getOrNull() ?: continue
   val confirmedAt = unescape(parts[5]).toLongOrNull()?.coerceAtLeast(0L) ?: 0L
   val completedAt = if (status == PreparednessActionStatus.COMPLETED) {
    unescape(parts[6]).toLongOrNull()?.coerceAtLeast(0L) ?: 0L
   } else null
   val hasSource = unescape(parts[7]) == "1"
   val source = if (hasSource) {
    cleanSource(
     ActionSourceBinding(
      packageId = unescape(parts[8]),
      revision = unescape(parts[9]),
      documentId = unescape(parts[10]),
      articleTitle = unescape(parts[11]),
      span = unescape(parts[12]).ifBlank { null }
     )
    )
   } else null
   result += PreparednessAction(
    id = id,
    title = title,
    notes = notes,
    domain = domain,
    status = status,
    source = source,
    confirmedAt = confirmedAt,
    completedAt = completedAt
   )
   if (result.size >= MAX_ACTIONS) break
  }
  return result
 }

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
