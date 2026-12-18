package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class ManagedSynthesisRuntimeTest {
 @Test fun unavailableRuntimeFailsClosed() {
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.UNAVAILABLE
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean)="never"
  }
  assertThrows(IllegalStateException::class.java) { ManagedRuntimeAdapter(runtime).generate("prompt") }
 }

 @Test fun oversizedPromptNeverReachesRuntime() {
  var invoked=false
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.READY
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String { invoked=true; return "x" }
  }
  assertThrows(IllegalArgumentException::class.java) {
   ManagedRuntimeAdapter(runtime,SynthesisRuntimeLimits(maxPromptChars=3)).generate("four")
  }
  assertFalse(invoked)
 }

 @Test fun oversizedOutputFailsClosed() {
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.READY
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean)="12345"
  }
  assertThrows(IllegalArgumentException::class.java) {
   ManagedRuntimeAdapter(runtime,SynthesisRuntimeLimits(maxOutputChars=4)).generate("p")
  }
 }

 @Test fun cancellationPreventsGeneration() {
  var invoked=false
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.READY
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String { invoked=true; return "x" }
  }
  assertThrows(IllegalStateException::class.java) { ManagedRuntimeAdapter(runtime,cancelled={true}).generate("p") }
  assertFalse(invoked)
 }

 @Test fun deadlineSignalIsExposedToBackendAndFailsClosed() {
  var clock=0L
  var sawCancellation=false
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.READY
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String {
    clock=11
    sawCancellation=cancelled()
    return "x"
   }
  }
  assertThrows(IllegalStateException::class.java) {
   ManagedRuntimeAdapter(runtime,SynthesisRuntimeLimits(timeoutMillis=10),nowMillis={clock}).generate("p")
  }
  assertTrue(sawCancellation)
 }

 @Test fun boundedReadyRuntimeReturnsText() {
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.READY
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean)="answer [E1]"
  }
  assertEquals("answer [E1]",ManagedRuntimeAdapter(runtime).generate("bounded"))
 }
 @Test fun backendExceptionPropagatesToFailClosedOrchestratorBoundary() {
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.READY
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String =
    throw IllegalStateException("backend crash")
  }
  assertThrows(IllegalStateException::class.java) { ManagedRuntimeAdapter(runtime).generate("bounded") }
 }
}
