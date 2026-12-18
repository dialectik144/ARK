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
 private const val DIR="models"; private const val MODEL="active.litertlm"; private const val META="active.properties"

 fun install(root:File,originalName:String,input:InputStream,validateCandidate:(File)->Unit = {}):InstalledSynthesisModel {
  require(originalName.endsWith(".litertlm",true)) { "A .litertlm model bundle is required." }
  val dir=File(root,DIR).apply { require(exists() || mkdirs()) { "Model storage could not be created." } }
  val candidate=File(dir,"candidate.litertlm"); val target=File(dir,MODEL)
  val meta=File(dir,META); val metaCandidate=File(dir,META+".candidate")
  val digest=MessageDigest.getInstance("SHA-256"); var total=0L
  try {
   java.io.FileOutputStream(candidate).use { out ->
    val buffer=ByteArray(1024*1024)
    while(true) {
     val n=input.read(buffer); if(n<0) break
     total+=n; require(total<=MAX_MODEL_BYTES) { "Model exceeds the 8 GiB import limit." }
     digest.update(buffer,0,n); out.write(buffer,0,n)
    }
    out.fd.sync()
   }
   require(total>0) { "Model file is empty." }
   val sha=digest.digest().joinToString(""){"%02x".format(it)}
   require(candidate.length()==total && digestFile(candidate)==sha) { "Persisted model candidate failed integrity verification." }
   validateCandidate(candidate)
   val p=Properties().apply { setProperty("originalName",originalName);setProperty("bytes",total.toString());setProperty("sha256",sha) }
   java.io.FileOutputStream(metaCandidate).use { p.store(it,"ARK local synthesis model");it.fd.sync() }

   val oldModel=File(dir,MODEL+".previous"); val oldMeta=File(dir,META+".previous")
   oldModel.delete();oldMeta.delete()
   if(target.exists()) Files.move(target.toPath(),oldModel.toPath(),StandardCopyOption.REPLACE_EXISTING)
   if(meta.exists()) Files.move(meta.toPath(),oldMeta.toPath(),StandardCopyOption.REPLACE_EXISTING)
   try {
    Files.move(candidate.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
    Files.move(metaCandidate.toPath(),meta.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE)
    require(active(root)?.sha256==sha) { "Published model failed integrity verification." }
    oldModel.delete();oldMeta.delete()
   } catch(t:Throwable) {
    target.delete();meta.delete()
    if(oldModel.exists()) Files.move(oldModel.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING)
    if(oldMeta.exists()) Files.move(oldMeta.toPath(),meta.toPath(),StandardCopyOption.REPLACE_EXISTING)
    throw t
   }
   return InstalledSynthesisModel(target,originalName,total,sha)
  } finally { candidate.delete();metaCandidate.delete() }
 }

 fun active(root:File):InstalledSynthesisModel? {
  val dir=File(root,DIR); val file=File(dir,MODEL); val meta=File(dir,META)
  if(!file.isFile||!meta.isFile) return null
  return runCatching {
   val p=Properties().also { meta.inputStream().use(it::load) }
   val name=p.getProperty("originalName") ?: error("Missing model name.")
   val bytes=p.getProperty("bytes")?.toLongOrNull() ?: error("Invalid model size.")
   val sha=p.getProperty("sha256") ?: error("Missing model digest.")
   require(name.endsWith(".litertlm",true)&&bytes in 1..MAX_MODEL_BYTES&&file.length()==bytes&&sha.matches(Regex("[a-f0-9]{64}")))
   require(digestFile(file)==sha) { "Stored model digest mismatch." }
   InstalledSynthesisModel(file,name,bytes,sha)
  }.getOrNull()
 }

 private fun digestFile(file:File):String {
  val md=MessageDigest.getInstance("SHA-256")
  file.inputStream().buffered().use { input -> val b=ByteArray(1024*1024);while(true){val n=input.read(b);if(n<0)break;md.update(b,0,n)} }
  return md.digest().joinToString(""){"%02x".format(it)}
 }
}
