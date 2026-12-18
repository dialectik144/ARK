package org.dialectik.ark

/**
 * Replaceable generation boundary. A runtime receives only the rendered,
 * already-bounded synthesis prompt. It has no package, retrieval, RULESET or
 * semantic-authority handle through this interface.
 */
fun interface SynthesisRuntime {
 fun generate(boundedPrompt:String):String
}

sealed interface SynthesisRunResult {
 data class Completed(
  val output:ValidatedSynthesisOutput,
  val packet:BoundedSynthesisPacket
 ):SynthesisRunResult
 data class Refused(val reasons:List<String>):SynthesisRunResult
}

/**
 * End-to-end synthesis gate. No model output is released as Completed unless
 * deterministic query authority produced a bounded packet and the returned
 * text passes post-generation validation against that exact packet.
 */
object SynthesisOrchestrator {
 fun run(
  query:QueryOrchestrationResult,
  runtime:SynthesisRuntime
 ):SynthesisRunResult {
  val prepared=BoundedSynthesisBoundary.prepare(query)
  if(prepared is SynthesisPacketResult.Refused)
   return SynthesisRunResult.Refused(listOf(prepared.reason))

  val packet=(prepared as SynthesisPacketResult.Ready).packet
  val prompt=SynthesisPromptProtocol.render(packet)
  val generated=try {
   runtime.generate(prompt)
  } catch(error:Exception) {
   return SynthesisRunResult.Refused(listOf("Synthesis runtime failed without producing a validated answer."))
  }

  return when(val validation=SynthesisOutputValidator.validate(packet,generated)) {
   is SynthesisValidationResult.Accepted -> SynthesisRunResult.Completed(validation.output,packet)
   is SynthesisValidationResult.Rejected -> SynthesisRunResult.Refused(validation.reasons)
  }
 }
}
