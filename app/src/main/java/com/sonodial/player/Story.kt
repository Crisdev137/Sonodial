package com.sonodial.player

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What goes in the picture: a song, an album or an artist; with [lines], a piece of its lyrics. */
class Story(val title: String, val artist: String, val track: Track, val lines: List<String> = emptyList())

private val STYLES = listOf(R.string.style_solid, R.string.style_light, R.string.style_gradient, R.string.style_cover, R.string.style_blur)

object StoryMaker {
    private const val W = 1080
    private const val K = W / 280f

    private fun hsl(h: Float, s: Float, l: Float) = fromHsl(Hsl((h % 360 + 360) % 360, s.coerceIn(0f, 1f), l))

    /** Draws the card and, for a story, its background. */
    fun draw(context: Context, s: Story, cover: Cover, style: Int, full: Boolean): Bitmap {
        val song = s.lines.isEmpty()
        val top = style == 3 || song
        val heavy = ResourcesCompat.getFont(context, R.font.figtree_600)
        val medium = ResourcesCompat.getFont(context, R.font.figtree_500)
        val base = toHsl(cover.accent)
        val h = base.h
        val sat = base.s
        val size = (if (song) 22 else if (top) 17 else 19) * K
        val line = size * 1.2f
        val big = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = heavy; textSize = size; letterSpacing = -.02f }
        val pad = (if (top) 20 else 22) * K
        val width = W - 2 * pad - if (top) 12 * K else 0f
        var rows = (if (song) listOf(s.title) else s.lines).flatMap { wrap(big, it, width) }
        if (song && rows.size > 2) rows = listOf(rows[0], TextUtils.ellipsize(rows.drop(1).joinToString(" "), big, width, TextUtils.TruncateAt.END).toString())
        val foot = 42 * K
        val image = W - 28 * K
        val first = if (top) 14 * K + image + 18 * K + size else 24 * K + size * .92f
        val height = (if (top) first - size + rows.size * line + (if (!song) 18 * K + foot + 20 * K else if (s.artist.isEmpty()) 22 * K else 50 * K)
        else 24 * K + rows.size * line + 26 * K + foot + 22 * K).toInt()
        val card = Bitmap.createBitmap(W, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(card)
        when (style) {
            0 -> c.drawColor(hsl(h, minOf(sat, .7f), .3f))
            1 -> c.drawColor(hsl(h, minOf(sat * .8f, .55f), .92f))
            2 -> glow(c, W.toFloat(), height.toFloat(), h, sat)
            3 -> c.drawColor(hsl(h, minOf(sat * .7f, .45f), .14f))
            else -> if (!blur(c, cover, W, height, 0x73)) glow(c, W.toFloat(), height.toFloat(), h, sat)
        }
        val ink = if (style == 1) hsl(h, minOf(sat, .5f), .09f) else -1
        if (top) picture(c, cover, s.title, 14 * K, 14 * K, image)
        val x = if (top) pad + 6 * K else pad
        big.color = ink
        rows.forEachIndexed { i, t -> c.drawText(t, x, first + i * line, big) }
        val end = first - size + rows.size * line
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = medium; color = ink; alpha = 180 }
        fun cut(t: String, p: TextPaint, w: Float) = TextUtils.ellipsize(t, p, w, TextUtils.TruncateAt.END).toString()
        if (song) {
            small.textSize = 14 * K
            c.drawText(cut(s.artist, small, W - x - pad), x, end + 24 * K, small)
        } else {
            val y = end + (if (top) 18 else 26) * K
            if (!top) picture(c, cover, s.title, pad, y, foot)
            val tx = if (top) x else pad + foot + 11 * K
            val ty = if (top) y + 13 * K else y + foot / 2 - 3 * K
            val name = TextPaint(big).apply { textSize = 13 * K; letterSpacing = 0f }
            c.drawText(cut(s.title, name, W - tx - pad), tx, ty, name)
            small.textSize = 11.5f * K
            c.drawText(cut(s.artist, small, W - tx - pad), tx, ty + 16 * K, small)
        }
        if (!full) return card
        val out = Bitmap.createBitmap(W, 1920, Bitmap.Config.ARGB_8888)
        val o = Canvas(out)
        if (!blur(o, cover, W, 1920, 0x73)) glow(o, W.toFloat(), 1920f, h, sat)
        val scale = minOf(W * .68f / W, 1920 * .7f / height)
        val cw = W * scale
        val ch = height * scale
        val r = RectF((W - cw) / 2, (1920 - ch) / 2, (W + cw) / 2, (1920 + ch) / 2)
        val round = 31 * scale
        o.drawRoundRect(r, round, round, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hsl(h, sat, .1f); setShadowLayer(80f, 0f, 28f, 0x80000000.toInt()) })
        o.clipPath(Path().apply { addRoundRect(r, round, round, Path.Direction.CW) })
        o.drawBitmap(card, null, r, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    private fun wrap(p: TextPaint, text: String, w: Float): List<String> {
        val out = ArrayList<String>()
        var line = ""
        for (word in text.split(' ')) {
            val t = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(t) > w && line.isNotEmpty()) {
                out += line
                line = word
            } else line = t
        }
        return out + line
    }

    private fun blur(c: Canvas, cover: Cover, w: Int, h: Int, dark: Int): Boolean {
        val b = cover.blurred?.asAndroidBitmap() ?: return false
        // The middle of the cover, with the shape of the card.
        val part = if (w < h) Rect((b.width * (1 - w / h.toFloat()) / 2).toInt(), 0, (b.width * (1 + w / h.toFloat()) / 2).toInt(), b.height) else null
        c.drawBitmap(b, part, RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
        c.drawColor(dark shl 24)
        return true
    }

    private fun glow(c: Canvas, w: Float, h: Float, hue: Float, sat: Float) {
        c.drawColor(hsl(hue, minOf(sat * .7f, .5f), .1f))
        for ((x, y, d) in listOf(Triple(0f, 0f, 0f), Triple(w * 1.05f, h * .45f, 25f), Triple(w * .1f, h * 1.05f, 345f))) {
            val color = hsl(hue + d, minOf(sat, .85f), .44f)
            c.drawRect(0f, 0f, w, h, Paint().apply { shader = RadialGradient(x, y, w * .95f, color, color and 0xFFFFFF, Shader.TileMode.CLAMP) })
        }
    }

    private fun picture(c: Canvas, cover: Cover, name: String, x: Float, y: Float, size: Float) {
        val r = RectF(x, y, x + size, y + size)
        c.save()
        c.clipPath(Path().apply { addRoundRect(r, 8 * K, 8 * K, Path.Direction.CW) })
        val b = cover.image?.asAndroidBitmap()
        if (b != null) {
            val m = minOf(b.width, b.height)
            c.drawBitmap(b, Rect((b.width - m) / 2, (b.height - m) / 2, (b.width + m) / 2, (b.height + m) / 2), r, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            val p = toHsl(paletteFor(name).toInt())
            c.drawRect(r, Paint().apply { shader = LinearGradient(x, y, x + size, y + size, hsl(p.h, p.s, .62f), hsl(p.h, p.s, .3f), Shader.TileMode.CLAMP) })
            c.translate(x + size * .19f, y + size * .19f)
            c.scale(size * .62f / 769, size * .62f / 769)
            val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
            for (d in NOTE) androidx.core.graphics.PathParser.createPathFromPathData(d)?.let { c.drawPath(it, white) }
        }
        c.restore()
    }

    private fun file(context: Context, b: Bitmap): File {
        val f = File(File(context.cacheDir, "share").apply { mkdirs() }, "Sonodial.png")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    suspend fun share(context: Context, b: Bitmap) {
        val uri = withContext(Dispatchers.IO) { FileProvider.getUriForFile(context, context.packageName + ".files", file(context, b)) }
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, null))
    }

    suspend fun save(context: Context, b: Bitmap, name: String): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < 29) return@withContext false
        try {
            val r = context.contentResolver
            val row = r.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim() + ".png")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Sonodial")
            }) ?: return@withContext false
            r.openOutputStream(row)!!.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            true
        } catch (e: java.io.IOException) {
            false
        }
    }
}

@Composable
fun StoryScreen(vm: PlayerViewModel, s: Story) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var style by remember { mutableIntStateOf(if (s.lines.isEmpty()) 4 else 0) }
    var full by remember { mutableStateOf(true) }
    var saved by remember { mutableStateOf(false) }
    var cover by remember { mutableStateOf(Art.cachedCover(s.track)) }
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(Unit) { if (cover == null) cover = Art.cover(context, s.track) }
    LaunchedEffect(cover, style, full) {
        val c = cover ?: return@LaunchedEffect
        saved = false
        picture = withContext(Dispatchers.Default) { StoryMaker.draw(context, s, c, style, full) }
    }
    androidx.activity.compose.BackHandler { vm.nav.story = null }
    Box(Modifier.fillMaxSize().background(Background).tap { }) {
        Backdrop(cover, s.track, .3f)
        Column(Modifier.fillMaxSize().systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Icons.back, stringResource(R.string.back)) { vm.nav.story = null }
                Label(stringResource(R.string.share_story), Modifier.weight(1f).padding(start = 8.dp), 18.sp, FontWeight.SemiBold)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), Alignment.Center) {
                picture?.let { Image(it.asImageBitmap(), stringResource(R.string.preview), Modifier.clip(Corner), contentScale = ContentScale.Fit) }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip(stringResource(R.string.story), full) { full = true } }
                item { Chip(stringResource(R.string.card_only), !full) { full = false } }
            }
            LazyRow(Modifier.padding(vertical = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(STYLES) { i, n -> Chip(stringResource(n), i == style) { style = i } }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
                if (Build.VERSION.SDK_INT >= 29) Box(Modifier.weight(1f).height(46.dp).clip(Corner).background(Color(0x33FFFFFF)).tap {
                    picture?.let { b -> scope.launch { saved = StoryMaker.save(context, b, s.title) } }
                }, Alignment.Center) { Label(stringResource(if (saved) R.string.saved else R.string.save), weight = FontWeight.SemiBold) }
                WhiteButton(stringResource(R.string.share), Modifier.weight(1f)) { picture?.let { b -> scope.launch { StoryMaker.share(context, b) } } }
            }
        }
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(17.dp)
    Box(Modifier.height(34.dp).clip(shape).background(if (on) Color.White else Color.Transparent).border(1.dp, if (on) Color.White else Color(0x80FFFFFF), shape).tap(onClick = onClick).padding(horizontal = 15.dp), Alignment.Center) {
        Label(text, size = 14.sp, weight = FontWeight.SemiBold, color = if (on) Color.Black else Color.White)
    }
}
