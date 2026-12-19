package org.dialectik.ark

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject

data class KiwixDownloadTask(
    val id:Long,
    val packageId:String,
    val title:String,
    val expectedBytes:Long?,
    val checksumUrl:String?,
    val verifiedSha256:String?,
    val expectedSha256:String?=null
) {
    internal val verifiedFingerprint:ArchiveFingerprint?
        get()=if(expectedBytes!=null && verifiedSha256!=null) ArchiveFingerprint(expectedBytes,verifiedSha256) else null
    val verified:Boolean get()=verifiedFingerprint!=null
}

data class KiwixDownloadProgress(val label:String,val complete:Boolean)

class KiwixDownloadQueue(private val context:Context) {
    private val prefs=context.getSharedPreferences("kiwix_downloads",Context.MODE_PRIVATE)
    private val manager=context.getSystemService(DownloadManager::class.java)

    fun enqueue(entry:KiwixCatalogEntry):KiwixDownloadTask {
        require(entry.metalinkUrl==null && java.net.URI(entry.downloadUrl).path.endsWith(".zim"))
        val filename=java.net.URI(entry.downloadUrl).path.substringAfterLast('/').ifBlank { "knowledge.zim" }.replace(Regex("[^A-Za-z0-9._-]"),"_")
        val request=DownloadManager.Request(Uri.parse(entry.downloadUrl))
            .setTitle(entry.title)
            .setDescription("ARK knowledge package")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context,Environment.DIRECTORY_DOWNLOADS,java.util.UUID.randomUUID().toString()+"-"+filename)
        val id=manager.enqueue(request)
        val task=KiwixDownloadTask(id,entry.packageId,entry.title,entry.bytes,entry.checksumUrl,null,entry.expectedSha256)
        val list=JSONArray(prefs.getString("tasks","[]") ?: "[]")
        list.put(task.toJson())
        prefs.edit().putString("tasks",list.toString()).apply()
        return task
    }

    fun tasks():List<KiwixDownloadTask> {
        val list=runCatching { JSONArray(prefs.getString("tasks","[]") ?: "[]") }.getOrElse { JSONArray() }
        return (0 until list.length()).mapNotNull { i -> list.optJSONObject(i)?.toTask() }
    }

    fun markVerified(id:Long,sha256:String) {
        val updated=JSONArray()
        tasks().forEach { task -> updated.put((if(task.id==id) task.copy(verifiedSha256=sha256.lowercase()) else task).toJson()) }
        prefs.edit().putString("tasks",updated.toString()).apply()
    }

    fun discard(id:Long) {
        manager.remove(id)
        val updated=JSONArray()
        tasks().filterNot { it.id==id }.forEach { updated.put(it.toJson()) }
        prefs.edit().putString("tasks",updated.toString()).apply()
    }

    fun progress(task:KiwixDownloadTask):KiwixDownloadProgress {
        manager.query(DownloadManager.Query().setFilterById(task.id)).use { cursor ->
            if(!cursor.moveToFirst()) return KiwixDownloadProgress("Download record is unavailable.",false)
            val status=cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val soFar=cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total=cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            return when(status) {
                DownloadManager.STATUS_SUCCESSFUL -> KiwixDownloadProgress("Downloaded.",true)
                DownloadManager.STATUS_FAILED -> KiwixDownloadProgress("Download failed.",false)
                DownloadManager.STATUS_PAUSED -> KiwixDownloadProgress("Download paused.",false)
                else -> KiwixDownloadProgress(if(total>0) "Downloading "+(soFar*100/total)+"%" else "Download queued.",false)
            }
        }
    }

    fun completedUri(task:KiwixDownloadTask):Uri? =
        if(progress(task).complete) manager.getUriForDownloadedFile(task.id) else null

    private fun KiwixDownloadTask.toJson()=JSONObject().put("id",id).put("packageId",packageId).put("title",title)
        .put("expectedBytes",expectedBytes).put("checksumUrl",checksumUrl).put("verifiedSha256",verifiedSha256).put("expectedSha256",expectedSha256)
    private fun JSONObject.toTask():KiwixDownloadTask? {
        val id=optLong("id",-1); val title=optString("title")
        return KiwixDownloadTask(id,optString("packageId"),title,
            if(has("expectedBytes")) optLong("expectedBytes").takeIf { it>0 } else null,
            optString("checksumUrl").takeIf { it.isNotBlank() },optString("verifiedSha256").takeIf { it.matches(Regex("[0-9a-f]{64}")) },
            optString("expectedSha256").takeIf { it.matches(Regex("[0-9a-f]{64}")) }
        ).takeIf { it.id>=0 && it.title.isNotBlank() }
    }
}

