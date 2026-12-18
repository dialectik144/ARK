package org.dialectik.ark

import java.io.File
import java.security.MessageDigest
import java.util.Properties

class RulesetApproval private constructor(
 val packageId:String,val packageVersion:String,val payloadSha256:String,val policyId:String
) {
 companion object {
  private fun create(manifest:PackageManifest):RulesetApproval =
   RulesetApproval(manifest.id,manifest.version,manifest.sha256.lowercase(),USER_APPROVAL_POLICY)
  private fun loadExactCapability(root:File,manifest:PackageManifest):RulesetApproval? {
   val file=File(root,"ruleset-approvals/"+key(manifest)+".properties")
   if(!file.isFile) return null
   return runCatching {
    val p=Properties().also { file.inputStream().use(it::load) }
    val approval=RulesetApproval(
     p.getProperty("id") ?: error("Missing approval id"),
     p.getProperty("version") ?: error("Missing approval version"),
     p.getProperty("sha256") ?: error("Missing approval digest"),
     p.getProperty("policyId") ?: error("Missing approval policy")
    )
    require(approval.matches(manifest) && approval.policyId==USER_APPROVAL_POLICY)
    approval
   }.getOrNull()
  }
  private fun key(manifest:PackageManifest)=sha256((manifest.id+"\u0000"+manifest.version+"\u0000"+manifest.sha256.lowercase()).toByteArray())
  private fun sha256(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
  const val USER_APPROVAL_POLICY="ark.user-exact-ruleset-approval.v1"
 }
 internal fun matches(manifest:PackageManifest)=matchesIdentity(manifest.id,manifest.version,manifest.sha256)
 internal fun matchesIdentity(id:String,version:String,sha:String)=packageId==id && packageVersion==version && payloadSha256==sha.lowercase()
}

/**
 * Explicit approval store, separate from the mutable installation catalogue.
 * Approval is bound to the exact manifest identity and payload digest.
 */
object RulesetApprovalStore {
 fun approveExact(root:File,manifest:PackageManifest,payloadBytes:ByteArray):RulesetApproval {
  require(RulesetIntegrityVerifier.verify(manifest,payloadBytes) is RulesetIntegrityResult.Verified) { "Only an integrity-verified RULESET can be approved." }
  val approval=RulesetApproval.create(manifest)
  val dir=File(root,"ruleset-approvals").apply { require(exists() || mkdirs()) }
  val file=File(dir,MessageDigest.getInstance("SHA-256").digest((manifest.id+"\u0000"+manifest.version+"\u0000"+manifest.sha256.lowercase()).toByteArray()).joinToString(""){"%02x".format(it)}+".properties")
  val tmp=File(dir,file.name+".tmp")
  val p=Properties().apply {
   setProperty("id",approval.packageId);setProperty("version",approval.packageVersion)
   setProperty("sha256",approval.payloadSha256);setProperty("policyId",approval.policyId)
  }
  tmp.outputStream().use { p.store(it,"ARK exact RULESET user approval"); it.fd.sync() }
  java.nio.file.Files.move(tmp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE)
  return approval
 }
 fun loadExact(root:File,manifest:PackageManifest):RulesetApproval?=RulesetApproval.loadExactCapability(root,manifest)
}
