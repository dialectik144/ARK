package org.dialectik.ark

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Reads installed ZIM articles as formatted offline pages. Only entries from
 * the bound archive are served: network loads are blocked and page scripts are
 * disabled, while internal links stay inside the reader.
 */
class ReaderActivity : AppCompatActivity() {
 companion object {
  const val EXTRA_ARCHIVE_URI="archiveUri"
  const val EXTRA_ENTRY_PATH="entryPath"
  const val EXTRA_TITLE="title"
  private const val READER_HOST="ark.reader"
 }

 private val worker=Executors.newSingleThreadExecutor()
 private val lock=Any()
 private var source:SafRandomAccessSource?=null
 private var archive:BoundZimArchive?=null
 private var header:ZimHeader?=null
 private var packageId=""
 private var archiveUriHint=""
 private var identity:ReaderArchiveIdentity?=null
 @Volatile private var servedArticlePath:String?=null
 private var currentArticle:ReadingMark?=null
 private var lastViewedArticle:ReadingMark?=null
 private val mimeCache=mutableMapOf<Int,String>()
 private lateinit var ui:ArkUi
 private lateinit var web:WebView
 private lateinit var titleView:TextView
 private lateinit var bookmarkButton:Button
 private var zoom=100

 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  ui=ArkUi(this)
  archiveUriHint=intent.getStringExtra(EXTRA_ARCHIVE_URI) ?: ""
  prepareContinuity()
  zoom=getSharedPreferences("reader",MODE_PRIVATE).getInt("text_zoom",100)
  val root=LinearLayout(this).apply {
   orientation=LinearLayout.VERTICAL
   setBackgroundColor(ui.background)
  }
  val bar=LinearLayout(this).apply {
   orientation=LinearLayout.HORIZONTAL
   gravity=Gravity.CENTER_VERTICAL
   setBackgroundColor(ui.surface)
   elevation=ui.dp(8).toFloat()
   setPadding(dp(8),dp(6),dp(8),dp(6))
  }
  val back=ui.toolbarButton("Back") { if(web.canGoBack()) web.goBack() else finish() }
  titleView=TextView(this).apply {
   text=intent.getStringExtra(EXTRA_TITLE) ?: "Read"
   textSize=15f
   typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL)
   maxLines=1
   ellipsize=TextUtils.TruncateAt.END
   setTextColor(ui.onSurface)
   setPadding(dp(10),0,dp(8),0)
  }
  val smaller=ui.toolbarButton("A−") { changeZoom(-15) }
  val larger=ui.toolbarButton("A+") { changeZoom(15) }
  bookmarkButton=ui.toolbarButton("☆","Bookmarks are available in articles") { toggleBookmark() }.apply {
   textSize=18f
   isEnabled=false;alpha=0.45f
  }
  val gap=LinearLayout.LayoutParams(dp(6),-2)
  bar.addView(back,LinearLayout.LayoutParams(-2,-2).apply { rightMargin=dp(4) })
  bar.addView(titleView,LinearLayout.LayoutParams(0,-2,1f))
  bar.addView(bookmarkButton,gap)
  bar.addView(smaller,gap)
  bar.addView(larger,LinearLayout.LayoutParams(-2,-2))
  web=WebView(this)
  root.addView(bar,LinearLayout.LayoutParams(-1,-2))
  root.addView(web,LinearLayout.LayoutParams(-1,0,1f))
  setContentView(root)
  configureWeb()
  onBackPressedDispatcher.addCallback(this,object:OnBackPressedCallback(true) {
   override fun handleOnBackPressed() {
    if(web.canGoBack()) web.goBack() else { isEnabled=false;onBackPressedDispatcher.onBackPressed() }
   }
  })
  open()
 }

 private fun configureWeb() {
  web.settings.apply {
   javaScriptEnabled=false
   domStorageEnabled=false
   allowFileAccess=false
   allowContentAccess=false
   blockNetworkLoads=true
   loadsImagesAutomatically=true
   setSupportZoom(true)
   builtInZoomControls=false
   displayZoomControls=false
   textZoom=zoom
  }
  web.setBackgroundColor(ui.background)
  web.viewTreeObserver.addOnScrollChangedListener {
   val article=currentArticle ?: return@addOnScrollChangedListener
   val articlePath=ReaderContinuity.canonicalArticlePath(article.url) ?: return@addOnScrollChangedListener
   if(articlePath!=servedArticlePath) return@addOnScrollChangedListener
   val updated=article.copy(scroll=web.scrollY.coerceAtLeast(0),
    title=(web.title ?: article.title).replace('\n',' '))
   currentArticle=updated
   lastViewedArticle=updated
  }
  web.webViewClient=object:WebViewClient() {
   override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest):WebResourceResponse? =
    serve(request.url,request.isForMainFrame)

   override fun onPageFinished(view:WebView,url:String) {
    val path=ReaderContinuity.canonicalArticlePath(url)
    if(path!=null && path==servedArticlePath) {
     val title=(view.title ?: path).replace('\n',' ')
     val mark=ReadingMark(url,view.scrollY,title)
     currentArticle=mark
     lastViewedArticle=mark
     val history=loadHistory()
     if(history!=null && ReaderContinuity.canonicalArticlePath(history.url)==path)
      view.scrollTo(0,history.scroll)
    } else {
     currentArticle=null
    }
    refreshBookmarkButton(url)
   }

   override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest):Boolean {
    val uri=request.url
    if(uri.host==READER_HOST) return false
    if(request.isForMainFrame && (uri.scheme=="http" || uri.scheme=="https"))
     runCatching { startActivity(Intent(Intent.ACTION_VIEW,uri)) }
    return true
   }
  }
 }

 private fun open() {
  val uri=intent.getStringExtra(EXTRA_ARCHIVE_URI)
  if(uri.isNullOrBlank()) { showMessage("No knowledge pack was selected."); return }
  worker.execute {
   val result=runCatching {
    val record=findArchive(uri) ?: error("This knowledge pack is no longer in the library.")
    openBound(record)
    val requested=intent.getStringExtra(EXTRA_ENTRY_PATH)?.trim('/')
    val resolved=if(requested.isNullOrBlank()) null else synchronized(lock) {
     header?.let { probed -> resolveAny(probed,requested) }
    }
    val path=resolved?.let { it.namespace+"/"+it.path } ?: requested
    if(path.isNullOrBlank()) "https://$READER_HOST/" else "https://$READER_HOST/"+Uri.encode(path,"/")
   }
   runOnUiThread {
    if(isDestroyed) return@runOnUiThread
    result.onSuccess { target ->
     servedArticlePath=null
     currentArticle=null
     web.loadUrl(target)
    }.onFailure { showMessage("Couldn’t open this knowledge pack.\n"+(it.message ?: "")) }
   }
  }
 }

 private fun findArchive(uri:String):JSONObject? {
  val array=runCatching {
   JSONArray(getSharedPreferences("library",MODE_PRIVATE).getString("archives","[]") ?: "[]")
  }.getOrElse { JSONArray() }
  return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
   .firstOrNull { it.optString("uri")==uri }
 }

 private fun archiveIdentity(record:JSONObject?):ReaderArchiveIdentity? {
  val id=record?.optString("packageId")?.takeIf { it.isNotBlank() } ?: return null
  val hash=record.optString("contentSha256")
  if(!hash.matches(Regex("[a-f0-9]{64}"))) return null
  return ReaderArchiveIdentity(id,hash)
 }

 private fun continuityStorage():ReaderContinuityStorage {
  val prefs=getSharedPreferences("reader",MODE_PRIVATE)
  return object:ReaderContinuityStorage {
   override fun getString(key:String):String?=prefs.getString(key,null)
   override fun putString(key:String,value:String) { prefs.edit().putString(key,value).apply() }
   override fun remove(key:String) { prefs.edit().remove(key).apply() }
  }
 }

 private fun prepareContinuity() {
  identity=archiveIdentity(findArchive(archiveUriHint))
  migrateLegacyContinuity()
 }

 private fun migrateLegacyContinuity() {
  if(archiveUriHint.isBlank()) return
  ReaderContinuity.migrateLegacyUri(continuityStorage(),archiveUriHint)
 }

 private fun openBound(record:JSONObject) {
  val bytes=record.optLong("contentBytes",-1)
  val hash=record.optString("contentSha256")
  packageId=record.optString("packageId")
  require(bytes>0 && hash.matches(Regex("[a-f0-9]{64}")) && packageId.isNotBlank()) { BoundZimArchive.REVALIDATION_REQUIRED }
  if(identity==null) {
   identity=ReaderArchiveIdentity(packageId,hash)
   migrateLegacyContinuity()
  }
  val uri=Uri.parse(record.optString("uri"))
  val local=record.optString("localPath").takeIf { it.isNotBlank() }?.let { File(it) }
   ?.takeIf { record.optBoolean("managed",false) && it.isFile }
  val openUri=if(local!=null) Uri.fromFile(local) else uri
  val saf=SafRandomAccessSource(contentResolver,openUri)
  val fingerprint=ArchiveFingerprint(bytes,hash)
  try {
   var lastProgress=0L
   withVerifiedArchive(filesDir,saf,fingerprint,{ position,total ->
    val now=android.os.SystemClock.elapsedRealtime()
    if(now-lastProgress>=500) {
     lastProgress=now
     runOnUiThread {
      if(!isDestroyed) titleView.text="Checking content: "+formatSize(position)+
       (if(total>0) " of "+formatSize(total) else "")
     }
    }
    !isDestroyed && !Thread.currentThread().isInterrupted
   }) { bound ->
    val probed=bound.header
    if(isDestroyed) throw IOException("Reader closed.")
    synchronized(lock) {
     source=saf
     archive=bound
     header=probed
    }
   }
  } catch(t:Throwable) {
   saf.close()
   throw t
  }
 }

 private fun formatSize(bytes:Long):String =
  if(bytes>=1_000_000_000) String.format(java.util.Locale.US,"%.1f GB",bytes/1_000_000_000.0)
  else (bytes/1_000_000).toString()+" MB"

 private fun serve(url:Uri,mainFrame:Boolean):WebResourceResponse {
  if(url.scheme!="https" || url.host!=READER_HOST)
   return textResponse(404,"This resource is not part of the offline pack.")
  val path=Uri.decode(url.encodedPath ?: "/").trim('/')
  synchronized(lock) {
   var bound=archive ?: return textResponse(503,"The knowledge pack is still opening.")
   var probed=header ?: return textResponse(503,"The knowledge pack is still opening.")
   var failure:Throwable?=null
   for(attempt in 0..1) {
    try {
     return renderLocked(bound,probed,path,mainFrame)
    } catch(t:Throwable) {
     failure=t
     if(mainFrame) servedArticlePath=null
     if(t is IllegalArgumentException && t.message==BoundZimArchive.REVALIDATION_REQUIRED) {
      val hadIndex=ArchiveVerificationIndex.load(filesDir,bound.fingerprint)!=null
      if(hadIndex) ArchiveVerificationIndex.delete(filesDir,bound.fingerprint)
      val openSource=source
      if(attempt==0 && hadIndex && openSource!=null) {
       val recovered=runCatching {
        withVerifiedArchive(filesDir,openSource,bound.fingerprint,{ _, _ ->
         !isDestroyed && !Thread.currentThread().isInterrupted
        }) { it }
       }.getOrNull()
       if(recovered!=null) {
        val newHeader=runCatching { recovered.header }.getOrNull()
        if(newHeader!=null) {
         archive=recovered;header=newHeader;bound=recovered;probed=newHeader
         continue
        }
       }
      }
     }
     break
    }
   }
   return textResponse(500,"Could not read this article.\n"+(failure?.message ?: ""))
  }
 }

 private fun renderLocked(bound:BoundZimArchive,probed:ZimHeader,path:String,mainFrame:Boolean):WebResourceResponse {
  if(path.isBlank()) {
   if(mainFrame) servedArticlePath=null
   return indexPage(bound,probed)
  }
  val entry=resolve(bound,probed,path)
  if(entry==null) {
   if(mainFrame) servedArticlePath=null
   return textResponse(404,"This article was not found in the pack.")
  }
  val resolved=ZimDirectory.resolveRedirect(bound,probed,entry)
  if(resolved.kind!=ZimEntryKind.CONTENT) {
   if(mainFrame) servedArticlePath=null
   return textResponse(404,"This link does not point to article content.")
  }
  val read=ZimCluster.readBlobWithProvenance(bound,probed,resolved,packageId,bound.fingerprint.sha256)
  val mime=mimeType(bound,probed,resolved.mimeType) ?: "application/octet-stream"
  if(mainFrame && !renderable(mime)) {
   servedArticlePath=null
   return textResponse(415,"ARK cannot display this content type offline: "+mime)
  }
  if(mainFrame) servedArticlePath=path
  return WebResourceResponse(mime,if(mime.startsWith("text/") || mime.contains("html")) "utf-8" else null,
   ByteArrayInputStream(read.bytes))
 }

 private fun renderable(mime:String):Boolean =
  mime.startsWith("text/") || mime.contains("html") || mime.startsWith("image/")

 private fun resolve(bound:BoundZimArchive,header:ZimHeader,path:String):ZimEntry? {
  if(path.length>1 && path[1]=='/') {
   val namespace=path[0]
   if(namespace in "ACIMX") return ZimDirectory.findByPath(bound,header,namespace,path.substring(2))
  }
  return ZimDirectory.findByPath(bound,header,path)
 }

 private fun resolveAny(header:ZimHeader,path:String):ZimEntry? {
  val bound=archive ?: return null
  if(path.length>1 && path[1]=='/' && path[0] in "ACIMX")
   return ZimDirectory.findByPath(bound,header,path[0],path.substring(2))
  for(namespace in "CAMIX") ZimDirectory.findByPath(bound,header,namespace,path)?.let { return it }
  return null
 }

 private fun mimeType(bound:BoundZimArchive,header:ZimHeader,index:Int):String? {
  if(index<0) return null
  mimeCache[index]?.let { return it }
  var position=header.mimeListPosition
  var current=0
  while(current<=index) {
   val buffer=ByteArray(512)
   val count=bound.read(position,buffer)
   if(count<=0) return null
   val end=(0 until count).indexOfFirst { buffer[it]==0.toByte() }
   if(end<0) return null
   mimeCache[current]=String(buffer,0,end,Charsets.UTF_8)
   position+=end+1
   current++
  }
  return mimeCache[index]
 }

 private fun indexPage(bound:BoundZimArchive,header:ZimHeader):WebResourceResponse {
  val items=ZimDirectory.preview(bound,header,160)
   .filter { (it.kind==ZimEntryKind.CONTENT || it.kind==ZimEntryKind.REDIRECT) && it.namespace in "AC" }
   .joinToString("") { entry ->
    "<li><a href=\"/"+Uri.encode(entry.namespace+"/"+entry.path,"/")+"\">"+
     escape(entry.title.ifBlank { entry.path })+"</a></li>"
   }
  val state=ReaderContinuity.loadState(continuityStorage(),identity,archiveUriHint)
  val legacySection=buildString {
   val legacyHistory=state.legacyUnboundHistory?.mark
   val legacyBookmarks=state.legacyUnboundBookmarks.map { it.mark }
   if(legacyHistory!=null || legacyBookmarks.isNotEmpty()) {
    append("<h2>Historical records (unverified archive match)</h2>")
    if(legacyHistory!=null)
     append("<p><a href=\""+escape(legacyHistory.url)+"\">Previous position: "+escape(legacyHistory.title)+"</a></p>")
    if(legacyBookmarks.isNotEmpty()) {
     append("<ul>")
     legacyBookmarks.forEach {
      append("<li><a href=\""+escape(it.url)+"\">"+escape(it.title)+"</a></li>")
     }
     append("</ul>")
    }
   }
  }
  val bg=hex(ui.background); val fg=hex(ui.onSurface); val link=if(ui.dark) "#9BD8B4" else "#14532D"
  val muted=if(ui.dark) "#A9BFB2" else "#4A5D53"; val rule=if(ui.dark) "#33473C" else "#D8E0D9"
  val html="<!doctype html><meta name=\"viewport\" content=\"width=device-width\">"+
   "<body style=\"font-family:sans-serif;line-height:1.55;padding:18px;max-width:720px;margin:0 auto;background:$bg;color:$fg\"><h1 style=\"font-size:24px;line-height:1.25\">"+
   escape(intent.getStringExtra(EXTRA_TITLE) ?: "Contents")+"</h1>"+
   (state.exactHistory?.mark?.let { "<p><a style=\"color:$link\" href=\""+escape(it.url)+"\">Continue: "+escape(it.title)+"</a></p>" } ?: "")+
   (state.exactBookmarks.takeIf { it.isNotEmpty() }?.let { marks ->
    "<h2 style=\"font-size:18px\">Bookmarks</h2><ul>"+marks.joinToString("") {
     "<li><a style=\"color:$link\" href=\""+escape(it.mark.url)+"\">"+escape(it.mark.title)+"</a></li>"
    }+"</ul>"
   } ?: "")+
   legacySection+
   "<p style=\"color:$muted\">Choose an article from the start of this pack, or find one through ARK search.</p>"+
   (if(items.isBlank()) "<p>No readable entries were found at the start of this pack.</p>"
    else "<ul style=\"padding-left:20px\">"+items.replace("<li>","<li style=\"margin:0 0 10px;padding-bottom:8px;border-bottom:1px solid $rule\">")
     .replace("<a href=","<a style=\"color:$link;text-decoration:none\" href=")+"</ul>")+
   "</body>"
  return WebResourceResponse("text/html","utf-8",ByteArrayInputStream(html.toByteArray()))
 }

 private fun hex(color:Int)=String.format(java.util.Locale.US,"#%06X",0xFFFFFF and color)

 private fun textResponse(code:Int,message:String):WebResourceResponse {
  val reason=when(code) { 404->"Not Found";503->"Service Unavailable";else->"Internal Error" }
  val bg=hex(ui.background); val fg=hex(ui.onSurface); val link=if(ui.dark) "#9BD8B4" else "#14532D"
  val html="<!doctype html><meta name=\"viewport\" content=\"width=device-width\">"+
   "<body style=\"font-family:sans-serif;padding:18px;background:$bg;color:$fg;line-height:1.5\"><p>"+escape(message)+"</p>"+
   "<p><a style=\"color:$link\" href=\"/\">Back to contents</a></p></body>"
  return WebResourceResponse("text/html","utf-8",code,reason,
   mapOf("Content-Type" to "text/html; charset=utf-8"),ByteArrayInputStream(html.toByteArray()))
 }

 private fun escape(value:String)=value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
  .replace("\"","&quot;")

 private fun loadHistory():ReadingMark? {
  val id=identity ?: return null
  return ReaderContinuity.loadExactHistory(continuityStorage(),id)?.mark
 }

 private fun saveHistory() {
  if(!::web.isInitialized) return
  val mark=lastViewedArticle ?: return
  val id=identity ?: return
  val currentPath=ReaderContinuity.canonicalArticlePath(web.url ?: "")
  val saved=if(currentPath!=null && currentPath==ReaderContinuity.canonicalArticlePath(mark.url))
   mark.copy(scroll=web.scrollY.coerceAtLeast(0),
    title=(web.title ?: mark.title).replace('\n',' '))
  else mark
  ReaderContinuity.saveExactHistory(continuityStorage(),id,saved)
 }

 private fun loadBookmarks():List<ReadingMark> {
  val id=identity ?: return emptyList()
  return ReaderContinuity.loadExactBookmarks(continuityStorage(),id).map { it.mark }
 }

 private fun refreshBookmarkButton(url:String) {
  val path=ReaderContinuity.canonicalArticlePath(url)
  val available=path!=null && path==servedArticlePath
  val marked=available && ReaderContinuity.bookmarked(loadBookmarks(),url)
  bookmarkButton.isEnabled=available
  bookmarkButton.alpha=if(available) 1f else 0.45f
  bookmarkButton.text=if(marked) "★" else "☆"
  bookmarkButton.contentDescription=when {
   !available -> "Bookmarks are available in articles"
   marked -> "Remove bookmark"
   else -> "Bookmark this article"
  }
 }

 private fun toggleBookmark() {
  val url=web.url ?: return
  val path=ReaderContinuity.canonicalArticlePath(url) ?: return
  if(path!=servedArticlePath) { refreshBookmarkButton(url); return }
  val id=identity ?: return
  val current=loadBookmarks()
  val exists=ReaderContinuity.bookmarked(current,url)
  val title=(currentArticle?.title ?: web.title ?: path).replace('\n',' ')
  ReaderContinuity.toggleExactBookmark(continuityStorage(),id,url,title)
  refreshBookmarkButton(url)
  android.widget.Toast.makeText(this,if(exists) "Bookmark removed" else "Bookmarked",android.widget.Toast.LENGTH_SHORT).show()
 }

 private fun changeZoom(delta:Int) {
  zoom=(zoom+delta).coerceIn(70,200)
  web.settings.textZoom=zoom
  getSharedPreferences("reader",MODE_PRIVATE).edit().putInt("text_zoom",zoom).apply()
 }

 private fun savedHistoryBeforeDestroy() {
  if(::web.isInitialized) runCatching { saveHistory() }
 }

 private fun showMessage(message:String) {
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Read").setMessage(message)
   .setPositiveButton("Close") { _,_ -> finish() }.show()
 }

 private fun dp(value:Int)=(value*resources.displayMetrics.density).roundToInt()

 override fun onPause() {
  saveHistory()
  super.onPause()
 }

 override fun onDestroy() {
  savedHistoryBeforeDestroy()
  worker.shutdownNow()
  synchronized(lock) { source?.close() }
  source=null;archive=null;header=null
  web.stopLoading()
  web.destroy()
  super.onDestroy()
 }
}
