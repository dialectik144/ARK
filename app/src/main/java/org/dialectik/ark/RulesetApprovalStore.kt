package org.dialectik.ark

import java.io.File
import java.security.MessageDigest
import java.util.Properties
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Exact, immutable user approval for one RULESET package identity. Instances
 * can only come from the approval store after exact integrity verification or
 * from an intact persisted record that re-binds to the manifest.
 */
class RulesetApproval private constructor(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 val policyId:String
) {
 fun matches(manifest:PackageManifest):Boolean =
  packageId==manifest.id && packageVersion==manifest.version && payloadSha256==manifest.sha256.lowercase()

 fun matchesIdentity(id:String,version:String,sha:String):Boolean =
  packageId==id && packageVersion==version && payloadSha256==sha.lowercase()

 companion object {
  private const val USER_POLICY=RulesetApprovalStore.USER_APPROVAL_POLICY

  fun fromVerifiedExact(root:File,manifest:PackageManifest,payloadBytes:ByteArray):RulesetApproval {
   require(manifest.payloadType==PackagePayloadType.RULESET) { "Only a RULESET package can be approved." }
   val verified=when(val result=RulesetIntegrityVerifier.verify(manifest,payloadBytes)) {
    is RulesetIntegrityResult.Verified -> result.payload
    is RulesetIntegrityResult.Rejected -> throw IllegalArgumentException(result.reason)
   }
   require(RulesetRegistry.register(verified) is RulesetRegistrationResult.Registered) {
    "Only a structurally valid RULESET can be approved."
   }
   val approval=RulesetApproval(manifest.id,manifest.version,manifest.sha256.lowercase(),USER_POLICY)
   val dir=File(root,"ruleset-approvals").apply { require(exists() || mkdirs()) }
   val file=File(dir,key(manifest)+".properties")
   val tmp=File(dir,file.name+".tmp")
   val p=Properties().apply {
    setProperty("id",approval.packageId)
    setProperty("version",approval.packageVersion)
    setProperty("sha256",approval.payloadSha256)
    setProperty("policyId",approval.policyId)
   }
   java.io.FileOutputStream(tmp).use { p.store(it,"ARK exact RULESET user approval");it.fd.sync() }
   Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
   return approval
  }

  fun loadPersistedExact(root:File,manifest:PackageManifest):RulesetApproval? {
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
    require(approval.matches(manifest) && approval.policyId==USER_POLICY)
    approval
   }.getOrNull()
  }

  private fun key(manifest:PackageManifest)=sha256((manifest.id+"\u0000"+manifest.version+"\u0000"+manifest.sha256.lowercase()).toByteArray())
  private fun sha256(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 }
}

object RulesetApprovalStore {
 const val USER_APPROVAL_POLICY="ark.user-exact-ruleset-approval.v1"

 fun approveExact(root:File,manifest:PackageManifest,payloadBytes:ByteArray):RulesetApproval =
  RulesetApproval.fromVerifiedExact(root,manifest,payloadBytes)

 fun loadExact(root:File,manifest:PackageManifest):RulesetApproval? =
  RulesetApproval.loadPersistedExact(root,manifest)
}
