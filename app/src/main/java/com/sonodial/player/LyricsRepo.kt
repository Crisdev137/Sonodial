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

    fun save(context: Context, key: String, text: String) = writeSafely(file(context, key), text)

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
