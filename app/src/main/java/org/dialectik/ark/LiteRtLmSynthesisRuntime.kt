package org.dialectik.ark

import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

class LiteRtLmSynthesisRuntime private constructor(private val engine:Engine):ManagedSynthesisRuntime,AutoCloseable {
 @Volatile private var closeRequested=false
 private val activeCalls=AtomicInteger(0)
 private val cleanup=Executors.newSingleThreadExecutor { r -> Thread(r,"ark-litertlm-cleanup").apply { isDaemon=true } }
 override val state:SynthesisRuntimeState get()=if(closeRequested) SynthesisRuntimeState.UNAVAILABLE else SynthesisRuntimeState.READY

 override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String {
  check(!closeRequested) { "LiteRT-LM runtime is closing." }
  activeCalls.incrementAndGet()
  try {
   if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
   // Bound generation by ARK's own output contract (~4 chars/token). Without
   // an explicit bound a small model can decode until the context limit and
   // the caller-visible deadline refuses the whole response.
   val maxOutputToken=(limits.maxOutputChars/4).coerceIn(128,1024)
   engine.createConversation(ConversationConfig(maxOutputToken=maxOutputToken)).use { conversation ->
    if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
    val output=conversation.sendMessage(boundedPrompt).toString()
    if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
    return output
   }
  } finally {
   if(activeCalls.decrementAndGet()==0 && closeRequested) scheduleCleanup()
  }
 }

 override fun close() {
  if(!closeRequested) { closeRequested=true;if(activeCalls.get()==0) scheduleCleanup() }
 }

 private fun scheduleCleanup() {
  runCatching { cleanup.execute { try { engine.close() } finally { cleanup.shutdown() } } }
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
   try { runBlocking { engine.initialize() };return LiteRtLmSynthesisRuntime(engine) }
   catch(t:Throwable) { engine.close();throw t }
  }
 }
}
