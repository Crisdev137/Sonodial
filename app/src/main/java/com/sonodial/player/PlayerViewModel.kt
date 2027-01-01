package com.sonodial.player

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface LyricsState {
    data object Loading : LyricsState
    data object Searching : LyricsState
    data object None : LyricsState
    data object NoAnswer : LyricsState
    class Ready(val lyrics: Lyrics) : LyricsState
}

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val nav = Navigation()

    var catalog by mutableStateOf<Catalog?>(null); private set
    var current by mutableStateOf<Track?>(null); private set
    var cover by mutableStateOf<Cover?>(null); private set
    var playing by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var volume by mutableFloatStateOf(readVolume()); private set
    var queue by mutableStateOf(emptyList<Track?>()); private set
    var queueIndex by mutableStateOf(0); private set
    var lyrics by mutableStateOf<LyricsState>(LyricsState.None); private set
    private var lyricsKey: String? = null

    /** The lyrics line by line in another language. */
    var translation by mutableStateOf<List<String>?>(null); private set
    var translating by mutableStateOf(false); private set

    private var controller: MediaController? = null
    private var raw = emptyList<Track>()
    private var scanJob: Job? = null
    private var watching = false
    private var failures = 0

    /** The list as it was opened, to go back to when shuffle is turned off. */
    private var base = emptyList<Track>()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) syncQueue(player)
            sync(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            failed = true
            android.util.Log.w("Sonodial", "player", error)
            // One damaged file must not stop the music: go on with the next song. But if they all fail, stop trying.
            failures++
            controller?.let { if (failures < 3 && it.hasNextMediaItem()) { it.seekToNextMediaItem(); it.prepare(); it.play() } }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val libraryObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = rescan(1500)
    }
    private val volumeObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) { volume = readVolume() }
    }

    init {
        Store.init(app)
        app.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver)
        viewModelScope.launch {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            controller = MediaController.Builder(app, token).buildAsync().await().also { it.addListener(listener) }
            controller?.let { syncQueue(it); sync(it) }
        }
    }

    private fun sync(p: Player) {
        if (p.playbackState == Player.STATE_READY) failures = 0
        playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE
        syncCurrent()
    }

    private fun syncQueue(p: Player) {
        val c = catalog ?: return
        val now = p.currentMediaItemIndex
        val list = (0 until p.mediaItemCount).map { i -> p.getMediaItemAt(i).mediaId.let { c.byKey[it] ?: Online.track(it) } }
        // Songs that were deleted or hidden leave the queue; the one playing is allowed to finish.
        val gone = list.indices.lastOrNull { list[it] == null && it != now }
        if (gone != null) return p.removeMediaItem(gone)
        queue = list
        queueIndex = now
    }

    /** Call once the permission is granted. */
    fun startLibrary() {
        if (!watching) {
            watching = true
            getApplication<Application>().contentResolver.registerContentObserver(Library.COLLECTION, true, libraryObserver)
        }
        rescan(0)
    }

    fun rescan(wait: Long = 0) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            delay(wait)
            val found = try {
                Library.scan(getApplication(), Store.filter)
            } catch (e: SecurityException) {
                return@launch
            }
            if (found != raw || catalog == null) {
                if (catalog != null) Art.clear()
                publish(found)
            }
            Library.index(getApplication(), found) { publish(it) }
        }
    }

    private suspend fun publish(list: List<Track>) {
        raw = list
        val changes = Changes()
        catalog = withContext(Dispatchers.Default) { Catalog.of(withChanges(list, changes)) }.also { Library.byKey = it.byKey }
        controller?.let(::syncQueue)
        syncCurrent()
    }

    /** Shows again what the person just changed. */
    fun refresh() = viewModelScope.launch { publish(raw) }

    // BPM of the songs that do not say it: one at a time, and only when asked.
    var analyzing by mutableStateOf<Pair<Int, Int>?>(null); private set
    private var analysis: Job? = null

    fun withoutBpm() = catalog?.own.orEmpty().filter { it.tags != null && it.bpm == 0 && it.key !in Store.beats }

    fun analyzeBpm() {
        if (analyzing != null) {
            analysis?.cancel()
            return
        }
        val todo = withoutBpm()
        if (todo.isEmpty()) return
        analyzing = 0 to todo.size
        analysis = viewModelScope.launch {
            val found = HashMap<String, Int>()
            try {
                todo.forEachIndexed { i, t ->
                    found[t.key] = withTimeoutOrNull(30_000) { BpmScan.of(getApplication(), t) } ?: 0
                    analyzing = i + 1 to todo.size
                }
            } finally {
                analyzing = null
                if (found.isNotEmpty()) {
                    Store.keepBeats(found)
                    refresh()
                }
            }
        }
    }

    private fun syncCurrent() {
        val t = controller?.currentMediaItem?.mediaId?.let { catalog?.byKey?.get(it) ?: Online.track(it) }
        if (t == current) return
        val same = t != null && t.id == current?.id
        current = t
        if (same) return
        if (t == null) {
            cover = null
            return
        }
        failed = false
        Art.cachedCover(t)?.let { cover = it }
        viewModelScope.launch {
            val c = Art.cover(getApplication(), t)
            if (current?.id == t.id) cover = c
        }
        if (nav.overlay == Overlay.LYRICS) loadLyrics()
    }

    fun play(list: List<Track>, index: Int, shuffled: Boolean = Store.shuffle) {
        val c = controller ?: return
        if (index !in list.indices) return
        Store.keepShuffle(shuffled)
        base = list
        val order = if (shuffled) listOf(list[index]) + others(list, index).shuffled() else list
        c.setMediaItems(order.map(::item), if (shuffled) 0 else index, 0)
        c.prepare()
        c.play()
    }

    private fun item(t: Track): MediaItem = MediaItem.Builder()
        .setMediaId(t.key)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(t.uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist.ifEmpty { null }).setAlbumTitle(t.album.ifEmpty { null })
                .setArtworkUri(if (t.online) t.artUrl.ifEmpty { null }?.let(Uri::parse) else Art.albumUri(t)).build()
        )
        .build()

    fun toggle() {
        val c = controller ?: return
        if (playing) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun next() { controller?.seekToNext() }
    fun previous() { controller?.seekToPrevious() }
    fun seek(ms: Long) { controller?.seekTo(ms) }
    val position: Long get() = controller?.currentPosition ?: 0
    val duration: Long get() = controller?.duration?.takeIf { it > 0 } ?: current?.durationMs ?: 0

    fun playNext(t: Track) = playNext(listOf(t))

    fun playNext(list: List<Track>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return play(list, 0, false)
        c.addMediaItems(c.currentMediaItemIndex + 1, list.map(::item))
    }

    /** Positions are counted from the song that comes right after the current one. */
    fun playUpNext(i: Int) { controller?.let { it.seekToDefaultPosition(queueIndex + 1 + i); it.play() } }
    fun removeUpNext(i: Int) { controller?.removeMediaItem(queueIndex + 1 + i) }
    fun moveUpNext(from: Int, to: Int) { if (from != to) controller?.moveMediaItem(queueIndex + 1 + from, queueIndex + 1 + to) }

    /** Reorders the queue around the song that is playing, without cutting it. */
    fun toggleShuffle() {
        Store.keepShuffle(!Store.shuffle)
        val c = controller ?: return
        val now = current ?: return
        val at = c.currentMediaItemIndex
        val count = c.mediaItemCount
        if (base.none { it.key == now.key }) base = queue.filterNotNull()
        val i = base.indexOfFirst { it.key == now.key }
        if (i < 0) return
        if (at + 1 < count) c.removeMediaItems(at + 1, count)
        if (at > 0) c.removeMediaItems(0, at)
        if (Store.shuffle) c.addMediaItems(others(base, i).shuffled().map(::item)) else {
            c.addMediaItems(base.drop(i + 1).map(::item))
            c.addMediaItems(0, base.take(i).map(::item))
        }
    }

    private fun others(list: List<Track>, index: Int) = list.filterIndexed { i, _ -> i != index }

    fun pick(keys: List<String>): List<Track> = catalog?.let { c -> keys.mapNotNull { c.byKey[it] } }.orEmpty()

    fun find(p: SmartPlaylist): List<Track> {
        val liked = Store.likes.toHashSet()
        val plays = Store.plays
        return p.find(catalog?.own.orEmpty(), { plays[it.key] ?: 0 }, { it.key in liked }, System.currentTimeMillis() / 1000)
    }

    fun download(s: Station) = viewModelScope.launch {
        val app = getApplication<Application>()
        if (Online.download(app, s)) rescan() else nav.sheet = Sheet.Notice(s.name, app.getString(R.string.download_failed))
    }

    fun loadLyrics() {
        val t = current ?: return
        if (lyricsKey == t.key && lyrics is LyricsState.Ready) return
        lyricsKey = t.key
        lyrics = LyricsState.Loading
        translation = null
        viewModelScope.launch {
            val l = LyricsRepo.local(getApplication(), t)
            if (lyricsKey != t.key) return@launch
            if (l != null) lyrics = LyricsState.Ready(l)
            else if (Store.autoLyrics && LyricsRepo.online(getApplication())) searchLyrics()
            else lyrics = LyricsState.None
        }
    }

    fun saveLyrics(t: Track, text: String) {
        viewModelScope.launch(Dispatchers.IO) { LyricsRepo.save(getApplication(), t.key, text.trim()) }
        if (current?.key == t.key) {
            lyricsKey = t.key
            translation = null
            lyrics = if (text.isBlank()) LyricsState.None else LyricsState.Ready(parseLyrics(text))
        }
    }

    fun clearTranslation() { translation = null }

    fun translate(language: String, failed: () -> Unit) {
        val t = current ?: return
        val l = (lyrics as? LyricsState.Ready)?.lyrics ?: return
        if (translating) return
        Store.keepLyricsLanguage(language)
        translating = true
        viewModelScope.launch {
            val r = LyricsRepo.translate(getApplication(), t, l, language)
            translating = false
            if (lyricsKey != t.key) return@launch
            if (r == null) failed() else translation = r
        }
    }

    /** If the service does not answer, searching becomes manual until one search works. */
    fun searchLyrics() {
        val t = current ?: return
        lyricsKey = t.key
        lyrics = LyricsState.Searching
        viewModelScope.launch {
            val r = LyricsRepo.search(getApplication(), t)
            Store.keepAutoLyrics(r !is LyricsRepo.NoAnswer)
            if (lyricsKey == t.key) lyrics = when (r) {
                is LyricsRepo.Found -> LyricsState.Ready(r.lyrics)
                LyricsRepo.None -> LyricsState.None
                LyricsRepo.NoAnswer -> LyricsState.NoAnswer
            }
        }
    }

    fun saveInfo(t: Track, e: Edit?) {
        Store.edit(t.key, e)
        refresh()
    }

    fun hide(t: Track) {
        if (t.folder == Online.FOLDER) {
            Online.delete(getApplication(), t)
            rescan()
            return
        }
        hideAll(listOf(t.key))
    }

    fun hideAll(keys: Collection<String>) {
        Store.hide(keys)
        refresh()
    }

    /** Every folder with music, also the ones that are not shown now. */
    fun folders(): List<Pair<String, Int>> = raw.filter { it.folder != Online.FOLDER }.groupingBy { it.folder }.eachCount().toList().sortedBy { plain(it.first) }

    fun saveAlbum(a: Album, name: String, artist: String, year: Int) {
        for (t in a.tracks) Store.edit(t.key, Edit(t.title, if (artist == a.artist) t.artist else artist, name, t.genre, year, t.bpm))
        refresh()
    }

    fun saveCover(keys: List<String>, picture: ByteArray) = viewModelScope.launch {
        Covers.save(getApplication(), keys, picture)
        current?.let { t -> if (t.key in keys) cover = Art.cover(getApplication(), t) }
    }

    /** Plays something from the internet. With the data saver on, a lighter version of the station. */
    fun playOnline(list: List<Station>, index: Int) {
        val s = list[index]
        if (!s.live) return play(list.map(Online::remember), index, false)
        viewModelScope.launch { play(listOf(Online.remember(Online.light(getApplication(), s))), 0, false) }
    }

    fun exportBackup(to: Uri, done: (Boolean) -> Unit) = viewModelScope.launch {
        val text = Store.backup()
        done(withContext(Dispatchers.IO) {
            try {
                getApplication<Application>().contentResolver.openOutputStream(to, "wt")?.use { it.write(text.toByteArray()) } != null
            } catch (e: Exception) {
                false
            }
        })
    }

    fun importBackup(from: Uri, done: (Store.Restored?) -> Unit) = viewModelScope.launch {
        val app = getApplication<Application>()
        val text = withContext(Dispatchers.IO) {
            try {
                app.contentResolver.openInputStream(from)?.use { it.readBytes().toString(Charsets.UTF_8) }
            } catch (e: Exception) {
                null
            }
        }
        val c = catalog
        done(if (text == null || c == null) null else Store.restore(text, { it in c.byKey }, { k, l -> LyricsRepo.save(app, k, l) }))
        refresh()
    }

    fun setPhoneVolume(v: Float) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        volume = v
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * max), 0)
        } catch (e: SecurityException) {
            volume = readVolume()
        }
    }

    private fun readVolume(): Float {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return if (max == 0) 0f else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    override fun onCleared() {
        val r = getApplication<Application>().contentResolver
        r.unregisterContentObserver(volumeObserver)
        if (watching) r.unregisterContentObserver(libraryObserver)
        controller?.run {
            removeListener(listener)
            release()
        }
    }
}
