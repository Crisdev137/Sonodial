package com.sonodial.player

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class Track(
    val id: Long,
    val uri: Uri,
    /** File name without its extension. */
    val name: String,
    override val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    override val durationMs: Long,
    override val addedSec: Long,
    val modifiedSec: Long,
    val size: Long,
    val ext: String,
    val mime: String,
    val folder: String,
    /** Album Android knows this file by, to ask for its picture. Does not change when the info is edited. */
    val artId: Long = albumId,
    /** Only for what plays from the internet. */
    val artUrl: String = "",
    val live: Boolean = false,
    val tags: Tags? = null
) : Facts {
    /** Stays the same if the phone rebuilds its index, and matches the backups of the web app. */
    val key = "$name|$size"
    override val mainArtist = Store.artistName(mainArtist(artist))
    override val genre get() = tags?.genre.orEmpty()
    override val bpm get() = tags?.bpm ?: 0
    val kbps = kbps(size, durationMs)
    override val quality = qualityOf(isLossless(ext, mime), kbps, tags?.bits ?: 0, tags?.rate ?: 0)
    val online get() = uri.scheme.let { it == "https" || it == YouTube.SCHEME }
    val searchKey = plain("$title $artist $album ${tags?.genre.orEmpty()}")
}

@Immutable
class Album(val id: Long, val name: String, val artist: String, val tracks: List<Track>, val type: Release, val year: Int) {
    val added = tracks.maxOf { it.addedSec }
}

@Immutable
class Group(val name: String, val tracks: List<Track>)

/** Everything the screens show, worked out once each time the library changes. */
@Immutable
class Catalog(
    val tracks: List<Track>, val byKey: Map<String, Track>, val albums: List<Album>, val artists: List<Group>,
    val genres: List<Group>, val qualities: List<Pair<Quality, List<Track>>>, val bpms: List<Pair<Int, List<Track>>>
) {
    /** Everything but what was downloaded from Audius. */
    val own = tracks.filter { it.folder != Online.FOLDER }
    val added = own.sortedByDescending { it.addedSec }
    fun album(id: Long) = albums.find { it.id == id }
    fun artist(name: String) = artists.find { it.name.equals(name, true) }

    companion object {
        fun of(all: List<Track>): Catalog {
            val tracks = all.filter { it.folder != Online.FOLDER }
            val albums = tracks.filter { it.album.isNotEmpty() }.groupBy { it.albumId }.map { (id, l) ->
                val sorted = l.sortedWith(compareBy({ maxOf(it.tags?.disc ?: 0, 1) }, { it.tags?.track?.takeIf { n -> n > 0 } ?: 9999 }, { plain(it.title) }))
                Album(
                    id, l.first().album, l.groupingBy { it.mainArtist }.eachCount().maxByOrNull { it.value }?.key.orEmpty(), sorted,
                    releaseType(l.first().album, sorted.map { it.tags ?: Tags() }), l.maxOf { it.tags?.year ?: 0 }
                )
            }.sortedBy { plain(it.name) }
            val artists = tracks.filter { it.mainArtist.isNotEmpty() }.groupBy { it.mainArtist.lowercase() }
                .map { (_, l) -> Group(bestName(l.map { it.mainArtist }), l) }.sortedBy { plain(it.name) }
            val genres = tracks.filter { it.genre.isNotEmpty() }.groupBy { it.genre }.map { (n, l) -> Group(n, l) }.sortedBy { plain(it.name) }
            val q = tracks.groupBy { it.quality }
            val qualities = Quality.entries.reversed().mapNotNull { k -> q[k]?.let { k to it } }
            val bpms = tracks.filter { it.bpm > 0 }.groupBy { it.bpm }.toSortedMap().map { it.key to it.value }
            return Catalog(all, all.associateBy { it.key }, albums, artists, genres, qualities, bpms)
        }
    }
}

/** What the person decided about the library. Read on the main thread, used on another one. */
class Changes(
    val edits: Map<String, Edit> = Store.edits, val hidden: Set<String> = Store.hidden, val beats: Map<String, Int> = Store.beats,
    val only: Set<String> = Store.foldersIn, val without: Set<String> = Store.foldersOut
)

private fun inside(folder: String, of: Set<String>) = of.any { folder == it || (it.isNotEmpty() && folder.startsWith(it)) }

/** The library with the person's own changes on top. */
fun withChanges(list: List<Track>, c: Changes): List<Track> {
    val albums = HashMap<String, Long>()
    fun id(album: String, artist: String) = "${plain(album)}|${plain(mainArtist(artist))}"
    if (c.edits.isNotEmpty()) for (t in list) if (t.key !in c.edits) albums.putIfAbsent(id(t.album, t.artist), t.albumId)
    return list.mapNotNull { raw ->
        if (raw.key in c.hidden) return@mapNotNull null
        if (raw.folder != Online.FOLDER && ((c.only.isNotEmpty() && !inside(raw.folder, c.only)) || inside(raw.folder, c.without))) return@mapNotNull null
        // The name of an artist can be corrected after the song was read.
        val t = if (raw.mainArtist == Store.artistName(mainArtist(raw.artist))) raw else raw.copy()
        val tags = t.tags ?: return@mapNotNull t
        val e = c.edits[t.key]
        val beat = c.beats[t.key] ?: 0
        if (e == null) return@mapNotNull if (tags.bpm > 0 || beat == 0) t else t.copy(tags = tags.copy(bpm = beat))
        t.copy(
            title = e.title.ifBlank { t.title }, artist = e.artist, album = e.album,
            albumId = if (e.album == t.album && e.artist == t.artist) t.albumId else albums.getOrPut(id(e.album, e.artist)) { -id(e.album, e.artist).hashCode().toLong() - (1L shl 33) },
            // A backup of the web app does not say the BPM: then the one of the file stays.
            tags = tags.copy(genre = e.genre, year = e.year, bpm = if (e.bpm > 0) e.bpm else if (e.bpm < 0 && tags.bpm > 0) tags.bpm else beat)
        )
    }
}

/** Songs that are there more than once: same title and artist, or the very same file. */
fun repeated(tracks: List<Track>): List<List<Track>> {
    val parent = IntArray(tracks.size) { it }
    fun root(i: Int): Int {
        var x = i
        while (parent[x] != x) x = parent[x]
        return x
    }
    val feat = Regex("\\s*[(\\[]\\s*(feat|ft|featuring)\\b[^)\\]]*[)\\]]")
    val junk = Regex("[^\\p{L}\\p{N}]+")
    fun short(s: String) = plain(s).replace(feat, "").replace(junk, " ").trim()
    val seen = HashMap<String, Int>()
    tracks.forEachIndexed { i, t ->
        val title = short(t.title)
        val artist = short(t.artist)
        for (k in listOf(if (title.isEmpty() || artist.isEmpty()) "" else "$title|$artist", if (t.size > 50_000) "${t.size}" else "")) {
            if (k.isEmpty()) continue
            val j = seen.putIfAbsent(k, i) ?: continue
            parent[root(i)] = root(j)
        }
    }
    return tracks.indices.groupBy(::root).values.filter { it.size > 1 }.map { l -> l.map { tracks[it] }.sortedWith(compareByDescending<Track> { it.quality?.ordinal ?: -1 }.thenByDescending { it.size }) }
}
