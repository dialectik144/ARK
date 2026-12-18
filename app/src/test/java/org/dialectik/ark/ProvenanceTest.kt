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
  for(order in listOf(listOf(second,first,packageClaim),listOf(packageClaim,first,second))) {
   val result=GroundingValidator.validate(parameterBundle,order)
   assertTrue(result.rejected.isEmpty())
   assertEquals(setOf("package-input","derived-1","derived-2"),result.grounded.map { it.id }.toSet())
  }
 }

 private fun derived(id:String,vararg inputs:String)=FactualClaim(id,"Result",ClaimOrigin.SYSTEM_DERIVED,
  derivation=DeterministicDerivation("rule","1",inputs.toList()))

 @Test fun duplicateClaimIdsCannotSeedDerivedGroundingInEitherOrder() {
  val valid=FactualClaim("shared","Boil water.",ClaimOrigin.PACKAGE,listOf(source))
  val invalid=FactualClaim("shared","Invented",ClaimOrigin.PACKAGE,listOf(SourceRef("other","doc","1")))
  val dependent=derived("dependent","shared")
  val unrelated=FactualClaim("unique","Boil water.",ClaimOrigin.PACKAGE,listOf(source))
  for(claims in listOf(listOf(valid,invalid,dependent,unrelated),listOf(dependent,invalid,valid,unrelated))) {
   val result=GroundingValidator.validate(bundle,claims)
   assertEquals(listOf(unrelated),result.grounded)
   assertEquals(setOf(valid,invalid,dependent),result.rejected.toSet())
   assertTrue(result.unverified.isEmpty())
  }
 }

 @Test fun twoGroundedCandidatesWithTheSameIdAreStillAmbiguous() {
  val first=FactualClaim("shared","Boil water.",ClaimOrigin.PACKAGE,listOf(source))
  val second=first.copy(text="Another claim")
  val dependent=derived("output","shared")
  val result=GroundingValidator.validate(bundle,listOf(first,second,dependent))
  assertTrue(result.grounded.isEmpty())
  assertEquals(setOf(first,second,dependent),result.rejected.toSet())
 }

 @Test fun collisionsWithExternalParameterIdsCannotSeedCycles() {
  val first=derived("parameter","other")
  val second=derived("other","parameter")
  val result=GroundingValidator.validate(bundle.copy(parameterClaimIds=listOf("parameter")),listOf(first,second))
  assertTrue(result.grounded.isEmpty())
  assertEquals(setOf(first,second),result.rejected.toSet())
 }

 @Test fun duplicateExternalParameterIdsAreAmbiguous() {
  val claim=derived("output","rate")
  val result=GroundingValidator.validate(bundle.copy(parameterClaimIds=listOf("rate","rate")),listOf(claim))
  assertEquals(listOf(claim),result.rejected)
  assertTrue(result.grounded.isEmpty())
 }

 @Test fun missingLineageUnresolvedChainsAndCyclesCannotGround() {
  val missing=FactualClaim("missing","No derivation",ClaimOrigin.SYSTEM_DERIVED)
  val invalid=FactualClaim("bad","Invented",ClaimOrigin.PACKAGE,listOf(SourceRef("other","doc","1")))
  val dependent=derived("dependent","bad")
  val transitive=derived("transitive","dependent")
  val cycleA=derived("a","b")
  val cycleB=derived("b","a")
  val self=derived("self","self")
  val claims=listOf(missing,invalid,dependent,transitive,cycleA,cycleB,self)
  for(order in listOf(claims,claims.reversed())) {
   val result=GroundingValidator.validate(bundle,order)
   assertTrue(result.grounded.isEmpty())
   assertEquals(claims.toSet(),result.rejected.toSet())
  }
 }

 @Test fun savedSynthesisCannotBecomeGroundedByBeingSaved() {
  val saved=FactualClaim("saved","Generated text",ClaimOrigin.USER_SAVED_SYNTHESIS)
  val output=derived("output","saved")
  val result=GroundingValidator.validate(bundle,listOf(saved,output))
  assertTrue(result.grounded.isEmpty())
  assertEquals(listOf(saved),result.unverified)
  assertEquals(listOf(output),result.rejected)
 }
}
