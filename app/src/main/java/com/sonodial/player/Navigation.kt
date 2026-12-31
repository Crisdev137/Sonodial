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
    data class ListMenu(val title: String, val tracks: List<Track>) : Sheet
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
    fun forget(id: String) { stack = stack.filterNot { it == Screen.PlaylistPage(id) || it == Screen.SmartPage(id) } }
}
