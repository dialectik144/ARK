package org.dialectik.ark

data class SynthesisRuntimeLimits(
 val maxPromptChars:Int=120_000,
 val maxOutputChars:Int=16_000,
 val timeoutMillis:Long=60_000
) {
 init {
  require(maxPromptChars>0 && maxOutputChars>0 && timeoutMillis>0)
 }
}

enum class SynthesisRuntimeState { READY, UNAVAILABLE }

interface ManagedSynthesisRuntime {
 val state:SynthesisRuntimeState
 fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String
}

class ManagedRuntimeAdapter(
 private val runtime:ManagedSynthesisRuntime,
 private val limits:SynthesisRuntimeLimits=SynthesisRuntimeLimits(),
 private val nowMillis:()->Long={ System.nanoTime()/1_000_000L },
 private val cancelled:()->Boolean={ false }
):SynthesisRuntime {
 override fun generate(boundedPrompt:String):String {
  require(boundedPrompt.length<=limits.maxPromptChars) { "Bounded synthesis prompt exceeds runtime input limit." }
  check(runtime.state==SynthesisRuntimeState.READY) { "Local synthesis runtime is unavailable." }
  if(cancelled()) throw IllegalStateException("Synthesis was cancelled.")
  val started=nowMillis()
  val output=runtime.generate(boundedPrompt,limits) {
   cancelled() || nowMillis()-started>=limits.timeoutMillis
  }
  if(cancelled() || nowMillis()-started>=limits.timeoutMillis)
   throw IllegalStateException("Synthesis exceeded its runtime deadline.")
  require(output.length<=limits.maxOutputChars) { "Synthesis output exceeds runtime limit." }
  return output
 }
}
