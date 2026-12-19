package org.dialectik.ark

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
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
 private val readinessPrefs by lazy { getSharedPreferences("readiness", MODE_PRIVATE) }
 private val assistantPrefs by lazy { getSharedPreferences("assistant_scope", MODE_PRIVATE) }
 private val downloadQueue by lazy { KiwixDownloadQueue(this) }
 private val archives = mutableListOf<JSONObject>()
 private lateinit var body: LinearLayout
 private lateinit var status: TextView
 private var page = "Home"
 private var busy = false
 @Volatile private var cancelVerification = false
 private val picker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if (uri != null && !busy) inspect(uri)
 }
 private val rulesetPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if(uri!=null && !busy) stageRulesetImport(uri)
 }
 private val modelPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if (uri != null && !busy) importLocalModel(uri)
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
  root.setBackgroundColor(android.graphics.Color.rgb(15,18,22))
  root.addView(TextView(this).apply {
   text = "ARK"; textSize = 30f; setTextColor(android.graphics.Color.WHITE)
   setTypeface(typeface, android.graphics.Typeface.BOLD); setPadding(32,24,32,4)
  })
  root.addView(TextView(this).apply {
   text = "Knowledge that stays with you."; textSize = 14f
   setTextColor(android.graphics.Color.rgb(170,178,188)); setPadding(32,0,32,16)
  })
  val nav = LinearLayout(this).apply {
   orientation = LinearLayout.HORIZONTAL
   setPadding(16,4,16,8)
  }
  listOf("Home","Library","Search","Ask ARK","More").forEach { name ->
   nav.addView(Button(this).apply {
    text = name
    textSize = 12f
    isAllCaps = false
    setOnClickListener { page=name; render() }
   }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
  }
  root.addView(nav)
  status = TextView(this).apply {
   setPadding(32,8,32,8); textSize=13f
   setTextColor(android.graphics.Color.rgb(174,184,194))
  }; root.addView(status)
  val scroll = ScrollView(this)
  body = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(32,20,32,40) }
  scroll.addView(body); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
  try { val a=JSONArray(prefs.getString("archives","[]") ?: "[]"); for(i in 0 until a.length()) archives.add(a.getJSONObject(i)) } catch (_: Exception) { status.text="Saved library metadata could not be loaded." }
  render()
  handleIncoming(intent)
 }
 override fun onNewIntent(newIntent: Intent) { super.onNewIntent(newIntent); setIntent(newIntent); handleIncoming(newIntent) }
 private fun handleIncoming(incoming:Intent) {
  if(busy) return
  val uri=when(incoming.action) {
   Intent.ACTION_SEND -> if(android.os.Build.VERSION.SDK_INT>=33) incoming.getParcelableExtra(Intent.EXTRA_STREAM,Uri::class.java) else @Suppress("DEPRECATION") incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
   Intent.ACTION_VIEW -> incoming.data
   else -> null
  } ?: return
  incoming.removeExtra(Intent.EXTRA_STREAM); incoming.data=null
  status.text="Checking shared knowledge file…"
  inspect(uri, persistRequested = (incoming.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)!=0)
 }
 private fun line(s:String) { body.addView(TextView(this).apply {
  text=s; textSize=16f; setTextColor(android.graphics.Color.rgb(232,236,240)); setPadding(0,10,0,14)
 }) }
 private fun heading(s:String) { body.addView(TextView(this).apply {
  text=s; textSize=24f; setTextColor(android.graphics.Color.WHITE)
  setTypeface(typeface,android.graphics.Typeface.BOLD); setPadding(0,8,0,10)
 }) }
 private fun action(s:String, f:()->Unit) { body.addView(Button(this).apply {
  text=s; isAllCaps=false; textSize=15f; minHeight=56
  setOnClickListener { f() }
 }, LinearLayout.LayoutParams(-1,-2).apply { setMargins(0,5,0,5) }) }
 private fun save() { prefs.edit().putString("archives",JSONArray(archives).toString()).apply() }
 private fun render() {
  body.removeAllViews()
  when(page) {
   "Home" -> homePanel()
   "More" -> morePanel()
   "Emergency" -> { line("Emergency knowledge is not bundled yet. ARK is a development prototype, not an emergency resource."); line("If you are in immediate danger, contact your local emergency service when available."); preparednessChecklist(); resourceInventory(); resourceCalculator() }
   "Acquire" -> { line("Import an existing local ZIM archive without copying it. You can also send a compatible file here from another app, such as a knowledge reader."); action("Add Wikipedia") { if(!busy) fetchWikipediaOptions() }; action("Choose a file") { picker.launch(arrayOf("application/x-zim", "application/octet-stream", "*/*")) }; line("Get offline knowledge"); KnowledgeCatalog.sources.forEach { source -> line(source.name+" — "+source.description+"\n"+source.url); action("Open "+source.name+" website") { openSource(source.url) } }; action("Add offline knowledge") { if(!busy) picker.launch(arrayOf("*/*")) } }
   "Ask ARK" -> assistantPanel()
   "Share" -> line("Local distribution is planned. No files or private information are shared by this build.")
   "Search" -> {
    line("Search local archive titles or paths exactly, plus saved archive names and known knowledge sources.")
    val input=EditText(this).apply { hint="Search offline knowledge"; setSingleLine(true) }; body.addView(input)
    val results=TextView(this); body.addView(results)
    fun search() { val q=input.text.toString().trim(); results.text=(archives.filter { it.optString("name").contains(q,true) }.map { "Local archive: "+it.optString("name") } + KnowledgeCatalog.search(q).map { "Source: "+it.name+" — "+it.description }).joinToString("\n").ifEmpty { "No matches" } }
    action("Search") { search(); if(qFor(input).isNotEmpty() && !busy) searchArticles(qFor(input),results) }; search()
   }
   else -> {
    heading("Your library")
    line(if(archives.isEmpty()) "Your offline knowledge will appear here." else archives.size.toString()+" offline knowledge pack"+if(archives.size==1) "" else "s"+" available on this device.")
    line(BuildConfig.VERSION_NAME+" • stored locally")
    readinessPanel()
    downloadPanel()
    action("Add offline knowledge") { if(!busy) picker.launch(arrayOf("*/*")) }
    if(archives.isEmpty()) line("No offline knowledge added yet.")
    archives.toList().forEach { a ->
     val uri=Uri.parse(a.optString("uri"))
     val granted=contentResolver.persistedUriPermissions.any { it.uri==uri && it.isReadPermission } || a.optBoolean("managed",false)
     val state=when {
      !granted -> "Access not retained; reselect file."
      !a.has("contentSha256") -> "Revalidation required. Import the archive again."
      else -> integrityLabel(a.optString("integrity"))
     }
     line(a.optString("name")+"\nFormat "+a.optString("format")+" • "+a.optLong("entries")+" entries\n"+state)
     action("Check availability") { if(!busy) checkAccess(a) }
     action("Browse contents") { if(!busy) previewEntries(a) }
     action("Open a sample article") { if(!busy) readFirstEntry(a) }
     action("View source details") { if(!busy) readFirstEntry(a,originalOnly=true) }
     action("Verify against expected SHA-256") { if(!busy) verificationDialog(uri) }
     action("Remove") {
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

 private fun homePanel() {
  heading("Ready offline")
  line("ARK keeps useful knowledge and tools available on this device, even when a connection is not.")
  val knowledge = archives.size
  line((if(knowledge==0) "No offline knowledge yet" else knowledge.toString()+" knowledge pack"+if(knowledge==1) "" else "s")+"  •  "+(if(ModelStore.active(filesDir)==null) "Offline AI not set up" else "Offline AI ready"))
  action(if(knowledge==0) "Add your first knowledge pack" else "Open library") { page="Library"; render() }
  action("Search offline knowledge") { page="Search"; render() }
  action("Ask ARK") { page="Ask ARK"; render() }
  line("Preparedness")
  val profile=ReadinessCatalog.profile(readinessPrefs.getString("profile","general") ?: "general")
  line(profile.title+"\nBuild and keep a practical plan on this device.")
  action("Open preparedness tools") { page="Emergency"; render() }
 }
 private fun morePanel() {
  heading("More")
  line("Setup, preparedness and advanced controls.")
  action("Preparedness") { page="Emergency"; render() }
  action("Add offline knowledge") { if(!busy) picker.launch(arrayOf("*/*")) }
  action("Offline AI & knowledge rules") { page="Ask ARK"; render() }
  action("Get knowledge") { page="Acquire"; render() }
  action("Sharing") { page="Share"; render() }
 }
 private fun qFor(input:EditText)=input.text.toString().trim()
 private fun searchArticles(query:String,results:TextView) {
  busy=true; status.text="Searching and reading exact local matches…"
  worker.execute {
   val selection=ExactEvidenceSelector.select(query,archives.map { archive ->
    ExactEvidenceArchive(archive.optString("name","Archive")) {
     withInstalledArchive(archive) { source,header,packageId ->
      val found=ZimDirectory.findExact(source,header,query) ?: return@withInstalledArchive null
      val entry=ZimDirectory.resolveRedirect(source,header,found)
      require(entry.kind==ZimEntryKind.CONTENT) { "Resolved entry is not content." }
      ZimCluster.readBlobWithProvenance(source,header,entry,packageId,source.fingerprint.sha256)
     }
    }
   })
   val semantic=DeterministicQueryOrchestrator.evaluate(null,selection,RulesetCatalogue.loadAuthorities(filesDir))
    runOnUiThread { if(!isDestroyed) {
    busy=false
    val matches=selection.outcomes.filterIsInstance<ArchiveEvidenceOutcome.Match>()
    val unavailable=selection.outcomes.filterIsInstance<ArchiveEvidenceOutcome.Unavailable>()
    val misses=selection.outcomes.filterIsInstance<ArchiveEvidenceOutcome.NoMatch>()
    val details=selection.outcomes.map { outcome ->
     when(outcome) {
      is ArchiveEvidenceOutcome.Match -> outcome.archiveName+": evidence selected — "+outcome.evidence.source.documentId
      is ArchiveEvidenceOutcome.NoMatch -> outcome.archiveName+": No exact index match"
      is ArchiveEvidenceOutcome.Unavailable -> outcome.archiveName+": Search/read incomplete — "+outcome.reason
     }
    }
    if(details.isNotEmpty()) results.text=(results.text.toString()+"\n"+details.joinToString("\n")).trim()
    status.text=when {
     selection.outcomes.isEmpty() -> "No local archives registered."
     unavailable.isNotEmpty() -> "Exact evidence selection incomplete: "+matches.size+" read, "+misses.size+" no match, "+unavailable.size+" unavailable."
     matches.isEmpty() -> "No exact match reported by the local indexes. "+semanticStatus(semantic)
     else -> "Selected "+selection.bundle.evidence.size+" provenance-bearing evidence item"+if(selection.bundle.evidence.size==1) ". "+semanticStatus(semantic) else "s. "+semanticStatus(semantic)
    }
   } }
  }
 }

 private fun semanticStatus(result:QueryOrchestrationResult):String =
  (result as? QueryOrchestrationResult.Unavailable)?.reason ?: "Semantic coverage evaluated by checked authority."

 private fun integrityLabel(state:String):String = when(state) {
  "publisher-verified" -> "Publisher size and SHA-256 matched at registration."
  "publisher-hash-unavailable" -> "Publisher checksum was not available; content is not publisher-verified."
  else -> "Integrity has not been verified."
 }
 private fun readinessPanel() {
  val profile=ReadinessCatalog.profile(readinessPrefs.getString("profile","general") ?: "general")
  line("Prepare this device — "+profile.title+"\n"+profile.description)
  action("Choose starting situation") { chooseReadinessProfile() }
  action("Build preparation plan") { showPreparationPlan(profile) }
 }
 private fun chooseReadinessProfile() {
  val profiles=ReadinessCatalog.profiles
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Your starting situation")
   .setItems(profiles.map { it.title }.toTypedArray()) { _,which ->
    readinessPrefs.edit().putString("profile",profiles[which].id).apply(); render()
   }.show()
 }
 private fun showPreparationPlan(profile:ScenarioProfile) {
  val installed=archives.mapNotNull { it.optString("packageId").takeIf(String::isNotBlank) }.toSet()
  val plan=ReadinessEngine.plan(profile,installed)
  val details=plan.recommendations.joinToString("\n\n") {
   val size=it.estimatedBytes?.let { bytes -> " • about "+java.text.NumberFormat.getNumberInstance().format(bytes/1_000_000_000.0)+" GB" } ?: ""
   it.title+size+"\n"+it.reason+"\n"+if(it.availability==PackageAvailability.AVAILABLE) "Available from its listed source." else "Not downloadable in this build."
  }
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Preparation plan")
   .setMessage("For "+profile.title+". Downloads are not started automatically.\n\n"+details)
   .setNegativeButton("Close",null).setPositiveButton("Save plan") { _,_ ->
    readinessPrefs.edit().putString("saved_plan",profile.id).apply(); status.text="Preparation plan saved locally."
   }.show()
 }
 private fun fetchWikipediaOptions() {
  busy=true; status.text="Checking the Kiwix catalogue…"
  worker.execute {
   val result=runCatching { KiwixCatalogClient.wikipediaEnglish() }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    result.onSuccess { entries ->
     if(entries.isEmpty()) status.text="No English Wikipedia options were returned by the catalogue."
     else chooseWikipediaOption(entries)
    }.onFailure { status.text="Could not load the Kiwix catalogue: "+(it.message ?: "Network error") }
   } }
  }
 }
 private fun chooseWikipediaOption(entries:List<KiwixCatalogEntry>) {
  val shown=entries.take(12)
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Choose Wikipedia")
   .setItems(shown.map { it.title+" • "+formatBytes(it.bytes) }.toTypedArray()) { _,which -> confirmWikipediaDownload(shown[which]) }
   .setNegativeButton("Cancel",null).show()
 }
 private fun confirmWikipediaDownload(entry:KiwixCatalogEntry) {
  val available=availableDownloadBytes()
  val enough=entry.bytes==null || available==null || available>entry.bytes
  val message=entry.summary+"\n\nSource: "+entry.downloadUrl+"\nSize: "+formatBytes(entry.bytes)+
   "\nAvailable app storage: "+formatBytes(available)+"\n\nDownloads require internet and can use substantial data. ARK will not start until you confirm."+
   if(enough) "" else "\n\nNot enough app storage is currently available."
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle(entry.title).setMessage(message)
   .setNegativeButton("Cancel",null).setPositiveButton(if(enough) "Download" else "Close") { _,_ ->
    if(enough) runCatching { downloadQueue.enqueue(entry) }.onSuccess { status.text="Download queued. It will appear in your library when complete." }
     .onFailure { status.text="Could not queue download: "+(it.message ?: "Unknown error") }
   }.show()
 }
 private fun availableDownloadBytes():Long? {
  val path=getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)?.path ?: return null
  return runCatching { android.os.StatFs(path).availableBytes }.getOrNull()
 }
 private fun formatBytes(bytes:Long?):String {
  if(bytes==null) return "Not provided"
  val gb=bytes/1_000_000_000.0
  return if(gb>=1) java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits=1 }.format(gb)+" GB"
   else java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits=0 }.format(bytes/1_000_000.0)+" MB"
 }
 private fun downloadPanel() {
  val tasks=downloadQueue.tasks()
  if(tasks.isEmpty()) return
  line("Downloads")
  tasks.forEach { task ->
   val progress=downloadQueue.progress(task)
   line(task.title+"\n"+progress.label)
   if(progress.complete) {
    when {
     task.verified -> action("Add verified "+task.title+" to library") { addDownloadedTask(task,"publisher-verified") }
     task.checksumUrl!=null && task.expectedBytes!=null -> action("Verify "+task.title) { verifyDownloadedTask(task) }
     else -> action("Add "+task.title+" without publisher hash") { addDownloadedTask(task,"publisher-hash-unavailable") }
    }
   }
  }
 }
 private fun addDownloadedTask(task:KiwixDownloadTask, integrity:String) {
  if(busy) return
  downloadQueue.completedUri(task)?.let {
   inspect(it,persistRequested=false,managed=true,packageId=task.packageId,integrity=integrity,publisherFingerprint=task.verifiedFingerprint)
  }
   ?: run { status.text="Completed file is not available; try downloading again." }
 }
 private fun verifyDownloadedTask(task:KiwixDownloadTask) {
  if(busy) return
  val checksumUrl=task.checksumUrl ?: return
  val expectedBytes=task.expectedBytes ?: return
  val uri=downloadQueue.completedUri(task) ?: run { status.text="Completed file is not available."; return }
  busy=true; cancelVerification=false; status.text="Getting publisher checksum…"
  worker.execute {
   val result=runCatching {
    val expected=KiwixChecksumClient.fetch(checksumUrl)
    contentResolver.openInputStream(uri)?.use {
     PackageIntegrity.verify(it,expectedBytes,expected) { cancelVerification || Thread.currentThread().isInterrupted }
    }?.let { it to expected } ?: error("Cannot open downloaded file")
   }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    status.text=when(result.getOrNull()?.first) {
     IntegrityResult.MATCH -> { downloadQueue.markVerified(task.id,result.getOrThrow().second); render(); "Matches the publisher size and SHA-256." }
     IntegrityResult.SIZE_MISMATCH -> "Verification failed: file size does not match the publisher record."
     IntegrityResult.HASH_MISMATCH -> "Verification failed: SHA-256 does not match the publisher record."
     IntegrityResult.CANCELLED -> "Verification cancelled."
     IntegrityResult.INVALID_EXPECTATION -> "Publisher verification details were invalid."
     null -> "Verification failed: "+(result.exceptionOrNull()?.message ?: "Unknown error")
    }
   } }
  }
 }
 private fun assistantPanel() {
  val device=DeviceProfileCollector.collect(this)
  val profile=ReadinessCatalog.profile(readinessPrefs.getString("profile","general") ?: "general")
  val scope=assistantScope()
  val preference=modelPreference()
  val plan=LocalModelPlanner.plan(device,preference)
  line("Ask ARK")
  line("ARK works without an AI model. A future assistant can help organise and explain your locally available information, but it cannot replace the readiness plan, source material or emergency advice.")
  line(device.summary())
  val recommendation=plan.recommended
  if(plan.eligible.isEmpty()) {
   line("No local model tier is currently eligible. "+plan.ineligibleReasons.values.flatten().distinct().joinToString(". ")+". This does not affect the rest of ARK.")
  } else if(recommendation==null) {
   line("Eligible on this device: "+plan.eligible.joinToString { it.title }+". Choose what matters most before ARK recommends one.")
  } else {
   line("Recommended for your "+preference!!.name.lowercase()+" preference: "+recommendation.title+"\nAbout "+formatBytes(recommendation.downloadBytes)+" storage. "+recommendation.description)
  }
  action("Choose model preference") { chooseModelPreference() }
  val installedModel=ModelStore.active(filesDir)
  line(if(installedModel==null) "Offline AI is not set up yet." else "Offline AI model: "+installedModel.originalName+" • "+formatBytes(installedModel.bytes))
  action("Add offline AI model") { if(!busy) modelPicker.launch(arrayOf("application/octet-stream","*/*")) }
  action("Manage knowledge rules") { if(!busy) rulesetPicker.launch(arrayOf("application/json","text/plain","*/*")) }
  val rulesetState=RulesetCatalogue.load(filesDir)
  line(when(rulesetState) {
   is RulesetCatalogueResult.Loaded -> "Knowledge rules installed: "+rulesetState.entries.size
   is RulesetCatalogueResult.Rejected -> "Knowledge rules unavailable: "+rulesetState.reason
  })
  if(installedModel!=null) {
   val question=EditText(this).apply { hint="Exact local article/topic"; setSingleLine(true) }; body.addView(question)
   val answer=TextView(this).apply { setPadding(0,8,0,12) }; body.addView(answer)
   action("Ask ARK") { askLocalAssistant(question.text.toString().trim(),answer) }
  }
  line("Compatibility uses current available memory, free storage with working margin, Android version and processor interface. Charging state does not change compatibility.")
  line("Model downloads are not configured in this build. A recommendation never starts a download, and this screen sends no device or personal information anywhere.")
  line("What ARK can access: "+scope.summary())
  action("Choose what ARK can access") { chooseAssistantScope() }
  action("Review assistant context") {
   val packet=AssistantContextBuilder.build(profile,archives.map {
    AssistantArchiveCandidate(it.optString("name","Knowledge archive"),it.optString("packageId").takeIf(String::isNotBlank),it.optString("integrity"))
   }, assistantResourceCandidates(), scope)
   androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Local assistant context")
    .setMessage(packet.displayText()).setPositiveButton("Close",null).show()
  }
  action("How local intelligence stays bounded") {
   androidx.appcompat.app.AlertDialog.Builder(this).setTitle("How it works")
    .setMessage("You choose whether to install a model. Before an assistant can use information, ARK will show what is included. It will receive the selected situation, confirmed resources and relevant local material—not private file locations. It must show sources and uncertainty, and it cannot silently change the readiness plan.")
    .setPositiveButton("Close",null).show()
  }
 }
 private fun importLocalModel(uri:Uri) {
  busy=true; status.text="Importing local synthesis model…"
  worker.execute {
   val result=runCatching {
    var name="model.litertlm"
    contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
     if(it.moveToFirst()) name=it.getString(0) ?: name
    }
    contentResolver.openInputStream(uri)?.use { ModelStore.install(filesDir,name,it) { candidate -> LiteRtLmSynthesisRuntime.openWithDeadline(candidate,SynthesisRuntimeLimits().timeoutMillis).use { } } }
     ?: error("Cannot open selected model.")
   }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    status.text=result.fold(
     { "Local synthesis model installed. SHA-256 "+it.sha256.take(12)+"…" },
     { "Model import failed: "+(it.message ?: "Unknown error") }
    )
    render()
   } }
  }
 }
 private fun stageRulesetImport(uri:Uri) {
  busy=true;status.text="Checking RULESET…"
  worker.execute {
   val staged=runCatching {
    val bytes=contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot open RULESET.")
    require(bytes.isNotEmpty() && bytes.size<=4*1024*1024) { "RULESET must be between 1 byte and 4 MiB." }
    var name="Imported RULESET"
    contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) name=it.getString(0) ?: name }
    val sha=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    val existing=(RulesetCatalogue.load(filesDir) as? RulesetCatalogueResult.Loaded)?.entries?.singleOrNull()?.manifest
    val stableId=existing?.id ?: ("local.ruleset."+sha.take(16))
    val nextVersion=existing?.let { (it.version.toIntOrNull()?.plus(1) ?: 2).toString() } ?: "1"
    val manifest=PackageManifest(stableId,nextVersion,name,"User-approved local import","https://local.invalid/ruleset","json",bytes.size.toLong(),sha,"user-supplied",false,listOf("und"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
    when(val verified=RulesetIntegrityVerifier.verify(manifest,bytes)) {
     is RulesetIntegrityResult.Rejected -> error(verified.reason)
     is RulesetIntegrityResult.Verified -> Unit
    }
    when(val parsed=RulesetRegistry.register((RulesetIntegrityVerifier.verify(manifest,bytes) as RulesetIntegrityResult.Verified).payload)) {
     is RulesetRegistrationResult.Rejected -> error(parsed.reason)
     is RulesetRegistrationResult.Registered -> Unit
    }
    Triple(manifest,bytes,name)
   }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    staged.onFailure { status.text="RULESET rejected: "+(it.message ?: "Invalid RULESET") }
    staged.onSuccess { (manifest,bytes,name) ->
     androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Approve exact RULESET?")
      .setMessage(name+"\nSHA-256: "+manifest.sha256+"\n\nApproval grants these exact verified bytes semantic authority. Changed bytes require new approval.")
      .setNegativeButton("Cancel",null).setPositiveButton("Approve") { _,_ ->
       worker.execute {
        val result=runCatching {
         val approval=RulesetApprovalStore.approveExact(filesDir,manifest,bytes)
         val installed=RulesetInstaller.install(filesDir,manifest,bytes,approval)
         val record=(installed as? RulesetInstallResult.Installed)?.record ?: error((installed as RulesetInstallResult.Rejected).reason)
         when(val recorded=RulesetCatalogue.record(filesDir,record)) {
          is RulesetCatalogueResult.Loaded -> Unit
          is RulesetCatalogueResult.Rejected -> error(recorded.reason)
         }
        }
        runOnUiThread { if(!isDestroyed) { status.text=result.fold({"RULESET installed and explicitly approved."},{"RULESET installation failed: "+(it.message ?: "Unknown error")});render() } }
       }
      }.show()
    }
   } }
  }
 }

 private fun askLocalAssistant(question:String,answer:TextView) {
  if(busy) return
  clearAssistantAnswerInteractions(answer)
  if(!assistantScope().includeKnowledgeReferences) { answer.text="Assistant knowledge access is disabled."; return }
  val model=ModelStore.active(filesDir) ?: run { answer.text="Set up Offline AI first."; return }
  if(question.isBlank()) { answer.text="Enter a question."; return }
  busy=true; status.text="Selecting exact local evidence…"
  worker.execute {
   val result=runCatching {
    val selection=ExactEvidenceSelector.select(question,archives.map { archive ->
     ExactEvidenceArchive(archive.optString("name","Archive")) {
      withInstalledArchive(archive) { source,header,packageId ->
       val found=ZimDirectory.findExact(source,header,question) ?: return@withInstalledArchive null
       val entry=ZimDirectory.resolveRedirect(source,header,found)
       require(entry.kind==ZimEntryKind.CONTENT) { "Resolved entry is not content." }
       ZimCluster.readBlobWithProvenance(source,header,entry,packageId,source.fingerprint.sha256)
      }
     }
    })
    val authorities=RulesetCatalogue.loadAuthorities(filesDir)
    val proposition=when(val resolved=PropositionResolver.resolve(selection,authorities)) {
     is PropositionResolution.Resolved -> resolved.propositionId
     is PropositionResolution.Unavailable -> error(resolved.reason)
    }
    val query=DeterministicQueryOrchestrator.evaluate(proposition,selection,authorities)
    LiteRtLmSynthesisRuntime.openWithDeadline(model.file,SynthesisRuntimeLimits().timeoutMillis).use { runtime ->
     SynthesisOrchestrator.run(query,ManagedRuntimeAdapter(runtime))
    }
   }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    result.onSuccess { run -> when(run) {
     is SynthesisRunResult.Completed -> renderSynthesisAnswer(answer,run)
     is SynthesisRunResult.Refused -> setPlainAssistantAnswer(answer,"No validated answer: "+run.reasons.joinToString("; "))
    } }.onFailure { setPlainAssistantAnswer(answer,"No validated answer: "+(it.message ?: "Offline AI could not complete the answer.")) }
    status.text="Answer completed on this device."
   } }
  }
 }

 private fun clearAssistantAnswerInteractions(answer:TextView) {
  answer.setOnClickListener(null)
  answer.movementMethod=null
  answer.linksClickable=false
 }

 private fun setPlainAssistantAnswer(answer:TextView,text:String) {
  clearAssistantAnswerInteractions(answer)
  answer.text=text
 }

 private fun renderSynthesisAnswer(answer:TextView,run:SynthesisRunResult.Completed) {
  clearAssistantAnswerInteractions(answer)
  val rendered=SpannableStringBuilder()
  SynthesisPresentation.lines(run.output).forEachIndexed { lineIndex,line ->
   if(lineIndex>0) rendered.append("\n\n")
   rendered.append(line.displayText)
   if(line.citationControls.isNotEmpty()) {
    rendered.append("\n")
    line.citationControls.forEachIndexed { citationIndex,evidence ->
     if(citationIndex>0) rendered.append("  ")
     val start=rendered.length
     rendered.append("Source ").append(evidence.citationId)
     rendered.setSpan(object:ClickableSpan() {
      override fun onClick(widget:View) { showSynthesisSources(listOf(evidence)) }
     },start,rendered.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
   }
  }
  answer.text=rendered
  answer.linksClickable=true
  answer.movementMethod=LinkMovementMethod.getInstance()
 }

 private fun showSynthesisSources(evidence:List<SynthesisEvidence>) {
  val box=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(24,8,24,8) }
  evidence.forEach { e ->
   box.addView(TextView(this).apply { text=e.citationId+" • "+(e.support?.name ?: "UNASSESSED")+"\n"+e.source.packageId+" → "+e.source.documentId+" → "+e.source.revision+" → "+(e.source.spanId ?: "");setPadding(0,12,0,4) })
   box.addView(TextView(this).apply { text=e.text;setTextIsSelectable(true);setPadding(0,0,0,12) })
  }
  val title=if(evidence.size==1) "Source details" else "Source detailss"
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title).setView(ScrollView(this).apply { addView(box) }).setPositiveButton("Close",null).show()
 }

 private fun modelPreference():ModelPreference? =
  assistantPrefs.getString("model_preference",null)?.let { runCatching { ModelPreference.valueOf(it) }.getOrNull() }
 private fun chooseModelPreference() {
  val values=ModelPreference.entries
  val labels=arrayOf("Quality","Speed","Battery efficiency","Storage footprint","Context capacity")
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("What matters most?")
   .setItems(labels) { _,which ->
    assistantPrefs.edit().putString("model_preference",values[which].name).apply()
    render()
   }.setNegativeButton("Cancel",null).show()
 }
 private fun assistantScope()=AssistantScope(
  assistantPrefs.getBoolean("situation",true),
  assistantPrefs.getBoolean("knowledge",true),
  assistantPrefs.getBoolean("resources",false)
 )
 private fun chooseAssistantScope() {
  val scope=assistantScope()
  val labels=arrayOf("Starting situation","Knowledge references","Resource inventory")
  val checked=booleanArrayOf(scope.includeSituation,scope.includeKnowledgeReferences,scope.includeResourceInventory)
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("What ARK can access")
   .setMessage("Choose what a future local assistant may use. You can change this at any time.")
   .setMultiChoiceItems(labels,checked) { _,which,isChecked -> checked[which]=isChecked }
   .setNegativeButton("Cancel",null).setPositiveButton("Save") { _,_ ->
    assistantPrefs.edit().putBoolean("situation",checked[0]).putBoolean("knowledge",checked[1]).putBoolean("resources",checked[2]).apply()
    render()
   }.show()
 }
 private fun assistantResourceCandidates():List<AssistantResourceCandidate> {
  val items=try { JSONArray(getSharedPreferences("resources",MODE_PRIVATE).getString("items","[]") ?: "[]") } catch (_:Exception) { JSONArray() }
  return (0 until items.length()).mapNotNull { index ->
   items.optJSONObject(index)?.let { item ->
    val name=item.optString("name").trim()
    val unit=item.optString("unit").trim()
    if(name.isBlank() || unit.isBlank()) null else AssistantResourceCandidate(name,item.optDouble("quantity"),unit)
   }
  }
 }
 private fun resourceInventory() {
  line("Resource inventory — stored only on this device.")
  val store=getSharedPreferences("resources",MODE_PRIVATE)
  val items=try { JSONArray(store.getString("items","[]") ?: "[]") } catch (_:Exception) { JSONArray() }
  for(i in 0 until items.length()) {
   val item=items.optJSONObject(i) ?: continue
   line(item.optString("name")+": "+item.optString("quantity")+" "+item.optString("unit"))
   action("Remove "+item.optString("name")) {
    val updated=JSONArray()
    for(j in 0 until items.length()) if(j!=i) updated.put(items.get(j))
    store.edit().putString("items",updated.toString()).apply(); render()
   }
  }
  action("Add resource") {
   val fields=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
   val name=EditText(this).apply { hint="Resource name"; setSingleLine(true) }
   val quantity=EditText(this).apply { hint="Quantity"; inputType=8194 }
   val unit=EditText(this).apply { hint="Unit (L, kg, items)"; setSingleLine(true) }
   fields.addView(name); fields.addView(quantity); fields.addView(unit)
   androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Add resource").setView(fields).setNegativeButton("Cancel",null).setPositiveButton("Save") { _,_ ->
    val n=name.text.toString().trim(); val u=unit.text.toString().trim(); val q=quantity.text.toString().toDoubleOrNull()
    if(n.isBlank() || u.isBlank() || n.length>100 || u.length>30 || q==null || !q.isFinite() || q<0 || items.length()>=500) status.text="Invalid resource or inventory limit reached."
    else { items.put(JSONObject().put("name",n).put("quantity",q).put("unit",u)); store.edit().putString("items",items.toString()).apply(); render() }
   }.show()
  }
 }
 private fun resourceCalculator() {
  line("Resource duration calculator — arithmetic only, not recommended consumption.")
  val stock=EditText(this).apply { hint="Available quantity (litres, kg, or units)"; inputType=8194 }
  val people=EditText(this).apply { hint="Number of people"; inputType=2 }
  val rate=EditText(this).apply { hint="Quantity used per person per day"; inputType=8194 }
  body.addView(stock); body.addView(people); body.addView(rate)
  val result=TextView(this); body.addView(result)
  action("Calculate duration") {
   val days=ResourceMath.days(stock.text.toString().toDoubleOrNull(),people.text.toString().toIntOrNull(),rate.text.toString().toDoubleOrNull())
   result.text=if(days==null) "Enter valid positive quantities and a whole number of people." else "Estimated duration: "+java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits=2 }.format(days)+" days at the entered usage rate. This does not establish a safe ration."
  }
 }
 private fun preparednessChecklist() {
  line("Personal preparedness checklist — planning aid, not emergency instructions.")
  val items=listOf("Emergency contacts recorded","Household meeting plan recorded","Essential medication list available","Drinking water supplies checked","Food supplies checked","Lighting and batteries checked","Important documents accessible","Offline knowledge files available")
  val checks=getSharedPreferences("preparedness",MODE_PRIVATE)
  items.forEachIndexed { index,item ->
   body.addView(CheckBox(this).apply {
    text=item
    isChecked=checks.getBoolean("v1_item_"+index,false)
    setOnCheckedChangeListener { _,checked -> checks.edit().putBoolean("v1_item_"+index,checked).apply() }
   })
  }
  action("Reset checklist") {
   androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Reset preparedness checklist?").setNegativeButton("Cancel",null).setPositiveButton("Reset") { _,_ -> checks.edit().clear().apply(); render() }.show()
  }
 }
 private fun openSource(url:String) {
  try {
   val uri=Uri.parse(url)
   require(uri.scheme=="https" && !uri.host.isNullOrBlank())
   startActivity(Intent(Intent.ACTION_VIEW,uri))
  } catch (_:Exception) { status.text="No browser available to open this source." }
 }
 private fun <T> withInstalledArchive(
  archive:JSONObject,
  read:(BoundZimArchive,ZimHeader,String)->T
 ):T {
  val bytes=archive.optLong("contentBytes",-1)
  val hash=archive.optString("contentSha256")
  val packageId=archive.optString("packageId")
  require(bytes>0 && hash.isNotBlank() && packageId.isNotBlank()) { BoundZimArchive.REVALIDATION_REQUIRED }
  val uri=Uri.parse(archive.optString("uri"))
  return SafRandomAccessSource(contentResolver,uri).use { source ->
   val bound=BoundZimArchive.open(source,ArchiveFingerprint(bytes,hash))
   read(bound,bound.header,packageId)
  }
 }
 private fun checkAccess(archive:JSONObject) {
  busy=true; status.text="Checking installed archive…"
  worker.execute {
   val result=runCatching {
    withInstalledArchive(archive) { _,header,_ ->
     "Archive binding and structure verified. "+header.entries+" entries and "+header.clusters+" data groups found. Article decoding depends on the entry compression and current safety bounds."
    }
   }
   runOnUiThread { if(!isDestroyed) { busy=false; status.text=result.getOrElse { "Archive check failed: "+(it.message ?: "This storage provider does not support the needed file access.") } } }
  }
 }
 private fun previewEntries(archive:JSONObject) {
  busy=true; status.text="Reading archive index…"
  worker.execute {
   val result=runCatching {
    withInstalledArchive(archive) { source,header,_ ->
     ZimDirectory.preview(source,header,12).joinToString("\n") { entry ->
      val name=entry.title.ifBlank { entry.path }.take(96)
      entry.kind.label+": "+name
     }
    }
   }
   runOnUiThread { if(!isDestroyed) { busy=false; status.text=result.fold(
    { preview -> if(preview.isBlank()) "No index entries were found." else "Archive index preview:\n"+preview },
    { "Could not read archive index: "+(it.message ?: "Unknown error") }
   ) } }
  }
 }
 private fun readFirstEntry(archive:JSONObject,originalOnly:Boolean=false) {
  busy=true; status.text="Opening archive entry…"
  worker.execute {
   val result=runCatching {
    withInstalledArchive(archive) { source,header,packageId ->
     val entry=ZimDirectory.preview(source,header,48).firstOrNull { it.kind==ZimEntryKind.CONTENT }
      ?: error("No content entry was found in the first part of the index.")
     val read=ZimCluster.readBlobWithProvenance(source,header,entry,packageId,source.fingerprint.sha256)
     val bytes=read.bytes
     val raw=String(bytes,Charsets.UTF_8)
     val text=if(originalOnly) raw else raw.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]")," ").trim()
     require(text.isNotBlank()) { "The first readable item is empty." }
     val mode=if(originalOnly) "Decoded source preview (UTF-8)" else "Readable source preview"
     val excerpt=text.take(4000)
     val truncation=if(text.length>excerpt.length) "\n[Preview truncated; archive unchanged]" else ""
     mode+"\n"+entry.title.ifBlank { entry.path }+"\n"+read.sourceRef.packageId+" → "+read.sourceRef.documentId+" → "+read.sourceRef.revision+" → "+read.sourceRef.spanId+"\n\n"+excerpt+truncation
    }
   }
   runOnUiThread { if(!isDestroyed) { busy=false; status.text=result.fold(
    { text -> text },
    { "Could not open an entry: "+(it.message ?: "Unknown error") }
   ) } }
  }
 }
 private fun verificationDialog(uri:Uri) {
  val fields=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(24,8,24,8) }
  val size=EditText(this).apply { hint="Expected size in bytes"; inputType=android.text.InputType.TYPE_CLASS_NUMBER }
  val hash=EditText(this).apply { hint="Expected SHA-256"; setSingleLine(true) }
  fields.addView(size); fields.addView(hash)
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Verify archive").setMessage("Use size and SHA-256 from a trusted publisher. Matching values do not establish authenticity. Large archives may take a long time.").setView(fields).setNegativeButton("Cancel",null).setPositiveButton("Verify") { _,_ ->
   val bytes=size.text.toString().toLongOrNull()
   val expected=hash.text.toString().trim()
   if(bytes==null || bytes<=0 || !expected.matches(Regex("[a-fA-F0-9]{64}"))) status.text="Enter a valid byte count and SHA-256."
   else verifyArchive(uri,bytes,expected)
  }.show()
 }
 private fun verifyArchive(uri:Uri,bytes:Long,hash:String) {
  if(busy) return
  busy=true; cancelVerification=false
  status.text="Verifying archive; no file is copied."
  val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Checking archive integrity").setMessage("Reading archive in bounded chunks.").setCancelable(false).setNegativeButton("Cancel") { _,_ -> cancelVerification=true; status.text="Cancellation requested…" }.create()
  dialog.show()
  worker.execute {
   val result=runCatching { contentResolver.openInputStream(uri)?.use { PackageIntegrity.verify(it,bytes,hash) { cancelVerification || Thread.currentThread().isInterrupted } } ?: error("Cannot open archive") }
   runOnUiThread {
    if(!isDestroyed) {
     dialog.dismiss(); busy=false
     status.text=result.fold({ when(it) {
      IntegrityResult.MATCH -> "Matches supplied size and SHA-256. Publisher trust not established."
      IntegrityResult.SIZE_MISMATCH -> "Verification failed: size mismatch."
      IntegrityResult.HASH_MISMATCH -> "Verification failed: SHA-256 mismatch."
      IntegrityResult.CANCELLED -> "Verification cancelled."
      IntegrityResult.INVALID_EXPECTATION -> "Invalid expected size or hash."
     } }, { "Verification failed: "+(it.message ?: "Read error") })
    }
   }
  }
 }
 private fun inspect(
  uri:Uri,persistRequested:Boolean=true,managed:Boolean=false,packageId:String?=null,
  integrity:String="unverified",publisherFingerprint:ArchiveFingerprint?=null
 ) {
  busy=true; status.text="Checking archive content and header…"
  worker.execute {
   val result=runCatching {
    require(integrity!="publisher-verified" || publisherFingerprint!=null) { BoundZimArchive.REVALIDATION_REQUIRED }
    val (header,fingerprint)=SafRandomAccessSource(contentResolver,uri).use { source ->
     val bound=BoundZimArchive.open(source,publisherFingerprint)
     bound.header to bound.fingerprint
    }
    var name="ZIM archive"
    contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) name=it.getString(0) ?: name }
    JSONObject().put("uri",uri.toString()).put("name",name).put("format",header.format).put("entries",header.entries).put("managed",managed).put("packageId",packageId ?: ("zim."+header.archiveId)).put("archiveId",header.archiveId).put("integrity",integrity)
     .put("contentBytes",fingerprint.bytes).put("contentSha256",fingerprint.sha256)
   }
   runOnUiThread {
    if(!isDestroyed) {
     busy=false
     result.onSuccess { a ->
      try {
       var retained=false
       if(persistRequested) retained=runCatching { contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); true }.getOrDefault(false)
       a.put("retained",retained)
       archives.removeAll { it.optString("uri")==uri.toString() }; archives.add(a); save()
       status.text=if(retained || managed) "Added to library." else "Opened successfully. To keep access after restart, add the file from ARK’s file picker."
       page="Library"; render()
      } catch (_:Exception) { status.text="The file was recognized, but ARK could not add it to the library." }
     }.onFailure { status.text="Unable to register archive: "+(it.message ?: "Read failed") }
    }
   }
  }
 }
 override fun onDestroy() { cancelVerification=true; worker.shutdownNow(); super.onDestroy() }
}
