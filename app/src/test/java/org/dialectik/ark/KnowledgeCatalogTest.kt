package org.dialectik.ark
import org.junit.Test
import org.junit.Assert.*
class KnowledgeCatalogTest {
 @Test fun uniqueIds() { assertEquals(KnowledgeCatalog.sources.size,KnowledgeCatalog.sources.map { it.id }.distinct().size) }
 @Test fun searchesTags() { assertTrue(KnowledgeCatalog.search("WATER").any { it.id=="who" }) }
 @Test fun unknownReturnsEmpty() { assertTrue(KnowledgeCatalog.search("zzzzunknown").isEmpty()) }
 @Test fun blankReturnsAll() { assertEquals(KnowledgeCatalog.sources,KnowledgeCatalog.search(" ")) }
 @Test fun directoryFiltersTopicAndOrdersSelectedRegionBeforeGlobalAndOthers() {
  val australia=KnowledgeCatalog.search("",null,"Australia")
  assertEquals("Australia",australia.first().region)
  assertTrue(australia.any { it.region=="Global" })
  assertTrue(australia.indexOfFirst { it.region=="Global" }<australia.indexOfFirst { it.region=="United States" })
  val water=KnowledgeCatalog.search("water",KnowledgeTopic.WATER,"Global")
  assertTrue(water.any { it.id=="who" })
  assertTrue(water.all { it.covers(KnowledgeTopic.WATER) })
  assertTrue(KnowledgeCatalog.search("no-such-source-zz",null,"Global").isEmpty())
 }
 @Test fun regionalPreferenceNeverHidesGlobalSources() {
  val globalIds=KnowledgeCatalog.search("",null,"Global").filter { it.region=="Global" }.map { it.id }.toSet()
  for(region in KnowledgeCatalog.regions) {
   val visible=KnowledgeCatalog.search("",null,region).map { it.id }.toSet()
   assertTrue(region,visible.containsAll(globalIds))
  }
 }
 @Test fun topicFilterOffersOnlyTopicsThatHaveSources() {  for(topic in KnowledgeCatalog.availableTopics()) {
   assertTrue(topic.name,KnowledgeCatalog.search("",topic,"Global").isNotEmpty())
   assertTrue(topic.name,KnowledgeCatalog.search("",topic,"Global").all { it.covers(topic) })
  }
  val empty=KnowledgeTopic.entries.filterNot { it in KnowledgeCatalog.availableTopics() }
  assertTrue(empty.all { topic -> KnowledgeCatalog.sources.none { it.covers(topic) } })
 }

 @Test fun subdivisionSelectionOrdersCountryAndGlobalSourcesAsRelevant() {
  val nsw=KnowledgeCatalog.search("",null,"Australia · New South Wales")
  assertEquals("Australia · New South Wales",nsw.first().region)
  assertTrue(nsw.any { it.region=="Australia" })
  assertTrue(nsw.any { it.region=="Global" })
  assertTrue(nsw.indexOfFirst { it.region=="Australia" }<nsw.indexOfFirst { it.region=="Global" })
  assertTrue(nsw.indexOfFirst { it.region=="Australia · New South Wales" }<nsw.indexOfFirst { it.region=="Australia" })
 }

 @Test fun countrySelectionIncludesItsSubdivisionsWithoutHidingOtherRegions() {
  val australia=KnowledgeCatalog.search("",null,"Australia")
  assertTrue(australia.any { it.region=="Australia · New South Wales" })
  assertTrue(australia.any { it.region=="United States" })
  assertTrue(KnowledgeCatalog.regionApplies("Australia · New South Wales","Australia"))
  assertTrue(KnowledgeCatalog.regionApplies("Australia","Australia · New South Wales"))
  assertFalse(KnowledgeCatalog.regionApplies("United States","Australia"))
  assertTrue(KnowledgeCatalog.regionApplies("Global","United States · California"))
 }
}
