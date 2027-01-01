package com.sonodial.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val FAVORITES = "\u0000fav"
private val TAGS = listOf(
    "" to R.string.top, FAVORITES to R.string.favorites, "electronic" to R.string.tag_electronic, "pop" to R.string.tag_pop, "rock" to R.string.tag_rock,
    "hip hop" to R.string.tag_hiphop, "jazz" to R.string.tag_jazz, "lofi" to R.string.tag_lofi, "latin" to R.string.tag_latin, "classical" to R.string.tag_classical, "news" to R.string.tag_news
)

@Composable
fun StationsScreen(ui: Ui) {
    var pane by rememberSaveable { mutableStateOf(Station.RADIO) }
    val radio = pane == Station.RADIO
    val audius = pane == Station.AUDIUS
    var tag by rememberSaveable(pane) { mutableStateOf("") }
    var query by rememberSaveable(pane) { mutableStateOf("") }
    var again by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<Station>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val favorites = Store.stations.filter { it.source == pane }
    LaunchedEffect(pane, tag, query, again) {
        failed = false
        if (tag == FAVORITES) return@LaunchedEffect
        list = null
        if (query.isNotEmpty()) delay(450)
        try {
            list = when (pane) {
                Station.AUDIUS -> Online.audius(query.trim())
                // With nothing typed it starts from the artist there is more of in the library.
                Station.YOUTUBE -> YouTube.search(query.trim().ifEmpty { ui.catalog.artists.maxByOrNull { it.tracks.size }?.name ?: "Top Hits" })
                else -> Online.radio(tag, query.trim())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    val words = plain(query).split(' ').filter { it.isNotBlank() }
    val shown = if (tag == FAVORITES) favorites.filter { s -> words.all { it in plain("${s.name} ${s.artist}") } } else list

    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentPadding = ui.bottom) {
        item {
            ScreenTitle(stringResource(R.string.stations), ui.accent) { if (audius) IconButton(Icons.download, stringResource(R.string.downloads)) { ui.nav.open(Screen.Downloads) } }
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(Corner).background(Color(0xFF242426)).padding(3.dp)) {
                for ((a, name) in listOf(Station.RADIO to stringResource(R.string.radio), Station.AUDIUS to "Audius", Station.YOUTUBE to "YouTube Music")) {
                    val on = pane == a
                    Box(Modifier.weight(1f).height(36.dp).clip(ThumbCorner).background(if (on) Color.White else Color.Transparent).tap { pane = a }, Alignment.Center) {
                        Label(name, size = 15.sp, weight = FontWeight.SemiBold, color = if (on) Color.Black else Color.White)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            TextBox(query, stringResource(if (radio) R.string.search_stations else if (audius) R.string.search_audius else R.string.search_youtube), ui.accent, Modifier.padding(horizontal = 16.dp), false, ImeAction.Search, onDone = { keyboard?.hide() }) { query = it }
            LazyRow(Modifier.padding(vertical = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(if (radio) TAGS else TAGS.take(2)) { (t, name) ->
                    Chip(stringResource(if (t.isNotEmpty() || radio) name else if (audius) R.string.trending else R.string.songs_title), t == tag) { tag = t }
                }
            }
        }
        if (failed && tag != FAVORITES) item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Message(stringResource(R.string.no_connection))
                WhiteButton(stringResource(R.string.retry)) { again++ }
            }
        }
        else if (shown == null) item { Message(stringResource(R.string.loading)) }
        else if (shown.isEmpty()) item { Message(stringResource(if (tag == FAVORITES) R.string.no_favorites else R.string.no_results)) }
        else itemsIndexed(shown, key = { _, s -> s.id }) { i, s ->
            StationRow(ui, s) {
                keyboard?.hide()
                // A station never ends, so it plays alone. The songs go one after another.
                ui.vm.playOnline(shown, i)
            }
        }
    }
}

@Composable
private fun StationRow(ui: Ui, s: Station, onClick: () -> Unit) {
    val t = remember(s) { s.track() }
    val on = ui.now.key == t.key
    val liked = Store.stations.any { it.id == s.id }
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Thumb(t, Modifier.size(56.dp), Corner)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Label(s.name, size = 16.sp, weight = FontWeight.SemiBold, color = if (on) ui.accent else Color.White)
            val detail = if (s.live) listOf(s.country, s.artist, if (s.kbps > 0) "${s.kbps} kbps" else "").filter { it.isNotEmpty() }.joinToString(" · ")
            else listOf(s.artist, if (s.seconds > 0) clock(s.seconds * 1000L) else "").filter { it.isNotEmpty() }.joinToString(" · ")
            Label(detail, size = 14.sp, color = if (on) ui.accent else Muted)
        }
        if (on) Bars(ui.accent, ui.now.playing)
        if (s.downloadable) DownloadButton(ui.vm, s)
        IconButton(if (liked) Icons.heartFull else Icons.heart, stringResource(if (liked) R.string.unfavorite else R.string.favorite, s.name), if (liked) LikeGreen else Color.White, size = 21.dp) { Store.keepStation(s, !liked) }
    }
}

@Composable
fun DownloadButton(vm: PlayerViewModel, s: Station, size: Int = 21) {
    val run = Online.downloading
    if (run?.first?.id == s.id) Box(Modifier.size(44.dp), Alignment.Center) { Label("${run.second}%", size = 13.sp, weight = FontWeight.SemiBold, numbers = true) }
    else {
        val saved = Store.downloads.any { it.station.id == s.id }
        IconButton(if (saved) Icons.check else Icons.download, stringResource(if (saved) R.string.downloaded else R.string.download, s.name), if (saved) LikeGreen else Color.White, size = size.dp) { if (!saved) vm.download(s) }
    }
}

/** Songs of Audius saved in the app. One that is being downloaded shows up at once, with its progress. */
@Composable
fun DownloadsScreen(ui: Ui) {
    val songs = remember(ui.catalog) { ui.catalog.tracks.filter { it.folder == Online.FOLDER }.sortedByDescending { it.addedSec } }
    val run = Online.downloading
    Page(ui) {
        item { ScreenTitle(stringResource(R.string.downloads), ui.accent) }
        if (run != null) item(run.first.id) {
            val t = remember(run.first) { run.first.track() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(t, Modifier.size(56.dp), Corner)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Label(t.title, size = 16.sp, weight = FontWeight.SemiBold)
                    Box(Modifier.padding(top = 9.dp).fillMaxWidth().height(3.dp).clip(Corner).background(Color(0x33FFFFFF))) {
                        Box(Modifier.fillMaxWidth(run.second / 100f).height(3.dp).background(Color.White))
                    }
                }
            }
        }
        if (songs.isEmpty() && run == null) item { Message(stringResource(R.string.no_downloads)) }
        itemsIndexed(songs, key = { _, t -> t.id }) { i, t ->
            SongRow(t, ui.now, Modifier.padding(start = 16.dp, end = 4.dp), onMore = { ui.nav.sheet = Sheet.Song(t) }) { ui.vm.play(songs, i) }
        }
    }
}
