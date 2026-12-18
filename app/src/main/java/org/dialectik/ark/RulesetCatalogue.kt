package org.dialectik.ark

import java.io.File
import java.util.Properties

data class InstalledRulesetCatalogueEntry(
 val manifest:PackageManifest,
 val payloadFile:File,
 val trustAssessment:RulesetTrustAssessment
)

sealed interface RulesetCatalogueResult {
 data class Loaded(val entries:List<InstalledRulesetCatalogueEntry>):RulesetCatalogueResult
 data class Rejected(val reason:String):RulesetCatalogueResult
}

/**
 * Persistent catalogue of installed RULESET identity metadata.
 * Capabilities are never serialized. Every returned entry must still pass
 * RulesetInstaller.loadAuthority(), which re-reads and re-verifies exact bytes.
 */
object RulesetCatalogue {
 private const val CATALOGUE="rulesets/catalogue.properties"

 fun record(root:File,record:InstalledRulesetRecord):RulesetCatalogueResult {
  val existing=when(val loaded=load(root)) {
   is RulesetCatalogueResult.Loaded -> loaded.entries.toMutableList()
   is RulesetCatalogueResult.Rejected -> mutableListOf()
  }
  existing.removeAll { it.manifest.id==record.manifest.id && it.manifest.version==record.manifest.version }
  existing += InstalledRulesetCatalogueEntry(record.manifest,record.payloadFile)
  return write(root,existing)
 }

 fun load(root:File):RulesetCatalogueResult {
  val file=File(root,CATALOGUE)
  if(!file.exists()) return RulesetCatalogueResult.Loaded(emptyList())
  return try {
   val p=Properties().also { file.inputStream().use(it::load) }
   val count=p.getProperty("count")?.toIntOrNull() ?: return RulesetCatalogueResult.Rejected("RULESET catalogue count is invalid.")
   val entries=(0 until count).map { i ->
    val prefix="$i."
    val manifest=PackageManifest(
     id=req(p,prefix+"id"),version=req(p,prefix+"version"),title=req(p,prefix+"title"),
     publisher=req(p,prefix+"publisher"),sourceUrl=req(p,prefix+"sourceUrl"),format=req(p,prefix+"format"),
     bytes=req(p,prefix+"bytes").toLong(),sha256=req(p,prefix+"sha256"),license=req(p,prefix+"license"),
     redistributionAllowed=req(p,prefix+"redistributionAllowed").toBooleanStrict(),
     languages=list(p,prefix+"languages"),regions=list(p,prefix+"regions"),tags=list(p,prefix+"tags"),
     dependencies=list(p,prefix+"dependencies"),schemaVersion=req(p,prefix+"schemaVersion").toInt(),
     payloadType=PackagePayloadType.valueOf(req(p,prefix+"payloadType"))
    )
    if(manifest.problems().isNotEmpty() || manifest.payloadType!=PackagePayloadType.RULESET)
     error("Stored RULESET manifest is invalid.")
    val payload=File(root,req(p,prefix+"payloadRelative"))
    val canonicalRoot=root.canonicalFile
    if(!payload.canonicalFile.toPath().startsWith(canonicalRoot.toPath())) error("Stored RULESET path escapes app storage.")
    val trust=RulesetTrustAssessment(req(p,prefix+"trustAccepted").toBooleanStrict(),req(p,prefix+"trustPolicyId"))
    InstalledRulesetCatalogueEntry(manifest,payload,trust)
   }
   RulesetCatalogueResult.Loaded(entries)
  } catch(e:Exception) {
   RulesetCatalogueResult.Rejected(e.message ?: "RULESET catalogue could not be read.")
  }
 }

 fun loadAuthorities(root:File):List<RulesetAuthorityPipelineResult> =
  when(val loaded=load(root)) {
   is RulesetCatalogueResult.Rejected -> listOf(RulesetAuthorityPipelineResult.Rejected(loaded.reason))
   is RulesetCatalogueResult.Loaded -> loaded.entries.map {
    RulesetApprovalStore.loadExact(root,it.manifest)?.let { approval -> RulesetInstaller.loadAuthority(InstalledRulesetRecord(it.manifest,it.payloadFile,approval)) }\n     ?: RulesetAuthorityPipelineResult.Rejected("Exact user approval is missing for installed RULESET.")
   }
  }

 private fun write(root:File,entries:List<InstalledRulesetCatalogueEntry>):RulesetCatalogueResult {
  val file=File(root,CATALOGUE); file.parentFile?.mkdirs()
  val p=Properties(); p["count"]=entries.size.toString()
  entries.forEachIndexed { i,e ->
   val x="$i."; val m=e.manifest
   p[x+"id"]=m.id;p[x+"version"]=m.version;p[x+"title"]=m.title;p[x+"publisher"]=m.publisher
   p[x+"sourceUrl"]=m.sourceUrl;p[x+"format"]=m.format;p[x+"bytes"]=m.bytes.toString();p[x+"sha256"]=m.sha256
   p[x+"license"]=m.license;p[x+"redistributionAllowed"]=m.redistributionAllowed.toString()
   p[x+"languages"]=m.languages.joinToString("\u001f");p[x+"regions"]=m.regions.joinToString("\u001f")
   p[x+"tags"]=m.tags.joinToString("\u001f");p[x+"dependencies"]=m.dependencies.joinToString("\u001f")
   p[x+"schemaVersion"]=m.schemaVersion.toString();p[x+"payloadType"]=m.payloadType.name
   p[x+"payloadRelative"]=e.payloadFile.relativeTo(root).path
   p[x+"trustAccepted"]=e.trustAssessment.accepted.toString();p[x+"trustPolicyId"]=e.trustAssessment.policyId
  }
  return try {
   val tmp=File(file.parentFile,file.name+".tmp")
   tmp.outputStream().use { p.store(it,"ARK installed RULESET catalogue") }
   if(file.exists()&&!file.delete()) error("Existing RULESET catalogue could not be replaced.")
   if(!tmp.renameTo(file)) error("RULESET catalogue could not be committed.")
   RulesetCatalogueResult.Loaded(entries)
  } catch(e:Exception) { RulesetCatalogueResult.Rejected(e.message ?: "RULESET catalogue could not be written.") }
 }

 private fun req(p:Properties,key:String)=p.getProperty(key) ?: error("Missing RULESET catalogue field: $key")
 private fun list(p:Properties,key:String)=req(p,key).let { if(it.isEmpty()) emptyList() else it.split("\u001f") }
}
