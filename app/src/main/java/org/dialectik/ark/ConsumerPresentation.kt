package org.dialectik.ark

internal enum class ArkPage(val label: String, private val parent: ArkPage? = null) {
 HOME("ARK"),
 LIBRARY("Library", HOME),
 SEARCH("Search", HOME),
 ASK("Ask ARK", HOME),
 MORE("More", HOME),
 ACQUIRE("Add offline knowledge", LIBRARY),
 KNOWLEDGE_DIRECTORY("Knowledge sources", MORE),
 SETUP("Offline setup", MORE),
  PREPAREDNESS("Preparedness", MORE),
  PROFILE("Your profile", PREPAREDNESS),
  SITUATION("Current situation", PREPAREDNESS),
  EMERGENCY_PLAN("Emergency plan", PREPAREDNESS),
 SUPPLIES("My supplies", PREPAREDNESS),
 CALCULATOR("Supply duration", PREPAREDNESS),
 EMERGENCY("Emergency", HOME);

 val tab: ArkPage get() = if (this in tabs) this else requireNotNull(parent).tab
 fun backDestination(setupOrigin: ArkPage = MORE): ArkPage? = if (this == SETUP) setupOrigin else parent
 val tabLabel: String get() = if (this == HOME) "Home" else label

 companion object {
  val tabs = listOf(HOME, LIBRARY, SEARCH, ASK, MORE)
 }
}

internal enum class PackAccessState { RECONNECT, REBIND, READY }

internal fun packAccessState(accessRetained: Boolean, hasFileBinding: Boolean): PackAccessState =
 when {
  !accessRetained -> PackAccessState.RECONNECT
  !hasFileBinding -> PackAccessState.REBIND
  else -> PackAccessState.READY
 }

internal fun knowledgeAvailability(accessRetained: Boolean, hasFileBinding: Boolean, publisherVerified: Boolean): String =
 when (packAccessState(accessRetained, hasFileBinding)) {
  PackAccessState.RECONNECT -> "Reconnect this download to keep using it."
  PackAccessState.REBIND -> "This download needs to be added again."
  PackAccessState.READY -> if (publisherVerified) "Ready offline · Verified download" else "Ready offline"
 }

internal fun packCountLabel(count: Int): String =
 when (count) {
  0 -> "No knowledge packs added yet."
  1 -> "1 knowledge pack in your library."
  else -> "$count knowledge packs in your library."
 }


internal data class InstalledKnowledgeIdentity(val packageId:String,val revision:String)

internal enum class AnswerCheckingStatus(val description:String) {
 MISSING("No approved answer-checking file is installed."),
 UNAVAILABLE("The installed answer-checking file could not be used. Review or replace it."),
 DIFFERENT_KNOWLEDGE("The approved file does not match a pack in this library."),
 AVAILABLE("Available for specific articles in your library. Other articles can still be searched.")
}

internal fun answerCheckingStatus(
 authorities:List<RulesetAuthorityPipelineResult>,
 knowledge:Set<InstalledKnowledgeIdentity>
):AnswerCheckingStatus {
 if(authorities.isEmpty()) return AnswerCheckingStatus.MISSING
 val authority=(authorities.singleOrNull() as? RulesetAuthorityPipelineResult.Authorized)?.ruleset
  ?: return AnswerCheckingStatus.UNAVAILABLE
 return if(authority.rulesForAssessment().any {
  (it.support==EvidenceSupport.SUPPORTS || it.support==EvidenceSupport.CONFLICTS) &&
  InstalledKnowledgeIdentity(it.source.packageId,it.source.revision) in knowledge
 }) AnswerCheckingStatus.AVAILABLE else AnswerCheckingStatus.DIFFERENT_KNOWLEDGE
}
