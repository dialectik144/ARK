package org.dialectik.ark

data class ValidatedSynthesisLine(val text:String,val citations:List<SynthesisEvidence>)
data class ValidatedSynthesisOutput(val text:String,val lines:List<ValidatedSynthesisLine>,val modelGenerated:Boolean=false)
sealed interface SynthesisValidationResult {
 data class Accepted(val output:ValidatedSynthesisOutput):SynthesisValidationResult
 data class Rejected(val reasons:List<String>):SynthesisValidationResult
}

/**
 * The model is not a factual prose authority. Its output is a control signal
 * selecting already-authorised evidence IDs. ARK renders factual text from the
 * exact bounded packet, so wording from model memory cannot cross this gate.
 */
object SynthesisOutputValidator {
 private val selection=Regex("""^SELECT:\s*(E[1-9][0-9]*)(?:\s*,\s*(E[1-9][0-9]*))*\s*$""")

 fun validate(packet:BoundedSynthesisPacket,modelText:String):SynthesisValidationResult {
  val text=modelText.trim()
  if(text.isEmpty()) return SynthesisValidationResult.Rejected(listOf("Synthesis selection is empty."))
  if(!selection.matches(text))
   return SynthesisValidationResult.Rejected(listOf("Runtime output must contain only a SELECT list of bounded evidence IDs."))

  val ids=text.removePrefix("SELECT:").split(",").map { it.trim() }
  if(ids.distinct().size!=ids.size)
   return SynthesisValidationResult.Rejected(listOf("Synthesis selection contains duplicate evidence IDs."))
  val byId=packet.evidence.associateBy { it.citationId }
  if(byId.size!=packet.evidence.size)
   return SynthesisValidationResult.Rejected(listOf("Synthesis packet contains ambiguous citation identities."))
  val unknown=ids.filter { it !in byId }
  if(unknown.isNotEmpty())
   return SynthesisValidationResult.Rejected(listOf("Synthesis selection contains unknown evidence IDs: "+unknown.joinToString(", ")+"."))
  val selected=ids.map { byId.getValue(it) }
  if(selected.any { it.support !in setOf(EvidenceSupport.SUPPORTS,EvidenceSupport.CONFLICTS) })
   return SynthesisValidationResult.Rejected(listOf("Synthesis selection contains evidence without an authoritative support assessment."))

  val lines=mutableListOf<ValidatedSynthesisLine>()
  selected.forEach { e -> lines += ValidatedSynthesisLine(e.text,listOf(e)) }
  if(packet.conflicts.isNotEmpty()) {
   val assessedSides=packet.evidence.filter { it.support in setOf(EvidenceSupport.SUPPORTS,EvidenceSupport.CONFLICTS) }
   lines += ValidatedSynthesisLine("Conflicting evidence is present; inspect both assessed sides.",assessedSides)
  }
  if(packet.uncertaintyFlags.isNotEmpty())
   lines += ValidatedSynthesisLine("Evidence uncertainty: "+packet.uncertaintyFlags.joinToString("; "),emptyList())
  return SynthesisValidationResult.Accepted(
   ValidatedSynthesisOutput(lines.joinToString("\n") { it.text },lines,modelGenerated=false)
  )
 }
}
