package org.dialectik.ark

enum class ReadinessArea(val label:String) {
    WATER("Water"), FOOD("Food"), SHELTER("Shelter"), HEALTH("Health"),
    POWER("Power"), COMMUNICATIONS("Communication"), KNOWLEDGE("Knowledge")
}

data class ScenarioProfile(
    val id:String,
    val title:String,
    val description:String,
    val priority:List<ReadinessArea>
)

enum class PackageAvailability { AVAILABLE, PLANNED }

data class KnowledgePackage(
    val id:String,
    val title:String,
    val description:String,
    val areas:Set<ReadinessArea>,
    val estimatedBytes:Long?,
    val sourceUrl:String?,
    val availability:PackageAvailability
)

data class PackageRecommendation(
    val packageId:String,
    val title:String,
    val reason:String,
    val estimatedBytes:Long?,
    val availability:PackageAvailability,
    /** Highest-ranked area this package supports, or null when it matches no ranked area. */
    val matchedArea:ReadinessArea?=null,
    /** True when [matchedArea] came from the user's own priority list. */
    val matchedByUserPriority:Boolean=false
)

data class PreparationPlan(
    val profile:ScenarioProfile,
    val recommendations:List<PackageRecommendation>,
    /** Ranking order actually applied: user priorities first, then the situation order. */
    val effectivePriorities:List<ReadinessArea> = profile.priority,
    /** True only when the user recorded an explicit priority list. */
    val usesExplicitPriorities:Boolean=false,
    /**
     * Configured profile region, carried as context only. Readiness
     * packages have no region applicability metadata, so the region
     * never changes ranking and implies nothing about a package.
     */
    val configuredRegion:String="Global",
    /** Plain-language account of why the packages are in this order. */
    val rankingExplanation:String=""
) {
    val knownDownloadBytes:Long = recommendations.mapNotNull { it.estimatedBytes }.sum()
    val needsNetwork:Boolean get() = recommendations.any { it.availability==PackageAvailability.AVAILABLE }
    val missingPlannedContent:Boolean get() = recommendations.any { it.availability==PackageAvailability.PLANNED }
}

object ReadinessCatalog {
    val profiles=listOf(
        ScenarioProfile("general","Everyday readiness","A practical all-round starting point.",listOf(ReadinessArea.WATER,ReadinessArea.FOOD,ReadinessArea.HEALTH,ReadinessArea.KNOWLEDGE)),
        ScenarioProfile("urban-outage","Urban outage","For a disrupted home, building or neighbourhood.",listOf(ReadinessArea.POWER,ReadinessArea.WATER,ReadinessArea.COMMUNICATIONS,ReadinessArea.FOOD)),
        ScenarioProfile("remote","Remote or off-grid","For distance, limited services and self-reliance.",listOf(ReadinessArea.WATER,ReadinessArea.SHELTER,ReadinessArea.POWER,ReadinessArea.HEALTH)),
        ScenarioProfile("severe-weather","Severe weather","For heat, storms, flooding, fire weather or cold.",listOf(ReadinessArea.SHELTER,ReadinessArea.WATER,ReadinessArea.POWER,ReadinessArea.COMMUNICATIONS))
    )
    val packages=listOf(
        KnowledgePackage("kiwix.wikipedia.en","Wikipedia offline","Kiwix-compatible English Wikipedia reference archive.",setOf(ReadinessArea.KNOWLEDGE),127_000_000_000L,"https://library.kiwix.org/",PackageAvailability.AVAILABLE),
        KnowledgePackage("ark.emergency.core","Core emergency guidance","Reviewed essential guidance for immediate practical needs.",setOf(ReadinessArea.WATER,ReadinessArea.FOOD,ReadinessArea.HEALTH,ReadinessArea.SHELTER),null,null,PackageAvailability.PLANNED),
        KnowledgePackage("ark.power.comms","Power and communications","Offline practical references for lighting, charging, radio and household continuity.",setOf(ReadinessArea.POWER,ReadinessArea.COMMUNICATIONS),null,null,PackageAvailability.PLANNED),
        KnowledgePackage("ark.local-skills","Local skills and repair","Maintenance, growing, repair and practical household skills.",setOf(ReadinessArea.FOOD,ReadinessArea.SHELTER,ReadinessArea.POWER),null,null,PackageAvailability.PLANNED)
    )
    fun profile(id:String)=profiles.firstOrNull { it.id==id } ?: profiles.first()
}

object ReadinessEngine {
    /**
     * Builds the plan for [profile] (the user's chosen situation),
     * excluding packages whose family is already installed.
     *
     * Ranking: when [domainPriorities] is non-empty it is the user's
     * explicit order and governs first (then the situation order for
     * areas not listed). When it is empty the situation order applies
     * unchanged, with the existing Wikipedia lead kept. Ties on the
     * same highest-ranked area keep alphabetical title order, then
     * package ID, so the result is fully deterministic.
     *
     * [configuredRegion] is context only: [KnowledgePackage] carries
     * no region applicability, so no package-region match is invented
     * and the region never changes ordering. Neither a priority nor a
     * region match implies availability, installed state, publisher
     * verification or readiness; [PackageAvailability] is passed
     * through from the catalogue unchanged.
     */
    fun plan(
        profile:ScenarioProfile,
        installed:Set<String>,
        domainPriorities:List<ReadinessArea> = emptyList(),
        configuredRegion:String="Global"
    ):PreparationPlan {
        fun isInstalled(pkg:KnowledgePackage):Boolean=installed.any { id ->
            KnowledgeIdentity.matchesFamily(id,pkg.id)
        }
        val userPriorities=UserProfileRules.sanitizedPriorities(domainPriorities)
        val explicit=userPriorities.isNotEmpty()
        val effective=UserProfileRules.resolvedPriorities(profile.priority,userPriorities)
        val region=configuredRegion.trim().takeIf { it.isNotBlank() } ?: "Global"
        fun rankOf(item:KnowledgePackage):Int=
            effective.indexOfFirst { area -> area in item.areas }.let { if(it<0) Int.MAX_VALUE else it }
        val ranked=ReadinessCatalog.packages.filterNot { isInstalled(it) }.sortedWith(
            if(explicit) {
                compareBy<KnowledgePackage> { rankOf(it) }
                    .thenBy { it.title }
                    .thenBy { it.id }
            } else {
                // Long-standing default: Wikipedia leads, then situation order.
                compareBy<KnowledgePackage> { if(it.id=="kiwix.wikipedia.en") 0 else 1 }
                    .thenBy { rankOf(it) }
                    .thenBy { it.title }
                    .thenBy { it.id }
            }
        )
        val remaining=effective.drop(userPriorities.size)
        val orderSummary=if(explicit) {
            "Ordered by your priorities first ("+userPriorities.joinToString(", "){it.label} + ")" +
                (if(remaining.isEmpty()) "" else ", then the remaining "+profile.title+" order ("+
                    remaining.joinToString(", "){it.label} + ")")
        } else {
            "Ordered by the "+profile.title+" situation ("+profile.priority.joinToString(", "){it.label} +
                "), with Wikipedia leading as the existing starting point; you have set no " +
                "priorities of your own, so nothing was inferred"
        }
        val explanation=orderSummary+". Packages tied on the same highest-ranked area keep " +
            "alphabetical title order. Your configured region is "+region+": context only — " +
            "readiness packages list no region applicability, so the region does not change " +
            "this order and does not imply a package is available, installed, " +
            "publisher-verified, or that you are ready."
        return PreparationPlan(profile,ranked.map { item ->
            val matching=effective.firstOrNull { it in item.areas }
            val byUser=matching!=null && matching in userPriorities
            val reason=when {
                matching==null -> "Useful general coverage."
                byUser -> "Supports "+matching.label.lowercase()+" — your priority for "+profile.title.lowercase()+"."
                explicit -> "Supports "+matching.label.lowercase()+" — follows your priorities in the "+profile.title.lowercase()+" order."
                else -> "Supports "+matching.label.lowercase()+" for "+profile.title.lowercase()+"."
            }
            PackageRecommendation(item.id,item.title,reason,item.estimatedBytes,item.availability,matching,byUser)
        },effective,explicit,region,explanation)
    }
}
