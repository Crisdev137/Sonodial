package com.sonodial.player

/** What the file says about itself and Android's own index does not keep. */
data class Tags(
    val genre: String = "", val bpm: Int = 0, val year: Int = 0, val track: Int = 0, val tracks: Int = 0, val disc: Int = 0,
    val bits: Int = 0, val rate: Int = 0, val release: String = "", val lyrics: String = ""
)

/** Random access to a file: only the few bytes that matter are read, never the pictures or the audio. */
interface Source {
    val size: Long
    fun read(at: Long, count: Int): ByteArray
}

private const val MAX_TEXT = 256 * 1024

fun readTags(s: Source): Tags {
    val head = s.read(0, 16)
    val start = if (head.isTag(0, "ID3") && head.size >= 10) 10L + syncsafe(head, 6) else 0L
    val b = Builder()
    if (start > 0) id3(s, head, b)
    val h = if (start > 0) s.read(start, 16) else head
    when {
        h.isTag(0, "fLaC") -> flac(s, start + 4, b)
        head.isTag(0, "RIFF") -> readHeader(s.read(0, 64 * 1024))?.let { b.bits = it.bits; b.rate = it.sampleRate }
        head.isTag(4, "ftyp") -> atoms(s, 0, s.size, b, 0)
    }
    return b.build()
}

private class Builder {
    var genre = ""
    var bpm = 0
    var year = 0
    var track = 0
    var tracks = 0
    var disc = 0
    var bits = 0
    var rate = 0
    var release = ""
    var lyrics = ""

    fun put(key: String, value: String) {
        val v = value.trim('\u0000', ' ', '\n', '\r')
        if (v.isEmpty()) return
        when (key) {
            "GENRE" -> if (genre.isEmpty()) genre = v.replace(Regex("^\\(\\d+\\)"), "").replace('\u0000', ';').trim()
            "BPM" -> if (bpm == 0) bpm = bpmOf(v)
            "YEAR" -> if (year == 0) year = Regex("\\d{4}").find(v)?.value?.toInt() ?: 0
            "TRACK" -> if (track == 0) {
                val p = v.split('/')
                track = p[0].trim().toIntOrNull() ?: 0
                tracks = p.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
            }
            "DISC" -> if (disc == 0) disc = v.substringBefore('/').trim().toIntOrNull() ?: 0
            "RELEASE" -> if (release.isEmpty()) release = v.lowercase()
            "LYRICS" -> if (lyrics.isEmpty()) lyrics = v.replace("\r\n", "\n").replace('\r', '\n')
        }
    }

    fun build() = Tags(genre, bpm, year, track, tracks, disc, bits, rate, release, lyrics)
}

fun bpmOf(v: String): Int {
    val n = v.trim().replace(',', '.').toFloatOrNull() ?: return 0
    return if (n in 40f..300f) Math.round(n) else 0
}

private fun ByteArray.u(i: Int) = this[i].toInt() and 0xff
private fun ByteArray.isTag(i: Int, s: String) = i + s.length <= size && s.indices.all { u(i + it) == s[it].code }
private fun ByteArray.be32(i: Int) = (u(i) shl 24) or (u(i + 1) shl 16) or (u(i + 2) shl 8) or u(i + 3)
private fun ByteArray.le32(i: Int) = u(i) or (u(i + 1) shl 8) or (u(i + 2) shl 16) or (u(i + 3) shl 24)
private fun syncsafe(b: ByteArray, i: Int) = (b.u(i) shl 21) or (b.u(i + 1) shl 14) or (b.u(i + 2) shl 7) or b.u(i + 3)

private fun releaseKey(k: String) =
    k.uppercase().filter { it.isLetterOrDigit() } in setOf("MUSICBRAINZALBUMTYPE", "RELEASETYPE", "ALBUMTYPE")

private val ID3 = mapOf(
    "TCON" to "GENRE", "TBPM" to "BPM", "TYER" to "YEAR", "TDRC" to "YEAR", "TRCK" to "TRACK", "TPOS" to "DISC",
    "TCO" to "GENRE", "TBP" to "BPM", "TYE" to "YEAR", "TRK" to "TRACK", "TPA" to "DISC"
)

private fun id3(s: Source, head: ByteArray, b: Builder) {
    val version = head.u(3)
    val end = 10L + syncsafe(head, 6)
    var p = 10L
    if (version >= 3 && head.u(5) and 0x40 != 0) {
        val x = s.read(p, 4)
        if (x.size < 4) return
        p += if (version == 4) syncsafe(x, 0) else x.be32(0) + 4
    }
    val short = version < 3
    val hs = if (short) 6 else 10
    var guard = 0
    while (p + hs < end && guard++ < 400) {
        val h = s.read(p, hs)
        if (h.size < hs || h.u(0) == 0) break
        val id = String(h, 0, if (short) 3 else 4, Charsets.ISO_8859_1)
        val len = when {
            short -> (h.u(3) shl 16) or (h.u(4) shl 8) or h.u(5)
            version == 4 -> syncsafe(h, 4)
            else -> h.be32(4)
        }
        if (len < 0 || p + hs + len > end) break
        val key = ID3[id]
        if (len in 2..MAX_TEXT && (key != null || id == "TXXX" || id == "TXX" || id == "USLT" || id == "ULT")) {
            val d = s.read(p + hs, len)
            if (d.size > 1) when {
                key != null -> b.put(key, text(d, 1, d.size, d.u(0)))
                id[0] == 'T' -> {
                    val cut = textEnd(d, 1, d.u(0))
                    if (releaseKey(text(d, 1, cut, d.u(0)))) b.put("RELEASE", text(d, cut + width(d.u(0)), d.size, d.u(0)))
                }
                d.size > 4 -> b.put("LYRICS", text(d, textEnd(d, 4, d.u(0)) + width(d.u(0)), d.size, d.u(0)))
            }
        }
        p += hs + len
    }
}

private fun width(encoding: Int) = if (encoding == 1 || encoding == 2) 2 else 1

private fun textEnd(d: ByteArray, from: Int, encoding: Int): Int {
    val w = width(encoding)
    var i = from
    while (i + w <= d.size) {
        if (d.u(i) == 0 && (w == 1 || d.u(i + 1) == 0)) return i
        i += w
    }
    return d.size
}

private fun text(d: ByteArray, from: Int, to: Int, encoding: Int): String {
    if (from >= to || from >= d.size) return ""
    val n = minOf(to, d.size) - from
    return when (encoding) {
        1 -> String(d, from, n, if (n >= 2 && d.u(from) == 0xff || n >= 2 && d.u(from) == 0xfe) Charsets.UTF_16 else Charsets.UTF_16LE)
        2 -> String(d, from, n, Charsets.UTF_16BE)
        3 -> String(d, from, n, Charsets.UTF_8)
        else -> String(d, from, n, Charsets.ISO_8859_1)
    }
}

private fun flac(s: Source, from: Long, b: Builder) {
    var p = from
    var guard = 0
    while (p + 4 <= s.size && guard++ < 60) {
        val h = s.read(p, 4)
        if (h.size < 4) return
        val len = (h.u(1) shl 16) or (h.u(2) shl 8) or h.u(3)
        when (h.u(0) and 0x7f) {
            0 -> s.read(p + 4, 18).takeIf { it.size == 18 }?.let {
                b.rate = (it.u(10) shl 12) or (it.u(11) shl 4) or (it.u(12) shr 4)
                b.bits = (((it.u(12) and 1) shl 4) or (it.u(13) shr 4)) + 1
            }
            4 -> if (len <= 4 * MAX_TEXT) comments(s.read(p + 4, len), b)
        }
        if (h.u(0) and 0x80 != 0) return
        p += 4 + len
    }
}

private fun comments(d: ByteArray, b: Builder) {
    if (d.size < 8) return
    var i = 4 + d.le32(0)
    if (i < 4 || i + 4 > d.size) return
    var n = d.le32(i)
    i += 4
    while (n-- > 0 && i + 4 <= d.size) {
        val len = d.le32(i)
        i += 4
        if (len < 0 || i + len > d.size) return
        val t = String(d, i, len, Charsets.UTF_8)
        i += len
        val v = t.substringAfter('=', "")
        when (val k = t.substringBefore('=').uppercase()) {
            "GENRE", "BPM", "LYRICS" -> b.put(k, v)
            "UNSYNCEDLYRICS" -> b.put("LYRICS", v)
            "DATE", "YEAR" -> b.put("YEAR", v)
            "TRACKNUMBER" -> b.put("TRACK", v)
            "TRACKTOTAL", "TOTALTRACKS" -> if (b.tracks == 0) b.tracks = v.trim().toIntOrNull() ?: 0
            "DISCNUMBER" -> b.put("DISC", v)
            else -> if (releaseKey(k)) b.put("RELEASE", v)
        }
    }
}

private val COPYRIGHT = 0xA9.toChar()

private fun atoms(s: Source, from: Long, to: Long, b: Builder, depth: Int) {
    var p = from
    var guard = 0
    while (p + 8 <= to && guard++ < 500) {
        val h = s.read(p, 16)
        if (h.size < 8) return
        var len = h.be32(0).toLong() and 0xffffffffL
        var skip = 8L
        if (len == 1L && h.size == 16) {
            len = (h.be32(8).toLong() shl 32) or (h.be32(12).toLong() and 0xffffffffL)
            skip = 16
        } else if (len == 0L) len = to - p
        if (len < skip || p + len > to) return
        val name = String(h, 4, 4, Charsets.ISO_8859_1)
        when (name) {
            "moov", "udta", "ilst" -> atoms(s, p + skip, p + len, b, depth + 1)
            "meta" -> atoms(s, p + skip + 4, p + len, b, depth + 1)
            "${COPYRIGHT}gen", "${COPYRIGHT}day", "${COPYRIGHT}lyr", "tmpo", "trkn", "disk" -> if (depth >= 3 && len <= MAX_TEXT) {
                val d = s.read(p + skip, (len - skip).toInt())
                if (d.size > 16 && d.isTag(4, "data")) {
                    fun number(at: Int) = if (at + 1 < d.size) (d.u(at) shl 8) or d.u(at + 1) else 0
                    when (name) {
                        "tmpo" -> b.put("BPM", number(16).toString())
                        "trkn" -> b.put("TRACK", "${number(18)}/${number(20)}")
                        "disk" -> b.put("DISC", number(18).toString())
                        else -> b.put(
                            when (name[1]) { 'g' -> "GENRE"; 'd' -> "YEAR"; else -> "LYRICS" }, String(d, 16, d.size - 16, Charsets.UTF_8)
                        )
                    }
                }
            }
        }
        p += len
    }
}
