package com.sonodial.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tap without the grey ripple. */
fun Modifier.tap(label: String? = null, onClick: () -> Unit) = composed {
    clickable(remember { MutableInteractionSource() }, null, onClickLabel = label, onClick = onClick)
}

@Composable
fun IconButton(image: ImageVector, label: String, tint: Color = Color.White, box: Dp = 44.dp, size: Dp = 24.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(box).tap(onClick = onClick), Alignment.Center) { Icon(image, tint, size = size, label = label) }
}

fun mix(a: Color, b: Color, t: Float) =
    Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t)

fun softGradient(c: Color) = Brush.linearGradient(listOf(mix(c, Color.White, .22f), c, mix(c, Color.Black, .3f)))

@Composable
fun songCount(n: Int) = pluralStringResource(R.plurals.songs, n, n)

/** The blurred cover under a dark veil: the look of the cards and the mini player. */
@Composable
fun Frosted(cover: Cover?, modifier: Modifier, dark: Float) {
    Box(modifier.background(Color(0xFF19191B))) {
        val b = cover?.blurred
        if (b != null) {
            Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
            Box(Modifier.fillMaxSize().background(Color(0xFF0C0C0E).copy(alpha = dark)))
        }
    }
}

/** Colour and note shown when a song has no cover. */
@Composable
fun NoCover(name: String, modifier: Modifier = Modifier) {
    Box(modifier.background(softGradient(Color(paletteFor(name)))), Alignment.Center) {
        Image(Icons.noteFull, null, Modifier.fillMaxSize(.62f))
    }
}

/** Small cover. Fills whatever size [modifier] gives it. */
@Composable
fun Thumb(track: Track, modifier: Modifier, corner: Shape, card: Boolean = false) {
    val context = LocalContext.current
    var image by remember(track.id, Art.version) { mutableStateOf(Art.cachedThumb(track, card)) }
    var none by remember(track.id, Art.version) { mutableStateOf(Art.hasNone(track)) }
    LaunchedEffect(track.id, Art.version) {
        if (image == null && !none) {
            image = Art.thumb(context, track, card)
            none = image == null
        }
    }
    Box(modifier.clip(corner).background(Color(0xFF232325)).border(1.dp, Outline, corner)) {
        val b = image
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (none) NoCover(track.title, Modifier.fillMaxSize())
    }
}

/** Four covers together once there are four different ones; otherwise the first song's cover. */
@Composable
fun Mosaic(tracks: List<Track>, modifier: Modifier, corner: Shape = Corner) {
    val four = remember(tracks) { tracks.distinctBy { if (it.album.isEmpty()) it.id else it.albumId }.take(4) }
    if (four.isEmpty()) Box(modifier.clip(corner).background(Color(0xFF2E2E30)))
    else if (four.size < 4) Thumb(four[0], modifier, corner, true)
    else Column(modifier.clip(corner)) {
        for (r in 0..1) Row(Modifier.weight(1f)) {
            for (c in 0..1) Thumb(four[r * 2 + c], Modifier.weight(1f).fillMaxHeight(), RectangleShape)
        }
    }
}

/** Moving bars next to the song that is playing. They stop when the music stops. */
@Composable
fun Bars(color: Color, moving: Boolean) {
    if (!moving) {
        Canvas(Modifier.size(16.dp)) { bars(color, .45f, .8f, .6f) }
        return
    }
    val t = rememberInfiniteTransition(label = "bars")
    val a = t.animateFloat(.3f, 1f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b = t.animateFloat(1f, .35f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    val c = t.animateFloat(.45f, .95f, infiniteRepeatable(tween(490, easing = LinearEasing), RepeatMode.Reverse), label = "c")
    Canvas(Modifier.size(16.dp)) { bars(color, a.value, b.value, c.value) }
}

private fun DrawScope.bars(color: Color, vararg heights: Float) {
    val w = size.width / 5
    heights.forEachIndexed { i, h ->
        val y = size.height * h
        drawRoundRect(color, Offset(i * w * 2, size.height - y), Size(w, y), CornerRadius(w / 3))
    }
}

/** What every song row needs to know about what is playing. */
class NowPlaying(val key: String?, val playing: Boolean, val accent: Color)

@Composable
fun SongRow(
    track: Track, now: NowPlaying, modifier: Modifier = Modifier, cover: Dp = 56.dp, detail: String = "",
    onMore: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}, onClick: () -> Unit
) {
    val on = now.key == track.key
    val artist = track.artist.ifEmpty { stringResource(R.string.unknown_artist) }
    Row(modifier.fillMaxWidth().tap(onClick = onClick).padding(vertical = 6.dp), Arrangement.Start, Alignment.CenterVertically) {
        Thumb(track, Modifier.size(cover), if (cover > 50.dp) Corner else ThumbCorner)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(track.title, size = 16.sp, weight = FontWeight.SemiBold, color = if (on) now.accent else Color.White)
            Label(if (detail.isEmpty()) artist else "$artist · $detail", size = 14.sp, color = if (on) now.accent else Muted)
        }
        if (on) {
            Spacer(Modifier.width(10.dp))
            Bars(now.accent, now.playing)
        }
        trailing()
        if (onMore != null) IconButton(Icons.dots, stringResource(R.string.options_for, track.title), box = 40.dp, size = 20.dp, onClick = onMore)
    }
}

@Composable
fun SectionTitle(text: String, accent: Color, onMore: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onMore != null) Modifier.tap(onClick = onMore) else Modifier).padding(start = 16.dp, end = 14.dp, top = 28.dp, bottom = 10.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically
    ) {
        Label(text, Modifier.weight(1f), 21.sp, FontWeight.SemiBold)
        if (onMore != null) Icon(Icons.chevron, accent, size = 20.dp, label = stringResource(R.string.show_all))
    }
}

@Composable
fun ScreenTitle(text: String, color: Color, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(text, Modifier.weight(1f), 22.sp, FontWeight.SemiBold, color)
        trailing()
    }
}

@Composable
fun Message(text: String) = Label(text, Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), 16.sp, color = Soft, lines = 6, align = TextAlign.Center)

/** Text box of the app: rounded like everything else and without a focus ring. The keyboard opens by itself. */
@Composable
fun TextBox(value: String, hint: String, accent: Color, modifier: Modifier = Modifier, focus: Boolean = true, action: ImeAction = ImeAction.Done, type: KeyboardType = KeyboardType.Text, onDone: () -> Unit = {}, onChange: (String) -> Unit) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focus) requester.requestFocus() }
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().focusRequester(requester),
        textStyle = TextStyle(color = Color.White, fontSize = 16.sp, fontFamily = Figtree), singleLine = true, cursorBrush = SolidColor(accent),
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = action),
        keyboardActions = KeyboardActions(onDone = { onDone() }, onSearch = { onDone() })
    ) { inner ->
        Row(Modifier.fillMaxWidth().height(46.dp).clip(Corner).background(Color(0xFF2A2A2C)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(start = 14.dp)) {
                if (value.isEmpty()) Label(hint, size = 16.sp, color = Muted)
                inner()
            }
            if (value.isNotEmpty()) IconButton(Icons.close, stringResource(R.string.clear), Muted, size = 18.dp) { onChange("") }
        }
    }
}

@Composable
fun PlayActions(modifier: Modifier = Modifier, onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        for ((icon, text, go) in listOf(Triple(Icons.play, R.string.play, onPlay), Triple(Icons.shuffle, R.string.shuffle, onShuffle)))
            Row(Modifier.tap(onClick = go).height(50.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, Color.White, size = 20.dp)
                Spacer(Modifier.width(10.dp))
                Label(stringResource(text), size = 19.sp)
            }
    }
}

@Composable
fun qualityName(q: Quality) = stringResource(
    when (q) {
        Quality.LOW -> R.string.q_low
        Quality.STANDARD -> R.string.q_std
        Quality.HIGH -> R.string.q_high
        Quality.HIFI -> R.string.q_hifi
        Quality.HIRES -> R.string.q_hires
    }
)
