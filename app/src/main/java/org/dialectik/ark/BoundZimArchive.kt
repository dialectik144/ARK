package org.dialectik.ark

import java.io.IOException
import java.security.MessageDigest

internal data class ArchiveFingerprint(val bytes:Long,val sha256:String) {
 init {
  require(bytes>0 && sha256.matches(Regex("[0-9a-f]{64}"))) { "Invalid archive content binding." }
 }
}

/**
 * A mutable document may change even while its descriptor is open. Scan it
 * once to establish its full digest and the expected hash of each chunk, then
 * supply only checked, owned bytes to the ZIM reader.
 */
internal class BoundZimArchive private constructor(
 private val source:RandomAccessSource,
 val fingerprint:ArchiveFingerprint,
 private val chunkHashes:List<ByteArray>
):RandomAccessSource {
 private var cachedIndex=-1
 private var cachedChunk=ByteArray(0)

 val header:ZimHeader
  get() {
   val report=ZimArchiveProbe.probe(this,fingerprint.bytes)
   require(report.offsetsInRange) { report.reason }
   return report.header
  }

 override fun read(position:Long,destination:ByteArray):Int {
  require(position>=0)
  if(position>=fingerprint.bytes) return -1
  val length=minOf(destination.size.toLong(),fingerprint.bytes-position).toInt()
  var copied=0
  while(copied<length) {
   val offset=position+copied
   val index=(offset/CHUNK_BYTES).toInt()
   val inChunk=(offset%CHUNK_BYTES).toInt()
   val chunk=checkedChunk(index)
   val count=minOf(length-copied,chunk.size-inChunk)
   chunk.copyInto(destination,copied,inChunk,inChunk+count)
   copied+=count
  }
  return copied
 }

 private fun checkedChunk(index:Int):ByteArray {
  if(index==cachedIndex) return cachedChunk
  val start=index.toLong()*CHUNK_BYTES
  val chunk=ByteArray(minOf(CHUNK_BYTES.toLong(),fingerprint.bytes-start).toInt())
  require(readChunk(source,start,chunk)==chunk.size &&
   MessageDigest.isEqual(sha256().digest(chunk),chunkHashes[index])) { REVALIDATION_REQUIRED }
  cachedChunk=chunk
  cachedIndex=index
  return chunk
 }

 companion object {
  private const val CHUNK_BYTES=1024*1024
  const val REVALIDATION_REQUIRED="Archive content changed or has no verified binding. Revalidation required."

  fun open(source:RandomAccessSource,expected:ArchiveFingerprint?=null):BoundZimArchive {
   val digest=sha256()
   val chunkDigest=sha256()
   val hashes=mutableListOf<ByteArray>()
   val buffer=ByteArray(CHUNK_BYTES)
   var position=0L
   while(true) {
    if(Thread.currentThread().isInterrupted) throw IOException("Archive validation interrupted.")
    val count=readChunk(source,position,buffer)
    if(count==0) break
    if(expected!=null) require(count<=expected.bytes-position) { REVALIDATION_REQUIRED }
    digest.update(buffer,0,count)
    chunkDigest.update(buffer,0,count)
    hashes.add(chunkDigest.digest())
    position+=count
    if(count<buffer.size) break
   }
   require(position>0) { REVALIDATION_REQUIRED }
   val fingerprint=ArchiveFingerprint(position,digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) })
   require(expected==null || fingerprint==expected) { REVALIDATION_REQUIRED }
   return BoundZimArchive(source,fingerprint,hashes)
  }

  private fun sha256()=MessageDigest.getInstance("SHA-256")

  private fun readChunk(source:RandomAccessSource,position:Long,buffer:ByteArray):Int {
   var filled=0
   var target=buffer
   while(filled<buffer.size) {
    val count=source.read(position+filled,target)
    if(count<0) break
    if(count==0 || count>target.size) throw IOException("Archive read made invalid progress.")
    if(filled!=0) target.copyInto(buffer,filled,0,count)
    filled+=count
    val nextSize=minOf(count,buffer.size-filled)
    if(nextSize>0 && nextSize!=target.size) target=ByteArray(nextSize)
   }
   return filled
  }
 }
}
