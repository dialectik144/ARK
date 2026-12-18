package org.dialectik.ark

data class AuthoritativeEvidenceEvaluation(
 val bundle:EvidenceBundle,
 val assessments:List<EvidenceAssessment>,
 val assessmentUncertainty:List<String>
)

/**
 * Production orchestration boundary between deterministic retrieval and
 * semantic coverage. It accepts only the non-forgeable semantic capability;
 * detached rules and caller-created assessments have no entry point here.
 */
object AuthoritativeEvidenceEvaluator {
 fun evaluate(
  propositionId:String,
  selection:ExactEvidenceSelection,
  authority:SemanticAuthorityRuleset
 ):AuthoritativeEvidenceEvaluation {
  require(propositionId.isNotBlank()) { "Proposition ID must not be blank." }

  val ownedEvidence=selection.bundle.evidence.map { it.copy(source=it.source.copy()) }
  val ownedBundle=selection.bundle.copy(evidence=ownedEvidence)
  val production=DeterministicAssessmentProducer.produce(
   propositionId,
   ownedBundle,
   authority
  )
  val coverage=DeterministicCoverageEvaluator.evaluate(
   ownedBundle,
   production.assessments,
   authority
  )

  val retrievalFlags=ownedBundle.uncertaintyFlags
   .filterNot { it=="Semantic coverage has not been evaluated." }
  val combinedFlags=(retrievalFlags+production.uncertaintyFlags+coverage.uncertaintyFlags).distinct()

  return AuthoritativeEvidenceEvaluation(
   bundle=ownedBundle.copy(
    coverage=coverage.coverage,
    conflicts=coverage.conflicts,
    uncertaintyFlags=combinedFlags
   ),
   assessments=production.assessments,
   assessmentUncertainty=production.uncertaintyFlags
  )
 }
}
