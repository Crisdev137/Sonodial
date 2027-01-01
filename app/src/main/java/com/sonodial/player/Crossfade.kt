package com.sonodial.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.cos
import kotlin.math.sin

/**
 * Blends the end of a song with the start of the next one. A second player finishes the old song while the
 * main one is already on the next, so the screen and the notification always show what is starting.
 */
class Crossfade(private val context: Context, private val main: ExoPlayer) {
    private val handler = Handler(Looper.getMainLooper())
    private var tail: ExoPlayer? = null
    private var tailFor: String? = null
    private var blending = false
    private var changing = false
    private var elapsed = 0L

    private val watch = object : Runnable {
        override fun run() {
            if (main.playWhenReady) handler.postDelayed(this, if (blending) blend() else look())
        }
    }

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            handler.removeCallbacks(watch)
            if (blending) tail?.playWhenReady = playWhenReady
            if (playWhenReady) handler.post(watch)
        }

        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            // Any jump made by the person wins over the blend.
            if (!changing) {
                drop()
                handler.removeCallbacks(watch)
                if (main.playWhenReady) handler.post(watch)
            }
        }
    }

    init {
        main.addListener(listener)
    }

    /** Says in how many milliseconds to look again. With no crossfade it hardly ever wakes up. */
    private fun look(): Long {
        val seconds = Store.crossfade
        val item = main.currentMediaItem
        val total = main.duration
        if (seconds == 0 || item == null || total == C.TIME_UNSET || !main.hasNextMediaItem() || Online.track(item.mediaId) != null || !main.isPlaying) return 2000
        // Short songs get a shorter blend.
        val length = minOf(seconds * 1000L, total / 3)
        val start = total - length
        val left = start - main.currentPosition
        if (left > 4000) return minOf(left - 3000, 5000)
        if (left < -500) return 2000
        if (tailFor != item.mediaId) prepare(item, start)
        if (left > 15) return minOf(left - 10, 200).coerceAtLeast(5)
        val t = tail ?: return 2000
        if (t.playbackState != Player.STATE_READY) return 20
        begin(t)
        return 40
    }

    private fun prepare(item: MediaItem, at: Long) {
        drop()
        val uri = item.requestMetadata.mediaUri ?: return
        tailFor = item.mediaId
        tail = ExoPlayer.Builder(context).setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false).build().apply {
            setMediaItem(MediaItem.fromUri(uri), at)
            prepare()
        }
    }

    private fun begin(t: ExoPlayer) {
        t.play()
        changing = true
        main.volume = 0f
        main.seekToNextMediaItem()
        changing = false
        blending = true
        elapsed = 0
    }

    private fun blend(): Long {
        val t = tail
        val length = minOf(Store.crossfade.coerceAtLeast(1) * 1000L, (t?.duration ?: 0).coerceAtLeast(3000) / 3)
        // Waits for the next song to be really sounding before lowering the old one.
        if (main.isPlaying) elapsed += 40
        val x = (elapsed.toFloat() / length).coerceIn(0f, 1f)
        main.volume = sin(x * Math.PI / 2).toFloat()
        t?.volume = cos(x * Math.PI / 2).toFloat()
        if (x >= 1f || t == null) {
            drop()
            return 2000
        }
        return 40
    }

    private fun drop() {
        blending = false
        tailFor = null
        main.volume = 1f
        tail?.release()
        tail = null
    }

    fun release() {
        handler.removeCallbacks(watch)
        main.removeListener(listener)
        tail?.release()
        tail = null
    }
}
