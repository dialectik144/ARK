package org.dialectik.ark
import java.net.URI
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

 @Test fun allSourceUrlsAreHttpsWithValidNonblankHosts() {
  for(source in KnowledgeCatalog.sources) {
   assertTrue(source.id,source.url.startsWith("https://"))
   assertFalse(source.id,source.url.any { it.isWhitespace() })
   val uri=URI(source.url)
   assertEquals(source.id,"https",uri.scheme)
   assertFalse(source.id,uri.host.isNullOrBlank())
  }
 }

 @Test fun allSourcesHaveNonblankMetadata() {
  for(source in KnowledgeCatalog.sources) {
   assertTrue(source.id,source.id.isNotBlank())
   assertTrue(source.id,source.name.isNotBlank())
   assertTrue(source.id,source.description.isNotBlank())
   assertTrue(source.id,source.region.isNotBlank())
   assertTrue(source.id,source.formatNote.isNotBlank())
   assertTrue(source.id,source.tags.isNotEmpty())
  }
 }

 @Test fun expandedCatalogueProvidesRegionalAndTopicCoverage() {
  val ids=KnowledgeCatalog.sources.map { it.id }.toSet()
  val added=listOf("bom-au","ses-vic","health-au","fsanz","fema","nws-us","epa-water-us",
   "phac-ca","weather-gc","nhs-uk","met-office-uk","ecdc-eu","openstax","appropedia")
  for(id in added) assertTrue(id,id in ids)
  assertTrue(KnowledgeCatalog.search("bom weather").any { it.id=="bom-au" })
  assertTrue(KnowledgeCatalog.search("drinking water",KnowledgeTopic.WATER,"United States").any { it.id=="epa-water-us" })
  assertTrue(KnowledgeCatalog.search("food safety",KnowledgeTopic.FOOD,"Australia").any { it.id=="fsanz" })
  assertTrue(KnowledgeCatalog.search("",KnowledgeTopic.HEALTH,"Canada").any { it.id=="phac-ca" })
  assertTrue(KnowledgeCatalog.search("weather",null,"United Kingdom").any { it.id=="met-office-uk" })
  assertTrue(KnowledgeCatalog.search("",KnowledgeTopic.HEALTH,"Europe").any { it.id=="ecdc-eu" })
  assertTrue(KnowledgeCatalog.search("open textbooks",KnowledgeTopic.EDUCATION,"Global").any { it.id=="openstax" })
  assertTrue(KnowledgeCatalog.search("",KnowledgeTopic.WATER,"Global").any { it.id=="appropedia" })
  assertTrue(KnowledgeCatalog.search("",KnowledgeTopic.MAPS,"Global").any { it.covers(KnowledgeTopic.MAPS) })
  assertTrue(KnowledgeTopic.entries.all { it in KnowledgeCatalog.availableTopics() })
 }

 @Test fun victorianSelectionOrdersSubdivisionThenCountryThenGlobal() {
  val victoria=KnowledgeCatalog.search("",null,"Australia · Victoria")
  assertEquals("Australia · Victoria",victoria.first().region)
  assertTrue(victoria.any { it.id=="ses-vic" })
  assertTrue(victoria.indexOfFirst { it.region=="Australia · Victoria" }<victoria.indexOfFirst { it.region=="Australia" })
  assertTrue(victoria.indexOfFirst { it.region=="Australia" }<victoria.indexOfFirst { it.region=="Global" })
  assertTrue(victoria.any { it.region=="United States" })
 }

 @Test fun newOnlineSourcesAreNotMarkedForInAppDownload() {
  val added=listOf("bom-au","ses-vic","health-au","fsanz","fema","nws-us","epa-water-us",
   "phac-ca","weather-gc","nhs-uk","met-office-uk","ecdc-eu","openstax","appropedia").toSet()
  val inApp=KnowledgeCatalog.sources.filter { it.id in added && it.access==KnowledgeAccess.IN_APP }
  assertTrue(inApp.isEmpty())
 }

 @Test fun allSourcesDeclareCatalogueRoleLanguageAndSetupPurpose() {
  for(source in KnowledgeCatalog.sources) {
   assertTrue(source.id,source.language.isNotBlank())
   assertTrue(source.id,source.licenceStatus.isNotBlank())
   assertTrue(source.id,source.checksumStatus.isNotBlank())
   assertTrue(source.id,source.setupPurpose.isNotBlank())
   if(source.access==KnowledgeAccess.ONLINE) {
    assertNotEquals(source.id,KnowledgeCatalogueRole.CORE,source.catalogueRole)
   }
  }
  assertEquals(KnowledgeCatalogueRole.CORE,KnowledgeCatalog.sources.first { it.id=="kiwix" }.catalogueRole)
  assertEquals(KnowledgeCatalogueRole.OFFLINE_CAPABLE,KnowledgeCatalog.sources.first { it.id=="gutenberg" }.catalogueRole)
  assertEquals(KnowledgeCatalogueRole.OPTIONAL,KnowledgeCatalog.sources.first { it.id=="fsanz" }.catalogueRole)
 }
}
