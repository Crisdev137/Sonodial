package com.sonodial.player

/** What a rule can look at. Kept apart from [Track] so the rules can be tested without Android. */
interface Facts {
    val title: String
    val bpm: Int
    val genre: String
    val quality: Quality?
    val mainArtist: String
    val addedSec: Long
    val durationMs: Long
}

enum class Field { BPM, GENRE, QUALITY, ARTIST, PLAYS, ADDED, LIKE, LENGTH }
enum class Order { PLAYS, ADDED, BPM, TITLE }

/** [low]..[high] is used by BPM, [values] by genre, quality and artist, [option] by the rest. */
data class Rule(val field: Field, val low: Int = 120, val high: Int = 140, val values: List<String> = emptyList(), val option: String = "") {
    val ready get() = if (field == Field.GENRE || field == Field.QUALITY || field == Field.ARTIST) values.isNotEmpty() else true
}

data class SmartPlaylist(
    val id: String, val name: String, val all: Boolean = true, val order: Order = Order.PLAYS, val limit: Int = 0, val rules: List<Rule> = emptyList()
)

val FIELD_OPTIONS = mapOf(
    Field.PLAYS to listOf("n0", "l5", "m10", "m20"), Field.ADDED to listOf("7", "30", "90"),
    Field.LIKE to listOf("y", "n"), Field.LENGTH to listOf("s", "m", "l")
)
val FIELD_DEFAULT = mapOf(Field.PLAYS to "m10", Field.ADDED to "30", Field.LIKE to "y", Field.LENGTH to "m")

fun Rule.matches(t: Facts, plays: Int, liked: Boolean, nowSec: Long): Boolean = when (field) {
    Field.BPM -> t.bpm in low..high
    Field.GENRE -> t.genre in values
    Field.QUALITY -> t.quality?.name in values
    Field.ARTIST -> values.any { it.equals(t.mainArtist, true) }
    Field.PLAYS -> when (option) { "n0" -> plays == 0; "l5" -> plays < 5; "m10" -> plays > 10; else -> plays > 20 }
    Field.ADDED -> nowSec - t.addedSec <= (option.toIntOrNull() ?: 30) * 86_400L
    Field.LIKE -> liked == (option == "y")
    Field.LENGTH -> t.durationMs > 0 && when (option) { "s" -> t.durationMs < 180_000; "m" -> t.durationMs in 180_000..360_000; else -> t.durationMs > 360_000 }
}

/** Every song that follows the rules, in order. The limit is applied by the caller, which also shows the total. */
fun <T : Facts> SmartPlaylist.find(songs: List<T>, plays: (T) -> Int, liked: (T) -> Boolean, nowSec: Long): List<T> {
    val active = rules.filter { it.ready }
    if (active.isEmpty()) return emptyList()
    val hits = songs.filter { t ->
        val p = plays(t)
        val l = liked(t)
        if (all) active.all { it.matches(t, p, l, nowSec) } else active.any { it.matches(t, p, l, nowSec) }
    }
    val by: Comparator<T> = when (order) {
        Order.PLAYS -> compareByDescending { plays(it) }
        Order.ADDED -> compareByDescending { it.addedSec }
        Order.BPM -> compareBy { if (it.bpm > 0) it.bpm else 999 }
        Order.TITLE -> compareBy { 0 }
    }
    return hits.sortedWith(by.thenBy { plain(it.title) })
}

fun SmartPlaylist.cut(found: Int) = if (limit > 0) minOf(limit, found) else found
