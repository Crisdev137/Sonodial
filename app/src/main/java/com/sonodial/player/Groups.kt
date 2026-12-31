package com.sonodial.player

/** Artists whose real name has a comma or an "&": they are never split. */
private val WHOLE = listOf(
    "Tyler, The Creator", "Earth, Wind & Fire", "Crosby, Stills, Nash & Young", "Simon & Garfunkel", "Hall & Oates", "Mumford & Sons",
    "Years & Years", "Above & Beyond", "Chase & Status", "Camo & Krooked", "Dimitri Vegas & Like Mike", "Kool & the Gang",
    "Sly & the Family Stone", "Echo & the Bunnymen", "Katrina & the Waves", "Belle & Sebastian", "Brooks & Dunn", "Ike & Tina Turner",
    "Matt & Kim", "Bob Marley & The Wailers", "Prince & The Revolution", "Gerry & the Pacemakers", "Big Brother & the Holding Company",
    "Florence & The Machine", "Marina & The Diamonds", "Hardwell & Co"
)
private val SPLIT = Regex("\\s*[/;,&]\\s*|\\s+(?:[Ff]eat\\.?|[Ff]t\\.?|[Ff]eaturing|[Ww]ith|x|×|vs\\.?)\\s+")

/** A song made by several artists belongs to the first one. */
fun mainArtist(artist: String): String {
    val s = artist.trim()
    for (k in WHOLE) if (s.startsWith(k, true)) {
        val next = s.getOrNull(k.length)
        if (next == null || next.isWhitespace() || next in ",;/&") return s.take(k.length)
    }
    return s.split(SPLIT).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
}

/** "SVDDEN DEATH" and "Svdden Death" are one artist: the mixed case version wins, and if there is none it is made. */
fun bestName(names: Collection<String>): String {
    val counts = names.groupingBy { it }.eachCount()
    counts.filterKeys { it != it.uppercase() && it != it.lowercase() }.maxByOrNull { it.value }?.let { return it.key }
    val out = StringBuilder()
    var up = true
    for (c in names.first().lowercase()) {
        out.append(if (up) c.uppercaseChar() else c)
        up = c.isWhitespace() || c in "(-/&.,"
    }
    return out.toString()
}

enum class Release { SINGLE, EP, ALBUM }

private val NAMED = Regex("[-–(\\[]\\s*(single|ep)\\s*[)\\]]?\\s*$", RegexOption.IGNORE_CASE)

fun releaseType(name: String, tags: List<Tags>): Release {
    for (t in tags) if (t.release.isNotEmpty()) return when {
        Regex("\\bsingle\\b").containsMatchIn(t.release) -> Release.SINGLE
        Regex("\\bep\\b").containsMatchIn(t.release) -> Release.EP
        else -> Release.ALBUM
    }
    NAMED.find(name)?.let { return if (it.groupValues[1].equals("ep", true)) Release.EP else Release.SINGLE }
    val n = maxOf(tags.size, tags.maxOfOrNull { maxOf(it.track, it.tracks) } ?: 0)
    return if (n <= 3) Release.SINGLE else if (n <= 6) Release.EP else Release.ALBUM
}

private val BPM_STOPS = listOf(
    60 to 0xFF26256C, 80 to 0xFF1A69CC, 95 to 0xFF30ACF2, 108 to 0xFF128682, 118 to 0xFF1DBA36, 128 to 0xFFF1A800,
    138 to 0xFFE97E00, 148 to 0xFFE4321E, 160 to 0xFFBE2577, 175 to 0xFF793BBF, 200 to 0xFF391D76
)

/** Slow songs are blue, fast ones go through green and orange to red. */
fun bpmColor(bpm: Int): Long {
    if (bpm <= 60) return BPM_STOPS.first().second
    for (i in 1 until BPM_STOPS.size) {
        val (hi, b) = BPM_STOPS[i]
        if (bpm > hi) continue
        val (lo, a) = BPM_STOPS[i - 1]
        val t = (bpm - lo).toFloat() / (hi - lo)
        var out = 0xFFL
        for (s in listOf(16, 8, 0)) {
            val x = (a shr s and 255).toInt()
            val y = (b shr s and 255).toInt()
            out = (out shl 8) or Math.round(x + (y - x) * t).toLong()
        }
        return out
    }
    return BPM_STOPS.last().second
}

fun qualityBpm(q: Quality) = when (q) {
    Quality.LOW -> 80
    Quality.STANDARD -> 118
    Quality.HIGH -> 130
    Quality.HIFI -> 148
    Quality.HIRES -> 160
}
