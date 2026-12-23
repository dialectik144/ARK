package org.dialectik.ark

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.widget.*
import android.view.View
import java.io.File
import androidx.activity.OnBackPressedCallback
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
 private val cataloguePrefs by lazy { getSharedPreferences("catalogue", MODE_PRIVATE) }
 private val assistantPrefs by lazy { getSharedPreferences("assistant_scope", MODE_PRIVATE) }
 private val savedPrefs by lazy { getSharedPreferences("saved_sources", MODE_PRIVATE) }
 private val readerPrefs by lazy { getSharedPreferences("reader", MODE_PRIVATE) }
 private val downloadQueue by lazy { KiwixDownloadQueue(this) }
 private val modelDownloadQueue by lazy { ModelDownloadQueue(this) }
 private val archives = mutableListOf<JSONObject>()
 private lateinit var body: LinearLayout
 private lateinit var status: TextView
 private lateinit var ui: ArkUi
 private lateinit var heading: TextView
 private lateinit var subheading: TextView
 private lateinit var emergencyStrip: TextView
 private lateinit var scroll: ScrollView
 private val navigationButtons = mutableMapOf<ArkPage, TextView>()
 private var page = ArkPage.HOME
 private var setupOrigin = ArkPage.MORE
 private var emergencyOrigin = ArkPage.HOME
 private var libraryQuery = ""
 private var libraryDomain: KnowledgeDomain? = null
 private var searchQuery = ""
 private var searchResult: Pair<ExactEvidenceSelection, QueryOrchestrationResult>? = null
 private var searchDisplayTitles = SearchDisplayTitles()
 private var searchRelatedArticles: List<RelatedArticleHit> = emptyList()
 private var searchRelatedProblems: List<String> = emptyList()
 private var searchResultsView: LinearLayout? = null
 private var searchField: EditText? = null
 private var assistantAnswerView: LinearLayout? = null
 private var lastAssistantResult: Result<SynthesisRunResult>? = null
 private var draftAnswerView: LinearLayout? = null
 private var lastDraftResult: Result<DraftAnswer>? = null
 private var lastNoEvidenceState: NoEvidenceState? = null
 private var lastDraftQuestion = ""
 private var pendingDraft = false
 private var lastQuestion = ""
 private var pendingQuestion = false
 private var statusDetails: String? = null
  private var busy = false
  private var profilePersistenceUnconfirmed = false
  private var profileBeforeUnconfirmedSave: UserProfile? = null
  private var situationPersistenceUnconfirmed = false
  private var situationBeforeUnconfirmedWrite: SituationRecord? = null
 private var modelOptions: List<ModelCatalogEntry> = emptyList()
 private var modelOptionsFromCache = false
 private var modelActivity: String? = null
 private var modelCheckFailedSha: String? = null
 private var modelIntegrityVerifiedSha: String? = null
 private var directoryQuery = ""
 private var directoryCategory: KnowledgeTopic? = null
 private var supplyQuery = ""
 @Volatile private var cancelVerification = false
 @Volatile private var bodyTermIndexToken: java.util.concurrent.atomic.AtomicBoolean? = null
 private val picker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if (uri != null && !busy) inspect(uri)
 }
 private val rulesetPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if(uri!=null && !busy) stageRulesetImport(uri)
 }
 private val modelPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if (uri != null && !busy) showModelImportPreflight(uri)
 }
 private var pendingExportScope: PortabilityScope? = null
 private val exportBackupPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")) { uri ->
  val scope = pendingExportScope
  pendingExportScope = null
  if (uri != null && scope != null && !busy) writePortabilityExport(uri, scope)
 }
 private val importBackupPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
  if (uri != null && !busy) previewPortabilityBackup(uri)
 }
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  ui = ArkUi(this)
  page = savedInstanceState?.getString("ark_page")?.let { saved -> ArkPage.entries.firstOrNull { it.name == saved } } ?: ArkPage.HOME
  setupOrigin = savedInstanceState?.getString("ark_setup_origin")?.let { saved -> ArkPage.entries.firstOrNull { it.name == saved } } ?: ArkPage.MORE
  emergencyOrigin = savedInstanceState?.getString("ark_emergency_origin")?.let { saved -> ArkPage.entries.firstOrNull { it.name == saved } } ?: ArkPage.HOME
  if (page == ArkPage.EMERGENCY && emergencyOrigin == ArkPage.EMERGENCY) emergencyOrigin = ArkPage.HOME
  WindowCompat.setDecorFitsSystemWindows(window, false)
  WindowCompat.getInsetsController(window, window.decorView).apply {
   isAppearanceLightStatusBars = !ui.dark
   isAppearanceLightNavigationBars = !ui.dark
  }
  val root = LinearLayout(this).apply {
   orientation = LinearLayout.VERTICAL
   setBackgroundColor(ui.background)
  }
  setContentView(root)
  val nav = LinearLayout(this).apply {
   gravity = android.view.Gravity.CENTER_VERTICAL
   orientation = LinearLayout.HORIZONTAL
   setBackgroundColor(ui.surface)
   elevation = ui.dp(8).toFloat()
   setPadding(ui.dp(6), ui.dp(5), ui.dp(6), ui.dp(5))
  }
  ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
   val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
   val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
   val chromeVisible = if (insets.isVisible(WindowInsetsCompat.Type.ime())) View.GONE else View.VISIBLE
   nav.visibility = chromeVisible
   if (::emergencyStrip.isInitialized) emergencyStrip.visibility = chromeVisible
   view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
   insets
  }
  heading = ui.label("", ArkUi.TextRole.TITLE).apply {
   setPadding(ui.dp(20), ui.dp(14), ui.dp(20), ui.dp(0))
   ViewCompat.setAccessibilityHeading(this, true)
  }
  root.addView(heading)
  subheading = ui.label("", ArkUi.TextRole.MUTED).apply {
   setPadding(ui.dp(20), ui.dp(0), ui.dp(20), ui.dp(6))
  }
  root.addView(subheading)
  scroll = ScrollView(this).apply { isFillViewport = true }
  val frame = FrameLayout(this)
  body = LinearLayout(this).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(28))
   isFocusableInTouchMode = true
  }
  frame.addView(body, FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL))
  frame.addOnLayoutChangeListener { view, left, _, right, _, _, _, _, _ ->
   val width = minOf(right - left, ui.dp(680))
   if (width > 0 && body.layoutParams.width != width) body.layoutParams = body.layoutParams.apply { this.width = width }
  }
  scroll.addView(frame)
  root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
  status = ui.label("", ArkUi.TextRole.MUTED).apply {
   setPadding(ui.dp(20), ui.dp(6), ui.dp(20), ui.dp(6))
   maxLines = 2
   ellipsize = android.text.TextUtils.TruncateAt.END
   accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
   visibility = View.GONE
   addTextChangedListener(object : android.text.TextWatcher {
    override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
     statusDetails = null
     visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
    }
    override fun afterTextChanged(text: android.text.Editable?) {}
   })
   setOnClickListener { if (text.isNotBlank()) showDetails("Activity details", statusDetails ?: text.toString()) }
  }
  root.addView(status)
  ArkPage.tabs.forEach { tab ->
   val button = ui.tab(tab.tabLabel, tabIcon(tab)) { navigate(tab) }
   navigationButtons[tab] = button
   nav.addView(button, LinearLayout.LayoutParams(0, -1, 1f))
  }
  emergencyStrip = ui.label("", ArkUi.TextRole.BODY).apply {
   typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
   setTextColor(ui.emergency)
   gravity = android.view.Gravity.CENTER
   minimumHeight = ui.dp(48)
   setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10))
   background = ui.shapeForStrip()
   contentDescription = "Emergency information and calling, always available"
   setOnClickListener { if (page != ArkPage.EMERGENCY) navigate(ArkPage.EMERGENCY) }
  }
  root.addView(emergencyStrip, LinearLayout.LayoutParams(-1, -2).apply {
   leftMargin = ui.dp(20); rightMargin = ui.dp(20); bottomMargin = ui.dp(8)
  })
  root.addView(nav, LinearLayout.LayoutParams(-1, -2))
  ViewCompat.requestApplyInsets(root)
  onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
   override fun handleOnBackPressed() {
    val parent = if (page == ArkPage.EMERGENCY) emergencyOrigin.takeIf { it != ArkPage.EMERGENCY } ?: ArkPage.HOME else page.backDestination(setupOrigin)
    if (parent != null) navigate(parent) else {
     isEnabled = false
     onBackPressedDispatcher.onBackPressed()
     isEnabled = true
    }
   }
  })
  try { val a=JSONArray(prefs.getString("archives","[]") ?: "[]"); for(i in 0 until a.length()) archives.add(a.getJSONObject(i)) } catch (_: Exception) { status.text="Saved library metadata could not be loaded." }
  if(migrateArchiveIdentities()) saveNow()
  modelOptions=ModelCatalogueCache.load(filesDir)
  modelOptionsFromCache=modelOptions.isNotEmpty()
  render()
  handleIncoming(intent)
 }
 override fun onSaveInstanceState(outState: Bundle) {
  outState.putString("ark_page", page.name)
  outState.putString("ark_setup_origin", setupOrigin.name)
  outState.putString("ark_emergency_origin", emergencyOrigin.name)
  super.onSaveInstanceState(outState)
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
 private fun line(text: String) = body.addView(ui.label(text))
 private fun action(text: String, primary: Boolean = false, onClick: () -> Unit) {
  body.addView(ui.button(text, primary, onClick))
 }
 private fun save() { prefs.edit().putString("archives",JSONArray(archives).toString()).apply() }
 private fun saveNow() { prefs.edit().putString("archives",JSONArray(archives).toString()).commit() }
 // Rewrites only packageId for legacy manual imports; every other archive field is left unchanged.
 private fun migrateArchiveIdentities():Boolean {
  var changed=false
  archives.forEach { archive ->
   val current=archive.optString("packageId")
   val normalization=KnowledgeIdentity.normalizeImportedArchiveIdentity(current,archive.optString("name"),archive.optString("archiveId"))
   if(normalization is ImportedArchiveIdentityNormalization.Migrated) { archive.put("packageId",normalization.packageId); changed=true }
  }
  return changed
 }

 private fun navigate(destination: ArkPage) {
  if (page == destination) {
   scroll.scrollTo(0, 0)
   return
  }
  if (destination == ArkPage.SETUP) setupOrigin = page
  if (destination == ArkPage.EMERGENCY && page != ArkPage.EMERGENCY) emergencyOrigin = page
  if (page == ArkPage.SEARCH) {
   searchQuery = ""
   searchResult = null
   searchDisplayTitles.clear()
   searchRelatedArticles = emptyList()
   searchRelatedProblems = emptyList()
  }
  if (page == ArkPage.ASK) {
   lastQuestion = ""
   lastAssistantResult = null
   pendingQuestion = false
   lastDraftQuestion = ""
   lastDraftResult = null
   lastNoEvidenceState = null
   pendingDraft = false
  }
  page = destination
  render(resetScroll = true)
 }

 private fun render(resetScroll: Boolean = false) {
  val previousScroll = if (resetScroll) 0 else scroll.scrollY
  val destination = page
  body.removeAllViews()
  searchResultsView = null
   searchField = null
  assistantAnswerView = null
  navigationButtons.forEach { (tab, button) -> ui.selectTab(button, tab == page.tab) }
  heading.text = page.label
   subheading.text = pageSubtitle(page)
   subheading.visibility = if (pageSubtitle(page).isBlank()) View.GONE else View.VISIBLE
   emergencyStrip.text = "Emergency · call " + emergencyNumberForRegion(currentRegion())
   emergencyStrip.visibility = if (page == ArkPage.EMERGENCY) View.GONE else View.VISIBLE
  when (page) {
   ArkPage.HOME -> renderHome()
   ArkPage.LIBRARY -> renderLibrary()
   ArkPage.SEARCH -> renderSearch()
   ArkPage.ASK -> renderAsk()
   ArkPage.MORE -> renderMore()
   ArkPage.ACQUIRE -> renderAcquire()
   ArkPage.KNOWLEDGE_DIRECTORY -> renderKnowledgeDirectory()
   ArkPage.SETUP -> assistantSettings()
    ArkPage.PREPAREDNESS -> renderPreparedness()
    ArkPage.PROFILE -> renderUserProfile()
    ArkPage.SITUATION -> renderSituation()
    ArkPage.EMERGENCY_PLAN -> renderEmergencyPlan()
   ArkPage.SUPPLIES -> resourceInventory()
   ArkPage.CALCULATOR -> resourceCalculator()
    ArkPage.EMERGENCY -> renderEmergency()
  }
  scroll.post { if (page == destination) scroll.scrollTo(0, previousScroll) }
 }

 private fun pageSubtitle(p: ArkPage): String = when (p) {
  ArkPage.HOME -> "Offline knowledge & preparedness"
  ArkPage.LIBRARY -> "Installed on this device"
  ArkPage.SEARCH -> "Articles, packs and sources"
  ArkPage.ASK -> "Grounded in your offline library"
  ArkPage.MORE -> "Tools & settings"
  ArkPage.ACQUIRE -> "Add knowledge to this device"
  ArkPage.KNOWLEDGE_DIRECTORY -> "Official collections by topic and region"
  ArkPage.SETUP -> "AI model, answer checking and access"
  ArkPage.PREPAREDNESS -> "Practical household readiness"
  ArkPage.PROFILE -> "Your region and context · stored on this device"
  ArkPage.SITUATION -> "Your report · stored on this device"
  ArkPage.EMERGENCY_PLAN -> "Stored only on this device"
  ArkPage.SUPPLIES -> "Your household inventory"
  ArkPage.CALCULATOR -> "How long supplies last"
  ArkPage.EMERGENCY -> "Immediate help, offline"
 }

 /** Live download tallies from the real queues, excluding tasks already in the library. */
 private fun downloadTallies(): Triple<Int, Int, Int> {
  var active = 0; var blocked = 0; var completedUnverified = 0
  downloadQueue.tasks().filter { task ->
   val uri = downloadQueue.completedUri(task)
   archives.none { it.optString("localPath").isNotBlank() && it.optString("localPath") == task.localPath } &&
    (uri == null || archives.none { it.optString("uri") == uri.toString() })
  }.forEach { task ->
   val progress = downloadQueue.progress(task)
   when {
    progress.failed -> blocked++
    progress.complete -> completedUnverified++
    else -> active++
   }
  }
  modelDownloadQueue.tasks().forEach { task ->
   val progress = modelDownloadQueue.progress(task)
   when {
    progress.complete -> completedUnverified++
    progress.pending -> active++
    else -> blocked++
   }
  }
  return Triple(active, blocked, completedUnverified)
 }

 private fun readyPacks(): List<JSONObject> = archives.filter { archiveHasAccess(it) && archiveHasBinding(it) }

 private fun fieldDeskInput(): FieldDeskInput {
  val inspection = ModelStore.inspect(filesDir, verifyDigest = false)
  val (active, blocked, completed) = downloadTallies()
  return FieldDeskInput(
   readyPacks = readyPacks().size,
   verifiedPacks = archives.count { it.optString("integrity") == "publisher-verified" && archiveHasAccess(it) && archiveHasBinding(it) },
   packsNeedingAttention = archives.count { !(archiveHasAccess(it) && archiveHasBinding(it)) },
   activeDownloads = active, blockedDownloads = blocked, completedUnverifiedDownloads = completed,
   modelAbsent = inspection.state == InstalledModelState.ABSENT,
   modelDamaged = inspection.state == InstalledModelState.DAMAGED ||
    (inspection.state == InstalledModelState.METADATA_ONLY && inspection.model?.sha256 == modelCheckFailedSha),
   regionConfigured = currentRegion() != "Global",
   checkingAvailable = checkingStatus() == AnswerCheckingStatus.AVAILABLE,
   openConfirmedActions = loadPreparednessActions().count { it.status == PreparednessActionStatus.CONFIRMED }
  )
 }

 /** Last article actually served by the Reader for a ready pack, if any. */
 private fun continueReadingMark(archive: JSONObject): ReadingMark? {
  val identity = runCatching {
   ReaderArchiveIdentity(archive.optString("packageId"), archive.optString("contentSha256"))
  }.getOrNull() ?: return null
  return ReaderContinuity.decodeHistory(readerPrefs.getString(ReaderContinuity.exactHistoryKey(identity), null))
 }

 private fun loadSavedSources(): List<SavedSource> = try {
  val arr = JSONArray(savedPrefs.getString("items", "[]") ?: "[]")
  (0 until arr.length()).mapNotNull { i ->
   val o = arr.optJSONObject(i) ?: return@mapNotNull null
   val title = o.optString("title"); val text = o.optString("text")
   if (title.isBlank() || text.isBlank()) null
   else SavedSource(title, o.optString("source"), text, o.optLong("savedAt", 0))
  }
 } catch (_: Exception) { emptyList() }

 private fun saveSource(title: String, source: String, text: String) {
  val item = SavedSource(title.take(200), source, text.take(20000), System.currentTimeMillis())
  val updated = addSavedSource(loadSavedSources(), item)
  val arr = JSONArray()
  updated.forEach { s ->
   arr.put(JSONObject().put("title", s.title).put("source", s.source).put("text", s.text).put("savedAt", s.savedAt))
  }
  savedPrefs.edit().putString("items", arr.toString()).apply()
  report("Saved on this device. Find it under Saved in Search.")
 }

 private fun removeSavedSource(item: SavedSource) {
  val arr = JSONArray()
  loadSavedSources().filterNot { it.title == item.title && it.source == item.source && it.savedAt == item.savedAt }
   .forEach { s -> arr.put(JSONObject().put("title", s.title).put("source", s.source).put("text", s.text).put("savedAt", s.savedAt)) }
  savedPrefs.edit().putString("items", arr.toString()).apply()
 }

 private fun loadRecents(): List<String> = try {
  val arr = JSONArray(cataloguePrefs.getString("recent_searches", "[]") ?: "[]")
  (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
 } catch (_: Exception) { emptyList() }

 private fun recordRecent(query: String) {
  val arr = JSONArray()
  updatedRecents(loadRecents(), query).forEach { arr.put(it) }
  cataloguePrefs.edit().putString("recent_searches", arr.toString()).apply()
 }

 private fun tabIcon(tab: ArkPage): Int = when (tab) {
  ArkPage.HOME -> R.drawable.ic_home
  ArkPage.LIBRARY -> R.drawable.ic_library
  ArkPage.SEARCH -> R.drawable.ic_search
  ArkPage.ASK -> R.drawable.ic_ask
  ArkPage.MORE -> R.drawable.ic_more
  else -> R.drawable.ic_home
 }

 /** Household emergency plan: user-entered offline state, additive keys only. */
 private fun loadEmergencyPlan(): EmergencyPlan = EmergencyPlanRules.fromPrefs(
  { readinessPrefs.getString(it, null) },
  readinessPrefs.getLong(EmergencyPlanRules.KEY_UPDATED_AT, 0L)
 )

 private fun saveEmergencyPlan(plan: EmergencyPlan) {
  val clean = EmergencyPlanRules.sanitized(plan, System.currentTimeMillis())
  // Synchronous commit: the plan must survive an immediate force-stop/restart.
  readinessPrefs.edit()
   .putString(EmergencyPlanRules.KEY_MEETING_PLACE, clean.meetingPlace)
   .putString(EmergencyPlanRules.KEY_OUT_OF_AREA_CONTACT, clean.outOfAreaContact)
   .putString(EmergencyPlanRules.KEY_LOCAL_CONTACT, clean.localContact)
   .putString(EmergencyPlanRules.KEY_MEDICAL_NEEDS, clean.medicalNeeds)
   .putString(EmergencyPlanRules.KEY_EVACUATION_NOTES, clean.evacuationNotes)
   .putLong(EmergencyPlanRules.KEY_UPDATED_AT, clean.updatedAt)
   .commit()
 }

 private fun loadSituationRecord(): SituationRecord {
  if (situationPersistenceUnconfirmed) return situationBeforeUnconfirmedWrite ?: SituationRecord()
  return SituationRecordRules.fromPrefs(
   { readinessPrefs.getString(it, null) },
   readinessPrefs.getLong(SituationRecordRules.KEY_RECORDED_AT, 0L),
   KnowledgeCatalog.regions.toSet()
  )
 }

 private fun saveSituationRecord(record: SituationRecord): Boolean {
  val previous = loadSituationRecord()
  val clean = SituationRecordRules.sanitized(
   record,
   System.currentTimeMillis(),
   KnowledgeCatalog.regions.toSet()
  )
  val saved = readinessPrefs.edit()
   .putString(SituationRecordRules.KEY_EVENT, clean.event)
   .putString(SituationRecordRules.KEY_OBSERVATION, clean.observation)
   .putString(SituationRecordRules.KEY_UNCERTAINTY, clean.uncertainty)
   .putString(SituationRecordRules.KEY_REGION, clean.region)
   .putLong(SituationRecordRules.KEY_RECORDED_AT, clean.recordedAt)
   .commit()
  situationPersistenceUnconfirmed = !saved
  situationBeforeUnconfirmedWrite = if (saved) null else previous
  return saved
 }

 private fun clearSituationRecord(): Boolean {
  val previous = loadSituationRecord()
  val cleared = readinessPrefs.edit()
   .remove(SituationRecordRules.KEY_EVENT)
   .remove(SituationRecordRules.KEY_OBSERVATION)
   .remove(SituationRecordRules.KEY_UNCERTAINTY)
   .remove(SituationRecordRules.KEY_REGION)
   .remove(SituationRecordRules.KEY_RECORDED_AT)
   .commit()
  situationPersistenceUnconfirmed = !cleared
  situationBeforeUnconfirmedWrite = if (cleared) null else previous
  return cleared
 }

 private fun loadPreparednessActions(): List<PreparednessAction> =
  PreparednessActionRules.decode(readinessPrefs.getString(PreparednessActionRules.KEY_ACTIONS, null))

 private fun savePreparednessActions(actions: List<PreparednessAction>): Boolean =
  readinessPrefs.edit()
   .putString(PreparednessActionRules.KEY_ACTIONS, PreparednessActionRules.encode(actions))
   .commit()

 private fun confirmPreparednessAction(
  initialTitle: String,
  defaultDomain: PreparednessDomain,
  source: ActionSourceBinding?
 ) {
  var selectedDomain = defaultDomain
  val cleanSource = PreparednessActionRules.cleanSource(source)
  bottomSheet(
   "Confirm preparedness action",
   "Review and edit before saving. Saved actions are user-confirmed and stored only on this device. AI drafts never save or complete actions automatically."
  ) { box, sheet ->
   if (cleanSource != null) {
    box.addView(ui.label(
     "Evidence source: " + cleanSource.articleTitle + " · " + cleanSource.packageId + " (" + cleanSource.revision.take(12) + "…)",
     ArkUi.TextRole.MUTED
    ))
   } else {
    box.addView(ui.label("User-authored action · no linked archive source.", ArkUi.TextRole.MUTED))
   }
   box.addView(ui.label("Action", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
   val titleField = ui.field("What do you plan to do?", initialTitle)
   box.addView(titleField)
   box.addView(ui.label("Notes (optional)", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
   val notesField = ui.multilineField("Optional household notes or reminder", "", 2)
   box.addView(notesField)
   val domainLabel = ui.label("Preparedness domain: " + selectedDomain.label, ArkUi.TextRole.SUPPORTING)
   box.addView(domainLabel)
   box.addView(ui.button("Change domain") {
    val domains = PreparednessDomain.entries
    val labels = domains.map { it.label }.toTypedArray()
    android.app.AlertDialog.Builder(this)
     .setTitle("Preparedness domain")
     .setItems(labels) { _, which ->
      selectedDomain = domains[which]
      domainLabel.text = "Preparedness domain: " + selectedDomain.label
     }
     .show()
   })
   val feedback = ui.label("", ArkUi.TextRole.MUTED)
   box.addView(feedback)
   box.addView(ui.button("Confirm and save action", primary = true) {
    val created = PreparednessActionRules.createConfirmed(
     id = java.util.UUID.randomUUID().toString(),
     title = titleField.text.toString(),
     notes = notesField.text.toString(),
     domain = selectedDomain,
     source = cleanSource,
     confirmedAt = System.currentTimeMillis()
    )
    if (created == null) {
     feedback.text = "Enter an action title before saving."
     return@button
    }
    val updated = PreparednessActionRules.add(loadPreparednessActions(), created)
    if (!savePreparednessActions(updated)) {
     feedback.text = "Could not save this action to device storage."
     return@button
    }
    sheet.dismiss()
    report("Confirmed action saved to Preparedness.")
    if (page == ArkPage.PREPAREDNESS) render()
   })
   box.addView(ui.button("Cancel") { sheet.dismiss() })
  }
 }

 private fun startPortabilityExport(scope: PortabilityScope) {
  if (scope == PortabilityScope.FULL_MIGRATION_BACKUP) {
   androidx.appcompat.app.AlertDialog.Builder(this)
    .setTitle("Export private migration backup?")
    .setMessage(
     "This file will include your private household emergency plan, situation report, profile context, supplies, confirmed actions and saved sources. " +
      "Keep it private and do not share it publicly.\n\n" +
      ArkPortability.EXCLUDED_NOTE
    )
    .setNegativeButton("Cancel", null)
    .setPositiveButton("Choose file location") { _, _ ->
     pendingExportScope = scope
     exportBackupPicker.launch("ark-migration-backup.txt")
    }
    .show()
  } else {
   pendingExportScope = scope
   exportBackupPicker.launch("ark-preparedness-template.txt")
  }
 }

 private fun writePortabilityExport(uri: Uri, scope: PortabilityScope) {
  val payload = ArkPortability.export(
   scope = scope,
   exportedAt = System.currentTimeMillis(),
   appVersionName = BuildConfig.VERSION_NAME,
   profile = loadUserProfile(),
   readinessProfileId = readinessPrefs.getString("profile", "general") ?: "general",
   householdSize = householdSize(),
   emergencyPlan = loadEmergencyPlan(),
   situationRecord = loadSituationRecord(),
   supplies = parsedSupplies(loadSupplies()).map { it.second },
   confirmedActions = loadPreparednessActions(),
   savedSources = loadSavedSources(),
   allowedRegions = KnowledgeCatalog.regions.toSet()
  )
  busy = true
  report("Exporting " + scope.label.lowercase(java.util.Locale.ROOT) + "…")
  worker.execute {
   val result = runCatching {
    val out = contentResolver.openOutputStream(uri) ?: error("Could not open target file for writing.")
    out.use { it.write(payload.toByteArray(Charsets.UTF_8)); it.flush() }
   }
   runOnUiThread {
    if (!isDestroyed) {
     busy = false
     result.onSuccess {
      report(scope.label + " exported.")
     }.onFailure {
      report("Could not export backup. Tap for details.", it.message)
     }
    }
   }
  }
 }

 private fun previewPortabilityBackup(uri: Uri) {
  busy = true
  report("Validating backup file…")
  worker.execute {
   val readResult = runCatching {
    val stream = contentResolver.openInputStream(uri) ?: error("Could not open backup file.")
    val buffer = java.io.ByteArrayOutputStream()
    val chunk = ByteArray(8192)
    var total = 0
    stream.use { input ->
     while (true) {
      val count = input.read(chunk)
      if (count <= 0) break
      total += count
      if (total > ArkPortability.MAX_INPUT_BYTES) {
       return@runCatching PortabilityPreviewResult.Rejected("Backup file exceeds the ${ArkPortability.MAX_INPUT_BYTES / 1024} KB limit.")
      }
      buffer.write(chunk, 0, count)
     }
    }
    ArkPortability.preview(buffer.toString("UTF-8"), KnowledgeCatalog.regions.toSet())
   }
   runOnUiThread {
    if (!isDestroyed) {
     busy = false
     readResult.onFailure {
      report("Could not read backup file. Tap for details.", it.message)
     }.onSuccess { preview ->
      when (preview) {
       is PortabilityPreviewResult.Rejected -> {
        report("Backup rejected. Tap for details.", preview.reason)
        showDetails("Backup rejected", preview.reason + "\n\nNothing on this device was changed.")
       }
       is PortabilityPreviewResult.Valid -> {
        bottomSheet(
         "Preview restore",
         "Review what this verified backup contains before changing anything on this device."
        ) { box, sheet ->
         box.addView(ui.label(preview.summary.displayText(), ArkUi.TextRole.SUPPORTING))
         box.addView(ui.button("Confirm and restore", primary = true) {
          val ok = applyPortabilityRestore(preview.bundle)
          sheet.dismiss()
          if (ok) {
           report(preview.bundle.scope.label + " restored on this device.")
           render()
          } else {
           report("Could not write all restored settings to device storage.")
          }
         })
         box.addView(ui.button("Cancel") { sheet.dismiss() })
        }
       }
      }
     }
    }
   }
  }
 }

 private fun applyPortabilityRestore(bundle: PortabilityBundle): Boolean {
  val now = System.currentTimeMillis()
  var ok = true
  if (bundle.scope == PortabilityScope.SHAREABLE_TEMPLATE) {
   val currentProfile = loadUserProfile()
   ok = saveUserProfile(
    currentProfile.copy(
     region = bundle.profile.region,
     domainPriorities = bundle.profile.domainPriorities
    )
   ) && ok
   ok = readinessPrefs.edit()
    .putString("profile", bundle.readinessProfileId)
    .putInt("household_size", bundle.householdSize.coerceIn(1, 20))
    .commit() && ok
   val mergedActions = ArkPortability.mergeTemplateActions(loadPreparednessActions(), bundle.confirmedActions)
   ok = savePreparednessActions(mergedActions) && ok
  } else {
   ok = saveUserProfile(bundle.profile) && ok
   ok = readinessPrefs.edit()
    .putString("profile", bundle.readinessProfileId)
    .putInt("household_size", bundle.householdSize.coerceIn(1, 20))
    .commit() && ok
   bundle.emergencyPlan?.let { saveEmergencyPlan(it) }
   bundle.situationRecord?.let { rec ->
    ok = (if (SituationRecordRules.isEmpty(rec)) clearSituationRecord() else saveSituationRecord(rec)) && ok
   }
   val supplyArr = JSONArray()
   bundle.supplies.forEach { supplyArr.put(SupplyCatalog.toJson(it)) }
   ok = getSharedPreferences("resources", MODE_PRIVATE).edit()
    .putString("items", supplyArr.toString())
    .commit() && ok
   ok = savePreparednessActions(bundle.confirmedActions) && ok
   val savedArr = JSONArray()
   bundle.savedSources.forEach { s ->
    savedArr.put(JSONObject().put("title", s.title).put("source", s.source).put("text", s.text).put("savedAt", s.savedAt.coerceAtLeast(now.coerceAtMost(s.savedAt))))
   }
   ok = savedPrefs.edit().putString("items", savedArr.toString()).commit() && ok
  }
  return ok
 }

  private fun loadUserProfile(): UserProfile {
   if (profilePersistenceUnconfirmed) return profileBeforeUnconfirmedSave ?: UserProfile()
   return UserProfileRules.fromPrefs(
    { cataloguePrefs.getString(it, null) },
    cataloguePrefs.getLong(UserProfileRules.KEY_UPDATED_AT, 0L),
    KnowledgeCatalog.regions.toSet()
   )
  }

 /**
  * One synchronous commit in the catalogue preferences: the profile region
  * is the existing region preference, so the emergency number and regional
  * source ordering update with the same write. Callers report success only
  * when this returns true.
  */
  private fun saveUserProfile(profile: UserProfile): Boolean {
   val previous = loadUserProfile()
   val clean = UserProfileRules.sanitized(profile, System.currentTimeMillis(), KnowledgeCatalog.regions.toSet())
   val saved = cataloguePrefs.edit()
    .putString(UserProfileRules.KEY_REGION, clean.region)
   .putString(UserProfileRules.KEY_HOUSEHOLD_CONTEXT, clean.householdContext)
   .putString(UserProfileRules.KEY_ENVIRONMENT_CONTEXT, clean.environmentContext)
   .putString(UserProfileRules.KEY_DOMAIN_PRIORITIES, UserProfileRules.encodeDomainPriorities(clean.domainPriorities))
    .putLong(UserProfileRules.KEY_UPDATED_AT, clean.updatedAt)
    .commit()
   profilePersistenceUnconfirmed = !saved
   profileBeforeUnconfirmedSave = if (saved) null else previous
   return saved
 }

 private fun renderSituation() {
  val saved = loadSituationRecord()
  body.addView(ui.label("Record what you know now, where it applies, and what still needs checking. This stays on this device and is not verified by ARK.", ArkUi.TextRole.LEAD))
  body.addView(ui.label("This is a time-stamped report from you, not a sensor reading or emergency-service alert. Update it when conditions change.", ArkUi.TextRole.SUPPORTING))
  val event = ui.field("e.g. Local power outage", saved.event)
  val observation = ui.multilineField("What have you directly observed or been told?", saved.observation, 4)
  val uncertainty = ui.multilineField("What is uncertain or still needs checking? (optional)", saved.uncertainty, 3)
  val regions = KnowledgeCatalog.regions
  val region = Spinner(this).apply {
   adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, regions)
   setSelection(regions.indexOf(saved.region).coerceAtLeast(0))
   contentDescription = "Configured region for this situation"
  }
  val form = ui.card(body, "Situation report", "Required fields are your situation label and what you observed.")
  form.addView(ui.label("Situation", ArkUi.TextRole.MUTED))
  form.addView(event)
  form.addView(ui.label("What you observed", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(observation)
  form.addView(ui.label("Uncertain / still to check", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(uncertainty)
  form.addView(ui.label("Configured region (not detected location)", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(region)
  form.addView(ui.button("Save situation report", primary = true) {
   val record = SituationRecord(
    event.text.toString(),
    observation.text.toString(),
    uncertainty.text.toString(),
    region.selectedItem?.toString() ?: "Global"
   )
   if (!SituationRecordRules.isRecordable(record)) {
    report("Enter a situation label and an observation before saving.")
   } else if (saveSituationRecord(record)) {
    report("Situation report saved on this device.")
    render()
    } else report("Situation report save was not confirmed. Do not rely on the new report until you reopen ARK.")
  })
  if (!SituationRecordRules.isEmpty(saved)) {
    val recorded = ui.card(body, "Saved report",
     if (situationPersistenceUnconfirmed) "Last change was not confirmed on disk; showing the last previously confirmed report."
     else "Recorded by you · not independently verified.")
   SituationRecordRules.display(saved).forEach { (label, value) ->
    recorded.addView(ui.label(label, ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
    val shown = if (label == "Recorded on this device" && value.toLongOrNull() != null)
     android.text.format.DateFormat.getMediumDateFormat(this).format(java.util.Date(value.toLong())) +
      " · " + android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(value.toLong()))
    else value
    recorded.addView(ui.label(shown, ArkUi.TextRole.BODY))
   }
   recorded.addView(ui.button("Clear saved situation") {
    androidx.appcompat.app.AlertDialog.Builder(this)
     .setTitle("Clear situation report?")
     .setMessage("This removes the locally saved report from this device. It does not change your emergency plan or supplies.")
     .setNegativeButton("Keep report", null)
     .setPositiveButton("Clear report") { _, _ ->
      if (clearSituationRecord()) {
       report("Situation report cleared.")
       render()
       } else report("Situation report clear was not confirmed. Reopen ARK to check its saved state.")
     }.show()
   })
  }
  }

 private fun addSituationSummary(parent: LinearLayout) {
  val record = loadSituationRecord()
  val summary = if (SituationRecordRules.isEmpty(record)) {
   "No current situation recorded. ARK will not infer conditions."
  } else {
   val freshness = when (SituationRecordRules.freshness(record, System.currentTimeMillis())) {
    SituationFreshness.RECENTLY_RECORDED -> "Reported within the past hour"
    SituationFreshness.NEEDS_RECHECK -> "Older report · re-check conditions"
    SituationFreshness.UNKNOWN -> "Report time unknown"
   }
   val whenText = if (record.recordedAt > 0L) android.text.format.DateFormat
    .getMediumDateFormat(this).format(java.util.Date(record.recordedAt)) +
    " · " + android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(record.recordedAt))
   else "recording time unavailable"
   "$freshness · recorded by you on $whenText · ${record.region}. Time does not prove conditions remain true."
  }
  val persistenceNotice = if (situationPersistenceUnconfirmed)
   " The last change was not confirmed on disk; this view shows the last previously confirmed report."
  else ""
  val card = ui.card(parent, "Current situation", summary + persistenceNotice)
  if (!SituationRecordRules.isEmpty(record)) {
   SituationRecordRules.display(record).filterNot { it.first == "Recorded on this device" }.forEach { (label, value) ->
    card.addView(ui.label(label, ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
    card.addView(ui.label(value, ArkUi.TextRole.BODY))
   }
  }
  card.addView(ui.button(if (SituationRecordRules.isEmpty(record)) "Record current situation" else "Update situation", primary = true) {
   navigate(ArkPage.SITUATION)
  })
 }

 /** Visible profile summary for Preparedness: user-recorded context only. */
  private fun addUserProfileSummary(parent: LinearLayout) {
   val profile = loadUserProfile()
   val card = ui.card(parent, "Your profile",
    UserProfileRules.summary(profile) +
     " It does not prove readiness, and ARK does not detect your location." +
     if (profilePersistenceUnconfirmed) " The last change was not confirmed on disk; this shows the last previously confirmed profile." else "")
  UserProfileRules.display(profile).forEach { (label, value) ->
   card.addView(ui.label(label, ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
   card.addView(ui.label(value, ArkUi.TextRole.BODY))
  }
  if (!UserProfileRules.hasContext(profile)) {
   card.addView(ui.label("Household and environment context not recorded.", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  }
  card.addView(ui.button("Edit your profile", primary = true) { navigate(ArkPage.PROFILE) })
 }

 private fun renderUserProfile() {
  val saved = loadUserProfile()
  body.addView(ui.label("Your region first, plus household and environment context if you wish to record it.", ArkUi.TextRole.LEAD))
  body.addView(ui.label("This is context you told ARK, stored only on this device. ARK does not detect where you are (no GPS) and does not verify it. Your region updates the emergency number and puts relevant sources first; global sources stay available. This profile is not evidence and not proof of readiness, and it does not change your emergency plan or situation report.", ArkUi.TextRole.SUPPORTING))
  val regions = KnowledgeCatalog.regions
  val region = Spinner(this).apply {
   adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, regions)
   setSelection(regions.indexOf(saved.region).coerceAtLeast(0))
   contentDescription = "Profile region"
  }
  val household = ui.field("e.g. Two adults and a child", saved.householdContext)
  val environment = ui.field("e.g. Coastal town, flood-prone creek nearby", saved.environmentContext)
  val form = ui.card(body, "Profile details", "Leave household or environment blank if you do not wish to record it. Nothing is inferred from a blank field.")
  form.addView(ui.label("Region (you choose it; not detected location)", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(region)
  form.addView(ui.label("Household context (optional)", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(household)
  form.addView(ui.label("Environment context (optional)", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(environment)
  val pendingPriorities = UserProfileRules.sanitizedPriorities(saved.domainPriorities).toMutableList()
  val priorityList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
  fun refreshPriorities() {
   priorityList.removeAllViews()
   if (pendingPriorities.isEmpty()) {
     priorityList.addView(ui.label("No priorities set — the existing default keeps Wikipedia first, then uses the chosen situation's order.", ArkUi.TextRole.MUTED))
   }
   pendingPriorities.forEachIndexed { index, area ->
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    row.addView(ui.label((index + 1).toString() + ". " + area.label, ArkUi.TextRole.BODY)
     .apply {
      layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
      gravity = android.view.Gravity.CENTER_VERTICAL
     })
    val up = ui.toolbarButton("↑", "Move " + area.label + " up") {
     if (index > 0) {
      val moved = pendingPriorities.removeAt(index); pendingPriorities.add(index - 1, moved); refreshPriorities()
     }
    }.apply { isEnabled = index > 0 }
    val down = ui.toolbarButton("↓", "Move " + area.label + " down") {
     if (index < pendingPriorities.lastIndex) {
      val moved = pendingPriorities.removeAt(index); pendingPriorities.add(index + 1, moved); refreshPriorities()
     }
    }.apply { isEnabled = index < pendingPriorities.lastIndex }
    val remove = ui.toolbarButton("Remove", "Remove " + area.label + " from priorities") {
     pendingPriorities.removeAt(index); refreshPriorities()
    }
    row.addView(up); row.addView(down); row.addView(remove)
    priorityList.addView(row)
   }
   val remaining = ReadinessArea.entries.filterNot { it in pendingPriorities }
   if (remaining.isNotEmpty()) {
    priorityList.addView(ui.button("Add a domain") {
     androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Add a domain to your priorities")
      .setItems(remaining.map { it.label }.toTypedArray()) { _, which ->
       pendingPriorities.add(remaining[which]); refreshPriorities()
      }
      .setNegativeButton("Cancel", null).show()
    })
   }
   if (pendingPriorities.isNotEmpty()) {
    priorityList.addView(ui.button("Clear priorities") {
     pendingPriorities.clear(); refreshPriorities()
    })
   }
  }
  form.addView(ui.label("Plan priorities (optional)", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(ui.label("Put the readiness domains you care about most first. The plan follows your order, then the chosen situation's order for anything you leave out. Leave this empty for the existing default: Wikipedia first, then the situation order. Readiness packages do not yet declare regional applicability, so region stays context and does not reorder packages.", ArkUi.TextRole.MUTED))
  form.addView(priorityList)
  refreshPriorities()
  form.addView(ui.button("Save profile", primary = true) {
   val profile = UserProfile(
    region = region.selectedItem?.toString() ?: "Global",
    householdContext = household.text.toString(),
    environmentContext = environment.text.toString(),
    domainPriorities = pendingPriorities.toList()
   )
   if (saveUserProfile(profile)) {
    report("Profile saved on this device.")
    render()
   } else report("Profile save was not confirmed. Do not rely on the new values until you reopen ARK.")
  })
  form.addView(ui.label("Stored only on this device. Saving a region also updates the emergency number and source ordering.", ArkUi.TextRole.MUTED))
   val savedCard = ui.card(body, "Saved profile",
    if (profilePersistenceUnconfirmed) "Last change was not confirmed on disk; showing the last previously confirmed profile."
    else "Recorded by you · not independently verified.")
  UserProfileRules.display(saved).forEach { (label, value) ->
   savedCard.addView(ui.label(label, ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
   savedCard.addView(ui.label(value, ArkUi.TextRole.BODY))
  }
  if (!UserProfileRules.hasContext(saved)) {
   savedCard.addView(ui.label("Household and environment context not recorded.", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  }
  if (UserProfileRules.sanitizedPriorities(saved.domainPriorities).isEmpty()) {
   savedCard.addView(ui.label("No plan priorities set — the chosen situation's order will be used.", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  }
 }

 private fun renderEmergency() {
  val region = currentRegion()
  val number = emergencyNumberForRegion(region)
  val card = ui.emergencyCard(body, "Call " + emergencyNumberLabel(region),
   "If you are in immediate danger, call $number now. ARK is an offline preparedness tool, not an emergency service, and it works without a signal for reading — calling still needs mobile coverage.")
  card.addView(ui.dangerButton("Call $number") {
   try {
    startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
   } catch (_: Exception) { report("No phone app is available on this device.") }
  })
  card.addView(ui.label("For flood, storm and fire planning, use the official checklists below and your local emergency service's guidance.", ArkUi.TextRole.MUTED))
  val actions = ui.card(body, "Do now", "Useful offline steps from this device.")
  actions.addView(ui.button("Open preparedness") { navigate(ArkPage.PREPAREDNESS) })
  actions.addView(ui.button("First-aid and medical knowledge") {
   directoryQuery = "first aid"; directoryCategory = KnowledgeTopic.HEALTH
   navigate(ArkPage.KNOWLEDGE_DIRECTORY)
  })
  actions.addView(ui.button("Search my library") { navigate(ArkPage.SEARCH) })
  val plan = loadEmergencyPlan()
  val planStatus = EmergencyPlanRules.status(plan)
  val planCard = ui.card(body, "Household emergency plan", EmergencyPlanRules.summary(plan) + " " + planStatus.detail)
  val display = EmergencyPlanRules.display(plan)
  if (display.isEmpty) {
   planCard.addView(ui.label("No saved details yet. Add them in your emergency plan.", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  } else {
   display.fields.forEach { field ->
    planCard.addView(ui.label(field.label, ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
    planCard.addView(ui.label(field.value, ArkUi.TextRole.BODY))
   }
  }
  planCard.addView(ui.chip(
   when {
    planStatus.ready -> "Plan ready"
    planStatus.recordedFields > 0 -> "Plan started · " + planStatus.recordedFields + " of " + planStatus.totalFields + " recorded"
    else -> "No plan yet"
   },
   if (planStatus.ready) ArkUi.ChipKind.READY else ArkUi.ChipKind.NEUTRAL))
  planCard.addView(ui.button("Open emergency plan", primary = true) { navigate(ArkPage.EMERGENCY_PLAN) })
  addSituationSummary(body)
  val relevant = KnowledgeCatalog.search("emergency", KnowledgeTopic.PREPAREDNESS, region)
   .filter { KnowledgeCatalog.regionApplies(it.region, region) }
  if (relevant.isNotEmpty()) {
   body.addView(ui.label("Official sources for " + region, ArkUi.TextRole.SECTION))
   val readyKiwixCount = readyKiwixPacks().size
   val pending = kiwixPendingState()
   relevant.take(4).forEach {
    addDirectorySourceCard(body, it, KnowledgeSetupRules.presentation(it, region, readyKiwixCount, pending))
   }
  }
  val regionCard = ui.card(body, "Your region", if (region == "Global") "Set your region to see the right emergency number and local sources first." else "Region: $region · Emergency number: $number")
  regionCard.addView(ui.button("Change region") { chooseDirectoryRegion() })
 }

 private fun renderHome() {
  body.addView(ui.label("Your offline knowledge library", ArkUi.TextRole.LEAD))
  val input = fieldDeskInput()
  val summary = fieldDeskSummary(input)
  val ready = readyPacks()
  val inspection = ModelStore.inspect(filesDir, verifyDigest = false)
  val plan = loadEmergencyPlan()
  val planStatus = EmergencyPlanRules.status(plan)
  val supplyCount = parsedSupplies(loadSupplies()).size

  // Field Desk hero: the honest readiness state of this device, with the
  // single most useful next action for that state.
  val desk = ui.heroCard(body, "Field desk", summary.headline, summary.detail)
  desk.addView(ui.chip(when {
   summary.needsAttentionCount > 0 -> summary.needsAttentionCount.toString() + " need attention"
   input.readyPacks > 0 -> "Ready offline"
   else -> "Not set up yet"
  }, when {
   summary.needsAttentionCount > 0 -> ArkUi.ChipKind.BLOCKED
   input.readyPacks > 0 -> ArkUi.ChipKind.READY
   else -> ArkUi.ChipKind.NEUTRAL
  }))
  if (input.blockedDownloads > 0) desk.addView(ui.button("View blocked downloads", primary = true) { navigate(ArkPage.LIBRARY) })
  if (input.completedUnverifiedDownloads > 0) desk.addView(ui.button("Verify downloaded packs", primary = true) { navigate(ArkPage.LIBRARY) })
  if (input.modelDamaged) desk.addView(ui.button("Repair offline AI", primary = true) { navigate(ArkPage.SETUP) })
  else if (input.modelAbsent) desk.addView(ui.button("Set up offline AI", primary = true) { navigate(ArkPage.SETUP) })
  if (input.readyPacks == 0 && input.activeDownloads == 0 && input.completedUnverifiedDownloads == 0 && input.blockedDownloads == 0)
   desk.addView(ui.button("Add offline knowledge", primary = true) { navigate(ArkPage.ACQUIRE) })
  body.addView(ui.label("Read saved knowledge, look up a topic, or prepare this device for when you\u2019re offline.", ArkUi.TextRole.SUPPORTING))

  // Quick actions: every subtitle is live state, never invented readiness.
  ui.sectionHeader(body, "Quick actions")
  ui.quickGrid(body, listOf(
   ArkUi.QuickAction(R.drawable.ic_library, "Library",
    if (ready.isEmpty()) "No packs ready offline" else ready.size.toString() + (if (ready.size == 1) " pack" else " packs") + " ready offline") {
    navigate(if (archives.isEmpty()) ArkPage.ACQUIRE else ArkPage.LIBRARY)
   },
   ArkUi.QuickAction(R.drawable.ic_search, "Search",
    if (archives.isEmpty()) "Add a pack first" else "Search articles and packs") {
    navigate(ArkPage.SEARCH)
   },
   ArkUi.QuickAction(R.drawable.ic_ask, "Ask ARK",
    when {
     inspection.state == InstalledModelState.ABSENT -> "Set up the offline model"
     inspection.state == InstalledModelState.DAMAGED ||
      (inspection.state == InstalledModelState.METADATA_ONLY && inspection.model?.sha256 == modelCheckFailedSha) -> "Model needs repair"
     checkingStatus() == AnswerCheckingStatus.AVAILABLE -> "Checked answers available"
     else -> "Drafts from your library"
    }) {
    navigate(if (inspection.model == null) ArkPage.SETUP else ArkPage.ASK)
   },
   ArkUi.QuickAction(R.drawable.ic_shield, "Preparedness",
    fieldDeskPreparednessSubtitle(supplyCount, planStatus, input.openConfirmedActions)) {
    navigate(ArkPage.PREPAREDNESS)
   },
   ArkUi.QuickAction(R.drawable.ic_add, "Add knowledge",
    "Download from Kiwix or import a ZIM file") {
    navigate(ArkPage.ACQUIRE)
   },
   ArkUi.QuickAction(R.drawable.ic_emergency, "Emergency",
    "Call " + emergencyNumberLabel(currentRegion()) + " · offline sources") {
    navigate(ArkPage.EMERGENCY)
   }
  ))

  val emergency = ui.emergencyCard(body, "Emergency",
   "Immediate danger? Call " + emergencyNumberLabel(currentRegion()) + ". ARK works offline; calling needs mobile coverage.")
  emergency.addView(ui.button("Emergency information") { navigate(ArkPage.EMERGENCY) })

  val continues = readyPacks().mapNotNull { pack ->
   continueReadingMark(pack)?.let { pack to it }
  }
  if (continues.isNotEmpty()) {
   ui.sectionHeader(body, "Continue reading")
   val list = ui.card(body, continues.first().second.title.ifBlank { "Continue reading" },
    continues.first().first.optString("name"))
   continues.take(3).forEach { (pack, mark) ->
    list.addView(ui.button("Continue: " + mark.title.ifBlank { pack.optString("name") }) {
     openReader(pack, ReaderContinuity.canonicalArticlePath(mark.url), mark.title)
    })
   }
  }

  val openActions = loadPreparednessActions().filter { it.status == PreparednessActionStatus.CONFIRMED }
  if (openActions.isNotEmpty()) {
   ui.sectionHeader(body, "Next confirmed actions")
   val nextCard = ui.card(body,
    openActions.size.toString() + " confirmed " + (if (openActions.size == 1) "action open" else "actions open"),
    "User-confirmed actions stored on this device. Review linked sources or update supplies in Preparedness.")
   openActions.take(3).forEach { action ->
    val line = action.title + " · " + action.domain.label +
     (action.source?.let { " · Source: " + it.articleTitle } ?: "")
    nextCard.addView(ui.label(line, ArkUi.TextRole.SUPPORTING))
   }
   nextCard.addView(ui.button("Open preparedness") { navigate(ArkPage.PREPAREDNESS) })
  }

  val totalBytes = archives.sumOf { it.optLong("contentBytes", 0) }
  val libraryText = packCountLabel(archives.size) +
   if (ready.isEmpty()) " Nothing is ready to read offline yet."
   else " ${ready.size} ready offline" + if (input.verifiedPacks > 0) " · ${input.verifiedPacks} publisher-verified" else "" +
    if (totalBytes > 0) " · ${formatBytes(totalBytes)} on this device" else ""
  val knowledge = ui.card(body, "Your library", libraryText)
  knowledge.addView(ui.chip(
   if (ready.isEmpty()) "No packs ready" else if (input.verifiedPacks == ready.size) "Verified · ready offline" else "Ready offline",
   if (ready.isEmpty()) ArkUi.ChipKind.NEUTRAL else ArkUi.ChipKind.READY))
  knowledge.addView(ui.button(if (archives.isEmpty()) "Add offline knowledge" else "Open library", primary = true) {
   navigate(if (archives.isEmpty()) ArkPage.ACQUIRE else ArkPage.LIBRARY)
  })

  val byDomain = ready.groupBy { knowledgeDomainFor(it.optString("name")) }
  if (byDomain.isNotEmpty()) {
   ui.sectionHeader(body, "Knowledge domains", "Grouped from installed pack titles.")
   val domainCard = ui.card(body, "On this device", "Tap a domain to filter your library.")
   byDomain.forEach { (domain, packs) ->
    ui.row(domainCard, domain.label, packs.size.toString() + (if (packs.size == 1) " pack" else " packs") + " · " + domain.blurb) {
     libraryQuery = ""; libraryDomain = domain; navigate(ArkPage.LIBRARY)
    }
   }
  }

  val model = inspection.model
  val modelNeedsRepair = inspection.state == InstalledModelState.DAMAGED ||
   (inspection.state == InstalledModelState.METADATA_ONLY && inspection.model?.sha256 == modelCheckFailedSha)
  val aiText = when (inspection.state) {
   InstalledModelState.ABSENT -> "Download a model to use the offline assistant."
   InstalledModelState.DAMAGED -> "Installed model needs repair: "+(inspection.reason ?: "integrity check failed")
   InstalledModelState.METADATA_ONLY ->
    if (modelNeedsRepair) "Installed model failed its integrity check. Repair or replace it in offline setup."
    else if (checkingStatus()==AnswerCheckingStatus.AVAILABLE) "AI metadata present · integrity is verified before use · unverified drafts and checked answers available."
    else "AI metadata present · integrity is verified before use · drafts answers from library excerpts; checking files not installed."
   InstalledModelState.VERIFIED ->
    if (checkingStatus()==AnswerCheckingStatus.AVAILABLE) "AI model verified · unverified drafts and checked answers available."
    else "AI model verified · drafts answers from library excerpts; checking files not installed."
  }
  val ai = ui.card(body, "Offline AI", aiText)
  ai.addView(ui.chip(when {
   inspection.state == InstalledModelState.ABSENT -> "Not installed"
   modelNeedsRepair -> "Needs repair"
   checkingStatus() == AnswerCheckingStatus.AVAILABLE -> "Installed · checked answers available"
   else -> "Installed · drafts only"
  }, if (inspection.state == InstalledModelState.ABSENT || modelNeedsRepair) ArkUi.ChipKind.BLOCKED else ArkUi.ChipKind.READY))
  ai.addView(ui.button(when {
   model == null -> "Repair or set up offline AI"
   modelNeedsRepair -> "Repair offline AI"
   else -> "Open Ask ARK"
  }) {
   navigate(if (model == null || modelNeedsRepair) ArkPage.SETUP else ArkPage.ASK)
  })

  val savedPlan = readinessPrefs.getString("saved_plan", null)
  val readiness = ui.card(body, "Preparedness",
   (if (savedPlan == null) "Make a plan and keep track of household supplies." else "Saved plan \u00b7 " + ReadinessCatalog.profile(savedPlan).title) +
   (if (supplyCount > 0) " $supplyCount supplies recorded." else "") +
   " " + EmergencyPlanRules.summary(plan))
  readiness.addView(ui.button("Open preparedness") { navigate(ArkPage.PREPAREDNESS) })
  readiness.addView(ui.button("Open emergency plan") { navigate(ArkPage.EMERGENCY_PLAN) })

  val regionText = if (currentRegion() == "Global") "Set your region to see relevant emergency sources first."
   else "Region: " + currentRegion() + " \u00b7 Emergency number " + emergencyNumberForRegion(currentRegion())
  val regionCard = ui.card(body, "Region", regionText)
  regionCard.addView(ui.button(if (currentRegion() == "Global") "Set your region" else "Change region") { chooseDirectoryRegion() })

  availableDownloadBytes()?.let { body.addView(ui.label(formatBytes(it) + " available for downloads", ArkUi.TextRole.MUTED)) }
 }

 private fun renderLibrary() {
  action("Add offline knowledge", primary = true) { navigate(ArkPage.ACQUIRE) }
  downloadPanel()
  if (archives.isEmpty()) {
   ui.card(body, "Your library is empty", "Add a knowledge pack so you can read and search it offline.")
   return
  }
  val search = ui.field("Filter installed packs", libraryQuery)
  body.addView(search)
  val chipRow = LinearLayout(this).apply {
   orientation = LinearLayout.HORIZONTAL
   setPadding(0, ui.dp(4), 0, 0)
  }
  chipRow.addView(ui.filterChip("All", libraryDomain == null) {
   libraryDomain = null
   render()
  })
  val presentDomains = archives.map { knowledgeDomainFor(it.optString("name")) }.distinct().sortedBy { it.ordinal }
  presentDomains.forEach { domain ->
   chipRow.addView(ui.filterChip(domain.label, libraryDomain == domain) {
    libraryDomain = if (libraryDomain == domain) null else domain
    render()
   })
  }
  body.addView(HorizontalScrollView(this).apply {
   isHorizontalScrollBarEnabled = false
   addView(chipRow)
  }, LinearLayout.LayoutParams(-1, -2))
  val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
  body.addView(results)
  search.addTextChangedListener(object : android.text.TextWatcher {
   override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
   override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {
    libraryQuery = s?.toString() ?: ""
    drawLibraryResults(results)
   }
   override fun afterTextChanged(s:android.text.Editable?) {}
  })
  drawLibraryResults(results)
 }

 private fun drawLibraryResults(results: LinearLayout) {
  results.removeAllViews()
  val ready = readyPacks()
  val verified = archives.count { it.optString("integrity") == "publisher-verified" && archiveHasAccess(it) && archiveHasBinding(it) }
  val attention = archives.count { !(archiveHasAccess(it) && archiveHasBinding(it)) }
  results.addView(ui.label(
   archives.size.toString() + (if (archives.size == 1) " pack" else " packs") + " \u00b7 " +
   ready.size + " ready offline \u00b7 " + verified + " verified" +
   if (attention > 0) " \u00b7 $attention need attention" else "", ArkUi.TextRole.MUTED))
  libraryDomain?.let { domain ->
   results.addView(ui.label("Showing " + domain.label + " packs. Tap the active filter or clear to see everything.", ArkUi.TextRole.MUTED))
  }
  val shown = archives.filter { archive ->
   (libraryDomain == null || knowledgeDomainFor(archive.optString("name")) == libraryDomain) &&
    packMatchesQuery(archive.optString("name"), libraryQuery)
  }
  if (shown.isEmpty()) {
   val card = ui.card(results, "No packs match", "Try a different filter, or clear it to see everything installed.")
   card.addView(ui.button("Clear filter") { libraryQuery = ""; libraryDomain = null; render() })
   return
  }
  val grouped = shown.groupBy { knowledgeDomainFor(it.optString("name")) }
  grouped.forEach { (domain, packs) ->
   results.addView(ui.label(domain.label, ArkUi.TextRole.SECTION))
   results.addView(ui.label(domain.blurb, ArkUi.TextRole.MUTED))
   packs.forEach { archive -> addPackCard(results, archive) }
  }
 }

 private fun addPackCard(parent: LinearLayout, archive: JSONObject) {
  val uri = Uri.parse(archive.optString("uri"))
  val managed = archive.optBoolean("managed", false)
  val access = archiveHasAccess(archive)
  val binding = archiveHasBinding(archive)
  val state = packAccessState(access, binding)
  val packState = sourceStateForPack(access, binding, archive.optString("integrity") == "publisher-verified")
  val size = archive.optLong("contentBytes", -1).takeIf { it > 0 }?.let(::formatBytes)
  val metadata = listOfNotNull(if (managed) "Kiwix download" else "Imported file", size, archive.optLong("entries").toString() + " entries")
  val mark = if (state == PackAccessState.READY) continueReadingMark(archive) else null
  val card = ui.card(parent, archive.optString("name").ifBlank { "Knowledge pack" }, metadata.joinToString(" \u00b7 "))
  card.addView(ui.chip(packState.chipLabel, ui.chipKindFor(packState)))
  if (mark != null) card.addView(ui.label("Last read: " + mark.title.ifBlank { "reading position saved" }, ArkUi.TextRole.MUTED))
  if (state == PackAccessState.READY) card.addView(ui.button("Open reader", primary = true) { if (!busy) openReader(archive) })
  else if (managed) card.addView(ui.button("Download this pack again", primary = true) { navigate(ArkPage.ACQUIRE) })
  else if (state == PackAccessState.REBIND) card.addView(ui.button("Refresh pack details", primary = true) { if (!busy) inspect(uri) })
  else card.addView(ui.button("Add this file again", primary = true) { if (!busy) picker.launch(arrayOf("*/*")) })
  card.addView(ui.button("Pack details") { if (!busy) showPackDetails(archive, uri) })
 }

 private fun openReader(archive:JSONObject, entryPath:String?=null, title:String?=null) {
  startActivity(Intent(this,ReaderActivity::class.java)
   .putExtra(ReaderActivity.EXTRA_ARCHIVE_URI,archive.optString("uri"))
   .putExtra(ReaderActivity.EXTRA_ENTRY_PATH,entryPath)
   .putExtra(ReaderActivity.EXTRA_TITLE,title ?: archive.optString("name")))
 }

 /** A pack is usable only when its file is actually reachable, not merely recorded. */
 private fun archiveHasAccess(archive:JSONObject):Boolean {
  val uri = Uri.parse(archive.optString("uri"))
  if (archive.optBoolean("managed", false)) {
   val local = archive.optString("localPath").takeIf { it.isNotBlank() }?.let { File(it) }
   if (local != null) return local.isFile && local.canRead()
   return runCatching { contentResolver.openFileDescriptor(uri, "r")?.use { true } }.getOrNull() == true
  }
  return contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
 }

 private fun archiveHasBinding(archive:JSONObject):Boolean =
  archive.optLong("contentBytes", -1) > 0 && KnowledgeIdentity.validRevision(archive.optString("contentSha256")) && archive.optString("packageId").isNotBlank()

 /** Releases access and clears the managed file for an entry that is being replaced or removed. */
 private fun retireArchive(archive:JSONObject) {
  val uri = Uri.parse(archive.optString("uri"))
  if (archive.optBoolean("managed", false)) {
   val downloadId = archive.optLong("downloadId", -1)
   if (downloadId >= 0) downloadQueue.discard(downloadId)
   else {
    val task = downloadQueue.tasks().firstOrNull { downloadQueue.completedUri(it)?.toString() == uri.toString() }
    if (task != null) downloadQueue.discard(task.id)
    else archive.optString("localPath").takeIf { it.isNotBlank() }?.let { File(it).delete() }
   }
  }
  runCatching { contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
 }

 private fun showPackDetails(archive: JSONObject, uri: Uri) {
  val managed = archive.optBoolean("managed", false)
  val access = archiveHasAccess(archive)
  val binding = archiveHasBinding(archive)
  val state = packAccessState(access, binding)
  val packState = sourceStateForPack(access, binding, archive.optString("integrity") == "publisher-verified")
  val size = archive.optLong("contentBytes", -1).takeIf { it > 0 }?.let(::formatBytes)
  val container = LinearLayout(this).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(8))
  }
  container.addView(ui.chip(packState.chipLabel, ui.chipKindFor(packState)))
  container.addView(ui.chip(knowledgeDomainFor(archive.optString("name")).label, ArkUi.ChipKind.NEUTRAL))
  container.addView(ui.label(knowledgeAvailability(access, binding, archive.optString("integrity") == "publisher-verified")))
  container.addView(ui.label(listOfNotNull(
   if (managed) "Downloaded in ARK" else "Imported from this device",
   size, archive.optLong("entries").toString() + " entries").joinToString(" \u00b7 "), ArkUi.TextRole.MUTED))
  container.addView(ui.label(integrityLabel(archive.optString("integrity")), ArkUi.TextRole.MUTED))
  lateinit var dialog: androidx.appcompat.app.AlertDialog
  fun act(action: () -> Unit) { dialog.dismiss(); if (!busy) action() }
  if (state == PackAccessState.READY)
   container.addView(ui.button("Open reader", primary = true) { act { openReader(archive) } })
  if (BodyTermIndexBuildPresenter.isEligible(state)) {
   container.addView(ui.label(BodyTermIndexBuildPresenter.DISCLOSURE, ArkUi.TextRole.MUTED))
   container.addView(ui.button(BodyTermIndexBuildPresenter.ACTION_LABEL) { act { buildBodyTermIndex(archive) } })
  } else {
   container.addView(ui.label(BodyTermIndexBuildPresenter.NOT_ELIGIBLE_TEXT, ArkUi.TextRole.MUTED))
  }
  container.addView(ui.button("Check access") { act { checkAccess(archive) } })
  container.addView(ui.button("Browse entries") { act { previewEntries(archive) } })
  container.addView(ui.button("View original source") { act { readFirstEntry(archive, originalOnly = true) } })
  container.addView(ui.button("Verify file checksum") { act { verificationDialog(uri) } })
  container.addView(ui.button("Technical details") {
   dialog.dismiss()
   showDetails("Technical details", "Format: " + archive.optString("format") + "\n" + integrityLabel(archive.optString("integrity")) +
    "\nPackage ID: " + archive.optString("packageId") + "\nSHA-256: " + archive.optString("contentSha256"))
  })
  container.addView(ui.button("Remove from library") {
   dialog.dismiss()
   androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Remove this knowledge pack?")
    .setMessage(if (managed) "The downloaded file will be removed from this device." else "The original file stays on your device.")
    .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ ->
     if (!busy) {
      archives.remove(archive)
      saveNow()
      retireArchive(archive)
      render()
     }
    }.show()
  })
  dialog = androidx.appcompat.app.AlertDialog.Builder(this)
   .setTitle(archive.optString("name", "Knowledge pack"))
   .setView(ScrollView(this).apply { addView(container) })
   .setNegativeButton("Close", null).create()
  dialog.show()
 }

 /** Ready packs registered from a Kiwix download/import edition; the only packs that can make the in-app source installed. */
 private fun readyKiwixPacks(): List<JSONObject> =
  readyPacks().filter { it.optString("packageId").startsWith(KnowledgeIdentity.KIWIX_PREFIX) }

 /** Transfer state of Kiwix downloads not yet registered in the library; completion alone is never installed. */
 private fun kiwixPendingState(): KnowledgePendingState {
  val states = downloadQueue.tasks()
   .filter { task ->
    if (!task.packageId.startsWith(KnowledgeIdentity.KIWIX_PREFIX)) false else {
     val uri = downloadQueue.completedUri(task)
     archives.none { it.optString("localPath").isNotBlank() && it.optString("localPath") == task.localPath } &&
      (uri == null || archives.none { it.optString("uri") == uri.toString() })
    }
   }
   .map { task ->
    val progress = downloadQueue.progress(task)
    when {
     progress.complete -> KnowledgePendingState.COMPLETE_NOT_ADDED
     progress.failed -> KnowledgePendingState.FAILED
     else -> KnowledgePendingState.ACTIVE
    }
   }
  return KnowledgeSetupRules.pendingState(states)
 }

 private fun chipKindForSetup(state: KnowledgeSetupStateKind): ArkUi.ChipKind = when (state) {
  KnowledgeSetupStateKind.INSTALLED_READY -> ArkUi.ChipKind.READY
  KnowledgeSetupStateKind.READY_TO_ADD, KnowledgeSetupStateKind.DOWNLOADING -> ArkUi.ChipKind.WORKING
  KnowledgeSetupStateKind.UNAVAILABLE -> ArkUi.ChipKind.BLOCKED
  KnowledgeSetupStateKind.RECOMMENDED, KnowledgeSetupStateKind.OPTIONAL -> ArkUi.ChipKind.NEUTRAL
 }

 private fun renderAcquire() {
  body.addView(ui.label("Build your offline library", ArkUi.TextRole.LEAD))
  body.addView(ui.label(AcquisitionPresentation.acquireGuidance))
  val region = currentRegion()
  val ready = readyPacks()
  val kiwixReady = readyKiwixPacks()
  val pending = kiwixPendingState()
  fun presentationFor(source: KnowledgeSource): KnowledgeSetupPresentation =
   KnowledgeSetupRules.presentation(source, region, kiwixReady.size, pending)
  val groups = KnowledgeSetupRules.group(KnowledgeCatalog.search("", null, region), region)

  // Step 1: the foundational offline path. These existing handlers are
  // the only routes that can make knowledge installed/ready in ARK.
  ui.sectionHeader(body, KnowledgeSetupRole.FOUNDATIONAL.stepHeading)
  val downloads = ui.card(body, "Knowledge downloads", "Choose an offline collection from Kiwix. Add one general collection first; you can add more later.")
  downloads.addView(ui.button("Choose a Wikipedia download", primary = true) { if (!busy) fetchWikipediaOptions() })
  downloads.addView(ui.button("Choose another collection") { if (!busy) chooseKnowledgeCollection() })
  downloads.addView(ui.label(AcquisitionPresentation.collectionsGuidance, ArkUi.TextRole.MUTED))
  downloads.addView(ui.label("Edition language: " + kiwixLanguageName(), ArkUi.TextRole.MUTED))
  downloads.addView(ui.button("Change download language") { if (!busy) chooseKiwixLanguage() })
  availableDownloadBytes()?.let { downloads.addView(ui.label(formatBytes(it) + " available for downloads", ArkUi.TextRole.MUTED)) }
  KnowledgeCatalog.sources.firstOrNull { it.access == KnowledgeAccess.IN_APP }?.let { kiwixSource ->
   val presentation = presentationFor(kiwixSource)
   downloads.addView(ui.chip(presentation.state.chipLabel, chipKindForSetup(presentation.state)))
   val readyNames = ready.map { it.optString("name").ifBlank { "Knowledge pack" } }
   val kiwixNames = kiwixReady.map { it.optString("name").ifBlank { "Knowledge pack" } }
   downloads.addView(ui.label(when {
    presentation.isInstalledReady ->
     "Installed · ready offline: " + kiwixNames.joinToString(", ") + ". Open Library to read or search these packs."
    presentation.state == KnowledgeSetupStateKind.READY_TO_ADD ->
     presentation.reason + " The download card below shows the next action."
    presentation.state == KnowledgeSetupStateKind.DOWNLOADING ||
     presentation.state == KnowledgeSetupStateKind.UNAVAILABLE -> presentation.reason
    ready.isNotEmpty() ->
     "Ready offline now: " + readyNames.joinToString(", ") + ". No Kiwix collection is registered as ready yet, " +
      "so adding a general Kiwix collection is still the recommended foundational step."
    else -> presentation.reason
   }, ArkUi.TextRole.MUTED))
  }
  val local = ui.card(body, "Already have a knowledge file?", "Select a ZIM file saved on this device.")
  local.addView(ui.button("Import from device") { if (!busy) picker.launch(arrayOf("*/*")) })
  local.addView(ui.label("A ZIM file becomes installed knowledge only after ARK checks it and adds it to your library.", ArkUi.TextRole.MUTED))
  downloadPanel()

  // Step 2: region-relevant official sources for the configured profile
  // region. These open online; listing or opening one never installs it.
  val regional = groups.getValue(KnowledgeSetupRole.REGIONAL)
  ui.sectionHeader(body,
   if (region == "Global") KnowledgeSetupRole.REGIONAL.stepHeading
   else KnowledgeSetupRole.REGIONAL.stepHeading + " · " + region,
   if (region == "Global")
    "No region is set in your profile yet. Choose one to see relevant official sources first; global sources stay visible below."
   else "From your profile. These official sources open online — opening one does not add it to ARK or make it available offline.")
  if (regional.isEmpty()) {
   val card = ui.card(body, "Choose your region", "Once you choose a region, region-relevant sources are listed here first. Nothing is hidden meanwhile: global and other-region sources remain in Step 3 and in the full directory below.")
   card.addView(ui.button("Choose your region") { chooseDirectoryRegion() })
   card.addView(ui.button("Open your profile") { navigate(ArkPage.PROFILE) })
  } else {
   val regionCard = ui.card(body, "Your region: " + region, "Region-relevant sources for your profile, in catalogue order. Global sources remain visible in Step 3 and the full directory.")
   regionCard.addView(ui.button("Change region") { chooseDirectoryRegion() })
   regionCard.addView(ui.button("Open your profile") { navigate(ArkPage.PROFILE) })
   regional.forEach { addDirectorySourceCard(body, it, presentationFor(it)) }
  }

  // Step 3: optional specialist and other-region breadth. Every source
  // is listed; tapping one opens its full directory card.
  val specialist = groups.getValue(KnowledgeSetupRole.SPECIALIST)
  ui.sectionHeader(body, KnowledgeSetupRole.SPECIALIST.stepHeading,
   specialist.size.toString() + " optional sources. Global knowledge stays visible here and in the full directory; listing a source here does not install it in ARK.")
  val specialistCard = ui.card(body, "Specialist and other-region sources", "Optional breadth after the foundational and region-relevant steps. Tap a source to open its full directory card with its reason, format, licence and size notes and provider link.")
  specialistCard.addView(ui.button("Open knowledge sources") { openKnowledgeDirectory() })
  specialist.forEach { source ->
   ui.row(specialistCard, source.name,
    source.topic.label + " · " + source.region + " · " + source.access.label + " · " + source.formatNote) {
    directoryQuery = source.name
    directoryCategory = null
    navigate(ArkPage.KNOWLEDGE_DIRECTORY)
   }
  }
  body.addView(ui.label("Browse by domain", ArkUi.TextRole.SECTION))
  val browser = ui.card(body, "Knowledge domains", "Official collections by topic \u2014 global knowledge stays visible for every region.")
  KnowledgeDomain.entries.forEach { domain ->
   val topic = when (domain) {
    KnowledgeDomain.MEDICAL -> KnowledgeTopic.HEALTH
    KnowledgeDomain.FOOD -> KnowledgeTopic.FOOD
    KnowledgeDomain.SCIENCE, KnowledgeDomain.GENERAL -> KnowledgeTopic.EDUCATION
    KnowledgeDomain.AUSTRALIA -> null
    KnowledgeDomain.EMERGENCY, KnowledgeDomain.SURVIVAL, KnowledgeDomain.ENGINEERING -> KnowledgeTopic.PREPAREDNESS
   }
   val count = KnowledgeCatalog.sources.count { if (topic == null) it.region.startsWith("Australia") else it.covers(topic) }
   ui.row(browser, domain.label, "$count official source" + (if (count == 1) "" else "s") + " \u00b7 " + domain.blurb) {
    directoryCategory = topic
    directoryQuery = if (domain == KnowledgeDomain.AUSTRALIA) "Australia" else ""
    navigate(ArkPage.KNOWLEDGE_DIRECTORY)
   }
  }
  val sources=ui.card(body,"Knowledge source directory","Find official collections and supported offline downloads by topic and region.")
  sources.addView(ui.button("Open knowledge sources") { openKnowledgeDirectory() })
  val saved = loadSavedSources()
  if (saved.isNotEmpty()) {
   val savedCard = ui.card(body, "Saved sources", saved.size.toString() + " saved on this device. Open Search to read or remove them.")
   savedCard.addView(ui.button("Open saved sources") { navigate(ArkPage.SEARCH) })
  }
 }

  private fun currentRegion():String=loadUserProfile().region
 private fun openKnowledgeDirectory() {
  directoryQuery=""
  directoryCategory=null
  navigate(ArkPage.KNOWLEDGE_DIRECTORY)
 }

 private fun renderKnowledgeDirectory() {
  body.addView(ui.label("Official sources for preparedness, health, water, food and learning. Global knowledge stays visible for every region.", ArkUi.TextRole.LEAD))
  val search = ui.field("Search knowledge sources", directoryQuery)
  body.addView(search)
  val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
  search.addTextChangedListener(object : android.text.TextWatcher {
   override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
   override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {
    directoryQuery = s?.toString() ?: ""
    drawDirectoryResults(results)
   }
   override fun afterTextChanged(s:android.text.Editable?) {}
  })
  body.addView(ui.button("Topic: " + (directoryCategory?.label ?: "All topics")) { chooseDirectoryTopic() })
  body.addView(ui.button("Region: " + currentRegion()) { chooseDirectoryRegion() })
  body.addView(results)
  drawDirectoryResults(results)
 }

 private fun chooseDirectoryTopic() {
  val options = listOf<KnowledgeTopic?>(null) + KnowledgeCatalog.availableTopics()
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Knowledge topic")
   .setSingleChoiceItems(options.map { it?.label ?: "All topics" }.toTypedArray(),
    options.indexOf(directoryCategory).coerceAtLeast(0)) { dialog, which ->
    directoryCategory = options[which]
    dialog.dismiss(); render()
   }.setNegativeButton("Cancel", null).show()
 }

 private fun chooseDirectoryRegion() {
  val regions = KnowledgeCatalog.regions
  val current = regions.indexOf(currentRegion()).coerceAtLeast(0)
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Region relevance")
   .setSingleChoiceItems(regions.toTypedArray(), current) { dialog, which ->
     val savedRegion = saveUserProfile(loadUserProfile().copy(region = regions[which]))
     dialog.dismiss()
     if (!savedRegion) report("Region save was not confirmed. Reopen ARK to check the saved region.")
    render()
   }.setNegativeButton("Cancel", null).show()
 }

 private fun drawDirectoryResults(results:LinearLayout) {
  results.removeAllViews()
  val region = currentRegion()
  val matches = KnowledgeCatalog.search(directoryQuery, directoryCategory, region)
  if (matches.isEmpty()) {
   val card = ui.card(results, "No matching sources", "Try a different word, or clear the topic filter. Global knowledge remains available.")
   card.addView(ui.button("Clear filters") { directoryQuery = ""; directoryCategory = null; render() })
   return
  }
  val readyKiwixCount = readyKiwixPacks().size
  val pending = kiwixPendingState()
  fun presentationFor(source: KnowledgeSource): KnowledgeSetupPresentation =
   KnowledgeSetupRules.presentation(source, region, readyKiwixCount, pending)
  val relevant = matches.filter { KnowledgeCatalog.regionApplies(it.region, region) }
  if (relevant.isNotEmpty()) {
   results.addView(ui.label(if (region == "Global") "Global sources" else "Relevant to $region", ArkUi.TextRole.SECTION))
   relevant.forEach { addDirectorySourceCard(results, it, presentationFor(it)) }
  }
  val rest = matches.filterNot { KnowledgeCatalog.regionApplies(it.region, region) }
  if (rest.isNotEmpty()) {
   results.addView(ui.label("Global and other regions", ArkUi.TextRole.SECTION))
   rest.forEach { addDirectorySourceCard(results, it, presentationFor(it)) }
  }
 }

 /** Adds one source card to the parent and returns it. Callers must not add it again. */
 private fun addDirectorySourceCard(parent:LinearLayout, source:KnowledgeSource, presentation:KnowledgeSetupPresentation):LinearLayout {
  val card = ui.card(parent, source.name, source.description)
  card.addView(ui.chip(presentation.state.chipLabel, chipKindForSetup(presentation.state)))
  card.addView(ui.label(presentation.role.label + " · " + presentation.catalogueRole.label + " · " + presentation.reason))
  if (presentation.setupPurpose.isNotBlank()) {
   card.addView(ui.label("Purpose: " + presentation.setupPurpose, ArkUi.TextRole.SUPPORTING))
  }
  card.addView(ui.label(source.topic.label + " · " + source.region + " · Language: " + presentation.languageLabel +
   " · " + presentation.accessLabel + " · Format: " + presentation.formatLabel +
   " · Size: " + presentation.sizeLabel + " · Checksum: " + presentation.checksumLabel +
   " · Licence: " + presentation.licenceLabel, ArkUi.TextRole.MUTED))
  card.addView(ui.label("Provider: " + presentation.providerLabel, ArkUi.TextRole.MUTED))
  when {
   source.access == KnowledgeAccess.IN_APP && presentation.isInstalledReady ->
    card.addView(ui.button("Open library") { navigate(ArkPage.LIBRARY) })
   source.access == KnowledgeAccess.IN_APP &&
    presentation.state != KnowledgeSetupStateKind.RECOMMENDED ->
    card.addView(ui.button("Review download status") { navigate(ArkPage.ACQUIRE) })
   source.access == KnowledgeAccess.IN_APP ->
    card.addView(ui.button("Get offline copy in ARK") { navigate(ArkPage.ACQUIRE) })
   presentation.providerLabel == KnowledgeSetupRules.UNKNOWN ->
    card.addView(ui.button("Provider link unknown") { })
   source.access == KnowledgeAccess.MANUAL ->
    card.addView(ui.button("Open source collection") { openSource(source.url) })
   else ->
    card.addView(ui.button("Open official source") { openSource(source.url) })
  }
  return card
 }
 private fun renderMore() {
  body.addView(ui.label("Tools & settings", ArkUi.TextRole.LEAD))
  body.addView(ui.label("Preparedness, sources and offline setup. Everything here works offline except opening a website or checking for updates.", ArkUi.TextRole.SUPPORTING))
  ui.sectionHeader(body, "Safety & preparedness")
  val emergency = ui.emergencyCard(body, "Emergency",
   "Call " + emergencyNumberLabel(currentRegion()) + " in immediate danger. Number and official sources are region-aware.")
  emergency.addView(ui.button("Emergency information") { navigate(ArkPage.EMERGENCY) })
  emergency.addView(ui.button("Open emergency plan") { navigate(ArkPage.EMERGENCY_PLAN) })
  val prep = ui.card(body, "Preparedness", "Plans, household supplies and category coverage.")
  prep.addView(ui.button("Open preparedness") { navigate(ArkPage.PREPAREDNESS) })
  prep.addView(ui.button("Open my supplies") { navigate(ArkPage.SUPPLIES) }.apply {
   contentDescription = "Open saved supplies"
  })
  ui.sectionHeader(body, "Knowledge & offline setup")
  val sources = ui.card(body, "Knowledge sources", "Find official global and regional collections by topic.")
  sources.addView(ui.button("Open knowledge sources") { openKnowledgeDirectory() })
  val settings = ui.card(body, "Offline setup", "Manage downloaded AI, answer checking and what Ask ARK can use.")
  settings.addView(ui.button("Open offline setup") { navigate(ArkPage.SETUP) })
  val regionCard = ui.card(body, "Region", if (currentRegion() == "Global") "Not set \u2014 relevant emergency sources are ordered first once you choose one." else "Region: " + currentRegion())
  regionCard.addView(ui.button("Region: " + currentRegion()) { chooseDirectoryRegion() })
  val saved = loadSavedSources()
  if (saved.isNotEmpty()) {
   val savedCard = ui.card(body, "Saved sources", saved.size.toString() + " source excerpt" + (if (saved.size == 1) "" else "s") + " saved on this device.")
   savedCard.addView(ui.button("Open saved sources") { navigate(ArkPage.SEARCH) })
  }
  val backup = ui.card(body, "Backup & migration",
   "Export a shareable template (excludes private household details by default) or a private device-migration backup, or preview and restore a verified backup file.")
  backup.addView(ui.button("Export shareable template") { if (!busy) startPortabilityExport(PortabilityScope.SHAREABLE_TEMPLATE) })
  backup.addView(ui.button("Export full migration backup (private)") { if (!busy) startPortabilityExport(PortabilityScope.FULL_MIGRATION_BACKUP) })
  backup.addView(ui.button("Preview and restore backup") { if (!busy) importBackupPicker.launch(arrayOf("text/plain", "*/*")) })
  ui.sectionHeader(body, "About")
  val about=ui.card(body,"About","ARK "+BuildConfig.VERSION_NAME+" \u00b7 build "+BuildConfig.VERSION_CODE+"\nOffline-first knowledge and preparedness.")
  about.addView(ui.button("Check for updates") { if(!busy) checkAppUpdate() })
 }

 @Suppress("DEPRECATION")
 private fun installedApkSigner():String {
  val signatures=if(android.os.Build.VERSION.SDK_INT>=28) {
   packageManager.getPackageInfo(packageName,android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
    .signingInfo?.apkContentsSigners
  } else {
   packageManager.getPackageInfo(packageName,android.content.pm.PackageManager.GET_SIGNATURES).signatures
  }
  val signer=signatures?.singleOrNull() ?: error("Could not identify the installed APK’s signing certificate.")
  return java.security.MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).joinToString("") { "%02x".format(it) }
 }

 private fun checkAppUpdate() {
  busy=true
  report("Checking GitHub for ARK updates…")
  worker.execute {
   val result=runCatching { ArkAppUpdates.check(BuildConfig.VERSION_CODE,installedApkSigner()) }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    result.onSuccess { update ->
     when(update) {
      is ArkUpdateStatus.Available -> {
       report("ARK build "+update.update.versionCode+" is available.")
       if(page==ArkPage.MORE) androidx.appcompat.app.AlertDialog.Builder(this)
        .setTitle("ARK update available")
        .setMessage("Download build "+update.update.versionCode+" in your browser, then open the downloaded APK. Android will ask you to update ARK and keep your existing data.")
        .setNegativeButton("Later",null)
        .setPositiveButton("Download APK") { _,_ -> openSource(update.update.url) }.show()
      }
      ArkUpdateStatus.DifferentSigner -> report("The published update uses a different signing key. Keep this installation to preserve your data.")
      ArkUpdateStatus.Current -> report("You have the latest published ARK build.")
      ArkUpdateStatus.NoPublishedBuild -> report("No signed ARK updates have been published yet.")
     }
    }.onFailure { report("Couldn’t check for updates. Tap for details.",it.message) }
   } }
  }
 }

 private fun householdSize():Int=readinessPrefs.getInt("household_size",4).coerceIn(1,20)
 private fun chooseHouseholdSize() {
  val sizes=(1..12).toList()
  val current=sizes.indexOf(householdSize()).coerceAtLeast(0)
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Household size")
   .setSingleChoiceItems(sizes.map { it.toString()+" "+(if(it==1) "person" else "people") }.toTypedArray(),current) { dialog,which ->
    readinessPrefs.edit().putInt("household_size",sizes[which]).apply()
    dialog.dismiss(); render()
   }.setNegativeButton("Cancel",null).show()
 }
 private fun loadSupplies():JSONArray=try {
  JSONArray(getSharedPreferences("resources",MODE_PRIVATE).getString("items","[]") ?: "[]")
 } catch (_:Exception) { JSONArray() }
 private fun parsedSupplies(items:JSONArray):List<Pair<Int,SupplyItem>> =
  (0 until items.length()).mapNotNull { index ->
   items.optJSONObject(index)?.let { SupplyCatalog.fromJson(it) }?.let { index to it }
  }

 private fun renderPreparedness() {
  body.addView(ui.label("Be ready before you need it", ArkUi.TextRole.LEAD))
  body.addView(ui.label("Build an offline plan for your household, supplies and essential information."))
  val emergency = ui.emergencyCard(body, "Emergency",
   "In immediate danger call " + emergencyNumberLabel(currentRegion()) + ". ARK helps you prepare and find procedures offline; it is not an emergency service.")
  emergency.addView(ui.button("Emergency information") { navigate(ArkPage.EMERGENCY) })
  val profile=ReadinessCatalog.profile(readinessPrefs.getString("profile","general") ?: "general")
  val supplies=parsedSupplies(loadSupplies()).map { it.second }
  val coverage=SupplyCatalog.coverage(supplies,householdSize())
  val recorded=coverage.count { it.itemCount>0 }
  val overview=ui.card(body,"Readiness overview",profile.title+" \u00b7 "+supplies.size+" supply items in "+recorded+" categories \u00b7 "+packCountLabel(archives.size))
  overview.addView(ui.button("Change situation") { chooseReadinessProfile() })
  overview.addView(ui.button("View recommended plan",primary=true) { showPreparationPlan(profile) })
  overview.addView(ui.button("Household size: "+householdSize()+" "+(if(householdSize()==1) "person" else "people")) { chooseHouseholdSize() })
  addUserProfileSummary(body)

  // Household emergency plan: user-entered continuity state, stored only
  // on this device. ARK never fills in contacts or a meeting place.
  val plan = loadEmergencyPlan()
  val planStatus = EmergencyPlanRules.status(plan)
  val planCard = ui.card(body, "Household emergency plan", planStatus.detail)
  planCard.addView(ui.chip(when {
   planStatus.ready -> "Plan ready"
   planStatus.recordedFields > 0 -> "Plan started · " + planStatus.recordedFields + " of " + planStatus.totalFields + " recorded"
   else -> "No plan yet"
  }, if (planStatus.ready) ArkUi.ChipKind.READY else ArkUi.ChipKind.NEUTRAL))
  planCard.addView(ui.button("Open emergency plan", primary = true) { navigate(ArkPage.EMERGENCY_PLAN) })
  addSituationSummary(body)

  val suppliesCard = ui.card(body, "Supplies", if(supplies.isEmpty()) "Start an offline inventory of water, food, batteries and other essentials." else supplies.size.toString()+" supply items saved on this device.")
  suppliesCard.addView(ui.button("Open my supplies") { navigate(ArkPage.SUPPLIES) }.apply {
   contentDescription = "Open saved supplies"
  })
  suppliesCard.addView(ui.button("Estimate how long supplies last") { navigate(ArkPage.CALCULATOR) })

  val confirmedActions = loadPreparednessActions()
  val actionSummary = PreparednessActionRules.summarize(confirmedActions)
  val actionsCard = ui.card(body, "Confirmed actions", actionSummary.detail)
  actionsCard.addView(ui.chip(
   actionSummary.headline,
   if (actionSummary.total > 0 && actionSummary.openCount == 0) ArkUi.ChipKind.READY else ArkUi.ChipKind.NEUTRAL
  ))
  val readyArchiveList = readyPacks()
  confirmedActions.forEach { action ->
   actionsCard.addView(ui.label(action.title + " · " + action.domain.label, ArkUi.TextRole.SECTION).apply {
    setPadding(0, ui.dp(10), 0, ui.dp(2))
   })
   actionsCard.addView(ui.chip(
    if (action.status == PreparednessActionStatus.COMPLETED) "Completed · user-confirmed" else "Confirmed · open",
    if (action.status == PreparednessActionStatus.COMPLETED) ArkUi.ChipKind.READY else ArkUi.ChipKind.NEUTRAL
   ))
   if (action.notes.isNotBlank()) actionsCard.addView(ui.label(action.notes, ArkUi.TextRole.SUPPORTING))
   action.source?.let { src ->
    actionsCard.addView(ui.label("Source: " + src.articleTitle + " · " + src.packageId, ArkUi.TextRole.MUTED))
    val matchedPack = readyArchiveList.firstOrNull { archive ->
     KnowledgeIdentity.matchesArchive(
      archive.optString("packageId"),
      archive.optString("contentSha256"),
      src.packageId,
      src.revision
     )
    }
    if (matchedPack != null) {
     actionsCard.addView(ui.button("Read source") { openReader(matchedPack, src.documentId, src.articleTitle) })
    } else {
     actionsCard.addView(ui.label(
      "Original source edition (" + src.packageId + " · " + src.revision.take(12) + "…) is not currently installed.",
      ArkUi.TextRole.MUTED
     ))
    }
   }
   action.domain.supplyCategory?.let { cat ->
    actionsCard.addView(ui.button("Check " + action.domain.label + " supplies") {
     supplyQuery = cat.label
     navigate(ArkPage.SUPPLIES)
    })
   }
   if (action.status == PreparednessActionStatus.CONFIRMED) {
    actionsCard.addView(ui.button("Mark completed") {
     val updated = PreparednessActionRules.markCompleted(loadPreparednessActions(), action.id, System.currentTimeMillis())
     if (savePreparednessActions(updated)) { report("Action marked completed."); render() }
     else report("Could not update action on device storage.")
    })
   } else {
    actionsCard.addView(ui.button("Reopen action") {
     val updated = PreparednessActionRules.markConfirmed(loadPreparednessActions(), action.id)
     if (savePreparednessActions(updated)) { report("Action reopened."); render() }
     else report("Could not update action on device storage.")
    })
   }
   actionsCard.addView(ui.button("Remove action") {
    val updated = PreparednessActionRules.remove(loadPreparednessActions(), action.id)
    if (savePreparednessActions(updated)) { report("Action removed."); render() }
    else report("Could not remove action from device storage.")
   })
  }
  actionsCard.addView(ui.button("Add confirmed action") {
   confirmPreparednessAction("", PreparednessDomain.SAFETY, null)
  })

  body.addView(ui.label("What you have, what is missing", ArkUi.TextRole.SECTION))
  body.addView(ui.label("Supplies you recorded and knowledge installed on this device, domain by domain. Coverage lines are planning estimates, not safe rations.", ArkUi.TextRole.MUTED))
  val domainsCard = ui.card(body, "Readiness domains", "Each domain links to its supplies list and offline knowledge sources.")
  val coverageByCategory = coverage.associateBy { it.category }
  val readyNames = readyArchiveList.map { it.optString("name") }
  preparednessStates(supplies, readyNames, plan, confirmedActions).forEach { state ->
   val domain = state.domain
   domainsCard.addView(ui.label(domain.label + " \u2014 " + state.label, ArkUi.TextRole.SECTION).apply { setPadding(0, ui.dp(10), 0, ui.dp(0)) })
   domainsCard.addView(ui.label(domain.blurb, ArkUi.TextRole.MUTED))
   domain.supplyCategory?.let { cat ->
    coverageByCategory[cat]?.let { entry -> domainsCard.addView(ui.label(entry.category.label+" \u2014 "+entry.summary)) }
   }
   if (state.installedSources.isNotEmpty())
    domainsCard.addView(ui.label("Installed: " + state.installedSources.joinToString(", ")))
   state.planActionLabel?.let { planAction ->
    domainsCard.addView(ui.button(planAction, primary = !state.planReady) { navigate(ArkPage.EMERGENCY_PLAN) })
   }
   domainsCard.addView(ui.button(domain.label + " knowledge") {
    directoryQuery = domain.directoryQuery
    directoryCategory = domain.topic
    navigate(ArkPage.KNOWLEDGE_DIRECTORY)
   })
   domain.supplyCategory?.let { cat ->
    domainsCard.addView(ui.button(domain.label + " supplies") {
     supplyQuery = cat.label
     navigate(ArkPage.SUPPLIES)
    })
   }
  }

  val modelInspection=ModelStore.inspect(filesDir,verifyDigest=false)
  val modelLine=when(modelInspection.state) {
   InstalledModelState.ABSENT -> "Offline AI not set up"
   InstalledModelState.DAMAGED -> "Offline AI needs repair"
   InstalledModelState.METADATA_ONLY, InstalledModelState.VERIFIED -> "Offline AI metadata present (checked before use)"
  }
  val offline=ui.card(body,"Offline readiness",packCountLabel(archives.size)+" \u00b7 "+modelLine)
  offline.addView(ui.button("Add offline knowledge") { navigate(ArkPage.ACQUIRE) })
  if(modelInspection.state==InstalledModelState.ABSENT) offline.addView(ui.button("Set up offline AI") { navigate(ArkPage.SETUP) })
  else if(modelInspection.state==InstalledModelState.DAMAGED) offline.addView(ui.button("Repair offline AI") { navigate(ArkPage.SETUP) })
  ui.card(body, "Emergency help", "ARK is a preparedness tool, not an emergency service. If you are in immediate danger, contact local emergency services.")
 }

 /** Dedicated household emergency plan editor: offline, private, user-owned. */
 private fun renderEmergencyPlan() {
  val plan = loadEmergencyPlan()
  val status = EmergencyPlanRules.status(plan)
  body.addView(ui.label("Keep household emergency details available offline.", ArkUi.TextRole.LEAD))
  body.addView(ui.label("Record a meeting place, contacts and any medical or access needs. Everything stays on this device. ARK never invents these details or shares them in downloads.", ArkUi.TextRole.SUPPORTING))
  val hero = ui.heroCard(body, "Household plan", status.headline, status.detail)
  hero.addView(ui.chip(
   when {
    status.ready -> "Plan ready"
    status.recordedFields > 0 -> "Plan started · " + status.recordedFields + " of " + status.totalFields + " recorded"
    else -> "No plan yet"
   },
   if (status.ready) ArkUi.ChipKind.READY else ArkUi.ChipKind.NEUTRAL))
  hero.addView(ui.button("Emergency information", primary = true) { navigate(ArkPage.EMERGENCY) })

  val form = ui.card(body, "Plan details", "Leave a field blank if it does not apply. You can update it at any time.")
  val meetingField = ui.field("e.g. Community hall, corner of Main and Park", plan.meetingPlace)
  form.addView(ui.label("Meeting place", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(meetingField)
  val outOfAreaField = ui.field("Name and phone number outside this area", plan.outOfAreaContact)
  form.addView(ui.label("Out-of-area contact", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(outOfAreaField)
  val localContactField = ui.field("Name and phone number nearby", plan.localContact)
  form.addView(ui.label("Local emergency contact", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(localContactField)
  val medicalField = ui.field("e.g. medicines, mobility or communication needs", plan.medicalNeeds)
  form.addView(ui.label("Medical or access needs", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(medicalField)
  val notesField = ui.multilineField("Evacuation route, meeting instructions or other notes (optional)", plan.evacuationNotes, 3)
  form.addView(ui.label("Evacuation notes (optional)", ArkUi.TextRole.MUTED).apply { setPadding(0, ui.dp(8), 0, 0) })
  form.addView(notesField)
  form.addView(ui.button("Save emergency plan", primary = true) {
   saveEmergencyPlan(EmergencyPlan(
    meetingPlace = meetingField.text.toString(),
    outOfAreaContact = outOfAreaField.text.toString(),
    localContact = localContactField.text.toString(),
    medicalNeeds = medicalField.text.toString(),
    evacuationNotes = notesField.text.toString()
   ))
   report("Emergency plan saved on this device.")
   render()
  })
  form.addView(ui.label("Stored only on this device. It is not included in downloads or shared packages.", ArkUi.TextRole.MUTED))

  val next = ui.card(body, "Related tools", "Use the plan together with your supplies and official regional guidance.")
  next.addView(ui.button("Open preparedness") { navigate(ArkPage.PREPAREDNESS) })
  next.addView(ui.button("Open my supplies") { navigate(ArkPage.SUPPLIES) }.apply {
   contentDescription = "Open saved supplies"
  })
  next.addView(ui.button("Official emergency sources") {
   directoryQuery = "emergency"; directoryCategory = KnowledgeTopic.PREPAREDNESS
   navigate(ArkPage.KNOWLEDGE_DIRECTORY)
  })
  if (!status.ready) {
   body.addView(ui.label("Missing from your plan: " + status.missing.joinToString(", ") + ".", ArkUi.TextRole.MUTED))
  }
 }

 private fun renderSearch() {
  val input = ui.field("Article title or pack name", searchQuery)
  searchField = input
  body.addView(input)
  val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
  fun submit() {
   val query = input.text.toString().trim()
   if (busy || query.isEmpty()) return
   dismissKeyboard(input)
   searchQuery = query
   searchResult = null
   searchDisplayTitles.clear()
   searchRelatedArticles = emptyList()
   searchRelatedProblems = emptyList()
   if (page == ArkPage.SEARCH) recordRecent(query)
   drawSearchResults(results)
   searchArticles(query, results)
  }
  input.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
  input.setOnEditorActionListener { _, id, _ ->
   if (id == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) { submit(); true } else false
  }
  action("Search", primary = true) { submit() }
  body.addView(results)
  searchResultsView = results
  drawSearchResults(results)
 }

 private fun addSavedSourceCard(parent: LinearLayout, saved: SavedSource) {
  val card = ui.card(parent, saved.title, saved.source.ifBlank { "Saved source" })
  card.addView(ui.chip("Saved on this device", ArkUi.ChipKind.NEUTRAL))
  val preview = saved.text.take(240)
  card.addView(ui.label(if (preview.length < saved.text.length) preview + "\u2026" else preview))
  card.addView(ui.button("View source") { showDetails("Source details", saved.source + "\n\n" + saved.text) })
  card.addView(ui.button("Remove saved source") { removeSavedSource(saved); render() })
 }

 private fun drawSearchResults(results: LinearLayout) {
  results.removeAllViews()
  if (searchQuery.isBlank()) {
   val card = ui.card(results, "Find an article", "Enter a title or its beginning. ARK looks for exact installed articles first, then related titles. It also checks knowledge pack names and the online source directory.")
   if (archives.isEmpty()) card.addView(ui.button("Add offline knowledge") { navigate(ArkPage.ACQUIRE) })
   val recents = loadRecents()
   if (recents.isNotEmpty()) {
    results.addView(ui.label("Recent searches", ArkUi.TextRole.SECTION))
    val recentCard = ui.card(results, "Recent", "Tap to search again.")
    recents.forEach { recent ->
     ui.row(recentCard, recent, null) {
      if (busy) return@row
      searchField?.setText(recent)
      searchField?.setSelection(recent.length)
      searchQuery = recent; searchResult = null; searchDisplayTitles.clear()
      searchRelatedArticles = emptyList(); searchRelatedProblems = emptyList()
      drawSearchResults(results)
      searchArticles(recent, results)
     }
    }
   }
   val saved = loadSavedSources()
   if (saved.isNotEmpty()) {
    results.addView(ui.label("Saved sources", ArkUi.TextRole.SECTION))
    saved.forEach { addSavedSourceCard(results, it) }
   }
   val ready = readyPacks()
   if (ready.isNotEmpty()) {
    results.addView(ui.label("Installed packs", ArkUi.TextRole.SECTION))
    ready.forEach { pack ->
     val packCard = ui.card(results, pack.optString("name"), "Installed \u00b7 ready offline")
     packCard.addView(ui.chip(sourceStateForPack(true, true, pack.optString("integrity") == "publisher-verified").chipLabel, ArkUi.ChipKind.READY))
     packCard.addView(ui.button("Open reader", primary = true) { if (!busy) openReader(pack) })
    }
   }
   results.addView(ui.label("Browse preparedness topics", ArkUi.TextRole.SECTION))
   val topics = ui.card(results, "Topics", "Official sources and installed knowledge by topic.")
   PreparednessDomain.entries.forEach { domain ->
    ui.row(topics, domain.label, domain.blurb) {
     directoryQuery = domain.directoryQuery; directoryCategory = domain.topic
     navigate(ArkPage.KNOWLEDGE_DIRECTORY)
    }
   }
   return
  }
  val result = searchResult ?: return
  val matchingPacks = archives.filter { it.optString("name").contains(searchQuery, ignoreCase = true) }
  val catalog = KnowledgeCatalog.search(searchQuery)
  val matches = result.first.outcomes.filterIsInstance<ArchiveEvidenceOutcome.Match>()
  val unavailable = result.first.outcomes.filterIsInstance<ArchiveEvidenceOutcome.Unavailable>()
  val savedMatches = filterSavedSources(loadSavedSources(), searchQuery)
  if (matches.isNotEmpty()) results.addView(ui.label("Installed articles", ArkUi.TextRole.SECTION))
  matches.forEach { match ->
   val displayTitle = searchDisplayTitles.titleFor(match.evidence.source)
   val card = ui.card(results, displayTitle, match.archiveName)
   card.addView(ui.chip("Installed \u00b7 readable", ArkUi.ChipKind.READY))
   val excerpt = match.evidence.text.take(240).dropLastWhile { it.isHighSurrogate() }
   card.addView(ui.label(if (excerpt.length < match.evidence.text.length) excerpt + "\u2026" else excerpt))
   card.addView(ui.button("View source") { showDetails("Source details", sourceDetails(match.evidence.source) + "\n\n" + match.evidence.text) })
   val pack = archives.firstOrNull { archive ->
    KnowledgeIdentity.matchesArchive(archive.optString("packageId"),archive.optString("contentSha256"),
     match.evidence.source.packageId,match.evidence.source.revision)
   }
   if (pack != null) card.addView(ui.button("Read article") {
    openReader(pack, match.evidence.source.documentId, displayTitle)
   })
   card.addView(ui.button("Save source") { saveSource(displayTitle, match.archiveName, match.evidence.text) })
  }
  if (searchRelatedArticles.isNotEmpty()) results.addView(ui.label("Related articles", ArkUi.TextRole.SECTION))
  searchRelatedArticles.forEach { hit ->
   val card = ui.card(results, hit.displayTitle, hit.archiveName)
   card.addView(ui.chip("Related \u00b7 installed \u00b7 readable", ArkUi.ChipKind.READY))
   card.addView(ui.label(hit.excerpt))
   card.addView(ui.button("View source") { showDetails("Source details", sourceDetails(hit.source) + "\n\n" + hit.excerpt) })
   val pack = archives.firstOrNull { archive ->
    KnowledgeIdentity.matchesArchive(archive.optString("packageId"),archive.optString("contentSha256"),
     hit.source.packageId,hit.source.revision)
   }
   if (pack != null) card.addView(ui.button("Read article") {
    openReader(pack, hit.source.documentId, hit.displayTitle)
   })
  }
  if (matchingPacks.isNotEmpty()) results.addView(ui.label("Pack names", ArkUi.TextRole.SECTION))
  matchingPacks.forEach { pack ->
   val card = ui.card(results, pack.optString("name"), "Offline knowledge pack")
   val st = sourceStateForPack(archiveHasAccess(pack), archiveHasBinding(pack), pack.optString("integrity") == "publisher-verified")
   card.addView(ui.chip(st.chipLabel, ui.chipKindFor(st)))
   card.addView(ui.button("Open library") { navigate(ArkPage.LIBRARY) })
  }
  if (catalog.isNotEmpty()) results.addView(ui.label("Available sources", ArkUi.TextRole.SECTION))
  catalog.forEach { source ->
   val card = ui.card(results, source.name, "Online source directory \u00b7 " + source.description)
   card.addView(ui.chip(SourceStateKind.AVAILABLE_ONLINE.chipLabel, ArkUi.ChipKind.NEUTRAL))
   card.addView(ui.button("Visit website") { openSource(source.url) })
  }
  if (savedMatches.isNotEmpty()) {
   results.addView(ui.label("Saved sources", ArkUi.TextRole.SECTION))
   savedMatches.forEach { addSavedSourceCard(results, it) }
  }
  if (matches.isEmpty() && searchRelatedArticles.isEmpty() && matchingPacks.isEmpty() && catalog.isEmpty() && savedMatches.isEmpty()) {
   when {
    archives.isEmpty() -> ui.card(results, "No offline knowledge yet", "Add a pack to search saved articles.")
     .addView(ui.button("Add offline knowledge") { navigate(ArkPage.ACQUIRE) })
    unavailable.isEmpty() && searchRelatedProblems.isEmpty() -> ui.card(results, "No exact article match", "Try the full article title, its beginning, or a different spelling.")
    else -> ui.card(results, "No readable matches", "Some packs could not be searched.")
   }
  }
  if (unavailable.isNotEmpty() || searchRelatedProblems.isNotEmpty()) {
   val card = ui.card(results, "Some packs could not be searched", "Results may be incomplete.")
   card.addView(ui.button("View details") {
    showDetails("Search details", (unavailable.map { it.archiveName + "\n" + it.reason } + searchRelatedProblems).joinToString("\n\n"))
   })
  }
  if (matches.isNotEmpty()) results.addView(ui.button("Search details") { showDetails("Search details", semanticStatus(result.second)) })
 }

 private fun dismissKeyboard(input: EditText) {
  getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(input.windowToken, 0)
  input.clearFocus()
 }

 private fun report(message: String, details: String? = null) {
  status.text = message
  statusDetails = details
 }

 private fun showDetails(title: String, details: String) {
  val content = ui.label(details).apply {
   setPadding(ui.dp(24), ui.dp(8), ui.dp(24), ui.dp(16))
   setTextIsSelectable(true)
  }
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title)
   .setView(ScrollView(this).apply { addView(content) })
   .setPositiveButton("Close", null).show()
 }

 private fun searchArticles(query:String,results:LinearLayout) {
  busy=true; status.text="Searching your offline library…"
  worker.execute {
   val displayTitles = mutableMapOf<SourceRef, String?>()
   val relatedArticles = mutableListOf<RelatedArticleHit>()
   val relatedProblems = mutableListOf<String>()
   val selection=ExactEvidenceSelector.select(query,archives.map { archive ->
    ExactEvidenceArchive(archive.optString("name","Archive")) {
     withInstalledArchive(archive) { source,header,packageId ->
      var exactRead:ZimBlobRead?=null
      var exactEntryIndex:Long?=null
      val found=ZimDirectory.findExact(source,header,query,::titleListingProgress)
      if(found!=null) {
       val entry=ZimDirectory.resolveRedirect(source,header,found)
       require(entry.kind==ZimEntryKind.CONTENT) { "Resolved entry is not content." }
       exactRead=ZimCluster.readBlobWithProvenance(source,header,entry,packageId,source.fingerprint.sha256)
       displayTitles[exactRead.sourceRef] = entry.title
       exactEntryIndex=entry.index
      }
      // Related hits are presentation only and never enter the evidence
      // selection above; their failures are kept separate from the exact
      // outcome for this archive. The archive is already bound/open here, so
      // an access or binding failure still surfaces as Unavailable there.
      val related=RelatedArticleSearch.searchArchive(
       archive.optString("name","Archive"),source,header,packageId,source.fingerprint.sha256,
       query,exactEntryIndex,::titleListingProgress
      )
      relatedArticles.addAll(related.hits)
      relatedProblems.addAll(related.problems)
      exactRead
     }
    }
   })
   val semantic=DeterministicQueryOrchestrator.evaluate(null,selection,RulesetCatalogue.loadAuthorities(filesDir))
    runOnUiThread { if(!isDestroyed) {
    busy=false
    if (searchResultsView === results) {
     searchResult = selection to semantic
     searchDisplayTitles.replace(displayTitles)
     searchRelatedArticles = relatedArticles.toList()
     searchRelatedProblems = relatedProblems.distinct()
     drawSearchResults(results)
    }
    status.text = ""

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
  action("Choose your situation") { chooseReadinessProfile() }
  action("View preparation plan") { showPreparationPlan(profile) }
 }
 private fun chooseReadinessProfile() {
  val profiles=ReadinessCatalog.profiles
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Your starting situation")
   .setItems(profiles.map { it.title }.toTypedArray()) { _,which ->
    readinessPrefs.edit().putString("profile",profiles[which].id).apply(); render()
   }.show()
 }
 private fun showPreparationPlan(profile:ScenarioProfile) {
  val installed=archives.filter { archiveHasAccess(it) && archiveHasBinding(it) }
   .mapNotNull { it.optString("packageId").takeIf(String::isNotBlank) }.toSet()
  val userProfile=loadUserProfile()
  val plan=ReadinessEngine.plan(profile,installed,userProfile.domainPriorities,userProfile.region)
  val details=plan.recommendations.joinToString("\n\n") {
   val size=it.estimatedBytes?.let { bytes -> " • about "+java.text.NumberFormat.getNumberInstance().format(bytes/1_000_000_000.0)+" GB" } ?: ""
   it.title+size+"\n"+it.reason+"\n"+if(it.availability==PackageAvailability.AVAILABLE) "Available from its listed source." else "Not downloadable in this build."
  }
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Preparation plan")
   .setMessage("For "+profile.title+". "+plan.rankingExplanation+"\n\nDownloads are not started automatically, and this order does not make any package available, installed or verified.\n\n"+details)
   .setNegativeButton("Close",null).setPositiveButton("Save plan") { _,_ ->
    readinessPrefs.edit().putString("saved_plan",profile.id).apply(); status.text="Preparation plan saved locally."
   }.show()
 }
 private fun chooseKnowledgeCollection() {
  // Categories verified against the live Kiwix OPDS catalogue (2026-12-23).
  val collections=listOf(
   "Wikipedia" to "wikipedia",
   "Wiktionary" to "wiktionary",
   "Wikibooks" to "wikibooks",
   "Wikivoyage" to "wikivoyage",
   "Wikiversity" to "wikiversity",
   "Wikisource" to "wikisource",
   "Wikinews" to "wikinews",
   "Wikiquote" to "wikiquote",
   "Project Gutenberg" to "gutenberg",
   "Stack Exchange" to "stack_exchange",
   "TED" to "ted",
   "PhET" to "phet",
   "Other collections" to "other"
  )
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Choose a collection")
   .setItems(collections.map { it.first }.toTypedArray()) { _,which ->
    fetchWikipediaOptions(collections[which].first,collections[which].second)
   }.setNegativeButton("Cancel",null).show()
 }

 private val kiwixLanguages=listOf(
  "English" to "eng","Español" to "spa","Français" to "fra","Português" to "por","Deutsch" to "deu",
  "Italiano" to "ita","Nederlands" to "nld","Polski" to "pol","Русский" to "rus","العربية" to "ara",
  "हिन्दी" to "hin","বাংলা" to "ben","Kiswahili" to "swa","Bahasa Indonesia" to "ind","中文" to "zho",
  "日本語" to "jpn","한국어" to "kor","Türkçe" to "tur","فارسی" to "fas","اردو" to "urd","Tiếng Việt" to "vie"
 )
 private fun kiwixLanguage():String=cataloguePrefs.getString("kiwix_language","eng") ?: "eng"
 private fun kiwixLanguageName():String=kiwixLanguages.firstOrNull { it.second==kiwixLanguage() }?.first ?: "English"
 private fun chooseKiwixLanguage() {
  val current=kiwixLanguages.indexOfFirst { it.second==kiwixLanguage() }.coerceAtLeast(0)
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Download language")
   .setSingleChoiceItems(kiwixLanguages.map { it.first }.toTypedArray(),current) { dialog,which ->
    cataloguePrefs.edit().putString("kiwix_language",kiwixLanguages[which].second).apply()
    dialog.dismiss(); report("Downloads will use "+kiwixLanguages[which].first+" editions where available."); render()
   }.setNegativeButton("Cancel",null).show()
 }

 private fun fetchWikipediaOptions(title:String="Wikipedia",category:String="wikipedia") {
  val language=kiwixLanguage()
  busy=true; report("Checking the Kiwix catalogue…")
  worker.execute {
   val result=runCatching { KiwixCatalogClient.entries(category,language) }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    result.onSuccess { entries ->
     if(entries.isEmpty()) report("No "+kiwixLanguageName()+" "+title+" downloads are currently listed.")
     else if(page==ArkPage.ACQUIRE) chooseWikipediaOption(entries,title)
    }.onFailure { report("Couldn’t load knowledge downloads. Tap for details.",it.message) }
   } }
  }
 }

 private fun chooseWikipediaOption(entries:List<KiwixCatalogEntry>,title:String) {
  val planned=KiwixStoragePlanner.plan(entries,availableDownloadBytes())
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Choose "+title)
   .setItems(planned.map { KiwixStoragePlanner.optionLabel(it,::formatBytes) }.toTypedArray()) { _,which ->
    resolveKnowledgeDownload(planned[which].entry,entries)
   }
   .setNegativeButton("Cancel",null).show()
 }

 private fun resolveKnowledgeDownload(entry:KiwixCatalogEntry,siblings:List<KiwixCatalogEntry> = emptyList()) {
  if(busy) return
  if(entry.metalinkUrl==null) { confirmWikipediaDownload(entry,siblings); return }
  busy=true; report("Checking download details…")
  worker.execute {
   val result=runCatching { KiwixCatalogClient.resolveDownload(entry) }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    result.onSuccess { if(page==ArkPage.ACQUIRE) confirmWikipediaDownload(it,siblings) }
     .onFailure { report("Couldn’t read download details. Tap for details.",it.message) }
   } }
  }
 }

 private fun confirmWikipediaDownload(entry:KiwixCatalogEntry,siblings:List<KiwixCatalogEntry> = emptyList()) {
  val available=availableDownloadBytes()
  val assessment=KiwixStoragePlanner.assess(entry,available)
  val enough=assessment.canQueue
  val smallerAlternative=if(!enough) KiwixStoragePlanner.smallestFittingAlternative(siblings,available,entry.id) else null
  val verification=if(entry.expectedSha256!=null || entry.checksumUrl!=null) "Publisher checksum available."
   else "Publisher SHA-256 unavailable. ARK will check the file format and record its identity."
  val storageNote=buildString {
   append("\nStorage check: ").append(assessment.fit.label)
   assessment.shortfallBytes?.let { append(" (free at least ").append(formatBytes(it)).append(" including 256 MB headroom)") }
   append("\n").append(assessment.detail)
   if(smallerAlternative!=null) {
    append("\nSmaller fitting edition available: ").append(smallerAlternative.title)
     .append(" (").append(formatBytes(smallerAlternative.bytes)).append(").")
   }
  }
  val message=entry.summary+"\n\nSource: "+entry.downloadUrl+"\nSize: "+formatBytes(entry.bytes)+
   "\nLicence: Unknown — check the provider terms for this collection before relying on it."+
   "\nAvailable app storage: "+formatBytes(available)+storageNote+"\n"+verification+
   "\n\nDownloads require internet. When complete, return to Library to verify and add the pack."
  val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle(entry.title).setMessage(message)
   .setNegativeButton("Cancel",null)
  if(enough) {
   dialog.setPositiveButton("Download") { _,_ ->
    runCatching { downloadQueue.enqueue(entry) }.onSuccess {
     report("Download queued. Open Library and refresh downloads to verify and add the pack.")
     navigate(ArkPage.LIBRARY)
    }.onFailure { report("Could not queue download.",it.message) }
   }
  } else if(smallerAlternative!=null) {
   dialog.setPositiveButton("Choose smaller edition") { _,_ -> resolveKnowledgeDownload(smallerAlternative,siblings) }
  } else {
   dialog.setPositiveButton("Close",null)
  }
  dialog.show()
 }

 private fun availableDownloadBytes():Long? {
  val path=getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)?.path ?: return null
  return runCatching { android.os.StatFs(path).availableBytes }.getOrNull()
 }
 private fun formatBytes(bytes:Long?):String {
  if(bytes==null) return KnowledgeSetupRules.UNKNOWN
  val gb=bytes/1_000_000_000.0
  return if(gb>=1) java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits=1 }.format(gb)+" GB"
   else java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits=0 }.format(bytes/1_000_000.0)+" MB"
 }
 private fun downloadPanel() {
  val tasks=downloadQueue.tasks().filter { task ->
   val uri=downloadQueue.completedUri(task)
   archives.none { it.optString("localPath").isNotBlank() && it.optString("localPath")==task.localPath } &&
    (uri==null || archives.none { it.optString("uri")==uri.toString() })
  }
  if(tasks.isEmpty()) return
  body.addView(ui.label("Downloads", ArkUi.TextRole.SECTION))
  action("Refresh downloads") { render() }
  tasks.forEach { task ->
   val progress=downloadQueue.progress(task)
   fun chipText(p:KiwixDownloadProgress):String=when {
    p.failed -> "Download blocked"
    p.complete -> if (task.verified) "Verified \u00b7 ready to add" else "Downloaded \u00b7 verify to add"
    p.state==KiwixDownloadState.PENDING -> "Queued"
    p.state==KiwixDownloadState.PAUSED -> "Paused"
    else -> "Downloading"
   }
   val kind = when {
    progress.failed -> ArkUi.ChipKind.BLOCKED
    progress.complete -> if (task.verified) ArkUi.ChipKind.READY else ArkUi.ChipKind.WORKING
    else -> ArkUi.ChipKind.WORKING
   }
   val card = ui.card(body, task.title)
   val message = ui.label(progress.label, ArkUi.TextRole.SUPPORTING).apply { setPadding(0, 0, 0, ui.dp(4)) }
   card.addView(message)
   val chip = ui.chip(chipText(progress), kind)
   card.addView(chip)
   val bar = if (progress.active) ui.progressBar(card, progress.percent).apply {
    visibility = if (progress.state == KiwixDownloadState.RUNNING) View.VISIBLE else View.GONE
   } else null
   val exactBytes=task.expectedBytes.takeIf { task.bytesExact }
   if(progress.complete) {
    val uri=downloadQueue.completedUri(task)
    val actualBytes=uri?.let(::downloadedBytes)
    if(downloadSizeState(exactBytes,actualBytes)==DownloadSizeState.MISMATCH) {
     card.addView(ui.label("Incomplete download: "+formatBytes(actualBytes)+" of "+formatBytes(exactBytes)+"."))
     card.addView(ui.button("Discard incomplete download") { discardDownload(task) })
    } else when {
     task.verified -> card.addView(ui.button("Add verified "+task.title+" to library", primary = true) { addDownloadedTask(task,"publisher-verified") })
     task.checksumUrl!=null || task.expectedSha256!=null -> card.addView(ui.button("Verify "+task.title, primary = true) { verifyDownloadedTask(task) })
     else -> card.addView(ui.button("Add "+task.title+" (publisher verification unavailable)") { addDownloadedTask(task,"publisher-hash-unavailable") })
    }
   }
   if(progress.failed) {
    val retry=downloadQueue.retryEntry(task)
    card.addView(ui.label("Check your connection or free up storage, then try again \u2014 or browse alternatives in the knowledge directory.", ArkUi.TextRole.MUTED))
    if(retry!=null) card.addView(ui.button("Retry download", primary = true) {
     if(!busy) {
      runCatching { downloadQueue.enqueue(retry) }
       .onSuccess { downloadQueue.discard(task.id); report("Download restarted."); render() }
       .onFailure { report("Couldn\u2019t restart the download. Tap for details.",it.message) }
     }
    })
    card.addView(ui.button("Browse alternatives") { openKnowledgeDirectory() })
   }
   card.addView(ui.button("Discard download") { discardDownload(task) })
   if (progress.active && bar != null) {
    fun refresh() {
     val next=downloadQueue.progress(task)
     if (next.complete || next.failed) { render(); return }
     message.text=next.label
     chip.text=chipText(next)
     bar.visibility=if(next.state==KiwixDownloadState.RUNNING) View.VISIBLE else View.GONE
     bar.apply {
      if (next.percent != null) {
       isIndeterminate=false
       max=100
       this.progress=next.percent
      } else isIndeterminate=true
     }
     card.postDelayed({
      if(card.isAttachedToWindow && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) refresh()
     },2_000)
    }
    card.postDelayed({
     if(card.isAttachedToWindow && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) refresh()
    },2_000)
   }
  }
 }

 private fun downloadedBytes(uri:Uri):Long? = runCatching {
  contentResolver.openFileDescriptor(uri,"r")?.use { it.statSize.takeIf { size -> size>=0 } }
 }.getOrNull()
 private fun discardDownload(task:KiwixDownloadTask) {
  if(busy) return
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Discard this download?")
   .setNegativeButton("Cancel",null).setPositiveButton("Discard") { _,_ -> downloadQueue.discard(task.id); render() }.show()
 }
 private fun addDownloadedTask(task:KiwixDownloadTask, integrity:String) {
  if(busy) return
  val uri=downloadQueue.completedUri(task) ?: run { status.text="Completed file is not available; try downloading again."; return }
  val actualBytes=downloadedBytes(uri)
  if(downloadSizeState(task.expectedBytes.takeIf { task.bytesExact },actualBytes)==DownloadSizeState.MISMATCH) {
   report("This download is incomplete. Discard it and download again.",
    "Expected "+formatBytes(task.expectedBytes)+" but found "+formatBytes(actualBytes)+" on this device.")
   return
  }
  inspect(uri,persistRequested=false,managed=true,packageId=task.packageId,integrity=integrity,publisherFingerprint=task.verifiedFingerprint,downloadTitle=task.title,localPath=task.localPath,downloadId=task.id)
 }
 private fun verifyDownloadedTask(task:KiwixDownloadTask) {
  if(busy) return
  if(task.expectedSha256==null && task.checksumUrl==null) return
  val exactBytes=task.expectedBytes.takeIf { task.bytesExact }
  val uri=downloadQueue.completedUri(task) ?: run { status.text="Completed file is not available."; return }
  busy=true; cancelVerification=false; status.text="Getting publisher checksum…"
  worker.execute {
   val result=runCatching {
    val expected=task.expectedSha256 ?: KiwixChecksumClient.fetch(requireNotNull(task.checksumUrl))
    contentResolver.openInputStream(uri)?.use { input ->
     if(exactBytes!=null) {
      val outcome=PackageIntegrity.verify(input,exactBytes,expected) { cancelVerification || Thread.currentThread().isInterrupted }
      Triple(outcome,expected,exactBytes)
     } else {
      val check=verifyHash(input,expected) { cancelVerification || Thread.currentThread().isInterrupted }
      Triple(check.result,expected,check.bytes)
     }
    } ?: error("Cannot open downloaded file")
   }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    val checked=result.getOrNull()
    status.text=if(checked==null) "Verification failed: "+(result.exceptionOrNull()?.message ?: "Unknown error")
    else when(checked.first) {
     IntegrityResult.MATCH -> {
      downloadQueue.markVerified(task.id,checked.second,checked.third)
      render()
      if(exactBytes!=null) "Matches the publisher size and SHA-256."
      else "Matches the publisher SHA-256. Recorded size: "+formatBytes(checked.third)
     }
     IntegrityResult.SIZE_MISMATCH -> "Verification failed: file size does not match the publisher record."
     IntegrityResult.HASH_MISMATCH -> "Verification failed: SHA-256 does not match the publisher record."
     IntegrityResult.CANCELLED -> "Verification cancelled."
     IntegrityResult.INVALID_EXPECTATION -> "Publisher verification details were invalid."
    }
   } }
  }
 }
 private fun checkingStatus():AnswerCheckingStatus {
  val usablePacks=archives.filter { archiveHasAccess(it) && archiveHasBinding(it) }
   .map { InstalledKnowledgeIdentity(it.optString("packageId"),it.optString("contentSha256")) }
   .filter { it.packageId.isNotBlank() && it.revision.matches(Regex("[a-f0-9]{64}")) }.toSet()
  return answerCheckingStatus(RulesetCatalogue.loadAuthorities(filesDir),usablePacks)
 }

 private fun renderAsk() {
  body.addView(ui.label("Ask questions using the knowledge on this device.", ArkUi.TextRole.LEAD))
  val inspection = ModelStore.inspect(filesDir,verifyDigest=false)
  val model = inspection.model
  val ready = readyPacks()
  val checking = checkingStatus()
  val needsRepair = inspection.state == InstalledModelState.DAMAGED ||
   (inspection.state == InstalledModelState.METADATA_ONLY && inspection.model?.sha256 == modelCheckFailedSha)
  val statusCard = ui.card(body, "Ask ARK can use",
   (if (ready.isEmpty()) "No packs are ready offline." else ready.size.toString() + (if (ready.size == 1) " pack ready offline" else " packs ready offline") +
    (if (ready.isNotEmpty()) ": " + ready.joinToString(", ") { it.optString("name").take(48) } else "")) +
   "\n" + checking.description +
   if (assistantScope().includeKnowledgeReferences) "" else "\nLibrary access is off in settings.")
  statusCard.addView(ui.chip(when {
   inspection.state == InstalledModelState.ABSENT -> "AI model not installed"
   inspection.state == InstalledModelState.DAMAGED -> "AI model needs repair"
   inspection.state == InstalledModelState.METADATA_ONLY && inspection.model?.sha256 == modelCheckFailedSha -> "AI model needs repair"
   else -> "AI model installed \u00b7 " + formatBytes(model!!.bytes)
  }, if (inspection.state == InstalledModelState.ABSENT || needsRepair) ArkUi.ChipKind.BLOCKED else ArkUi.ChipKind.READY))
  statusCard.addView(ui.chip(if (checking == AnswerCheckingStatus.AVAILABLE) "Checked answers available" else "Checked answers unavailable",
   if (checking == AnswerCheckingStatus.AVAILABLE) ArkUi.ChipKind.READY else ArkUi.ChipKind.NEUTRAL))
  if (needsRepair) {
   val card = ui.card(body, "Offline AI needs repair", "The installed model failed its integrity check: "+(inspection.reason ?: "stored model digest mismatch")+". Reading and search still work offline.")
   card.addView(ui.chip("Needs repair", ArkUi.ChipKind.BLOCKED))
   card.addView(ui.button("Repair offline AI", primary = true) { navigate(ArkPage.SETUP) })
   return
  }
  if (model == null) {
   val card = ui.card(body, "Set up offline AI", "Add a compatible model to use Ask ARK. You can already read and search your library.")
   card.addView(ui.chip("Model not installed \u2014 choose a model", ArkUi.ChipKind.BLOCKED))
   card.addView(ui.button("Set up offline AI", primary = true) { navigate(ArkPage.SETUP) })
   return
  }
  if (archives.isEmpty()) {
   val card = ui.card(body, "Add knowledge to get started", "Ask ARK needs articles from your offline library.")
   card.addView(ui.button("Add offline knowledge", primary = true) { navigate(ArkPage.ACQUIRE) })
   return
  }
  if (ready.isEmpty()) {
   val card = ui.card(body, "No pack is ready to read", "Your packs need reconnecting or adding again before Ask ARK can use them.")
   card.addView(ui.button("Open library", primary = true) { navigate(ArkPage.LIBRARY) })
   return
  }
  if (!assistantScope().includeKnowledgeReferences) {
   val card = ui.card(body, "Library access is off", "Allow Ask ARK to use your offline library in settings.")
   card.addView(ui.button("Open settings") { navigate(ArkPage.SETUP) })
   return
  }
  val aiHeading = ui.card(body, "Offline AI", "Metadata present \u00b7 full SHA-256 verified before each use \u00b7 "+formatBytes(model.bytes)+" \u00b7 "+model.originalName+" \u00b7 SHA-256 "+model.sha256.take(12)+"…")
   aiHeading.addView(ui.label("The local model drafts responses from article excerpts found by title or path and, when an index is available, article text. Drafts can be wrong and are not checked against source claims."))
  modelPreference()?.let { aiHeading.addView(ui.label("Selected priority: " + modelPreferenceLabel(it) + " (choice made in offline setup).", ArkUi.TextRole.MUTED)) }
  val question = ui.field("Ask a question", lastDraftQuestion)
  body.addView(question)
  if (ready.isNotEmpty()) {
   body.addView(ui.label("Suggested from your library", ArkUi.TextRole.SECTION))
   val suggest = ui.card(body, "Start with a pack", "Ask about an installed pack \u2014 ARK retrieves excerpts by article title or path, and by article text when an article-text index is present.")
   ready.take(4).forEach { pack ->
    suggest.addView(ui.button("Ask about " + pack.optString("name").take(56)) {
     question.setText(pack.optString("name")); question.setSelection(question.text.length)
    })
   }
  }
  fun submitDraft() {
   dismissKeyboard(question)
   askLocalAssistant(question.text.toString().trim())
  }
  question.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
  question.setOnEditorActionListener { _, id, _ ->
   if (id == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) { submitDraft(); true } else false
  }
  action("Ask offline AI", primary = true) { submitDraft() }
  val draftView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
  body.addView(draftView)
  draftAnswerView = draftView
  updateDraftAnswer()
  if(checking==AnswerCheckingStatus.AVAILABLE) {
   val checkedCard=ui.card(body,"Checked answers","Checked answers quote only sources matched by an approved checking file for this edition.")
   val exact = ui.field("Enter an exact article title", lastQuestion)
   checkedCard.addView(exact)
   fun submitChecked() {
    dismissKeyboard(exact)
    askCheckedAnswer(exact.text.toString().trim())
   }
   exact.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
   exact.setOnEditorActionListener { _, id, _ ->
    if (id == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) { submitChecked(); true } else false
   }
   checkedCard.addView(ui.button("Checked answer", primary = true) { submitChecked() })
   val answer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
   checkedCard.addView(answer)
   assistantAnswerView = answer
   updateAssistantAnswer()
   checkedCard.addView(ui.button("Answer checking settings") { navigate(ArkPage.SETUP) })
  } else {
   val checkedCard=ui.card(body,"Checked answers",checking.description+" Reading, search and unverified AI drafts remain available.")
   checkedCard.addView(ui.chip("Checked answers unavailable", ArkUi.ChipKind.NEUTRAL))
   checkedCard.addView(ui.button("Answer checking settings") { navigate(ArkPage.SETUP) })
  }
  action("Ask ARK settings") { navigate(ArkPage.SETUP) }
 }

 private fun updateDraftAnswer() {
  val answer = draftAnswerView ?: return
  answer.removeAllViews()
  if (pendingDraft) {
   ui.card(answer, "Drafting with the local model…", "Reading retrieved excerpts and running inference on this device.")
   return
  }
  lastNoEvidenceState?.let { renderNoEvidenceState(answer,it); return }
  lastDraftResult?.fold(
   { draft -> renderDraftAnswer(answer,draft) },
   { error -> showDraftFailure(answer,error.message ?: "The local draft could not be generated.") }
  )
 }

 private fun renderDraftAnswer(answer:LinearLayout,draft:DraftAnswer) {
  val interp = draft.interpretation
  if (interp != null && interp.riskLevel == QueryRiskLevel.HIGH && interp.safetyGuidance != null) {
   val safety = ui.emergencyCard(answer, "High-risk safety notice", interp.safetyGuidance)
   safety.addView(ui.button("Emergency information") { navigate(ArkPage.EMERGENCY) })
  }
  val card = ui.card(answer,"AI draft · unverified","Generated on this device. It may be incomplete or wrong and is not checked against source claims. The excerpts below were retrieved deterministically from your library.")
  if (interp != null) {
   card.addView(ui.label(
    "Query: " + interp.intent.label + " · " + interp.riskLevel.label +
     (interp.domain?.let { " · " + it.label } ?: "") +
     " · Region: " + interp.configuredRegion,
    ArkUi.TextRole.MUTED
   ))
  }
  val citations = draft.citationReport
  when {
   citations.hasInvalidCitations -> {
    card.addView(ui.chip("Invalid citation flagged", ArkUi.ChipKind.BLOCKED))
    citations.warning?.let { card.addView(ui.label(it, ArkUi.TextRole.SUPPORTING)) }
   }
   citations.hasValidCitations -> {
    card.addView(ui.label(
     "Referenced excerpts: " + citations.validCitationIds.joinToString(", ") +
      " (unverified model references — confirm in the excerpts below).",
     ArkUi.TextRole.MUTED
    ))
   }
   else -> {
    card.addView(ui.label(
     "Draft did not reference specific excerpt IDs ([S1]…). Inspect the retrieved excerpts below directly.",
     ArkUi.TextRole.MUTED
    ))
   }
  }
  val text = ui.answerBlock(card,draft.answer)
  text.setPadding(0,0,0,0)
  if (interp != null && interp.missingFacts.isNotEmpty()) {
   card.addView(ui.label("Helpful context to check: " + interp.missingFacts.joinToString(" "), ArkUi.TextRole.MUTED))
  }
  // Drafts exist only when retrieval produced excerpts (DraftEvidenceGate);
  // the no-evidence path is rendered separately and never reaches here.
  card.addView(ui.label("Library excerpts retrieved",ArkUi.TextRole.SECTION))
  draft.retrieval.excerpts.forEachIndexed { index, excerpt ->
   val excerptCard = ui.card(card,"[S${index + 1}] " + excerpt.articleTitle.ifBlank { excerpt.source.documentId },excerpt.source.packageId)
   val preview = excerpt.text.takeUnicodeScalars(420)
   if (excerpt.foundViaBodyIndex) excerptCard.addView(ui.label("Found via article-text index; the excerpt below is read from the article itself.", ArkUi.TextRole.MUTED))
   excerptCard.addView(ui.label(if (preview.length<excerpt.text.length) preview+"…" else preview))
   excerptCard.addView(ui.button("View source") {
    showDetails("Source details",sourceDetails(excerpt.source)+"\n\n"+excerpt.text)
   })
   excerptCard.addView(ui.button("Save source") {
    saveSource(excerpt.articleTitle.ifBlank { excerpt.source.documentId }, excerpt.source.packageId, excerpt.text)
   })
   excerptCard.addView(ui.button("Save action") {
    val binding = PreparednessActionRules.sourceFromExcerpt(excerpt)
    val articleLabel = excerpt.articleTitle.ifBlank { excerpt.source.documentId }
    val defaultDomain = PreparednessActionRules.suggestedDomainFor(articleLabel, excerpt.source.packageId)
    confirmPreparednessAction("Review: " + articleLabel, defaultDomain, binding)
   })
   val pack = archives.firstOrNull { archive ->
    KnowledgeIdentity.matchesArchive(archive.optString("packageId"),archive.optString("contentSha256"),
     excerpt.source.packageId,excerpt.source.revision)
   }
   if (pack != null) excerptCard.addView(ui.button("Read article") {
    openReader(pack, excerpt.source.documentId, excerpt.articleTitle)
   })
  }
  val bodyStatuses = draft.retrieval.archiveBodyIndexStatuses
  if (bodyStatuses.any { it.second == QuestionBodyIndexStatus.NOT_BUILT }) {
   card.addView(ui.label("Article-text index not built for some packs; title/path excerpts are unaffected.", ArkUi.TextRole.MUTED))
  }
  if (bodyStatuses.any { it.second == QuestionBodyIndexStatus.UNAVAILABLE }) {
   card.addView(ui.label("Article-text index unavailable for some packs; title/path excerpts are unaffected.", ArkUi.TextRole.MUTED))
  }
  if (bodyStatuses.any { it.second == QuestionBodyIndexStatus.TRUNCATED }) {
   card.addView(ui.label("Article-text index results truncated at the per-pack limit; more matches may exist beyond the shown prefix.", ArkUi.TextRole.MUTED))
  }
  if (draft.retrieval.unavailable.isNotEmpty()) {
   card.addView(ui.button("Show retrieval issues") { showDetails("Retrieval issues",draft.retrieval.unavailable.joinToString("\n")) })
  }
 }

 private fun renderNoEvidenceState(answer:LinearLayout,state:NoEvidenceState) {
  val interp = state.interpretation
  if (interp != null && interp.riskLevel == QueryRiskLevel.HIGH && interp.safetyGuidance != null) {
   val safety = ui.emergencyCard(answer, "High-risk safety notice", interp.safetyGuidance)
   safety.addView(ui.button("Emergency information") { navigate(ArkPage.EMERGENCY) })
  }
  val card = ui.card(answer,state.title,state.message)
  if (interp != null) {
   card.addView(ui.label(
    "Query: " + interp.intent.label + " · " + interp.riskLevel.label +
     (interp.domain?.let { " · " + it.label } ?: "") +
     " · Region: " + interp.configuredRegion,
    ArkUi.TextRole.MUTED
   ))
  }
  card.addView(ui.label("What to try next",ArkUi.TextRole.SECTION))
  state.nextActions.forEach { card.addView(ui.label(it)) }
  card.addView(ui.button("Try a broader question", primary = true) { navigate(ArkPage.ASK) })
  card.addView(ui.button("Search your library") { navigate(ArkPage.SEARCH) })
  card.addView(ui.button("Open library") { navigate(ArkPage.LIBRARY) })
  card.addView(ui.button("Add offline knowledge") { navigate(ArkPage.ACQUIRE) })
  if (state.archiveBodyIndexStatuses.any { it.second == QuestionBodyIndexStatus.NOT_BUILT }) {
   card.addView(ui.label("Article-text index not built for some packs; title and path retrieval ran, but body matches may be missed.", ArkUi.TextRole.MUTED))
  }
  if (state.archiveBodyIndexStatuses.any { it.second == QuestionBodyIndexStatus.UNAVAILABLE }) {
   card.addView(ui.label("Article-text index unavailable for some packs; title/path search still ran.", ArkUi.TextRole.MUTED))
  }
  if (state.archiveBodyIndexStatuses.any { it.second == QuestionBodyIndexStatus.COMPLETED_WITH_HITS }) {
   card.addView(ui.label("The article-text index suggested candidates, but none produced a readable excerpt for this question.", ArkUi.TextRole.MUTED))
  }
  if (state.archiveBodyIndexStatuses.any { it.second == QuestionBodyIndexStatus.TRUNCATED }) {
   card.addView(ui.label("Article-text index results truncated at the per-pack limit; more matches may exist beyond the searched prefix.", ArkUi.TextRole.MUTED))
  }
  if (state.unavailable.isNotEmpty()) {
   card.addView(ui.button("Show retrieval issues") { showDetails("Retrieval issues",state.unavailable.joinToString("\n")) })
  }
 }

 private fun showDraftFailure(answer:LinearLayout,details:String) {
  val card = ui.card(answer,"ARK couldn’t generate a draft","Check that the installed model is available or repair it in offline setup.")
  card.addView(ui.button("Repair offline AI") { navigate(ArkPage.SETUP) })
  card.addView(ui.button("View details") { showDetails("Draft details",details) })
 }

 private fun assistantSettings() {
  body.addView(ui.label("Offline Intelligence", ArkUi.TextRole.LEAD).apply { setPadding(0, ui.dp(4), 0, ui.dp(2)) })
  body.addView(ui.label("Your offline field companion: library, reading and search work without a connection. An on-device model can draft answers from your library, and ARK rechecks it before use.", ArkUi.TextRole.SUPPORTING))
  val inspection = ModelStore.inspect(filesDir,verifyDigest=false)
  val installed = inspection.model
  val device = DeviceProfileCollector.collect(this)
  val presentation = ModelScreenPresenter.present(inspection, modelCheckFailedSha, modelIntegrityVerifiedSha, busy, modelActivity, device.availableStorageBytes)
  val model = ui.card(body, "Your model")
  model.addView(ui.label(presentation.modelName, ArkUi.TextRole.BODY).apply {
   typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
   setPadding(0, ui.dp(2), 0, ui.dp(2))
   contentDescription = "Offline model status: " + presentation.modelName
  })
  val chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
  chipRow.addView(ui.chip(presentation.chipLabel, when (presentation.chipKind) {
   ModelPresentationChipKind.READY -> ArkUi.ChipKind.READY
   ModelPresentationChipKind.WORKING -> ArkUi.ChipKind.WORKING
   ModelPresentationChipKind.BLOCKED -> ArkUi.ChipKind.BLOCKED
   ModelPresentationChipKind.NEUTRAL -> ArkUi.ChipKind.NEUTRAL
  }))
  model.addView(chipRow)
  model.addView(ui.label(presentation.integrityLabel, ArkUi.TextRole.SUPPORTING))
  presentation.fileBytes?.let { model.addView(ui.label("File size: " + formatBytes(it), ArkUi.TextRole.SUPPORTING)) }
  presentation.sha256Short?.let { model.addView(ui.label("SHA-256 " + it + "…", ArkUi.TextRole.MUTED).apply { setTextIsSelectable(true) }) }
  if (presentation.expectedSha256Short != null && presentation.expectedSha256Short != presentation.sha256Short) {
   model.addView(ui.label("Expected SHA-256 " + presentation.expectedSha256Short + "…", ArkUi.TextRole.MUTED).apply { setTextIsSelectable(true) })
  }
  model.addView(ui.label("Free app storage: " + (presentation.freeStorageBytes?.let(::formatBytes) ?: "Unknown"), ArkUi.TextRole.SUPPORTING))
  model.addView(ui.label(presentation.runtimeNote, ArkUi.TextRole.MUTED))
  if (presentation.hasModel) model.addView(ui.label("Model origin: not recorded in installed metadata.", ArkUi.TextRole.MUTED))
  presentation.operationStatus?.let { model.addView(ui.label(it, ArkUi.TextRole.SUPPORTING)) }
  when (presentation.primaryAction) {
   ModelPrimaryAction.NONE_BUSY -> ui.progressBar(model)
   ModelPrimaryAction.FIND_MODEL, ModelPrimaryAction.REPAIR_OR_REPLACE -> model.addView(ui.button(presentation.primaryLabel, primary = true) {
    if (!busy) fetchModelOptions()
   }.apply { contentDescription = ModelScreenPresenter.primaryContentDescription(presentation) })
   ModelPrimaryAction.CHECK_INTEGRITY -> model.addView(ui.button(presentation.primaryLabel, primary = true) {
    if (!busy) checkInstalledModel()
   }.apply { contentDescription = ModelScreenPresenter.primaryContentDescription(presentation) })
   ModelPrimaryAction.ASK_ARK -> model.addView(ui.button(presentation.primaryLabel, primary = true) {
    navigate(ArkPage.ASK)
   }.apply { contentDescription = ModelScreenPresenter.primaryContentDescription(presentation) })
  }
  if (presentation.secondaryActions.isNotEmpty()) model.addView(ui.button("Model actions") {
   showModelActions(presentation)
  }.apply { contentDescription = "Model actions for " + presentation.modelName })
  modelDownloadPanel()
  val plan = if (modelOptions.isEmpty()) null else ModelCatalogPlanner.plan(modelOptions, device, modelPreference())
  val recommendationPresentation = ModelScreenPresenter.recommendation(plan, modelOptionsFromCache)
  val find = ui.card(body, "Find a model", when {
   modelOptions.isEmpty() -> "No publisher models are loaded yet. Use Find a model or Model actions above to check the current catalogue for this device."
   recommendationPresentation != null -> recommendationPresentation.rationale + if (modelOptionsFromCache) "\nPublisher metadata is from the last successful check; the download source is re-checked before queuing." else ""
   else -> (plan?.explanation ?: "No listed model can be recommended yet.") + if (modelOptionsFromCache) "\nPublisher metadata is from the last successful check; the download source is re-checked before queuing." else ""
  })
  if (recommendationPresentation != null && plan != null) {
   find.addView(ui.label(recommendationPresentation.title + " · " + formatBytes(recommendationPresentation.bytes), ArkUi.TextRole.BODY).apply {
    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
   })
   if (recommendationPresentation.tradeoffNotes.isNotEmpty()) find.addView(ui.label("Tradeoff: " + recommendationPresentation.tradeoffNotes.joinToString(" "), ArkUi.TextRole.MUTED))
   find.addView(ui.button("Choose " + recommendationPresentation.title) {
    if (!busy) confirmModelDownload(plan.options.first { it.recommended })
   }.apply { contentDescription = "Choose " + recommendationPresentation.title + " for download after confirmation" })
  }
  find.addView(ui.button("Priority: " + modelPreferenceLabel(modelPreference())) { if (!busy) chooseModelPreference() }.apply { contentDescription = "Priority: " + modelPreferenceLabel(modelPreference()) + ". Change what matters most when ranking models" })
  if (modelOptions.isNotEmpty()) find.addView(ui.button("Review all model options") { if (!busy) chooseModelOption(modelOptions) }.apply { contentDescription = "Review all model options" })
  else if (presentation.primaryAction == ModelPrimaryAction.CHECK_INTEGRITY || presentation.primaryAction == ModelPrimaryAction.ASK_ARK) find.addView(ui.button("Check available models") { if (!busy) fetchModelOptions() }.apply { contentDescription = "Check available models in the publisher catalogue" })
  val rulesetState = RulesetCatalogue.load(filesDir)
  val checking=checkingStatus()
  val rules=ui.card(body,"Answer checking",checking.description)
  rules.addView(ui.label("Checked answers require a checking file that matches the exact edition of an installed knowledge pack. ARK does not currently publish these files, so Ask ARK cannot produce checked answers until you approve one. An installed AI model can still draft unverified responses from library excerpts."))
  rules.addView(ui.button("Add answer-checking file") { if (!busy) rulesetPicker.launch(arrayOf("application/json","text/plain","*/*")) })
  val scope = assistantScope()
  val enabledAccess = listOfNotNull(
   "Offline library".takeIf { scope.includeKnowledgeReferences },
   "Your situation (setup preview)".takeIf { scope.includeSituation },
   "My supplies (setup preview)".takeIf { scope.includeResourceInventory }
  )
  val access = ui.card(body, "Ask ARK can use", if (enabledAccess.isEmpty()) "Nothing selected." else enabledAccess.joinToString(" · "))
  access.addView(ui.button("Change") { chooseAssistantScope() })
  val advanced = ui.card(body, "Advanced", "Manual files, diagnostics and technical details.")
  advanced.addView(ui.button("Review information included") {
   val profile = ReadinessCatalog.profile(readinessPrefs.getString("profile", "general") ?: "general")
   val packet = AssistantContextBuilder.build(profile, archives.map {
    AssistantArchiveCandidate(it.optString("name", "Knowledge pack"), it.optString("packageId").takeIf(String::isNotBlank), it.optString("integrity"))
   }, assistantResourceCandidates(), scope)
   showDetails("Information included", packet.displayText())
  })
  advanced.addView(ui.button("Technical setup details") {
   val modelDetails = installed?.let { "Model format: .litertlm\nSHA-256: " + it.sha256 } ?: "Compatible model file format: .litertlm"
   val ruleDetails = when (rulesetState) {
    is RulesetCatalogueResult.Loaded -> rulesetState.entries.joinToString("\n\n") {
     it.manifest.id + " · version " + it.manifest.version + "\nSHA-256: " + it.manifest.sha256
    }.ifBlank { "No RULESET installed." }
    is RulesetCatalogueResult.Rejected -> rulesetState.reason
   }
   showDetails("Technical setup details", modelDetails + "\n\n" + ruleDetails)
  })
 }

 private fun bottomSheet(title:String, subtitle:String?, build:(LinearLayout, com.google.android.material.bottomsheet.BottomSheetDialog)->Unit): com.google.android.material.bottomsheet.BottomSheetDialog {
  val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
  val container = LinearLayout(this).apply {
   orientation = LinearLayout.VERTICAL
   setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(24))
  }
  container.addView(ui.label(title, ArkUi.TextRole.SECTION).apply {
   ViewCompat.setAccessibilityHeading(this, true)
   setPadding(0, 0, 0, ui.dp(4))
  })
  subtitle?.let { container.addView(ui.label(it, ArkUi.TextRole.SUPPORTING)) }
  build(container, dialog)
  dialog.setContentView(ScrollView(this).apply { addView(container) })
  dialog.show()
  return dialog
 }

 private fun showModelActions(presentation: ModelScreenPresentation) {
  bottomSheet("Model actions", presentation.modelName + " · " + presentation.stateLabel) { container, dialog ->
   presentation.secondaryActions.forEach { action ->
    container.addView(ui.button(ModelScreenPresenter.labelFor(action)) {
     dialog.dismiss(); performModelSecondaryAction(action)
    }.apply { contentDescription = ModelScreenPresenter.contentDescriptionFor(action, presentation.modelName) })
   }
   container.addView(ui.button("Close") { dialog.dismiss() }.apply { contentDescription = "Close model actions" })
  }
 }

 private fun performModelSecondaryAction(action: ModelSecondaryAction) {
  when (action) {
   ModelSecondaryAction.CHANGE_MODEL -> if (!busy) fetchModelOptions()
   ModelSecondaryAction.CHECK_INTEGRITY -> if (!busy) checkInstalledModel()
   ModelSecondaryAction.TEST_COMPATIBILITY -> showModelCompatibility()
   ModelSecondaryAction.IMPORT_MODEL -> if (!busy) modelPicker.launch(arrayOf("application/octet-stream", "*/*"))
   ModelSecondaryAction.REMOVE_MODEL -> confirmRemoveInstalledModel()
   ModelSecondaryAction.MODEL_DETAILS -> showModelIntegrityDetails()
  }
 }

 private fun confirmRemoveInstalledModel() {
  if (busy) return
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Remove offline AI?")
   .setMessage("The downloaded model is deleted from this device. Your knowledge library and supplies are not affected.")
   .setNegativeButton("Cancel",null).setPositiveButton("Remove") { _,_ -> removeInstalledModel() }.show()
 }

 private fun showModelIntegrityDetails() {
  val inspection = ModelStore.inspect(filesDir,verifyDigest=false)
  val device = DeviceProfileCollector.collect(this)
  val presentation = ModelScreenPresenter.present(inspection, modelCheckFailedSha, modelIntegrityVerifiedSha, busy, modelActivity, device.availableStorageBytes)
  bottomSheet("Model integrity", presentation.modelName) { container, dialog ->
   container.addView(ui.label(presentation.integrityLabel))
   presentation.fileBytes?.let { container.addView(ui.label("File size: " + formatBytes(it), ArkUi.TextRole.SUPPORTING)) }
   inspection.model?.let { container.addView(ui.label("SHA-256: " + it.sha256, ArkUi.TextRole.MUTED).apply { setTextIsSelectable(true) }) }
   if (inspection.expectedSha256 != null && inspection.expectedSha256 != inspection.model?.sha256) {
    container.addView(ui.label("Expected SHA-256: " + inspection.expectedSha256, ArkUi.TextRole.MUTED).apply { setTextIsSelectable(true) })
   }
   inspection.reason?.let { container.addView(ui.label(it, ArkUi.TextRole.SUPPORTING)) }
   container.addView(ui.label(presentation.runtimeNote, ArkUi.TextRole.MUTED))
   presentation.operationStatus?.let { container.addView(ui.label(it, ArkUi.TextRole.SUPPORTING)) }
   if ((presentation.hasModel || presentation.needsRepair) && !busy) container.addView(ui.button("Check model integrity now") {
    dialog.dismiss(); checkInstalledModel()
   }.apply { contentDescription = ModelScreenPresenter.contentDescriptionFor(ModelSecondaryAction.CHECK_INTEGRITY, presentation.modelName) })
   container.addView(ui.button("Close") { dialog.dismiss() }.apply { contentDescription = "Close model integrity details" })
  }
 }

 private fun showModelImportPreflight(uri: Uri) {
  var name: String? = null
  var size: Long? = null
  runCatching {
   contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use {
    if (it.moveToFirst()) {
     name = it.getString(0)
      if (it.columnCount > 1 && !it.isNull(1)) size = it.getLong(1).takeIf { bytes -> bytes > 0 }
    }
   }
  }
  val preflight = ModelScreenPresenter.importPreflight(name, size, false)
  bottomSheet("Import model file", preflight.filename) { container, dialog ->
   container.addView(ui.label("Reported size: " + (preflight.reportedBytes?.let(::formatBytes) ?: "Unknown")))
   container.addView(ui.label(preflight.formatLabel, ArkUi.TextRole.SUPPORTING))
   container.addView(ui.label(preflight.publisherShaLabel, ArkUi.TextRole.SUPPORTING))
   container.addView(ui.label(preflight.explanation, ArkUi.TextRole.SUPPORTING))
   container.addView(ui.label("Cancelling leaves your current model unchanged.", ArkUi.TextRole.MUTED))
   if (preflight.canImport) container.addView(ui.button("Import model") {
    dialog.dismiss(); if (!busy) importLocalModel(uri)
   }.apply { contentDescription = "Import " + preflight.filename + " as the offline field companion model" })
   container.addView(ui.button("Cancel") { dialog.dismiss() }.apply { contentDescription = "Cancel import and keep the current model unchanged" })
  }
 }

 private fun modelPreferenceLabel(preference:ModelPreference?):String=when(preference) {
  null -> "Not chosen"
  ModelPreference.QUALITY -> "Quality"
  ModelPreference.SPEED -> "Speed"
  ModelPreference.EFFICIENCY -> "Efficiency"
  ModelPreference.STORAGE -> "Storage"
  ModelPreference.CONTEXT -> "Context"
 }

 private fun showModelCompatibility() {
  val device = DeviceProfileCollector.collect(this)
  val plan = if (modelOptions.isEmpty()) null else ModelCatalogPlanner.plan(modelOptions, device, modelPreference())
  val sections = ModelScreenPresenter.compatibilitySections(device, plan, modelOptions.isNotEmpty()) { formatBytes(it) }
  bottomSheet("Works on this device", "Measured on this device now · runtime is tested at installation, not inferred from model size.") { container, dialog ->
   sections.forEach { section ->
    container.addView(ui.label(section.title, ArkUi.TextRole.SECTION).apply { setPadding(0, ui.dp(10), 0, ui.dp(2)) })
    container.addView(ui.label(section.body, ArkUi.TextRole.SUPPORTING).apply { setTextIsSelectable(true) })
   }
   container.addView(ui.button("Set priority") {
    dialog.dismiss(); chooseModelPreference()
   }.apply { contentDescription = "Set priority for ranking compatible models on this device" })
   container.addView(ui.button("Close") { dialog.dismiss() }.apply { contentDescription = "Close compatibility details" })
  }
 }

 private fun fetchModelOptions() {
  busy=true; modelActivity="Checking available models…"; status.text="Checking available offline AI models…"
  if (page == ArkPage.SETUP) render()
  worker.execute {
   val result=runCatching { ModelCatalogClient.resolveAvailable() }
   runOnUiThread { if(!isDestroyed) {
    busy=false; modelActivity=null
    result.onSuccess { resolution ->
     val entries=resolution.entries
     if(entries.isNotEmpty()) {
      modelOptions=entries
      modelOptionsFromCache=false
      ModelCatalogueCache.save(filesDir,entries)
     }
     when {
      entries.isEmpty() && resolution.failures.isNotEmpty() ->
       report("Couldn’t load offline AI models. Tap for details.",resolution.failures.joinToString("\n"))
      entries.isEmpty() -> report("No model downloads are currently listed.")
      else -> {
       if(resolution.failures.isNotEmpty())
        report(entries.size.toString()+" model options loaded; some publisher entries could not be checked. Tap for details.",resolution.failures.joinToString("\n"))
       if(page==ArkPage.SETUP) { render(); chooseModelOption(entries) }
      }
     }
    }.onFailure { report("Couldn’t load offline AI models. Tap for details.", it.message) }
   } }
  }
 }
 private fun chooseModelOption(entries:List<ModelCatalogEntry>) {
  val shown=entries.filter { it.bytes <= 8L*1024*1024*1024 }.take(6)
  if(shown.isEmpty()) { report("No downloadable model fits ARK’s current model limit."); return }
  val plan=ModelCatalogPlanner.plan(shown, DeviceProfileCollector.collect(this), modelPreference())
  val installedInspection=ModelStore.inspect(filesDir,verifyDigest=false)
  val installedSha=installedInspection.expectedSha256
  val damaged=installedInspection.state==InstalledModelState.DAMAGED ||
   (installedInspection.state==InstalledModelState.METADATA_ONLY && installedInspection.model?.sha256==modelCheckFailedSha)
  bottomSheet("Choose a field companion model", plan.explanation) { container, dialog ->
   shown.forEach { entry ->
    val option=plan.options.firstOrNull { it.entry==entry } ?: return@forEach
    val label=listOfNotNull(entry.title, formatBytes(entry.bytes),
     "Installed".takeIf { !damaged && entry.sha256==installedSha },
     "Repair same model".takeIf { damaged && entry.sha256==installedSha },
     "Recommended".takeIf { option.recommended },
     "Not compatible".takeIf { !option.eligible }).joinToString(" · ")
    container.addView(ui.button(label) {
     dialog.dismiss()
     confirmModelDownload(option)
    }.apply { contentDescription = "Choose " + label })
   }
   container.addView(ui.button("Cancel") { dialog.dismiss() }.apply { contentDescription = "Cancel choosing a model" })
  }
 }
 private fun confirmModelDownload(option:ModelCatalogOption) {
  val entry=option.entry
  val current=ModelStore.inspect(filesDir,verifyDigest=false)
  val knownDamaged=current.state==InstalledModelState.DAMAGED ||
   (current.state==InstalledModelState.METADATA_ONLY && current.model?.sha256==modelCheckFailedSha)
  if(!knownDamaged && current.model?.sha256==entry.sha256) {
   report("This offline AI model is already installed. Use Check model integrity to verify its bytes.")
   return
  }
  val available=availableDownloadBytes()
  val enough=option.eligible && modelInstallationSpace(entry.bytes)
  bottomSheet(entry.title, entry.description) { container, dialog ->
   container.addView(ui.label("Download: " + formatBytes(entry.bytes)))
   container.addView(ui.label("Available download storage: " + formatBytes(available), ArkUi.TextRole.SUPPORTING))
   option.notes.forEach { note -> container.addView(ui.label(note, ArkUi.TextRole.MUTED)) }
   option.reason?.let { container.addView(ui.label("Not selectable here: " + it + ".", ArkUi.TextRole.SUPPORTING)) }
   container.addView(ui.label("ARK verifies the exact publisher size and SHA-256 and initializes the local runtime before installing. The model stays on this device and runs offline after installation.", ArkUi.TextRole.SUPPORTING))
   if (!enough) container.addView(ui.label("This model cannot be downloaded or installed on this device right now.", ArkUi.TextRole.SUPPORTING))
   if (enough) {
    container.addView(ui.button("Download") {
     dialog.dismiss(); if (!busy) queueModelDownload(entry)
    }.apply { contentDescription = "Download " + entry.title + ", " + formatBytes(entry.bytes) })
    container.addView(ui.button("Cancel") { dialog.dismiss() }.apply { contentDescription = "Cancel downloading " + entry.title })
   } else {
    container.addView(ui.button("Close") { dialog.dismiss() }.apply { contentDescription = "Close " + entry.title + " details" })
   }
  }
 }
 private fun queueModelDownload(entry:ModelCatalogEntry) {
  if(modelDownloadQueue.tasks().any { it.sha256==entry.sha256 }) {
   report("This model already has a download. Check Active downloads to continue or discard it.")
   return
  }
  busy=true; modelActivity="Checking the publisher download link…"
  if (page == ArkPage.SETUP) render()
  report("Checking the publisher’s download link…")
  worker.execute {
   val source=runCatching { ModelCatalogClient.verifyDownloadSource(entry) }
   runOnUiThread { if(!isDestroyed) {
    busy=false; modelActivity=null
    source.mapCatching {
     check(modelInstallationSpace(entry.bytes)) { "Free up storage for the download and installed copy." }
     modelDownloadQueue.enqueue(entry)
    }.onSuccess {
     if(page==ArkPage.SETUP) render()
     report("Offline AI download queued. Check Active downloads to check progress and install.")
    }.onFailure { report("Couldn’t start the model download. Tap for details.",it.message) }
   } }
  }
 }

 private fun modelInstallationSpace(bytes:Long,alreadyDownloaded:Boolean=false):Boolean {
  val external=getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS) ?: return false
  return runCatching {
   val internalAvailable=android.os.StatFs(filesDir.path).availableBytes
   val externalAvailable=android.os.StatFs(external.path).availableBytes
   val sameDevice=android.system.Os.stat(filesDir.path).st_dev==android.system.Os.stat(external.path).st_dev
   if(alreadyDownloaded) internalAvailable>bytes
   else if(sameDevice) internalAvailable>bytes*2
   else internalAvailable>bytes && externalAvailable>bytes
  }.getOrDefault(false)
 }

 private fun modelDownloadPanel() {
  val tasks=modelDownloadQueue.tasks()
  if(tasks.isEmpty()) return
  ui.sectionHeader(body, "Active downloads", "Publisher model downloads on this device. A completed download is verified against the exact publisher size and SHA-256 before installation.")
  tasks.forEach { task ->
   val card=ui.card(body,task.title)
   val chipRow=LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
   card.addView(chipRow)
   val message=ui.label("", ArkUi.TextRole.SUPPORTING)
   card.addView(message)
   val progressBar=ui.progressBar(card)
   val install=ui.button("Verify and install",primary=true) { installDownloadedModel(task) }.apply {
    contentDescription = "Verify and install " + task.title
   }
   card.addView(install)
   fun refresh() {
    val progress=modelDownloadQueue.progress(task)
    message.text=progress.label
    message.contentDescription=progress.label
    val downloadPresentation=ModelScreenPresenter.download(progress)
    chipRow.removeAllViews()
    chipRow.addView(ui.chip(downloadPresentation.chipLabel, when (downloadPresentation.chipKind) {
     ModelPresentationChipKind.READY -> ArkUi.ChipKind.READY
     ModelPresentationChipKind.WORKING -> ArkUi.ChipKind.WORKING
     ModelPresentationChipKind.BLOCKED -> ArkUi.ChipKind.BLOCKED
     ModelPresentationChipKind.NEUTRAL -> ArkUi.ChipKind.NEUTRAL
    }).apply { contentDescription=downloadPresentation.chipLabel })
    progressBar.contentDescription=progress.label
    progressBar.visibility=if(downloadPresentation.showProgress) View.VISIBLE else View.GONE
    install.visibility=if(downloadPresentation.showInstall) View.VISIBLE else View.GONE
    if(progress.pending) card.postDelayed({
     if(card.isAttachedToWindow && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) refresh()
    },2_000)
   }
   refresh()
   card.addView(ui.button("Discard download") {
    if(!busy) androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Discard this download?")
     .setNegativeButton("Cancel",null).setPositiveButton("Discard") { _,_ -> modelDownloadQueue.remove(task.id); render() }.show()
   }.apply { contentDescription = "Discard download of " + task.title })
  }
  action("Refresh downloads") { render() }
 }
 private fun installDownloadedModel(task:ModelDownloadTask) {
  if(busy) return
  val uri=modelDownloadQueue.completedUri(task) ?: run { report("Downloaded model is no longer available."); return }
  if(!modelInstallationSpace(task.bytes,alreadyDownloaded=true)) { report("Not enough space to install a verified copy of this model."); return }
  busy=true; modelActivity="Verifying downloaded model…"; render()
  status.text="Verifying downloaded AI model…"
  worker.execute {
   val result=runCatching {
    contentResolver.openInputStream(uri)?.use { input ->
     ModelStore.install(filesDir,task.filename,input) { candidate ->
      val integrity=candidate.inputStream().use { PackageIntegrity.verify(it,task.bytes,task.sha256) }
      require(integrity==IntegrityResult.MATCH) { "Downloaded model does not match the catalogue size and SHA-256." }
      LiteRtLmSynthesisRuntime.openWithDeadline(candidate,SynthesisRuntimeLimits().initTimeoutMillis).use { }
     }
    } ?: error("Cannot open downloaded model.")
   }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    result.fold({ installedModel ->
     modelIntegrityVerifiedSha=installedModel.sha256
     modelCheckFailedSha=null
     modelActivity=null
     report("Offline AI is installed and ready.")
     modelDownloadQueue.remove(task.id)
    }, {
      modelActivity="Installation failed · active model state was preserved."
     report("Couldn’t install the downloaded AI model. Tap for details.",it.message)
    })
    render()
   } }
  }
 }
 private fun importLocalModel(uri:Uri) {
  busy=true; modelActivity="Importing model file…"; status.text="Adding offline AI model…"
  if (page == ArkPage.SETUP) render()
  worker.execute {
   val result=runCatching {
    var name="model.litertlm"
    contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
     if(it.moveToFirst()) name=it.getString(0) ?: name
    }
    contentResolver.openInputStream(uri)?.use { ModelStore.install(filesDir,name,it) { candidate -> LiteRtLmSynthesisRuntime.openWithDeadline(candidate,SynthesisRuntimeLimits().initTimeoutMillis).use { } } }
     ?: error("Cannot open selected model.")
   }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    result.fold(
     { installedModel -> modelIntegrityVerifiedSha=installedModel.sha256; modelCheckFailedSha=null; modelActivity=null; report("Offline AI model added.") },
      { modelActivity="Import failed · active model state was preserved."; report("Couldn’t add the offline AI model. Tap for details.", it.message) }
    )
    render()
   } }
  }
 }
 private fun removeInstalledModel() {
  if (busy) return
  busy=true; modelActivity="Removing the offline AI model…"; render()
  worker.execute {
   val result=runCatching { ModelStore.remove(filesDir) }
   runOnUiThread { if (!isDestroyed) {
    busy=false; modelActivity=null; modelCheckFailedSha=null; modelIntegrityVerifiedSha=null
    result.fold(
     { removed -> report(if (removed) "Offline AI removed." else "No offline AI model was installed.") },
     { report("Couldn’t remove the offline AI model. Tap for details.", it.message) }
    )
    render()
   } }
  }
 }
 private fun checkInstalledModel() {
  if (busy) return
  busy=true; modelActivity="Checking the stored model's full SHA-256…"; render()
  worker.execute {
   val inspection=ModelStore.inspect(filesDir,verifyDigest=true)
   runOnUiThread { if(!isDestroyed) {
    busy=false
    modelCheckFailedSha=when(inspection.state) {
     InstalledModelState.DAMAGED -> inspection.expectedSha256
     InstalledModelState.VERIFIED, InstalledModelState.ABSENT -> null
     else -> modelCheckFailedSha
    }
    modelIntegrityVerifiedSha=when(inspection.state) {
     InstalledModelState.VERIFIED -> inspection.model?.sha256 ?: inspection.expectedSha256
     InstalledModelState.ABSENT -> null
     else -> modelIntegrityVerifiedSha
    }
    if (inspection.state == InstalledModelState.DAMAGED && inspection.expectedSha256 == modelIntegrityVerifiedSha) modelIntegrityVerifiedSha = null
    modelActivity=null
    report(when(inspection.state) {
     InstalledModelState.VERIFIED -> "Integrity verified · full SHA-256 matches the stored digest."
     InstalledModelState.DAMAGED -> "Integrity check failed · " + (inspection.reason ?: "stored model needs repair")
     InstalledModelState.ABSENT -> "No offline AI model is installed."
     InstalledModelState.METADATA_ONLY -> "Metadata present; full integrity was not established."
    })
    render()
    if (page == ArkPage.SETUP) showModelIntegrityDetails()
   } }
  }
 }

 private fun stageRulesetImport(uri:Uri) {
  busy=true;status.text="Checking answer-checking file…"
  worker.execute {
   val staged=runCatching {
    val bytes=contentResolver.openInputStream(uri)?.use { input ->
     val output=java.io.ByteArrayOutputStream()
     val buffer=ByteArray(8192)
     while(true) {
      val count=input.read(buffer)
      if(count<0) break
      require(output.size()+count<=4*1024*1024) { "Answer-checking file exceeds 4 MiB." }
      output.write(buffer,0,count)
     }
     output.toByteArray()
    } ?: error("Cannot open answer-checking file.")
    require(bytes.isNotEmpty() && bytes.size<=4*1024*1024) { "RULESET must be between 1 byte and 4 MiB." }
    var name="Imported RULESET"
    contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) name=it.getString(0) ?: name }
    val sha=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    val existing=(RulesetCatalogue.load(filesDir) as? RulesetCatalogueResult.Loaded)?.entries?.singleOrNull()?.manifest
    val stableId=existing?.id ?: ("local.ruleset."+sha.take(16))
    val nextVersion=existing?.let { (it.version.toIntOrNull()?.plus(1) ?: 2).toString() } ?: "1"
    val manifest=PackageManifest(stableId,nextVersion,name,"User-approved local import","https://local.invalid/ruleset","json",bytes.size.toLong(),sha,"user-supplied",false,listOf("und"),emptyList(),emptyList(),payloadType=PackagePayloadType.RULESET)
    val prompt=RulesetApprovalStore.beginConfirmation(manifest,bytes)
    Triple(manifest,bytes,prompt)
   }
   runOnUiThread { if(!isDestroyed) {
    busy=false
    staged.onFailure { report("Couldn’t add answer checking. Tap for details.", it.message) }
    staged.onSuccess { (manifest,bytes,prompt) ->
     androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Approve this answer-checking file?")
      .setMessage(prompt.title+"\nSHA-256: "+prompt.payloadSha256+"\n\nThese rules tell Ask ARK how to assess sources. Approval applies only to this file. Any changes require new approval.")
      .setOnCancelListener { RulesetApprovalStore.resolveDecision(prompt,RulesetConfirmationDecision.Cancel) }
      .setOnDismissListener { RulesetApprovalStore.resolveDecision(prompt,RulesetConfirmationDecision.Cancel) }
      .setNegativeButton("Cancel") { _,_ -> RulesetApprovalStore.resolveDecision(prompt,RulesetConfirmationDecision.Cancel) }
      .setPositiveButton("Approve") { _,_ ->
       if(busy) { RulesetApprovalStore.resolveDecision(prompt,RulesetConfirmationDecision.Cancel); return@setPositiveButton }
       val confirmation=runCatching {
        RulesetApprovalStore.resolveDecision(prompt,RulesetConfirmationDecision.Approve)
       }.getOrElse {
        report("Couldn’t confirm answer checking. Tap for details.",it.message)
        return@setPositiveButton
       } ?: return@setPositiveButton
       busy=true
       worker.execute {
        val result=runCatching {
         val approval=RulesetApprovalStore.approveExact(filesDir,manifest,bytes,confirmation)
         val installed=RulesetInstaller.install(filesDir,manifest,bytes,approval)
         val record=(installed as? RulesetInstallResult.Installed)?.record ?: error((installed as RulesetInstallResult.Rejected).reason)
         when(val recorded=RulesetCatalogue.record(filesDir,record)) {
          is RulesetCatalogueResult.Loaded -> Unit
          is RulesetCatalogueResult.Rejected -> error(recorded.reason)
         }
        }
        runOnUiThread { if(!isDestroyed) { busy=false; result.fold({ report("Answer-checking file approved and added.") }, { report("Couldn’t install answer checking. Tap for details.", it.message) }); render() } }
       }
      }.show()
    }
   } }
  }
 }

 private fun askLocalAssistant(question: String) {
  if (busy) return
  lastDraftResult = null
  lastNoEvidenceState = null
  lastDraftQuestion = question
  if (!assistantScope().includeKnowledgeReferences) {
   showDraftFailureNow("Allow access to the offline library in settings.")
   return
  }
  val modelInspection = ModelStore.inspect(filesDir,verifyDigest=false)
  if (modelInspection.state==InstalledModelState.ABSENT) {
   showDraftFailureNow("Add an offline AI model in settings.")
   return
  }
  if (modelInspection.state==InstalledModelState.DAMAGED) {
   showDraftFailureNow("The installed model is damaged. Repair or replace it in offline setup.")
   return
  }
  if (archives.isEmpty()) {
   showDraftFailureNow("Add offline knowledge before asking a question.")
   return
  }
  if (question.isBlank()) {
   showDraftFailureNow("Enter a question first.")
   return
  }
  val region = currentRegion()
  val interpretation = QueryInterpreter.interpret(question, region)
  busy = true
  pendingDraft = true
  val requestView = draftAnswerView
  updateDraftAnswer()
  status.text = "Drafting with the local model…"
  worker.execute {
   val result = runCatching {
    val retrieval = QuestionRetriever.retrieve(question,archives.mapIndexed { index,archive ->
     QuestionArchive(archive.optString("name","Archive "+(index+1))) { fullQuery,terms ->
      withInstalledArchive(archive) { source,header,packageId ->
       QuestionRetriever.searchArchive(source,header,packageId,source.fingerprint.sha256,fullQuery,terms,3,::titleListingProgress,boundArchive=source,bodyIndexRoot=filesDir)
      }
     }
    })
    // Evidence gate: with no retrieved excerpts the generator lambda is
    // never invoked, so the model is not integrity-checked or opened and
    // no draft is generated; the honest no-evidence state is shown instead.
    DraftEvidenceGate.generateDraft(question,retrieval,interpretation) {
     val verifiedModel = ModelStore.active(filesDir)
      ?: error("Installed model failed full integrity verification. Repair or replace it from Offline setup.")
     val prompt = UnverifiedDraftPrompt.render(
      question,
      retrieval.excerpts,
      interpretation = interpretation,
      indexStatuses = retrieval.archiveBodyIndexStatuses
     )
     LiteRtLmSynthesisRuntime.openWithDeadline(verifiedModel.file,SynthesisRuntimeLimits().initTimeoutMillis).use { runtime ->
      ManagedRuntimeAdapter(runtime).generate(prompt)
     }
    }
   }
   runOnUiThread { if (!isDestroyed) {
    busy = false
    pendingDraft = false
    status.text = ""
    if (draftAnswerView === requestView) {
     result.fold(
      { outcome -> when (outcome) {
       is DraftGenerationOutcome.Draft -> { lastNoEvidenceState = null; lastDraftResult = Result.success(outcome.draft) }
       is DraftGenerationOutcome.NoEvidence -> { lastNoEvidenceState = outcome.state; lastDraftResult = null }
      } },
      { error -> lastNoEvidenceState = null; lastDraftResult = Result.failure(error) }
     )
     updateDraftAnswer()
    }
   } }
  }
 }

 private fun showDraftFailureNow(message: String) {
  draftAnswerView?.let { answer ->
   answer.removeAllViews()
   ui.card(answer, message)
  }
 }

 private fun askCheckedAnswer(question: String) {
  if (busy) return
  lastAssistantResult = null
  lastQuestion = question
  if (!assistantScope().includeKnowledgeReferences) {
   showAssistantMessage("Allow access to the offline library in settings.")
   return
  }
  if (checkingStatus()!=AnswerCheckingStatus.AVAILABLE) {
   showAssistantMessage("Set up answer checking for this library first.")
   return
  }
  if (question.isBlank()) {
   showAssistantMessage("Enter an article title first.")
   return
  }
  busy = true
  pendingQuestion = true
  val requestView = assistantAnswerView
  updateAssistantAnswer()
  status.text = ""
  worker.execute {
   val result=runCatching {
    val selection=ExactEvidenceSelector.select(question,archives.map { archive ->
     ExactEvidenceArchive(archive.optString("name","Archive")) {
      withInstalledArchive(archive) { source,header,packageId ->
       val found=ZimDirectory.findExact(source,header,question,::titleListingProgress) ?: return@withInstalledArchive null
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
    val packet=BoundedSynthesisBoundary.prepare(query)
    if(packet is SynthesisPacketResult.Refused) error(packet.reason)
    val model=ModelStore.active(filesDir) ?: error("Installed model failed full integrity verification. Repair or replace it from Offline setup.")
    LiteRtLmSynthesisRuntime.openWithDeadline(model.file,SynthesisRuntimeLimits().initTimeoutMillis).use { runtime ->
     SynthesisOrchestrator.run(query,ManagedRuntimeAdapter(runtime))
    }
   }
   runOnUiThread { if (!isDestroyed) {
    busy = false
    pendingQuestion = false
    if (assistantAnswerView === requestView) {
     lastAssistantResult = result
     updateAssistantAnswer()
    }
   } }
  }
 }

 private fun showAssistantMessage(message: String) {
  assistantAnswerView?.let { answer ->
   answer.removeAllViews()
   ui.card(answer, message)
  }
 }

 private fun updateAssistantAnswer() {
  val answer = assistantAnswerView ?: return
  answer.removeAllViews()
  if (pendingQuestion) {
   ui.card(answer, "Looking through your library…")
   return
  }
  lastAssistantResult?.fold(
   { run -> when (run) {
    is SynthesisRunResult.Completed -> renderSynthesisAnswer(answer, run)
    is SynthesisRunResult.Refused -> showAssistantFailure(answer, run.reasons.joinToString("\n"))
   } },
   { showAssistantFailure(answer, it.message ?: "The local request failed.") }
  )
 }

 private fun showAssistantFailure(answer: LinearLayout, details: String) {
  val card = ui.card(answer, "ARK couldn’t answer this", "Check the article title or open settings to review your offline setup.")
  card.addView(ui.button("View details") { showDetails("Answer details", details) })
 }

 private fun renderSynthesisAnswer(answer: LinearLayout, run: SynthesisRunResult.Completed) {
  val card = ui.card(answer, "Answer", lastQuestion)
  SynthesisPresentation.lines(run.output).forEach { line ->
   val block = ui.answerBlock(card, line.displayText)
   line.citationControls.forEach { evidence ->
    val label = if (line.citationControls.size == 1) "View source" else "View source " + evidence.citationId.removePrefix("E")
    block.addView(ui.button(label) { showSynthesisSources(evidence) })
   }
  }
 }

 private fun sourceDetails(source: SourceRef): String =
  "Pack: " + source.packageId + "\nDocument: " + source.documentId + "\nRevision: " + source.revision +
   (source.spanId?.let { "\nExcerpt: " + it } ?: "")

 private fun showSynthesisSources(evidence: SynthesisEvidence) {
  val assessment = when (evidence.support) {
   EvidenceSupport.SUPPORTS -> "Supports the claim"
   EvidenceSupport.CONFLICTS -> "Disagrees with the claim"
   else -> "Relationship unconfirmed"
  }
  showDetails("Source details", assessment + "\n\n" + sourceDetails(evidence.source) + "\n\n" + evidence.text)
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
    if(page==ArkPage.SETUP && modelOptions.isNotEmpty() && !busy) chooseModelOption(modelOptions)
   }.setNegativeButton("Cancel",null).show()
 }
 private fun assistantScope()=AssistantScope(
  assistantPrefs.getBoolean("situation",true),
  assistantPrefs.getBoolean("knowledge",true),
  assistantPrefs.getBoolean("resources",false)
 )
 private fun chooseAssistantScope() {
  val scope=assistantScope()
  val labels=arrayOf("Offline library — used for answers","Your situation — setup preview only","My supplies — setup preview only")
  val checked=booleanArrayOf(scope.includeKnowledgeReferences,scope.includeSituation,scope.includeResourceInventory)
  androidx.appcompat.app.AlertDialog.Builder(this).setTitle("What Ask ARK can use")
   .setMultiChoiceItems(labels,checked) { _,which,isChecked -> checked[which]=isChecked }
   .setNegativeButton("Cancel",null).setPositiveButton("Save") { _,_ ->
    assistantPrefs.edit().putBoolean("knowledge",checked[0]).putBoolean("situation",checked[1]).putBoolean("resources",checked[2]).apply()
    report("Ask ARK access updated: "+listOfNotNull("library".takeIf{checked[0]},"situation".takeIf{checked[1]},"supplies".takeIf{checked[2]}).joinToString().ifBlank{"nothing selected"})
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
  body.addView(ui.label("Keep a list of household supplies. Your list stays on this device.", ArkUi.TextRole.LEAD))
  val search=ui.field("Search supplies", supplyQuery)
  body.addView(search)
  val list=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
  body.addView(list)
  search.addTextChangedListener(object : android.text.TextWatcher {
   override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
   override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) {
    supplyQuery=s?.toString() ?: ""
    drawSupplies(list)
   }
   override fun afterTextChanged(s:android.text.Editable?) {}
  })
  drawSupplies(list)
  action("Browse common supplies", primary = true) { if(!busy) showCommonSupplyPicker() }
  action("Add a supply") { if(!busy) showSupplyForm() }
 }

 private fun supplySummary(item:SupplyItem):String=buildString {
  append(SupplyCatalog.formatQuantity(item.quantity)).append(' ').append(item.unit)
  append(" · ").append(item.category.label)
  if(item.location.isNotBlank()) append(" · ").append(item.location)
  if(item.expiry.isNotBlank()) append(" · Expires ").append(item.expiry)
 }

 private fun drawSupplies(list:LinearLayout) {
  list.removeAllViews()
  val raw=loadSupplies()
  val all=parsedSupplies(raw)
  val entries=all.filter { SupplyCatalog.matchesQuery(it.second,supplyQuery) }
  if(raw.length()==0) ui.card(list,"No supplies yet","Add an item and the amount you have.")
  else if(entries.isEmpty()) ui.card(list,"No matching supplies","Try a different search or clear it to see all supplies.")
  if(all.isNotEmpty()) {
   val coverage=SupplyCatalog.coverage(all.map { it.second },householdSize()).filter { it.itemCount>0 && it.category!=SupplyCategory.OTHER }
   if(coverage.isNotEmpty()) {
    val card=ui.card(list,"Supplies coverage","Planning estimates for a household of "+householdSize()+" "+(if(householdSize()==1) "person" else "people")+".")
    coverage.forEach { entry -> card.addView(ui.label(entry.category.label+" — "+entry.summary)) }
    card.addView(ui.button("Change household size") { if(!busy) chooseHouseholdSize() })
   }
   val expiry=SupplyCatalog.expirySummary(all.map { it.second },java.time.LocalDate.now())
   if(expiry.expired>0 || expiry.expiringSoon>0) {
    val message=buildList {
     if(expiry.expired>0) add(expiry.expired.toString()+" past the recorded expiry date")
     if(expiry.expiringSoon>0) add(expiry.expiringSoon.toString()+" expiring within 30 days")
    }.joinToString(" · ")
    ui.card(list,"Expiry check",message+". Recorded dates only; check the item itself.")
   }
  }
  entries.forEach { (index,item) ->
   val card=ui.card(list,item.name,supplySummary(item))
   card.addView(ui.button("Add 1 to "+item.name) { adjustSupply(index,1.0) })
   card.addView(ui.button("Remove 1 from "+item.name) { adjustSupply(index,-1.0) })
   card.addView(ui.button("Edit "+item.name) { if(!busy) showSupplyForm(item,index) })
   card.addView(ui.button("Remove "+item.name) { removeSupply(index) })
  }
 }

 private fun adjustSupply(index:Int,delta:Double) {
  if(busy) return
  val store=getSharedPreferences("resources",MODE_PRIVATE)
  val items=loadSupplies()
  val current=items.optJSONObject(index)?.let { SupplyCatalog.fromJson(it) } ?: run {
   report("That supply is no longer available."); return
  }
  val adjusted=SupplyCatalog.adjusted(current.quantity,delta) ?: run {
   status.text="Quantity cannot go below zero."; return
  }
  val updated=JSONArray()
  for(i in 0 until items.length()) updated.put(if(i==index) SupplyCatalog.toJson(current.copy(quantity=adjusted)) else items.get(i))
  store.edit().putString("items",updated.toString()).apply(); render()
 }

 private fun removeSupply(index:Int) {
  if(busy) return
  val store=getSharedPreferences("resources",MODE_PRIVATE)
  val items=loadSupplies()
  val updated=JSONArray()
  for(i in 0 until items.length()) if(i!=index) updated.put(items.get(i))
  store.edit().putString("items",updated.toString()).apply(); render()
 }

 private fun showSupplyForm(initial:SupplyItem?=null,index:Int=-1,prefillName:String="",prefillUnit:String="") {
  val fields=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(32,8,32,8) }
  val name=EditText(this).apply { hint="Supply name"; setSingleLine(true); setText(initial?.name ?: prefillName) }
  val quantity=EditText(this).apply {
   hint="Quantity"; inputType=8194
   initial?.let { setText(SupplyCatalog.formatQuantity(it.quantity)) }
  }
  val unit=EditText(this).apply { hint="Unit (L, kg, items)"; setSingleLine(true); setText(initial?.unit ?: prefillUnit) }
  val category=Spinner(this).apply {
   adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,
    listOf("Category: detect from name")+SupplyCategory.entries.map { it.label })
   setSelection(initial?.let { SupplyCategory.entries.indexOf(it.category)+1 } ?: 0)
  }
  val expiry=EditText(this).apply { hint="Expiry (YYYY-MM-DD, optional)"; setSingleLine(true); setText(initial?.expiry ?: "") }
  val location=EditText(this).apply { hint="Location (optional)"; setSingleLine(true); setText(initial?.location ?: "") }
  val error=ui.label("",ArkUi.TextRole.MUTED)
  fields.addView(name);fields.addView(quantity);fields.addView(unit);fields.addView(error)
  fields.addView(category);fields.addView(expiry);fields.addView(location)
  val dialog=androidx.appcompat.app.AlertDialog.Builder(this)
   .setTitle(if(initial==null) "Add a supply" else "Edit "+initial.name)
   .setView(ScrollView(this).apply { addView(fields) })
   .setNegativeButton("Cancel",null)
   .setPositiveButton("Save",null)
   .create()
  dialog.setOnShowListener {
   dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
    val n=name.text.toString().trim()
    val u=unit.text.toString().trim()
    val q=quantity.text.toString().toDoubleOrNull()
    val normalizedExpiry=SupplyCatalog.normalizeExpiry(expiry.text.toString())
    val loc=location.text.toString().trim()
    val store=getSharedPreferences("resources",MODE_PRIVATE)
    val items=loadSupplies()
    if(n.isBlank() || u.isBlank() || n.length>100 || u.length>30 || q==null || !q.isFinite() || q<0 ||
       q>1_000_000_000 || normalizedExpiry==null || loc.length>80 || (initial==null && items.length()>=500)) {
     error.text="Check the supply name, amount, unit, date (YYYY-MM-DD) and location. The list holds up to 500 items."
     return@setOnClickListener
    }
    val chosen=if(category.selectedItemPosition<=0) (initial?.category ?: SupplyCatalog.inferCategory(n,u))
     else SupplyCategory.entries[category.selectedItemPosition-1]
    val item=SupplyItem(n,q,u,chosen,normalizedExpiry,loc)
    val updated=JSONArray()
    if(initial!=null && index in 0 until items.length()) {
     for(i in 0 until items.length()) updated.put(if(i==index) SupplyCatalog.toJson(item) else items.get(i))
    } else {
     for(i in 0 until items.length()) updated.put(items.get(i))
     updated.put(SupplyCatalog.toJson(item))
    }
    store.edit().putString("items",updated.toString()).apply()
    dialog.dismiss(); render()
   }
  }
  dialog.show()
 }

 private fun showCommonSupplyPicker() {
  val container=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(32,8,32,8) }
  val search=EditText(this).apply { hint="Search common supplies"; setSingleLine(true) }
  val results=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
  container.addView(search)
  container.addView(ScrollView(this).apply {
   layoutParams=LinearLayout.LayoutParams(-1, ui.dp(320))
   addView(results, android.view.ViewGroup.LayoutParams(-1,-2))
  })
  lateinit var dialog:androidx.appcompat.app.AlertDialog
  fun draw() {
   results.removeAllViews()
   val matches=SupplyCatalog.searchCommon(search.text.toString())
   if(matches.isEmpty()) results.addView(ui.label("No matching common supplies. Use Add a supply for a custom item.",ArkUi.TextRole.MUTED))
   matches.forEach { supply ->
    results.addView(ui.button(supply.name+" · "+supply.unit+" · "+supply.category.label) {
     dialog.dismiss()
     showSupplyForm(prefillName=supply.name,prefillUnit=supply.unit)
    })
   }
  }
  search.addTextChangedListener(object : android.text.TextWatcher {
   override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
   override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { draw() }
   override fun afterTextChanged(s:android.text.Editable?) {}
  })
  draw()
  dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Common supplies").setView(container)
   .setNegativeButton("Close",null).create()
  dialog.show()
 }

 private fun resourceCalculator() {
  line("Estimate how long your supplies will last at the usage rate you enter.")
  val recordedWater=parsedSupplies(loadSupplies()).mapNotNull { SupplyCatalog.litersOf(it.second) }.sum()
  val stock=EditText(this).apply { hint="Available quantity (litres, kg, or units)"; inputType=8194 }
  if(recordedWater>0) {
   line("Your recorded water is "+SupplyCatalog.formatQuantity(recordedWater)+" L.")
   action("Use recorded water") { stock.setText(SupplyCatalog.formatQuantity(recordedWater)) }
  }
  val people=EditText(this).apply { hint="Number of people (household: "+householdSize()+")"; inputType=2 }
  val rate=EditText(this).apply { hint="Quantity used per person per day"; inputType=8194 }
  body.addView(stock); body.addView(people); body.addView(rate)
  val result=ui.label(""); body.addView(result)
  action("Calculate duration", primary = true) {
   val days=ResourceMath.days(stock.text.toString().toDoubleOrNull(),people.text.toString().toIntOrNull(),rate.text.toString().toDoubleOrNull())
   result.text=if(days==null) "Enter valid positive quantities and a whole number of people." else "Estimated duration: "+java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits=2 }.format(days)+" days at the entered usage rate. This does not establish a safe ration."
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
  require(bytes>0 && KnowledgeIdentity.validRevision(hash) && packageId.isNotBlank()) { BoundZimArchive.REVALIDATION_REQUIRED }
  val uri=Uri.parse(archive.optString("uri"))
  val local=archive.optString("localPath").takeIf { it.isNotBlank() }?.let { File(it) }
   ?.takeIf { archive.optBoolean("managed",false) && it.isFile }
  val openUri=if(local!=null) Uri.fromFile(local) else uri
  val fingerprint=ArchiveFingerprint(bytes,hash)
   return SafRandomAccessSource(contentResolver,openUri).use { source ->
    val activeBodyIndexToken = bodyTermIndexToken
    withVerifiedArchive(filesDir,source,fingerprint,{ position,total ->
     archiveScanProgress(position,total,activeBodyIndexToken)
    }) { bound ->
     read(bound,bound.header,packageId)
    }
   }
  }

  private var lastArchiveProgressAt=0L
  private fun archiveScanProgress(
   position:Long,
   total:Long,
   activeBodyIndexToken:java.util.concurrent.atomic.AtomicBoolean?=null
  ):Boolean {
   if (activeBodyIndexToken?.get()==true || bodyTermIndexToken?.get()==true) return false
   val now=android.os.SystemClock.elapsedRealtime()
   if(position>0 && now-lastArchiveProgressAt<500) return !Thread.currentThread().isInterrupted
   lastArchiveProgressAt=now
   runOnUiThread {
    if(!isDestroyed && activeBodyIndexToken?.get()!=true) status.text="Verifying knowledge content: "+formatBytes(position)+
     (if(total>0) " of "+formatBytes(total) else "")+"…"
   }
  return !Thread.currentThread().isInterrupted
 }
 private var lastListingProgressAt=0L
 private fun titleListingProgress(read:Long,total:Long) {
  val now=android.os.SystemClock.elapsedRealtime()
  if(now-lastListingProgressAt<500) return
  lastListingProgressAt=now
  runOnUiThread {
   if(!isDestroyed) status.text="Reading title index: "+formatBytes(read)+" decompressed…"
  }
 }
 private fun buildBodyTermIndex(archive: JSONObject) {
  if (busy) return
  busy = true
  val token = java.util.concurrent.atomic.AtomicBoolean(false)
  bodyTermIndexToken = token
  status.text = "Building body-term index\u2026"
  val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
   .setTitle(BodyTermIndexBuildPresenter.ACTION_LABEL)
   .setMessage(BodyTermIndexBuildPresenter.DISCLOSURE + "\n\nStarting\u2026")
   .setCancelable(false).setNegativeButton("Cancel", null).create()
  dialog.show()
  dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).setOnClickListener { button ->
   token.set(true)
   status.text = "Cancellation requested\u2026"
   dialog.setMessage("Cancellation requested. Any previous complete index will be kept.")
   button.isEnabled = false
  }
  worker.execute {
   var lastProgressAt = 0L
   val result = runCatching {
    withInstalledArchive(archive) { bound, _, packageId ->
     ZimBodyTermIndexStore.buildAndPublish(
      filesDir, bound, packageId,
      isCancelled = { token.get() || Thread.currentThread().isInterrupted },
      onProgress = { progress ->
       val now = android.os.SystemClock.elapsedRealtime()
       if (now - lastProgressAt >= 500) {
        lastProgressAt = now
        val text = BodyTermIndexBuildPresenter.progressText(progress) { formatBytes(it) }
        runOnUiThread {
         if (!isDestroyed && !token.get() && dialog.isShowing) {
          status.text = text
          dialog.setMessage(text)
         }
        }
       }
      }
     )
    }
   }
   runOnUiThread {
    if (!isDestroyed) {
     dialog.dismiss()
     if (bodyTermIndexToken === token) bodyTermIndexToken = null
     busy = false
     val unavailable = result.getOrNull() as? ZimBodyIndexBuildResult.Unavailable
     val published = result.getOrNull() as? ZimBodyIndexBuildResult.Published
     val outcome = BodyTermIndexBuildPresenter.outcome(result, token.get())
     val details = when {
      published != null ->
       "Scanned " + published.scanSummary.entriesScanned + " entries and " +
        published.scanSummary.contentBlobsVisited + " articles (" +
        formatBytes(published.scanSummary.decompressedBytesCharged) + " decompressed, " +
        formatBytes(published.scanSummary.compressedBytesCharged) + " compressed charged). Stored " +
        published.index.termCount + " terms and " + published.index.postingCount + " postings (" +
        formatBytes(published.index.serializedBytes) +
        ") as a derived term-to-path cache in app-private storage. No body text is stored. " +
        "Building an index for another pack replaces this cache. The pack file is unchanged."
       unavailable != null ->
        "Reason: " + unavailable.reason +
         (unavailable.detail?.let { " (" + it + ")" } ?: "") +
         ". The index was not published; any previous complete index was kept. This outcome does not confirm the pack's current accessibility."
       else ->
        (result.exceptionOrNull()?.message ?: "The bound pack could not be opened.") +
         " No index was confirmed published. This outcome does not confirm the pack's current accessibility; use Check access to verify it."
     }
     report(BodyTermIndexBuildPresenter.statusText(outcome, unavailable?.reason), details)
    }
   }
  }
 }
 private fun checkAccess(archive:JSONObject) {
  busy=true; status.text="Checking pack access…"
  worker.execute {
   val result=runCatching {
    withInstalledArchive(archive) { _,header,_ ->
     "Archive binding and structure verified. "+header.entries+" entries and "+header.clusters+" data groups found. Article decoding depends on the entry compression and current safety bounds."
    }
   }
   runOnUiThread { if (!isDestroyed) {
    busy = false
    status.text = if (result.isSuccess) "Pack access confirmed." else "ARK couldn’t read this pack."
    showDetails("Pack access details", result.getOrElse { it.message ?: "The file could not be opened." })
   } }
  }
 }
 private fun previewEntries(archive:JSONObject) {
  busy=true; status.text="Reading pack entries…"
  worker.execute {
   val result=runCatching {
    withInstalledArchive(archive) { source,header,_ ->
     ZimDirectory.preview(source,header,12).joinToString("\n") { entry ->
      val name=entry.title.ifBlank { entry.path }.take(96)
      entry.kind.label+": "+name
     }
    }
   }
   runOnUiThread { if (!isDestroyed) {
    busy = false
    status.text = ""
    showDetails("Pack entries", result.fold({ it.ifBlank { "No entries found." } }, { "Couldn’t list entries.\n" + (it.message ?: "") }))
   } }
  }
 }
 private fun readFirstEntry(archive:JSONObject,originalOnly:Boolean=false) {
  busy=true; status.text="Opening a preview…"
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
   runOnUiThread { if (!isDestroyed) {
    busy = false
    status.text = ""
    showDetails("Article preview", result.getOrElse { "Couldn’t open the article.\n" + (it.message ?: "") })
   } }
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
  integrity:String="unverified",publisherFingerprint:ArchiveFingerprint?=null,downloadTitle:String?=null,
  localPath:String?=null,downloadId:Long?=null
 ) {
  busy=true; cancelVerification=false; status.text="Checking knowledge pack…"
  val scanActive=java.util.concurrent.atomic.AtomicBoolean(true)
  val dialog=androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Checking knowledge pack")
   .setMessage("Scanning the file. Large packs can take a few minutes.")
   .setCancelable(false).setNegativeButton("Cancel",null).create()
  dialog.show()
  dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).setOnClickListener { button ->
   if(scanActive.get()) {
    cancelVerification=true
    status.text="Cancellation requested…"
    dialog.setMessage("Cancellation requested. The file will not be added.")
   } else {
    dialog.setMessage("Archive scan complete. Finishing Library registration…")
   }
   button.isEnabled=false
  }
  worker.execute {
   val result=try {
    runCatching {
     require(integrity!="publisher-verified" || publisherFingerprint!=null) { BoundZimArchive.REVALIDATION_REQUIRED }
     val knownTotal=publisherFingerprint?.bytes ?: downloadedBytes(uri) ?: runCatching {
      contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.SIZE),null,null,null)?.use { if(it.moveToFirst() && !it.isNull(0)) it.getLong(0).takeIf { size -> size>0 } else null }
     }.getOrNull()
     var lastProgressAt=0L
     val (header,fingerprint,chunkHashes)=SafRandomAccessSource(contentResolver,uri).use { source ->
      val bound=try {
       BoundZimArchive.open(source,publisherFingerprint,null) { position,total ->
        if(cancelVerification || Thread.currentThread().isInterrupted) false
        else {
         val now=android.os.SystemClock.elapsedRealtime()
         if(position>0 && now-lastProgressAt<500) true
         else {
          lastProgressAt=now
          val known=total.takeIf { it>0 } ?: knownTotal
          val text=if(known!=null && known>0) "Checking knowledge pack: "+formatBytes(position)+" of "+formatBytes(known)+" scanned…"
           else "Checking knowledge pack: "+formatBytes(position)+" scanned…"
          runOnUiThread {
           if(!isDestroyed && !cancelVerification && dialog.isShowing) {
            status.text=text
            dialog.setMessage(text)
           }
          }
          true
         }
        }
       }
      } finally {
       scanActive.set(false)
      }
      if(cancelVerification || Thread.currentThread().isInterrupted) throw java.io.IOException("Archive validation cancelled.")
      runOnUiThread {
       if(!isDestroyed && dialog.isShowing) {
        dialog.setMessage("Archive scan complete. Finishing Library registration…")
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).isEnabled=false
       }
      }
      Triple(bound.header,bound.fingerprint,bound.chunkHashesSnapshot())
     }
     var displayName=uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "Knowledge pack"
     contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if(it.moveToFirst()) displayName=it.getString(0) ?: displayName }
     val resolvedPackageId=packageId ?: KnowledgeIdentity.importedArchivePackageId(displayName,header.archiveId)
     val archive=JSONObject().put("uri",uri.toString()).put("name",downloadTitle ?: displayName).put("format",header.format).put("entries",header.entries).put("managed",managed).put("packageId",resolvedPackageId).put("archiveId",header.archiveId).put("integrity",integrity)
      .put("contentBytes",fingerprint.bytes).put("contentSha256",fingerprint.sha256)
      .put("localPath",localPath ?: "").put("downloadId",downloadId ?: -1L)
     if(cancelVerification || Thread.currentThread().isInterrupted) throw java.io.IOException("Archive validation cancelled.")
     ArchiveVerificationIndex.store(filesDir,fingerprint,chunkHashes)
     archive
    }
   } finally {
    scanActive.set(false)
   }
   runOnUiThread {
    if(!isDestroyed) {
     dialog.dismiss(); busy=false
     if(cancelVerification) {
      status.text="Checking cancelled. The file was not added to the library."
     } else result.onSuccess { a ->
      try {
       var retained=false
       if(persistRequested) retained=runCatching { contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); true }.getOrDefault(false)
       a.put("retained",retained)
       val sameUri=archives.filter { it.optString("uri")==uri.toString() }
       val sameContent=if(retained || managed) archives.filter {
        it.optString("uri")!=uri.toString() && a.optString("contentSha256").isNotBlank() &&
         it.optString("contentSha256")==a.optString("contentSha256")
       } else emptyList()
       (sameUri+sameContent).forEach { archives.remove(it) }
       sameContent.forEach(::retireArchive)
       archives.add(a); save()
       status.text=if(retained || managed) "Added to library." else "Opened successfully. To keep access after restart, add the file from ARK’s file picker."
       if (page == ArkPage.LIBRARY) render() else navigate(ArkPage.LIBRARY)
      } catch (_:Exception) { status.text="The file was recognized, but ARK could not add it to the library." }
     }.onFailure { report("Couldn’t add this knowledge pack. Tap for details.", it.message) }
    }
   }
  }
 }
 override fun onResume() {
  super.onResume()
  if(!busy && (page==ArkPage.SETUP || page==ArkPage.HOME || page==ArkPage.LIBRARY || page==ArkPage.ACQUIRE)) render()
 }

 override fun onDestroy() { cancelVerification=true; bodyTermIndexToken?.set(true); worker.shutdownNow(); super.onDestroy() }
}

