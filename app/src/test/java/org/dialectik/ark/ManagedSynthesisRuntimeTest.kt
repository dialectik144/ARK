package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class ManagedSynthesisRuntimeTest {
 @Test fun loadBudgetIsSeparateFromGenerationBudget() {
  // Loading a multi-gigabyte bundle on a phone CPU must not be refused by the
  // single-response generation deadline; both remain positive hard bounds.
  val limits=SynthesisRuntimeLimits()
  assertTrue(limits.initTimeoutMillis>limits.timeoutMillis)
  assertTrue(limits.timeoutMillis>=120_000)
  assertThrows(IllegalArgumentException::class.java) { SynthesisRuntimeLimits(initTimeoutMillis=0) }
 }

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

 @Test fun nonCooperativeBackendReturnsDeadlineToCaller() {
  val entered=CountDownLatch(1)
  val release=CountDownLatch(1)
  val finished=CountDownLatch(1)
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.READY
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String {
    entered.countDown()
    try {
     while(true) try { if(release.await(5,TimeUnit.MILLISECONDS)) return "late" } catch(_:InterruptedException) { /* deliberately continue */ }
    } finally { finished.countDown() }
   }
  }
  val started=System.nanoTime()
  try {
   assertThrows(IllegalStateException::class.java) {
    ManagedRuntimeAdapter(runtime,SynthesisRuntimeLimits(timeoutMillis=30)).generate("p")
   }
   assertTrue(entered.await(1,TimeUnit.SECONDS))
   assertFalse(finished.await(20,TimeUnit.MILLISECONDS))
   assertTrue((System.nanoTime()-started)/1_000_000 < 250)
  } finally {
   release.countDown()
   assertTrue(finished.await(1,TimeUnit.SECONDS))
  }
 }

 @Test fun cancellationDuringNonCooperativeGenerationReturnsBeforeBackend() {
  val entered=CountDownLatch(1)
  val release=CountDownLatch(1)
  val finished=CountDownLatch(1)
  val cancelled=AtomicBoolean(false)
  val runtime=object:ManagedSynthesisRuntime {
   override val state=SynthesisRuntimeState.READY
   override fun generate(boundedPrompt:String,limits:SynthesisRuntimeLimits,cancelled:()->Boolean):String {
    entered.countDown()
    try {
     while(true) try { if(release.await(5,TimeUnit.MILLISECONDS)) return "late" } catch(_:InterruptedException) { /* deliberately continue */ }
    } finally { finished.countDown() }
   }
  }
  val canceller=thread(start=true,name="ark-test-canceller") {
   assertTrue(entered.await(1,TimeUnit.SECONDS))
   cancelled.set(true)
  }
  val started=System.nanoTime()
  try {
   val error=assertThrows(IllegalStateException::class.java) {
    ManagedRuntimeAdapter(runtime,SynthesisRuntimeLimits(timeoutMillis=2_000),cancelled::get).generate("p")
   }
   assertEquals("Synthesis was cancelled.",error.message)
   assertFalse(finished.await(20,TimeUnit.MILLISECONDS))
   assertTrue((System.nanoTime()-started)/1_000_000 < 500)
  } finally {
   release.countDown()
   canceller.join(1_000)
   assertTrue(finished.await(1,TimeUnit.SECONDS))
  }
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
