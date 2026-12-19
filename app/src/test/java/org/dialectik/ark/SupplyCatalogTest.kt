package org.dialectik.ark

import org.json.JSONObject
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

 @Test fun legacyStoredItemsRemainReadableWithOptionalFieldsDefaulted() {
  val legacy=JSONObject().put("name","Water").put("quantity",12.0).put("unit","L")
  val item=checkNotNull(SupplyCatalog.fromJson(legacy))
  assertEquals(SupplyCategory.WATER,item.category)
  assertEquals("",item.expiry)
  assertEquals("",item.location)
  val roundTrip=SupplyCatalog.fromJson(SupplyCatalog.toJson(item.copy(expiry="2027-01-15",location="Kitchen")))
  assertEquals(item.copy(expiry="2027-01-15",location="Kitchen"),roundTrip)
  assertNull(SupplyCatalog.fromJson(JSONObject().put("name","").put("quantity",1).put("unit","L")))
  assertNull(SupplyCatalog.fromJson(JSONObject().put("name","Water").put("quantity",-1).put("unit","L")))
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

 @Test fun searchMatchesNameCategoryLocationAndExpiry() {
  val item=SupplyItem("Water",12.0,"L",SupplyCategory.WATER,"2027-01-15","Kitchen shelf")
  assertTrue(SupplyCatalog.matchesQuery(item,"water kitchen"))
  assertTrue(SupplyCatalog.matchesQuery(item,"2027"))
  assertFalse(SupplyCatalog.matchesQuery(item,"garage"))
 }
}
