package com.sonodial.player

import java.text.Normalizer

/** Plain rules shared by the whole app. No Android here, so they can be unit tested. */

enum class Quality { LOW, STANDARD, HIGH, HIFI, HIRES }

private val LOSSLESS = setOf("flac", "wav", "wave", "aif", "aiff", "aifc", "alac", "ape", "wv", "dsf", "dff")

fun isLossless(ext: String, mime: String): Boolean {
    val m = mime.lowercase()
    return ext.lowercase() in LOSSLESS || "flac" in m || "wav" in m || "aiff" in m || "alac" in m
}

/** Average bitrate worked out from size and length, like the web app does. */
fun kbps(sizeBytes: Long, durationMs: Long): Int =
    if (sizeBytes <= 0 || durationMs <= 0) 0 else (sizeBytes * 8 / durationMs).toInt()

fun qualityOf(lossless: Boolean, kbps: Int, bits: Int = 0, sampleRate: Int = 0): Quality? = when {
    lossless -> if (bits >= 24 || sampleRate > 48_000) Quality.HIRES else Quality.HIFI
    kbps <= 0 -> null
    kbps >= 700 -> Quality.HIFI
    kbps >= 224 -> Quality.HIGH
    kbps >= 112 -> Quality.STANDARD
    else -> Quality.LOW
}

class AudioInfo(val bits: Int, val sampleRate: Int)

/** Reads bit depth and sample rate from the first bytes of a FLAC or WAV file. */
fun readHeader(b: ByteArray): AudioInfo? {
    fun u(i: Int) = b[i].toInt() and 0xff
    fun tag(i: Int, s: String) = i + s.length <= b.size && s.indices.all { u(i + it) == s[it].code }
    var p = 0
    if (b.size > 10 && tag(0, "ID3")) p = 10 + (u(6) shl 21) + (u(7) shl 14) + (u(8) shl 7) + u(9)
    if (tag(p, "fLaC") && p + 22 <= b.size) {
        val q = p + 8 // STREAMINFO body
        val rate = (u(q + 10) shl 12) or (u(q + 11) shl 4) or (u(q + 12) shr 4)
        val bits = (((u(q + 12) and 1) shl 4) or (u(q + 13) shr 4)) + 1
        return AudioInfo(bits, rate)
    }
    if (tag(0, "RIFF") && tag(8, "WAVE")) {
        var i = 12
        while (i + 8 <= b.size) {
            val len = u(i + 4) or (u(i + 5) shl 8) or (u(i + 6) shl 16) or (u(i + 7) shl 24)
            if (tag(i, "fmt ") && i + 24 <= b.size) {
                val rate = u(i + 12) or (u(i + 13) shl 8) or (u(i + 14) shl 16) or (u(i + 15) shl 24)
                return AudioInfo(u(i + 22) or (u(i + 23) shl 8), rate)
            }
            if (len < 0) return null
            val next = i.toLong() + 8 + len + (len and 1)
            if (next > b.size) return null
            i = next.toInt()
        }
    }
    return null
}

private val NOT_MUSIC_DIR = Regex(
    "(^|/)(recordings?|voice[ _-]?recorder|voice[ _-]?memos?|voice[ _-]?notes?|sound[ _-]?recorder|call[ _-]?recordings?|callrecorder|notifications?|ringtones?|alarms?|ui|system[ _-]?sounds?|whatsapp[ _-]?(voice[ _-]?notes|audio)|telegram[ _-]?audio)(/|$)",
    RegexOption.IGNORE_CASE
)
private val NOT_MUSIC_NAME = Regex(
    "^(rec[ _-]?\\d|recording|new[ _-]?recording|voice[ _-]?(note|memo|\\d)|ptt-|aud-\\d|call[ _-]?(rec|from|to)|sound[ _-]?recording|audio_\\d{8}|record_\\d)",
    RegexOption.IGNORE_CASE
)

/** Same filter as "Filter non-music audio": hides short clips, voice notes and recordings. */
fun looksLikeMusic(folder: String, fileName: String, durationMs: Long): Boolean =
    !(durationMs in 1 until 30_000) && !NOT_MUSIC_DIR.containsMatchIn(folder) && !NOT_MUSIC_NAME.containsMatchIn(fileName)

fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = s % 3600 / 60
    val x = (s % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$x" else "$m:$x"
}

private val MARKS = Regex("\\p{Mn}+")

/** Lets "bjork" find "Björk". */
fun plain(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase()

val PALETTE = longArrayOf(
    0xFF1DBA36, 0xFF30ACF2, 0xFF2439B1, 0xFFF1A800, 0xFFE97E00, 0xFFE4321E, 0xFFF14B9F, 0xFF391D76, 0xFF2A6A88,
    0xFF128682, 0xFF15805C, 0xFFD35E18, 0xFF29398A, 0xFF8BAD13, 0xFF219628, 0xFF0D8669, 0xFFE98618, 0xFFBA1C47,
    0xFF49851C, 0xFFBE2577, 0xFF26256C, 0xFFDB4E76, 0xFF1A69CC, 0xFFFA8900, 0xFFC52728, 0xFF793BBF, 0xFF36A889, 0xFF3B61C6
)

/** Same colour the web app gives to a song without a cover. */
fun paletteFor(name: String): Long {
    var h = 0L
    for (c in name.ifEmpty { "sonodial" }) h = (h * 31 + c.code) and 0xffffffffL
    return PALETTE[(h % PALETTE.size).toInt()]
}

/** hue 0..360, saturation 0..1, lightness 0..1 */
class Hsl(val h: Float, val s: Float, val l: Float)

fun toHsl(argb: Int): Hsl {
    val r = (argb shr 16 and 255) / 255f
    val g = (argb shr 8 and 255) / 255f
    val b = (argb and 255) / 255f
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    val d = mx - mn
    val l = (mx + mn) / 2
    if (d == 0f) return Hsl(0f, 0f, l)
    val s = (d / (1 - kotlin.math.abs(2 * l - 1))).coerceIn(0f, 1f)
    var h = when (mx) {
        r -> ((g - b) / d) % 6
        g -> (b - r) / d + 2
        else -> (r - g) / d + 4
    } * 60
    if (h < 0) h += 360
    return Hsl(h, s, l)
}

fun fromHsl(c: Hsl): Int {
    val k = (1 - kotlin.math.abs(2 * c.l - 1)) * c.s
    val x = k * (1 - kotlin.math.abs((c.h / 60) % 2 - 1))
    val m = c.l - k / 2
    val (r, g, b) = when ((c.h / 60).toInt()) {
        0 -> Triple(k, x, 0f)
        1 -> Triple(x, k, 0f)
        2 -> Triple(0f, k, x)
        3 -> Triple(0f, x, k)
        4 -> Triple(x, 0f, k)
        else -> Triple(k, 0f, x)
    }
    fun v(f: Float) = ((f + m) * 255 + .5f).toInt().coerceIn(0, 255)
    return (255 shl 24) or (v(r) shl 16) or (v(g) shl 8) or v(b)
}

/** How bright a picture is, 0 black to 1 white. */
fun brightness(pixels: IntArray): Float {
    if (pixels.isEmpty()) return 0f
    var sum = 0.0
    for (p in pixels) sum += .299 * (p shr 16 and 255) + .587 * (p shr 8 and 255) + .114 * (p and 255)
    return (sum / pixels.size / 255).toFloat()
}

/** Readable accent for dark backgrounds, taken from the cover. Grey covers give white. */
fun accentOf(pixels: IntArray): Int {
    var x = 0.0
    var y = 0.0
    var weight = 0.0
    var sat = 0.0
    var n = 0
    for (p in pixels) {
        val c = toHsl(p)
        if (c.l < .07f || c.l > .96f) continue
        val w = .02 + c.s * c.s
        val a = Math.toRadians(c.h.toDouble())
        x += Math.cos(a) * w
        y += Math.sin(a) * w
        weight += w
        sat += c.s
        n++
    }
    if (n == 0 || sat / n < .12) return -1
    var h = Math.toDegrees(Math.atan2(y, x)).toFloat()
    if (h < 0) h += 360
    return fromHsl(Hsl(h % 360, (sat / n).toFloat().coerceIn(.55f, .85f), .66f))
}
