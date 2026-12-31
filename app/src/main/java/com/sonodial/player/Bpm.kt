package com.sonodial.player

import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private val DOUBLE_TIME = Regex("drum|d\\s*&\\s*b|dnb|jungle|dubstep|riddim|trap", RegexOption.IGNORE_CASE)

/** Finds the tempo of [x] (one channel). Gives 0 when there is no clear beat. Same method as the web app. */
fun detectBpm(x: FloatArray, rate: Int, genre: String): Int {
    val frame = 512
    val hop = 256
    val n = (x.size - frame) / hop
    if (n < 300) return 0
    // Splits the kick from the rest.
    val low = FloatArray(x.size)
    val a = (1 - exp(-2 * Math.PI * 150 / rate)).toFloat()
    var l = 0f
    for (i in x.indices) {
        l += a * (x[i] - l)
        low[i] = l
    }
    val eL = FloatArray(n)
    val eH = FloatArray(n)
    for (k in 0 until n) {
        var sl = 0f
        var sh = 0f
        for (j in k * hop until k * hop + frame) {
            val h = x[j] - low[j]
            sl += low[j] * low[j]
            sh += h * h
        }
        eL[k] = ln(1 + 400 * sl / frame)
        eH[k] = ln(1 + 400 * sh / frame)
    }
    val dL = FloatArray(n)
    val dH = FloatArray(n)
    for (k in 1 until n) {
        dL[k] = max(0f, eL[k] - eL[k - 1])
        dH[k] = max(0f, eH[k] - eH[k - 1])
    }
    val mL = dL.average().toFloat() + 1e-9f
    val mH = dH.average().toFloat() + 1e-9f
    // A held note has no hits: what is left is only the noise of the file.
    if (mL < .004f && mH < .004f) return 0
    val beat = FloatArray(n) { dL[it] / mL + .5f * dH[it] / mH }
    val window = 86
    val smooth = FloatArray(n)
    var acc = 0f
    for (k in 0 until n) {
        acc += beat[k]
        if (k >= window) acc -= beat[k - window]
        smooth[k] = acc / min(k + 1, window)
    }
    for (k in 0 until n) beat[k] = max(0f, beat[k] - smooth[k])
    val longest = min(360, n / 2)
    val same = FloatArray(longest + 2)
    for (lag in 8..longest) {
        var s = 0f
        for (k in lag until n) s += beat[k] * beat[k - lag]
        same[lag] = s / (n - lag)
    }
    val step = hop.toDouble() / rate
    fun at(lag: Double): Double {
        if (lag < 8 || lag >= longest) return 0.0
        val i = floor(lag).toInt()
        val f = lag - i
        return same[i] * (1 - f) + same[i + 1] * f
    }
    fun score(b: Double): Double {
        val lag = 60 / b / step
        return (at(lag) + .5 * at(2 * lag) + .25 * at(4 * lag) + .3 * at(lag * 1.5)) * exp(-.5 * (log2(b / 130) / .9).pow(2))
    }
    var best = 0.0
    var bpm = 0.0
    var sum = 0.0
    var count = 0
    var b = 60.0
    while (b <= 200) {
        val v = score(b)
        sum += v
        count++
        if (v > best) {
            best = v
            bpm = b
        }
        b += .25
    }
    if (bpm == 0.0 || best < 2.2 * (sum / count)) return 0
    val y0 = score(bpm - .25)
    val y1 = score(bpm)
    val y2 = score(bpm + .25)
    val bend = y0 - 2 * y1 + y2
    if (bend < 0) bpm += .25 * .5 * (y0 - y2) / bend
    while (bpm < 70) bpm *= 2
    while (bpm >= 180) bpm /= 2
    if (bpm < 100 && bpm * 2 < 190 && (at(60 / bpm / step / 2) > 2 * at(60 / bpm / step) || DOUBLE_TIME.containsMatchIn(genre))) bpm *= 2
    return bpm.roundToInt()
}
