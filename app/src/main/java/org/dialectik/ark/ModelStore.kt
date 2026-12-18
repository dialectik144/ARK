package org.dialectik.ark

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Properties

data class InstalledSynthesisModel(val file:File,val originalName:String,val bytes:Long,val sha256:String)

object ModelStore {
 private const val MAX_MODEL_BYTES=8L*1024*1024*1024
 private const val DIR="models"
 private const val MODEL="active.litertlm"
 private const val META="active.properties"

 fun install(root:File,originalName:String,input:InputStream):InstalledSynthesisModel {
  require(originalName.endsWith(".litertlm",ignoreCase=true)) { "A .litertlm model bundle is required." }
  val dir=File(root,DIR).apply { mkdirs() }
  val tmp=File(dir,MODEL+".tmp")
  val target=File(dir,MODEL)
  val digest=MessageDigest.getInstance("SHA-256")
  var total=0L
  try {
   tmp.outputStream().buffered().use { out ->
    val buffer=ByteArray(1024*1024)
    while(true) {
     val n=input.read(buffer)
     if(n<0) break
     total+=n
     require(total<=MAX_MODEL_BYTES) { "Model exceeds the 8 GiB import limit." }
     digest.update(buffer,0,n); out.write(buffer,0,n)
    }
    out.flush()
   }
   require(total>0) { "Model file is empty." }
   val sha=digest.digest().joinToString("") { "%02x".format(it) }
   if(target.exists()&&!target.delete()) error("Existing model could not be replaced.")
   if(!tmp.renameTo(target)) error("Model could not be committed to app storage.")
   val meta=Properties().apply {
    setProperty("originalName",originalName)
    setProperty("bytes",total.toString())
    setProperty("sha256",sha)
   }
   val metaFile=File(dir,META); val metaTmp=File(dir,META+".tmp")
   metaTmp.outputStream().use { meta.store(it,"ARK local synthesis model") }
   if(metaFile.exists()&&!metaFile.delete()) error("Existing model metadata could not be replaced.")
   if(!metaTmp.renameTo(metaFile)) error("Model metadata could not be committed.")
   return InstalledSynthesisModel(target,originalName,total,sha)
  } catch(t:Throwable) {
   tmp.delete()
   throw t
  }
 }

 fun active(root:File):InstalledSynthesisModel? {
  val dir=File(root,DIR); val file=File(dir,MODEL); val metaFile=File(dir,META)
  if(!file.isFile||!metaFile.isFile) return null
  return runCatching {
   val p=Properties().also { metaFile.inputStream().use(it::load) }
   val name=p.getProperty("originalName") ?: error("Missing model name.")
   val bytes=p.getProperty("bytes")?.toLongOrNull() ?: error("Invalid model size.")
   val sha=p.getProperty("sha256") ?: error("Missing model digest.")
   require(name.endsWith(".litertlm",true)&&bytes>0&&file.length()==bytes&&sha.matches(Regex("[a-f0-9]{64}")))
   InstalledSynthesisModel(file,name,bytes,sha)
  }.getOrNull()
 }
}
