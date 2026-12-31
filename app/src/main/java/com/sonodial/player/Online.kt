package com.sonodial.player

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A radio station or a song from Audius. */
data class Station(
    val id: String, val name: String, val artist: String, val url: String, val art: String, val country: String = "", val kbps: Int = 0,
    val seconds: Int = 0, val downloadable: Boolean = false
) {
    val live get() = id.startsWith(RADIO)

    fun track() = Track(
        id = id.hashCode().toLong() - (1L shl 40), uri = Uri.parse(url), name = id, title = name, artist = artist, album = "", albumId = 0, durationMs = seconds * 1000L,
        addedSec = 0, modifiedSec = 0, size = 0, ext = "", mime = "", folder = "", artUrl = art, live = live, tags = Tags()
    )

    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("artist", artist).put("url", url).put("art", art)
        .put("cc", country).put("br", kbps).put("dur", seconds).put("dl", downloadable)

    companion object {
        const val RADIO = "radio:"
        const val AUDIUS = "aud:"
        fun of(o: JSONObject) = Station(
            o.getString("id"), o.getString("name"), o.optString("artist"), o.getString("url"), o.optString("art"), o.optString("cc"), o.optInt("br"), o.optInt("dur"), o.optBoolean("dl")
        )
    }
}

object Online {
    /** Songs from downloads of Audius live here, so the smart playlists can leave them out. */
    const val FOLDER = "Music/Sonodial Audius/"
    private val RADIO_HOSTS = listOf("https://de1.api.radio-browser.info", "https://at1.api.radio-browser.info", "https://nl1.api.radio-browser.info")
    private const val AUDIUS = "https://api.audius.co"
    private const val APP = "app_name=sonodial"

    /** What is playing from the internet. Kept for the whole process, because the music goes on with the screen closed. */
    private val known = HashMap<String, Pair<Station, Track>>()

    /** Id and percent of the song being downloaded. */
    var downloading by mutableStateOf<Pair<String, Int>?>(null); private set

    fun track(key: String): Track? = known[key]?.second
    fun station(key: String?): Station? = known[key]?.first
    fun remember(s: Station): Track = s.track().also { known[it.key] = s to it }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 9000
        readTimeout = 12_000
        setRequestProperty("User-Agent", "Sonodial/2.0")
    }

    private fun text(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }

    fun picture(url: String, max: Int = 4_000_000): ByteArray? {
        if (!url.startsWith("https://")) return null
        val c = open(url)
        return try {
            if (c.responseCode != 200 || c.contentLength > max) null else c.inputStream.use { it.readBytes() }
        } catch (e: IOException) {
            null
        } finally {
            c.disconnect()
        }
    }

    private fun q(s: String) = URLEncoder.encode(s, "UTF-8")

    suspend fun radio(tag: String, query: String): List<Station> = withContext(Dispatchers.IO) {
        val path = "/json/stations/search?limit=60&hidebroken=true&order=clickcount&reverse=true&is_https=true" +
            (if (tag.isEmpty()) "" else "&tag=${q(tag)}") + if (query.isEmpty()) "" else "&name=${q(query)}"
        var error: IOException? = null
        for (h in RADIO_HOSTS) {
            ensureActive()
            val a = try {
                JSONArray(text(h + path))
            } catch (e: IOException) {
                error = e
                continue
            }
            return@withContext (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { r ->
                val url = r.optString("url_resolved").ifEmpty { r.optString("url") }
                val name = r.optString("name").trim()
                if (!url.startsWith("https://", true) || name.isEmpty()) null
                else Station(Station.RADIO + r.optString("stationuuid"), name, r.optString("tags").split(',').filter { it.isNotBlank() }.take(2).joinToString(", "), url, r.optString("favicon"), r.optString("country"), r.optInt("bitrate"))
            }.distinctBy { it.id }
        }
        throw error ?: IOException()
    }

    suspend fun audius(query: String): List<Station> = withContext(Dispatchers.IO) {
        val a = JSONObject(text(AUDIUS + (if (query.isEmpty()) "/v1/tracks/trending?limit=40&time=week&" else "/v1/tracks/search?limit=40&query=${q(query)}&") + APP)).optJSONArray("data") ?: JSONArray()
        (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optBoolean("is_streamable", true) }.map { t ->
            val art = t.optJSONObject("artwork")
            Station(
                Station.AUDIUS + t.getString("id"), t.optString("title").trim().ifEmpty { "Audius" }, t.optJSONObject("user")?.optString("name").orEmpty().ifEmpty { "Audius" },
                "$AUDIUS/v1/tracks/${t.getString("id")}/stream?$APP", art?.optString("480x480").orEmpty().ifEmpty { art?.optString("150x150").orEmpty() },
                seconds = t.optInt("duration"), downloadable = t.optBoolean("is_downloadable") || t.optBoolean("downloadable")
            )
        }
    }

    private fun coverFile(context: Context, key: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "covers").apply { mkdirs() }, hash)
    }

    fun savedCover(context: Context, t: Track): ByteArray? = if (t.folder != FOLDER) null else coverFile(context, t.key).takeIf { it.exists() }?.readBytes()

    val canDownload get() = Build.VERSION.SDK_INT >= 29

    /** Saves a song that its artist lets people download. It becomes one more song of the phone. */
    suspend fun download(context: Context, s: Station): Boolean {
        if (!canDownload || downloading != null) return false
        downloading = s.id to 0
        return withContext(Dispatchers.IO) {
            val r = context.contentResolver
            var row: Uri? = null
            try {
                val c = open(s.url)
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                val name = "${s.artist} - ${s.name}".replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().take(110)
                row = r.insert(Library.COLLECTION, ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.mp3")
                    put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }) ?: throw IOException()
                val total = c.contentLength.coerceAtLeast(1)
                var size = 0L
                r.openOutputStream(row)!!.use { out ->
                    c.inputStream.use { input ->
                        val b = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(b)
                            if (n < 0) break
                            out.write(b, 0, n)
                            size += n
                            val p = (size * 100 / total).toInt().coerceIn(0, 100)
                            if (p != downloading?.second) downloading = s.id to p
                        }
                    }
                }
                if (size < 10_000) throw IOException()
                val saved = r.query(row, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "$name.mp3"
                val key = "${saved.substringBeforeLast('.')}|$size"
                picture(s.art)?.let { coverFile(context, key).writeBytes(it) }
                withContext(Dispatchers.Main) { Store.edit(key, Edit(s.name, s.artist, "", "", 0, 0)) }
                r.update(row, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                true
            } catch (e: Exception) {
                row?.let { r.delete(it, null, null) }
                if (e is kotlinx.coroutines.CancellationException) throw e
                false
            } finally {
                downloading = null
            }
        }
    }
}
