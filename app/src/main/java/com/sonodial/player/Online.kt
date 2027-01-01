package com.sonodial.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** A radio station, a song from Audius or a song from YouTube Music. */
data class Station(
    val id: String, val name: String, val artist: String, val url: String, val art: String, val country: String = "", val kbps: Int = 0,
    val seconds: Int = 0, val downloadable: Boolean = false
) {
    val live get() = id.startsWith(RADIO)
    val source get() = id.substringBefore(':') + ":"

    fun track() = Track(
        id = id.hashCode().toLong() - (1L shl 40), uri = Uri.parse(url), name = id, title = name, artist = artist, album = "", albumId = 0, durationMs = seconds * 1000L,
        addedSec = 0, modifiedSec = 0, size = 0, ext = "", mime = "", folder = "", artUrl = art, live = live, tags = Tags()
    )

    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("artist", artist).put("url", url).put("art", art)
        .put("cc", country).put("br", kbps).put("dur", seconds).put("dl", downloadable)

    companion object {
        const val RADIO = "radio:"
        const val AUDIUS = "aud:"
        const val YOUTUBE = "yt:"
        fun of(o: JSONObject) = Station(
            o.getString("id"), o.getString("name"), o.optString("artist"), o.getString("url"), o.optString("art"), o.optString("cc"), o.optInt("br"), o.optInt("dur"), o.optBoolean("dl")
        )
    }
}

/** A song of Audius saved inside the app. Other apps do not see it, and it goes away with the app. */
data class Download(val station: Station, val size: Long, val addedSec: Long) {
    val key get() = "${station.id}|$size"
}

object Online {
    /** Marks the songs downloaded from Audius: they stay out of Home, the groups and the smart playlists. */
    const val FOLDER = "Audius/"
    private val RADIO_HOSTS = listOf("https://de1.api.radio-browser.info", "https://at1.api.radio-browser.info", "https://nl1.api.radio-browser.info")
    private const val AUDIUS = "https://api.audius.co"
    private val app get() = "app_name=sonodial" + if (Store.audiusKey.isEmpty()) "" else "&api_key=${Net.q(Store.audiusKey)}"

    /** What is playing from the internet. Kept for the whole process, because the music goes on with the screen closed. */
    private val known = HashMap<String, Pair<Station, Track>>()

    /** The song being downloaded and how much of it is here. */
    var downloading by mutableStateOf<Pair<Station, Int>?>(null); private set

    fun track(key: String): Track? = known[key]?.second
    fun station(key: String?): Station? = known[key]?.first
    fun remember(s: Station): Track = s.track().also { known[it.key] = s to it }

    private fun stations(path: String): List<Station> {
        var error: IOException? = null
        for (h in RADIO_HOSTS) {
            val a = try {
                JSONArray(Net.text(h + path) ?: "[]")
            } catch (e: IOException) {
                error = e
                continue
            }
            return (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { r ->
                val url = r.optString("url_resolved").ifEmpty { r.optString("url") }
                val name = r.optString("name").trim()
                if (!url.startsWith("https://", true) || name.isEmpty()) null
                else Station(Station.RADIO + r.optString("stationuuid"), name, r.optString("tags").split(',').filter { it.isNotBlank() }.take(2).joinToString(", "), url, r.optString("favicon"), r.optString("country"), r.optInt("bitrate"))
            }.distinctBy { it.id }
        }
        throw error ?: IOException()
    }

    suspend fun radio(tag: String, query: String): List<Station> = withContext(Dispatchers.IO) {
        stations(
            "/json/stations/search?limit=60&hidebroken=true&order=clickcount&reverse=true&is_https=true" +
                (if (tag.isEmpty()) "" else "&tag=${Net.q(tag)}") + if (query.isEmpty()) "" else "&name=${Net.q(query)}"
        )
    }

    /** With the data saver on, the same station at a lower bitrate if it has one. */
    suspend fun light(context: Context, s: Station): Station = withContext(Dispatchers.IO) {
        if (!s.live || Store.saver == "off" || (s.kbps in 1..Store.saverKbps)) return@withContext s
        if (Store.saver == "auto") {
            val m = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (m.getNetworkCapabilities(m.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) != true) return@withContext s
        }
        try {
            stations("/json/stations/byname/${Net.q(s.name).replace("+", "%20")}?limit=40&hidebroken=true")
                .filter { it.kbps in 24..Store.saverKbps && plain(it.name).startsWith(plain(s.name)) && it.country == s.country }
                .maxByOrNull { it.kbps }?.let { s.copy(url = it.url, kbps = it.kbps) } ?: s
        } catch (e: IOException) {
            s
        }
    }

    suspend fun audius(query: String): List<Station> = withContext(Dispatchers.IO) {
        val a = JSONObject(Net.text(AUDIUS + (if (query.isEmpty()) "/v1/tracks/trending?limit=40&time=week&" else "/v1/tracks/search?limit=40&query=${Net.q(query)}&") + app) ?: "{}").optJSONArray("data") ?: JSONArray()
        (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optBoolean("is_streamable", true) }.map { t ->
            val art = t.optJSONObject("artwork")
            Station(
                Station.AUDIUS + t.getString("id"), t.optString("title").trim().ifEmpty { "Audius" }, t.optJSONObject("user")?.optString("name").orEmpty().ifEmpty { "Audius" },
                "$AUDIUS/v1/tracks/${t.getString("id")}/stream?app_name=sonodial", art?.optString("480x480").orEmpty().ifEmpty { art?.optString("150x150").orEmpty() },
                seconds = t.optInt("duration"), downloadable = t.optBoolean("is_downloadable") || t.optBoolean("downloadable")
            )
        }
    }

    private fun file(context: Context, id: String) = File(File(context.filesDir, "audius").apply { mkdirs() }, id.substringAfter(':') + ".mp3")

    /** The saved songs, as songs of the library. */
    fun saved(context: Context): List<Track> = Store.downloads.mapNotNull { d ->
        val f = file(context, d.station.id)
        if (!f.exists()) null
        else Track(
            id = d.station.id.hashCode().toLong() - (1L shl 42), uri = Uri.fromFile(f), name = d.station.id, title = d.station.name, artist = d.station.artist, album = "", albumId = 0,
            durationMs = d.station.seconds * 1000L, addedSec = d.addedSec, modifiedSec = 0, size = d.size, ext = "mp3", mime = "audio/mpeg", folder = FOLDER, tags = Tags()
        )
    }

    suspend fun download(context: Context, s: Station): Boolean {
        if (downloading != null) return false
        downloading = s to 0
        return withContext(Dispatchers.IO) {
            val f = file(context, s.id)
            val part = File(f.path + ".part")
            try {
                val c = Net.open(s.url)
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                val total = c.contentLength.coerceAtLeast(1)
                var size = 0L
                part.outputStream().use { out ->
                    c.inputStream.use { input ->
                        val b = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val n = input.read(b)
                            if (n < 0) break
                            out.write(b, 0, n)
                            size += n
                            val p = (size * 100 / total).toInt().coerceIn(0, 100)
                            if (p != downloading?.second) downloading = s to p
                        }
                    }
                }
                if (size < 10_000 || !part.renameTo(f)) throw IOException()
                val d = Download(s, size, System.currentTimeMillis() / 1000)
                val cover = try { Net.picture(s.art) } catch (e: IOException) { null }
                if (cover != null) Covers.save(context, listOf(d.key), cover)
                withContext(Dispatchers.Main) { Store.keepDownload(d) }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            } finally {
                part.delete()
                downloading = null
            }
        }
    }

    fun delete(context: Context, t: Track) {
        file(context, t.name).delete()
        Store.forgetDownload(t.name)
    }
}
