package com.sonodial.player

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Panel that comes up from the bottom. It follows the finger and closes when it is dragged down. */
@Composable
fun BottomPanel(cover: Cover?, open: Boolean, onClose: () -> Unit, onGone: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(1f) }
    var height by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(open) {
        shift.animateTo(if (open) 0f else 1f, tween(260, easing = EASE))
        if (!open) onGone()
    }
    BackHandler(open, onClose)
    val drag = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0 || shift.value <= 0f) return Offset.Zero
                val to = (shift.value + available.y / height).coerceAtLeast(0f)
                val used = (to - shift.value) * height
                scope.launch { shift.snapTo(to) }
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
                scope.launch { shift.snapTo((shift.value + available.y / height).coerceAtMost(1f)) }
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (shift.value <= 0f) return Velocity.Zero
                if (available.y > 900 || shift.value > .4f) onClose() else scope.launch { shift.animateTo(0f, tween(200)) }
                return available
            }
        }
    }
    val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - shift.value }.background(Color(0x99000000)).tap(onClick = onClose))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(top = 40.dp)
                .onSizeChanged { height = it.height.toFloat().coerceAtLeast(1f) }
                .graphicsLayer { translationY = shift.value * height }
                .clip(shape).border(1.dp, Outline, shape).tap { }
        ) {
            Frosted(cover, Modifier.matchParentSize(), .66f)
            Column(
                Modifier.fillMaxWidth().imePadding().nestedScroll(drag).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(top = 14.dp, bottom = 12.dp)
            ) { content() }
        }
    }
}

@Composable
fun Sheets(ui: Ui) {
    val nav = ui.nav
    val wanted = nav.sheet
    var shown by remember { mutableStateOf<Sheet?>(null) }
    if (wanted != null && shown != wanted) shown = wanted
    val s = shown ?: return
    BottomPanel(ui.vm.cover, wanted != null, { nav.sheet = null }, { if (nav.sheet == null) shown = null }) { key(s) { SheetBody(ui, s) } }
}

@Composable
private fun Head(text: String) = Label(text, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), 14.sp, color = Soft)

@Composable
private fun Item(icon: ImageVector?, text: String, tint: Color = Color.White, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).height(50.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, tint, size = 23.dp)
        Label(text, Modifier.weight(1f).padding(start = if (icon != null) 18.dp else 0.dp), 16.sp, FontWeight.SemiBold)
        trailing?.invoke()
    }
}

@Composable
fun WhiteButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.graphicsLayer { alpha = if (enabled) 1f else .4f }.clip(Corner).background(Color.White).tap { if (enabled) onClick() }.height(46.dp).padding(horizontal = 24.dp), Alignment.Center) {
        Label(text, weight = FontWeight.SemiBold, color = Color.Black)
    }
}

@Composable
private fun SheetBody(ui: Ui, s: Sheet) {
    val nav = ui.nav
    val vm = ui.vm
    fun close() { nav.sheet = null }
    when (s) {
        is Sheet.Song -> {
            val t = s.track
            val liked = t.key in Store.likes
            Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(t, Modifier.size(46.dp), ThumbCorner)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Label(t.title, size = 16.sp, weight = FontWeight.SemiBold)
                    Label(artistName(t.artist), size = 13.sp, color = Muted)
                }
            }
            Item(Icons.playNext, stringResource(R.string.play_next)) { vm.playNext(t); close() }
            Item(if (liked) Icons.heartFull else Icons.heart, stringResource(if (liked) R.string.remove_like else R.string.add_like), if (liked) LikeGreen else Color.White) { Store.setLiked(t.key, !liked); close() }
            Item(Icons.plusCircle, stringResource(R.string.add_to_playlist)) { nav.sheet = Sheet.AddTo(listOf(t)) }
            if (s.playlist != null) Item(Icons.close, stringResource(R.string.remove_from_playlist)) { Store.change(s.playlist) { p -> p.copy(keys = p.keys - t.key) }; close() }
            val album = ui.catalog.album(t.albumId)
            if (t.album.isNotEmpty() && album != null) Item(Icons.disc, stringResource(R.string.go_album)) { close(); nav.show(Screen.AlbumPage(t.albumId)) }
            if (ui.catalog.artist(t.mainArtist) != null) Item(Icons.person, stringResource(R.string.go_artist)) { close(); nav.show(Screen.ArtistPage(t.mainArtist)) }
            Item(Icons.share, stringResource(R.string.share_story)) { close(); nav.story = Story(t.title, t.artist, t) }
            Item(Icons.edit, stringResource(R.string.edit_info)) { nav.sheet = Sheet.EditInfo(t) }
            Item(Icons.info, stringResource(R.string.file_info)) { nav.sheet = Sheet.Info(t) }
            Item(Icons.trash, stringResource(R.string.hide)) { vm.hide(t); close() }
        }
        is Sheet.AddTo -> {
            Head(stringResource(R.string.saved_in))
            Item(Icons.plus, stringResource(R.string.new_playlist)) { nav.sheet = Sheet.NewPlaylist(s.tracks) }
            val keys = s.tracks.map { it.key }
            Store.playlists.forEach { p ->
                val inside = p.keys.containsAll(keys)
                Check(p.name, inside, { Mosaic(vm.pick(p.keys), Modifier.size(42.dp), ThumbCorner) }) { on ->
                    Store.change(p.id) { it.copy(keys = if (on) it.keys - keys.toSet() else (it.keys + keys).distinct()) }
                    if (Store.playlists.none { it.id == p.id }) nav.forget(p.id)
                }
            }
        }
        is Sheet.NewPlaylist -> NameForm(stringResource(R.string.new_playlist), "", stringResource(R.string.create), ui.accent) { name ->
            if (s.tracks.isEmpty()) nav.sheet = Sheet.PickSongs(name)
            else {
                Store.create(name, s.tracks.map { it.key })
                close()
            }
        }
        is Sheet.PickSongs -> PickSongs(ui, s.name)
        is Sheet.Rename -> NameForm(stringResource(R.string.rename), Store.playlists.find { it.id == s.id }?.name.orEmpty(), stringResource(R.string.save), ui.accent) { name ->
            Store.change(s.id) { it.copy(name = name) }
            close()
        }
        is Sheet.PlaylistMenu -> {
            val p = Store.playlists.find { it.id == s.id }
            val songs = p?.let { vm.pick(it.keys) }.orEmpty()
            Head(p?.name.orEmpty())
            Item(Icons.play, stringResource(R.string.play)) { vm.play(songs, 0, false); close() }
            Item(Icons.shuffle, stringResource(R.string.shuffle)) { ui.shuffle(songs); close() }
            Item(Icons.edit, stringResource(R.string.rename)) { nav.sheet = Sheet.Rename(s.id) }
            Item(Icons.trash, stringResource(R.string.delete_playlist)) { nav.sheet = Sheet.Delete(s.id, p?.name.orEmpty()) }
        }
        is Sheet.SmartMenu -> {
            val p = Store.smart.find { it.id == s.id }
            Head(p?.name.orEmpty())
            if (p != null) {
                Item(Icons.play, stringResource(R.string.play)) { vm.play(vm.find(p).let { it.take(p.cut(it.size)) }, 0, false); close() }
                Item(Icons.shuffle, stringResource(R.string.shuffle)) { ui.shuffle(vm.find(p).let { it.take(p.cut(it.size)) }); close() }
                Item(Icons.rules, stringResource(R.string.edit_rules)) { close(); nav.draft = p }
                Item(Icons.trash, stringResource(R.string.delete_playlist)) { nav.sheet = Sheet.Delete(s.id, p.name) }
            }
        }
        is Sheet.Delete -> {
            Label(stringResource(R.string.delete_ask, s.name), Modifier.padding(horizontal = 20.dp), 18.sp, FontWeight.SemiBold, lines = 3)
            Label(stringResource(R.string.delete_about), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), 14.sp, color = Soft, lines = 3)
            Buttons(stringResource(R.string.delete), true, ::close) {
                nav.forget(s.id)
                Store.delete(s.id)
                close()
            }
        }
        is Sheet.ListMenu -> {
            Head(s.title)
            Item(Icons.playNext, stringResource(R.string.play_next)) { vm.playNext(s.tracks); close() }
            Item(Icons.plusCircle, stringResource(R.string.add_to_playlist)) { nav.sheet = Sheet.AddTo(s.tracks) }
            Item(Icons.shuffle, stringResource(R.string.shuffle)) { ui.shuffle(s.tracks); close() }
            if (s.album != null || s.artist != null) Item(Icons.share, stringResource(R.string.share_story)) { close(); nav.story = Story(s.title, s.album?.artist.orEmpty(), s.tracks[0]) }
            if (s.album != null) Item(Icons.edit, stringResource(R.string.edit_album)) { nav.sheet = Sheet.EditAlbum(s.album) }
            if (s.artist != null) Item(Icons.edit, stringResource(R.string.edit_artist)) { nav.sheet = Sheet.EditArtist(s.artist.name) }
        }
        is Sheet.EditAlbum -> EditAlbum(ui, s.album)
        is Sheet.EditArtist -> EditArtist(ui, s.name)
        is Sheet.EditLyrics -> EditLyrics(ui, s.track)
        is Sheet.Folders -> Folders(ui, s.without)
        is Sheet.IconSheet -> IconPicker(::close)
        is Sheet.LastFmSheet -> LastFmForm(ui)
        is Sheet.AudiusSheet -> AudiusForm(ui)
        is Sheet.Choice -> {
            Head(s.title)
            s.options.forEach { (id, name) -> Item(null, name, trailing = { if (id == s.selected) Mark(true) }) { close(); s.pick(id) } }
        }
        is Sheet.Info -> Info(s.track)
        is Sheet.EditInfo -> EditInfo(ui, s.track)
        is Sheet.Timer -> Timer(ui)
        is Sheet.Notice -> {
            Label(s.title, Modifier.padding(horizontal = 20.dp), 18.sp, FontWeight.SemiBold)
            Label(s.text, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), 15.sp, color = Soft, lines = 6)
            WhiteButton(stringResource(R.string.ok), Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { close() }
        }
    }
}

@Composable
private fun Check(name: Any, on: Boolean, picture: @Composable () -> Unit, onClick: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().tap { onClick(on) }.height(58.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp), Alignment.Center) { picture() }
        Label(if (name is Int) stringResource(name) else name as String, Modifier.weight(1f).padding(horizontal = 14.dp), 16.sp, FontWeight.SemiBold)
        Mark(on)
    }
}

@Composable
fun Mark(on: Boolean) {
    Box(Modifier.size(24.dp).clip(CircleShape).background(if (on) LikeGreen else Color.Transparent).border(1.5.dp, if (on) LikeGreen else Color(0x80FFFFFF), CircleShape), Alignment.Center) {
        if (on) Icon(Icons.check, Color.Black, size = 16.dp)
    }
}

@Composable
private fun Buttons(ok: String, enabled: Boolean, onCancel: () -> Unit, onOk: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.End, Alignment.CenterVertically) {
        Box(Modifier.tap(onClick = onCancel).height(46.dp).padding(horizontal = 20.dp), Alignment.Center) { Label(stringResource(R.string.cancel), weight = FontWeight.SemiBold) }
        WhiteButton(ok, enabled = enabled, onClick = onOk)
    }
}

@Composable
private fun NameForm(title: String, start: String, ok: String, accent: Color, onOk: (String) -> Unit) {
    val nav = androidx.lifecycle.viewmodel.compose.viewModel<PlayerViewModel>().nav
    var name by remember { mutableStateOf(start) }
    fun go() { if (name.isNotBlank()) onOk(name.trim()) }
    Label(title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp), 18.sp, FontWeight.SemiBold)
    TextBox(name, stringResource(R.string.playlist_name), accent, Modifier.padding(horizontal = 20.dp), onDone = ::go) { name = it.take(60) }
    Buttons(ok, name.isNotBlank(), { nav.sheet = null }, ::go)
}

/** A new playlist needs songs: pick them right after giving it a name. */
@Composable
private fun PickSongs(ui: Ui, name: String) {
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(emptyList<String>()) }
    val words = plain(query).split(' ').filter { it.isNotBlank() }
    val all = ui.catalog.added
    val found = remember(query, all) { all.asSequence().filter { t -> words.all { it in t.searchKey } }.take(60).toList() }
    val focus = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(name, size = 18.sp, weight = FontWeight.SemiBold)
            Label(songCount(picked.size), size = 13.sp, color = Muted)
        }
        WhiteButton(stringResource(R.string.create), enabled = picked.isNotEmpty()) {
            val p = Store.create(name, picked)
            ui.nav.sheet = null
            ui.nav.open(Screen.PlaylistPage(p.id))
        }
    }
    TextBox(query, stringResource(R.string.search_hint), ui.accent, Modifier.padding(horizontal = 20.dp), onDone = { focus.clearFocus() }) { query = it }
    Spacer(Modifier.height(6.dp))
    found.forEach { t ->
        key(t.key) {
            val on = t.key in picked
            Row(Modifier.fillMaxWidth().tap { picked = if (on) picked - t.key else picked + t.key }.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumb(t, Modifier.size(46.dp), ThumbCorner)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Label(t.title, size = 16.sp, weight = FontWeight.SemiBold)
                    Label(artistName(t.artist), size = 13.sp, color = Muted)
                }
                Mark(on)
            }
        }
    }
    if (found.isEmpty()) Message(stringResource(R.string.no_results))
}

@Composable
private fun Info(t: Track) {
    Label(t.title, Modifier.padding(horizontal = 20.dp), 18.sp, FontWeight.SemiBold, lines = 2)
    Spacer(Modifier.height(8.dp))
    val tags = t.tags ?: Tags()
    val rows = listOf(
        R.string.artist to t.artist, R.string.album to t.album, R.string.genre to t.genre, R.string.bpm to if (t.bpm > 0) "${t.bpm}" else "",
        R.string.year to if (tags.year > 0) "${tags.year}" else "", R.string.duration to clock(t.durationMs),
        R.string.quality to (t.quality?.let { qualityName(it) }.orEmpty()),
        R.string.format to listOf(t.ext.uppercase(), if (t.kbps > 0) "${t.kbps} kbps" else "", if (tags.bits > 0) "${tags.bits} bits" else "", if (tags.rate > 0) String.format(Locale.US, "%.1f kHz", tags.rate / 1000f) else "").filter { it.isNotEmpty() }.joinToString(" · "),
        R.string.size to String.format(Locale.US, "%.1f MB", t.size / 1_048_576f), R.string.plays to "${Store.plays[t.key] ?: 0}", R.string.file to t.folder + t.name + "." + t.ext
    )
    rows.forEach { (name, v) ->
        if (v.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 7.dp)) {
            Label(stringResource(name), Modifier.weight(.38f), 15.sp, color = Muted)
            Label(v, Modifier.weight(.62f), 15.sp, lines = 4)
        }
    }
}

@Composable
private fun EditInfo(ui: Ui, t: Track) {
    var title by remember { mutableStateOf(t.title) }
    var artist by remember { mutableStateOf(t.artist) }
    var album by remember { mutableStateOf(t.album) }
    var genre by remember { mutableStateOf(t.genre) }
    var year by remember { mutableStateOf(t.tags?.year?.takeIf { it > 0 }?.toString().orEmpty()) }
    var bpm by remember { mutableStateOf(if (t.bpm > 0) "${t.bpm}" else "") }
    Label(stringResource(R.string.edit_info), Modifier.padding(horizontal = 20.dp), 18.sp, FontWeight.SemiBold)
    Label(stringResource(R.string.edit_about), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), 13.sp, color = Muted, lines = 3)
    @Composable
    fun line(name: Int, v: String, digits: Boolean = false, focus: Boolean = false, set: (String) -> Unit) {
        Label(stringResource(name), Modifier.padding(start = 20.dp, top = 10.dp, bottom = 5.dp), 13.sp, color = Soft)
        TextBox(v, "", ui.accent, Modifier.padding(horizontal = 20.dp), focus, type = if (digits) KeyboardType.Number else KeyboardType.Text) { set(if (digits) it.filter(Char::isDigit).take(4) else it) }
    }
    CoverRow(ui, t, listOf(t.key), artist, album)
    line(R.string.title, title, focus = true) { title = it }
    line(R.string.artist, artist) { artist = it }
    line(R.string.album, album) { album = it }
    line(R.string.genre, genre) { genre = it }
    line(R.string.year, year, true) { year = it }
    line(R.string.bpm, bpm, true) { bpm = it.take(3) }
    Item(Icons.lyrics, stringResource(R.string.edit_lyrics)) { ui.nav.sheet = Sheet.EditLyrics(t) }
    if (t.key in Store.edits) Item(null, stringResource(R.string.edit_undo), Color.White) { ui.vm.saveInfo(t, null); ui.nav.sheet = null }
    Buttons(stringResource(R.string.save), title.isNotBlank(), { ui.nav.sheet = null }) {
        ui.vm.saveInfo(t, Edit(title.trim(), artist.trim(), album.trim(), genre.trim(), year.toIntOrNull() ?: 0, bpm.toIntOrNull() ?: 0))
        ui.nav.sheet = null
    }
}

@Composable
private fun Timer(ui: Ui) {
    val ends = Sleep.endsAt
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(ends) {
        while (ends != null) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    Head(stringResource(R.string.timer))
    if (ends != null) Label(stringResource(R.string.timer_left, clock((ends - now).coerceAtLeast(0))), Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), 18.sp, FontWeight.SemiBold, LikeGreen, numbers = true)
    for (m in listOf(5, 10, 15, 30, 45)) Item(null, stringResource(R.string.minutes, m)) { Sleep.set(m); ui.nav.sheet = null }
    Item(null, stringResource(R.string.hour)) { Sleep.set(60); ui.nav.sheet = null }
    if (ends != null) Item(null, stringResource(R.string.timer_off)) { Sleep.cancel(); ui.nav.sheet = null }
}
