package org.dialectik.ark

import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Real on-device synthesis backend. It accepts only the already-bounded prompt
 * supplied by ManagedRuntimeAdapter; it has no package, retrieval, or authority handles.
 */
class LiteRtLmSynthesisRuntime private constructor(
 private val engine:Engine
):ManagedSynthesisRuntime, AutoCloseable {
 @Volatile private var closed=false
 override val state:SynthesisRuntimeState
  get()=if(closed) SynthesisRuntimeState.UNAVAILABLE else SynthesisRuntimeState.READY

 override fun generate(
  boundedPrompt:String,
  limits:SynthesisRuntimeLimits,
  cancelled:()->Boolean
 ):String {
  check(!closed) { "LiteRT-LM runtime is closed." }
  if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
  engine.createConversation().use { conversation ->
   if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
   // Synchronous generation deliberately stays behind ARK's worker-thread runtime boundary.
   // ManagedRuntimeAdapter applies the outer deadline and output-size checks.
   return conversation.sendMessage(boundedPrompt).toString()
  }
 }

 override fun close() {
  if(!closed) {
   closed=true
   engine.close()
  }
 }

 companion object {
  fun openWithDeadline(modelFile:File,timeoutMillis:Long):LiteRtLmSynthesisRuntime {
   require(timeoutMillis>0)
   val executor=Executors.newSingleThreadExecutor { r -> Thread(r,"ark-litertlm-init").apply { isDaemon=true } }
   val future=executor.submit<LiteRtLmSynthesisRuntime> {
    val runtime=open(modelFile)
    if(Thread.currentThread().isInterrupted) { runtime.close();throw IllegalStateException("Model initialization exceeded deadline.") }
    runtime
   }
   return try { future.get(timeoutMillis,TimeUnit.MILLISECONDS) }
   catch(_:TimeoutException) { future.cancel(true);throw IllegalStateException("Model initialization exceeded deadline.") }
   finally { executor.shutdownNow() }
  }

  fun open(modelFile:File):LiteRtLmSynthesisRuntime {
   require(modelFile.isFile && modelFile.canRead()) { "Readable .litertlm model file required." }
   require(modelFile.name.endsWith(".litertlm",ignoreCase=true)) { "Model must be a .litertlm bundle." }
   val engine=Engine(EngineConfig(modelPath=modelFile.absolutePath))
   try {
    runBlocking { engine.initialize() }
    return LiteRtLmSynthesisRuntime(engine)
   } catch(t:Throwable) {
    engine.close()
    throw t
   }
  }
 }
}
