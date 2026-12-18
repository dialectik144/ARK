package org.dialectik.ark

import org.junit.Assert.*
import org.junit.Test

class ProvenanceTest {
 private val source=SourceRef("knowledge.water","article-7","2026-12","span-3")
 private val bundle=EvidenceBundle("water",emptyList(),listOf(EvidenceItem("e1","Boil water.",source,0.9,"Direct topic match")),emptyList(),CoverageState.SUPPORTED,emptyList(),emptyList())

 @Test fun packageClaimMustPointInsideEvidenceBundle() {
  val invented=FactualClaim("c1","Invented",ClaimOrigin.PACKAGE,listOf(SourceRef("other","doc","1")))
  assertEquals(listOf(invented),GroundingValidator.validate(bundle,listOf(invented)).rejected)
 }
 @Test fun modelWeightsCannotMasqueradeAsGroundedSource() {
  val claim=FactualClaim("c2","Maybe true",ClaimOrigin.MODEL_UNVERIFIED)
  val result=GroundingValidator.validate(bundle,listOf(claim))
  assertTrue(result.grounded.isEmpty())
  assertEquals(listOf(claim),result.unverified)
 }
 @Test fun derivedClaimRequiresVersionedTraceableInputs() {
  val invalid=FactualClaim("c3","Two days",ClaimOrigin.SYSTEM_DERIVED)
  assertTrue(invalid.structuralProblems().isNotEmpty())
  val valid=FactualClaim("c4","Two days",ClaimOrigin.SYSTEM_DERIVED,derivation=DeterministicDerivation("resource.duration","1",listOf("stock","people","rate")))
  assertTrue(valid.structuralProblems().isEmpty())
 }
 @Test fun derivedClaimCannotGroundInventedInputs() {
  val claim=FactualClaim("derived","Two days",ClaimOrigin.SYSTEM_DERIVED,derivation=DeterministicDerivation("resource.duration","1",listOf("missing")))
  val result=GroundingValidator.validate(bundle,listOf(claim))
  assertTrue(result.grounded.isEmpty())
  assertEquals(listOf(claim),result.rejected)
 }
 @Test fun derivedClaimCanUseGroundedOrParameterInputsAndChain() {
  val packageClaim=FactualClaim("package-input","Boil water.",ClaimOrigin.PACKAGE,listOf(source))
  val first=FactualClaim("derived-1","First result",ClaimOrigin.SYSTEM_DERIVED,derivation=DeterministicDerivation("rule","1",listOf("package-input","user-rate")))
  val second=FactualClaim("derived-2","Second result",ClaimOrigin.SYSTEM_DERIVED,derivation=DeterministicDerivation("rule","2",listOf("derived-1")))
  val parameterBundle=bundle.copy(parameterClaimIds=listOf("user-rate"))
  val result=GroundingValidator.validate(parameterBundle,listOf(second,first,packageClaim))
  assertTrue(result.rejected.isEmpty())
  assertEquals(setOf("package-input","derived-1","derived-2"),result.grounded.map { it.id }.toSet())
 }
}
