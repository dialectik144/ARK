package org.dialectik.ark

enum class LocalModelTier(
    val title:String,
    val description:String,
    val downloadBytes:Long,
    val minimumRamBytes:Long
) {
    LIGHT("Lightweight offline helper","Short explanations and simple organisation on smaller devices.",1_800_000_000L,4_000_000_000L),
    BALANCED("Balanced offline helper","More capable everyday synthesis when enough space and memory are available.",4_200_000_000L,6_000_000_000L),
    EXTENDED("Expanded offline helper","For longer local synthesis on high-capacity devices.",7_500_000_000L,10_000_000_000L)
}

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
    val compatible:List<LocalModelTier>,
    val unavailable:List<LocalModelTier>
)

object LocalModelPlanner {
    fun plan(device:DeviceProfile):LocalModelPlan {
        val compatible=LocalModelTier.entries.filter { tier ->
            val ram=device.totalMemoryBytes
            val storage=device.availableStorageBytes
            (ram==null || ram>=tier.minimumRamBytes) && (storage==null || storage>=tier.downloadBytes+500_000_000L)
        }
        return LocalModelPlan(compatible.maxByOrNull { it.downloadBytes },compatible,LocalModelTier.entries.filter { it !in compatible })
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
