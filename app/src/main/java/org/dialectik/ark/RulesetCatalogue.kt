package org.dialectik.ark
import java.io.File
import java.util.Properties
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class InstalledRulesetCatalogueEntry(val manifest:PackageManifest,val payloadFile:File)
sealed interface RulesetCatalogueResult {
 data class Loaded(val entries:List<InstalledRulesetCatalogueEntry>):RulesetCatalogueResult
 data class Rejected(val reason:String):RulesetCatalogueResult
}
object RulesetCatalogue {
 private const val CATALOGUE="rulesets/catalogue.properties";private const val MAX_ENTRIES=256
 fun record(root:File,record:InstalledRulesetRecord):RulesetCatalogueResult {
  val existing=when(val loaded=load(root)) {
   is RulesetCatalogueResult.Loaded -> loaded.entries.toMutableList()
   is RulesetCatalogueResult.Rejected -> return loaded
  }
  existing.removeAll { it.manifest.id==record.manifest.id && it.manifest.version==record.manifest.version }
  existing += InstalledRulesetCatalogueEntry(record.manifest,record.payloadFile)
  return write(root,existing)
 }
 fun load(root:File):RulesetCatalogueResult {
  val file=File(root,CATALOGUE);if(!file.exists()) return RulesetCatalogueResult.Loaded(emptyList())
  if(file.length()>1024*1024) return RulesetCatalogueResult.Rejected("RULESET catalogue exceeds size limit.")
  return try {
   val p=Properties().also { file.inputStream().use(it::load) }
   val count=p.getProperty("count")?.toIntOrNull() ?: error("RULESET catalogue count is invalid.")
   require(count in 0..MAX_ENTRIES) { "RULESET catalogue count exceeds limit." }
   val entries=(0 until count).map { i ->
    val x="$i."
    val m=PackageManifest(req(p,x+"id"),req(p,x+"version"),req(p,x+"title"),req(p,x+"publisher"),req(p,x+"sourceUrl"),req(p,x+"format"),
     req(p,x+"bytes").toLong(),req(p,x+"sha256"),req(p,x+"license"),req(p,x+"redistributionAllowed").toBooleanStrict(),
     list(p,x+"languages"),list(p,x+"regions"),list(p,x+"tags"),list(p,x+"dependencies"),req(p,x+"schemaVersion").toInt(),PackagePayloadType.valueOf(req(p,x+"payloadType")))
    require(m.problems().isEmpty()&&m.payloadType==PackagePayloadType.RULESET) { "Stored RULESET manifest is invalid." }
    val payload=File(root,req(p,x+"payloadRelative"));require(payload.canonicalFile.toPath().startsWith(root.canonicalFile.toPath())) { "Stored RULESET path escapes app storage." }
    InstalledRulesetCatalogueEntry(m,payload)
   }
   RulesetCatalogueResult.Loaded(entries)
  } catch(e:Exception) { RulesetCatalogueResult.Rejected(e.message?:"RULESET catalogue could not be read.") }
 }
 fun loadAuthorities(root:File):List<RulesetAuthorityPipelineResult> = when(val loaded=load(root)) {
  is RulesetCatalogueResult.Rejected -> listOf(RulesetAuthorityPipelineResult.Rejected(loaded.reason))
  is RulesetCatalogueResult.Loaded -> loaded.entries.map { entry ->
   val approval=RulesetApprovalStore.loadExact(root,entry.manifest)
   if(approval==null) RulesetAuthorityPipelineResult.Rejected("Exact user approval is missing for installed RULESET.")
   else RulesetInstaller.loadAuthority(InstalledRulesetRecord(entry.manifest,entry.payloadFile,approval))
  }
 }
 private fun write(root:File,entries:List<InstalledRulesetCatalogueEntry>):RulesetCatalogueResult {
  if(entries.size>MAX_ENTRIES) return RulesetCatalogueResult.Rejected("RULESET catalogue count exceeds limit.")
  val file=File(root,CATALOGUE);file.parentFile?.mkdirs();val p=Properties();p["count"]=entries.size.toString()
  entries.forEachIndexed { i,e -> val x="$i.";val m=e.manifest
   p[x+"id"]=m.id;p[x+"version"]=m.version;p[x+"title"]=m.title;p[x+"publisher"]=m.publisher;p[x+"sourceUrl"]=m.sourceUrl;p[x+"format"]=m.format
   p[x+"bytes"]=m.bytes.toString();p[x+"sha256"]=m.sha256;p[x+"license"]=m.license;p[x+"redistributionAllowed"]=m.redistributionAllowed.toString()
   p[x+"languages"]=m.languages.joinToString("\u001f");p[x+"regions"]=m.regions.joinToString("\u001f");p[x+"tags"]=m.tags.joinToString("\u001f");p[x+"dependencies"]=m.dependencies.joinToString("\u001f")
   p[x+"schemaVersion"]=m.schemaVersion.toString();p[x+"payloadType"]=m.payloadType.name;p[x+"payloadRelative"]=e.payloadFile.relativeTo(root).path
  }
  return try { val tmp=File(file.parentFile,file.name+".tmp");java.io.FileOutputStream(tmp).use { p.store(it,"ARK installed RULESET catalogue");it.fd.sync() }
   Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);RulesetCatalogueResult.Loaded(entries)
  } catch(e:Exception) { RulesetCatalogueResult.Rejected(e.message?:"RULESET catalogue could not be written.") }
 }
 private fun req(p:Properties,key:String)=p.getProperty(key)?:error("Missing RULESET catalogue field: $key")
 private fun list(p:Properties,key:String)=req(p,key).let { if(it.isEmpty()) emptyList() else it.split("\u001f") }
}
