package org.dialectik.ark

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.widget.*
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
 private val worker = Executors.newSingleThreadExecutor()
 private val prefs by lazy { getSharedPreferences("library", MODE_PRIVATE) }
 private val archives = mutableListOf<JSONObject>()
 private lateinit var body: LinearLayout
 private lateinit var status: TextView
 private var page = "Library"
 private var busy = false
 private val picker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if (uri != null && !busy) inspect(uri)
 }
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  WindowCompat.setDecorFitsSystemWindows(window, false)
  val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
  setContentView(root)
  ViewCompat.setOnApplyWindowInsetsListener(root) { v, i ->
   val b = i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
   v.setPadding(b.left,b.top,b.right,b.bottom); i
  }
  ViewCompat.requestApplyInsets(root)
  root.addView(TextView(this).apply { text = "ARK"; textSize = 30f; setPadding(24,16,24,8) })
  val nav = HorizontalScrollView(this)
  val buttons = LinearLayout(this)
  listOf("Emergency","Search","Library","Acquire","Share").forEach { name ->
   buttons.addView(Button(this).apply { text = name; setOnClickListener { page=name; render() } })
  }
  nav.addView(buttons); root.addView(nav)
  status = TextView(this).apply { setPadding(24,8,24,8) }; root.addView(status)
  val scroll = ScrollView(this)
  body = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(24,16,24,24) }
  scroll.addView(body); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
  try { val a=JSONArray(prefs.getString("archives","[]") ?: "[]"); for(i in 0 until a.length()) archives.add(a.getJSONObject(i)) } catch (_: Exception) { status.text="Saved library metadata could not be loaded." }
  render()
 }
 private fun line(s:String) { body.addView(TextView(this).apply { text=s; textSize=16f; setPadding(0,8,0,12) }) }
 private fun action(s:String, f:()->Unit) { body.addView(Button(this).apply { text=s; setOnClickListener { f() } }) }
 private fun save() { prefs.edit().putString("archives",JSONArray(archives).toString()).apply() }
 private fun render() {
  body.removeAllViews()
  line(page)
  when(page) {
   "Emergency" -> { line("Emergency knowledge is not bundled yet. ARK is a development prototype, not an emergency resource."); line("If you are in immediate danger, contact your local emergency service when available.") }
   "Acquire" -> { line("Import an existing local ZIM archive without copying it. Downloads and verification are not implemented."); line("Knowledge sources (internet required to acquire):"); KnowledgeCatalog.sources.forEach { source -> line(source.name+" — "+source.description+"\n"+source.url) }; action("Select ZIM archive") { if(!busy) picker.launch(arrayOf("*/*")) } }
   "Share" -> line("Local distribution is planned. No files or private information are shared by this build.")
   "Search" -> {
    line("Search saved archive names and knowledge source descriptions. Article search is not implemented.")
    val input=EditText(this).apply { hint="Archive name"; setSingleLine(true) }; body.addView(input)
    val results=TextView(this); body.addView(results)
    fun search() { val q=input.text.toString().trim(); results.text=(archives.filter { it.optString("name").contains(q,true) }.map { "Local archive: "+it.optString("name") } + KnowledgeCatalog.search(q).map { "Source: "+it.name+" — "+it.description }).joinToString("\n").ifEmpty { "No matches" } }
    action("Search library") { search() }; search()
   }
   else -> {
    line("Preserve knowledge. Empower humanity. Eliminate barriers.")
    line(BuildConfig.VERSION_NAME+" • "+archives.size+" registered archives")
    action("Select ZIM archive") { if(!busy) picker.launch(arrayOf("*/*")) }
    if(archives.isEmpty()) line("No archives registered.")
    archives.toList().forEach { a ->
     val uri=Uri.parse(a.optString("uri"))
     val granted=contentResolver.persistedUriPermissions.any { it.uri==uri && it.isReadPermission }
     line(a.optString("name")+"\nFormat "+a.optString("format")+" • "+a.optLong("entries")+" entries\n"+if(granted) "Saved read permission; header only, integrity unverified." else "Access not retained; reselect file.")
     action("Recheck "+a.optString("name")) { if(!busy) inspect(uri) }
     action("Remove from library") {
      if(!busy) {
       archives.remove(a); save()
       try { contentResolver.releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_:Exception) {}
       render()
      }
     }
    }
   }
  }
 }
 private fun inspect(uri:Uri) {
  busy=true; status.text="Checking archive header…"
  worker.execute {
   val result=runCatching {
    val h=ByteArray(80)
    contentResolver.openInputStream(uri)?.use { input ->
     var n=0; while(n<h.size) { val k=input.read(h,n,h.size-n); if(k<=0) break; n+=k }; require(n==80) { "Incomplete header" }
    } ?: error("Cannot open file")
    val header=ZimHeader.parse(h)
    var name="ZIM archive"
    contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) name=it.getString(0) ?: name }
    JSONObject().put("uri",uri.toString()).put("name",name).put("format",header.format).put("entries",header.entries)
   }
   runOnUiThread {
    if(!isDestroyed) {
     busy=false
     result.onSuccess { a ->
      try {
       contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
       archives.removeAll { it.optString("uri")==uri.toString() }; archives.add(a); save()
       status.text="Header detected; archive registered. Integrity and article reading not verified."; page="Library"; render()
      } catch (_:Exception) { status.text="Header detected, but persistent read permission could not be saved. Reselect from a supported provider." }
     }.onFailure { status.text="Unable to register archive: "+(it.message ?: "Read failed") }
    }
   }
  }
 }
 override fun onDestroy() { worker.shutdownNow(); super.onDestroy() }
}
