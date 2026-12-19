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
  val api=URL("https://huggingface.co/api/models/"+candidate.repository)
  val connection=(api.openConnection() as HttpURLConnection).apply {
   connectTimeout=15_000;readTimeout=30_000;instanceFollowRedirects=false
   setRequestProperty("Accept","application/json")
  }
  try {
   if(connection.responseCode!=200) return null
   val json=JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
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
    bytes,sha,"https://huggingface.co/"+candidate.repository+"/resolve/main/"+candidate.filename+"?download=true",candidate.recommended
   )
  } finally { connection.disconnect() }
 }
}
