package org.dialectik.ark
import java.io.File
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class InstalledRulesetRecord(val manifest:PackageManifest,val payloadFile:File,val approval:RulesetApproval)
sealed interface RulesetInstallResult {
 data class Installed(val record:InstalledRulesetRecord):RulesetInstallResult
 data class Rejected(val reason:String):RulesetInstallResult
}
object RulesetInstaller {
 private const val MAX_RULESET_BYTES=4L*1024*1024
 fun install(root:File,manifest:PackageManifest,payloadBytes:ByteArray,approval:RulesetApproval):RulesetInstallResult {
  if(!approval.explicitlyConfirmed || !approval.matches(manifest)) return RulesetInstallResult.Rejected("RULESET approval does not match exact package identity.")
  val verified=when(val result=RulesetIntegrityVerifier.verify(manifest,payloadBytes)) {
   is RulesetIntegrityResult.Verified -> result.payload
   is RulesetIntegrityResult.Rejected -> return RulesetInstallResult.Rejected(result.reason)
  }
  if(verified.payloadBytes.size>MAX_RULESET_BYTES) return RulesetInstallResult.Rejected("RULESET exceeds storage limit.")
  when(val parsed=RulesetRegistry.register(verified)) {
   is RulesetRegistrationResult.Rejected -> return RulesetInstallResult.Rejected(parsed.reason)
   is RulesetRegistrationResult.Registered -> Unit
  }
  val dir=File(root,"rulesets");if(!dir.exists()&&!dir.mkdirs()) return RulesetInstallResult.Rejected("RULESET storage could not be created.")
  val finalFile=File(dir,storageName(manifest));val temp=File(dir,finalFile.name+".tmp")
  return try {
   java.io.FileOutputStream(temp).use { it.write(verified.payloadBytes);it.fd.sync() }
   Files.move(temp.toPath(),finalFile.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
   RulesetInstallResult.Installed(InstalledRulesetRecord(manifest,finalFile,approval))
  } catch(e:Exception) { temp.delete();RulesetInstallResult.Rejected(e.message?:"RULESET could not be installed.") }
 }
 fun loadAuthority(record:InstalledRulesetRecord):RulesetAuthorityPipelineResult {
  if(!record.payloadFile.isFile || record.payloadFile.length() !in 1..MAX_RULESET_BYTES)
   return RulesetAuthorityPipelineResult.Rejected("Installed RULESET size is invalid.")
  val bytes=try { record.payloadFile.inputStream().use { it.readBytes() } } catch(e:Exception) {
   return RulesetAuthorityPipelineResult.Rejected(e.message?:"Installed RULESET could not be read.")
  }
  return RulesetAuthorityPipeline.authorize(record.manifest,bytes,record.approval)
 }
 private fun storageName(manifest:PackageManifest):String {
  val identity=(manifest.id+"\u0000"+manifest.version+"\u0000"+manifest.sha256.lowercase()).toByteArray()
  return MessageDigest.getInstance("SHA-256").digest(identity).joinToString(""){"%02x".format(it)}+".ruleset"
 }
}
