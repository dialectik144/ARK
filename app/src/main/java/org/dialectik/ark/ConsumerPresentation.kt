package org.dialectik.ark

internal enum class ArkPage(val label: String, private val parent: ArkPage? = null) {
 HOME("ARK"),
 LIBRARY("Library", HOME),
 SEARCH("Search", HOME),
 ASK("Ask ARK", HOME),
 MORE("More", HOME),
 ACQUIRE("Add offline knowledge", LIBRARY),
 SETUP("Offline AI settings", MORE),
 PREPAREDNESS("Preparedness", MORE),
 SUPPLIES("My supplies", PREPAREDNESS),
 CALCULATOR("Supply duration", PREPAREDNESS),
 SHARE("Sharing", MORE);

 val tab: ArkPage get() = if (this in tabs) this else requireNotNull(parent).tab
 fun backDestination(setupOrigin: ArkPage = MORE): ArkPage? = if (this == SETUP) setupOrigin else parent
 val tabLabel: String get() = if (this == HOME) "Home" else label

 companion object {
  val tabs = listOf(HOME, LIBRARY, SEARCH, ASK, MORE)
 }
}

internal fun knowledgeAvailability(accessRetained: Boolean, hasFileBinding: Boolean, publisherVerified: Boolean): String =
 when {
  !accessRetained -> "File access needs renewal. Add the file again."
  !hasFileBinding -> "This pack needs to be added again before reading."
  publisherVerified -> "File access saved · Publisher verified at import"
  else -> "File access saved · Publisher verification unavailable"
 }

internal fun packCountLabel(count: Int): String =
 when (count) {
  0 -> "No knowledge packs added yet."
  1 -> "1 knowledge pack in your library."
  else -> "$count knowledge packs in your library."
 }
