package com.sonodial.player

class LyricLine(val atMs: Long, val text: String)

/** [synced] is false when the lyrics have no times; then every line has -1. */
class Lyrics(val lines: List<LyricLine>, val synced: Boolean)

private val STAMP = Regex("\\[(\\d+):(\\d+)(?:[.:](\\d{1,3}))?]")

fun parseLyrics(raw: String): Lyrics {
    val timed = ArrayList<LyricLine>()
    for (line in raw.lines()) {
        val marks = STAMP.findAll(line).toList()
        if (marks.isEmpty()) continue
        val text = line.replace(STAMP, "").trim()
        for (m in marks) {
            val f = m.groupValues[3]
            val ms = if (f.isEmpty()) 0 else f.padEnd(3, '0').toLong()
            timed += LyricLine(m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1000 + ms, text)
        }
    }
    if (timed.isNotEmpty()) return Lyrics(timed.sortedBy { it.atMs }, true)
    return Lyrics(raw.trim().lines().map { LyricLine(-1, it.trim()) }, false)
}

fun Lyrics.lineAt(ms: Long): Int = if (!synced) -1 else lines.indexOfLast { it.atMs <= ms + 150 }
