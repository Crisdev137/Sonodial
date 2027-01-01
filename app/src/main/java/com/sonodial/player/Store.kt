package com.sonodial.player

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class LastFmAccount(val key: String = "", val secret: String = "", val session: String = "", val user: String = "", val token: String = "")

@Immutable
data class Playlist(val id: String, val name: String, val keys: List<String>)

/** What the person changed about a song. The file itself is never touched. */
@Immutable
data class Edit(val title: String, val artist: String, val album: String, val genre: String, val year: Int, val bpm: Int)

/** What belongs to the person: likes, playlists, plays and settings. Lives in the app's private folder. */
object Store {
    private lateinit var folder: File
    private val disk = Executors.newSingleThreadExecutor()
    private var ready = false

    var likes by mutableStateOf(emptyList<String>()); private set
    var recent by mutableStateOf(emptyList<String>()); private set
    var plays by mutableStateOf(emptyMap<String, Int>()); private set
    var playlists by mutableStateOf(emptyList<Playlist>()); private set
    var smart by mutableStateOf(emptyList<SmartPlaylist>()); private set
    var edits by mutableStateOf(emptyMap<String, Edit>()); private set
    var hidden by mutableStateOf(emptySet<String>()); private set

    /** BPM worked out by listening to the song. 0 means that no clear beat was found. */
    var beats by mutableStateOf(emptyMap<String, Int>()); private set
    /** Favourite radio stations and songs of Audius. */
    var stations by mutableStateOf(emptyList<Station>()); private set
    var downloads by mutableStateOf(emptyList<Download>()); private set

    /** Song to picture file, for covers chosen or found by the app. */
    var covers by mutableStateOf(emptyMap<String, String>()); private set
    var artistNames by mutableStateOf(emptyMap<String, String>()); private set
    var foldersIn by mutableStateOf(emptySet<String>()); private set
    var foldersOut by mutableStateOf(emptySet<String>()); private set

    /** Seconds. 0 means that one song starts right where the other ends. */
    var crossfade by mutableStateOf(0); private set
    var crossfadeLast = 6; private set

    /** Radio data saver: "auto" (mobile data only), "on" or "off". */
    var saver by mutableStateOf("auto"); private set
    var saverKbps by mutableStateOf(96); private set
    var autoInfo by mutableStateOf(true); private set
    var language by mutableStateOf(""); private set
    var lyricsLanguage by mutableStateOf(""); private set
    var audiusKey by mutableStateOf(""); private set
    var lastFm by mutableStateOf(LastFmAccount()); private set
    var scrobbles = emptyList<JSONObject>(); private set
    var filter by mutableStateOf(true); private set
    var autoLyrics by mutableStateOf(true); private set
    var shuffle by mutableStateOf(false); private set

    fun init(context: Context) {
        if (ready) return
        ready = true
        folder = context.filesDir
        try {
            val o = JSONObject(File(folder, "store.json").readText())
            likes = strings(o.optJSONArray("likes"))
            recent = strings(o.optJSONArray("recent"))
            plays = counts(o.optJSONObject("plays"))
            playlists = objects(o.optJSONArray("playlists")).map { Playlist(it.getString("id"), it.getString("name"), strings(it.getJSONArray("keys"))) }
            smart = objects(o.optJSONArray("smart")).map(::smartFrom)
            o.optJSONObject("edits")?.let { e -> edits = e.keys().asSequence().associateWith { editFrom(e.getJSONObject(it)) } }
            hidden = strings(o.optJSONArray("hidden")).toSet()
            beats = counts(o.optJSONObject("beats"))
            stations = objects(o.optJSONArray("stations")).map(Station::of)
            downloads = objects(o.optJSONArray("downloads")).map { Download(Station.of(it.getJSONObject("s")), it.getLong("size"), it.getLong("added")) }
            covers = texts(o.optJSONObject("covers"))
            artistNames = texts(o.optJSONObject("artists"))
            foldersIn = strings(o.optJSONArray("foldersIn")).toSet()
            foldersOut = strings(o.optJSONArray("foldersOut")).toSet()
            crossfade = o.optInt("crossfade")
            crossfadeLast = o.optInt("crossfadeLast", 6)
            saver = o.optString("saver", "auto")
            saverKbps = o.optInt("saverKbps", 96)
            autoInfo = o.optBoolean("autoInfo", true)
            language = o.optString("language")
            lyricsLanguage = o.optString("lyricsLanguage")
            audiusKey = o.optString("audiusKey")
            lastFm = o.optJSONObject("lastFm")?.let { LastFmAccount(it.optString("key"), it.optString("secret"), it.optString("session"), it.optString("user"), it.optString("token")) } ?: LastFmAccount()
            scrobbles = objects(o.optJSONArray("scrobbles"))
            filter = o.optBoolean("filter", true)
            autoLyrics = o.optBoolean("autoLyrics", true)
            shuffle = o.optBoolean("shuffle", false)
        } catch (e: Exception) {
            // First start, or a file that cannot be read: start empty.
        }
    }

    private fun save() {
        val o = export()
        disk.execute { writeSafely(File(folder, "store.json"), o.toString()) }
    }

    private fun export() = JSONObject().apply {
        put("likes", JSONArray(likes))
        put("recent", JSONArray(recent))
        put("plays", JSONObject(plays))
        put("playlists", JSONArray(playlists.map { JSONObject().put("id", it.id).put("name", it.name).put("keys", JSONArray(it.keys)) }))
        put("smart", JSONArray(smart.map(::smartTo)))
        put("edits", JSONObject().apply { edits.forEach { (k, e) -> put(k, editTo(e)) } })
        put("hidden", JSONArray(hidden.toList()))
        put("beats", JSONObject(beats))
        put("stations", JSONArray(stations.map { it.json() }))
        put("downloads", JSONArray(downloads.map { JSONObject().put("s", it.station.json()).put("size", it.size).put("added", it.addedSec) }))
        put("covers", JSONObject(covers))
        put("artists", JSONObject(artistNames))
        put("foldersIn", JSONArray(foldersIn.toList()))
        put("foldersOut", JSONArray(foldersOut.toList()))
        put("crossfade", crossfade)
        put("crossfadeLast", crossfadeLast)
        put("saver", saver)
        put("saverKbps", saverKbps)
        put("autoInfo", autoInfo)
        put("language", language)
        put("lyricsLanguage", lyricsLanguage)
        put("audiusKey", audiusKey)
        put("lastFm", JSONObject().put("key", lastFm.key).put("secret", lastFm.secret).put("session", lastFm.session).put("user", lastFm.user).put("token", lastFm.token))
        put("scrobbles", JSONArray(scrobbles))
        put("filter", filter)
        put("autoLyrics", autoLyrics)
        put("shuffle", shuffle)
    }

    fun setLiked(key: String, on: Boolean) {
        likes = if (on) listOf(key) + (likes - key) else likes - key
        save()
    }

    fun played(key: String) {
        recent = (listOf(key) + (recent - key)).take(60)
        save()
    }

    fun addPlay(key: String) {
        plays = plays + (key to (plays[key] ?: 0) + 1)
        save()
    }

    fun edit(key: String, e: Edit?) {
        edits = if (e == null) edits - key else edits + (key to e)
        save()
    }

    fun hide(keys: Collection<String>) { hidden = hidden + keys; save() }
    fun unhideAll() { hidden = emptySet(); save() }
    fun keepBeats(found: Map<String, Int>) { beats = beats + found; save() }

    fun keepStation(s: Station, on: Boolean) {
        stations = if (on) listOf(s) + stations.filter { it.id != s.id } else stations.filter { it.id != s.id }
        save()
    }

    fun keepDownload(d: Download) { downloads = listOf(d) + downloads.filter { it.station.id != d.station.id }; save() }
    fun forgetDownload(id: String) { downloads = downloads.filter { it.station.id != id }; save() }
    fun keepCovers(new: Map<String, String>) { covers = covers + new; save() }
    fun keepFolders(only: Set<String>, without: Set<String>) { foldersIn = only; foldersOut = without; save() }
    fun keepSaver(mode: String, kbps: Int) { saver = mode; saverKbps = kbps; save() }
    fun keepAutoInfo(on: Boolean) { autoInfo = on; save() }
    fun keepLanguage(code: String) { language = code; save() }
    fun keepLyricsLanguage(code: String) { lyricsLanguage = code; save() }
    fun keepAudiusKey(key: String) { audiusKey = key; save() }
    fun keepLastFm(a: LastFmAccount) { lastFm = a; save() }
    fun keepScrobbles(l: List<JSONObject>) { scrobbles = l.takeLast(500); save() }

    fun keepCrossfade(seconds: Int) {
        if (seconds > 0) crossfadeLast = seconds
        crossfade = seconds
        save()
    }

    fun artistName(name: String) = artistNames[name] ?: name

    /** An empty name gives the original one back. */
    fun renameArtist(shown: String, name: String) {
        val from = artistNames.filterValues { it == shown }.keys
        artistNames = if (name.isBlank()) artistNames - from else artistNames + (from.ifEmpty { setOf(shown) }).associateWith { name }
        save()
    }

    fun keepShuffle(on: Boolean) { shuffle = on; save() }
    fun keepFilter(on: Boolean) { filter = on; save() }
    fun keepAutoLyrics(on: Boolean) { if (autoLyrics != on) { autoLyrics = on; save() } }

    private fun newId() = java.lang.Long.toString(System.currentTimeMillis(), 36)

    fun create(name: String, keys: List<String>): Playlist {
        val p = Playlist(newId(), name, keys.distinct())
        playlists = playlists + p
        save()
        return p
    }

    fun change(id: String, edit: (Playlist) -> Playlist) {
        // An empty playlist goes away by itself.
        playlists = playlists.map { if (it.id == id) edit(it) else it }.filter { it.keys.isNotEmpty() }
        save()
    }

    fun delete(id: String) {
        playlists = playlists.filter { it.id != id }
        smart = smart.filter { it.id != id }
        save()
    }

    fun keepSmart(p: SmartPlaylist): SmartPlaylist {
        val q = if (p.id.isEmpty()) p.copy(id = newId()) else p
        smart = if (smart.any { it.id == q.id }) smart.map { if (it.id == q.id) q else it } else smart + q
        save()
        return q
    }

    class Restored(val songs: Int, val likes: Int, val missing: Int)

    /** Same file format as the web app, so a backup made in one opens in the other. */
    fun backup(): String {
        val o = JSONObject().put("dx", "backup").put("v", 1).put("app", "Sonodial")
        o.put("set", JSONObject().put("tx", crossfade)).put("ls", JSONObject().put("dx_artal", JSONObject(artistNames).toString()))
        o.put("pls", JSONObject().apply { playlists.forEach { put(it.name, JSONArray(it.keys)) } })
        o.put("sm", JSONArray(smart.map(::smartTo)))
        o.put("trk", JSONArray((likes + edits.keys).distinct().map { k ->
            (edits[k]?.let(::editTo)?.put("ed", 1) ?: JSONObject()).put("k", k).apply { if (k in likes) put("fav", 1) }
        }))
        o.put("st", JSONObject().put("p", JSONObject(plays)))
        o.put("rc", JSONArray(recent))
        return o.toString()
    }

    fun restore(text: String, has: (String) -> Boolean, saveLyrics: (String, String) -> Unit): Restored? {
        val o = try { JSONObject(text) } catch (e: Exception) { return null }
        if (o.optString("dx") != "backup") return null
        var songs = 0
        var missing = 0
        val pls = o.optJSONObject("pls") ?: JSONObject()
        for (name in pls.keys()) {
            val keys = strings(pls.optJSONArray(name))
            val here = keys.filter(has)
            missing += keys.size - here.size
            if (here.isEmpty()) continue
            songs += here.size
            val old = playlists.find { it.name == name }
            playlists = if (old == null) playlists + Playlist(newId() + playlists.size, name, here)
            else playlists.map { if (it.id == old.id) it.copy(keys = (it.keys + here).distinct()) else it }
        }
        for (s in objects(o.optJSONArray("sm"))) {
            val p = try { smartFrom(s) } catch (e: Exception) { continue }
            if (p.rules.isNotEmpty() && smart.none { it.id == p.id }) smart = smart + p
        }
        val fav = ArrayList<String>()
        for (t in objects(o.optJSONArray("trk"))) {
            val k = t.optString("k")
            if (!has(k)) continue
            if (t.optInt("fav") == 1 && k !in likes) fav += k
            if (t.optInt("ed") == 1) edits = edits + (k to editFrom(t))
            val l = t.optString("lrc").ifEmpty { t.optString("lyrics") }
            if (l.isNotEmpty()) saveLyrics(k, l)
        }
        likes = likes + fav
        o.optJSONObject("ls")?.optString("dx_artal")?.takeIf { it.startsWith("{") }?.let { artistNames = texts(JSONObject(it)) + artistNames }
        val p = HashMap(plays)
        for ((k, v) in counts(o.optJSONObject("st")?.optJSONObject("p"))) p[k] = maxOf(p[k] ?: 0, v)
        plays = p
        recent = (recent + strings(o.optJSONArray("rc")).filter(has)).distinct().take(60)
        save()
        return Restored(songs, fav.size, missing)
    }

    private fun editFrom(o: JSONObject) = Edit(
        o.optString("title"), o.optString("artist"), o.optString("album"), o.optString("genre"),
        o.optString("year").take(4).toIntOrNull() ?: 0, if (o.has("bpm")) o.optInt("bpm") else -1
    )

    private fun editTo(e: Edit) = JSONObject().put("title", e.title).put("artist", e.artist).put("album", e.album).put("genre", e.genre)
        .put("year", if (e.year > 0) e.year.toString() else "").put("bpm", e.bpm)

    private val QUALITY_NAMES = mapOf(
        "Hi-Res" to Quality.HIRES, "Hi-Fi" to Quality.HIFI, "High Quality" to Quality.HIGH, "Standard" to Quality.STANDARD, "Low Quality" to Quality.LOW
    )
    private val FIELD_NAMES = mapOf(
        "bpm" to Field.BPM, "genre" to Field.GENRE, "quality" to Field.QUALITY, "artist" to Field.ARTIST,
        "plays" to Field.PLAYS, "added" to Field.ADDED, "like" to Field.LIKE, "len" to Field.LENGTH
    )

    private fun smartFrom(o: JSONObject): SmartPlaylist = SmartPlaylist(
        o.getString("id"), o.getString("name"), o.optString("mode") != "any",
        Order.entries.find { it.name.equals(o.optString("sort"), true) } ?: Order.PLAYS, o.optInt("limit"),
        objects(o.optJSONArray("rules")).mapNotNull { r ->
            val f = FIELD_NAMES[r.optString("f")] ?: return@mapNotNull null
            when (f) {
                Field.BPM -> r.optJSONArray("v")?.let { Rule(f, it.optInt(0, 120), it.optInt(1, 140)) }
                Field.QUALITY -> Rule(f, values = strings(r.optJSONArray("v")).mapNotNull { QUALITY_NAMES[it]?.name })
                Field.GENRE, Field.ARTIST -> Rule(f, values = strings(r.optJSONArray("v")))
                else -> Rule(f, option = r.optString("v"))
            }
        }
    )

    private fun smartTo(p: SmartPlaylist) = JSONObject().put("id", p.id).put("name", p.name).put("mode", if (p.all) "all" else "any")
        .put("sort", p.order.name.lowercase()).put("limit", p.limit)
        .put("rules", JSONArray(p.rules.map { r ->
            JSONObject().put("f", FIELD_NAMES.entries.first { it.value == r.field }.key).put(
                "v", when (r.field) {
                    Field.BPM -> JSONArray(listOf(r.low, r.high))
                    Field.QUALITY -> JSONArray(r.values.map { v -> QUALITY_NAMES.entries.first { it.value.name == v }.key })
                    Field.GENRE, Field.ARTIST -> JSONArray(r.values)
                    else -> r.option
                }
            )
        }))

    private fun texts(o: JSONObject?): Map<String, String> = if (o == null) emptyMap() else o.keys().asSequence().associateWith { o.optString(it) }
    private fun strings(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    private fun objects(a: JSONArray?): List<JSONObject> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    private fun counts(o: JSONObject?): Map<String, Int> = if (o == null) emptyMap() else o.keys().asSequence().associateWith { o.optInt(it) }
}
