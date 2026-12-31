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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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

/** Colour and note shown when a song has no cover. */
@Composable
fun NoCover(name: String, modifier: Modifier = Modifier) {
    val c = Color(paletteFor(name))
    Box(modifier.background(Brush.linearGradient(listOf(mix(c, Color.White, .22f), c, mix(c, Color.Black, .3f)))), Alignment.Center) {
        Image(Icons.noteFull, null, Modifier.fillMaxSize(.62f))
    }
}

fun mix(a: Color, b: Color, t: Float) =
    Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t)

@Composable
fun Thumb(track: Track, size: Dp, corner: Shape) {
    val context = LocalContext.current
    var image by remember(track.id) { mutableStateOf(Art.cachedThumb(track)) }
    var none by remember(track.id) { mutableStateOf(Art.hasNone(track)) }
    LaunchedEffect(track.id) {
        if (image == null && !none) {
            image = Art.thumb(context, track)
            none = image == null
        }
    }
    Box(Modifier.size(size).clip(corner).background(Color(0xFF232325)).border(1.dp, Outline, corner)) {
        val b = image
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (none) NoCover(track.title, Modifier.fillMaxSize())
    }
}

/** Moving bars next to the song that is playing. They stop when the music stops. */
@Composable
fun Bars(color: Color, moving: Boolean) {
    if (!moving) {
        DrawBars(color, .45f, .8f, .6f)
        return
    }
    val t = rememberInfiniteTransition(label = "bars")
    @Composable
    fun bar(ms: Int, from: Float, to: Float) =
        t.animateFloat(from, to, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse), label = "bar")
    val a = bar(420, .3f, 1f)
    val b = bar(560, 1f, .35f)
    val c = bar(490, .45f, .95f)
    Canvas(Modifier.size(16.dp)) { bars(color, a.value, b.value, c.value) }
}

@Composable
private fun DrawBars(color: Color, a: Float, b: Float, c: Float) = Canvas(Modifier.size(16.dp)) { bars(color, a, b, c) }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.bars(color: Color, vararg heights: Float) {
    val w = size.width / 5
    heights.forEachIndexed { i, h ->
        val y = size.height * h
        drawRoundRect(color, Offset(i * w * 2, size.height - y), Size(w, y), CornerRadius(w / 3))
    }
}

@Composable
fun SongRow(track: Track, isCurrent: Boolean, playing: Boolean, accent: Color, modifier: Modifier = Modifier, cover: Dp = 56.dp, onClick: () -> Unit) {
    val unknown = stringResource(R.string.unknown_artist)
    Row(modifier.fillMaxWidth().tap(onClick = onClick).padding(vertical = 6.dp), Arrangement.Start, Alignment.CenterVertically) {
        Thumb(track, cover, if (cover > 50.dp) Corner else ThumbCorner)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label(track.title, size = 16.sp, weight = FontWeight.SemiBold, color = if (isCurrent) accent else Color.White)
            Label(track.artist.ifEmpty { unknown }, size = 14.sp, color = if (isCurrent) accent else Muted)
        }
        if (isCurrent) {
            Spacer(Modifier.width(12.dp))
            Bars(accent, playing)
        }
    }
}

@Composable
fun SectionTitle(text: String, accent: Color, onMore: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onMore != null) Modifier.tap(onClick = onMore) else Modifier).padding(start = 16.dp, end = 14.dp, top = 26.dp, bottom = 8.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically
    ) {
        Label(text, Modifier.weight(1f), 20.sp, FontWeight.SemiBold)
        if (onMore != null) Icon(Icons.chevron, accent, size = 20.dp, label = stringResource(R.string.show_all))
    }
}
