package com.sonodial.player

import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Scrobbling with the person's own Last.fm key. The app does not ship any key. */
object LastFm {
    private const val API = "https://ws.audioscrobbler.com/2.0/"
    private val worker = Executors.newSingleThreadExecutor()

    private fun call(method: String, more: Map<String, String>, session: Boolean = true): JSONObject {
        val a = Store.lastFm
        val p = java.util.TreeMap(more)
        p["method"] = method
        p["api_key"] = a.key
        if (session) p["sk"] = a.session
        val plain = p.entries.joinToString("") { it.key + it.value } + a.secret
        p["api_sig"] = MessageDigest.getInstance("MD5").digest(plain.toByteArray()).joinToString("") { "%02x".format(it) }
        p["format"] = "json"
        return try {
            JSONObject(Net.post(API, p))
        } catch (e: org.json.JSONException) {
            throw IOException(e)
        }
    }

    /** First step: gives the page where the person allows the app, or null if the key is wrong. */
    suspend fun start(key: String, secret: String): String? = withContext(Dispatchers.IO) {
        withContext(Dispatchers.Main) { Store.keepLastFm(LastFmAccount(key, secret)) }
        val token = call("auth.getToken", emptyMap(), false).optString("token")
        if (token.isEmpty()) return@withContext null
        withContext(Dispatchers.Main) { Store.keepLastFm(LastFmAccount(key, secret, token = token)) }
        "https://www.last.fm/api/auth/?api_key=${Net.q(key)}&token=${Net.q(token)}"
    }

    /** Second step, when the person comes back from the browser. */
    suspend fun finish(): Boolean = withContext(Dispatchers.IO) {
        val a = Store.lastFm
        if (a.token.isEmpty()) return@withContext false
        val s = try {
            call("auth.getSession", mapOf("token" to a.token), false).optJSONObject("session")
        } catch (e: IOException) {
            null
        } ?: return@withContext false
        withContext(Dispatchers.Main) { Store.keepLastFm(a.copy(session = s.optString("key"), user = s.optString("name"), token = "")) }
        true
    }

    private fun fits(t: Track) = Store.lastFm.session.isNotEmpty() && t.artist.isNotEmpty()

    fun nowPlaying(t: Track) {
        if (!fits(t)) return
        worker.execute {
            try {
                call("track.updateNowPlaying", mapOf("artist" to t.artist, "track" to t.title, "album" to t.album, "duration" to "${t.durationMs / 1000}"))
            } catch (e: IOException) {
                // It only shows what is playing right now: nothing to keep for later.
            }
        }
    }

    fun scrobble(t: Track, startedSec: Long) {
        if (!fits(t)) return
        Store.keepScrobbles(Store.scrobbles + JSONObject().put("a", t.artist).put("t", t.title).put("al", t.album).put("ts", startedSec))
        flush()
    }

    /** Sends what was played without a connection too. */
    fun flush() {
        if (Store.lastFm.session.isEmpty() || Store.scrobbles.isEmpty()) return
        val waiting = Store.scrobbles.take(50)
        worker.execute {
            val p = HashMap<String, String>()
            waiting.forEachIndexed { i, x ->
                p["artist[$i]"] = x.optString("a")
                p["track[$i]"] = x.optString("t")
                p["timestamp[$i]"] = x.optString("ts")
                if (x.optString("al").isNotEmpty()) p["album[$i]"] = x.optString("al")
            }
            val error = try {
                call("track.scrobble", p).optInt("error")
            } catch (e: IOException) {
                return@execute
            }
            if (error == 11 || error == 16 || error == 29) return@execute
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (error == 9) Store.keepLastFm(Store.lastFm.copy(session = "", user = ""))
                Store.keepScrobbles(Store.scrobbles.drop(waiting.size))
                if (Store.scrobbles.isNotEmpty() && error == 0) flush()
            }
        }
    }
}
