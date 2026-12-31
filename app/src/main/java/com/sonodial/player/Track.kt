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
    override val mainArtist = mainArtist(artist)
    override val genre get() = tags?.genre.orEmpty()
    override val bpm get() = tags?.bpm ?: 0
    val kbps = kbps(size, durationMs)
    override val quality = qualityOf(isLossless(ext, mime), kbps, tags?.bits ?: 0, tags?.rate ?: 0)
    val online get() = artUrl.isNotEmpty() || id < -(1L shl 39)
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
    val added = tracks.sortedByDescending { it.addedSec }
    fun album(id: Long) = albums.find { it.id == id }
    fun artist(name: String) = artists.find { it.name.equals(name, true) }

    companion object {
        fun of(tracks: List<Track>): Catalog {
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
            return Catalog(tracks, tracks.associateBy { it.key }, albums, artists, genres, qualities, bpms)
        }
    }
}

/** The library with the person's own changes on top. */
fun withChanges(list: List<Track>, edits: Map<String, Edit>, hidden: Set<String>, beats: Map<String, Int>): List<Track> {
    if (edits.isEmpty() && hidden.isEmpty() && beats.isEmpty()) return list
    val albums = HashMap<String, Long>()
    fun id(album: String, artist: String) = "${plain(album)}|${plain(mainArtist(artist))}"
    if (edits.isNotEmpty()) for (t in list) if (t.key !in edits) albums.putIfAbsent(id(t.album, t.artist), t.albumId)
    return list.mapNotNull { t ->
        if (t.key in hidden) return@mapNotNull null
        val tags = t.tags ?: return@mapNotNull t
        val e = edits[t.key]
        val beat = beats[t.key] ?: 0
        if (e == null) return@mapNotNull if (tags.bpm > 0 || beat == 0) t else t.copy(tags = tags.copy(bpm = beat))
        t.copy(
            title = e.title.ifBlank { t.title }, artist = e.artist, album = e.album,
            albumId = if (e.album == t.album && e.artist == t.artist) t.albumId else albums.getOrPut(id(e.album, e.artist)) { -id(e.album, e.artist).hashCode().toLong() - (1L shl 33) },
            tags = tags.copy(genre = e.genre, year = e.year, bpm = if (e.bpm > 0) e.bpm else beat, disc = tags.disc)
        )
    }
}
