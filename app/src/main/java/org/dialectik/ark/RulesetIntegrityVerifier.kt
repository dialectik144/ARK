package org.dialectik.ark

import java.security.MessageDigest

/**
 * Immutable integrity fact for exact RULESET bytes. Construction is private:
 * callers obtain one only by passing manifest-bound verification.
 */
class VerifiedRulesetPayload private constructor(
 val packageId:String,
 val packageVersion:String,
 val payloadSha256:String,
 payloadBytes:ByteArray
) {
 private val verifiedBytes=payloadBytes.copyOf()
 val payloadBytes:ByteArray get()=verifiedBytes.copyOf()

 override fun equals(other:Any?):Boolean =
  other is VerifiedRulesetPayload &&
   packageId==other.packageId &&
   packageVersion==other.packageVersion &&
   payloadSha256==other.payloadSha256 &&
   verifiedBytes.contentEquals(other.verifiedBytes)
 override fun hashCode():Int =
  31*(31*(31*packageId.hashCode()+packageVersion.hashCode())+payloadSha256.hashCode())+verifiedBytes.contentHashCode()

 companion object {
  fun verify(manifest:PackageManifest,payloadBytes:ByteArray):RulesetIntegrityResult {
   if(manifest.problems().isNotEmpty()) return RulesetIntegrityResult.Rejected("RULESET manifest is invalid.")
   if(manifest.payloadType!=PackagePayloadType.RULESET) return RulesetIntegrityResult.Rejected("Payload type is not RULESET.")
   if(payloadBytes.isEmpty()) return RulesetIntegrityResult.Rejected("RULESET payload is empty.")
   if(payloadBytes.size.toLong()!=manifest.bytes) return RulesetIntegrityResult.Rejected("RULESET payload size does not match manifest.")
   val actual=MessageDigest.getInstance("SHA-256").digest(payloadBytes).joinToString("") { "%02x".format(it) }
   val expected=manifest.sha256.lowercase()
   if(!MessageDigest.isEqual(actual.toByteArray(Charsets.US_ASCII),expected.toByteArray(Charsets.US_ASCII))) {
    return RulesetIntegrityResult.Rejected("RULESET payload SHA-256 does not match manifest.")
   }
   return RulesetIntegrityResult.Verified(VerifiedRulesetPayload(manifest.id,manifest.version,actual,payloadBytes))
  }
 }
}

sealed interface RulesetIntegrityResult {
 data class Verified(val payload:VerifiedRulesetPayload):RulesetIntegrityResult
 data class Rejected(val reason:String):RulesetIntegrityResult
}

object RulesetIntegrityVerifier {
 fun verify(manifest:PackageManifest,payloadBytes:ByteArray):RulesetIntegrityResult =
  VerifiedRulesetPayload.verify(manifest,payloadBytes)
}
