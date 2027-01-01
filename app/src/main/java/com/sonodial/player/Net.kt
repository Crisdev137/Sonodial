package com.sonodial.player

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The few things the app asks to the internet go through here. */
object Net {
    fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 9000
        readTimeout = 12_000
        setRequestProperty("User-Agent", "Sonodial/2.0 (https://github.com/Crisdev137/Sonodial)")
    }

    /** The answer as text. Null when there is no such page; an exception when nobody answers. */
    fun text(url: String): String? {
        val c = open(url)
        try {
            if (c.responseCode == 404) return null
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    fun post(url: String, form: Map<String, String>): String {
        val c = open(url)
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.outputStream.use { it.write(form.entries.joinToString("&") { (k, v) -> q(k) + "=" + q(v) }.toByteArray()) }
            return (if (c.responseCode >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.readText().orEmpty()
        } finally {
            c.disconnect()
        }
    }

    fun picture(url: String, max: Int = 4_000_000): ByteArray? {
        if (!url.startsWith("https://")) return null
        val c = open(url)
        return try {
            if (c.responseCode != 200 || c.contentLength > max) null else c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    fun q(s: String): String = URLEncoder.encode(s, "UTF-8")
}
