package org.dialectik.ark

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class KiwixDownloadTask(
    val id:Long,
    val packageId:String,
    val title:String,
    val expectedBytes:Long?,
    val checksumUrl:String?,
    val verifiedSha256:String?,
    val expectedSha256:String?=null,
    val bytesExact:Boolean=false,
    val downloadUrl:String?=null,
    val localPath:String?=null
) {
    internal val verifiedFingerprint:ArchiveFingerprint?
        get()=if(expectedBytes!=null && verifiedSha256!=null) ArchiveFingerprint(expectedBytes,verifiedSha256) else null
    val verified:Boolean get()=verifiedFingerprint!=null

    /** A matched publisher hash proves the measured size, so it becomes exact metadata. */
    internal fun recordVerifiedHash(sha256:String,measuredBytes:Long?):KiwixDownloadTask =
        copy(verifiedSha256=sha256.lowercase(),expectedBytes=measuredBytes ?: expectedBytes,
            bytesExact=if(measuredBytes!=null) true else bytesExact)
}

enum class KiwixDownloadState { PENDING, RUNNING, PAUSED, SUCCESSFUL, FAILED, UNAVAILABLE }

data class KiwixDownloadProgress(val label:String,val state:KiwixDownloadState,val percent:Int?=null) {
    val complete:Boolean get()=state==KiwixDownloadState.SUCCESSFUL
    val failed:Boolean get()=state==KiwixDownloadState.FAILED || state==KiwixDownloadState.UNAVAILABLE
    /** True while DownloadManager may still move this download (queued, running or paused). */
    val active:Boolean get()=state==KiwixDownloadState.PENDING || state==KiwixDownloadState.RUNNING || state==KiwixDownloadState.PAUSED
    companion object {
        fun unavailable():KiwixDownloadProgress =
            KiwixDownloadProgress("Download record is unavailable.",KiwixDownloadState.UNAVAILABLE)
    }
}

// Values mirror android.app.DownloadManager STATUS_*/PAUSED_*/ERROR_* so the
// mapping below stays pure and JVM-testable without the Android stub classes.
private const val KIWIX_STATUS_PENDING=1
private const val KIWIX_STATUS_RUNNING=2
private const val KIWIX_STATUS_PAUSED=4
private const val KIWIX_STATUS_SUCCESSFUL=8
private const val KIWIX_STATUS_FAILED=16
private const val KIWIX_PAUSED_WAITING_TO_RETRY=1
private const val KIWIX_PAUSED_WAITING_FOR_NETWORK=2
private const val KIWIX_PAUSED_QUEUED_FOR_WIFI=3
private const val KIWIX_ERROR_INSUFFICIENT_SPACE=1006
private const val KIWIX_ERROR_DEVICE_NOT_FOUND=1007
private const val KIWIX_ERROR_CANNOT_RESUME=1008

/** Percent only ever comes from a RUNNING row with a known total; clamped to 0..100. */
internal fun kiwixDownloadPercent(soFar:Long,total:Long):Int {
    if(total<=0) return 0
    val clamped=soFar.coerceIn(0,total)
    return java.math.BigInteger.valueOf(clamped).multiply(java.math.BigInteger.valueOf(100))
        .divide(java.math.BigInteger.valueOf(total)).toInt().coerceIn(0,100)
}

internal fun kiwixDownloadPaused(reason:Int):String=when(reason) {
    KIWIX_PAUSED_WAITING_FOR_NETWORK -> "Waiting for a network connection."
    KIWIX_PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi."
    KIWIX_PAUSED_WAITING_TO_RETRY -> "Connection interrupted \u00b7 waiting to retry."
    else -> "Download paused by Android."
}

internal fun kiwixDownloadFailure(reason:Int):String=when {
    reason==KIWIX_ERROR_INSUFFICIENT_SPACE -> "Download failed \u00b7 free up storage and try again."
    reason==KIWIX_ERROR_DEVICE_NOT_FOUND -> "Download failed \u00b7 download storage is unavailable."
    reason==KIWIX_ERROR_CANNOT_RESUME -> "Download failed \u00b7 the interrupted download could not resume."
    reason in 4400..4599 -> "Download failed \u00b7 publisher returned HTTP "+(reason-4000)+"."
    reason in 400..599 -> "Download failed \u00b7 publisher returned HTTP "+reason+"."
    reason==0 -> "Download failed."
    else -> "Download failed (Android code "+reason+")."
}

internal fun kiwixDownloadProgress(status:Int,reason:Int,soFar:Long,total:Long):KiwixDownloadProgress=when(status) {
    KIWIX_STATUS_SUCCESSFUL -> KiwixDownloadProgress("Downloaded.",KiwixDownloadState.SUCCESSFUL)
    KIWIX_STATUS_FAILED -> KiwixDownloadProgress(kiwixDownloadFailure(reason),KiwixDownloadState.FAILED)
    KIWIX_STATUS_PAUSED -> KiwixDownloadProgress(kiwixDownloadPaused(reason),KiwixDownloadState.PAUSED)
    KIWIX_STATUS_RUNNING -> if(total>0) {
        val percent=kiwixDownloadPercent(soFar,total)
        KiwixDownloadProgress("Downloading "+percent+"%.",KiwixDownloadState.RUNNING,percent)
    } else KiwixDownloadProgress("Downloading\u2026",KiwixDownloadState.RUNNING)
    KIWIX_STATUS_PENDING -> KiwixDownloadProgress("Download queued.",KiwixDownloadState.PENDING)
    else -> KiwixDownloadProgress.unavailable()
}

class KiwixDownloadQueue(private val context:Context) {
    private val prefs=context.getSharedPreferences("kiwix_downloads",Context.MODE_PRIVATE)
    private val manager=context.getSystemService(DownloadManager::class.java)

    fun enqueue(entry:KiwixCatalogEntry):KiwixDownloadTask {
        require(entry.metalinkUrl==null && java.net.URI(entry.downloadUrl).path.endsWith(".zim"))
        val filename=java.net.URI(entry.downloadUrl).path.substringAfterLast('/').ifBlank { "knowledge.zim" }.replace(Regex("[^A-Za-z0-9._-]"),"_")
        val destination=java.util.UUID.randomUUID().toString()+"-"+filename
        val request=DownloadManager.Request(Uri.parse(entry.downloadUrl))
            .setTitle(entry.title)
            .setDescription("ARK knowledge package")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context,Environment.DIRECTORY_DOWNLOADS,destination)
        val id=manager.enqueue(request)
        val localPath=File(requireNotNull(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)),destination).absolutePath
        val task=KiwixDownloadTask(id,entry.packageId,entry.title,entry.bytes,entry.checksumUrl,null,entry.expectedSha256,entry.bytesExact,entry.downloadUrl,localPath)
        val list=JSONArray(prefs.getString("tasks","[]") ?: "[]")
        list.put(task.toJson())
        prefs.edit().putString("tasks",list.toString()).commit()
        return task
    }

    fun tasks():List<KiwixDownloadTask> {
        val list=runCatching { JSONArray(prefs.getString("tasks","[]") ?: "[]") }.getOrElse { JSONArray() }
        return (0 until list.length()).mapNotNull { i -> list.optJSONObject(i)?.toTask() }
    }

    /** Records a publisher-hash match; the measured size becomes exact because the hash proves identity. */
    fun markVerified(id:Long,sha256:String,verifiedBytes:Long?=null) {
        val updated=JSONArray()
        tasks().forEach { task ->
            val next=if(task.id==id) task.recordVerifiedHash(sha256,verifiedBytes) else task
            updated.put(next.toJson())
        }
        prefs.edit().putString("tasks",updated.toString()).commit()
    }

    /** Rebuilds the original request so a failed task can be restarted without a new catalogue visit. */
    fun retryEntry(task:KiwixDownloadTask):KiwixCatalogEntry? {
        val url=task.downloadUrl ?: return null
        return KiwixCatalogEntry("retry."+task.id,task.title,"",task.expectedBytes.takeIf { task.bytesExact },url,
            task.checksumUrl,null,task.expectedSha256,task.packageId,task.bytesExact)
    }

    fun discard(id:Long) {
        val task=tasks().firstOrNull { it.id==id }
        manager.remove(id)
        // DownloadManager owns the destination normally; delete explicitly so a
        // vanished download record cannot leave the file behind.
        task?.localPath?.let { File(it).delete() }
        val updated=JSONArray()
        tasks().filterNot { it.id==id }.forEach { updated.put(it.toJson()) }
        prefs.edit().putString("tasks",updated.toString()).commit()
    }

    fun progress(task:KiwixDownloadTask):KiwixDownloadProgress {
        manager.query(DownloadManager.Query().setFilterById(task.id)).use { cursor ->
            if(!cursor.moveToFirst()) return KiwixDownloadProgress.unavailable()
            val status=cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val reason=cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            val soFar=cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total=cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            return kiwixDownloadProgress(status,reason,soFar,total)
        }
    }

    fun completedUri(task:KiwixDownloadTask):Uri? =
        if(progress(task).complete) manager.getUriForDownloadedFile(task.id) else null

    private fun KiwixDownloadTask.toJson()=JSONObject().put("id",id).put("packageId",packageId).put("title",title)
        .put("expectedBytes",expectedBytes).put("checksumUrl",checksumUrl).put("verifiedSha256",verifiedSha256).put("expectedSha256",expectedSha256)
        .put("bytesExact",bytesExact).put("downloadUrl",downloadUrl).put("localPath",localPath)
    private fun JSONObject.toTask():KiwixDownloadTask? {
        val id=optLong("id",-1); val title=optString("title")
        return KiwixDownloadTask(
            id=id,packageId=optString("packageId"),title=title,
            expectedBytes=if(has("expectedBytes")) optLong("expectedBytes").takeIf { it>0 } else null,
            checksumUrl=optString("checksumUrl").takeIf { it.isNotBlank() },
            verifiedSha256=optString("verifiedSha256").takeIf { it.matches(Regex("[0-9a-f]{64}")) },
            expectedSha256=optString("expectedSha256").takeIf { it.matches(Regex("[0-9a-f]{64}")) },
            bytesExact=if(has("bytesExact")) optBoolean("bytesExact",false) else has("expectedSha256"),
            downloadUrl=optString("downloadUrl").takeIf { it.isNotBlank() },
            localPath=optString("localPath").takeIf { it.isNotBlank() }
        ).takeIf { it.id>=0 && it.title.isNotBlank() }
    }
}

