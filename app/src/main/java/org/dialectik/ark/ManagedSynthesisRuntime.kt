package org.dialectik.ark

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.ExecutionException

data class SynthesisRuntimeLimits(val maxPromptChars:Int=120_000,val maxOutputChars:Int=16_000,val timeoutMillis:Long=60_000) {
 init { require(maxPromptChars>0 && maxOutputChars>0 && timeoutMillis>0) }
}
enum class SynthesisRuntimeState { READY, UNAVAILABLE }
interface ManagedSynthesisRuntime {
 val state:SynthesisRuntimeState
 fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String
}

/**
 * Runs each backend invocation on an isolated worker so a synchronous,
 * non-cooperative backend cannot hold ARK's caller thread beyond the deadline.
 * Cancellation is best-effort for the backend; caller-visible refusal is hard.
 */
class ManagedRuntimeAdapter(
 private val runtime:ManagedSynthesisRuntime,
 private val limits:SynthesisRuntimeLimits=SynthesisRuntimeLimits(),
 private val cancelled:()->Boolean={ false }
):SynthesisRuntime {
 override fun generate(boundedPrompt:String):String {
  require(boundedPrompt.length<=limits.maxPromptChars) { "Bounded synthesis prompt exceeds runtime input limit." }
  check(runtime.state==SynthesisRuntimeState.READY) { "Local synthesis runtime is unavailable." }
  if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
  val executor=Executors.newSingleThreadExecutor { r -> Thread(r,"ark-synthesis-isolate").apply { isDaemon=true } }
  val future=executor.submit<String> {
   runtime.generate(boundedPrompt,limits) { cancelled() || Thread.currentThread().isInterrupted }
  }
  try {
   val output=future.get(limits.timeoutMillis,TimeUnit.MILLISECONDS)
   if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
   require(output.length<=limits.maxOutputChars) { "Synthesis output exceeds runtime limit." }
   return output
  } catch(e:ExecutionException) {
   val cause=e.cause
   if(cause is RuntimeException) throw cause
   throw IllegalStateException("Synthesis backend failed.",cause)
  } catch(_:TimeoutException) {
   future.cancel(true)
   throw IllegalStateException("Synthesis exceeded its runtime deadline.")
  } finally {
   executor.shutdownNow()
  }
 }
}
