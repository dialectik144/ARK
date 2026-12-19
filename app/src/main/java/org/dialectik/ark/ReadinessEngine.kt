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
    val availability:PackageAvailability
)

data class PreparationPlan(
    val profile:ScenarioProfile,
    val recommendations:List<PackageRecommendation>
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
    fun plan(profile:ScenarioProfile, installed:Set<String>):PreparationPlan {
        fun isInstalled(pkg:KnowledgePackage):Boolean=installed.any { id ->
            id==pkg.id || (pkg.id=="kiwix.wikipedia.en" && id.startsWith("kiwix.wikipedia_"))
        }
        val ranked=ReadinessCatalog.packages.filterNot { isInstalled(it) }.sortedWith(
            compareBy<KnowledgePackage> { if(it.id=="kiwix.wikipedia.en") 0 else 1 }
                .thenBy { profile.priority.indexOfFirst { area -> area in it.areas }.let { if(it<0) Int.MAX_VALUE else it } }
                .thenBy { it.title }
        )
        return PreparationPlan(profile,ranked.map { item ->
            val matching=profile.priority.firstOrNull { it in item.areas }
            PackageRecommendation(item.id,item.title,
                if(matching==null) "Useful general coverage." else "Supports "+matching.label.lowercase()+" for "+profile.title.lowercase()+".",
                item.estimatedBytes,item.availability)
        })
    }
}
