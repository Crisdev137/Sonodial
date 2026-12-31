package com.sonodial.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Sleep timer. It runs next to the player, so it works with the app closed and the screen off. */
object Sleep {
    var endsAt by mutableStateOf<Long?>(null); private set
    var onEnd: () -> Unit = {}
    private val handler = Handler(Looper.getMainLooper())
    private val end = Runnable {
        endsAt = null
        onEnd()
    }

    fun set(minutes: Int) {
        cancel()
        endsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        handler.postDelayed(end, minutes * 60_000L)
    }

    fun cancel() {
        handler.removeCallbacks(end)
        endsAt = null
    }
}
