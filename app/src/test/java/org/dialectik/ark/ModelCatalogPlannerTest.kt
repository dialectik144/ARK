package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogPlannerTest {
 private fun entry(title:String, bytes:Long, filename:String)=ModelCatalogEntry(
  title+"-id",title,"description","repo/"+title,filename,bytes,"a".repeat(64),
  "https://huggingface.co/repo/"+title+"/resolve/"+"b".repeat(40)+"/"+filename+"?download=true",false
 )
 private val small=entry("Lightweight offline AI",304_005_120,"small.litertlm")
 private val medium=entry("Balanced offline AI",1_730_949_280,"medium.litertlm")
 private val large=entry("Expanded offline AI",2_008_432_640,"large.litertlm")
 private val entries=listOf(large,small,medium)
 private val arm64=listOf("arm64-v8a")

 @Test fun priorityChangesRecommendationAcrossEligibleModels() {
  val device=DeviceProfile(12_000_000_000,6_000_000_000,20_000_000_000,arm64,35)
  val quality=ModelCatalogPlanner.plan(entries,device,ModelPreference.QUALITY)
  assertEquals(large,quality.recommended)
  assertTrue(quality.options.first().recommended)
  assertEquals(3,quality.options.count { it.eligible })
  for(preference in listOf(ModelPreference.SPEED,ModelPreference.EFFICIENCY,ModelPreference.STORAGE)) {
   assertEquals(small,ModelCatalogPlanner.plan(entries,device,preference).recommended)
  }
  assertTrue(quality.explanation.contains("largest compatible"))
 }

 @Test fun noPriorityProducesNoRecommendation() {
  val device=DeviceProfile(12_000_000_000,6_000_000_000,20_000_000_000,arm64,35)
  val plan=ModelCatalogPlanner.plan(entries,device,null)
  assertNull(plan.recommended)
  assertTrue(plan.explanation.contains("Choose what matters most"))
  assertTrue(plan.options.none { it.recommended })
 }

 @Test fun singleEligibleModelIsExplainedAsOnlyCompatibleOption() {
  val device=DeviceProfile(12_000_000_000,6_000_000_000,1_500_000_000,arm64,35)
  val plan=ModelCatalogPlanner.plan(listOf(small,medium,large),device,ModelPreference.SPEED)
  assertEquals(small,plan.recommended)
  assertTrue(plan.explanation,plan.explanation.contains("only compatible listed model"))
  assertTrue(plan.options.first { it.entry==medium }.eligible.not())
 }

 @Test fun incompatibleHardwareAndUnknownStorageFailOpenly() {
  val x86=DeviceProfile(12_000_000_000,6_000_000_000,20_000_000_000,listOf("x86_64"),35)
  val x86Plan=ModelCatalogPlanner.plan(entries,x86,ModelPreference.QUALITY)
  assertEquals(large,x86Plan.recommended)
  val device32=x86.copy(supportedAbis=listOf("x86","armeabi-v7a"))
  val excluded=ModelCatalogPlanner.plan(entries,device32,ModelPreference.QUALITY)
  assertNull(excluded.recommended)
  assertTrue(excluded.options.none { it.eligible })
  val unknown=DeviceProfile(12_000_000_000,6_000_000_000,null,arm64,35)
  assertNull(ModelCatalogPlanner.plan(entries,unknown,ModelPreference.QUALITY).recommended)
 }

 @Test fun actualPublisherSizesAndStorageRequirementAreUsed() {
  val device=DeviceProfile(12_000_000_000,6_000_000_000,3_000_000_000,arm64,35)
  val plan=ModelCatalogPlanner.plan(entries,device,ModelPreference.QUALITY)
  assertEquals(small,plan.recommended)
  assertFalse(plan.options.first { it.entry==medium }.eligible)
 }
 @Test fun memoryNotesAreAdvisoryAndSpeedIsAnExplicitEstimate() {
  val tight=DeviceProfile(4_000_000_000,1_500_000_000,20_000_000_000,arm64,35)
  val plan=ModelCatalogPlanner.plan(entries,tight,ModelPreference.QUALITY)
  assertEquals(large,plan.recommended)
  val mediumOption=plan.options.first { it.entry==medium }
  assertTrue(mediumOption.eligible)
  assertTrue(mediumOption.notes.toString(),mediumOption.notes.any { it.contains("memory") })
  assertTrue(plan.options.first { it.entry==large }.notes.any { it.contains("slowest") })
  assertTrue(plan.options.first { it.entry==small }.notes.any { it.contains("fastest") })
  assertTrue(plan.explanation.contains("estimates"))
 }

 @Test fun recommendationsDoNotClaimFileSizeMeasuresQualityContextOrUnbenchmarkedSpeed() {
  val device=DeviceProfile(12_000_000_000,6_000_000_000,20_000_000_000,arm64,35)
  val quality=ModelCatalogPlanner.plan(entries,device,ModelPreference.QUALITY)
  assertTrue(quality.explanation.contains("no measured model-quality benchmark"))
  assertTrue(quality.explanation.contains("size heuristic"))
  val context=ModelCatalogPlanner.plan(entries,device,ModelPreference.CONTEXT)
  assertTrue(context.explanation.contains("no measured context benchmark"))
  assertTrue(context.explanation.contains("size heuristic"))
  val speed=ModelCatalogPlanner.plan(entries,device,ModelPreference.SPEED)
  assertTrue(speed.explanation.contains("no per-device speed benchmark"))
  assertTrue(speed.options.first { it.entry==small }.notes.any { it.contains("no device benchmark") })
  assertTrue(quality.explanation.contains("measured inputs"))
 }

 @Test fun unknownMemoryIsReportedRatherThanAssumedSufficient() {
  val unknown=DeviceProfile(12_000_000_000,null,20_000_000_000,arm64,35)
  val plan=ModelCatalogPlanner.plan(entries,unknown,ModelPreference.QUALITY)
  assertTrue(plan.explanation.contains("memory was not reported"))
  assertTrue(plan.options.all { option -> option.notes.any { it.contains("not measured") } })
 }
}
