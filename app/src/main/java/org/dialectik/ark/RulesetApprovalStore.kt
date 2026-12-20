package org.dialectik.ark

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

enum class RulesetConfirmationState { PENDING, CONFIRMED, DECLINED, CANCELLED }

/**
 * Single-use confirmation prompt bound to one verified and structurally valid
 * RULESET candidate. Created only by [RulesetApprovalStore.beginConfirmation];
 * creating a prompt never grants approval until the user explicitly confirms it.
 */
class RulesetConfirmationPrompt private constructor(
 private val registered:IntegrityRegisteredRuleset,
 val title:String,
 val policyId:String
) {
 private val stateRef=AtomicReference(RulesetConfirmationState.PENDING)
 private val confirmationMinted=AtomicBoolean(false)

 val packageId:String get()=registered.packageId
 val packageVersion:String get()=registered.packageVersion
 val payloadSha256:String get()=registered.payloadSha256
 val state:RulesetConfirmationState get()=stateRef.get()

 fun confirm():RulesetUserConfirmation {
  check(stateRef.compareAndSet(RulesetConfirmationState.PENDING,RulesetConfirmationState.CONFIRMED)) {
   "RULESET confirmation prompt is no longer pending (state="+stateRef.get()+")."
  }
  return RulesetUserConfirmation.mint(this)
 }

 fun decline():Boolean =
  stateRef.compareAndSet(RulesetConfirmationState.PENDING,RulesetConfirmationState.DECLINED)

 fun cancel():Boolean =
  stateRef.compareAndSet(RulesetConfirmationState.PENDING,RulesetConfirmationState.CANCELLED)

 internal fun claimConfirmationMint():Boolean =
  stateRef.get()==RulesetConfirmationState.CONFIRMED && confirmationMinted.compareAndSet(false,true)

 companion object {
  fun begin(manifest:PackageManifest,payloadBytes:ByteArray):RulesetConfirmationPrompt {
   require(manifest.problems().isEmpty() && manifest.payloadType==PackagePayloadType.RULESET) {
    "Only a valid RULESET package can be presented for confirmation."
   }
   val verified=when(val result=RulesetIntegrityVerifier.verify(manifest,payloadBytes)) {
    is RulesetIntegrityResult.Verified -> result.payload
    is RulesetIntegrityResult.Rejected -> throw IllegalArgumentException(result.reason)
   }
   val registered=when(val result=RulesetRegistry.register(verified)) {
    is RulesetRegistrationResult.Registered -> result.ruleset
    is RulesetRegistrationResult.Rejected -> throw IllegalArgumentException("Only a structurally valid RULESET can be confirmed: "+result.reason)
   }
   return RulesetConfirmationPrompt(registered,manifest.title,RulesetApprovalStore.USER_APPROVAL_POLICY)
  }
 }
}

/**
 * Non-forgeable, single-use user confirmation capability originated only by
 * confirming a [RulesetConfirmationPrompt]. Callers cannot directly construct
 * or copy a confirmation record outside the confirmation lifecycle.
 */
class RulesetUserConfirmation private constructor(
 private val prompt:RulesetConfirmationPrompt
) {
 private val consumed=AtomicBoolean(false)

 val packageId:String get()=prompt.packageId
 val packageVersion:String get()=prompt.packageVersion
 val payloadSha256:String get()=prompt.payloadSha256
 val policyId:String get()=prompt.policyId
 val confirmed:Boolean get()=prompt.state==RulesetConfirmationState.CONFIRMED
 val isConsumed:Boolean get()=consumed.get()

 fun matches(manifest:PackageManifest):Boolean =
  packageId==manifest.id && packageVersion==manifest.version && payloadSha256==manifest.sha256.lowercase()

 fun matchesIdentity(id:String,version:String,sha:String):Boolean =
  packageId==id && packageVersion==version && payloadSha256==sha.lowercase()

 internal fun consumeForApproval(
  manifest:PackageManifest,
  registered:IntegrityRegisteredRuleset,
  requiredPolicy:String
 ) {
  require(confirmed && prompt.state==RulesetConfirmationState.CONFIRMED) {
   "Explicit user confirmation is required to approve a RULESET."
  }
  require(policyId==requiredPolicy) {
   "RULESET confirmation policy does not match required approval policy."
  }
  require(
   matchesIdentity(registered.packageId,registered.packageVersion,registered.payloadSha256) &&
    matches(manifest)
  ) {
   "RULESET user confirmation does not match exact verified package identity."
  }
  require(consumed.compareAndSet(false,true)) {
   "RULESET user confirmation has already been consumed."
  }
 }

 companion object {
  internal fun mint(prompt:RulesetConfirmationPrompt):RulesetUserConfirmation {
   require(prompt.claimConfirmationMint()) {
    "RULESET user confirmation can only be created once from a confirmed prompt."
   }
   return RulesetUserConfirmation(prompt)
  }
 }
}

/**
 * Exact, immutable user approval for one RULESET package identity. Instances
 * can only come from the approval store after manifest validation, exact-byte
 * integrity verification, structural validation, AND a genuine single-use
 * [RulesetUserConfirmation] originated by [RulesetConfirmationPrompt.confirm],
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
   require(confirmation!=null) {
    "Explicit user confirmation is required to approve a RULESET."
   }
   confirmation.consumeForApproval(manifest,registered,USER_POLICY)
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

sealed interface RulesetConfirmationDecision {
 data object Approve : RulesetConfirmationDecision
 data object Decline : RulesetConfirmationDecision
 data object Cancel : RulesetConfirmationDecision
}

sealed interface RulesetConfirmationFlowResult {
 data class Approved(val approval:RulesetApproval):RulesetConfirmationFlowResult
 data class NotApproved(val state:RulesetConfirmationState,val reason:String):RulesetConfirmationFlowResult
}

fun interface RulesetConfirmationInteraction {
 fun present(prompt:RulesetConfirmationPrompt,onDecision:(RulesetConfirmationDecision)->Unit)
}

object RulesetApprovalStore {
 const val USER_APPROVAL_POLICY="ark.user-exact-ruleset-approval.v1"

 fun beginConfirmation(
  manifest:PackageManifest,
  payloadBytes:ByteArray
 ):RulesetConfirmationPrompt =
  RulesetConfirmationPrompt.begin(manifest,payloadBytes)

 /**
  * Applies an explicit user decision to a pending confirmation prompt.
  * Only [RulesetConfirmationDecision.Approve] produces a single-use
  * [RulesetUserConfirmation]; decline, cancel, or missing decision closes
  * the prompt without granting confirmation.
  */
 fun resolveDecision(
  prompt:RulesetConfirmationPrompt,
  decision:RulesetConfirmationDecision?
 ):RulesetUserConfirmation? = when(decision) {
  RulesetConfirmationDecision.Approve -> prompt.confirm()
  RulesetConfirmationDecision.Decline -> { prompt.decline(); null }
  RulesetConfirmationDecision.Cancel,null -> { prompt.cancel(); null }
 }

 /**
  * Production confirmation-to-approval flow binding [beginConfirmation],
  * explicit user [interaction], [resolveDecision], and [approveExact].
  * Presenting the prompt alone never confers approval.
  */
 fun runConfirmationFlow(
  root:File,
  manifest:PackageManifest,
  payloadBytes:ByteArray,
  interaction:RulesetConfirmationInteraction,
  onResult:(RulesetConfirmationFlowResult)->Unit
 ):RulesetConfirmationPrompt {
  val prompt=beginConfirmation(manifest,payloadBytes)
  val completed=AtomicBoolean(false)
  interaction.present(prompt) { decision ->
   if(!completed.compareAndSet(false,true)) {
    onResult(RulesetConfirmationFlowResult.NotApproved(prompt.state,"RULESET confirmation decision was already processed."))
    return@present
   }
   val confirmation=runCatching { resolveDecision(prompt,decision) }.getOrElse {
    onResult(RulesetConfirmationFlowResult.NotApproved(prompt.state,it.message ?: "RULESET confirmation could not be completed."))
    return@present
   }
   if(confirmation==null) {
    onResult(RulesetConfirmationFlowResult.NotApproved(prompt.state,"RULESET was not approved by the user."))
    return@present
   }
   val result=runCatching { approveExact(root,manifest,payloadBytes,confirmation) }.fold(
    { RulesetConfirmationFlowResult.Approved(it) },
    { RulesetConfirmationFlowResult.NotApproved(prompt.state,it.message ?: "RULESET approval failed.") }
   )
   onResult(result)
  }
  return prompt
 }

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
