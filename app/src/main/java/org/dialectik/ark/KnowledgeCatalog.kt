package org.dialectik.ark

enum class KnowledgeTopic(val label:String) {
 PREPAREDNESS("Preparedness"), HEALTH("Health"), WATER("Water & sanitation"), FOOD("Food & agriculture"),
 EDUCATION("Knowledge & education"), MAPS("Maps & travel")
}

enum class KnowledgeAccess(val label:String) {
 IN_APP("Offline download in ARK"), ONLINE("Online collection"), MANUAL("Manual import supported format")
}

data class KnowledgeSource(
 val id:String,
 val name:String,
 val description:String,
 val url:String,
 val tags:List<String>,
 val topic:KnowledgeTopic = KnowledgeTopic.PREPAREDNESS,
 val region:String = "Global",
 val access:KnowledgeAccess = KnowledgeAccess.ONLINE,
 val formatNote:String = "Website",
 val alsoTopics:Set<KnowledgeTopic> = emptySet()
) {
 fun covers(topic:KnowledgeTopic):Boolean = this.topic==topic || topic in alsoTopics
}

object KnowledgeCatalog {
 val regions=listOf("Global","Australia","Australia · New South Wales","Australia · Victoria",
  "United States","United States · California","Canada","Canada · Ontario","United Kingdom","Europe")

 /** A source applies to a selected region at country or subdivision level; Global always applies. */
 fun regionApplies(sourceRegion:String,selected:String):Boolean =
  sourceRegion=="Global" || sourceRegion==selected ||
   selected.startsWith(sourceRegion+" · ") || sourceRegion.startsWith(selected+" · ")

 val sources=listOf(
  KnowledgeSource("kiwix","Kiwix offline library","Download complete offline knowledge archives (Wikipedia, Wiktionary and more) directly inside ARK or import a ZIM file.",
   "https://library.kiwix.org/",listOf("zim","wikipedia","wiktionary","education","offline"),
   KnowledgeTopic.EDUCATION,access=KnowledgeAccess.IN_APP,formatNote="ZIM archive",
   alsoTopics=setOf(KnowledgeTopic.WATER,KnowledgeTopic.FOOD,KnowledgeTopic.HEALTH,KnowledgeTopic.PREPAREDNESS)),
  KnowledgeSource("who","World Health Organization publications","Public health guidance, emergency and water/sanitation publications. Some items are downloadable; ZIM collections are available through Kiwix.",
   "https://www.who.int/publications",listOf("health","medical","sanitation","water","disease"),
   KnowledgeTopic.HEALTH,formatNote="Online publications",alsoTopics=setOf(KnowledgeTopic.WATER)),
  KnowledgeSource("ifrc","IFRC humanitarian resources","Red Cross and Red Crescent disaster preparedness, first aid and community resilience resources.",
   "https://www.ifrc.org/our-work/disasters-climate-and-crises/disaster-preparedness",listOf("disaster","emergency","first aid","preparedness"),
   KnowledgeTopic.PREPAREDNESS,formatNote="Online resources",alsoTopics=setOf(KnowledgeTopic.HEALTH)),
  KnowledgeSource("fao","FAO open knowledge repository","Food security, agriculture, nutrition and rural livelihoods publications and data collections.",
   "https://openknowledge.fao.org/",listOf("food","farming","agriculture","nutrition"),
   KnowledgeTopic.FOOD,formatNote="Online repository",alsoTopics=setOf(KnowledgeTopic.WATER)),
  KnowledgeSource("gutenberg","Project Gutenberg ebook collection","Search and download public-domain ebooks. Licensing and availability vary by title and country.",
   "https://www.gutenberg.org/ebooks/",listOf("books","education","epub","literature"),
   KnowledgeTopic.EDUCATION,access=KnowledgeAccess.MANUAL,formatNote="EPUB / text"),
  KnowledgeSource("redcross-au","Australian Red Cross — prepare resources","Emergency preparedness guides, checklists and community resources for Australian households.",
   "https://www.redcross.org.au/emergencies/prepare/resources/",listOf("australia","preparedness","first aid","emergency"),
   KnowledgeTopic.PREPAREDNESS,"Australia",formatNote="Online guides"),
  KnowledgeSource("nsw-ses","NSW SES — emergency planning checklists","Official New South Wales storm, flood and emergency planning checklists and household guidance.",
   "https://www.ses.nsw.gov.au/plan-and-prepare/emergency-planning-checklists",listOf("australia","nsw","flood","storm","checklist"),
   KnowledgeTopic.PREPAREDNESS,"Australia · New South Wales",formatNote="Online checklists"),
  KnowledgeSource("cdc-emergency","US CDC — emergencies","Official United States emergency preparedness, response and health protection guidance.",
   "https://www.cdc.gov/emergency/",listOf("united states","cdc","health","emergency","outbreak"),
   KnowledgeTopic.HEALTH,"United States",formatNote="Online guidance"),
  KnowledgeSource("ready-plan","Ready.gov — make a plan","US federal household emergency planning, supplies and hazard guidance.",
   "https://www.ready.gov/plan",listOf("united states","plan","supplies","emergency"),
   KnowledgeTopic.PREPAREDNESS,"United States",formatNote="Online guidance"),
  KnowledgeSource("canada-prepared","Get Prepared Canada","Canadian household emergency plans, kits, hazards and regional preparedness information.",
   "https://www.getprepared.gc.ca/",listOf("canada","preparedness","kits","hazards"),
   KnowledgeTopic.PREPAREDNESS,"Canada",formatNote="Online guidance"),
  KnowledgeSource("uk-gov","GOV.UK publications","Official United Kingdom guidance and publications on emergencies, health protection and resilience.",
   "https://www.gov.uk/government/publications",listOf("united kingdom","guidance","emergency","health"),
   KnowledgeTopic.PREPAREDNESS,"United Kingdom",formatNote="Online publications"),
  KnowledgeSource("eu-civil-protection","EU Civil Protection and Humanitarian Aid","European civil protection, disaster risk and preparedness resources.",
   "https://civil-protection-humanitarian-aid.ec.europa.eu/",listOf("europe","civil protection","disaster","preparedness"),
   KnowledgeTopic.PREPAREDNESS,"Europe",formatNote="Online resources")
 )

 fun availableTopics():List<KnowledgeTopic> =
  KnowledgeTopic.entries.filter { topic -> sources.any { it.covers(topic) } }

 fun search(query:String):List<KnowledgeSource> {
  val tokens=query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
  return sources.filter { source ->
   val hay=(listOf(source.name,source.description,source.region,source.formatNote,source.access.label)+source.tags).joinToString(" ")
   tokens.all { hay.contains(it,ignoreCase=true) }
  }
 }

 /** Filters by query/category while retaining every region; the selected region is ordered first. */
 fun search(query:String,category:KnowledgeTopic?,region:String):List<KnowledgeSource> {
  val tokens=query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
  return sources
   .filter { category==null || it.covers(category) }
   .filter { source ->
    val hay=(listOf(source.name,source.description,source.region,source.formatNote,source.access.label)+source.tags).joinToString(" ")
    tokens.all { hay.contains(it,ignoreCase=true) }
   }
   .sortedWith(compareBy<KnowledgeSource> { source ->
    when {
     source.region==region -> 0
     region!="Global" && regionApplies(source.region,region) -> 1
     source.region=="Global" -> 2
     else -> 3
    }
   }.thenBy { it.topic.ordinal }.thenBy { it.name })
 }
}
