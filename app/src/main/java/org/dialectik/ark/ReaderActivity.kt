package org.dialectik.ark

import android.content.Intent
import android.graphics.Color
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
 private val mimeCache=mutableMapOf<Int,String>()
 private lateinit var web:WebView
 private lateinit var titleView:TextView
 private var zoom=100

 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  zoom=getSharedPreferences("reader",MODE_PRIVATE).getInt("text_zoom",100)
  val root=LinearLayout(this).apply {
   orientation=LinearLayout.VERTICAL
   setBackgroundColor(Color.parseColor("#F7F9F8"))
  }
  val bar=LinearLayout(this).apply {
   orientation=LinearLayout.HORIZONTAL
   gravity=Gravity.CENTER_VERTICAL
   setPadding(dp(8),dp(8),dp(8),dp(8))
  }
  val back=Button(this).apply {
   text="Back";isAllCaps=false
   setOnClickListener { if(web.canGoBack()) web.goBack() else finish() }
  }
  titleView=TextView(this).apply {
   text=intent.getStringExtra(EXTRA_TITLE) ?: "Read"
   textSize=16f
   maxLines=1
   ellipsize=TextUtils.TruncateAt.END
   setTextColor(Color.parseColor("#172721"))
   setPadding(dp(8),0,dp(8),0)
  }
  val smaller=Button(this).apply { text="A−";isAllCaps=false;setOnClickListener { changeZoom(-15) } }
  val larger=Button(this).apply { text="A+";isAllCaps=false;setOnClickListener { changeZoom(15) } }
  val bookmark=Button(this).apply { text="☆";isAllCaps=false;contentDescription="Bookmark this article";setOnClickListener { toggleBookmark() } }
  bar.addView(back,LinearLayout.LayoutParams(-2,-2))
  bar.addView(titleView,LinearLayout.LayoutParams(0,-2,1f))
  bar.addView(bookmark,LinearLayout.LayoutParams(-2,-2))
  bar.addView(smaller,LinearLayout.LayoutParams(-2,-2))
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
  web.setBackgroundColor(Color.parseColor("#F7F9F8"))
  web.webViewClient=object:WebViewClient() {
   override fun shouldInterceptRequest(view:WebView,request:WebResourceRequest):WebResourceResponse? =
    serve(request.url,request.isForMainFrame)

   override fun onPageFinished(view:WebView,url:String) {
    val history=loadHistory()
    if(history!=null && history.url==url) view.scrollTo(0,history.scroll)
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
   }
   runOnUiThread {
    if(isDestroyed) return@runOnUiThread
    result.onSuccess {
     val requested=intent.getStringExtra(EXTRA_ENTRY_PATH)?.trim('/')
     val resolved=if(requested.isNullOrBlank()) null else synchronized(lock) {
      header?.let { probed -> resolveAny(probed,requested) }
     }
     val path=resolved?.let { it.namespace+"/"+it.path } ?: requested
     val target=if(path.isNullOrBlank()) "https://$READER_HOST/" else "https://$READER_HOST/"+Uri.encode(path,"/")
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

 private fun openBound(record:JSONObject) {
  val bytes=record.optLong("contentBytes",-1)
  val hash=record.optString("contentSha256")
  packageId=record.optString("packageId")
  require(bytes>0 && hash.isNotBlank() && packageId.isNotBlank()) { BoundZimArchive.REVALIDATION_REQUIRED }
  val uri=Uri.parse(record.optString("uri"))
  val local=record.optString("localPath").takeIf { it.isNotBlank() }?.let { File(it) }
   ?.takeIf { record.optBoolean("managed",false) && it.isFile }
  val openUri=if(local!=null) Uri.fromFile(local) else uri
  val saf=SafRandomAccessSource(contentResolver,openUri)
  val fingerprint=ArchiveFingerprint(bytes,hash)
  try {
   val cached=ArchiveVerificationIndex.load(filesDir,fingerprint)
   var lastProgress=0L
   val bound=BoundZimArchive.open(saf,fingerprint,cached) { position,total ->
    val now=android.os.SystemClock.elapsedRealtime()
    if(now-lastProgress>=500) {
     lastProgress=now
     runOnUiThread {
      if(!isDestroyed) titleView.text="Checking content: "+formatSize(position)+
       (if(total>0) " of "+formatSize(total) else "")
     }
    }
    !isDestroyed && !Thread.currentThread().isInterrupted
   }
   if(cached==null) ArchiveVerificationIndex.store(filesDir,bound.fingerprint,bound.chunkHashesSnapshot())
   val probed=bound.header
   synchronized(lock) {
    if(isDestroyed) { saf.close(); return }
    source=saf
    archive=bound
    header=probed
   }
  } catch(t:Throwable) {
   if(cachedIndexIsStale(t,fingerprint)) ArchiveVerificationIndex.delete(filesDir,fingerprint)
   saf.close()
   throw t
  }
 }

 private fun cachedIndexIsStale(t:Throwable,fingerprint:ArchiveFingerprint):Boolean =
  t is IllegalArgumentException && t.message==BoundZimArchive.REVALIDATION_REQUIRED &&
   ArchiveVerificationIndex.load(filesDir,fingerprint)!=null

 private fun formatSize(bytes:Long):String =
  if(bytes>=1_000_000_000) String.format(java.util.Locale.US,"%.1f GB",bytes/1_000_000_000.0)
  else (bytes/1_000_000).toString()+" MB"

 private fun serve(url:Uri,mainFrame:Boolean):WebResourceResponse {
  if(url.scheme!="https" || url.host!=READER_HOST)
   return textResponse(404,"This resource is not part of the offline pack.")
  val bound=archive ?: return textResponse(503,"The knowledge pack is still opening.")
  val probed=header ?: return textResponse(503,"The knowledge pack is still opening.")
  val path=Uri.decode(url.encodedPath ?: "/").trim('/')
  synchronized(lock) {
   return runCatching {
    if(path.isBlank()) return@runCatching indexPage(bound,probed)
    val entry=resolve(bound,probed,path)
     ?: return@runCatching textResponse(404,"This article was not found in the pack.")
    val resolved=ZimDirectory.resolveRedirect(bound,probed,entry)
    if(resolved.kind!=ZimEntryKind.CONTENT)
     return@runCatching textResponse(404,"This link does not point to article content.")
    val read=ZimCluster.readBlobWithProvenance(bound,probed,resolved,packageId,bound.fingerprint.sha256)
    val mime=mimeType(bound,probed,resolved.mimeType) ?: "application/octet-stream"
    if(mainFrame && !renderable(mime))
     return@runCatching textResponse(415,"ARK cannot display this content type offline: "+mime)
    WebResourceResponse(mime,if(mime.startsWith("text/") || mime.contains("html")) "utf-8" else null,
     ByteArrayInputStream(read.bytes))
   }.getOrElse {
    if(it is IllegalArgumentException && it.message==BoundZimArchive.REVALIDATION_REQUIRED)
     ArchiveVerificationIndex.delete(filesDir,bound.fingerprint)
    textResponse(500,"Could not read this article.\n"+(it.message ?: ""))
   }
  }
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
  val html="<!doctype html><meta name=\"viewport\" content=\"width=device-width\">"+
   "<body style=\"font-family:sans-serif;line-height:1.5;padding:16px\"><h1>"+
   escape(intent.getStringExtra(EXTRA_TITLE) ?: "Contents")+"</h1>"+
   (loadHistory()?.let { "<p><a href=\""+escape(it.url)+"\">Continue: "+escape(it.title)+"</a></p>" } ?: "")+
   (loadBookmarks().takeIf { it.isNotEmpty() }?.let { marks ->
    "<h2>Bookmarks</h2><ul>"+marks.joinToString("") {
     "<li><a href=\""+escape(it.url)+"\">"+escape(it.title)+"</a></li>"
    }+"</ul>"
   } ?: "")+
   "<p>Choose an article from the start of this pack, or find one through ARK search.</p>"+
   (if(items.isBlank()) "<p>No readable entries were found at the start of this pack.</p>" else "<ul>"+items+"</ul>")+
   "</body>"
  return WebResourceResponse("text/html","utf-8",ByteArrayInputStream(html.toByteArray()))
 }

 private fun textResponse(code:Int,message:String):WebResourceResponse {
  val reason=when(code) { 404->"Not Found";503->"Service Unavailable";else->"Internal Error" }
  val html="<!doctype html><meta name=\"viewport\" content=\"width=device-width\">"+
   "<body style=\"font-family:sans-serif;padding:16px\"><p>"+escape(message)+"</p>"+
   "<p><a href=\"/\">Back to contents</a></p></body>"
  return WebResourceResponse("text/html","utf-8",code,reason,
   mapOf("Content-Type" to "text/html; charset=utf-8"),ByteArrayInputStream(html.toByteArray()))
 }

 private fun escape(value:String)=value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
  .replace("\"","&quot;")

 private data class ReadingPosition(val url:String,val scroll:Int,val title:String)
 private fun historyKey()="last:"+intent.getStringExtra(EXTRA_ARCHIVE_URI)
 private fun bookmarkKey()="bookmarks:"+intent.getStringExtra(EXTRA_ARCHIVE_URI)

 private fun loadHistory():ReadingPosition? {
  val parts=getSharedPreferences("reader",MODE_PRIVATE).getString(historyKey(),null)?.split('\n',limit=3)
   ?: return null
  if(parts.size<2) return null
  val url=parts[0].takeIf { it.startsWith("https://$READER_HOST/") } ?: return null
  return ReadingPosition(url,parts[1].toIntOrNull() ?: 0,parts.getOrElse(2) { "Continue reading" })
 }

 private fun saveHistory() {
  if(!::web.isInitialized) return
  val url=web.url ?: return
  if(!url.startsWith("https://$READER_HOST/")) return
  getSharedPreferences("reader",MODE_PRIVATE).edit()
   .putString(historyKey(),url+"\n"+web.scrollY+"\n"+(web.title ?: "").replace("\n"," ")).apply()
 }

 private fun loadBookmarks():List<ReadingPosition> {
  val raw=getSharedPreferences("reader",MODE_PRIVATE).getString(bookmarkKey(),"") ?: return emptyList()
  return raw.split('\n').filter { it.isNotBlank() }.mapNotNull { line ->
   val parts=line.split('\t',limit=2)
   if(parts.size<2 || !parts[0].startsWith("https://$READER_HOST/")) null
   else ReadingPosition(parts[0],0,parts[1])
  }
 }

 private fun toggleBookmark() {
  val url=web.url ?: return
  if(!url.startsWith("https://$READER_HOST/")) return
  val current=loadBookmarks()
  val exists=current.any { it.url==url }
  val next=if(exists) current.filterNot { it.url==url }
   else current+ReadingPosition(url,0,(web.title ?: url).replace("\n"," "))
  getSharedPreferences("reader",MODE_PRIVATE).edit()
   .putString(bookmarkKey(),next.joinToString("\n") { it.url+"\t"+it.title }).apply()
  android.widget.Toast.makeText(this,if(exists) "Bookmark removed" else "Bookmarked",android.widget.Toast.LENGTH_SHORT).show()
  if(web.url=="https://$READER_HOST/") web.reload()
 }

 private fun changeZoom(delta:Int) {
  zoom=(zoom+delta).coerceIn(70,200)
  web.settings.textZoom=zoom
  getSharedPreferences("reader",MODE_PRIVATE).edit().putInt("text_zoom",zoom).apply()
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
  worker.shutdownNow()
  synchronized(lock) { source?.close() }
  source=null;archive=null;header=null
  web.stopLoading()
  web.destroy()
  super.onDestroy()
 }
}
