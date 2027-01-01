package com.sonodial.player

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import kotlin.math.roundToInt
import java.util.Date

fun Modifier.aspect() = aspectRatio(1f)

@Composable
private fun Hairline() = Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(Color(0x1FFFFFFF)))

private fun LazyListScope.songRows(ui: Ui, songs: List<Track>, playlist: String? = null, detail: @Composable (Track) -> String = { "" }) =
    itemsIndexed(songs, key = { _, t -> t.id }) { i, t ->
        SongRow(t, ui.now, Modifier.padding(start = 16.dp, end = 4.dp), detail = detail(t), onMore = { ui.nav.sheet = Sheet.Song(t, playlist) }) { ui.vm.play(songs, i) }
    }

@Composable
fun SongsScreen(ui: Ui, list: SongList) {
    // Frozen while the list is open, so tapping a song in "Recently Played" does not move the rows.
    val songs = remember(list, ui.catalog, if (list == SongList.LIKES) Store.likes else 0) { ui.songs(list) }
    val name = stringResource(list.title)
    Page(ui) {
        item {
            ScreenTitle(name, ui.accent) { if (songs.isNotEmpty()) IconButton(Icons.dots, stringResource(R.string.options_for, name), size = 21.dp) { ui.nav.sheet = Sheet.ListMenu(name, songs) } }
            Label(songCount(songs.size), Modifier.padding(horizontal = 16.dp), 14.sp, color = Muted)
        }
        if (songs.isEmpty()) item { Message(stringResource(if (list == SongList.LIKES) R.string.no_likes else R.string.no_music)) }
        else item { PlayActions(Modifier.padding(vertical = 8.dp), { ui.vm.play(songs, 0, false) }) { ui.shuffle(songs) } }
        songRows(ui, songs)
    }
}

@Composable
fun AlbumsScreen(ui: Ui, singles: Boolean) {
    val rows = remember(ui.catalog, singles) { ui.catalog.albums.filter { (it.type != Release.ALBUM) == singles }.chunked(2) }
    Page(ui) {
        item { ScreenTitle(stringResource(if (singles) R.string.singles else R.string.albums), ui.accent) }
        if (rows.isEmpty()) item { Message(stringResource(if (singles) R.string.no_singles else R.string.no_albums)) }
        items(rows) { pair ->
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 18.dp), Arrangement.spacedBy(16.dp)) {
                pair.forEach { AlbumCard(ui, it, Modifier.weight(1f), singles) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ArtistsScreen(ui: Ui) {
    val artists = ui.catalog.artists
    Page(ui) {
        item {
            ScreenTitle(stringResource(R.string.artists), ui.accent)
            Label(pluralStringResource(R.plurals.artist_count, artists.size, artists.size), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), 13.sp, color = Soft)
            Hairline()
        }
        items(artists, key = { it.name }) { a ->
            GroupRow(a, if (a.tracks.any { it.key == ui.now.key }) ui.accent else Color.White, { ui.nav.sheet = Sheet.EditArtist(a.name) }) { ui.nav.open(Screen.ArtistPage(a.name)) }
            Hairline()
        }
    }
}

@Composable
fun GenresScreen(ui: Ui) {
    val rows = remember(ui.catalog) { ui.catalog.genres.withIndex().chunked(2) }
    Page(ui) {
        item { ScreenTitle(stringResource(R.string.genres), ui.accent, Modifier.padding(bottom = 6.dp)) }
        if (rows.isEmpty()) item { Message(stringResource(R.string.no_genres)) }
        items(rows) { pair ->
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), Arrangement.spacedBy(14.dp)) {
                pair.forEach { (i, g) ->
                    val c = genreColor(i)
                    Column(Modifier.weight(1f).height(138.dp).clip(Corner).background(mix(c, Background, .42f)).tap { ui.nav.open(Screen.GenrePage(g.name)) }.padding(16.dp), Arrangement.Bottom) {
                        Label(g.name, size = 17.sp, weight = FontWeight.SemiBold, lines = 2)
                        Label(songCount(g.tracks.size), size = 13.sp, color = Color(0xCCFFFFFF))
                        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(c))
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PlusRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(Corner).background(Color(0xFF242426)), Alignment.Center) { Icon(icon, Color.White, size = 25.dp) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Label(title, size = 16.sp, weight = FontWeight.SemiBold)
            if (detail.isNotEmpty()) Label(detail, size = 13.sp, color = Muted, lines = 2)
        }
    }
}

@Composable
fun PlaylistsScreen(ui: Ui) {
    Page(ui) {
        item { ScreenTitle(stringResource(R.string.playlists), ui.accent) }
        item {
            PlusRow(Icons.plus, stringResource(R.string.new_playlist), "") { ui.nav.sheet = Sheet.NewPlaylist(emptyList()) }
            PlusRow(Icons.rules, stringResource(R.string.new_smart), stringResource(R.string.smart_about)) { ui.nav.draft = SmartPlaylist("", "") }
        }
        if (Store.smart.isNotEmpty()) item { SectionTitle(stringResource(R.string.smart), ui.accent) }
        items(Store.smart, key = { it.id }) { p ->
            val n = remember(p, ui.catalog, Store.plays, Store.likes) { p.cut(ui.vm.find(p).size) }
            Row(Modifier.fillMaxWidth().tap { ui.nav.open(Screen.SmartPage(p.id)) }.padding(start = 16.dp, end = 4.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                SmartCover(p, 56.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Label(p.name, size = 16.sp, weight = FontWeight.SemiBold)
                    Label("${songCount(n)} · ${rulesText(p)}", size = 13.sp, color = Muted)
                }
                IconButton(Icons.dots, stringResource(R.string.options_for, p.name), box = 40.dp, size = 20.dp) { ui.nav.sheet = Sheet.SmartMenu(p.id) }
            }
        }
        if (Store.playlists.isNotEmpty() && Store.smart.isNotEmpty()) item { SectionTitle(stringResource(R.string.your_playlists), ui.accent) }
        items(Store.playlists, key = { it.id }) { p ->
            val songs = ui.vm.pick(p.keys)
            Row(Modifier.fillMaxWidth().tap { ui.nav.open(Screen.PlaylistPage(p.id)) }.padding(start = 16.dp, end = 4.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Mosaic(songs, Modifier.size(56.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Label(p.name, size = 16.sp, weight = FontWeight.SemiBold)
                    Label(songCount(songs.size), size = 13.sp, color = Muted)
                }
                IconButton(Icons.dots, stringResource(R.string.options_for, p.name), box = 40.dp, size = 20.dp) { ui.nav.sheet = Sheet.PlaylistMenu(p.id) }
            }
        }
    }
}

/** Page of a list of songs: colour or cover on top, name, play and shuffle. */
@Composable
private fun ListPage(
    ui: Ui, name: String, color: Color, songs: List<Track>, detail: String = "", playlist: String? = null, empty: Int = R.string.no_music,
    onMenu: () -> Unit = { ui.nav.sheet = Sheet.ListMenu(name, songs) }, value: @Composable (Track) -> String = { "" }, art: (@Composable () -> Unit)? = null
) {
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = ui.bottom) {
            item {
                Column(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to mix(color, Color.White, .08f), .45f to mix(color, Background, .2f), 1f to Background)).windowInsetsPadding(WindowInsets.statusBars),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(Modifier.fillMaxWidth().padding(end = 4.dp), Arrangement.End) { IconButton(Icons.dots, stringResource(R.string.options_for, name), size = 21.dp, onClick = onMenu) }
                    if (art != null) art() else Spacer(Modifier.height(120.dp))
                    Label(name, Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp), 24.sp, FontWeight.SemiBold, lines = 2, align = TextAlign.Center)
                    Label(if (detail.isEmpty()) songCount(songs.size) else "${songCount(songs.size)} · $detail", Modifier.padding(horizontal = 24.dp, vertical = 4.dp), 14.sp, color = Color(0xCCFFFFFF), lines = 3, align = TextAlign.Center)
                    if (songs.isNotEmpty()) PlayActions(Modifier.padding(top = 10.dp, bottom = 12.dp), { ui.vm.play(songs, 0, false) }) { ui.shuffle(songs) }
                }
            }
            if (songs.isEmpty()) item { Message(stringResource(empty)) }
            songRows(ui, songs, playlist, value)
        }
    }
}

@Composable
fun GenrePage(ui: Ui, name: String) {
    val i = ui.catalog.genres.indexOfFirst { it.name == name }
    ListPage(ui, name, genreColor(i.coerceAtLeast(0)), ui.catalog.genres.getOrNull(i)?.tracks.orEmpty())
}

@Composable
fun QualityPage(ui: Ui, q: Quality) = ListPage(ui, qualityName(q), Color(bpmColor(qualityBpm(q))), ui.catalog.qualities.find { it.first == q }?.second.orEmpty()) {
    Box(Modifier.height(120.dp), Alignment.Center) { Icon(Icons.of(q), Color.White, size = 76.dp) }
}

@Composable
fun BpmPage(ui: Ui, bpm: Int) {
    val songs = remember(ui.catalog, bpm) { ui.catalog.own.filter { it.bpm == bpm } }
    ListPage(ui, if (bpm == 0) stringResource(R.string.no_bpm) else "$bpm BPM", if (bpm == 0) Color(0xFF55555A) else Color(bpmColor(bpm)), songs)
}

@Composable
fun PlaylistPage(ui: Ui, id: String) {
    val p = Store.playlists.find { it.id == id } ?: return
    val songs = remember(p, ui.catalog) { ui.vm.pick(p.keys) }
    ListPage(
        ui, p.name, Color(paletteFor(p.name)), songs, songs.sumOf { it.durationMs }.let { if (it > 0) clock(it) else "" }, id, onMenu = { ui.nav.sheet = Sheet.PlaylistMenu(id) }
    ) { Mosaic(songs, Modifier.size(190.dp).shadow(16.dp, Corner)) }
}

@Composable
fun SmartPage(ui: Ui, id: String) {
    val p = Store.smart.find { it.id == id } ?: return
    // Worked out when the page opens: counting a play must not move the rows under the finger.
    val songs = remember(p, ui.catalog) { ui.vm.find(p).let { it.take(p.cut(it.size)) } }
    val r = p.rules.firstOrNull()
    val color = when (r?.field) {
        Field.BPM -> Color(bpmColor((r.low + r.high) / 2))
        Field.QUALITY -> r.values.firstOrNull()?.let { Color(bpmColor(qualityBpm(Quality.valueOf(it)))) }
        Field.GENRE, Field.ARTIST -> r.values.firstOrNull()?.let { Color(paletteFor(it)) }
        else -> null
    } ?: Color(0xFF3F4A63)
    val plays = Store.plays
    ListPage(
        ui, p.name, mix(color, Color.Black, .25f), songs, rulesText(p), empty = R.string.smart_empty, onMenu = { ui.nav.sheet = Sheet.SmartMenu(id) },
        value = { t ->
            when {
                p.order == Order.PLAYS && p.rules.none { it.field == Field.BPM } -> plays[t.key]?.let { pluralStringResource(R.plurals.play_count, it, it) }.orEmpty()
                p.order == Order.ADDED -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t.addedSec * 1000))
                t.bpm > 0 && (p.order == Order.BPM || p.rules.any { it.field == Field.BPM }) -> "${t.bpm} BPM"
                else -> ""
            }
        }
    ) { SmartCover(p, 190.dp) }
}

@Composable
private fun coverOf(t: Track): Cover? {
    val context = LocalContext.current
    var c by remember(t.id, Art.version) { mutableStateOf(Art.cachedCover(t)) }
    LaunchedEffect(t.id, Art.version) { if (c == null) c = Art.cover(context, t) }
    return c
}

private val triedCovers = HashSet<Long>()

@Composable
fun AlbumPage(ui: Ui, id: Long) {
    val a = ui.catalog.album(id) ?: return
    val cover = coverOf(a.tracks[0])
    // An album without a cover looks for one by itself, once.
    LaunchedEffect(cover, Store.autoInfo) {
        if (cover != null && cover.image == null && Store.autoInfo && a.artist.isNotEmpty() && triedCovers.add(a.id)) Info.albumCover(a.artist, a.name).picture?.let { ui.vm.saveCover(a.tracks.map { it.key }, it) }
    }
    val total = clock(a.tracks.sumOf { it.durationMs })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ui.bottom) {
        item {
            Box(Modifier.fillMaxWidth()) {
                val b = cover?.blurred
                if (b != null) Image(b, null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x40000000), .5f to Color(0x99000000), 1f to Background)))
                Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(Icons.back, stringResource(R.string.back)) { ui.nav.back() }
                    }
                    val image = cover?.image
                    Box(Modifier.size(210.dp).shadow(18.dp, Corner).clip(Corner)) {
                        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
                        else Thumb(a.tracks[0], Modifier.fillMaxSize(), Corner, true)
                    }
                    Label(a.name, Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp), 23.sp, FontWeight.SemiBold, lines = 2, align = TextAlign.Center)
                    val type = releaseName(a.type) + if (a.year > 0) " (${a.year})" else ""
                    Label("$type · ${songCount(a.tracks.size)} · $total", Modifier.padding(top = 4.dp), 14.sp, color = Color(0xCCFFFFFF))
                    val artist = ui.catalog.artist(a.artist)
                    if (artist != null) Row(Modifier.tap { ui.nav.open(Screen.ArtistPage(artist.name)) }.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                        ArtistPhoto(artist, Modifier.size(24.dp), CircleShape)
                        Label(artist.name, Modifier.padding(start = 8.dp), 16.sp, FontWeight.SemiBold)
                    }
                    Actions(ui, a.name, a.tracks, Sheet.ListMenu(a.name, a.tracks, album = a))
                    About(a.name, a.artist, Modifier.fillMaxWidth())
                }
            }
        }
        songRows(ui, a.tracks)
        if (a.year > 0) item { Label("${a.year}", Modifier.padding(horizontal = 16.dp, vertical = 14.dp), 14.sp, color = Muted) }
    }
}

@Composable
private fun Actions(ui: Ui, name: String, songs: List<Track>, menu: Sheet) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Icons.dots, stringResource(R.string.options_for, name), size = 21.dp) { ui.nav.sheet = menu }
        Spacer(Modifier.weight(1f))
        IconButton(Icons.shuffle, stringResource(R.string.shuffle)) { ui.shuffle(songs) }
        Spacer(Modifier.width(16.dp))
        RoundPlay(stringResource(R.string.play)) { ui.vm.play(songs, 0, false) }
    }
}

@Composable
fun ArtistPage(ui: Ui, name: String) {
    val a = ui.catalog.artist(name) ?: return
    val albums = remember(ui.catalog, name) { ui.catalog.albums.filter { it.artist.equals(name, true) }.sortedByDescending { it.year } }
    val songs = remember(ui.catalog, name) { a.tracks.sortedByDescending { Store.plays[it.key] ?: 0 } }
    Page(ui) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) { IconButton(Icons.back, stringResource(R.string.back)) { ui.nav.back() } }
            ArtistPhoto(a, Modifier.padding(start = 16.dp, top = 4.dp).size(128.dp), CircleShape, true)
            Label(a.name, Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp), 24.sp, FontWeight.SemiBold, lines = 2)
            Label(songCount(songs.size) + if (albums.isEmpty()) "" else " · " + pluralStringResource(R.plurals.release_count, albums.size, albums.size), Modifier.padding(horizontal = 16.dp, vertical = 2.dp), 14.sp, color = Muted)
            Actions(ui, a.name, songs, Sheet.ListMenu(a.name, songs, artist = a))
            About(a.name, null)
        }
        if (albums.isNotEmpty()) item {
            SectionTitle(stringResource(R.string.discography), ui.accent)
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(albums) { AlbumCard(ui, it, Modifier.width(140.dp), true, false) }
            }
        }
        item { SectionTitle(stringResource(R.string.songs_title), ui.accent) }
        songRows(ui, songs)
    }
}

@Composable
private fun Setting(title: String, detail: String = "", trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(title, size = 17.sp, lines = 2)
            if (detail.isNotEmpty()) Label(detail, size = 13.sp, color = Muted, lines = 4)
        }
        trailing?.invoke()
    }
}

@Composable
private fun Switch(on: Boolean, accent: Color) {
    Box(Modifier.padding(start = 16.dp).size(46.dp, 27.dp).clip(CircleShape).background(if (on) mix(accent, Color.Black, .25f) else Color(0xFF3A3A3D)).padding(3.dp)) {
        Box(Modifier.offset(x = if (on) 19.dp else 0.dp).size(21.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun SettingsScreen(ui: Ui) {
    val context = LocalContext.current
    val vm = ui.vm
    val done = stringResource(R.string.backup)
    val saved = stringResource(R.string.backup_saved)
    val failed = stringResource(R.string.backup_failed)
    val bad = stringResource(R.string.backup_bad)
    val r = context.resources
    fun notice(text: String) { ui.nav.sheet = Sheet.Notice(done, text) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri) { notice(if (it) saved else failed) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackup(uri) { notice(if (it == null) bad else r.getString(R.string.backup_loaded, it.likes, it.songs, it.missing)) }
    }
    Page(ui) {
        item {
            ScreenTitle(stringResource(R.string.settings), ui.accent)
            SectionTitle(stringResource(R.string.local_music), ui.accent)
            Setting(stringResource(R.string.filter), stringResource(R.string.filter_about), { Switch(Store.filter, ui.accent) }) {
                Store.keepFilter(!Store.filter)
                vm.rescan()
            }
            Setting(stringResource(R.string.folders_in), if (Store.foldersIn.isEmpty()) stringResource(R.string.all_folders) else pluralStringResource(R.plurals.folders, Store.foldersIn.size, Store.foldersIn.size)) { ui.nav.sheet = Sheet.Folders(false) }
            Setting(stringResource(R.string.folders_out), if (Store.foldersOut.isEmpty()) stringResource(R.string.none) else pluralStringResource(R.plurals.folders, Store.foldersOut.size, Store.foldersOut.size)) { ui.nav.sheet = Sheet.Folders(true) }
            Setting(stringResource(R.string.duplicates), stringResource(R.string.duplicates_about)) { ui.nav.open(Screen.Duplicates) }
            if (Store.hidden.isNotEmpty()) Setting(stringResource(R.string.show_hidden), songCount(Store.hidden.size)) {
                Store.unhideAll()
                vm.refresh()
            }
            SectionTitle(stringResource(R.string.playback), ui.accent)
            val fade = Store.crossfade
            Setting("Crossfade", if (fade == 0) stringResource(R.string.gapless) else stringResource(R.string.seconds, fade), { Switch(fade > 0, ui.accent) }) { Store.keepCrossfade(if (fade > 0) 0 else Store.crossfadeLast) }
            if (fade > 0) Line((fade - 1) / 11f, "Crossfade", Modifier.fillMaxWidth().padding(horizontal = 16.dp), scrolls = true, onChange = { Store.keepCrossfade(1 + (it * 11).roundToInt()) })
            val modes = listOf("auto" to stringResource(R.string.saver_auto), "on" to stringResource(R.string.saver_on), "off" to stringResource(R.string.off))
            val levels = listOf("64" to stringResource(R.string.q_low), "96" to stringResource(R.string.q_std), "128" to stringResource(R.string.q_high))
            val saver = stringResource(R.string.saver)
            val level = stringResource(R.string.saver_quality)
            Setting(saver, modes.first { it.first == Store.saver }.second) { ui.nav.sheet = Sheet.Choice(saver, modes, Store.saver) { Store.keepSaver(it, Store.saverKbps) } }
            if (Store.saver != "off") Setting(level, levels.firstOrNull { it.first == "${Store.saverKbps}" }?.second.orEmpty()) { ui.nav.sheet = Sheet.Choice(level, levels, "${Store.saverKbps}") { Store.keepSaver(Store.saver, it.toInt()) } }
            SectionTitle(stringResource(R.string.appearance), ui.accent)
            val language = stringResource(R.string.language)
            val phone = stringResource(R.string.language_about)
            val activity = context as? android.app.Activity
            Setting(language, LANGUAGES.find { it.first == Store.language }?.second ?: phone) {
                ui.nav.sheet = Sheet.Choice(language, listOf("" to phone) + LANGUAGES, Store.language) {
                    Store.keepLanguage(it)
                    activity?.recreate()
                }
            }
            Setting(stringResource(R.string.app_icon), iconName()) { ui.nav.sheet = Sheet.IconSheet }
            SectionTitle(stringResource(R.string.services), ui.accent)
            Setting(stringResource(R.string.auto_info), stringResource(R.string.auto_info_about), { Switch(Store.autoInfo, ui.accent) }) { Store.keepAutoInfo(!Store.autoInfo) }
            Setting("Last.fm", if (Store.lastFm.session.isEmpty()) stringResource(R.string.not_connected) else Store.lastFm.user) { ui.nav.sheet = Sheet.LastFmSheet }
            Setting("Audius", stringResource(if (Store.audiusKey.isEmpty()) R.string.no_key else R.string.own_key)) { ui.nav.sheet = Sheet.AudiusSheet }
            SectionTitle(stringResource(R.string.lyrics), ui.accent)
            Setting(stringResource(R.string.auto_lyrics), stringResource(R.string.auto_lyrics_about), { Switch(Store.autoLyrics, ui.accent) }) { Store.keepAutoLyrics(!Store.autoLyrics) }
            SectionTitle(stringResource(R.string.audio_quality), ui.accent)
            Label(stringResource(R.string.q_about), Modifier.padding(horizontal = 16.dp), 14.sp, color = Soft, lines = 12)
            SectionTitle(done, ui.accent)
            Setting(stringResource(R.string.backup_export), stringResource(R.string.backup_export_about)) { export.launch("Sonodial respaldo.json") }
            Setting(stringResource(R.string.backup_import), stringResource(R.string.backup_import_about)) { import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
            Label("Sonodial Beta ${stringResource(R.string.version)}", Modifier.fillMaxWidth().padding(24.dp), 13.sp, color = Muted, align = TextAlign.Center)
        }
    }
}

val LANGUAGES = listOf("es" to "Español", "en" to "English", "pt" to "Português", "fr" to "Français", "de" to "Deutsch", "it" to "Italiano")

/** Repeated songs. The best copy of each one stays; the others can be taken out of the library. */
@Composable
fun DuplicatesScreen(ui: Ui) {
    val groups = remember(ui.catalog) { repeated(ui.catalog.own) }
    var out by remember(groups) { mutableStateOf(groups.flatMap { it.drop(1) }.map { it.key }.toSet()) }
    Page(ui) {
        item {
            ScreenTitle(stringResource(R.string.duplicates), ui.accent)
            if (groups.isNotEmpty()) {
                Label(stringResource(R.string.duplicates_hint), Modifier.padding(horizontal = 16.dp), 14.sp, color = Muted, lines = 3)
                WhiteButton(stringResource(R.string.remove_count, out.size), Modifier.padding(16.dp), out.isNotEmpty()) { ui.vm.hideAll(out) }
            }
        }
        if (groups.isEmpty()) item { Message(stringResource(R.string.no_duplicates)) }
        groups.forEach { g ->
            item { Hairline() }
            items(g, key = { it.id }) { t ->
                val on = t.key in out
                SongRow(t, ui.now, Modifier.padding(start = 16.dp, end = 16.dp), detail = listOf(t.ext.uppercase(), if (t.kbps > 0) "${t.kbps} kbps" else "").filter { it.isNotEmpty() }.joinToString(" "), trailing = { Mark(on) }) {
                    out = if (on) out - t.key else out + t.key
                }
            }
        }
    }
}
