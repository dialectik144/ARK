package org.dialectik.ark

enum class PackagePayloadType { KNOWLEDGE, MODEL, RUNTIME, INDEX, TOOL, LANGUAGE, RULESET }

data class PackageManifest(
 val id:String,val version:String,val title:String,val publisher:String,
 val sourceUrl:String,val format:String,val bytes:Long,val sha256:String,
 val license:String,val redistributionAllowed:Boolean,val languages:List<String>,
 val regions:List<String>,val tags:List<String>,val dependencies:List<String> = emptyList(),
 val schemaVersion:Int = 1,
 val payloadType:PackagePayloadType = PackagePayloadType.KNOWLEDGE
) {
 fun problems():List<String> = buildList {
  if(schemaVersion!=1) add("Unsupported schema")
  if(!id.matches(Regex("[a-z0-9][a-z0-9._-]{0,127}"))) add("Invalid ID")
  if(version.isBlank() || title.isBlank() || publisher.isBlank()) add("Missing identity")
  val uri=runCatching { java.net.URI(sourceUrl) }.getOrNull()
  if(uri?.scheme!="https" || uri.host.isNullOrBlank() || uri.userInfo!=null) add("Invalid HTTPS source")
  val allowedFormats=when(payloadType) {
   PackagePayloadType.KNOWLEDGE -> setOf("zim","pdf","epub","text","json")
   PackagePayloadType.MODEL -> setOf("gguf")
   PackagePayloadType.INDEX -> setOf("sqlite","json")
   PackagePayloadType.LANGUAGE,PackagePayloadType.RULESET -> setOf("json","text")
   PackagePayloadType.RUNTIME,PackagePayloadType.TOOL -> emptySet()
  }
  if(format !in allowedFormats) add("Unsupported format for payload type")
  if(bytes<=0) add("Invalid size")
  if(!sha256.matches(Regex("[a-fA-F0-9]{64}"))) add("Invalid SHA-256")
  if(license.isBlank()) add("Missing licence")
  if(languages.isEmpty() || languages.any { it.isBlank() }) add("Missing language")
  if(id in dependencies || dependencies.distinct().size!=dependencies.size) add("Invalid dependencies")
 }
}
enum class PackageState { DISCOVERED, SELECTED, ACQUIRING, INTERRUPTED, INTEGRITY_CHECKED, TRUST_ASSESSED, REGISTERED, AVAILABLE, QUARANTINED, REMOVED }
object PackageLifecycle {
 fun allows(from:PackageState,to:PackageState):Boolean = when(from) {
  PackageState.DISCOVERED -> to==PackageState.SELECTED
  PackageState.SELECTED -> to in setOf(PackageState.ACQUIRING,PackageState.REMOVED)
  PackageState.ACQUIRING -> to in setOf(PackageState.INTERRUPTED,PackageState.INTEGRITY_CHECKED,PackageState.QUARANTINED)
  PackageState.INTERRUPTED -> to in setOf(PackageState.ACQUIRING,PackageState.REMOVED)
  PackageState.INTEGRITY_CHECKED -> to in setOf(PackageState.TRUST_ASSESSED,PackageState.QUARANTINED)
  PackageState.TRUST_ASSESSED -> to in setOf(PackageState.REGISTERED,PackageState.QUARANTINED)
  PackageState.REGISTERED -> to in setOf(PackageState.AVAILABLE,PackageState.QUARANTINED,PackageState.REMOVED)
  PackageState.AVAILABLE -> to in setOf(PackageState.QUARANTINED,PackageState.REMOVED)
  PackageState.QUARANTINED -> to==PackageState.REMOVED
  PackageState.REMOVED -> false
 }
}
