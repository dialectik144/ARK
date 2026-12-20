package org.dialectik.ark
import java.io.InputStream
import java.security.MessageDigest

enum class IntegrityResult { MATCH, SIZE_MISMATCH, HASH_MISMATCH, CANCELLED, INVALID_EXPECTATION }

enum class DownloadSizeState { UNKNOWN, MATCHES, MISMATCH }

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
