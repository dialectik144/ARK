package org.dialectik.ark

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject

data class ModelDownloadTask(val id:Long,val title:String,val filename:String,val bytes:Long,val sha256:String)
enum class ModelDownloadState { QUEUED, RUNNING, PAUSED, COMPLETE, FAILED, UNAVAILABLE }
data class ModelDownloadProgress(
 val label:String,
 val state:ModelDownloadState
) {
 val complete:Boolean get()=state==ModelDownloadState.COMPLETE
 val pending:Boolean get()=state in setOf(ModelDownloadState.QUEUED,ModelDownloadState.RUNNING,ModelDownloadState.PAUSED)
}

class ModelDownloadQueue(private val context:Context) {
 private val prefs=context.getSharedPreferences("model_downloads",Context.MODE_PRIVATE)
 private val manager=context.getSystemService(DownloadManager::class.java)
 fun enqueue(entry:ModelCatalogEntry):ModelDownloadTask {
  require(modelDownloadUrlAllowed(entry.downloadUrl)) { "Model download requires a pinned Hugging Face publisher link." }
  require(entry.bytes>0 && entry.sha256.matches(Regex("[0-9a-f]{64}")))
  val request=DownloadManager.Request(Uri.parse(entry.downloadUrl))
   .setTitle(entry.title).setDescription("ARK offline AI model")
   .addRequestHeader("Accept-Encoding","identity")
   .setMimeType("application/octet-stream")
   .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
   .setDestinationInExternalFilesDir(context,Environment.DIRECTORY_DOWNLOADS,java.util.UUID.randomUUID().toString()+"-"+entry.filename)
  val task=ModelDownloadTask(manager.enqueue(request),entry.title,entry.filename,entry.bytes,entry.sha256)
  val list=JSONArray(prefs.getString("tasks","[]") ?: "[]");list.put(task.toJson())
  prefs.edit().putString("tasks",list.toString()).commit();return task
 }
 fun tasks():List<ModelDownloadTask> {
  val list=runCatching { JSONArray(prefs.getString("tasks","[]") ?: "[]") }.getOrElse { JSONArray() }
  return (0 until list.length()).mapNotNull { list.optJSONObject(it)?.toTask() }
 }
 fun remove(id:Long) {
  manager.remove(id)
  val list=JSONArray();tasks().filterNot { it.id==id }.forEach { list.put(it.toJson()) }
  prefs.edit().putString("tasks",list.toString()).commit()
 }
 fun progress(task:ModelDownloadTask):ModelDownloadProgress {
  manager.query(DownloadManager.Query().setFilterById(task.id)).use { c ->
   if(!c.moveToFirst()) return ModelDownloadProgress("Download record unavailable.",ModelDownloadState.UNAVAILABLE)
   val status=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
   val soFar=c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
   val total=c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
   val reason=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
   return when(status) {
    DownloadManager.STATUS_SUCCESSFUL -> ModelDownloadProgress("Downloaded · ready to verify and install",ModelDownloadState.COMPLETE)
    DownloadManager.STATUS_FAILED -> ModelDownloadProgress(modelDownloadFailure(reason),ModelDownloadState.FAILED)
    DownloadManager.STATUS_PAUSED -> ModelDownloadProgress(when(reason) {
      DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for a network connection."
      DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi."
      DownloadManager.PAUSED_WAITING_TO_RETRY -> "Connection interrupted · waiting to retry."
      else -> "Download paused by Android."
     },ModelDownloadState.PAUSED)
    DownloadManager.STATUS_PENDING -> ModelDownloadProgress("Download queued.",ModelDownloadState.QUEUED)
    DownloadManager.STATUS_RUNNING -> ModelDownloadProgress(
     if(total>0) "Downloading "+(soFar*100/total)+"%" else "Downloading · total size not reported.",
     ModelDownloadState.RUNNING
    )
    else -> ModelDownloadProgress("Download state unavailable (Android status "+status+").",ModelDownloadState.UNAVAILABLE)
   }
  }
 }
 fun completedUri(task:ModelDownloadTask):Uri?=if(progress(task).complete) manager.getUriForDownloadedFile(task.id) else null
 private fun ModelDownloadTask.toJson()=JSONObject().put("id",id).put("title",title).put("filename",filename).put("bytes",bytes).put("sha256",sha256)
 private fun JSONObject.toTask():ModelDownloadTask? {
  val task=ModelDownloadTask(optLong("id",-1),optString("title"),optString("filename"),optLong("bytes",-1),optString("sha256"))
  return task.takeIf { it.id>=0 && it.title.isNotBlank() && it.filename.endsWith(".litertlm",true) && it.bytes>0 && it.sha256.matches(Regex("[0-9a-f]{64}")) }
 }
}


internal fun modelDownloadFailure(reason:Int):String=when(reason) {
 DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Download failed · free up storage and try again."
 DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Download storage is unavailable · reconnect storage and try again."
 DownloadManager.ERROR_CANNOT_RESUME -> "The interrupted download could not resume · discard it and start again."
 in 400..599 -> "The model publisher returned HTTP "+reason+" · check model options again."
 else -> "Download failed (Android code "+reason+") · check your connection and try again."
}
