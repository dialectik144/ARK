package org.dialectik.ark

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Persists the per-chunk identity produced by a full verified archive scan so a
 * later open can validate chunks lazily instead of rescanning the whole file.
 *
 * The index is keyed by the archive's exact content SHA-256 and records its
 * length and chunk width. It grants no authority by itself: the bound archive
 * still checks every chunk it reads, and a missing, stale, truncated or
 * mismatched index only causes a fresh scan.
 */
internal object ArchiveVerificationIndex {
 private const val MAGIC=0x41524B56
 private const val VERSION=1
 private const val MAX_CHUNKS=2_000_000

 private fun dir(root:File)=File(root,"archive-verification")

 fun load(root:File,fingerprint:ArchiveFingerprint):List<ByteArray>? {
  val file=File(dir(root),fingerprint.sha256+".idx")
  if(!file.isFile || file.length()>maxBytes()) return null
  return runCatching {
   DataInputStream(file.inputStream().buffered()).use { input ->
    require(input.readInt()==MAGIC && input.readInt()==VERSION)
    require(input.readLong()==fingerprint.bytes)
    require(input.readInt()==chunkBytes())
    val count=input.readInt()
    require(count>=0 && count==BoundZimArchive.chunkCount(fingerprint.bytes))
    val hashes=List(count) { ByteArray(32).also { input.readFully(it) } }
    require(input.read()==-1) { "Archive verification index has trailing data." }
    hashes
   }
  }.getOrNull()
 }

 fun store(root:File,fingerprint:ArchiveFingerprint,hashes:List<ByteArray>):Boolean {
  if(hashes.size>MAX_CHUNKS || hashes.size!=BoundZimArchive.chunkCount(fingerprint.bytes) ||
     hashes.any { it.size!=32 }) return false
  return runCatching {
   val directory=dir(root).apply { require(exists() || mkdirs()) }
   val target=File(directory,fingerprint.sha256+".idx")
   val tmp=File(directory,target.name+".tmp")
   java.io.FileOutputStream(tmp).use { output ->
    val data=DataOutputStream(java.io.BufferedOutputStream(output))
    data.writeInt(MAGIC);data.writeInt(VERSION);data.writeLong(fingerprint.bytes)
    data.writeInt(chunkBytes());data.writeInt(hashes.size)
    hashes.forEach { data.write(it) }
    data.flush()
    output.fd.sync()
   }
   Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
   true
  }.getOrDefault(false)
 }

 fun delete(root:File,fingerprint:ArchiveFingerprint):Boolean =
  File(dir(root),fingerprint.sha256+".idx").delete()

 private fun chunkBytes()=1024*1024
 private fun maxBytes()=24L+MAX_CHUNKS*32L
}

/**
 * Opens a bound archive, using persisted per-chunk validation when it is intact
 * and falling back to one full verified scan when the index is missing,
 * corrupt, stale or deleted. A changed file still fails the expected binding.
 */
internal fun <T> withVerifiedArchive(
 root:File,
 source:RandomAccessSource,
 fingerprint:ArchiveFingerprint,
 scanProgress:((Long,Long)->Boolean)?=null,
 read:(BoundZimArchive)->T
):T {
 fun attempt(cached:List<ByteArray>?):BoundZimArchive {
  val bound=BoundZimArchive.open(source,fingerprint,cached,scanProgress)
  if(cached==null) ArchiveVerificationIndex.store(root,bound.fingerprint,bound.chunkHashesSnapshot())
  return bound
 }
 val cached=ArchiveVerificationIndex.load(root,fingerprint)
 if(cached!=null) {
  try {
   return read(attempt(cached))
  } catch(t:IllegalArgumentException) {
   if(t.message!=BoundZimArchive.REVALIDATION_REQUIRED) throw t
   ArchiveVerificationIndex.delete(root,fingerprint)
  }
 }
 return read(attempt(null))
}
