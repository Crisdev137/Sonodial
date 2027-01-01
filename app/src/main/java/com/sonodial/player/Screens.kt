package com.sonodial.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

private val GENRE_COLORS = listOf(0xFF3B6BFF, 0xFF12B886, 0xFFFF7A2E, 0xFFF2B01E, 0xFF8B5CF6, 0xFFD946EF)
fun genreColor(i: Int) = Color(GENRE_COLORS[i % GENRE_COLORS.size])

/** What every screen needs: the player, the colour of the current cover and the free space at the bottom. */
class Ui(val vm: PlayerViewModel, val catalog: Catalog, val accent: Color, val now: NowPlaying, val bottom: PaddingValues) {
    val nav get() = vm.nav
}

fun Ui.songs(list: SongList): List<Track> = when (list) {
    SongList.ALL -> catalog.tracks
    SongList.LIKES -> vm.pick(Store.likes)
    SongList.ADDED -> catalog.added.take(100)
    SongList.PLAYED -> vm.pick(Store.recent)
}

fun Ui.shuffle(list: List<Track>) { if (list.isNotEmpty()) vm.play(list, list.indices.random(), true) }

@Composable
fun Page(ui: Ui, content: LazyListScope.() -> Unit) =
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentPadding = ui.bottom, content = content)

@Composable
fun releaseName(r: Release) = stringResource(when (r) { Release.SINGLE -> R.string.single; Release.EP -> R.string.ep; Release.ALBUM -> R.string.album })

@Composable
fun artistName(name: String) = name.ifEmpty { stringResource(R.string.unknown_artist) }

@Composable
fun HomeScreen(ui: Ui) {
    val c = ui.catalog
    val vm = ui.vm
    val added = remember(c) { c.added.take(24) }
    val albums = remember(c) { c.albums.filter { it.type == Release.ALBUM }.sortedByDescending { it.added }.take(20) }
    val singles = remember(c) { c.albums.filter { it.type != Release.ALBUM }.sortedByDescending { it.added }.take(20) }
    val artists = remember(c) { c.artists.sortedByDescending { it.tracks.size }.take(14) }
    val played = ui.songs(SongList.PLAYED).take(6)
    Page(ui) {
        item("top") {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(stringResource(R.string.home), Modifier.weight(1f), 22.sp, FontWeight.SemiBold, ui.accent)
                IconButton(Icons.gear, stringResource(R.string.settings), size = 23.dp) { ui.nav.open(Screen.SettingsPage) }
            }
        }
        item("likes") { LikesBar(ui) }
        if (c.tracks.isEmpty()) {
            item { Message(stringResource(R.string.no_music)) }
            return@Page
        }
        if (played.isNotEmpty()) item("played") { PlayedGrid(ui, played) }
        if (albums.isNotEmpty()) cards(ui, R.string.albums, Screen.Albums(false), albums)
        if (c.genres.isNotEmpty()) item("genres") { GenreSection(ui) }
        item("added") {
            SectionTitle(stringResource(R.string.recently_added), ui.accent) { ui.nav.open(Screen.Songs(SongList.ADDED)) }
            Columns(ui, added)
        }
        if (singles.isNotEmpty()) cards(ui, R.string.singles, Screen.Albums(true), singles)
        if (artists.isNotEmpty()) item("artists") {
            SectionTitle(stringResource(R.string.artists), ui.accent) { ui.nav.open(Screen.Artists) }
            Strip(artists) { ArtistCard(ui, it) }
        }
        item("playlists") { PlaylistStrip(ui) }
        item("quality") {
            SectionTitle(stringResource(R.string.audio_quality), ui.accent)
            Strip(c.qualities) { (q, l) ->
                Tile(Color(bpmColor(qualityBpm(q))), qualityName(q), songCount(l.size), { Icon(Icons.of(q), Color.White, size = 34.dp) }) { ui.nav.open(Screen.QualityPage(q)) }
            }
        }
        item("bpm") { BpmSection(ui) }
        if (c.own.isNotEmpty()) item("pick") { TodaysPick(ui) }
    }
}

@Composable
private fun <T> Strip(list: List<T>, gap: Int = 14, content: @Composable LazyItemScope.(T) -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(gap.dp)) { items(list, itemContent = content) }

private fun LazyListScope.cards(ui: Ui, title: Int, screen: Screen, albums: List<Album>) = item(title) {
    SectionTitle(stringResource(title), ui.accent) { ui.nav.open(screen) }
    Strip(albums) { AlbumCard(ui, it, Modifier.width(140.dp), title == R.string.singles) }
}

@Composable
fun AlbumCard(ui: Ui, a: Album, modifier: Modifier, type: Boolean = false, artist: Boolean = true) {
    val on = a.tracks.any { it.key == ui.now.key }
    Column(modifier.tap { ui.nav.open(Screen.AlbumPage(a.id)) }) {
        Thumb(a.tracks[0], Modifier.fillMaxWidth().aspect(), Corner, true)
        Label(a.name, Modifier.padding(top = 8.dp), 15.sp, FontWeight.SemiBold, if (on) ui.accent else Color.White)
        val name = if (artist) artistName(a.artist) else if (a.year > 0) "${a.year}" else songCount(a.tracks.size)
        Label(if (type) "${releaseName(a.type)} · $name" else name, size = 13.sp, color = Muted)
    }
}

/** Songs in columns of four that slide sideways. */
@Composable
private fun Columns(ui: Ui, songs: List<Track>) {
    val columns = remember(songs) { songs.chunked(4) }
    val w = (LocalConfiguration.current.screenWidthDp.coerceAtMost(420) * .82f).dp
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(columns) { c, column ->
            Column(Modifier.width(w)) {
                column.forEachIndexed { r, t ->
                    SongRow(t, ui.now, cover = 48.dp, onMore = { ui.nav.sheet = Sheet.Song(t) }) { ui.vm.play(songs, c * 4 + r) }
                }
            }
        }
    }
}

@Composable
private fun LikesBar(ui: Ui) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(48.dp).clip(Corner)
            .background(Brush.horizontalGradient(listOf(Color(0xFF12521F), Color(0xFF172A1B), Color(0xFF1C1C1E)))).tap { ui.nav.open(Screen.Songs(SongList.LIKES)) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(12.dp))
        Icon(Icons.heartFull, Color(0xFF1DBA36), size = 26.dp)
        Spacer(Modifier.width(16.dp))
        Label(stringResource(R.string.your_likes), Modifier.weight(1f), 16.sp, FontWeight.SemiBold)
        Box(Modifier.size(48.dp).tap { ui.shuffle(ui.songs(SongList.LIKES)) }, Alignment.Center) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0x66000000)), Alignment.Center) {
                Icon(Icons.shuffle, Color.White, size = 20.dp, label = stringResource(R.string.shuffle_likes))
            }
        }
    }
}

@Composable
private fun PlayedGrid(ui: Ui, songs: List<Track>) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
        songs.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { t ->
                    val on = ui.now.key == t.key
                    Row(
                        Modifier.weight(1f).height(54.dp).clip(Corner).background(Color(0xFF242426)).tap { ui.vm.play(ui.songs(SongList.PLAYED), ui.songs(SongList.PLAYED).indexOf(t)) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Thumb(t, Modifier.size(54.dp), Corner)
                        Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                            Label(t.title, size = 14.sp, weight = FontWeight.SemiBold, color = if (on) ui.accent else Color.White)
                            Label(artistName(t.artist), size = 12.sp, color = if (on) ui.accent else Muted)
                        }
                        if (on) {
                            Bars(ui.accent, ui.now.playing)
                            Spacer(Modifier.width(9.dp))
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun GenreSection(ui: Ui) {
    val genres = ui.catalog.genres
    var name by rememberSaveable { mutableStateOf(genres[0].name) }
    val i = genres.indexOfFirst { it.name == name }.coerceAtLeast(0)
    val songs = remember(genres[i]) { genres[i].tracks.sortedByDescending { it.addedSec }.take(12) }
    val color = genreColor(i)
    SectionTitle(stringResource(R.string.genres), ui.accent) { ui.nav.open(Screen.Genres) }
    Column(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, .55f to color.copy(alpha = .2f), 1f to Color.Transparent))
    ) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(genres) { n, g ->
                val on = n == i
                val c = if (on) mix(genreColor(n), Color.White, .3f) else Color.White
                Box(
                    Modifier.height(34.dp).clip(RoundedCornerShape(17.dp)).border(1.dp, if (on) c else Color(0x80FFFFFF), RoundedCornerShape(17.dp)).tap { name = g.name }.padding(horizontal = 15.dp),
                    Alignment.Center
                ) { Label(g.name.uppercase(), size = 12.sp, weight = FontWeight.SemiBold, color = c) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Columns(ui, songs)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ArtistCard(ui: Ui, a: Group) {
    Box(Modifier.size(150.dp, 192.dp).clip(Corner).tap { ui.nav.open(Screen.ArtistPage(a.name)) }) {
        ArtistPhoto(a, Modifier.fillMaxSize(), Corner, true)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000)))).padding(start = 8.dp, end = 8.dp, top = 40.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Label(a.name, size = 15.sp, weight = FontWeight.SemiBold, lines = 2, align = TextAlign.Center)
            Label(songCount(a.tracks.size), size = 12.sp, color = Color(0xE6FFFFFF))
        }
    }
}

@Composable
private fun PlaylistStrip(ui: Ui) {
    SectionTitle(stringResource(R.string.playlists), ui.accent) { ui.nav.open(Screen.Playlists) }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(Store.smart) { p ->
            Column(Modifier.width(140.dp).tap { ui.nav.open(Screen.SmartPage(p.id)) }) {
                SmartCover(p, 140.dp)
                Label(p.name, Modifier.padding(top = 8.dp), 15.sp, FontWeight.SemiBold)
                Label(stringResource(R.string.smart), size = 13.sp, color = Muted)
            }
        }
        items(Store.playlists) { p ->
            val songs = ui.vm.pick(p.keys)
            Column(Modifier.width(140.dp).tap { ui.nav.open(Screen.PlaylistPage(p.id)) }) {
                Mosaic(songs, Modifier.size(140.dp))
                Label(p.name, Modifier.padding(top = 8.dp), 15.sp, FontWeight.SemiBold)
                Label(songCount(songs.size), size = 13.sp, color = Muted)
            }
        }
        item {
            Column(Modifier.width(140.dp).tap { ui.nav.sheet = Sheet.NewPlaylist(emptyList()) }) {
                Box(Modifier.size(140.dp).clip(Corner).background(Color(0xFF1E1E20)).border(1.dp, Outline, Corner), Alignment.Center) { Icon(Icons.plus, Color.White, size = 38.dp) }
                Label(stringResource(R.string.new_playlist), Modifier.padding(top = 8.dp), 15.sp, FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Tile(color: Color, title: String, detail: String, top: @Composable () -> Unit, onClick: () -> Unit) {
    Column(Modifier.width(112.dp).tap(onClick = onClick)) {
        Box(Modifier.size(112.dp).clip(Corner).background(Brush.linearGradient(listOf(color, mix(color, Color.Black, .48f)))).border(1.dp, Outline, Corner), Alignment.Center) { top() }
        if (title.isNotEmpty()) Label(title, Modifier.padding(top = 7.dp), 14.sp, FontWeight.SemiBold)
        Label(detail, Modifier.padding(top = if (title.isEmpty()) 7.dp else 0.dp), 12.sp, color = Muted)
    }
}

@Composable
private fun BpmSection(ui: Ui) {
    val c = ui.catalog
    val none = c.own.count { it.bpm == 0 }
    val pending = remember(c, Store.beats) { ui.vm.withoutBpm().size }
    val run = ui.vm.analyzing
    SectionTitle("BPM", ui.accent)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (pending > 0 || run != null) item {
            Column(Modifier.width(112.dp).tap { ui.vm.analyzeBpm() }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(112.dp), Alignment.Center) {
                    Canvas(Modifier.size(98.dp)) {
                        val w = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(Color(0x33FFFFFF), 0f, 360f, false, Offset.Zero, Size(size.width, size.height), style = w)
                        if (run != null) drawArc(ui.accent, -90f, 360f * run.first / run.second, false, Offset.Zero, Size(size.width, size.height), style = w)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(if (run == null) Icons.search else Icons.close, Color.White, size = 24.dp)
                        Label(if (run == null) "$pending" else "${run.first}/${run.second}", Modifier.padding(top = 3.dp), 13.sp, color = Soft, numbers = true)
                    }
                }
                Label(stringResource(if (run == null) R.string.analyze_bpm else R.string.stop), Modifier.padding(top = 7.dp), 14.sp, FontWeight.SemiBold)
            }
        }
        items(c.bpms) { (b, l) ->
            Tile(Color(bpmColor(b)), "", songCount(l.size), { Label("$b", size = 36.sp, weight = FontWeight.SemiBold, numbers = true) }) { ui.nav.open(Screen.BpmPage(b)) }
        }
        if (none > 0) item {
            Tile(Color(0xFF55555A), "", songCount(none), { Label(stringResource(R.string.no_bpm), size = 19.sp, weight = FontWeight.SemiBold) }) { ui.nav.open(Screen.BpmPage(0)) }
        }
    }
}

/** The same song all day, a different one tomorrow. */
@Composable
private fun TodaysPick(ui: Ui) {
    val t = remember(ui.catalog) {
        val now = Calendar.getInstance()
        val seed = now.get(Calendar.YEAR) * 1000L + now.get(Calendar.DAY_OF_YEAR)
        ui.catalog.own.let { it[((seed * 2654435761L and 0xFFFFFFFFL) % it.size).toInt()] }
    }
    val on = ui.now.key == t.key
    SectionTitle(stringResource(R.string.song_of_day), ui.accent)
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(Corner).background(softGradient(mix(Color(paletteFor(t.title)), Color.Black, .45f))).tap { ui.vm.play(listOf(t), 0, false) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Thumb(t, Modifier.size(92.dp), Corner, true)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Label(t.title, size = 18.sp, weight = FontWeight.SemiBold, lines = 2)
            Label(artistName(t.artist), size = 14.sp, color = Color(0xE6FFFFFF))
            if (t.key in Store.likes) Label(stringResource(R.string.in_your_likes), size = 13.sp, color = LikeGreen)
            else if (t.album.isNotEmpty()) Label(t.album, size = 13.sp, color = Color(0xB3FFFFFF))
        }
        if (on) Bars(Color.White, ui.now.playing) else RoundPlay(stringResource(R.string.play_song, t.title), 46) { ui.vm.play(listOf(t), 0, false) }
    }
}

@Composable
fun RoundPlay(label: String, size: Int = 48, onClick: () -> Unit) =
    Box(Modifier.size(size.dp).clip(CircleShape).background(Color.White).tap(onClick = onClick), Alignment.Center) { Icon(Icons.play, Color.Black, size = (size * .42f).dp, label = label) }

@Composable
fun LibraryScreen(ui: Ui) {
    val played = remember(Store.recent, ui.catalog) { ui.songs(SongList.PLAYED).take(12) }
    val rows: List<Triple<Int, ImageVector, Screen>> = listOf(
        Triple(R.string.your_likes, Icons.heart, Screen.Songs(SongList.LIKES)), Triple(R.string.playlists, Icons.playlists, Screen.Playlists),
        Triple(R.string.albums, Icons.disc, Screen.Albums(false)), Triple(R.string.singles, Icons.disc, Screen.Albums(true)),
        Triple(R.string.artists, Icons.person, Screen.Artists), Triple(R.string.genres, Icons.grid, Screen.Genres),
        Triple(R.string.all_songs, Icons.note, Screen.Songs(SongList.ALL)), Triple(R.string.recently_added, Icons.clock, Screen.Songs(SongList.ADDED))
    )
    Page(ui) {
        item { ScreenTitle(stringResource(R.string.library), ui.accent) }
        items(rows) { (title, icon, screen) ->
            Row(Modifier.fillMaxWidth().tap { ui.nav.open(screen) }.height(54.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, Color.White, size = 25.dp)
                Label(stringResource(title), Modifier.weight(1f).padding(horizontal = 16.dp), 17.sp)
                Icon(Icons.chevron, ui.accent, size = 20.dp)
            }
        }
        if (played.isNotEmpty()) item {
            SectionTitle(stringResource(R.string.recently_played), ui.accent) { ui.nav.open(Screen.Songs(SongList.PLAYED)) }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                itemsIndexed(played, key = { _, t -> t.id }) { i, t ->
                    val on = ui.now.key == t.key
                    Column(Modifier.width(124.dp).tap { ui.vm.play(played, i) }) {
                        Thumb(t, Modifier.size(124.dp), Corner, true)
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (on) {
                                Bars(ui.accent, ui.now.playing)
                                Spacer(Modifier.width(6.dp))
                            }
                            Label(t.title, size = 14.sp, weight = FontWeight.SemiBold, color = if (on) ui.accent else Color.White)
                        }
                        Label(artistName(t.artist), size = 12.sp, color = if (on) ui.accent else Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(ui: Ui) {
    var query by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val c = ui.catalog
    val words = remember(query) { plain(query).split(' ').filter { it.isNotBlank() } }
    val found = remember(words, c) { if (words.isEmpty()) emptyList() else c.tracks.filter { t -> words.all { it in t.searchKey } }.take(200) }
    val artists = remember(words, c) { if (words.isEmpty()) emptyList() else c.artists.filter { a -> plain(a.name).let { n -> words.all { it in n } } }.take(6) }
    val albums = remember(words, c) { if (words.isEmpty()) emptyList() else c.albums.filter { a -> plain(a.name).let { n -> words.all { it in n } } }.take(12) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        ScreenTitle(stringResource(R.string.search), ui.accent)
        TextBox(query, stringResource(R.string.search_hint), ui.accent, Modifier.padding(horizontal = 16.dp), query.isEmpty(), ImeAction.Search, onDone = { keyboard?.hide() }) { query = it }
        Spacer(Modifier.height(8.dp))
        if (words.isEmpty()) Message(stringResource(R.string.search_empty))
        else if (found.isEmpty() && artists.isEmpty() && albums.isEmpty()) Message(stringResource(R.string.no_results))
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = ui.bottom) {
            items(artists, key = { "a:" + it.name }) { a -> GroupRow(a, Color.White) { keyboard?.hide(); ui.nav.open(Screen.ArtistPage(a.name)) } }
            itemsIndexed(found, key = { _, t -> t.id }) { i, t ->
                SongRow(t, ui.now, Modifier.padding(start = 16.dp, end = 4.dp), onMore = { keyboard?.hide(); ui.nav.sheet = Sheet.Song(t) }) {
                    keyboard?.hide()
                    ui.vm.play(found, i)
                }
            }
            if (albums.isNotEmpty()) item {
                SectionTitle(stringResource(R.string.albums), ui.accent)
                Strip(albums) { AlbumCard(ui, it, Modifier.width(140.dp), true) }
            }
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun GroupRow(a: Group, color: Color, onHold: () -> Unit = {}, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(remember { MutableInteractionSource() }, null, onLongClick = onHold, onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtistPhoto(a, Modifier.size(48.dp), CircleShape)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Label(a.name, size = 16.sp, weight = FontWeight.SemiBold, color = color)
            Label(songCount(a.tracks.size), size = 13.sp, color = Muted)
        }
    }
}
