package org.dialectik.ark

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray

internal data class ArkReleaseAsset(val tag:String,val name:String,val url:String,val size:Long)
internal data class ArkUpdate(val versionCode:Int,val url:String)
internal sealed interface ArkUpdateStatus {
 data class Available(val update:ArkUpdate):ArkUpdateStatus
 data object DifferentSigner:ArkUpdateStatus
 data object Current:ArkUpdateStatus
 data object NoPublishedBuild:ArkUpdateStatus
}

private const val RELEASE_REPOSITORY="dialectik144/ARK"
private val apkName=Regex("ARK-([1-9][0-9]*)-([0-9a-f]{64})\\.apk")

internal fun selectArkUpdate(assets:List<ArkReleaseAsset>,installedVersion:Int,signer:String):ArkUpdateStatus {
 val valid=assets.mapNotNull { asset ->
  val match=apkName.matchEntire(asset.name) ?: return@mapNotNull null
  val version=match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
  if(asset.tag!="ark-apk-"+version || asset.size<=0 ||
     asset.url!="https://github.com/"+RELEASE_REPOSITORY+"/releases/download/"+asset.tag+"/"+asset.name) return@mapNotNull null
  Triple(version,match.groupValues[2],asset.url)
 }
 if(valid.isEmpty()) return ArkUpdateStatus.NoPublishedBuild
 val newer=valid.filter { it.first>installedVersion }
 val compatible=newer.filter { it.second==signer }.maxByOrNull { it.first }
 return when {
  compatible!=null -> ArkUpdateStatus.Available(ArkUpdate(compatible.first,compatible.third))
  newer.isNotEmpty() -> ArkUpdateStatus.DifferentSigner
  else -> ArkUpdateStatus.Current
 }
}

internal object ArkAppUpdates {
 fun check(installedVersion:Int,signer:String):ArkUpdateStatus {
  val url=URL("https://api.github.com/repos/"+RELEASE_REPOSITORY+"/releases?per_page=30")
  val connection=(url.openConnection() as HttpURLConnection).apply {
   connectTimeout=10_000
   readTimeout=15_000
   instanceFollowRedirects=false
   setRequestProperty("Accept","application/vnd.github+json")
  }
  try {
   val status=connection.responseCode
   check(status==200) { "GitHub update check returned HTTP "+status+"." }
   val releases=JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
   val assets=buildList {
    for(i in 0 until releases.length()) {
     val release=releases.optJSONObject(i) ?: continue
     if(release.optBoolean("draft")) continue
     val tag=release.optString("tag_name")
     val listed=release.optJSONArray("assets") ?: continue
     for(j in 0 until listed.length()) {
      val asset=listed.optJSONObject(j) ?: continue
      if(asset.optString("state")!="uploaded") continue
      add(ArkReleaseAsset(tag,asset.optString("name"),asset.optString("browser_download_url"),asset.optLong("size")))
     }
    }
   }
   return selectArkUpdate(assets,installedVersion,signer)
  } finally { connection.disconnect() }
 }
}
