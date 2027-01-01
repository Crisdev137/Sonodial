package com.sonodial.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Keeps the music playing with the screen off and draws the notification and lock screen controls. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var heard = 0
    private var counted: String? = null
    private var startedSec = 0L
    private var scrobbled = false
    private var fade: Crossfade? = null

    /** A song counts as played after 30 seconds of listening. Only runs while music is playing. */
    private val count = object : Runnable {
        override fun run() {
            val p = session?.player ?: return
            if (!p.isPlaying) return
            heard += 5
            val key = p.currentMediaItem?.mediaId
            if (heard >= 30 && key != null && counted != key && Online.track(key) == null) {
                counted = key
                Store.addPlay(key)
            }
            // Last.fm counts a song after half of it, or after four minutes.
            val t = key?.let { Library.byKey[it] }
            if (!scrobbled && t != null && t.durationMs >= 30_000 && heard * 1000L >= minOf(t.durationMs / 2, 240_000)) {
                scrobbled = true
                LastFm.scrobble(t, startedSec)
            }
            handler.postDelayed(this, 5000)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        // Some stations answer from another address first.
        val web = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        val source = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, web)) { spec ->
            if (spec.uri.scheme == YouTube.SCHEME) {
                val url = YouTube.stream(spec.uri.host.orEmpty().ifEmpty { spec.uri.schemeSpecificPart.trimStart('/') })
                spec.buildUpon().setUri(url).setHttpRequestHeaders(mapOf("User-Agent" to YouTube.agent(url), "Origin" to "https://www.youtube.com", "Referer" to "https://www.youtube.com/")).build()
            } else spec.withAdditionalHeaders(mapOf("User-Agent" to "Sonodial/2.0"))
        }
        val player = ExoPlayer.Builder(this, DefaultMediaSourceFactory(source))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).setCallback(Callback()).build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                handler.removeCallbacks(count)
                if (isPlaying) handler.postDelayed(count, 5000)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                heard = 0
                counted = null
                scrobbled = false
                startedSec = System.currentTimeMillis() / 1000
                val key = mediaItem?.mediaId ?: return
                val online = Online.track(key) != null
                if (!online) Store.played(key)
                Library.byKey[key]?.let(LastFm::nowPlaying)
                player.setWakeMode(if (online) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
            }
        })
        fade = Crossfade(this, player)
        Sleep.onEnd = { player.pause() }
        LastFm.flush()
    }

    private class Callback : MediaSession.Callback {
        // The file address does not travel with the item, only its request metadata does.
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() }.toMutableList()
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 || p.playbackState == Player.STATE_ENDED) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(count)
        fade?.release()
        Sleep.cancel()
        Sleep.onEnd = {}
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
