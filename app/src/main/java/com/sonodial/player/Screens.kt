package com.sonodial.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class SongList { ALL, LIKES, ADDED, PLAYED }

fun PlayerViewModel.songs(list: SongList): List<Track> = when (list) {
    SongList.ALL -> tracks.orEmpty()
    SongList.LIKES -> pick(likes)
    SongList.ADDED -> tracks.orEmpty().sortedByDescending { it.addedSec }.take(100)
    SongList.PLAYED -> pick(recent)
}

fun SongList.title() = when (this) {
    SongList.ALL -> R.string.all_songs
    SongList.LIKES -> R.string.your_likes
    SongList.ADDED -> R.string.recently_added
    SongList.PLAYED -> R.string.recently_played
}

@Composable
private fun Title(text: String, color: Color) = Label(text, Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp), 22.sp, FontWeight.SemiBold, color)

@Composable
fun Message(text: String) = Label(text, Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), 16.sp, color = Soft, lines = 6, align = TextAlign.Center)

@Composable
fun HomeScreen(vm: PlayerViewModel, accent: Color, bottom: PaddingValues, open: (SongList) -> Unit) {
    val tracks = vm.tracks ?: return
    val added = remember(tracks) { vm.songs(SongList.ADDED).take(24) }
    val columns = remember(added) { added.chunked(4) }
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentPadding = bottom) {
        item { Title(stringResource(R.string.home), accent) }
        item { LikesBar(vm) { open(SongList.LIKES) } }
        if (added.isEmpty()) item { Message(stringResource(R.string.no_music)) }
        else {
            item { SectionTitle(stringResource(R.string.recently_added), accent) { open(SongList.ADDED) } }
            item {
                val w = (LocalConfiguration.current.screenWidthDp.coerceAtMost(420) * .82f).dp
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    itemsIndexed(columns) { c, column ->
                        Column(Modifier.width(w)) {
                            column.forEachIndexed { r, t ->
                                SongRow(t, vm.current?.id == t.id, vm.playing, accent, cover = 48.dp) { vm.play(added, c * 4 + r) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LikesBar(vm: PlayerViewModel, onOpen: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().height(48.dp).clip(Corner)
            .background(Brush.horizontalGradient(listOf(Color(0xFF12521F), Color(0xFF172A1B), Color(0xFF1C1C1E)))).tap(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.width(12.dp))
        Icon(Icons.heartFull, Color(0xFF1DBA36), size = 26.dp)
        Spacer(Modifier.width(16.dp))
        Label(stringResource(R.string.your_likes), Modifier.weight(1f), 16.sp, FontWeight.SemiBold)
        IconButton(Icons.shuffle, stringResource(R.string.shuffle), box = 48.dp, size = 22.dp) {
            val l = vm.songs(SongList.LIKES)
            if (l.isNotEmpty()) vm.play(l, l.indices.random(), true)
        }
    }
}

@Composable
fun LibraryScreen(vm: PlayerViewModel, accent: Color, bottom: PaddingValues, open: (SongList) -> Unit) {
    if (vm.tracks == null) return
    val played = remember(vm.recent, vm.tracks) { vm.songs(SongList.PLAYED).take(10) }
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentPadding = bottom) {
        item { Title(stringResource(R.string.library), accent) }
        items(listOf(SongList.LIKES to Icons.heart, SongList.ALL to Icons.note, SongList.ADDED to Icons.clock)) { (list, icon) ->
            Row(Modifier.fillMaxWidth().tap { open(list) }.height(58.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, Color.White, size = 26.dp)
                Label(stringResource(list.title()), Modifier.weight(1f).padding(horizontal = 16.dp), 17.sp)
                Icon(Icons.chevron, accent, size = 20.dp)
            }
        }
        if (played.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.recently_played), accent) { open(SongList.PLAYED) } }
            item {
                val unknown = stringResource(R.string.unknown_artist)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(played, key = { _, t -> t.id }) { i, t ->
                        val on = vm.current?.id == t.id
                        Column(Modifier.width(124.dp).tap { vm.play(played, i) }) {
                            Thumb(t, 124.dp, Corner)
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (on) {
                                    Bars(accent, vm.playing)
                                    Spacer(Modifier.width(6.dp))
                                }
                                Label(t.title, size = 14.sp, weight = FontWeight.SemiBold, color = if (on) accent else Color.White)
                            }
                            Label(t.artist.ifEmpty { unknown }, size = 12.sp, color = if (on) accent else Muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SongsScreen(vm: PlayerViewModel, list: SongList, accent: Color, bottom: PaddingValues) {
    // Frozen while the list is open, so tapping a song in "Recently Played" does not move the rows.
    val songs = remember(list, vm.tracks, if (list == SongList.LIKES) vm.likes else 0) { vm.songs(list) }
    LazyColumn(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentPadding = bottom) {
        item {
            Title(stringResource(list.title()), accent)
            Label(pluralStringResource(R.plurals.songs, songs.size, songs.size), Modifier.padding(horizontal = 16.dp), 14.sp, color = Muted)
        }
        if (songs.isEmpty()) item { Message(stringResource(if (list == SongList.LIKES) R.string.no_likes else R.string.no_music)) }
        else item {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceEvenly) {
                Action(Icons.play, stringResource(R.string.play)) { vm.play(songs, 0, false) }
                Action(Icons.shuffle, stringResource(R.string.shuffle)) { vm.play(songs, songs.indices.random(), true) }
            }
        }
        itemsIndexed(songs, key = { _, t -> t.id }) { i, t ->
            SongRow(t, vm.current?.id == t.id, vm.playing, accent, Modifier.padding(horizontal = 16.dp)) { vm.play(songs, i) }
        }
    }
}

@Composable
private fun Action(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    Row(Modifier.tap(onClick = onClick).height(48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, Color.White, size = 20.dp)
        Spacer(Modifier.width(10.dp))
        Label(text, size = 18.sp)
    }
}

@Composable
fun SearchScreen(vm: PlayerViewModel, accent: Color, bottom: PaddingValues) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val found = remember(query, vm.tracks) {
        val words = plain(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) emptyList() else vm.tracks.orEmpty().filter { t -> words.all { it in t.searchKey } }.take(200)
    }
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Title(stringResource(R.string.search), accent)
        val hint = stringResource(R.string.search_hint)
        BasicTextField(
            query, { query = it },
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().focusRequester(focus),
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp, fontFamily = Figtree),
            singleLine = true, cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() })
        ) { field ->
            Row(Modifier.fillMaxWidth().height(44.dp).clip(Corner).background(Color(0xFF2A2A2C)).border(1.dp, Outline, Corner), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(start = 14.dp)) {
                    if (query.isEmpty()) Label(hint, size = 16.sp, color = Muted)
                    field()
                }
                if (query.isNotEmpty()) IconButton(Icons.close, stringResource(R.string.back), Muted, size = 18.dp) { query = "" }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (query.isBlank()) Message(stringResource(R.string.search_empty))
        else if (found.isEmpty()) Message(stringResource(R.string.no_results))
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
            itemsIndexed(found, key = { _, t -> t.id }) { i, t ->
                SongRow(t, vm.current?.id == t.id, vm.playing, accent, Modifier.padding(horizontal = 16.dp)) {
                    keyboard?.hide()
                    vm.play(found, i)
                }
            }
        }
    }
}
