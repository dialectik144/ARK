package org.dialectik.ark

import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

data class KiwixCatalogEntry(
    val id:String,
    val title:String,
    val summary:String,
    val bytes:Long?,
    val downloadUrl:String,
    val checksumUrl:String?
)

object KiwixCatalogClient {
    private const val WIKIPEDIA_ENGLISH =
        "https://library.kiwix.org/catalog/v2/entries?count=24&lang=eng&category=wikipedia"

    fun wikipediaEnglish():List<KiwixCatalogEntry> {
        val connection=(URL(WIKIPEDIA_ENGLISH).openConnection() as HttpURLConnection).apply {
            connectTimeout=15_000; readTimeout=30_000; instanceFollowRedirects=false
            setRequestProperty("Accept","application/atom+xml, application/xml;q=0.9")
        }
        try {
            require(connection.responseCode==200) { "Catalogue returned HTTP "+connection.responseCode }
            return connection.inputStream.use { KiwixOpdsParser.parse(it) }
        } finally { connection.disconnect() }
    }
}

object KiwixOpdsParser {
    fun parse(input:InputStream):List<KiwixCatalogEntry> {
        val factory=DocumentBuilderFactory.newInstance().apply { isNamespaceAware=true }
        val document=factory.newDocumentBuilder().parse(input)
        val entries=document.getElementsByTagNameNS("*","entry")
        return (0 until entries.length).mapNotNull { index ->
            val node=entries.item(index) as? Element ?: return@mapNotNull null
            parseEntry(node)
        }
    }

    private fun parseEntry(entry:Element):KiwixCatalogEntry? {
        val id=text(entry,"id") ?: return null
        val title=text(entry,"title") ?: return null
        val summary=text(entry,"summary") ?: text(entry,"content") ?: ""
        val link=children(entry,"link").firstOrNull {
            val rel=it.getAttribute("rel")
            rel.contains("acquisition") || it.getAttribute("href").endsWith(".zim")
        } ?: return null
        val href=link.getAttribute("href")
        val uri=runCatching { URI(href) }.getOrNull() ?: return null
        if(uri.scheme!="https" || uri.host.isNullOrBlank()) return null
        val checksum=children(entry,"link").firstOrNull { it.getAttribute("href").endsWith(".sha256") }?.getAttribute("href")
        return KiwixCatalogEntry(id,title,summary,link.getAttribute("length").toLongOrNull(),href,checksum)
    }

    private fun text(parent:Element,name:String):String? =
        children(parent,name).firstOrNull()?.textContent?.trim()?.takeIf { it.isNotBlank() }
    private fun children(parent:Element,name:String):List<Element> =
        (0 until parent.childNodes.length).mapNotNull { parent.childNodes.item(it) as? Element }
            .filter { (it.localName ?: it.nodeName.substringAfterLast(':'))==name }
}
