package org.dialectik.ark

sealed class ArchiveEvidenceOutcome {
 abstract val archiveName:String
 data class Match(override val archiveName:String,val evidence:EvidenceItem):ArchiveEvidenceOutcome()
 data class NoMatch(override val archiveName:String):ArchiveEvidenceOutcome()
 data class Unavailable(override val archiveName:String,val reason:String):ArchiveEvidenceOutcome()
}

data class ExactEvidenceArchive(val archiveName:String,val readExact:()->ZimBlobRead?)
enum class RetrievalCompleteness { COMPLETE, PARTIAL, EMPTY, UNAVAILABLE }

data class ExactEvidenceSelection(
 val bundle:EvidenceBundle,
 val outcomes:List<ArchiveEvidenceOutcome>,
 val retrievalCompleteness:RetrievalCompleteness
)

/**
 * Converts exact deterministic archive matches into bounded evidence.
 * It deliberately does not decide semantic coverage: an index hit is not proof
 * that the selected text answers the user's question.
 */
object ExactEvidenceSelector {
 internal const val MAX_EVIDENCE_CHARS=16_000
 fun select(query:String,archives:List<ExactEvidenceArchive>,parameterClaimIds:List<String> = emptyList()):ExactEvidenceSelection {
  val uncertainty=mutableListOf("Semantic coverage has not been evaluated.")
  val outcomes=archives.map { archive ->
   try {
    val read=archive.readExact()
    if(read==null) ArchiveEvidenceOutcome.NoMatch(archive.archiveName)
    else {
     val normalized=String(read.bytes,Charsets.UTF_8)
      .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]")," ")
      .trim()
     if(normalized.isBlank()) ArchiveEvidenceOutcome.Unavailable(archive.archiveName,"Matched article payload is empty after UTF-8 decoding.")
     else {
      val excerpt=normalized.take(MAX_EVIDENCE_CHARS)
      if(excerpt.length<normalized.length) uncertainty += archive.archiveName+": evidence text was truncated to "+MAX_EVIDENCE_CHARS+" characters."
      ArchiveEvidenceOutcome.Match(
       archive.archiveName,
       read.evidenceItem(excerpt).copy(selectionReason="Exact deterministic path/title match followed by bounded archive blob read")
      )
     }
    }
   } catch(e:Exception) {
    ArchiveEvidenceOutcome.Unavailable(archive.archiveName,e.message ?: "Matched article could not be read.")
   }
  }
  outcomes.filterIsInstance<ArchiveEvidenceOutcome.Unavailable>().forEach {
   uncertainty += it.archiveName+": lookup/read unavailable — "+it.reason
  }
  val evidence=outcomes.filterIsInstance<ArchiveEvidenceOutcome.Match>().map { it.evidence }
  val unavailable=outcomes.count { it is ArchiveEvidenceOutcome.Unavailable }
  val completeness=when {
   outcomes.isEmpty() || (evidence.isEmpty() && unavailable==0) -> RetrievalCompleteness.EMPTY
   evidence.isEmpty() -> RetrievalCompleteness.UNAVAILABLE
   unavailable>0 -> RetrievalCompleteness.PARTIAL
   else -> RetrievalCompleteness.COMPLETE
  }
  if(completeness==RetrievalCompleteness.PARTIAL) uncertainty += "Retrieval is partial because at least one registered archive was unavailable."
  return ExactEvidenceSelection(
   EvidenceBundle(
    intent="exact_article_lookup",
    parameterClaimIds=parameterClaimIds,
    evidence=evidence,
    prerequisites=emptyList(),
    coverage=CoverageState.NOT_APPLICABLE,
    conflicts=emptyList(),
    uncertaintyFlags=uncertainty.distinct()
   ),
   outcomes,
   completeness
  )
 }
}
