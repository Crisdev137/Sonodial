package com.sonodial.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The queue and the lyrics, on top of the full player. */
@Composable
fun Overlays(vm: PlayerViewModel, current: Track) {
    val nav = vm.nav
    val track = nav.picking?.first ?: current
    BackHandler(nav.overlay != Overlay.NONE) { if (nav.picking != null) nav.picking = null else nav.overlay = Overlay.NONE }
    for (o in listOf(Overlay.QUEUE, Overlay.LYRICS)) AnimatedVisibility(
        nav.overlay == o, enter = fadeIn(tween(200)) + slideInVertically(tween(300, easing = EASE)) { it / 6 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(240)) { it / 6 }
    ) {
        Box(Modifier.fillMaxSize().tap { }) {
            Backdrop(vm.cover, track, if (o == Overlay.LYRICS) .18f else .1f)
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(track, Modifier.size(46.dp), ThumbCorner)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Label(track.title, size = 16.sp, weight = FontWeight.SemiBold)
                        Label(artistName(track.artist), size = 14.sp, color = Color(0xD9FFFFFF))
                    }
                    if (o == Overlay.QUEUE) IconButton(Icons.close, stringResource(R.string.close)) { nav.overlay = Overlay.NONE }
                }
                if (o == Overlay.QUEUE) QueueList(vm) else LyricsView(vm, track)
            }
        }
    }
}

private class Queued(val id: String, val track: Track, val at: Int)

private val ROW = 60.dp

@Composable
private fun QueueList(vm: PlayerViewModel) {
    val now = vm.current
    val source = remember(vm.queue, vm.queueIndex) {
        val seen = HashMap<String, Int>()
        vm.queue.drop(vm.queueIndex + 1).mapIndexedNotNull { i, t ->
            if (t == null) null else Queued("${t.key}#${seen.merge(t.key, 1, Int::plus)}", t, i)
        }
    }
    var list by remember(source) { mutableStateOf(source) }
    var held by remember { mutableStateOf<String?>(null) }
    var shift by remember { mutableFloatStateOf(0f) }
    var from by remember { mutableIntStateOf(0) }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val h = with(LocalDensity.current) { ROW.toPx() }

    fun drag(id: String, by: Float) {
        shift += by
        var i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        val first = state.firstVisibleItemIndex
        val keep = state.firstVisibleItemScrollOffset
        val next = list.toMutableList()
        while (shift > h / 2 && i < next.lastIndex) {
            next.add(i + 1, next.removeAt(i))
            i++
            shift -= h
        }
        while (shift < -h / 2 && i > 0) {
            next.add(i - 1, next.removeAt(i))
            i--
            shift += h
        }
        if (next.indices.any { next[it] !== list[it] }) {
            list = next
            // The list would follow the first row if that is the one that moved.
            state.requestScrollToItem(first, keep)
        }
        val info = state.layoutInfo.visibleItemsInfo.find { it.key == id } ?: return
        val edge = if (info.offset + shift < h * .4f) -1 else if (info.offset + shift + h > state.layoutInfo.viewportEndOffset - h * .4f) 1 else 0
        if (edge != 0 && !state.isScrollInProgress) scope.launch { shift += state.animateScrollBy(edge * h, tween(160)) }
    }

    LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 24.dp)) {
        item {
            Label(stringResource(R.string.queue), Modifier.padding(horizontal = 18.dp, vertical = 10.dp), 26.sp, FontWeight.SemiBold)
            if (now != null) {
                Label(stringResource(R.string.now_playing), Modifier.padding(horizontal = 18.dp, vertical = 4.dp), 15.sp, FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().height(ROW).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(now, Modifier.size(48.dp), ThumbCorner)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Label(now.title, size = 16.sp, weight = FontWeight.SemiBold)
                        Label(artistName(now.artist), size = 14.sp, color = Color(0xCCFFFFFF))
                    }
                    Bars(Color.White, vm.playing)
                }
            }
            Label(stringResource(R.string.up_next), Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp), 15.sp, FontWeight.SemiBold)
            Label(stringResource(if (list.isEmpty()) R.string.queue_empty else R.string.up_next_about), Modifier.padding(start = 18.dp, end = 18.dp, bottom = 6.dp), 13.sp, color = Color(0xB3FFFFFF))
        }
        itemsIndexed(list, key = { _, q -> q.id }) { i, q ->
            val on = held == q.id
            val index by rememberUpdatedState(i)
            val move by rememberUpdatedState(::drag)
            Row(
                (if (on) Modifier.zIndex(1f).graphicsLayer { translationY = shift; scaleX = 1.02f; scaleY = 1.02f } else Modifier.animateItem()).fillMaxWidth().height(ROW),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val label = stringResource(R.string.move, q.track.title)
                Box(
                    Modifier.size(56.dp, ROW).semantics { contentDescription = label }.pointerInput(q.id) {
                        detectDragGestures(
                            onDragStart = { held = q.id; shift = 0f; from = index },
                            onDragEnd = {
                                held = null
                                vm.moveUpNext(from, index)
                            },
                            onDragCancel = { held = null; list = source }
                        ) { c, d ->
                            c.consume()
                            move(q.id, d.y)
                        }
                    }, Alignment.Center
                ) { Icon(Icons.handle, Color(0xB3FFFFFF), size = 21.dp) }
                Row(Modifier.weight(1f).tap { vm.playUpNext(i) }, verticalAlignment = Alignment.CenterVertically) {
                    Thumb(q.track, Modifier.size(46.dp), ThumbCorner)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Label(q.track.title, size = 16.sp, weight = FontWeight.SemiBold)
                        Label(artistName(q.track.artist), size = 14.sp, color = Color(0xCCFFFFFF))
                    }
                }
                IconButton(Icons.close, stringResource(R.string.remove_queue, q.track.title), Color(0xB3FFFFFF), box = 52.dp, size = 19.dp) { vm.removeUpNext(i) }
            }
        }
    }
}

@Composable
private fun LyricsView(vm: PlayerViewModel, track: Track) {
    val nav = vm.nav
    val frozen = nav.picking
    var picked by remember(frozen) { mutableStateOf(emptySet<Int>()) }
    val state = if (frozen != null) remember(frozen) { LyricsState.Ready(frozen.second) } else vm.lyrics
    val ready = (state as? LyricsState.Ready)?.lyrics
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (state) {
                LyricsState.Loading -> Unit
                LyricsState.Searching -> Message(stringResource(R.string.lyrics_searching))
                LyricsState.None, LyricsState.NoAnswer -> Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    Message(stringResource(if (state == LyricsState.None) R.string.lyrics_none else R.string.lyrics_no_answer))
                    WhiteButton(stringResource(R.string.lyrics_search)) { vm.searchLyrics() }
                    Box(Modifier.padding(top = 6.dp).tap { vm.nav.sheet = Sheet.EditLyrics(track) }.height(46.dp).padding(horizontal = 20.dp), Alignment.Center) {
                        Label(stringResource(R.string.add_lyrics), weight = FontWeight.SemiBold)
                    }
                }
                is LyricsState.Ready -> Lines(vm, state.lyrics, if (frozen != null) picked else null) { i ->
                    picked = if (i in picked) picked - i else if (picked.size < MAX_LINES) picked + i else picked
                }
            }
        }
        if (frozen != null) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Icons.close, stringResource(R.string.cancel)) { nav.picking = null }
            Label(stringResource(R.string.pick_lines, picked.size, MAX_LINES), Modifier.weight(1f).padding(horizontal = 10.dp), 15.sp, FontWeight.SemiBold)
            WhiteButton(stringResource(R.string.share), enabled = picked.isNotEmpty()) {
                nav.story = Story(track.title, track.artist, track, picked.sorted().map { frozen.second.lines[it].text })
                nav.picking = null
            }
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), Arrangement.SpaceBetween) {
            if (ready != null) IconButton(Icons.share, stringResource(R.string.share), box = 48.dp, size = 23.dp) { nav.picking = track to ready } else Spacer(Modifier.size(48.dp))
            IconButton(Icons.close, stringResource(R.string.close), box = 48.dp, size = 25.dp) { vm.nav.overlay = Overlay.NONE }
            val title = stringResource(R.string.translate_to)
            val failed = stringResource(R.string.translate_failed)
            val on = vm.translation != null
            if (ready != null) IconButton(Icons.translate, stringResource(R.string.translate), if (on) LikeGreen else if (vm.translating) Color(0x66FFFFFF) else Color.White, 48.dp, 24.dp) {
                if (on) vm.clearTranslation()
                else vm.nav.sheet = Sheet.Choice(title, LANGUAGES, Store.lyricsLanguage) { code -> vm.translate(code) { vm.nav.sheet = Sheet.Notice(title, failed) } }
            } else Spacer(Modifier.size(48.dp))
        }
    }
}

private const val MAX_LINES = 6

@Composable
private fun Lines(vm: PlayerViewModel, l: Lyrics, picked: Set<Int>?, onPick: (Int) -> Unit) {
    val state = rememberLazyListState()
    var line by remember(l) { mutableIntStateOf(-1) }
    val touched by state.interactionSource.collectIsDraggedAsState()
    var free by remember { mutableStateOf(false) }
    val other = if (picked == null) vm.translation else null
    // Reading ahead by hand is allowed: it follows the song again three seconds after letting go.
    LaunchedEffect(touched) {
        if (touched) free = true else if (free) {
            delay(3000)
            free = false
        }
    }
    LaunchedEffect(l, vm.playing) {
        while (l.synced) {
            line = l.lineAt(vm.position)
            if (!vm.playing) break
            delay(120)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val top = maxHeight * .3f
        LaunchedEffect(line, free, other, picked == null) { if (l.synced && !free && picked == null && line >= 0) state.animateScrollToItem(line) }
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(start = 20.dp, end = 20.dp, top = if (l.synced) top else 20.dp, bottom = maxHeight * .5f)) {
            itemsIndexed(l.lines) { i, x ->
                val on = if (picked != null) i in picked else !l.synced || i == line
                val color by animateColorAsState(if (on) Color.White else Color(0x73FFFFFF), tween(260), label = "line")
                Column(
                    Modifier.fillMaxWidth().then(
                        if (picked != null) Modifier.tap { if (x.text.isNotBlank()) onPick(i) }
                        else if (l.synced) Modifier.tap { vm.seek(x.atMs); line = i; free = false } else Modifier
                    ).padding(vertical = if (l.synced) 9.dp else 3.dp)
                ) {
                    Label(x.text.ifEmpty { if (l.synced) "♪" else "" }, Modifier, if (l.synced) 25.sp else 19.sp, FontWeight.SemiBold, color, 12)
                    val t = other?.getOrNull(i).orEmpty()
                    if (t.isNotEmpty()) Label(t, Modifier.padding(top = 2.dp), if (l.synced) 17.sp else 15.sp, FontWeight.Medium, color.copy(alpha = color.alpha * .8f), 12)
                }
            }
        }
    }
}
