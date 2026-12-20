package org.dialectik.ark

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Properties
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class InstalledSynthesisModel(val file:File,val originalName:String,val bytes:Long,val sha256:String)

object ModelStore {
 private const val MAX_MODEL_BYTES=8L*1024*1024*1024
 private const val DIR="models";private const val ACTIVE="active.properties";private const val GENERATIONS="generations"

 fun install(root:File,originalName:String,input:InputStream,validateCandidate:(File)->Unit):InstalledSynthesisModel {
  require(originalName.endsWith(".litertlm",true)) { "A .litertlm model bundle is required." }
  val dir=File(root,DIR).apply { require(exists() || mkdirs()) { "Model storage could not be created." } }
  val staging=File(dir,"candidate.litertlm")
  val digest=MessageDigest.getInstance("SHA-256");var total=0L
  try {
   java.io.FileOutputStream(staging).use { out ->
    val buffer=ByteArray(1024*1024)
    while(true) { val n=input.read(buffer);if(n<0) break;total+=n;require(total<=MAX_MODEL_BYTES) { "Model exceeds the 8 GiB import limit." };digest.update(buffer,0,n);out.write(buffer,0,n) }
    out.fd.sync()
   }
   require(total>0) { "Model file is empty." }
   val sha=digest.digest().joinToString(""){"%02x".format(it)}
   require(staging.length()==total && digestFile(staging)==sha) { "Persisted model candidate failed integrity verification." }
   validateCandidate(staging)

   val generationDir=File(File(dir,GENERATIONS),sha).apply { require(exists() || mkdirs()) { "Model generation storage could not be created." } }
   val generationModel=File(generationDir,"model.litertlm")
   val generationMeta=File(generationDir,"metadata.properties")
   if(!generationModel.exists()) Files.move(staging.toPath(),generationModel.toPath(),StandardCopyOption.ATOMIC_MOVE)
   require(generationModel.length()==total && digestFile(generationModel)==sha) { "Published model generation failed integrity verification." }

   val metadata=Properties().apply { setProperty("originalName",originalName);setProperty("bytes",total.toString());setProperty("sha256",sha) }
   val metadataTmp=File(generationDir,"metadata.properties.tmp")
   java.io.FileOutputStream(metadataTmp).use { metadata.store(it,"ARK local synthesis model generation");it.fd.sync() }
   Files.move(metadataTmp.toPath(),generationMeta.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)

   val pointerTmp=File(dir,"active.properties.tmp")
   val pointer=Properties().apply { setProperty("generation",sha) }
   java.io.FileOutputStream(pointerTmp).use { pointer.store(it,"ARK active synthesis model generation");it.fd.sync() }
   Files.move(pointerTmp.toPath(),File(dir,ACTIVE).toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)

   val installed=active(root)?.takeIf { it.sha256==sha } ?: error("Committed model generation failed reload verification.")
   pruneGenerations(dir,keep=sha)
   return installed
  } finally { staging.delete() }
 }

 /**
  * Removes the active model and every stored generation. Knowledge packs,
  * supplies and preferences are untouched. Returns true when a model existed.
  */
 fun remove(root:File):Boolean {
  val dir=File(root,DIR)
  val activeFile=File(dir,ACTIVE)
  if(!activeFile.exists()) return false
  require(activeFile.delete()) { "The active model pointer could not be removed." }
  File(dir,GENERATIONS).listFiles()?.forEach { it.deleteRecursively() }
  return true
 }

 private fun pruneGenerations(dir:File,keep:String) {
  File(dir,GENERATIONS).listFiles()?.forEach { generation ->
   if(generation.name!=keep) generation.deleteRecursively()
  }
 }

 /**
  * Lightweight metadata check for screen rendering. It verifies the generation
  * pointer, metadata identity and file length without re-hashing multi-gigabyte
  * weights on the UI thread. Use [active] before inference.
  */
 fun installedMetadata(root:File):InstalledSynthesisModel? = readActive(root,verifyDigest=false)

 fun active(root:File):InstalledSynthesisModel? = readActive(root,verifyDigest=true)

 private fun readActive(root:File,verifyDigest:Boolean):InstalledSynthesisModel? {
  val dir=File(root,DIR);val activeFile=File(dir,ACTIVE)
  if(!activeFile.isFile) return null
  return runCatching {
   val pointer=Properties().also { activeFile.inputStream().use(it::load) }
   val generation=pointer.getProperty("generation") ?: error("Missing active model generation.")
   require(generation.matches(Regex("[a-f0-9]{64}")))
   val generationDir=File(File(dir,GENERATIONS),generation)
   val file=File(generationDir,"model.litertlm");val metaFile=File(generationDir,"metadata.properties")
   require(file.isFile && metaFile.isFile) { "Active model generation is incomplete." }
   val p=Properties().also { metaFile.inputStream().use(it::load) }
   val name=p.getProperty("originalName") ?: error("Missing model name.")
   val bytes=p.getProperty("bytes")?.toLongOrNull() ?: error("Invalid model size.")
   val sha=p.getProperty("sha256") ?: error("Missing model digest.")
   require(sha==generation && name.endsWith(".litertlm",true) && bytes in 1..MAX_MODEL_BYTES)
   require(file.length()==bytes) { "Stored model size mismatch." }
   if(verifyDigest) require(digestFile(file)==sha) { "Stored model digest mismatch." }
   InstalledSynthesisModel(file,name,bytes,sha)
  }.getOrNull()
 }

 private fun digestFile(file:File):String {
  val md=MessageDigest.getInstance("SHA-256")
  file.inputStream().buffered().use { input -> val b=ByteArray(1024*1024);while(true){val n=input.read(b);if(n<0)break;md.update(b,0,n)} }
  return md.digest().joinToString(""){"%02x".format(it)}
 }
}
