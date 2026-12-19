package org.dialectik.ark

import java.net.HttpURLConnection
import java.net.URI

object KiwixChecksumClient {
    private val sha256=Regex("\\b[a-fA-F0-9]{64}\\b")

    fun fetch(url:String):String {
        var current=URI(url)
        repeat(5) {
            require(current.scheme=="https" && !current.host.isNullOrBlank()) { "Checksum source must use HTTPS." }
            val connection=(current.toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout=15_000; readTimeout=30_000; instanceFollowRedirects=false
            }
            try {
                when(val code=connection.responseCode) {
                    200 -> {
                        val text=connection.inputStream.bufferedReader().use { it.readText() }
                        return parse(text)
                    }
                    301,302,303,307,308 -> current=current.resolve(
                        connection.getHeaderField("Location") ?: error("Checksum redirect was missing its destination.")
                    )
                    else -> error("Checksum source returned HTTP "+code)
                }
            } finally { connection.disconnect() }
        }
        error("Too many checksum redirects.")
    }

    fun parse(text:String):String =
        sha256.find(text)?.value?.lowercase() ?: error("No SHA-256 value was found.")
}
