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
 if(!revision.matches(Regex("[0-9a-f]{40}")) || !filename.endsWith(".litertlm") ||
    !filename.matches(Regex("[A-Za-z0-9._-]+"))) return null
 return "https://huggingface.co/"+repository+"/resolve/"+revision+"/"+filename+"?download=true"
}

object ModelCatalogClient {
 private data class Candidate(val repository:String,val filename:String,val title:String,val description:String,val recommended:Boolean)
 private val candidates=listOf(
  Candidate(
   "litert-community/SmolLM2-1.7B-Instruct",
   "SmolLM2-1_7B-Instruct_dynamic_wi8_afp32.litertlm",
   "Balanced offline AI",
   "A compact instruction model packaged for LiteRT-LM. Good starting point for phones with enough storage.",
   true
  )
 )
 fun recommended():List<ModelCatalogEntry> = candidates.mapNotNull(::resolve)
 private fun resolve(candidate:Candidate):ModelCatalogEntry? {
  val api=URL("https://huggingface.co/api/models/"+candidate.repository+"?blobs=true")
  val connection=(api.openConnection() as HttpURLConnection).apply {
   connectTimeout=15_000;readTimeout=30_000;instanceFollowRedirects=false
   setRequestProperty("Accept","application/json")
  }
  try {
   require(connection.responseCode==200) { "Model catalogue returned HTTP "+connection.responseCode }
   val json=JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
   val revision=json.optString("sha")
   val downloadUrl=modelDownloadUrl(candidate.repository,revision,candidate.filename) ?: return null
   val siblings=json.optJSONArray("siblings") ?: return null
   var bytes=-1L;var sha:String?=null
   for(i in 0 until siblings.length()) {
    val file=siblings.optJSONObject(i) ?: continue
    if(file.optString("rfilename")!=candidate.filename) continue
    val lfs=file.optJSONObject("lfs")
    bytes=lfs?.optLong("size",-1) ?: file.optLong("size",-1)
    sha=lfs?.optString("sha256")?.lowercase()
    break
   }
   if(bytes<=0 || sha?.matches(Regex("[0-9a-f]{64}"))!=true) return null
   return ModelCatalogEntry(
    candidate.repository+"/"+candidate.filename,candidate.title,candidate.description,candidate.repository,candidate.filename,
    bytes,sha,downloadUrl,candidate.recommended
   )
  } finally { connection.disconnect() }
 }
}

