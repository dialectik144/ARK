package org.dialectik.ark

import java.io.File
import java.security.MessageDigest
import java.util.Properties
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Explicit, exact-identity user confirmation of a RULESET candidate.
 * Distinct from manifest validation, structural validation, and exact-byte
 * integrity verification: technical validity alone never implies confirmation.
 */
data class RulesetUserConfirmation(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 val confirmed:Boolean,
 val policyId:String=RulesetApprovalStore.USER_APPROVAL_POLICY
) {
 init {
  require(packageId.isNotBlank()) { "Confirmation package ID is required." }
  require(packageVersion.isNotBlank()) { "Confirmation package version is required." }
  require(payloadSha256.matches(Regex("[a-fA-F0-9]{64}"))) { "Confirmation payload SHA-256 is invalid." }
  require(policyId.isNotBlank()) { "Confirmation policy ID is required." }
 }

 val canonicalSha256:String get()=payloadSha256.lowercase()

 fun matches(manifest:PackageManifest):Boolean =
  packageId==manifest.id && packageVersion==manifest.version && canonicalSha256==manifest.sha256.lowercase()

 fun matchesIdentity(id:String,version:String,sha:String):Boolean =
  packageId==id && packageVersion==version && canonicalSha256==sha.lowercase()

 companion object {
  fun confirmExact(
   packageId:String,
   packageVersion:String,
   payloadSha256:String,
   policyId:String=RulesetApprovalStore.USER_APPROVAL_POLICY
  ):RulesetUserConfirmation = RulesetUserConfirmation(
   packageId=packageId,
   packageVersion=packageVersion,
   payloadSha256=payloadSha256.lowercase(),
   confirmed=true,
   policyId=policyId
  )

  fun declineExact(
   packageId:String,
   packageVersion:String,
   payloadSha256:String,
   policyId:String=RulesetApprovalStore.USER_APPROVAL_POLICY
  ):RulesetUserConfirmation = RulesetUserConfirmation(
   packageId=packageId,
   packageVersion=packageVersion,
   payloadSha256=payloadSha256.lowercase(),
   confirmed=false,
   policyId=policyId
  )
 }
}

/**
 * Exact, immutable user approval for one RULESET package identity. Instances
 * can only come from the approval store after manifest validation, exact-byte
 * integrity verification, structural validation, AND explicit user confirmation,
 * or from an intact persisted record that re-binds to the manifest and retains
 * explicit confirmation.
 */
class RulesetApproval private constructor(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 val policyId:String,
 val explicitlyConfirmed:Boolean
) {
 init {
  require(explicitlyConfirmed) { "RULESET approval requires explicit user confirmation." }
 }

 fun matches(manifest:PackageManifest):Boolean =
  packageId==manifest.id && packageVersion==manifest.version && payloadSha256==manifest.sha256.lowercase()

 fun matchesIdentity(id:String,version:String,sha:String):Boolean =
  packageId==id && packageVersion==version && payloadSha256==sha.lowercase()

 companion object {
  private const val USER_POLICY=RulesetApprovalStore.USER_APPROVAL_POLICY

  fun fromVerifiedExact(
   root:File,
   manifest:PackageManifest,
   payloadBytes:ByteArray,
   confirmation:RulesetUserConfirmation?
  ):RulesetApproval {
   require(manifest.problems().isEmpty() && manifest.payloadType==PackagePayloadType.RULESET) {
    "Only a valid RULESET package can be approved."
   }
   val verified=when(val result=RulesetIntegrityVerifier.verify(manifest,payloadBytes)) {
    is RulesetIntegrityResult.Verified -> result.payload
    is RulesetIntegrityResult.Rejected -> throw IllegalArgumentException(result.reason)
   }
   val registered=when(val result=RulesetRegistry.register(verified)) {
    is RulesetRegistrationResult.Registered -> result.ruleset
    is RulesetRegistrationResult.Rejected -> throw IllegalArgumentException("Only a structurally valid RULESET can be approved: "+result.reason)
   }
   require(confirmation!=null && confirmation.confirmed) {
    "Explicit user confirmation is required to approve a RULESET."
   }
   require(confirmation.policyId==USER_POLICY) {
    "RULESET confirmation policy does not match required approval policy."
   }
   require(
    confirmation.matchesIdentity(registered.packageId,registered.packageVersion,registered.payloadSha256) &&
     confirmation.matches(manifest)
   ) {
    "RULESET user confirmation does not match exact verified package identity."
   }
   val approval=RulesetApproval(
    registered.packageId,
    registered.packageVersion,
    registered.payloadSha256,
    USER_POLICY,
    explicitlyConfirmed=true
   )
   val dir=File(root,"ruleset-approvals").apply { require(exists() || mkdirs()) }
   val file=File(dir,key(manifest)+".properties")
   val tmp=File(dir,file.name+".tmp")
   val p=Properties().apply {
    setProperty("id",approval.packageId)
    setProperty("version",approval.packageVersion)
    setProperty("sha256",approval.payloadSha256)
    setProperty("policyId",approval.policyId)
    setProperty("explicitlyConfirmed","true")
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
    val confirmed=p.getProperty("explicitlyConfirmed")?.toBooleanStrictOrNull() == true
    require(confirmed) { "Persisted approval lacks explicit user confirmation." }
    val approval=RulesetApproval(
     p.getProperty("id") ?: error("Missing approval id"),
     p.getProperty("version") ?: error("Missing approval version"),
     p.getProperty("sha256") ?: error("Missing approval digest"),
     p.getProperty("policyId") ?: error("Missing approval policy"),
     explicitlyConfirmed=true
    )
    require(approval.matches(manifest) && approval.policyId==USER_POLICY && approval.explicitlyConfirmed)
    approval
   }.getOrNull()
  }

  private fun key(manifest:PackageManifest)=sha256((manifest.id+"\u0000"+manifest.version+"\u0000"+manifest.sha256.lowercase()).toByteArray())
  private fun sha256(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
 }
}

object RulesetApprovalStore {
 const val USER_APPROVAL_POLICY="ark.user-exact-ruleset-approval.v1"

 fun approveExact(
  root:File,
  manifest:PackageManifest,
  payloadBytes:ByteArray,
  confirmation:RulesetUserConfirmation?
 ):RulesetApproval =
  RulesetApproval.fromVerifiedExact(root,manifest,payloadBytes,confirmation)

 fun loadExact(root:File,manifest:PackageManifest):RulesetApproval? =
  RulesetApproval.loadPersistedExact(root,manifest)
}
