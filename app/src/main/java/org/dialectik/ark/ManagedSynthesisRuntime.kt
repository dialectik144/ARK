package org.dialectik.ark

import java.util.concurrent.Executors
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.ExecutionException

// timeoutMillis bounds one generation; initTimeoutMillis bounds loading a
// multi-gigabyte bundle into the runtime, which on phone CPUs can take far
// longer than a single response. Both remain hard caller-visible deadlines.
data class SynthesisRuntimeLimits(val maxPromptChars:Int=120_000,val maxOutputChars:Int=16_000,val timeoutMillis:Long=180_000,val initTimeoutMillis:Long=300_000) {
 init { require(maxPromptChars>0 && maxOutputChars>0 && timeoutMillis>0 && initTimeoutMillis>0) }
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
  val deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(limits.timeoutMillis)
  try {
   while(true) {
    if(cancelled()) {
     future.cancel(true)
     throw IllegalStateException("Synthesis was cancelled.")
    }
    val remaining=deadline-System.nanoTime()
    if(remaining<=0) {
     future.cancel(true)
     throw IllegalStateException("Synthesis exceeded its runtime deadline.")
    }
    try {
     val output=future.get(minOf(remaining,CANCELLATION_POLL_NANOS),TimeUnit.NANOSECONDS)
     if(cancelled()) {
      future.cancel(true)
      throw IllegalStateException("Synthesis was cancelled.")
     }
     require(output.length<=limits.maxOutputChars) { "Synthesis output exceeds runtime limit." }
     return output
    } catch(_:TimeoutException) {
     // The slice expired, not necessarily the request. Recheck cancellation and deadline.
    } catch(e:ExecutionException) {
     if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
     val cause=e.cause
     if(cause is RuntimeException) throw cause
     throw IllegalStateException("Synthesis backend failed.",cause)
    } catch(_:CancellationException) {
     throw IllegalStateException(if(cancelled()) "Synthesis was cancelled." else "Synthesis backend stopped without a result.")
    } catch(e:InterruptedException) {
     future.cancel(true)
     Thread.currentThread().interrupt()
     throw IllegalStateException("Synthesis was cancelled.",e)
    }
   }
  } finally {
   executor.shutdownNow()
  }
 }

 private companion object {
  val CANCELLATION_POLL_NANOS:Long=TimeUnit.MILLISECONDS.toNanos(10)
 }
}
