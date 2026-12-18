package org.dialectik.ark

import java.io.File
import java.security.MessageDigest

data class InstalledRulesetRecord(
 val manifest:PackageManifest,
 val payloadFile:File,
 val trustAssessment:RulesetTrustAssessment
)

sealed interface RulesetInstallResult {
 data class Installed(val record:InstalledRulesetRecord):RulesetInstallResult
 data class Rejected(val reason:String):RulesetInstallResult
}

/**
 * App-private persistence boundary for exact RULESET payloads.
 * Installation snapshots bytes only after manifest-bound integrity and strict
 * registration succeed. Authority is never persisted: it is reconstructed
 * from the stored bytes through RulesetAuthorityPipeline on each load.
 */
object RulesetInstaller {
 fun install(
  root:File,
  manifest:PackageManifest,
  payloadBytes:ByteArray,
  trustAssessment:RulesetTrustAssessment
 ):RulesetInstallResult {
  val verified=when(val result=RulesetIntegrityVerifier.verify(manifest,payloadBytes)) {
   is RulesetIntegrityResult.Verified -> result.payload
   is RulesetIntegrityResult.Rejected -> return RulesetInstallResult.Rejected(result.reason)
  }
  when(val parsed=RulesetRegistry.register(verified)) {
   is RulesetRegistrationResult.Rejected -> return RulesetInstallResult.Rejected(parsed.reason)
   is RulesetRegistrationResult.Registered -> Unit
  }
  if(!trustAssessment.accepted)
   return RulesetInstallResult.Rejected("RULESET trust assessment did not accept the package.")

  val dir=File(root,"rulesets")
  if(!dir.exists() && !dir.mkdirs()) return RulesetInstallResult.Rejected("RULESET storage could not be created.")
  val finalFile=File(dir,storageName(manifest))
  val temp=File(dir,finalFile.name+".tmp")
  return try {
   temp.outputStream().use { out ->
    val snapshot=verified.payloadBytes
    out.write(snapshot)
    out.fdSync()
   }
   if(finalFile.exists() && !finalFile.delete()) error("Existing RULESET could not be replaced.")
   if(!temp.renameTo(finalFile)) error("RULESET snapshot could not be committed.")
   RulesetInstallResult.Installed(InstalledRulesetRecord(manifest,finalFile,trustAssessment))
  } catch(e:Exception) {
   temp.delete()
   RulesetInstallResult.Rejected(e.message ?: "RULESET could not be installed.")
  }
 }

 fun loadAuthority(record:InstalledRulesetRecord):RulesetAuthorityPipelineResult {
  val bytes=try { record.payloadFile.readBytes() }
   catch(e:Exception) { return RulesetAuthorityPipelineResult.Rejected(e.message ?: "Installed RULESET could not be read.") }
  return RulesetAuthorityPipeline.authorize(record.manifest,bytes,record.trustAssessment)
 }

 private fun storageName(manifest:PackageManifest):String {
  val identity=(manifest.id+"\u0000"+manifest.version+"\u0000"+manifest.sha256.lowercase()).toByteArray()
  val key=MessageDigest.getInstance("SHA-256").digest(identity).joinToString(""){"%02x".format(it)}
  return key+".ruleset"
 }

 private fun java.io.FileOutputStream.fdSync() { fd.sync() }
}
