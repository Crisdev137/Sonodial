package com.sonodial.player

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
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

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("sonodial", Context.MODE_PRIVATE)
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    var tracks by mutableStateOf<List<Track>?>(null); private set
    var likes by mutableStateOf(readIds("likes")); private set
    var recent by mutableStateOf(readIds("recent")); private set
    var current by mutableStateOf<Track?>(null); private set
    var cover by mutableStateOf<Cover?>(null); private set
    var quality by mutableStateOf<Quality?>(null); private set
    var playing by mutableStateOf(false); private set
    var shuffle by mutableStateOf(prefs.getBoolean("shuffle", false)); private set
    var failed by mutableStateOf(false); private set
    var volume by mutableFloatStateOf(readVolume()); private set

    private var byId = emptyMap<Long, Track>()
    private var controller: MediaController? = null
    private var scanJob: Job? = null
    private var watching = false

    /** The list as it was opened, to go back to when shuffle is turned off. */
    private var base = emptyList<Track>()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)

        override fun onPlayerError(error: PlaybackException) {
            failed = true
            // One damaged file must not stop the music: go on with the next song.
            controller?.let { if (it.hasNextMediaItem()) { it.seekToNextMediaItem(); it.prepare(); it.play() } }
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
        app.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver)
        viewModelScope.launch {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            controller = MediaController.Builder(app, token).buildAsync().await().also { it.addListener(listener) }
            controller?.let(::sync)
        }
    }

    private fun sync(p: Player) {
        playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE
        syncCurrent()
    }

    /** Call once the permission is granted. */
    fun startLibrary() {
        if (!watching) {
            watching = true
            getApplication<Application>().contentResolver.registerContentObserver(Library.COLLECTION, true, libraryObserver)
        }
        rescan(0)
    }

    private fun rescan(wait: Long) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            delay(wait)
            val found = try {
                Library.scan(getApplication())
            } catch (e: SecurityException) {
                return@launch
            }
            if (found != tracks) {
                if (tracks != null) Art.clear()
                byId = found.associateBy { it.id }
                tracks = found
                syncCurrent()
            }
        }
    }

    private fun syncCurrent() {
        val t = controller?.currentMediaItem?.mediaId?.toLongOrNull()?.let { byId[it] }
        if (t == current) return
        current = t
        if (t == null) {
            cover = null
            quality = null
            return
        }
        failed = false
        remember(t.id)
        quality = qualityOf(t.lossless, kbps(t.size, t.durationMs))
        Art.cachedCover(t)?.let { cover = it }
        viewModelScope.launch {
            val c = Art.cover(getApplication(), t)
            if (current == t) cover = c
            if (t.lossless) {
                val h = header(t)
                val q = qualityOf(true, 0, h?.bits ?: 0, h?.sampleRate ?: 0)
                if (current == t) quality = q
            }
        }
    }

    private suspend fun header(t: Track): AudioInfo? = withContext(Dispatchers.IO) {
        try {
            getApplication<Application>().contentResolver.openInputStream(t.uri)?.use { s ->
                val b = ByteArray(64 * 1024)
                var n = 0
                while (n < b.size) {
                    val r = s.read(b, n, b.size - n)
                    if (r < 0) break
                    n += r
                }
                readHeader(b.copyOf(n))
            }
        } catch (e: Exception) {
            null
        }
    }

    fun play(list: List<Track>, index: Int, shuffled: Boolean = shuffle) {
        val c = controller ?: return
        if (index !in list.indices) return
        keepShuffle(shuffled)
        base = list
        val queue = if (shuffled) listOf(list[index]) + others(list, index).shuffled() else list
        c.setMediaItems(queue.map(::item), if (shuffled) 0 else index, 0)
        c.prepare()
        c.play()
    }

    private fun item(t: Track): MediaItem = MediaItem.Builder()
        .setMediaId(t.id.toString())
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(t.uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist.ifEmpty { null }).setAlbumTitle(t.album.ifEmpty { null })
                .setArtworkUri(Art.albumUri(t)).build()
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

    /** Reorders the queue around the song that is playing, without cutting it. */
    fun toggleShuffle() {
        keepShuffle(!shuffle)
        val c = controller ?: return
        val now = current ?: return
        val at = c.currentMediaItemIndex
        val count = c.mediaItemCount
        if (base.none { it.id == now.id }) base = (0 until count).mapNotNull { byId[c.getMediaItemAt(it).mediaId.toLongOrNull()] }
        val i = base.indexOfFirst { it.id == now.id }
        if (i < 0) return
        if (at + 1 < count) c.removeMediaItems(at + 1, count)
        if (at > 0) c.removeMediaItems(0, at)
        if (shuffle) c.addMediaItems(others(base, i).shuffled().map(::item)) else {
            c.addMediaItems(base.drop(i + 1).map(::item))
            c.addMediaItems(0, base.take(i).map(::item))
        }
    }

    private fun others(list: List<Track>, index: Int) = list.filterIndexed { i, _ -> i != index }
    private fun keepShuffle(on: Boolean) {
        shuffle = on
        prefs.edit().putBoolean("shuffle", on).apply()
    }

    fun seek(ms: Long) { controller?.seekTo(ms) }
    val position: Long get() = controller?.currentPosition ?: 0
    val duration: Long get() = controller?.duration?.takeIf { it > 0 } ?: current?.durationMs ?: 0

    fun setLiked(id: Long, on: Boolean) {
        likes = if (on) listOf(id) + likes.filter { it != id } else likes.filter { it != id }
        saveIds("likes", likes)
    }

    private fun remember(id: Long) {
        recent = (listOf(id) + recent.filter { it != id }).take(30)
        saveIds("recent", recent)
    }

    fun pick(ids: List<Long>): List<Track> = if (tracks == null) emptyList() else ids.mapNotNull { byId[it] }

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

    private fun readIds(key: String) = prefs.getString(key, "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
    private fun saveIds(key: String, ids: List<Long>) = prefs.edit().putString(key, ids.joinToString(",")).apply()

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
