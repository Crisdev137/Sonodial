package com.sonodial.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.json.JSONArray
import org.json.JSONObject

/** Finds the music that is already on the phone. Android keeps this index up to date by itself. */
object Library {
    val COLLECTION: Uri =
        if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    @Suppress("DEPRECATION")
    private val folderColumn =
        if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH else MediaStore.MediaColumns.DATA

    /** The songs as they are shown now, for the player that runs on its own. */
    @Volatile
    var byKey: Map<String, Track> = emptyMap()

    private var cache: HashMap<Long, Pair<String, Tags>>? = null

    suspend fun scan(context: Context, filter: Boolean): List<Track> = withContext(Dispatchers.IO) {
        val known = cache ?: load(context).also { cache = it }
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE, folderColumn, MediaStore.Audio.Media.DATE_MODIFIED
        )
        val out = ArrayList<Track>()
        context.contentResolver.query(COLLECTION, columns, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null)?.use { c ->
            while (c.moveToNext()) {
                val file = c.getString(8).orEmpty()
                val duration = c.getLong(5)
                val path = c.getString(10).orEmpty()
                val folder = if (Build.VERSION.SDK_INT >= 29) path else path.substringBeforeLast('/', "") + "/"
                if (filter && !looksLikeMusic(folder, file, duration)) continue
                val id = c.getLong(0)
                val name = file.substringBeforeLast('.')
                val size = c.getLong(7)
                val modified = c.getLong(11)
                out += Track(
                    id = id,
                    uri = ContentUris.withAppendedId(COLLECTION, id),
                    name = name,
                    title = clean(c.getString(1)).ifEmpty { name },
                    artist = clean(c.getString(2)),
                    // Files without an album get the name of their folder from Android: that is not an album.
                    album = clean(c.getString(3)).takeIf { it != folder.trimEnd('/').substringAfterLast('/') }.orEmpty(),
                    albumId = c.getLong(4),
                    durationMs = duration,
                    addedSec = c.getLong(6),
                    modifiedSec = modified,
                    size = size,
                    ext = file.substringAfterLast('.', ""),
                    mime = c.getString(9).orEmpty(),
                    folder = folder,
                    tags = known[id]?.takeIf { it.first == "$size:$modified" }?.second
                )
            }
        }
        out += Online.saved(context)
        out.sortedWith(compareBy<Track> { plain(it.title) }.thenBy { it.id })
    }

    /** Reads genre, BPM and the rest once per file, and remembers it. */
    suspend fun index(context: Context, tracks: List<Track>, onProgress: suspend (List<Track>) -> Unit) = withContext(Dispatchers.IO) {
        val pending = tracks.count { it.tags == null }
        if (pending == 0) return@withContext
        val all = tracks.toMutableList()
        val known = cache ?: HashMap<Long, Pair<String, Tags>>().also { cache = it }
        var n = 0
        for (i in all.indices) {
            val t = all[i]
            if (t.tags != null) continue
            val tags = (tagsOf(context, t) ?: Tags()).copy(lyrics = "")
            all[i] = t.copy(tags = tags)
            known[t.id] = "${t.size}:${t.modifiedSec}" to tags
            if (++n % 300 == 0) {
                val copy = all.toList()
                withContext(Dispatchers.Main) { onProgress(copy) }
            }
            yield()
        }
        known.keys.retainAll(all.mapTo(HashSet()) { it.id })
        save(context, known)
        withContext(Dispatchers.Main) { onProgress(all) }
    }

    fun tagsOf(context: Context, t: Track): Tags? = try {
        context.contentResolver.openFileDescriptor(t.uri, "r")?.use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use { ch ->
                readTags(object : Source {
                    override val size = ch.size()
                    override fun read(at: Long, count: Int): ByteArray {
                        val b = ByteBuffer.allocate(count)
                        while (b.hasRemaining()) if (ch.read(b, at + b.position()) < 0) break
                        return if (b.hasRemaining()) b.array().copyOf(b.position()) else b.array()
                    }
                })
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun clean(s: String?) = s?.trim()?.takeIf { it != MediaStore.UNKNOWN_STRING }.orEmpty()

    private fun file(context: Context) = File(context.filesDir, "tags.json")

    private fun load(context: Context): HashMap<Long, Pair<String, Tags>> {
        val out = HashMap<Long, Pair<String, Tags>>()
        try {
            val o = JSONObject(file(context).readText())
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                out[k.toLong()] = a.getString(0) to Tags(
                    a.getString(1), a.getInt(2), a.getInt(3), a.getInt(4), a.getInt(5), a.getInt(6), a.getInt(7), a.getInt(8), a.getString(9)
                )
            }
        } catch (e: Exception) {
            out.clear()
        }
        return out
    }

    private fun save(context: Context, all: Map<Long, Pair<String, Tags>>) {
        val o = JSONObject()
        for ((id, v) in all) {
            val t = v.second
            o.put(id.toString(), JSONArray(listOf(v.first, t.genre, t.bpm, t.year, t.track, t.tracks, t.disc, t.bits, t.rate, t.release)))
        }
        writeSafely(file(context), o.toString())
    }
}

/** Never leaves a half written file behind if the phone turns off. */
fun writeSafely(file: File, text: String) {
    val tmp = File(file.path + ".tmp")
    tmp.writeText(text)
    if (!tmp.renameTo(file)) {
        file.writeText(text)
        tmp.delete()
    }
}
