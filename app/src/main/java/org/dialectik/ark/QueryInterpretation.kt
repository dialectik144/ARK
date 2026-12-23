package org.dialectik.ark

/**
 * Reusable deterministic query interpretation and risk classification for Ask ARK.
 *
 * Pure Kotlin (no Android or org.json dependencies). Provides generic triage
 * signals (intent, domain, urgency, risk level, missing context, region-aware
 * safety notice) without adding hardcoded scenario answer handlers or acting
 * as a factual knowledge source.
 */
enum class QueryIntent(val label: String) {
 EMERGENCY_TRIAGE("Urgent safety / triage"),
 IDENTIFICATION("Identification"),
 PROCEDURE("How-to / procedure"),
 TROUBLESHOOT("Troubleshooting"),
 PLANNING("Preparedness planning"),
 REFERENCE("Reference lookup")
}

enum class QueryUrgency(val label: String) {
 IMMEDIATE("Immediate"),
 SOON("Soon"),
 ROUTINE("Routine"),
 UNKNOWN("Unknown")
}

enum class QueryRiskLevel(val label: String) {
 HIGH("High risk"),
 ELEVATED("Elevated risk"),
 STANDARD("Standard")
}

data class QueryInterpretation(
 val normalizedQuestion: String,
 val intent: QueryIntent,
 val domain: PreparednessDomain?,
 val urgency: QueryUrgency,
 val riskLevel: QueryRiskLevel,
 val configuredRegion: String,
 val entities: List<String>,
 val requestedOutcome: String,
 val missingFacts: List<String>,
 val safetyGuidance: String?,
 val clarificationNeeded: Boolean,
 val uncertainty: List<String>
)

object QueryInterpreter {
 private val identificationPhrases = listOf(
  "identify", "what kind of", "what species", "is this",
  "edible", "safe to eat", "poisonous", "venomous", "toxic"
 )
 private val identificationSubjects = listOf(
  "plant", "mushroom", "fungus", "berry", "berries",
  "snake", "spider", "insect", "bite", "sting",
  "rash", "pill", "tablet", "chemical", "liquid"
 )

 private val highRiskCues = listOf(
  "bleeding", "hemorrhage", "haemorrhage", "choking", "unconscious",
  "not breathing", "cpr", "seizure", "chest pain", "stroke",
  "anaphylaxis", "allergic reaction", "poison", "poisoning", "overdose",
  "venom", "snake bite", "snakebite", "spider bite", "severe burn",
  "burn", "hypothermia", "heatstroke", "drowning", "gas leak",
  "carbon monoxide", "wildfire", "bushfire", "structural collapse",
  "electrocution", "electric shock", "fracture", "concussion",
  "tourniquet", "first aid", "emergency"
 )

 private val elevatedRiskCues = listOf(
  "purify", "boil", "water safety", "contaminated", "bleach", "sanitation", "sewage",
  "spoiled", "botulism", "preserve", "canning",
  "generator", "fuel", "propane", "battery acid", "electrical",
  "medicine", "medication", "dosage", "fever", "infection", "dehydration",
  "flood", "storm", "cyclone", "hurricane", "earthquake", "evacuate", "evacuation"
 )

 private val immediateCues = listOf(
  "now", "urgent", "immediately", "emergency",
  "bleeding", "choking", "unconscious", "not breathing",
  "gas leak", "wildfire", "bushfire", "poison", "overdose",
  "bite", "chest pain", "seizure", "drowning", "anaphylaxis",
  "stroke", "severe burn", "collapsed", "trapped", "cpr", "tourniquet"
 )

 private val planningCues = listOf(
  "prepare", "plan", "pack", "store", "kit", "supplies", "checklist", "how much", "how many"
 )
 private val troubleshootCues = listOf(
  "fix", "repair", "broken", "not working", "won't start", "leak", "outage", "failed"
 )
 private val procedureCues = listOf(
  "how to", "how do", "steps", "purify", "boil", "treat", "build", "make", "use"
 )

 private val domainRules: List<Pair<PreparednessDomain, List<String>>> = listOf(
  PreparednessDomain.MEDICAL to listOf(
   "bleeding", "hemorrhage", "haemorrhage", "choking", "unconscious", "not breathing",
   "cpr", "seizure", "chest pain", "stroke", "anaphylaxis", "allergic reaction",
   "poison", "poisoning", "overdose", "venom", "snake bite", "snakebite", "spider bite",
   "burn", "severe burn", "hypothermia", "heatstroke", "drowning", "fracture",
   "concussion", "tourniquet", "first aid", "medicine", "medication", "dosage",
   "fever", "infection", "dehydration", "rash", "bite", "sting", "pill", "tablet",
   "medical", "health", "injury", "wound", "sick"
  ),
  PreparednessDomain.WATER to listOf(
   "water", "purify", "boil", "water safety", "drinking water", "filter", "filtration",
   "contaminated", "sewage"
  ),
  PreparednessDomain.FOOD to listOf(
   "food", "spoiled", "botulism", "preserve", "canning", "mushroom", "fungus",
   "berry", "berries", "edible", "safe to eat", "ration", "cook", "cooking", "crop", "garden"
  ),
  PreparednessDomain.POWER to listOf(
   "power", "generator", "fuel", "propane", "battery", "batteries", "battery acid",
   "electrical", "electrocution", "electric shock", "solar", "outage", "blackout",
   "torch", "flashlight", "lamp", "charger"
  ),
  PreparednessDomain.COMMUNICATIONS to listOf(
   "radio", "communication", "communications", "signal", "antenna", "vhf", "uhf",
   "satellite", "phone", "contact plan"
  ),
  PreparednessDomain.SHELTER to listOf(
   "shelter", "tent", "tarp", "blanket", "sleeping bag", "warmth", "insulation",
   "cold", "structural collapse", "roof", "building"
  ),
  PreparednessDomain.NAVIGATION to listOf(
   "map", "maps", "compass", "navigation", "navigate", "gps", "route", "trail",
   "direction", "bearings"
  ),
  PreparednessDomain.HOUSEHOLD to listOf(
   "hygiene", "sanitation", "soap", "toilet", "bleach", "disinfect", "waste", "cleaning", "laundry"
  ),
  PreparednessDomain.SAFETY to listOf(
   "emergency", "gas leak", "carbon monoxide", "wildfire", "bushfire", "fire",
   "flood", "storm", "cyclone", "hurricane", "earthquake", "evacuate", "evacuation",
   "chemical", "hazard", "prepare", "preparedness", "plan", "kit", "supplies",
   "checklist", "snake", "spider", "plant", "insect", "liquid"
  )
 )

 fun interpret(rawQuestion: String, configuredRegion: String = "Global"): QueryInterpretation {
  val normalizedQuestion = EmergencyPlanRules.cleanField(rawQuestion, 2000)
  val region = EmergencyPlanRules.cleanField(configuredRegion, 120).ifBlank { "Global" }
  val lower = normalizedQuestion.lowercase()
  val entities = QuestionRetriever.tokens(normalizedQuestion)

  val isIdentification = containsAny(lower, identificationPhrases) && containsAny(lower, identificationSubjects)
  val riskLevel = when {
   isIdentification || containsAny(lower, highRiskCues) -> QueryRiskLevel.HIGH
   containsAny(lower, elevatedRiskCues) -> QueryRiskLevel.ELEVATED
   else -> QueryRiskLevel.STANDARD
  }
  val urgency = when {
   normalizedQuestion.isBlank() -> QueryUrgency.UNKNOWN
   riskLevel == QueryRiskLevel.HIGH && containsAny(lower, immediateCues) -> QueryUrgency.IMMEDIATE
   riskLevel == QueryRiskLevel.HIGH || riskLevel == QueryRiskLevel.ELEVATED -> QueryUrgency.SOON
   else -> QueryUrgency.ROUTINE
  }
  val intent = when {
   isIdentification -> QueryIntent.IDENTIFICATION
   urgency == QueryUrgency.IMMEDIATE -> QueryIntent.EMERGENCY_TRIAGE
   containsAny(lower, planningCues) -> QueryIntent.PLANNING
   containsAny(lower, troubleshootCues) -> QueryIntent.TROUBLESHOOT
   containsAny(lower, procedureCues) -> QueryIntent.PROCEDURE
   else -> QueryIntent.REFERENCE
  }
  val domain = domainRules.firstOrNull { (_, cues) -> containsAny(lower, cues) }?.first

  val requestedOutcome = when (intent) {
   QueryIntent.EMERGENCY_TRIAGE -> "Immediate safety guidance and escalation options"
   QueryIntent.IDENTIFICATION -> "Identification check (requires qualified or visual verification, not text alone)"
   QueryIntent.PLANNING -> "Preparedness planning and resource steps"
   QueryIntent.TROUBLESHOOT -> "Diagnostic and repair steps"
   QueryIntent.PROCEDURE -> "Step-by-step procedural guidance"
   QueryIntent.REFERENCE -> "Factual reference summary from installed library excerpts"
  }

  val emergencyNumber = emergencyNumberLabel(region)
  val safetyGuidance = if (riskLevel == QueryRiskLevel.HIGH) {
   "High-risk topic detected. In immediate danger call $emergencyNumber or seek qualified medical or emergency help. " +
    "Do not delay urgent care for an unverified local draft, and do not rely on text alone for diagnosis or organism/hazard identification."
  } else null

  val missingFacts = buildList {
   if (riskLevel == QueryRiskLevel.HIGH) {
    add("Confirm immediate danger, timing, and whether emergency services ($emergencyNumber) are reachable.")
   }
   if (intent == QueryIntent.IDENTIFICATION) {
    add("ARK cannot reliably identify plants, mushrooms, animals, rashes or chemicals from text alone.")
   }
   if (region == "Global" && (riskLevel != QueryRiskLevel.STANDARD || domain == PreparednessDomain.SAFETY || domain == PreparednessDomain.MEDICAL)) {
    add("Region is set to Global — set your region for local emergency numbers and regional sources.")
   }
  }

  val uncertainty = buildList {
   add("Query classification is deterministic keyword triage, not clinical or specialist assessment.")
   if (region == "Global") {
    add("Region is unset (Global); local emergency guidance may differ.")
   }
  }

  return QueryInterpretation(
   normalizedQuestion = normalizedQuestion,
   intent = intent,
   domain = domain,
   urgency = urgency,
   riskLevel = riskLevel,
   configuredRegion = region,
   entities = entities,
   requestedOutcome = requestedOutcome,
   missingFacts = missingFacts,
   safetyGuidance = safetyGuidance,
   clarificationNeeded = missingFacts.isNotEmpty(),
   uncertainty = uncertainty
  )
 }

 private fun containsAny(text: String, phrases: List<String>): Boolean =
  text.isNotBlank() && phrases.any { phrase -> phraseRegex(phrase).containsMatchIn(text) }

 private val regexCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()

 private fun phraseRegex(phrase: String): Regex =
  regexCache.getOrPut(phrase) {
   Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(phrase) + "(?![\\p{L}\\p{N}])")
  }
}
