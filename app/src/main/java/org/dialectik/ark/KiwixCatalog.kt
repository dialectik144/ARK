package org.dialectik.ark

import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

data class KiwixCatalogEntry(
    val id:String,
    val title:String,
    val summary:String,
    val bytes:Long?,
    val downloadUrl:String,
    val checksumUrl:String?,
    val metalinkUrl:String? = null,
    val expectedSha256:String? = null,
    val packageId:String = "kiwix.wikipedia.en",
    val bytesExact:Boolean = false
)

object KiwixCatalogClient {
    private const val CATALOGUE = "https://opds.library.kiwix.org/catalog/v2/entries"

    fun wikipediaEnglish():List<KiwixCatalogEntry> = english("wikipedia")

    fun english(category:String):List<KiwixCatalogEntry> = entries(category,"eng")

    /** Lists real downloadable editions for any supported Kiwix category and language. */
    fun entries(category:String,language:String="eng",count:Int=48):List<KiwixCatalogEntry> {
        require(category.matches(Regex("[a-z_]+"))) { "Unsupported knowledge category." }
        require(language.matches(Regex("[a-z]{3}"))) { "Use a three-letter language code." }
        require(count in 1..100) { "Catalogue count is outside the supported range." }
        return fetch("$CATALOGUE?count=$count&lang=$language&category=$category") { KiwixOpdsParser.parse(it) }
    }

    // The OPDS acquisition link may identify a Metalink descriptor, not the ZIM.
    // Resolve its publisher metadata before presenting the download confirmation.
    fun resolveDownload(entry:KiwixCatalogEntry):KiwixCatalogEntry {
        val metadata=entry.metalinkUrl ?: return entry
        val filename=URI(entry.downloadUrl).path.substringAfterLast('/')
        val info=fetch(metadata) { KiwixMetalinkParser.parse(it,filename) }
        require(kiwixCatalogueSizeMatches(entry.bytes,info.bytes)) { "Kiwix download size does not match its catalogue." }
        // Prefer the provider's geo-balanced direct address; its mirror redirect can
        // choose a working location. The Metalink mirror is a fallback only.
        val downloadUrl=entry.downloadUrl.takeIf { URI(it).path.endsWith(".zim") } ?: info.downloadUrl ?: entry.downloadUrl
        return entry.copy(bytes=info.bytes,bytesExact=true,expectedSha256=info.sha256,metalinkUrl=null,
            downloadUrl=downloadUrl,
            checksumUrl=entry.checksumUrl ?: if(info.sha256==null && URI(entry.downloadUrl).host.endsWith(".kiwix.org"))
                entry.downloadUrl+".sha256" else null)
    }

    private fun <T> fetch(url:String,read:(InputStream)->T):T {
        var current=URI(url)
        repeat(5) {
            require(current.scheme=="https" && !current.host.isNullOrBlank()) { "Kiwix metadata must use HTTPS." }
            val connection=(current.toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout=15_000; readTimeout=30_000; instanceFollowRedirects=false
                setRequestProperty("Accept","application/atom+xml, application/metalink4+xml, application/xml;q=0.9")
            }
            try {
                when(val code=connection.responseCode) {
                    200 -> return connection.inputStream.use(read)
                    301,302,303,307,308 -> current=current.resolve(connection.getHeaderField("Location")
                        ?: error("Kiwix redirect was missing its destination."))
                    else -> error("Kiwix returned HTTP "+code)
                }
            } finally { connection.disconnect() }
        }
        error("Too many Kiwix catalogue redirects.")
    }
}

// OPDS advertises a catalogue estimate in KiB; the exact file length comes
// from the selected Metalink descriptor. Only a sub-KiB rounding discrepancy
// is accepted, and all subsequent download checks use the exact length.
internal fun kiwixCatalogueSizeMatches(estimate:Long?,exact:Long):Boolean =
    exact>0 && (estimate==null || estimate==exact ||
        (estimate>0 && estimate%1024L==0L &&
            kotlin.math.abs(estimate-exact)<1024L))

private fun parseXml(input:InputStream):Element {
    // Both feeds are UTF-8 XML. Limit metadata size; neither format requires a DTD.
    val bytes=java.io.ByteArrayOutputStream()
    val buffer=ByteArray(8192)
    while(true) {
        val count=input.read(buffer)
        if(count<0) break
        require(bytes.size()+count<=4*1024*1024) { "Kiwix metadata exceeds the size limit." }
        bytes.write(buffer,0,count)
    }
    val text=Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString()
    require(!text.contains("<!DOCTYPE",true)) { "Unexpected XML document type." }
    val factory=DocumentBuilderFactory.newInstance().apply { isNamespaceAware=true }
    return factory.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(text))).documentElement
}

private fun children(parent:Element,name:String):List<Element> =
    (0 until parent.childNodes.length).mapNotNull { parent.childNodes.item(it) as? Element }
        .filter { (it.localName ?: it.nodeName.substringAfterLast(':'))==name }

private fun text(parent:Element,name:String):String? =
    children(parent,name).firstOrNull()?.textContent?.trim()?.takeIf { it.isNotBlank() }

object KiwixOpdsParser {
    fun parse(input:InputStream):List<KiwixCatalogEntry> =
        children(parseXml(input),"entry").mapNotNull(::parseEntry)

    private fun parseEntry(entry:Element):KiwixCatalogEntry? {
        val id=text(entry,"id") ?: return null
        val title=text(entry,"title") ?: return null
        val summary=text(entry,"summary") ?: text(entry,"content") ?: ""
        val links=children(entry,"link")
        val acquisition=links.mapNotNull { link ->
            val uri=downloadUri(link.getAttribute("href")) ?: return@mapNotNull null
            if(uri.path.endsWith(".zim") || uri.path.endsWith(".zim.meta4")) link to uri else null
        }.firstOrNull() ?: return null
        val (link,uri)=acquisition
        val metalink=uri.path.endsWith(".zim.meta4")
        val direct=if(metalink) URI(uri.scheme,uri.authority,uri.path.removeSuffix(".meta4"),null,null) else uri
        val checksum=links.mapNotNull { downloadUri(it.getAttribute("href")) }
            .firstOrNull { it.path==direct.path+".sha256" && it.host==direct.host }?.toString()
        // OPDS may advertise a direct .zim link instead of its .zim.meta4
        // descriptor. On Kiwix hosts the descriptor exists beside the file
        // and carries the exact size + publisher SHA-256; resolve it before
        // presenting download confirmation so packs verify against the
        // publisher record instead of downloading unverified.
        val metalinkUrl=when {
            metalink -> uri.toString()
            direct.host?.endsWith(".kiwix.org") == true -> direct.toString()+".meta4"
            else -> null
        }
        // Kiwix reuses <name> across flavours and dates (for example
        // wikipedia_en_all nopic/maxi). The exact archive filename uniquely
        // identifies the edition, flavour and snapshot being installed.
        val filenameStem=direct.path.substringAfterLast('/').removeSuffix(".zim")
        val edition=filenameStem.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,100}")) }
            ?: text(entry,"name")?.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,100}")) }
            ?: return null
        return KiwixCatalogEntry(id,title,summary,link.getAttribute("length").toLongOrNull()?.takeIf { it>0 },
            direct.toString(),checksum,metalinkUrl,
            packageId=KnowledgeIdentity.kiwixPackageIdForEdition(edition))
    }

    private fun downloadUri(href:String):URI? {
        val uri=runCatching { URI(href) }.getOrNull() ?: return null
        if(uri.host.isNullOrBlank() || uri.path.isNullOrBlank() || uri.userInfo!=null) return null
        if(uri.scheme=="https") return uri
        if(uri.scheme=="http" && (uri.host=="download.kiwix.org" || uri.host.endsWith(".download.kiwix.org")))
            return URI("https",uri.authority,uri.path,uri.query,null)
        return null
    }
}

internal data class KiwixMetalinkInfo(val bytes:Long,val sha256:String?,val downloadUrl:String?)

internal object KiwixMetalinkParser {
    fun parse(input:InputStream,filename:String):KiwixMetalinkInfo {
        val files=children(parseXml(input),"file")
        val file=files.singleOrNull { it.getAttribute("name")==filename }
            ?: error("Kiwix metadata does not identify the selected knowledge file.")
        val bytes=text(file,"size")?.toLongOrNull()?.takeIf { it>0 } ?: error("Kiwix file size is unavailable.")
        val hashes=children(file,"hash").filter { it.getAttribute("type").lowercase() in setOf("sha-256","sha256") }
            .map { it.textContent.trim().lowercase() }.distinct()
        require(hashes.size<=1 && hashes.all { it.matches(Regex("[0-9a-f]{64}")) }) { "Kiwix SHA-256 metadata is invalid." }
        val mirrors=children(file,"url").sortedBy { it.getAttribute("priority").toIntOrNull() ?: Int.MAX_VALUE }
            .mapNotNull { runCatching { URI(it.textContent.trim()) }.getOrNull() }
            .filter { it.scheme=="https" && !it.host.isNullOrBlank() && it.userInfo==null && it.path?.substringAfterLast('/')==filename }
        return KiwixMetalinkInfo(bytes,hashes.singleOrNull(),mirrors.firstOrNull()?.toString())
    }
}
