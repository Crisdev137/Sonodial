package com.sonodial.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector

enum class Tab(val title: Int, val icon: ImageVector) {
    HOME(R.string.home, Icons.home), SEARCH(R.string.search, Icons.search), STATIONS(R.string.stations, Icons.stations), LIBRARY(R.string.library, Icons.library)
}

enum class SongList(val title: Int) {
    ALL(R.string.all_songs), LIKES(R.string.your_likes), ADDED(R.string.recently_added), PLAYED(R.string.recently_played)
}

sealed interface Screen {
    data class Songs(val list: SongList) : Screen
    data class Albums(val singles: Boolean) : Screen
    data object Artists : Screen
    data object Genres : Screen
    data object Playlists : Screen
    data class AlbumPage(val id: Long) : Screen
    data class ArtistPage(val name: String) : Screen
    data class GenrePage(val name: String) : Screen
    data class QualityPage(val quality: Quality) : Screen
    data class BpmPage(val bpm: Int) : Screen
    data class PlaylistPage(val id: String) : Screen
    data class SmartPage(val id: String) : Screen
    data object SettingsPage : Screen
    data object Duplicates : Screen
    data object Downloads : Screen
}

enum class Overlay { NONE, QUEUE, LYRICS }

/** What opens from the bottom of the screen. */
sealed interface Sheet {
    data class Song(val track: Track, val playlist: String? = null) : Sheet
    data class AddTo(val tracks: List<Track>) : Sheet
    data class NewPlaylist(val tracks: List<Track>) : Sheet
    data class PlaylistMenu(val id: String) : Sheet
    data class Rename(val id: String) : Sheet
    data class SmartMenu(val id: String) : Sheet
    data class ListMenu(val title: String, val tracks: List<Track>, val album: Album? = null, val artist: Group? = null) : Sheet
    data class EditAlbum(val album: Album) : Sheet
    data class EditArtist(val name: String) : Sheet
    data class EditLyrics(val track: Track) : Sheet
    data class Folders(val without: Boolean) : Sheet
    data object IconSheet : Sheet
    data object LastFmSheet : Sheet
    data object AudiusSheet : Sheet

    /** A short list to pick one thing from. */
    class Choice(val title: String, val options: List<Pair<String, String>>, val selected: String, val pick: (String) -> Unit) : Sheet
    data class PickSongs(val name: String) : Sheet
    data class Delete(val id: String, val name: String) : Sheet
    data class EditInfo(val track: Track) : Sheet
    data class Info(val track: Track) : Sheet
    data object Timer : Sheet
    data class Notice(val title: String, val text: String) : Sheet
}

/** Lives in the view model, so nothing is lost when Android rebuilds the screen. */
class Navigation {
    var tab by mutableStateOf(Tab.HOME); private set
    var stack by mutableStateOf(emptyList<Screen>()); private set
    var sheet by mutableStateOf<Sheet?>(null)
    var overlay by mutableStateOf(Overlay.NONE)

    /** The song whose lines are being picked. It stays on screen even if the music goes on to the next one. */
    var picking by mutableStateOf<Pair<Track, Lyrics>?>(null)

    /** The picture being made to share. */
    var story by mutableStateOf<Story?>(null)

    /** Set to true to ask the full player to close. */
    var closePlayer by mutableStateOf(false)

    /** Opens a page from the player: whatever covers it goes away first. */
    fun show(s: Screen) {
        overlay = Overlay.NONE
        closePlayer = true
        open(s)
    }

    /** The smart playlist being created or edited. */
    var draft by mutableStateOf<SmartPlaylist?>(null)

    fun open(s: Screen) { if (stack.lastOrNull() != s) stack = stack + s }
    fun back() { if (stack.isNotEmpty()) stack = stack.dropLast(1) else tab = Tab.HOME }
    fun go(t: Tab) { tab = t; stack = emptyList() }
    /** The page of an artist whose name changed no longer exists. */
    fun leaveArtist(name: String) { stack = stack.filterNot { it is Screen.ArtistPage && it.name.equals(name, true) } }
    fun forget(id: String) { stack = stack.filterNot { it == Screen.PlaylistPage(id) || it == Screen.SmartPage(id) } }
}
