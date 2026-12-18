package org.dialectik.ark

enum class LocalModelTier(
    val title:String,
    val description:String,
    val downloadBytes:Long,
    val minimumAvailableRamBytes:Long,
    val minimumApi:Int = 26,
    val supportedAbis:Set<String> = setOf("arm64-v8a")
) {
    LIGHT("Lightweight offline helper","Short explanations and simple organisation on smaller devices.",1_800_000_000L,2_000_000_000L),
    BALANCED("Balanced offline helper","More capable everyday synthesis when enough space and memory are available.",4_200_000_000L,3_500_000_000L),
    EXTENDED("Expanded offline helper","For longer local synthesis on high-capacity devices.",7_500_000_000L,6_000_000_000L)
}

enum class ModelPreference { QUALITY, SPEED, EFFICIENCY, STORAGE, CONTEXT }

data class DeviceProfile(
    val totalMemoryBytes:Long?,
    val availableMemoryBytes:Long?,
    val availableStorageBytes:Long?,
    val supportedAbis:List<String>,
    val apiLevel:Int
) {
    fun summary():String {
        val ram=totalMemoryBytes?.let { format(it)+" memory" } ?: "memory not reported"
        val storage=availableStorageBytes?.let { format(it)+" free app storage" } ?: "free storage not reported"
        return "This device: "+ram+" • "+storage+" • Android "+apiLevel
    }
    private fun format(bytes:Long):String {
        val gb=bytes/1_000_000_000.0
        return if(gb>=1) java.lang.String.format(java.util.Locale.US,"%.1f GB",gb) else (bytes/1_000_000).toString()+" MB"
    }
}

data class LocalModelPlan(
    val recommended:LocalModelTier?,
    val eligible:List<LocalModelTier>,
    val ineligibleReasons:Map<LocalModelTier,List<String>>,
    val preference:ModelPreference?
) {
    val compatible:List<LocalModelTier> get()=eligible
    val unavailable:List<LocalModelTier> get()=ineligibleReasons.keys.toList()
}

object LocalModelPlanner {
    private const val STORAGE_MARGIN=500_000_000L
    fun plan(device:DeviceProfile,preference:ModelPreference?=null):LocalModelPlan {
        val reasons=LocalModelTier.entries.associateWith { tier -> buildList {
            val ram=device.availableMemoryBytes
            if(ram==null) add("Available memory could not be measured")
            else if(ram<tier.minimumAvailableRamBytes) add("Not enough currently available memory")
            val storage=device.availableStorageBytes
            if(storage==null) add("Free storage could not be measured")
            else if(storage<tier.downloadBytes+STORAGE_MARGIN) add("Not enough free storage including working margin")
            if(device.apiLevel<tier.minimumApi) add("Android version is too old")
            if(device.supportedAbis.none { it in tier.supportedAbis }) add("Processor interface is not supported")
        } }
        val eligible=LocalModelTier.entries.filter { reasons.getValue(it).isEmpty() }
        val recommended=when(preference) {
            null -> null
            ModelPreference.QUALITY,ModelPreference.CONTEXT -> eligible.maxByOrNull { it.downloadBytes }
            ModelPreference.SPEED,ModelPreference.EFFICIENCY,ModelPreference.STORAGE -> eligible.minByOrNull { it.downloadBytes }
        }
        return LocalModelPlan(recommended,eligible,reasons.filterValues { it.isNotEmpty() },preference)
    }
}

object DeviceProfileCollector {
    fun collect(context:android.content.Context):DeviceProfile {
        val activityManager=context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val memory=android.app.ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
        val free=runCatching { android.os.StatFs(context.filesDir.path).availableBytes }.getOrNull()
        return DeviceProfile(memory.totalMem,memory.availMem,free,android.os.Build.SUPPORTED_ABIS.toList(),android.os.Build.VERSION.SDK_INT)
    }
}

data class AssistantArchiveReference(val name:String,val packageId:String?,val integrity:String)
data class AssistantArchiveCandidate(val name:String,val packageId:String?,val integrityState:String)
data class AssistantResourceCandidate(val name:String,val quantity:Double,val unit:String)

data class AssistantScope(
    val includeSituation:Boolean=true,
    val includeKnowledgeReferences:Boolean=true,
    val includeResourceInventory:Boolean=false
) {
    fun summary():String = listOfNotNull(
        "situation".takeIf { includeSituation },
        "knowledge".takeIf { includeKnowledgeReferences },
        "resources".takeIf { includeResourceInventory }
    ).joinToString(", ").ifBlank { "nothing selected" }
}

data class AssistantContextPacket(
    val situation:String?,
    val archives:List<AssistantArchiveReference>,
    val resources:List<AssistantResourceCandidate>
) {
    fun displayText():String {
        val situationText=situation ?: "Not included."
        val sources=if(archives.isEmpty()) "Not included or no local knowledge archives are registered." else archives.joinToString("\n") {
            "• "+it.name+(it.packageId?.let { id -> " ("+id+")" } ?: "")+" — "+it.integrity
        }
        val resourceText=if(resources.isEmpty()) "Not included or no resources saved." else resources.joinToString("\n") {
            "• "+it.name+": "+it.quantity+" "+it.unit
        }
        return "Included if you later enable a local assistant:\n\nSituation: "+situationText+"\n\nKnowledge references:\n"+sources+"\n\nResource inventory:\n"+resourceText+"\n\nFile locations, downloads and other personal data are not included in this preview."
    }
}

object AssistantContextBuilder {
    fun build(
        profile:ScenarioProfile,
        archives:List<AssistantArchiveCandidate>,
        resources:List<AssistantResourceCandidate> = emptyList(),
        scope:AssistantScope = AssistantScope()
    ):AssistantContextPacket = AssistantContextPacket(
        if(scope.includeSituation) profile.title else null,
        if(scope.includeKnowledgeReferences) archives.map {
            AssistantArchiveReference(
                it.name,
                it.packageId,
                when(it.integrityState) {
                    "publisher-verified" -> "publisher verified"
                    "publisher-hash-unavailable" -> "publisher hash unavailable"
                    else -> "not verified"
                }
            )
        } else emptyList(),
        if(scope.includeResourceInventory) resources else emptyList()
    )
}
