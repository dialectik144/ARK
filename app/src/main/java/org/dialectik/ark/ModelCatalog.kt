package org.dialectik.ark

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

data class ModelCatalogEntry(
 val id:String,
 val title:String,
 val description:String,
 val repository:String,
 val filename:String,
 val bytes:Long,
 val sha256:String,
 val downloadUrl:String,
 val recommended:Boolean
)

internal fun modelDownloadUrl(repository:String,revision:String,filename:String):String? {
 if(!repository.matches(Regex("[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+")) ||
    !revision.matches(Regex("[0-9a-f]{40}")) || !filename.endsWith(".litertlm") ||
    !filename.matches(Regex("[A-Za-z0-9._-]+"))) return null
 return "https://huggingface.co/"+repository+"/resolve/"+revision+"/"+filename+"?download=true"
}

/** The initial model URL must be the exact pinned Hugging Face publisher shape. */
internal fun modelDownloadUrlAllowed(raw:String):Boolean {
 val uri=runCatching { java.net.URI(raw) }.getOrNull() ?: return false
 if(uri.scheme!="https" || uri.host!="huggingface.co" || uri.port!=-1 || uri.userInfo!=null ||
    uri.fragment!=null || uri.rawQuery!="download=true") return false
 return uri.rawPath?.matches(Regex("/[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+/resolve/[0-9a-f]{40}/[A-Za-z0-9._-]+\\.litertlm"))==true
}

/**
 * Redirects during model source verification may leave the catalogue host for
 * a public CDN, but never downgrade transport, carry credentials, or point at
 * loopback/private/link-local targets.
 */
internal fun safeModelSourceUrl(raw:String):Boolean {
 val uri=runCatching { java.net.URI(raw) }.getOrNull() ?: return false
 if(uri.scheme!="https" || uri.userInfo!=null || uri.port !in listOf(-1,443)) return false
 val host=uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
 if(host=="localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) return false
 val literal=host.removePrefix("[").removeSuffix("]")
 val ipLiteral=literal.matches(Regex("[0-9.]+")) || host.contains(":")
 if(!ipLiteral) return true
 val address=runCatching { java.net.InetAddress.getByName(literal) }.getOrNull() ?: return false
 if(address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
    address.isSiteLocalAddress || address.isMulticastAddress) return false
 val bytes=address.address
 if(address is java.net.Inet6Address && bytes.size==16 &&
    (bytes[0].toInt() and 0xfe)==0xfc) return false
 return true
}

object ModelCatalogClient {
 private data class Candidate(val repository:String,val filename:String,val title:String,val description:String,val recommended:Boolean)
 // Real publisher artifacts. Sizes, revisions and SHA-256 values are resolved
 // from Hugging Face metadata at request time rather than hard-coded.
 private val candidates=listOf(
  Candidate(
   "litert-community/SmolLM2-135M-Instruct",
   "SmolLM2_135M_Instruct.litertlm",
   "Lightweight offline AI",
   "Small SmolLM2 model packaged for LiteRT-LM. Suits quick organisation and short replies on modest devices.",
   false
  ),
  Candidate(
   "litert-community/SmolLM2-1.7B-Instruct",
   "SmolLM2-1_7B-Instruct_dynamic_wi8_afp32.litertlm",
   "Balanced offline AI",
   "A compact instruction model packaged for LiteRT-LM. Good starting point for phones with enough storage.",
   true
  ),
  Candidate(
   "litert-community/gemma-4-E2B-it-litert-lm",
   "gemma-4-E2B-it.litertlm",
   "Expanded offline AI",
   "Gemma 4 E2B packaged for native LiteRT-LM CPU inference.",
   false
  )
 )

 data class Resolution(val entries:List<ModelCatalogEntry>, val failures:List<String>)

 /** Resolves every listed publisher artifact independently so one unavailable file does not hide the others. */
 fun resolveAvailable():Resolution {
  val results=candidates.map { candidate -> runCatching { resolve(candidate) } }
  val entries=results.mapNotNull { it.getOrNull() }
  val failures=results.mapIndexedNotNull { index,result ->
   result.exceptionOrNull()?.let { candidates[index].title+": "+(it.message ?: "publisher metadata could not be checked") }
  }
  return Resolution(entries,failures)
 }

 fun recommended():List<ModelCatalogEntry> {
  val resolution=resolveAvailable()
  if(resolution.entries.isEmpty() && resolution.failures.isNotEmpty()) error(resolution.failures.joinToString("; "))
  return resolution.entries
 }

 /** Confirms that the pinned public URL serves a LiteRT-LM bundle before queueing gigabytes. */
 fun verifyDownloadSource(entry:ModelCatalogEntry) {
  require(modelDownloadUrlAllowed(entry.downloadUrl)) { "Model download requires a pinned Hugging Face publisher link." }
  var url=URL(entry.downloadUrl)
  repeat(6) {
   require(safeModelSourceUrl(url.toString())) { "Model download redirected to an unsupported location." }
   val connection=(url.openConnection() as HttpURLConnection).apply {
    connectTimeout=15_000
    readTimeout=15_000
    instanceFollowRedirects=false
    setRequestProperty("Range","bytes=0-7")
    setRequestProperty("Accept-Encoding","identity")
   }
   try {
    when(val status=connection.responseCode) {
     301,302,303,307,308 -> {
      val location=connection.getHeaderField("Location") ?: error("The publisher returned an incomplete download link.")
      url=URL(url,location)
      require(safeModelSourceUrl(url.toString())) { "Model download redirected to an unsupported location." }
     }
     200,206 -> {
      val total=if(status==206) {
       connection.getHeaderField("Content-Range")?.let {
        Regex("bytes 0-7/([0-9]+)").matchEntire(it)?.groupValues?.get(1)?.toLongOrNull()
       }
      } else connection.getHeaderField("Content-Length")?.toLongOrNull()
      require(total==entry.bytes) { "The publisher download size does not match the catalogue." }
      val header=ByteArray(8)
      java.io.DataInputStream(connection.inputStream).use { it.readFully(header) }
      require(header.contentEquals("LITERTLM".toByteArray(Charsets.US_ASCII))) {
       "The publisher link did not return a LiteRT-LM model."
      }
      return
     }
     else -> error("The publisher could not serve the model download (HTTP "+status+").")
    }
   } finally { connection.disconnect() }
  }
  error("The publisher download redirected too many times.")
 }

 private fun resolve(candidate:Candidate):ModelCatalogEntry {
  val api=URL("https://huggingface.co/api/models/"+candidate.repository+"?blobs=true")
  val connection=(api.openConnection() as HttpURLConnection).apply {
   connectTimeout=15_000;readTimeout=30_000;instanceFollowRedirects=false
   setRequestProperty("Accept","application/json")
  }
  try {
   require(connection.responseCode==200) { "Model catalogue returned HTTP "+connection.responseCode+" for "+candidate.repository }
   val json=JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
   require(json.opt("gated")==false && !json.optBoolean("private")) {
    "This model is no longer available without a publisher account."
   }
   val revision=json.optString("sha")
   val downloadUrl=modelDownloadUrl(candidate.repository,revision,candidate.filename)
    ?: error("Publisher revision or model filename is unavailable for "+candidate.repository)
   val siblings=json.optJSONArray("siblings") ?: error("Publisher file listing is unavailable for "+candidate.repository)
   var bytes=-1L;var sha:String?=null
   for(i in 0 until siblings.length()) {
    val file=siblings.optJSONObject(i) ?: continue
    if(file.optString("rfilename")!=candidate.filename) continue
    val lfs=file.optJSONObject("lfs")
    bytes=lfs?.optLong("size",-1) ?: file.optLong("size",-1)
    sha=lfs?.optString("sha256")?.lowercase()
    break
   }
   require(bytes>0) { "Model file size is unavailable for "+candidate.filename }
   val digest=sha ?: error("Publisher SHA-256 is unavailable for "+candidate.filename)
   require(digest.matches(Regex("[0-9a-f]{64}"))) { "Publisher SHA-256 is unavailable for "+candidate.filename }
   return ModelCatalogEntry(
    candidate.repository+"/"+candidate.filename,candidate.title,candidate.description,candidate.repository,candidate.filename,
    bytes,digest,downloadUrl,candidate.recommended
   )
  } finally { connection.disconnect() }
 }
}

data class ModelCatalogOption(
 val entry:ModelCatalogEntry,
 val eligible:Boolean,
 val reason:String?,
 val recommended:Boolean,
 val notes:List<String> = emptyList()
)
data class ModelCatalogPlan(
 val options:List<ModelCatalogOption>,
 val recommended:ModelCatalogEntry?,
 val explanation:String
)

/**
 * Deterministic device compatibility and user-priority ranking over actual
 * publisher model entries. Size and storage checks use real resolved metadata.
 */
object ModelCatalogPlanner {
 private const val WORKING_MARGIN_BYTES=500_000_000L
 fun plan(entries:List<ModelCatalogEntry>,device:DeviceProfile,preference:ModelPreference?):ModelCatalogPlan {
  val options=entries.map { entry ->
   val reasons=buildList {
    if(device.apiLevel<26) add("Requires Android 8 or newer")
    if(device.supportedAbis.none { it=="arm64-v8a" || it=="x86_64" }) add("Requires a supported 64-bit Android processor")
    val storage=device.availableStorageBytes
    if(storage==null) add("Free storage could not be measured")
    else if(storage<entry.bytes*2+WORKING_MARGIN_BYTES) add("Needs room for the download and a verified installed copy")
   }
   val memoryNotes=buildList {
    val ram=device.availableMemoryBytes
    if(ram==null) add("Available memory was not measured; memory fit remains unverified until installation.")
    else if(ram<entry.bytes) add("Available memory is below this model's file size; it may not load. Memory fit is checked at installation.")
    else if(ram<entry.bytes+WORKING_MARGIN_BYTES) add("Available memory may be tight for this model; memory fit is checked at installation.")
   }
   ModelCatalogOption(entry,reasons.isEmpty(),reasons.joinToString(". ").takeIf { it.isNotBlank() },false,memoryNotes)
  }
  val eligible=options.filter { it.eligible }.map { it.entry }
  if(entries.isEmpty()) return ModelCatalogPlan(emptyList(),null,"No downloadable models are currently listed by the configured publishers.")
  if(eligible.isEmpty()) return ModelCatalogPlan(options,null,"No listed model is compatible with this device's processor, Android version and free storage.")
  if(preference==null) return ModelCatalogPlan(options,null,"Choose what matters most to rank the "+eligible.size+" compatible listed model"+(if(eligible.size==1) "" else "s")+".")
  val ranked=when(preference) {
   ModelPreference.QUALITY,ModelPreference.CONTEXT -> eligible.sortedWith(compareByDescending<ModelCatalogEntry> { it.bytes }.thenBy { it.title })
   ModelPreference.SPEED,ModelPreference.EFFICIENCY,ModelPreference.STORAGE -> eligible.sortedWith(compareBy<ModelCatalogEntry> { it.bytes }.thenBy { it.title })
  }
  val recommended=ranked.first()
  val speedEstimates=eligible.sortedBy { it.bytes }.mapIndexed { index, entry ->
   entry to when {
    eligible.size<=1 -> "No speed estimate: only one compatible file is listed, with no device benchmark."
    index==0 -> "Estimated fastest by relative file size (smaller-file heuristic; no device benchmark)."
    index==eligible.lastIndex -> "Estimated slowest by relative file size (larger-file heuristic; no device benchmark)."
    else -> "Estimated intermediate speed by relative file size (no device benchmark)."
   }
  }.toMap()
  val explanation=buildString {
   append(recommended.title).append(" is suggested for ")
   append(when(preference) {
    ModelPreference.QUALITY -> "quality: ARK has no measured model-quality benchmark, so the largest compatible listed file is shown provisionally as a size heuristic."
    ModelPreference.SPEED -> "speed: estimated from the smallest compatible listed file, assuming smaller files download and initialize sooner; no per-device speed benchmark exists."
    ModelPreference.EFFICIENCY -> "efficiency: the smallest compatible listed model uses the least file storage; battery and memory usage are not benchmarked."
    ModelPreference.STORAGE -> "storage: the smallest compatible listed model leaves the most measured free space."
    ModelPreference.CONTEXT -> "context capacity: ARK has no measured context benchmark, so the largest compatible listed file is shown provisionally as a size heuristic."
   })
   if(eligible.size==1) append(" It is also the only compatible listed model.")
   else append(" "+eligible.size+" compatible models were compared using actual publisher file sizes.")
   val ram=device.availableMemoryBytes
   if(ram==null) append(" Available device memory was not reported, so memory fit is unverified.")
   else append(" Reported available device memory was considered in the advisory notes below.")
   append(" Publisher sizes, free storage and reported device memory are measured inputs; speed, memory fit, quality and context capacity are estimates or unmeasured. ARK checks the runtime before installing and keeps a working model if replacement fails.")
  }
  val ordered=ranked.map { entry ->
   val base=options.first { it.entry==entry }
   base.copy(recommended=entry==recommended,notes=base.notes+speedEstimates.getValue(entry))
  } + options.filter { !it.eligible }
  return ModelCatalogPlan(ordered,recommended,explanation)
 }
}
