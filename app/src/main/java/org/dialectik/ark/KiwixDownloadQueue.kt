package org.dialectik.ark

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject

data class KiwixDownloadTask(val id:Long,val packageId:String,val title:String)

data class KiwixDownloadProgress(val label:String,val complete:Boolean)

class KiwixDownloadQueue(private val context:Context) {
    private val prefs=context.getSharedPreferences("kiwix_downloads",Context.MODE_PRIVATE)
    private val manager=context.getSystemService(DownloadManager::class.java)

    fun enqueue(entry:KiwixCatalogEntry):KiwixDownloadTask {
        val filename=entry.downloadUrl.substringAfterLast('/').ifBlank { "knowledge.zim" }.replace(Regex("[^A-Za-z0-9._-]"),"_")
        val request=DownloadManager.Request(Uri.parse(entry.downloadUrl))
            .setTitle(entry.title)
            .setDescription("ARK knowledge package")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context,Environment.DIRECTORY_DOWNLOADS,filename)
        val id=manager.enqueue(request)
        val task=KiwixDownloadTask(id,"kiwix.wikipedia.en",entry.title)
        val list=JSONArray(prefs.getString("tasks","[]") ?: "[]")
        list.put(JSONObject().put("id",id).put("packageId",task.packageId).put("title",task.title))
        prefs.edit().putString("tasks",list.toString()).apply()
        return task
    }

    fun tasks():List<KiwixDownloadTask> {
        val list=runCatching { JSONArray(prefs.getString("tasks","[]") ?: "[]") }.getOrElse { JSONArray() }
        return (0 until list.length()).mapNotNull { i ->
            val item=list.optJSONObject(i) ?: return@mapNotNull null
            KiwixDownloadTask(item.optLong("id",-1),item.optString("packageId"),item.optString("title")).takeIf { it.id>=0 && it.title.isNotBlank() }
        }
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
}
