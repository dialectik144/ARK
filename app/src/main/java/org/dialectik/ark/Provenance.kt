package org.dialectik.ark

enum class ClaimOrigin { PACKAGE, USER, DEVICE, SYSTEM_DERIVED, MODEL_UNVERIFIED, USER_SAVED_SYNTHESIS }
enum class CoverageState { SUPPORTED, PARTIAL, CONFLICTED, MISSING, NOT_APPLICABLE }

data class SourceRef(val packageId:String,val documentId:String,val revision:String,val spanId:String?=null) {
 init { require(packageId.isNotBlank() && documentId.isNotBlank() && revision.isNotBlank()) }
}
data class DeterministicDerivation(val ruleId:String,val ruleVersion:String,val inputClaimIds:List<String>) {
 init { require(ruleId.isNotBlank() && ruleVersion.isNotBlank() && inputClaimIds.isNotEmpty()) }
}
data class EvidenceItem(val id:String,val text:String,val source:SourceRef,val relevanceScore:Double,val selectionReason:String) {
 init { require(id.isNotBlank() && text.isNotBlank() && selectionReason.isNotBlank() && relevanceScore.isFinite()) }
}
data class EvidenceBundle(
 val intent:String,
 val parameterClaimIds:List<String>,
 val evidence:List<EvidenceItem>,
 val prerequisites:List<String>,
 val coverage:CoverageState,
 val conflicts:List<String>,
 val uncertaintyFlags:List<String>
)
data class FactualClaim(
 val id:String,
 val text:String,
 val origin:ClaimOrigin,
 val sourceRefs:List<SourceRef> = emptyList(),
 val derivation:DeterministicDerivation? = null
) {
 fun structuralProblems():List<String> = buildList {
  if(id.isBlank() || text.isBlank()) add("Claim identity is missing")
  when(origin) {
   ClaimOrigin.PACKAGE -> if(sourceRefs.isEmpty()) add("Package claim requires a source")
   ClaimOrigin.SYSTEM_DERIVED -> if(derivation==null) add("Derived claim requires a versioned derivation")
   ClaimOrigin.MODEL_UNVERIFIED -> if(sourceRefs.isNotEmpty()) add("Model-unverified claim cannot masquerade as sourced")
   else -> Unit
  }
 }
}
data class GroundingValidation(val grounded:List<FactualClaim>,val unverified:List<FactualClaim>,val rejected:List<FactualClaim>)
object GroundingValidator {
 fun validate(bundle:EvidenceBundle,claims:List<FactualClaim>):GroundingValidation {
  val allowed=bundle.evidence.map { it.source }.toSet()
  // IDs are references, not authority. Ambiguous IDs must never seed a chain.
  val claimCounts=claims.groupingBy { it.id }.eachCount()
  val parameterCounts=bundle.parameterClaimIds.groupingBy { it }.eachCount()
  val ambiguousIds=claimCounts.filterValues { it > 1 }.keys +
   parameterCounts.filterValues { it > 1 }.keys +
   claimCounts.keys.intersect(parameterCounts.keys)
  val authorisedParameters=parameterCounts.keys.filter { it.isNotBlank() && it !in ambiguousIds }
  val grounded=mutableListOf<FactualClaim>()
  val unverified=mutableListOf<FactualClaim>()
  val rejected=mutableListOf<FactualClaim>()
  val derived=mutableListOf<FactualClaim>()
  claims.forEach { claim ->
   if(claim.id in ambiguousIds || claim.structuralProblems().isNotEmpty()) { rejected += claim; return@forEach }
   when(claim.origin) {
    ClaimOrigin.MODEL_UNVERIFIED,ClaimOrigin.USER_SAVED_SYNTHESIS -> unverified += claim
    ClaimOrigin.PACKAGE -> if(claim.sourceRefs.all { it in allowed }) grounded += claim else rejected += claim
    ClaimOrigin.SYSTEM_DERIVED -> derived += claim
    ClaimOrigin.USER,ClaimOrigin.DEVICE -> grounded += claim
   }
  }
  val groundedIds=grounded.mapTo(authorisedParameters.toMutableSet()) { it.id }
  var changed=true
  while(changed) {
   changed=false
   val iterator=derived.iterator()
   while(iterator.hasNext()) {
    val claim=iterator.next()
    if(claim.derivation!!.inputClaimIds.all { it in groundedIds }) {
     grounded += claim
     groundedIds += claim.id
     iterator.remove()
     changed=true
    }
   }
  }
  rejected += derived
  return GroundingValidation(grounded,unverified,rejected)
 }
}
