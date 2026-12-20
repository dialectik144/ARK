package org.dialectik.ark
import java.io.InputStream
import java.security.MessageDigest

enum class IntegrityResult { MATCH, SIZE_MISMATCH, HASH_MISMATCH, CANCELLED, INVALID_EXPECTATION }

enum class DownloadSizeState { UNKNOWN, MATCHES, MISMATCH }

data class HashCheck(val result:IntegrityResult,val bytes:Long)

/** Hash-only verification for publisher records that do not declare an exact size. */
fun verifyHash(input:InputStream, expectedHash:String, cancelled:()->Boolean={false}):HashCheck {
 if(!expectedHash.matches(Regex("[a-fA-F0-9]{64}"))) return HashCheck(IntegrityResult.INVALID_EXPECTATION,0)
 val digest=MessageDigest.getInstance("SHA-256")
 val buffer=ByteArray(65536)
 var total=0L
 while(true) {
  if(cancelled()) return HashCheck(IntegrityResult.CANCELLED,total)
  val n=input.read(buffer)
  if(n<0) break
  if(n==0) throw java.io.IOException("Stream made no progress")
  total+=n
  digest.update(buffer,0,n)
 }
 val actual=digest.digest().joinToString(""){"%02x".format(it.toInt() and 255)}
 return HashCheck(if(actual.equals(expectedHash,true)) IntegrityResult.MATCH else IntegrityResult.HASH_MISMATCH,total)
}

/** Compares a completed download with exact publisher metadata when both are known. */
fun downloadSizeState(expectedBytes:Long?, actualBytes:Long?):DownloadSizeState = when {
 expectedBytes==null || expectedBytes<=0 || actualBytes==null || actualBytes<0 -> DownloadSizeState.UNKNOWN
 expectedBytes==actualBytes -> DownloadSizeState.MATCHES
 else -> DownloadSizeState.MISMATCH
}
object PackageIntegrity {
 fun verify(input:InputStream, expectedBytes:Long, expectedHash:String, cancelled:()->Boolean={false}):IntegrityResult {
  if(expectedBytes<=0 || !expectedHash.matches(Regex("[a-fA-F0-9]{64}"))) return IntegrityResult.INVALID_EXPECTATION
  val digest=MessageDigest.getInstance("SHA-256")
  val buffer=ByteArray(65536)
  var total=0L
  while(true) {
   if(cancelled()) return IntegrityResult.CANCELLED
   val n=input.read(buffer)
   if(n<0) break
   if(n==0) throw java.io.IOException("Stream made no progress")
   if(n.toLong()>expectedBytes-total) return IntegrityResult.SIZE_MISMATCH
   total+=n
   digest.update(buffer,0,n)
  }
  if(total!=expectedBytes) return IntegrityResult.SIZE_MISMATCH
  val actual=digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
  return if(actual.equals(expectedHash,true)) IntegrityResult.MATCH else IntegrityResult.HASH_MISMATCH
 }
}
