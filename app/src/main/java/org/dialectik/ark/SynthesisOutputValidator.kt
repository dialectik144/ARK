package org.dialectik.ark

data class ValidatedSynthesisLine(
 val text:String,
 val citations:List<SynthesisEvidence>
)

data class ValidatedSynthesisOutput(
 val text:String,
 val lines:List<ValidatedSynthesisLine>,
 val modelGenerated:Boolean=true
)

sealed interface SynthesisValidationResult {
 data class Accepted(val output:ValidatedSynthesisOutput):SynthesisValidationResult
 data class Rejected(val reasons:List<String>):SynthesisValidationResult
}

/**
 * Deterministic post-model boundary.
 *
 * This validator does not claim to prove natural-language entailment. It
 * enforces the properties ARK can establish mechanically: every substantive
 * answer line cites one or more evidence records from the exact bounded packet,
 * no unknown citation can be smuggled in, and known conflict/uncertainty state
 * cannot be silently omitted.
 */
object SynthesisOutputValidator {
 private val citation=Regex("""\[E([1-9][0-9]*)]""")
 private val words=Regex("""[\p{L}\p{N}]+""")
 private val acknowledgementWords=setOf("conflict","conflicting","uncertain","uncertainty","limited","incomplete")
 private fun tokens(text:String)=words.findAll(text.lowercase()).map { it.value }.filter { it.length>2 }.toSet()

 fun validate(packet:BoundedSynthesisPacket,modelText:String):SynthesisValidationResult {
  val text=modelText.trim()
  if(text.isEmpty()) return SynthesisValidationResult.Rejected(listOf("Synthesis output is empty."))

  val evidenceByCitation=packet.evidence.associateBy { it.citationId }
  if(evidenceByCitation.size!=packet.evidence.size)
   return SynthesisValidationResult.Rejected(listOf("Synthesis packet contains ambiguous citation identities."))

  val reasons=mutableListOf<String>()
  val lines=mutableListOf<ValidatedSynthesisLine>()
  text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { index,line ->
   val ids=citation.findAll(line).map { "E"+it.groupValues[1] }.toList()
   val unknown=ids.filter { it !in evidenceByCitation }.distinct()
   if(unknown.isNotEmpty()) reasons += "Line "+(index+1)+" contains unknown citations: "+unknown.joinToString(", ")+"."
   if(ids.isEmpty()) reasons += "Line "+(index+1)+" has no evidence citation."
   val cited=ids.distinct().mapNotNull { evidenceByCitation[it] }
   val claimText=citation.replace(line,"").trim()
   val claimTokens=tokens(claimText)-acknowledgementWords
   if(cited.isNotEmpty() && claimTokens.isNotEmpty()) {
    val evidenceTokens=cited.flatMap { tokens(it.text) }.toSet()
    val unsupported=claimTokens-evidenceTokens
    if(unsupported.isNotEmpty()) reasons += "Line "+(index+1)+" contains terms not present in its cited evidence."
   }
   lines += ValidatedSynthesisLine(line,cited)
  }

  if(packet.conflicts.isNotEmpty() && !text.contains("conflict",ignoreCase=true))
   reasons += "Known evidence conflict was not acknowledged."
  if(packet.uncertaintyFlags.isNotEmpty() &&
   !(text.contains("uncertain",ignoreCase=true) || text.contains("limited",ignoreCase=true) || text.contains("incomplete",ignoreCase=true)))
   reasons += "Known evidence uncertainty was not acknowledged."

  return if(reasons.isEmpty()) SynthesisValidationResult.Accepted(
   ValidatedSynthesisOutput(text,lines)
  ) else SynthesisValidationResult.Rejected(reasons.distinct())
 }
}
