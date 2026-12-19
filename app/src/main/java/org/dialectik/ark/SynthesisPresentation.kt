package org.dialectik.ark

/**
 * Android-independent presentation plan. Display text and ARK-created source
 * controls remain different values, so citation-like source text stays literal.
 */
data class SynthesisDisplayLine(
 val displayText:String,
 val citationControls:List<SynthesisEvidence>
)

object SynthesisPresentation {
 fun lines(output:ValidatedSynthesisOutput):List<SynthesisDisplayLine> =
  output.lines.map { SynthesisDisplayLine(it.text,it.citations.toList()) }
}
