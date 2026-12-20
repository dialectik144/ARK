package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupplyCatalogTest {
 @Test fun commonSuppliesSearchAndDefaultsCoverMainCategories() {
  assertTrue(SupplyCatalog.searchCommon("water").any { it.name=="Water" && it.unit=="L" })
  assertTrue(SupplyCatalog.searchCommon("first aid").any { it.name=="First aid kit" })
  assertTrue(SupplyCatalog.searchCommon("zzzz-nothing").isEmpty())
  assertTrue(SupplyCategory.entries.filter { it!=SupplyCategory.OTHER }.all { category ->
   SupplyCatalog.commonSupplies.any { it.category==category }
  })
 }

 @Test fun categoryInferenceUsesNamesAndUnitsWithoutInventingPrecision() {
  assertEquals(SupplyCategory.WATER,SupplyCatalog.inferCategory("Water", "L"))
  assertEquals(SupplyCategory.FOOD,SupplyCatalog.inferCategory("Canned beans", "items"))
  assertEquals(SupplyCategory.POWER,SupplyCatalog.inferCategory("AA batteries", "items"))
  assertEquals(SupplyCategory.HYGIENE,SupplyCatalog.inferCategory("Hand sanitiser", "L"))
  assertEquals(SupplyCategory.DOCUMENTS,SupplyCatalog.inferCategory("Passport copy", "items"))
  assertEquals(SupplyCategory.OTHER,SupplyCatalog.inferCategory("Mystery item", "items"))
 }

 @Test fun quantityAdjustmentRejectsInvalidAndNegativeResults() {
  assertEquals(13.0,SupplyCatalog.adjusted(12.0,1.0)!!,0.0)
  assertNull(SupplyCatalog.adjusted(0.0,-1.0))
  assertNull(SupplyCatalog.adjusted(Double.NaN,1.0))
  assertEquals("12",SupplyCatalog.formatQuantity(12.0))
  assertEquals("12.5",SupplyCatalog.formatQuantity(12.5))
  assertEquals("1.23",SupplyCatalog.formatQuantity(1.234))
 }

 @Test fun expiryIsOptionalButMustBeAValidDate() {
  assertEquals("",SupplyCatalog.normalizeExpiry("  "))
  assertEquals("2027-02-28",SupplyCatalog.normalizeExpiry("2027-02-28"))
  assertNull(SupplyCatalog.normalizeExpiry("2027-02-30"))
  assertNull(SupplyCatalog.normalizeExpiry("28/02/2027"))
 }

 @Test fun legacyStoredFieldsRemainReadableWithOptionalFieldsDefaulted() {
  val item=checkNotNull(SupplyCatalog.fromFields("Water",12.0,"L",null,null,null))
  assertEquals(SupplyCategory.WATER,item.category)
  assertEquals("",item.expiry)
  assertEquals("",item.location)
  assertEquals(item.copy(expiry="2027-01-15",location="Kitchen"),
   SupplyCatalog.fromFields("Water",12.0,"L","water","2027-01-15","Kitchen"))
  assertEquals(SupplyCategory.FOOD,SupplyCatalog.fromFields("Rice",2.0,"kg",null,null,null)?.category)
  assertNull(SupplyCatalog.fromFields("",1.0,"L",null,null,null))
  assertNull(SupplyCatalog.fromFields("Water",-1.0,"L",null,null,null))
  assertNull(SupplyCatalog.fromFields("Water",Double.NaN,"L",null,null,null))
 }

 @Test fun waterCoverageIsExplicitlyAPlanningEstimateNotASafeRation() {
  val water=SupplyItem("Water",12.0,"L",SupplyCategory.WATER)
  val rice=SupplyItem("Rice",5.0,"kg",SupplyCategory.FOOD)
  val coverage=SupplyCatalog.coverage(listOf(water,rice),4)
  val waterSummary=coverage.first { it.category==SupplyCategory.WATER }.summary
  assertTrue(waterSummary,waterSummary.contains("Less than 1 day"))
  assertTrue(waterSummary,waterSummary.contains("planning estimate only"))
  assertTrue(waterSummary,waterSummary.contains("not a safe ration"))
  val twoDays=SupplyCatalog.coverage(listOf(water.copy(quantity=32.0)),2)
   .first { it.category==SupplyCategory.WATER }.summary
  assertTrue(twoDays,twoDays.contains("About 4 days"))
  assertTrue(twoDays,twoDays.contains("for 2 people"))
  val food=coverage.first { it.category==SupplyCategory.FOOD }.summary
  assertEquals("1 item recorded",food)
  assertEquals("Not recorded yet",coverage.first { it.category==SupplyCategory.POWER }.summary)
  assertTrue(SupplyCatalog.coverage(listOf(water.copy(unit="items")),4).first { it.category==SupplyCategory.WATER }
   .summary.contains("add litres for a planning estimate"))
  assertNull(SupplyCatalog.waterDays(-1.0,4))
  assertNull(SupplyCatalog.waterDays(10.0,0))
 }

 @Test fun expirySummarySeparatesExpiredFromUpcomingDates() {
  val today=java.time.LocalDate.of(2026,12,20)
  val items=listOf(
   SupplyItem("Medicine",1.0,"items",SupplyCategory.HEALTH,"2026-12-19"),
   SupplyItem("Rice",2.0,"kg",SupplyCategory.FOOD,"2027-01-10"),
   SupplyItem("Water",4.0,"L",SupplyCategory.WATER,"2028-01-01"),
   SupplyItem("Used item",0.0,"items",SupplyCategory.OTHER,"2026-12-01"),
   SupplyItem("No date",1.0,"items",SupplyCategory.OTHER,"")
  )
  val summary=SupplyCatalog.expirySummary(items,today)
  assertEquals(1,summary.expired)
  assertEquals(1,summary.expiringSoon)
  assertEquals("2027-01-10",summary.nextExpiry)
 }

 @Test fun searchMatchesNameCategoryLocationAndExpiry() {
  val item=SupplyItem("Water",12.0,"L",SupplyCategory.WATER,"2027-01-15","Kitchen shelf")
  assertTrue(SupplyCatalog.matchesQuery(item,"water kitchen"))
  assertTrue(SupplyCatalog.matchesQuery(item,"2027"))
  assertFalse(SupplyCatalog.matchesQuery(item,"garage"))
 }
}
