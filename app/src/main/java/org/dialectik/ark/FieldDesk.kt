package org.dialectik.ark

/**
 * Pure presentation logic for the Field Desk shell: knowledge domains,
 * honest source states, the Home readiness summary, preparedness domains,
 * region emergency numbers and saved sources. No Android dependencies so
 * every rule here is unit-testable on the JVM. Nothing in this file may
 * claim a pack, model or answer is ready unless the caller supplied real
 * state saying so.
 */

enum class KnowledgeDomain(val label: String, val blurb: String) {
 EMERGENCY("Emergency & preparedness", "Plans, hazards and household readiness."),
 MEDICAL("Medical & health", "First aid, clinical and public-health references."),
 SURVIVAL("Survival & outdoors", "Self-reliance, shelter, water and field skills."),
 ENGINEERING("Engineering & repair", "Mechanics, power, building and maintenance."),
 FOOD("Food & agriculture", "Growing, storing and cooking food."),
 SCIENCE("Science & learning", "Reference, education and how things work."),
 AUSTRALIA("Australian information", "Australian guides, maps and official sources."),
 GENERAL("General reference", "Encyclopedias, dictionaries and general collections.")
}

/**
 * Groups an installed pack into a browsable domain from its real title.
 * Specific topics win over region, and region over the general fallback,
 * so "Wikipedia" stays general reference while a first-aid pack is medical.
 */
fun knowledgeDomainFor(packName: String): KnowledgeDomain {
 val n = packName.lowercase()
 fun has(vararg words: String): Boolean = words.any { n.contains(it) }
 return when {
  has("first aid", "medical", "medicine", "clinical", "patient", "nursing", "health handbook", "doctor", "pharmac") -> KnowledgeDomain.MEDICAL
  has("emergency", "disaster", "preparedness", "ses", "civil defence") -> KnowledgeDomain.EMERGENCY
  has("survival", "bushcraft", "outdoors", "camping", "wilderness", "self-reliance", "off-grid") -> KnowledgeDomain.SURVIVAL
  has("engineer", "mechanic", "repair", "plumbing", "electrical", "machinery", "construction", "metalwork") -> KnowledgeDomain.ENGINEERING
  has("agriculture", "farming", "garden", "permaculture", "cook", "nutrition", "food production", "livestock") -> KnowledgeDomain.FOOD
  has("physics", "chemistry", "biology", "astronomy", "mathematics", "science", "textbook") -> KnowledgeDomain.SCIENCE
  has("australia", "australian", "nsw", "new south wales", "victoria", "queensland", "tasmania") -> KnowledgeDomain.AUSTRALIA
  else -> KnowledgeDomain.GENERAL
 }
}

/** Honest per-source state shown in Library, Search and source detail. */
enum class SourceStateKind(val chipLabel: String) {
 VERIFIED_READY("Verified · ready offline"),
 READY("Ready offline"),
 DOWNLOADING("Downloading"),
 READY_TO_VERIFY("Downloaded · verify to add"),
 BLOCKED("Download blocked"),
 NEEDS_RECONNECT("Reconnect needed"),
 NEEDS_REBIND("Add again"),
 AVAILABLE_ONLINE("Available online"),
 UNAVAILABLE("Unavailable")
}

fun sourceStateForPack(accessRetained: Boolean, hasFileBinding: Boolean, publisherVerified: Boolean): SourceStateKind =
 when (packAccessState(accessRetained, hasFileBinding)) {
  PackAccessState.RECONNECT -> SourceStateKind.NEEDS_RECONNECT
  PackAccessState.REBIND -> SourceStateKind.NEEDS_REBIND
  PackAccessState.READY -> if (publisherVerified) SourceStateKind.VERIFIED_READY else SourceStateKind.READY
 }

/**
 * Inputs for the Home summary. Every field must come from real app state:
 * counts of packs by actual access/binding, live download progress, the
 * model inspection result, the configured region and checking status.
 */
data class FieldDeskInput(
 val readyPacks: Int,
 val verifiedPacks: Int,
 val packsNeedingAttention: Int,
 val activeDownloads: Int,
 val blockedDownloads: Int,
 val completedUnverifiedDownloads: Int,
 val modelAbsent: Boolean,
 val modelDamaged: Boolean,
 val regionConfigured: Boolean,
 val checkingAvailable: Boolean,
 val openConfirmedActions: Int = 0
)

data class FieldDeskSummary(val headline: String, val detail: String, val needsAttentionCount: Int)

fun fieldDeskSummary(input: FieldDeskInput): FieldDeskSummary {
 val attention = input.packsNeedingAttention + input.blockedDownloads +
  input.completedUnverifiedDownloads + if (input.modelAbsent || input.modelDamaged) 1 else 0
 val aiLine = when {
  input.modelDamaged -> "AI model needs repair"
  input.modelAbsent -> "AI model not installed"
  input.checkingAvailable -> "AI model installed · checked answers available for matched sources"
  else -> "AI model installed · drafts only, checked answers unavailable"
 }
 val headline = when {
  input.readyPacks > 0 && !input.modelAbsent && !input.modelDamaged -> "Field desk ready"
  input.readyPacks > 0 -> "Library ready offline"
  input.activeDownloads > 0 -> "Downloads in progress"
  input.completedUnverifiedDownloads > 0 -> "Downloaded packs waiting to be added"
  input.blockedDownloads > 0 -> "Downloads need attention"
  else -> "Set up your field desk"
 }
 val bits = mutableListOf<String>()
 bits += if (input.readyPacks == 0) "No knowledge packs ready offline"
  else if (input.verifiedPacks > 0) "${input.readyPacks} packs ready offline · ${input.verifiedPacks} verified"
  else "${input.readyPacks} packs ready offline"
 bits += aiLine
 if (input.openConfirmedActions > 0) {
  bits += "${input.openConfirmedActions} confirmed " + if (input.openConfirmedActions == 1) "action open" else "actions open"
 }
 if (input.blockedDownloads > 0) bits += "${input.blockedDownloads} download blocked — view alternatives"
 if (input.completedUnverifiedDownloads > 0) bits += "${input.completedUnverifiedDownloads} downloaded — verify to add"
 if (input.packsNeedingAttention > 0) bits += "${input.packsNeedingAttention} packs need reconnecting"
 if (!input.regionConfigured) bits += "Set your region to see relevant emergency sources"
 return FieldDeskSummary(headline, bits.joinToString(" · "), attention)
}

/** Honest subtitle for the Home Preparedness tile combining actual supplies, plan status and open confirmed actions. */
fun fieldDeskPreparednessSubtitle(
 supplyCount: Int,
 planStatus: EmergencyPlanStatus,
 openActions: Int
): String = buildList {
 if (supplyCount > 0) add("$supplyCount supplies")
 if (openActions > 0) add("$openActions open " + if (openActions == 1) "action" else "actions")
 add(planStatus.headline)
}.joinToString(" · ")

/** Emergency number for the configured region; 112 is the GSM default elsewhere. */
fun emergencyNumberForRegion(region: String): String = when {
 region.startsWith("Australia") -> "000"
 region.startsWith("United States") || region.startsWith("Canada") -> "911"
 region.startsWith("United Kingdom") -> "999"
 else -> "112"
}

fun emergencyNumberLabel(region: String): String =
 if (region == "Global") "112 (works in most countries)" else emergencyNumberForRegion(region)

/**
 * Practical preparedness domains. Supplies are matched by the existing
 * [SupplyCategory]; knowledge is matched honestly: an installed pack only
 * counts when its title actually contains the domain keywords.
 */
enum class PreparednessDomain(
 val label: String,
 val blurb: String,
 val supplyCategory: SupplyCategory?,
 val topic: KnowledgeTopic,
 val directoryQuery: String,
 val packKeywords: List<String>
) {
 WATER("Water", "Drinking water, purification and containers.", SupplyCategory.WATER, KnowledgeTopic.WATER, "water", listOf("water")),
 FOOD("Food", "Stored food, cooking without power and growing.", SupplyCategory.FOOD, KnowledgeTopic.FOOD, "food", listOf("food", "agriculture", "cook", "garden")),
 MEDICAL("Medical", "First aid, medicines and care essentials.", SupplyCategory.HEALTH, KnowledgeTopic.HEALTH, "health", listOf("medical", "health", "first aid", "medicine")),
 POWER("Power", "Light, batteries and keeping devices running.", SupplyCategory.POWER, KnowledgeTopic.PREPAREDNESS, "emergency", listOf("power", "electrical", "energy")),
 COMMUNICATIONS("Communications", "Radio, contact plans and staying informed.", null, KnowledgeTopic.PREPAREDNESS, "radio", listOf("radio", "communication")),
 SHELTER("Shelter", "Warmth, weather protection and a place to stay.", SupplyCategory.SHELTER, KnowledgeTopic.PREPAREDNESS, "emergency", listOf("shelter", "survival")),
 NAVIGATION("Navigation", "Maps and finding your way without a signal.", null, KnowledgeTopic.MAPS, "maps", listOf("map", "atlas", "navigation")),
 SAFETY("Safety", "Household hazards, documents and emergency plans.", SupplyCategory.DOCUMENTS, KnowledgeTopic.PREPAREDNESS, "plan", listOf("emergency", "preparedness", "safety")),
 HOUSEHOLD("Household essentials", "Hygiene, sanitation and daily essentials.", SupplyCategory.HYGIENE, KnowledgeTopic.WATER, "sanitation", listOf("hygiene", "sanitation"))
}

data class PreparednessDomainState(
 val domain: PreparednessDomain,
 val recordedSupplies: Int,
 val installedSources: List<String>,
 val label: String,
 // Safety only: the caller-supplied saved-plan status. Supplies and
 // installed packs alone never populate this, so they can never imply
 // the plan is ready.
 val emergencyPlanStatus: EmergencyPlanStatus? = null,
 val openActions: Int = 0,
 val completedActions: Int = 0
) {
 val planReady: Boolean get() = emergencyPlanStatus?.ready == true
 /** Direct continue/open action for the Safety domain, or null when no plan state was supplied. */
 val planActionLabel: String? get() = when {
  emergencyPlanStatus == null -> null
  emergencyPlanStatus.ready -> "Open emergency plan"
  emergencyPlanStatus.recordedFields > 0 -> "Continue emergency plan"
  else -> "Create emergency plan"
 }
}

fun preparednessStates(
 supplies: List<SupplyItem>,
 installedPackNames: List<String>,
 emergencyPlan: EmergencyPlan? = null,
 actions: List<PreparednessAction> = emptyList()
): List<PreparednessDomainState> =
 PreparednessDomain.entries.map { domain ->
  val recorded = if (domain.supplyCategory == null) 0
   else supplies.count { it.category == domain.supplyCategory }
  val sources = installedPackNames.filter { name ->
   val n = name.lowercase()
   domain.packKeywords.any { n.contains(it) }
  }
  val openActions = actions.count { it.domain == domain && it.status == PreparednessActionStatus.CONFIRMED }
  val completedActions = actions.count { it.domain == domain && it.status == PreparednessActionStatus.COMPLETED }
  val actionFragment = PreparednessActionRules.domainLabelFragment(openActions, completedActions)
  val suppliesKnowledgeLabel = when {
   recorded > 0 && sources.isNotEmpty() -> "Supplies recorded · knowledge installed"
   recorded > 0 -> "Supplies recorded · no matching knowledge pack"
   sources.isNotEmpty() -> "Knowledge installed · supplies not recorded"
   else -> null
  }
  // Only Safety reflects the saved emergency plan, via the existing core-field
  // rules (optional evacuation notes never count). The supplies/knowledge
  // segment is kept alongside so those signals stay useful without ever
  // implying plan readiness.
  val planStatus = if (domain == PreparednessDomain.SAFETY) {
   emergencyPlan?.let { EmergencyPlanRules.status(it) }
  } else null
  val label = if (planStatus == null) {
   listOfNotNull(suppliesKnowledgeLabel, actionFragment).joinToString(" · ").ifBlank { "Not recorded yet" }
  } else {
   val planLabel = when {
    planStatus.ready -> "Emergency plan ready · ${planStatus.recordedFields} of ${planStatus.totalFields} recorded"
    planStatus.recordedFields > 0 -> "Emergency plan started · ${planStatus.recordedFields} of ${planStatus.totalFields} recorded" +
     " · Still to record: " + planStatus.missing.joinToString(", ")
    else -> "No emergency plan yet"
   }
   listOfNotNull(planLabel, suppliesKnowledgeLabel, actionFragment).joinToString(" · ")
  }
  PreparednessDomainState(domain, recorded, sources, label, planStatus, openActions, completedActions)
 }

data class SavedSource(val title: String, val source: String, val text: String, val savedAt: Long)

/** Newest-first, de-duplicated by title+source, capped. Saving never overwrites older entries silently. */
fun addSavedSource(list: List<SavedSource>, item: SavedSource, cap: Int = 50): List<SavedSource> =
 (listOf(item) + list.filterNot { it.title == item.title && it.source == item.source })
  .sortedByDescending { it.savedAt }.take(cap.coerceAtLeast(1))

fun filterSavedSources(list: List<SavedSource>, query: String): List<SavedSource> {
 val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
 if (tokens.isEmpty()) return list
 return list.filter { saved ->
  val hay = (saved.title + " " + saved.source + " " + saved.text).lowercase()
  tokens.all { hay.contains(it) }
 }
}

/** Recent searches: newest first, de-duplicated case-insensitively, capped. */
fun updatedRecents(list: List<String>, query: String, cap: Int = 5): List<String> {
 val clean = query.trim()
 if (clean.isBlank()) return list
 return (listOf(clean) + list.filterNot { it.equals(clean, ignoreCase = true) }).take(cap.coerceAtLeast(1))
}

/** True when a pack title matches a free-text library/search filter (all tokens). */
fun packMatchesQuery(packName: String, query: String): Boolean {
 val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
 if (tokens.isEmpty()) return true
 val n = packName.lowercase()
 return tokens.all { n.contains(it) }
}
