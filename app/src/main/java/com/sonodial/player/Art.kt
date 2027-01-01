package com.sonodial.player

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Cover, its blurred copy (made once, so scrolling and opening cost nothing) and the accent colour. */
@Immutable
class Cover(val image: ImageBitmap?, val blurred: ImageBitmap?, val accent: Int, val brightness: Float)

object Art {
    private const val THUMB = 192
    private const val CARD = 480
    private val thumbs = object : LruCache<Long, ImageBitmap>((Runtime.getRuntime().maxMemory() / 1024 / 5).toInt().coerceIn(16 * 1024, 64 * 1024)) {
        override fun sizeOf(key: Long, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }
    private val covers = LruCache<Long, Cover>(8)
    private val missing = HashSet<Long>()
    private val gate = Semaphore(4)

    private fun slot(t: Track, card: Boolean) = t.id * 2 + if (card) 1 else 0
    fun cachedThumb(t: Track, card: Boolean): ImageBitmap? = thumbs.get(slot(t, card))
    fun hasNone(t: Track): Boolean = synchronized(missing) { t.id in missing }
    fun cachedCover(t: Track): Cover? = covers.get(t.id)

    fun albumUri(t: Track): Uri = if (t.folder == Online.FOLDER) Uri.EMPTY else ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), t.artId)

    /** Changes when a cover changes, so the screens ask for it again. */
    var version by mutableIntStateOf(0); private set

    fun clear() {
        version++
        thumbs.evictAll()
        covers.evictAll()
        synchronized(missing) { missing.clear() }
    }

    suspend fun thumb(context: Context, t: Track, card: Boolean): ImageBitmap? {
        thumbs.get(slot(t, card))?.let { return it }
        if (hasNone(t)) return null
        return withContext(Dispatchers.IO) {
            gate.withPermit {
                val px = if (card) CARD else THUMB
                val b = (if (t.online) online(t, px) else own(context, t, px) ?: small(context, t, px) ?: embedded(context, t, px))?.asImageBitmap()
                if (b != null) thumbs.put(slot(t, card), b) else synchronized(missing) { missing.add(t.id) }
                b
            }
        }
    }

    suspend fun cover(context: Context, t: Track): Cover {
        covers.get(t.id)?.let { return it }
        return withContext(Dispatchers.IO) {
            val b = if (t.online) online(t, 720) else own(context, t, 720) ?: embedded(context, t, 720) ?: small(context, t, 800)
            val c = if (b == null) intArrayOf(paletteFor(t.title).toInt()).let { Cover(null, null, accentOf(it), brightness(it)) } else make(b)
            covers.put(t.id, c)
            c
        }
    }

    private fun small(context: Context, t: Track, px: Int): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 29) context.contentResolver.loadThumbnail(t.uri, Size(px, px), null)
        else context.contentResolver.openInputStream(albumUri(t))?.use { it.readBytes() }?.let { decode(it, px) }
    } catch (e: Exception) {
        null
    }

    private fun own(context: Context, t: Track, px: Int): Bitmap? = Covers.file(context, t)?.let { decode(it.readBytes(), px) }

    private fun online(t: Track, px: Int): Bitmap? = try {
        Net.picture(t.artUrl)?.let { decode(it, px) }
    } catch (e: Exception) {
        null
    }

    private fun embedded(context: Context, t: Track, px: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, t.uri)
            r.embeddedPicture?.let { decode(it, px) }
        } catch (e: Exception) {
            null
        } finally {
            try {
                r.release()
            } catch (e: Exception) {
            }
        }
    }

    private fun decode(data: ByteArray, px: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= px) sample *= 2
        return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun make(source: Bitmap): Cover {
        val b = if (Build.VERSION.SDK_INT >= 26 && source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: source
        } else source
        val n = 32
        val mini = Bitmap.createScaledBitmap(b, n, n, true)
        val px = IntArray(n * n)
        mini.getPixels(px, 0, n, 0, 0, n, n)
        val accent = accentOf(px)
        repeat(3) { boxBlur(px, n, 3) }
        val soft = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
        return Cover(b.asImageBitmap(), soft.asImageBitmap(), accent, brightness(px))
    }

    private fun boxBlur(px: IntArray, n: Int, radius: Int) {
        val tmp = IntArray(px.size)
        fun pass(from: IntArray, to: IntArray, at: (Int, Int) -> Int) {
            for (a in 0 until n) for (i in 0 until n) {
                var r = 0
                var g = 0
                var b = 0
                for (k in -radius..radius) {
                    val p = from[at(a, (i + k).coerceIn(0, n - 1))]
                    r += p shr 16 and 255
                    g += p shr 8 and 255
                    b += p and 255
                }
                val d = radius * 2 + 1
                to[at(a, i)] = (255 shl 24) or (r / d shl 16) or (g / d shl 8) or (b / d)
            }
        }
        pass(px, tmp) { row, i -> row * n + i }
        pass(tmp, px) { col, i -> i * n + col }
    }
}
