package org.dialectik.ark

data class KnowledgeSource(val id:String,val name:String,val description:String,val url:String,val tags:List<String>)
object KnowledgeCatalog {
 val sources=listOf(
  KnowledgeSource("kiwix","Kiwix","Offline knowledge archive catalogue","https://library.kiwix.org/",listOf("zim","wikipedia","education","offline")),
  KnowledgeSource("who","World Health Organization","Public health publications and guidance","https://www.who.int/publications",listOf("health","medical","sanitation","water")),
  KnowledgeSource("ifrc","International Federation of Red Cross and Red Crescent Societies","Humanitarian preparedness and response resources","https://www.ifrc.org/",listOf("disaster","emergency","first aid")),
  KnowledgeSource("fao","Food and Agriculture Organization","Food and agriculture knowledge resources","https://www.fao.org/",listOf("food","farming","agriculture","nutrition")),
  KnowledgeSource("gutenberg","Project Gutenberg","Public-domain and other freely available ebooks; local rights vary","https://www.gutenberg.org/",listOf("books","education","epub"))
 )
 fun search(query:String):List<KnowledgeSource> {
  val tokens=query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
  return sources.filter { s -> val hay=(listOf(s.name,s.description)+s.tags).joinToString(" "); tokens.all { hay.contains(it,true) } }
 }
}
