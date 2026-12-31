package com.sonodial.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    @Test fun qualityLevels() {
        assertEquals(Quality.HIGH, qualityOf(false, kbps(6_013_695, 150_000)))
        assertEquals(Quality.STANDARD, qualityOf(false, 128))
        assertEquals(Quality.LOW, qualityOf(false, 96))
        assertEquals(Quality.HIFI, qualityOf(true, 900, 16, 44_100))
        assertEquals(Quality.HIRES, qualityOf(true, 900, 24, 44_100))
        assertEquals(Quality.HIRES, qualityOf(true, 900, 16, 96_000))
        assertEquals(null, qualityOf(false, 0))
    }

    @Test fun headers() {
        val flac = ByteArray(42)
        "fLaC".forEachIndexed { i, c -> flac[i] = c.code.toByte() }
        // 96000 Hz, 2 channels, 24 bits
        val v = (96_000L shl 12) or (1L shl 9) or (23L shl 4)
        for (i in 0..3) flac[18 + i] = (v shr (24 - 8 * i)).toByte()
        readHeader(flac)!!.let { assertEquals(24, it.bits); assertEquals(96_000, it.sampleRate) }
        val wav = ByteArray(44)
        fun put(at: Int, s: String) = s.forEachIndexed { i, c -> wav[at + i] = c.code.toByte() }
        put(0, "RIFF"); put(8, "WAVE"); put(12, "fmt "); wav[16] = 16
        wav[24] = 0x44; wav[25] = 0xAC.toByte(); wav[34] = 16
        readHeader(wav)!!.let { assertEquals(16, it.bits); assertEquals(44_100, it.sampleRate) }
        assertEquals(null, readHeader(ByteArray(3)))
    }

    @Test fun musicFilter() {
        assertTrue(looksLikeMusic("Music/Skrillex/", "Bangarang.mp3", 215_000))
        assertTrue(looksLikeMusic("Download/", "set.wav", 3_600_000))
        assertFalse(looksLikeMusic("WhatsApp/Media/WhatsApp Voice Notes/2026/", "PTT-1.opus", 60_000))
        assertFalse(looksLikeMusic("Music/", "ding.mp3", 4_000))
        assertFalse(looksLikeMusic("Recordings/", "x.m4a", 90_000))
    }

    @Test fun textAndColour() {
        assertEquals("3:05", clock(185_400))
        assertEquals("1:02:03", clock(3_723_000))
        assertEquals("bjork", plain("Björk"))
        assertEquals(-1, accentOf(IntArray(9) { 0xFF808080.toInt() }))
        assertEquals(1f, brightness(intArrayOf(-1)), .001f)
        assertEquals(0f, brightness(intArrayOf(0xFF000000.toInt())), .001f)
        val c = 0xFF2A6A88.toInt()
        val back = fromHsl(toHsl(c))
        for (s in listOf(16, 8, 0)) assertTrue(Math.abs((c shr s and 255) - (back shr s and 255)) <= 1)
        val green = toHsl(accentOf(IntArray(9) { 0xFF0A5A20.toInt() }))
        assertTrue(green.h in 120f..150f && green.l > .6f)
    }
}
