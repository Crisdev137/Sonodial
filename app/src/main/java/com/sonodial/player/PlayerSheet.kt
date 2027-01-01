package com.sonodial.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MiniPlayer(vm: PlayerViewModel, track: Track, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Box(modifier.fillMaxWidth().height(56.dp).clip(shape).border(1.dp, Outline, shape).tap(onClick = onOpen)) {
        Frosted(vm.cover, Modifier.matchParentSize(), if ((vm.cover?.brightness ?: 0f) > .6f) .84f else .74f)
        Row(Modifier.fillMaxSize().padding(start = 17.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(track.title, size = 15.sp, weight = FontWeight.SemiBold)
            Label(track.artist.ifEmpty { stringResource(R.string.unknown_artist) }, size = 13.sp, color = Soft)
        }
        IconButton(if (vm.playing) Icons.pause else Icons.play, stringResource(if (vm.playing) R.string.pause else R.string.play), size = 24.dp) { vm.toggle() }
        // It lights up the moment it is touched.
        Box(Modifier.size(48.dp).clickable(press, null) { vm.next() }, Alignment.Center) { Icon(Icons.next, if (pressed) Color.White else Color(0x8CFFFFFF), size = 30.dp, label = stringResource(R.string.next)) }
        }
    }
}

/** The cover, blurred, behind the player, the queue and the lyrics. */
@Composable
fun Backdrop(cover: Cover?, track: Track, extra: Float = 0f) {
    Crossfade(cover, animationSpec = tween(350), label = "backdrop") { c ->
        val b = c?.blurred
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High)
        else {
            val p = Color(paletteFor(track.title))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p, mix(p, Color.Black, .55f)))))
        }
    }
    // Keeps white text readable on any cover: the brighter it is, the more it is dimmed.
    val dim = ((cover?.brightness ?: 0f) - .45f).coerceAtLeast(0f) * .6f + extra
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = (.2f + dim * .6f).coerceAtMost(1f)), Color.Black.copy(alpha = (.4f + dim).coerceAtMost(1f)), Color.Black.copy(alpha = (.65f + dim * .5f).coerceAtMost(1f)))
            )
        )
    )
}

@Composable
fun FullPlayer(vm: PlayerViewModel, track: Track, visible: Boolean) {
    val cover = vm.cover
    BoxWithConstraints(Modifier.fillMaxSize().background(Background)) {
        Backdrop(cover, track)

        val art: Dp = minOf(maxWidth - 40.dp, maxHeight * .44f)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(20.dp))
            Crossfade(cover, Modifier.size(art), tween(350), label = "cover") { c ->
                Box(Modifier.fillMaxSize().shadow(18.dp, Corner).clip(Corner)) {
                    val b = c?.image
                    if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
                    else NoCover(track.title, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().border(1.dp, Outline, Corner))
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(track.title, size = 20.sp, weight = FontWeight.SemiBold)
                    Label(track.artist.ifEmpty { stringResource(R.string.unknown_artist) }, size = 16.sp, color = Color(0xE6FFFFFF))
                    if (vm.failed) Label(stringResource(R.string.cant_play), size = 16.sp, color = Color(0xB3FFFFFF))
                    else if (track.album.isNotEmpty()) Label(track.album, size = 16.sp, color = Color(0xB3FFFFFF))
                }
                Spacer(Modifier.width(8.dp))
                val station = Online.station(track.key)
                if (station != null) {
                    if (station.downloadable) DownloadButton(vm, station, 25)
                    LikeButton(Store.stations.any { it.id == station.id }) { Store.keepStation(station, it) }
                } else {
                    IconButton(Icons.plusCircle, stringResource(R.string.add_to_playlist), size = 26.dp) { vm.nav.sheet = Sheet.AddTo(listOf(track)) }
                    LikeButton(track.key in Store.likes) { Store.setLiked(track.key, it) }
                }
            }
            Spacer(Modifier.weight(.7f))
            if (track.live) Row(Modifier.height(62.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
                Label(stringResource(R.string.live), Modifier.padding(start = 8.dp), 15.sp, FontWeight.SemiBold)
            } else Seek(vm, track, visible)
            Spacer(Modifier.weight(.7f))
            Row(Modifier.width(260.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                IconButton(Icons.previous, stringResource(R.string.previous), box = 60.dp, size = 40.dp) { vm.previous() }
                IconButton(if (vm.playing) Icons.pause else Icons.play, stringResource(if (vm.playing) R.string.pause else R.string.play), box = 72.dp, size = 42.dp) { vm.toggle() }
                IconButton(Icons.next, stringResource(R.string.next), box = 60.dp, size = 40.dp) { vm.next() }
            }
            Spacer(Modifier.weight(.6f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.volumeLow, Color(0x99FFFFFF), size = 18.dp)
                Line(vm.volume, stringResource(R.string.volume), Modifier.weight(1f).padding(horizontal = 12.dp), thumb = 20.dp, onlyFromThumb = true, onChange = vm::setPhoneVolume)
                Icon(Icons.volumeHigh, Color(0x99FFFFFF), size = 18.dp)
            }
            Spacer(Modifier.weight(.4f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.SpaceBetween) {
                val soft = Color(0xD9FFFFFF)
                IconButton(Icons.timer, stringResource(R.string.timer), if (Sleep.endsAt != null) LikeGreen else soft, box = 48.dp) { vm.nav.sheet = Sheet.Timer }
                if (!track.online) IconButton(Icons.shuffle, stringResource(R.string.shuffle), if (Store.shuffle) LikeGreen else soft, box = 48.dp) { vm.toggleShuffle() }
                IconButton(Icons.queue, stringResource(R.string.queue), soft, box = 48.dp) { vm.nav.overlay = Overlay.QUEUE }
                if (!track.online) IconButton(Icons.lyrics, stringResource(R.string.lyrics), soft, box = 48.dp) {
                    vm.loadLyrics()
                    vm.nav.overlay = Overlay.LYRICS
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun Seek(vm: PlayerViewModel, track: Track, visible: Boolean) {
    var position by remember(track.id) { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf<Float?>(null) }
    // Only runs while the player is on screen: nothing is spent when it is closed.
    LaunchedEffect(track.id, visible, vm.playing) {
        while (visible) {
            position = vm.position
            if (!vm.playing) break
            delay(250)
        }
    }
    val total = vm.duration.coerceAtLeast(1)
    val shown = held ?: (position.toFloat() / total).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Line(shown, stringResource(R.string.position), Modifier.fillMaxWidth(), onChange = { held = it }) {
            val ms = (it * total).toLong()
            vm.seek(ms)
            position = ms
            held = null
        }
        Box(Modifier.fillMaxWidth()) {
            Label(clock((shown * total).toLong()), Modifier.align(Alignment.TopStart), 13.sp, color = Soft, numbers = true)
            track.quality?.let { q ->
                Row(Modifier.align(Alignment.TopCenter).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.of(q), Color.White, size = 13.dp)
                    Spacer(Modifier.width(5.dp))
                    Label(
                        qualityName(q), size = 11.sp, weight = FontWeight.SemiBold
                    )
                }
            }
            Label(clock(total), Modifier.align(Alignment.TopEnd), 13.sp, color = Soft, numbers = true)
        }
    }
}

/** The thin line with a white circle used for the progress and the volume. */
@Composable
fun Line(
    value: Float, label: String, modifier: Modifier, thumb: Dp = 22.dp, onlyFromThumb: Boolean = false, scrolls: Boolean = false,
    onChange: (Float) -> Unit, onDone: (Float) -> Unit = {}
) {
    val now by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    Canvas(
        modifier.height(40.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
                setProgress { change(it); done(it); true }
            }
            .pointerInput(onlyFromThumb) {
                val r = thumb.toPx() / 2
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val span = (size.width - 2 * r).coerceAtLeast(1f)
                    val at = r + now * span
                    // The volume only moves when it is dragged from its circle.
                    if (onlyFromThumb && abs(down.position.x - at) > 26.dp.toPx()) return@awaitEachGesture
                    // Inside a list a vertical drag has to move the list, not the value.
                    if (scrolls) {
                        val slide = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                        if (slide == null) {
                            val up = currentEvent.changes.firstOrNull { it.id == down.id }
                            if (up != null && !up.pressed && !up.isConsumed && abs(up.position.y - down.position.y) < viewConfiguration.touchSlop) {
                                val to = ((up.position.x - r) / span).coerceIn(0f, 1f)
                                change(to)
                                done(to)
                            }
                            return@awaitEachGesture
                        }
                    }
                    down.consume()
                    val shift = if (onlyFromThumb) at - down.position.x else 0f
                    var v = if (onlyFromThumb) now else ((down.position.x - r) / span).coerceIn(0f, 1f)
                    if (!onlyFromThumb) change(v)
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        c.consume()
                        v = ((c.position.x + shift - r) / span).coerceIn(0f, 1f)
                        change(v)
                    }
                    done(v)
                }
            }
    ) {
        val r = thumb.toPx() / 2
        val y = size.height / 2
        val x = r + value.coerceIn(0f, 1f) * (size.width - 2 * r)
        val w = 3.dp.toPx()
        drawLine(Color(0x59FFFFFF), Offset(w / 2, y), Offset(size.width - w / 2, y), w, StrokeCap.Round)
        drawLine(Color.White, Offset(w / 2, y), Offset(x, y), w, StrokeCap.Round)
        drawCircle(Color.White, r, Offset(x, y))
    }
}

/** A tap likes the song. Taking the like away needs a long press, so it never happens by accident. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LikeButton(liked: Boolean, onChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    fun pop() {
        scope.launch {
            scale.animateTo(1.28f, tween(130))
            scale.animateTo(1f, tween(190))
        }
    }
    Box(
        Modifier.size(48.dp).combinedClickable(
            remember { MutableInteractionSource() }, null,
            onLongClick = {
                if (liked) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onChange(false)
                }
            },
            onClick = { if (!liked) onChange(true); pop() }
        ), Alignment.Center
    ) {
        Icon(
            if (liked) Icons.heartFull else Icons.heart, if (liked) LikeGreen else Color.White,
            Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }, 26.dp,
            stringResource(if (liked) R.string.unlike else R.string.like)
        )
    }
}
