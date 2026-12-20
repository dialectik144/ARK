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
 private const val LEGACY_MODEL="active.litertlm"

 fun install(root:File,originalName:String,input:InputStream,validateCandidate:(File)->Unit):InstalledSynthesisModel {
  require(originalName.endsWith(".litertlm",true)) { "A .litertlm model bundle is required." }
  val dir=File(root,DIR).apply { require(exists() || mkdirs()) { "Model storage could not be created." } }
  // A unique staging file means two installs can never write the same inode.
  val staging=File(dir,"candidate-"+java.util.UUID.randomUUID()+".litertlm")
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

   val generationDir=File(File(dir,GENERATIONS),sha)
   val generationModel=File(generationDir,"model.litertlm")
   if(generationModel.isFile && (generationModel.length()!=total || digestFile(generationModel)!=sha)) {
    // A corrupt copy of this exact generation must not wedge every reinstall.
    generationDir.deleteRecursively()
   }
   require(generationDir.exists() || generationDir.mkdirs()) { "Model generation storage could not be created." }
   if(!generationModel.exists()) Files.move(staging.toPath(),generationModel.toPath(),StandardCopyOption.ATOMIC_MOVE)
   require(generationModel.length()==total && digestFile(generationModel)==sha) { "Published model generation failed integrity verification." }
   writeMetadata(generationDir,originalName,total,sha)

   val previousPointer=File(dir,ACTIVE).takeIf { it.isFile }?.readBytes()
   writePointer(dir,sha)
   val installed=active(root)?.takeIf { it.sha256==sha } ?: run {
    val restored=restorePointer(dir,previousPointer)
    error("Committed model generation failed reload verification."+
     (if(restored) " The previous model was restored." else " The previous model pointer could not be restored."))
   }
   pruneGenerations(dir,keep=sha)
   return installed
  } finally { staging.delete() }
 }

 /**
  * Removes the active model, every stored generation and any legacy model file.
  * Knowledge packs, supplies and preferences are untouched. Returns true when
  * anything was removed, including orphaned generations without a pointer.
  */
 fun remove(root:File):Boolean {
  val dir=File(root,DIR)
  val pointer=File(dir,ACTIVE)
  var removed=false
  if(pointer.delete()) removed=true
  File(dir,GENERATIONS).listFiles()?.forEach { if(it.deleteRecursively()) removed=true }
  legacyFiles(dir).forEach { if(it.delete()) removed=true }
  check(!pointer.exists()) { "The active model pointer could not be removed." }
  return removed
 }

 private fun legacyFiles(dir:File)=listOf(LEGACY_MODEL,LEGACY_MODEL+".previous",ACTIVE+".previous",ACTIVE+".candidate",ACTIVE+".tmp").map { File(dir,it) }

 private fun pruneGenerations(dir:File,keep:String) {
  File(dir,GENERATIONS).listFiles()?.forEach { generation ->
   if(generation.name!=keep) generation.deleteRecursively()
  }
  legacyFiles(dir).forEach { it.delete() }
 }

 private fun writeMetadata(generationDir:File,name:String,bytes:Long,sha:String) {
  val metadata=Properties().apply { setProperty("originalName",name);setProperty("bytes",bytes.toString());setProperty("sha256",sha) }
  val tmp=File(generationDir,"metadata.properties.tmp")
  java.io.FileOutputStream(tmp).use { metadata.store(it,"ARK local synthesis model generation");it.fd.sync() }
  Files.move(tmp.toPath(),File(generationDir,"metadata.properties").toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
 }

 private fun writePointer(dir:File,sha:String) {
  val tmp=File(dir,ACTIVE+".tmp")
  java.io.FileOutputStream(tmp).use { Properties().apply { setProperty("generation",sha) }.store(it,"ARK active synthesis model generation");it.fd.sync() }
  Files.move(tmp.toPath(),File(dir,ACTIVE).toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
 }

 private fun restorePointer(dir:File,previous:ByteArray?):Boolean = runCatching {
  if(previous==null) {
   File(dir,ACTIVE).delete()
   !File(dir,ACTIVE).exists()
  } else {
   val tmp=File(dir,ACTIVE+".tmp");tmp.writeBytes(previous)
   Files.move(tmp.toPath(),File(dir,ACTIVE).toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
   File(dir,ACTIVE).readBytes().contentEquals(previous)
  }
 }.getOrDefault(false)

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
   val generation=pointer.getProperty("generation") ?: return@runCatching readLegacy(dir,pointer,verifyDigest)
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

 /** Reads the pre-generation layout, migrating it only after the digest is verified. */
 private fun readLegacy(dir:File,metadata:Properties,verifyDigest:Boolean):InstalledSynthesisModel? {
  val file=File(dir,LEGACY_MODEL)
  val name=metadata.getProperty("originalName") ?: return null
  val bytes=metadata.getProperty("bytes")?.toLongOrNull() ?: return null
  val sha=metadata.getProperty("sha256") ?: return null
  if(!name.endsWith(".litertlm",true) || bytes !in 1..MAX_MODEL_BYTES || !sha.matches(Regex("[a-f0-9]{64}"))) return null
  if(!file.isFile) return repairMigrated(dir,name,bytes,sha,verifyDigest)
  if(file.length()!=bytes) return null
  if(!verifyDigest) return InstalledSynthesisModel(file,name,bytes,sha)
  if(digestFile(file)!=sha) return null
  return migrateLegacy(dir,file,name,bytes,sha)
   ?: file.takeIf { it.isFile }?.let { InstalledSynthesisModel(it,name,bytes,sha) }
 }

 /**
  * A previous migration may have moved the bytes before the pointer was
  * committed. Adopt the verified generation instead of stranding the model.
  */
 private fun repairMigrated(dir:File,name:String,bytes:Long,sha:String,verifyDigest:Boolean):InstalledSynthesisModel? {
  val generationDir=File(File(dir,GENERATIONS),sha)
  val target=File(generationDir,"model.litertlm")
  if(!target.isFile || target.length()!=bytes) return null
  if(verifyDigest && digestFile(target)!=sha) return null
  if(verifyDigest) runCatching { writeMetadata(generationDir,name,bytes,sha);writePointer(dir,sha) }
  return InstalledSynthesisModel(target,name,bytes,sha)
 }

 /** Moves an already verified legacy model into the generation layout without losing it. */
 private fun migrateLegacy(dir:File,legacy:File,name:String,bytes:Long,sha:String):InstalledSynthesisModel? = runCatching {
  val generationDir=File(File(dir,GENERATIONS),sha)
  val target=File(generationDir,"model.litertlm")
  if(target.isFile && (target.length()!=bytes || digestFile(target)!=sha)) generationDir.deleteRecursively()
  require(generationDir.exists() || generationDir.mkdirs()) { "Model generation storage could not be created." }
  if(!target.exists()) Files.move(legacy.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE)
  require(target.length()==bytes && digestFile(target)==sha) { "Migrated model failed integrity verification." }
  try {
   writeMetadata(generationDir,name,bytes,sha)
   writePointer(dir,sha)
  } catch(t:Throwable) {
   if(!legacy.exists()) runCatching { Files.move(target.toPath(),legacy.toPath(),StandardCopyOption.REPLACE_EXISTING) }
   throw t
  }
  legacy.delete()
  InstalledSynthesisModel(target,name,bytes,sha)
 }.getOrNull()

 private fun digestFile(file:File):String {
  val md=MessageDigest.getInstance("SHA-256")
  file.inputStream().buffered().use { input -> val b=ByteArray(1024*1024);while(true){val n=input.read(b);if(n<0)break;md.update(b,0,n)} }
  return md.digest().joinToString(""){"%02x".format(it)}
 }
}
