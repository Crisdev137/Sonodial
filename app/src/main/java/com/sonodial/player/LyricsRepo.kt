package com.sonodial.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Lyrics saved with the song, the ones inside the file, or the ones from LRCLIB, in that order. */
object LyricsRepo {
    sealed interface Result
    class Found(val lyrics: Lyrics) : Result
    data object None : Result

    /** The service did not answer: do not keep trying by itself. */
    data object NoAnswer : Result

    private fun file(context: Context, key: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "lyrics").apply { mkdirs() }, hash)
    }

    fun save(context: Context, key: String, text: String) {
        val f = file(context, key)
        // The translations belong to the old lyrics.
        f.parentFile?.listFiles { x -> x.name.startsWith(f.name + "-") }?.forEach { it.delete() }
        writeSafely(f, text)
    }

    suspend fun text(context: Context, t: Track): String = withContext(Dispatchers.IO) {
        val f = file(context, t.key)
        if (f.exists()) f.readText() else Library.tagsOf(context, t)?.lyrics.orEmpty()
    }

    private fun ask(text: String, language: String): String {
        val o = org.json.JSONObject(Net.text("https://api.mymemory.translated.net/get?q=${Net.q(text)}&langpair=autodetect%7C$language") ?: "{}")
        if (o.optInt("responseStatus") != 200) throw java.io.IOException(o.optString("responseDetails"))
        return o.getJSONObject("responseData").optString("translatedText")
    }

    /** One line for each line of the lyrics. Null when the service does not answer. */
    suspend fun translate(context: Context, t: Track, l: Lyrics, language: String): List<String>? = withContext(Dispatchers.IO) {
        val kept = File(file(context, t.key).path + "-" + language)
        if (kept.exists()) kept.readText().split('\n').let { if (it.size == l.lines.size) return@withContext it }
        val out = Array(l.lines.size) { "" }
        try {
            // The service takes short texts, so the lines go in groups.
            val groups = ArrayList<MutableList<Int>>()
            var size = 0
            l.lines.forEachIndexed { i, x ->
                if (x.text.isBlank()) return@forEachIndexed
                if (groups.isEmpty() || size + x.text.length > 420) {
                    groups += mutableListOf<Int>()
                    size = 0
                }
                groups.last() += i
                size += x.text.length + 1
            }
            for (g in groups) {
                val lines = ask(g.joinToString("\n") { l.lines[it].text }, language).split('\n')
                if (lines.size == g.size) g.forEachIndexed { k, i -> out[i] = lines[k].trim() }
                else for (i in g) out[i] = ask(l.lines[i].text, language).trim()
            }
        } catch (e: java.io.IOException) {
            android.util.Log.w("Sonodial", "translate", e)
            return@withContext null
        }
        val list = out.mapIndexed { i, s -> if (plain(s) == plain(l.lines[i].text)) "" else s.replace('\n', ' ') }
        writeSafely(kept, list.joinToString("\n"))
        list
    }

    suspend fun local(context: Context, t: Track): Lyrics? = withContext(Dispatchers.IO) {
        val f = file(context, t.key)
        val text = if (f.exists()) f.readText() else Library.tagsOf(context, t)?.lyrics.orEmpty()
        if (text.isBlank()) null else parseLyrics(text)
    }

    fun online(context: Context): Boolean {
        val m = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return m.getNetworkCapabilities(m.activeNetwork ?: return false)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    suspend fun search(context: Context, t: Track): Result = withContext(Dispatchers.IO) {
        try {
            val q = "track_name=" + URLEncoder.encode(t.title, "UTF-8") +
                (if (t.mainArtist.isEmpty()) "" else "&artist_name=" + URLEncoder.encode(t.mainArtist, "UTF-8"))
            val c = URL("https://lrclib.net/api/search?$q").openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 10_000
            c.setRequestProperty("User-Agent", "Sonodial (https://github.com/Crisdev137/Sonodial)")
            if (c.responseCode != 200) return@withContext NoAnswer
            val a = JSONArray(c.inputStream.bufferedReader().readText())
            val best = (0 until a.length()).map { a.getJSONObject(it) }
                .mapNotNull { o ->
                    val text = listOf("syncedLyrics", "plainLyrics").firstNotNullOfOrNull { k -> if (o.isNull(k)) null else o.getString(k).ifBlank { null } }
                    text?.let { it to abs(o.optDouble("duration", 0.0) - t.durationMs / 1000.0) }
                }.minByOrNull { it.second } ?: return@withContext None
            save(context, t.key, best.first)
            Found(parseLyrics(best.first))
        } catch (e: Exception) {
            NoAnswer
        }
    }
}
