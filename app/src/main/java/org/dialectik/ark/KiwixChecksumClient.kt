package org.dialectik.ark

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

object KiwixChecksumClient {
    private val sha256=Regex("\\b[a-fA-F0-9]{64}\\b")

    fun fetch(url:String):String {
        val uri=URI(url)
        require(uri.scheme=="https" && !uri.host.isNullOrBlank()) { "Checksum source must use HTTPS." }
        val connection=(URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout=15_000; readTimeout=30_000; instanceFollowRedirects=false
        }
        try {
            require(connection.responseCode==200) { "Checksum source returned HTTP "+connection.responseCode }
            val text=connection.inputStream.bufferedReader().use { it.readText() }
            return parse(text)
        } finally { connection.disconnect() }
    }

    fun parse(text:String):String =
        sha256.find(text)?.value?.lowercase() ?: error("No SHA-256 value was found.")
}
