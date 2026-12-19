package org.dialectik.ark

data class AuthoritativeEvidenceEvaluation(val bundle:EvidenceBundle,val assessments:List<EvidenceAssessment>,val assessmentUncertainty:List<String>)

object AuthoritativeEvidenceEvaluator {
 fun evaluate(propositionId:String,selection:ExactEvidenceSelection,authority:SemanticAuthorityRuleset):AuthoritativeEvidenceEvaluation {
  require(propositionId.isNotBlank()) { "Proposition ID must not be blank." }
  val ownedEvidence=selection.bundle.evidence.map { it.copy(source=it.source.copy()) }
  val ownedBundle=selection.bundle.copy(
   parameterClaimIds=selection.bundle.parameterClaimIds.toList(),evidence=ownedEvidence,
   prerequisites=selection.bundle.prerequisites.toList(),conflicts=selection.bundle.conflicts.toList(),
   uncertaintyFlags=selection.bundle.uncertaintyFlags.toList()
  )
  val production=DeterministicAssessmentProducer.produce(propositionId,ownedBundle,authority)
  val coverage=DeterministicCoverageEvaluator.evaluate(propositionId,ownedBundle,production.assessments,authority)
  val retrievalFlags=ownedBundle.uncertaintyFlags.filterNot { it=="Semantic coverage has not been evaluated." }
  val combinedFlags=(retrievalFlags+production.uncertaintyFlags+coverage.uncertaintyFlags).distinct()
  return AuthoritativeEvidenceEvaluation(
   ownedBundle.copy(coverage=coverage.coverage,conflicts=coverage.conflicts.toList(),uncertaintyFlags=combinedFlags.toList()),
   production.assessments.toList(),production.uncertaintyFlags.toList()
  )
 }
}
