package com.sonodial.player

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Photos of artists (Deezer) and what Wikipedia says about them. Everything is asked once and kept on the phone. */
object Info {
    private val photos = LruCache<String, ImageBitmap>(40)
    private val gate = Semaphore(2)

    /** When nobody answers, the app stops asking until it is opened again, so the battery is not wasted. */
    private var quiet = false
    private const val MONTH = 30L * 86_400_000

    private fun file(context: Context, kind: String, name: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(plain(name).toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "info").apply { mkdirs() }, "$kind-$hash")
    }

    /** An empty file means "asked, and there is nothing". That answer is asked again after a month. */
    private fun fresh(f: File) = f.exists() && (f.length() > 0 || System.currentTimeMillis() - f.lastModified() < MONTH)

    fun cachedPhoto(name: String): ImageBitmap? = photos.get(plain(name))

    suspend fun photo(context: Context, name: String): ImageBitmap? {
        cachedPhoto(name)?.let { return it }
        return withContext(Dispatchers.IO) {
            val f = file(context, "photo", name)
            if (!fresh(f)) {
                if (quiet || !Store.autoInfo) return@withContext null
                gate.withPermit {
                    if (!fresh(f)) try {
                        val data = JSONObject(Net.text("https://api.deezer.com/search/artist?limit=5&q=" + Net.q(name)) ?: "{}").optJSONArray("data")
                        val hit = (0 until (data?.length() ?: 0)).map { data!!.getJSONObject(it) }.firstOrNull { plain(it.optString("name")) == plain(name) }
                        // Artists without a photo get an empty picture from Deezer: its address has no id.
                        val url = hit?.optString("picture_xl").orEmpty()
                        f.writeBytes(if (url.isEmpty() || "/artist//" in url) ByteArray(0) else Net.picture(url) ?: ByteArray(0))
                    } catch (e: IOException) {
                        quiet = true
                    }
                }
            }
            if (!f.exists() || f.length() == 0L) null
            else BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()?.also { photos.put(plain(name), it) }
        }
    }

    private val MUSIC = Regex(
        "m[uú]sic|singer|cantante|rapper|rapero|\\bdj\\b|disc jockey|producer|productor|\\bband\\b|banda|grupo|group|\\bduo\\b|d[uú]o|compositor|songwriter|cantor|chanteu|s[aä]nger|musiker|cantautor|beatmaker",
        RegexOption.IGNORE_CASE
    )
    private val ALBUM = Regex("album|[aá]lbum|\\bep\\b|extended play|mixtape|sencillo|single|disco|soundtrack|banda sonora", RegexOption.IGNORE_CASE)
    private val EXTRA = Regex("\\s*[(\\[][^)\\]]*[)\\]]")
    private val OTHER = Regex("[^a-z0-9]+")
    private fun short(s: String) = plain(s).replace(EXTRA, "").replace(OTHER, " ").trim()

    private fun wiki(lang: String, query: String, name: String, kind: Regex): String {
        val pages = JSONObject(Net.text("https://$lang.wikipedia.org/w/rest.php/v1/search/page?limit=8&q=" + Net.q(query)) ?: "{}").optJSONArray("pages") ?: return ""
        val want = short(name)
        if (want.isEmpty()) return ""
        val hit = (0 until pages.length()).map { pages.getJSONObject(it) }.firstOrNull { p ->
            val t = short(p.optString("title"))
            (t == want || t.startsWith("$want ")) && kind.containsMatchIn(p.optString("description"))
        } ?: return ""
        val s = JSONObject(Net.text("https://$lang.wikipedia.org/api/rest_v1/page/summary/" + Net.q(hit.getString("key")).replace("+", "%20")) ?: "{}")
        return if (s.optString("type") == "disambiguation") "" else s.optString("extract")
    }

    /** Null when nobody answered. */
    suspend fun about(context: Context, name: String, artist: String?, lang: String): String? = withContext(Dispatchers.IO) {
        val f = file(context, if (artist == null) "bio-$lang" else "album-$lang", if (artist == null) name else "$artist|$name")
        if (fresh(f)) return@withContext f.readText()
        if (quiet || !Store.autoInfo) return@withContext null
        gate.withPermit {
            try {
                val kind = if (artist == null) MUSIC else ALBUM
                val query = if (artist == null) name else "$name $artist"
                val text = wiki(lang, query, name, kind).ifEmpty { if (lang == "en") "" else wiki("en", query, name, kind) }
                f.writeText(text)
                text
            } catch (e: IOException) {
                quiet = true
                null
            }
        }
    }

    class Cover(val picture: ByteArray?, val answered: Boolean)

    suspend fun albumCover(artist: String, album: String): Cover = withContext(Dispatchers.IO) {
        try {
            val data = JSONObject(Net.text("https://api.deezer.com/search/album?limit=10&q=" + Net.q("artist:\"$artist\" album:\"$album\"")) ?: "{}").optJSONArray("data")
            val hit = (0 until (data?.length() ?: 0)).map { data!!.getJSONObject(it) }.firstOrNull {
                val a = short(it.optJSONObject("artist")?.optString("name").orEmpty())
                short(it.optString("title")) == short(album) && a.isNotEmpty() && (a in short(artist) || short(artist) in a)
            }
            Cover(hit?.optString("cover_xl")?.let { Net.picture(it) }, true)
        } catch (e: IOException) {
            Cover(null, false)
        }
    }
}
