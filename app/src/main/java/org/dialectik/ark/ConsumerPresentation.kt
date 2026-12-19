package org.dialectik.ark

internal enum class ArkPage(val label: String, private val parent: ArkPage? = null) {
 HOME("ARK"),
 LIBRARY("Library", HOME),
 SEARCH("Search", HOME),
 ASK("Ask ARK", HOME),
 MORE("More", HOME),
 ACQUIRE("Add offline knowledge", LIBRARY),
 SETUP("Offline setup", MORE),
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
  !accessRetained -> "Reconnect this download to keep using it."
  !hasFileBinding -> "This download needs to be added again."
  publisherVerified -> "Ready offline · Verified download"
  else -> "Ready offline"
 }

internal fun packCountLabel(count: Int): String =
 when (count) {
  0 -> "No knowledge packs added yet."
  1 -> "1 knowledge pack in your library."
  else -> "$count knowledge packs in your library."
 }
