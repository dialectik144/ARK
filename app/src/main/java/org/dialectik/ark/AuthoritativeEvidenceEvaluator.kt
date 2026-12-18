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

  val production=DeterministicAssessmentProducer.produce(
   propositionId,
   selection.bundle,
   authority
  )
  val coverage=DeterministicCoverageEvaluator.evaluate(
   selection.bundle,
   production.assessments,
   authority
  )

  val retrievalFlags=selection.bundle.uncertaintyFlags
   .filterNot { it=="Semantic coverage has not been evaluated." }
  val combinedFlags=(retrievalFlags+production.uncertaintyFlags+coverage.uncertaintyFlags).distinct()

  return AuthoritativeEvidenceEvaluation(
   bundle=selection.bundle.copy(
    coverage=coverage.coverage,
    conflicts=coverage.conflicts,
    uncertaintyFlags=combinedFlags
   ),
   assessments=production.assessments,
   assessmentUncertainty=production.uncertaintyFlags
  )
 }
}
