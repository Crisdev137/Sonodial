package com.sonodial.player

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private class Bytes(val b: ByteArray) : Source {
        override val size get() = b.size.toLong()
        override fun read(at: Long, count: Int): ByteArray {
            if (at < 0 || at >= b.size) return ByteArray(0)
            return b.copyOfRange(at.toInt(), minOf(b.size.toLong(), at + count).toInt())
        }
    }

    private fun be(n: Int) = byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte())
    private fun le(n: Int) = be(n).reversedArray()
    private fun safe(n: Int) = byteArrayOf((n shr 21 and 127).toByte(), (n shr 14 and 127).toByte(), (n shr 7 and 127).toByte(), (n and 127).toByte())
    private fun ascii(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    @Test fun id3v23WithPictureFirst() {
        val o = ByteArrayOutputStream()
        fun frame(id: String, d: ByteArray) { o.write(ascii(id)); o.write(be(d.size)); o.write(byteArrayOf(0, 0)); o.write(d) }
        frame("APIC", ByteArray(500_000) { 7 })
        frame("TCON", byteArrayOf(1, 0xff.toByte(), 0xfe.toByte()) + "Drum & Bass Ñ".toByteArray(Charsets.UTF_16LE))
        frame("TBPM", byteArrayOf(0) + ascii("140"))
        frame("TRCK", byteArrayOf(0) + ascii("3/12"))
        frame("TXXX", byteArrayOf(0) + ascii("RELEASETYPE") + byteArrayOf(0) + ascii("EP"))
        frame("USLT", byteArrayOf(3) + ascii("eng") + byteArrayOf(0) + "[00:01.50]Hola señal".toByteArray())
        val body = o.toByteArray() + ByteArray(64)
        val t = readTags(Bytes(ascii("ID3") + byteArrayOf(3, 0, 0) + safe(body.size) + body + ByteArray(2000)))
        assertEquals("Drum & Bass Ñ", t.genre)
        assertEquals(140, t.bpm); assertEquals(3, t.track); assertEquals(12, t.tracks); assertEquals("ep", t.release)
        assertEquals("[00:01.50]Hola señal", t.lyrics)
    }

    @Test fun flacAndM4a() {
        val info = ByteArray(34)
        val v = (96_000L shl 12) or (1L shl 9) or (23L shl 4)
        for (i in 0..3) info[10 + i] = (v shr (24 - 8 * i)).toByte()
        val c = ByteArrayOutputStream()
        c.write(le(3)); c.write(ascii("abc")); c.write(le(3))
        for (x in listOf("GENRE=Dubstep", "bpm=174.6", "DATE=2025-02-01")) { c.write(le(x.length)); c.write(ascii(x)) }
        val cb = c.toByteArray()
        fun block(type: Int, d: ByteArray) = be((type shl 24) or d.size) + d
        val f = readTags(Bytes(ascii("fLaC") + block(0, info) + block(6, ByteArray(90_000)) + block(0x84, cb)))
        assertEquals(listOf("Dubstep", 175, 2025, 24, 96_000), listOf(f.genre, f.bpm, f.year, f.bits, f.rate))

        fun atom(n: String, d: ByteArray) = be(d.size + 8) + ascii(n) + d
        fun data(d: ByteArray) = atom("data", ByteArray(8) + d)
        val ilst = atom("ilst", atom("\u00a9gen", data(ascii("House"))) + atom("tmpo", data(byteArrayOf(0, 124))) + atom("trkn", data(byteArrayOf(0, 0, 0, 5, 0, 9, 0, 0))))
        val file = atom("ftyp", ascii("M4A 0000")) + atom("mdat", ByteArray(4000)) + atom("moov", atom("mvhd", ByteArray(100)) + atom("udta", atom("meta", ByteArray(4) + ilst)))
        val m = readTags(Bytes(file))
        assertEquals(listOf("House", 124, 5, 9), listOf(m.genre, m.bpm, m.track, m.tracks))
        readTags(Bytes(ByteArray(0))); readTags(Bytes(ascii("ID3") + ByteArray(5))); readTags(Bytes(ByteArray(50) { 0xff.toByte() }))
    }

    @Test fun artists() {
        assertEquals("PinkPantheress", mainArtist("PinkPantheress, Zara Larsson"))
        assertEquals("Tyler, The Creator", mainArtist("Tyler, The Creator feat. Someone"))
        assertEquals("Skrillex", mainArtist("Skrillex x Bladee"))
        assertEquals("Above & Beyond", mainArtist("Above & Beyond"))
        assertEquals("Svdden Death", bestName(listOf("SVDDEN DEATH", "SVDDEN DEATH", "Svdden Death")))
        assertEquals("Svdden Death", bestName(listOf("SVDDEN DEATH")))
        assertEquals(Release.EP, releaseType("Halo - EP", listOf(Tags())))
        assertEquals(Release.SINGLE, releaseType("Halo", List(2) { Tags() }))
        assertEquals(Release.ALBUM, releaseType("Halo", listOf(Tags(track = 9))))
        assertEquals(0xFFE97E00, bpmColor(138)); assertEquals(0xFF391D76, bpmColor(250))
    }

    private class S(
        override val title: String, override val bpm: Int, override val genre: String, override val quality: Quality?,
        override val mainArtist: String, override val addedSec: Long, override val durationMs: Long, val n: Int, val like: Boolean
    ) : Facts

    @Test fun smartPlaylists() {
        val now = 1_000_000_000L
        val s = listOf(
            S("Plomo", 150, "Bass", Quality.HIGH, "Tres Cables", now - 86_400 * 3, 200_000, 7, false),
            S("Kilómetro", 145, "Bass", Quality.HIGH, "Tres Cables", now - 86_400 * 40, 400_000, 18, true),
            S("Ártico", 145, "Dubstep", Quality.HIRES, "Oda Kern", now - 86_400 * 100, 100_000, 0, false),
            S("Faro", 0, "Ambient", null, "Oda Kern", now, 0, 0, false)
        )
        fun run(p: SmartPlaylist) = p.find(s, { it.n }, { it.like }, now).map { it.title }
        val bpm = Rule(Field.BPM, 138, 145)
        assertEquals(listOf("Ártico", "Kilómetro"), run(SmartPlaylist("a", "", order = Order.TITLE, rules = listOf(bpm))))
        assertEquals(listOf("Kilómetro"), run(SmartPlaylist("a", "", rules = listOf(bpm, Rule(Field.GENRE, values = listOf("Bass"))))))
        assertEquals(listOf("Kilómetro", "Plomo", "Ártico"), run(SmartPlaylist("a", "", all = false, rules = listOf(bpm, Rule(Field.GENRE, values = listOf("Bass"))))))
        assertEquals(listOf("Faro", "Ártico"), run(SmartPlaylist("a", "", order = Order.ADDED, rules = listOf(Rule(Field.PLAYS, option = "n0")))))
        assertEquals(listOf("Faro", "Plomo"), run(SmartPlaylist("a", "", order = Order.ADDED, rules = listOf(Rule(Field.ADDED, option = "7")))))
        assertEquals(listOf("Ártico"), run(SmartPlaylist("a", "", rules = listOf(Rule(Field.LENGTH, option = "s")))))
        assertTrue(run(SmartPlaylist("a", "", rules = listOf(Rule(Field.GENRE)))).isEmpty())
    }

    @Test fun lyrics() {
        val l = parseLyrics("[ar:X]\n[00:10.00][00:30.5]Coro\n[00:20]Verso\n")
        assertTrue(l.synced)
        assertEquals(listOf(10_000L, 20_000L, 30_500L), l.lines.map { it.atMs })
        assertEquals(-1, l.lineAt(0)); assertEquals(1, l.lineAt(25_000)); assertEquals(2, l.lineAt(99_000))
        assertEquals(false, parseLyrics("Hola\n\nMundo").synced)
    }

    @Test fun findsTheTempo() {
        val rate = 22050
        for (bpm in listOf(100, 128, 140, 174)) {
            val random = java.util.Random(3)
            val x = FloatArray(rate * 40)
            val beat = rate * 60.0 / bpm
            for (i in x.indices) {
                val at = (i % beat) / rate
                val off = ((i + beat / 2) % beat) / rate
                x[i] = (Math.sin(2 * Math.PI * 55 * at) * Math.exp(-at * 18) * .8 + random.nextGaussian() * Math.exp(-off * 60) * .15 + random.nextGaussian() * .01).toFloat()
            }
            assertEquals(bpm.toDouble(), detectBpm(x, rate, if (bpm == 174) "Drum & Bass" else "").toDouble(), 1.0)
        }
        assertEquals(0, detectBpm(FloatArray(rate * 30) { .2f }, rate, ""))
        val noise = java.util.Random(5)
        assertEquals(0, detectBpm(FloatArray(rate * 40) { (Math.sin(2 * Math.PI * 300 * it / rate) * .12 + noise.nextGaussian() * 1e-4).toFloat() }, rate, ""))
    }
}
