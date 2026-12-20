package org.dialectik.ark

import java.io.IOException
import java.security.MessageDigest

internal data class ArchiveFingerprint(val bytes:Long,val sha256:String) {
 init {
  require(bytes>0 && sha256.matches(Regex("[a-f0-9]{64}"))) { "Invalid archive content binding." }
 }
}

/**
 * A mutable document may change even while its descriptor is open. Scan it
 * once to establish its full digest and the expected hash of each chunk, then
 * supply only checked, owned bytes to the ZIM reader.
 *
 * The chunk identity can be persisted after the first verified scan. Reopening
 * with that identity validates each chunk as it is actually read instead of
 * rescanning a multi-gigabyte archive.
 */
internal class BoundZimArchive private constructor(
 private val source:RandomAccessSource,
 val fingerprint:ArchiveFingerprint,
 private val verifiedChunkHashes:List<ByteArray>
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
   MessageDigest.isEqual(sha256().digest(chunk),verifiedChunkHashes[index])) { REVALIDATION_REQUIRED }
  cachedChunk=chunk
  cachedIndex=index
  return chunk
 }

 /** Defensive copy of the chunk identity for persistence after a verified scan. */
 fun chunkHashesSnapshot():List<ByteArray> = verifiedChunkHashes.map { it.copyOf() }

 companion object {
  private const val CHUNK_BYTES=1024*1024
  const val REVALIDATION_REQUIRED="Archive content changed or has no verified binding. Revalidation required."

  /**
   * Opens a bound archive. With [cachedChunkHashes] no content scan is performed:
   * the caller must already hold the exact [expected] identity that produced those
   * hashes, and every byte read is still checked against its chunk hash.
   * [progress] receives (position,total) and returns false to cancel.
   */
  fun open(
   source:RandomAccessSource,
   expected:ArchiveFingerprint?=null,
   cachedChunkHashes:List<ByteArray>?=null,
   progress:((Long,Long)->Boolean)?=null
  ):BoundZimArchive {
   if(cachedChunkHashes!=null) {
    require(expected!=null) { "Cached chunk identity requires a bound archive length and digest." }
    val count=chunkCount(expected.bytes)
    require(count!=null && count==cachedChunkHashes.size &&
     cachedChunkHashes.all { it.size==32 }) { REVALIDATION_REQUIRED }
    return BoundZimArchive(source,expected,cachedChunkHashes.map { it.copyOf() })
   }
   val digest=sha256()
   val chunkDigest=sha256()
   val hashes=mutableListOf<ByteArray>()
   val buffer=ByteArray(CHUNK_BYTES)
   var position=0L
   var chunks=0
   while(true) {
    if(Thread.currentThread().isInterrupted) throw IOException("Archive validation interrupted.")
    if(progress!=null && chunks%16==0 && !progress(position,expected?.bytes ?: -1)) throw IOException("Archive validation cancelled.")
    val count=readChunk(source,position,buffer)
    if(count==0) break
    if(expected!=null) require(count<=expected.bytes-position) { REVALIDATION_REQUIRED }
    digest.update(buffer,0,count)
    chunkDigest.update(buffer,0,count)
    hashes.add(chunkDigest.digest())
    position+=count
    chunks++
    if(count<buffer.size) break
   }
   if(progress!=null && !progress(position,expected?.bytes ?: -1)) throw IOException("Archive validation cancelled.")
   require(position>0) { REVALIDATION_REQUIRED }
   val fingerprint=ArchiveFingerprint(position,digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) })
   require(expected==null || fingerprint==expected) { REVALIDATION_REQUIRED }
   return BoundZimArchive(source,fingerprint,hashes)
  }

  fun chunkCount(bytes:Long):Int? {
   if(bytes<=0) return null
   val count=(bytes+CHUNK_BYTES-1)/CHUNK_BYTES
   return count.takeIf { it<=Int.MAX_VALUE }?.toInt()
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
