package com.sonodial.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

fun fieldName(f: Field) = when (f) {
    Field.BPM -> R.string.bpm
    Field.GENRE -> R.string.genre
    Field.QUALITY -> R.string.quality
    Field.ARTIST -> R.string.artist
    Field.PLAYS -> R.string.plays
    Field.ADDED -> R.string.date_added
    Field.LIKE -> R.string.likes
    Field.LENGTH -> R.string.duration
}

fun fieldHint(f: Field) = when (f) {
    Field.BPM -> R.string.hint_bpm
    Field.QUALITY -> R.string.hint_quality
    Field.GENRE, Field.ARTIST -> R.string.hint_several
    Field.PLAYS -> R.string.hint_plays
    Field.ADDED -> R.string.hint_added
    Field.LIKE -> R.string.hint_like
    Field.LENGTH -> R.string.hint_length
}

fun optionName(f: Field, option: String) = when (f) {
    Field.PLAYS -> when (option) { "n0" -> R.string.plays_0; "l5" -> R.string.plays_5; "m10" -> R.string.plays_10; else -> R.string.plays_20 }
    Field.ADDED -> when (option) { "7" -> R.string.added_7; "30" -> R.string.added_30; else -> R.string.added_90 }
    Field.LIKE -> if (option == "y") R.string.liked else R.string.not_liked
    else -> when (option) { "s" -> R.string.length_s; "m" -> R.string.length_m; else -> R.string.length_l }
}

fun orderName(o: Order) = when (o) {
    Order.PLAYS -> R.string.order_plays
    Order.ADDED -> R.string.order_added
    Order.BPM -> R.string.order_bpm
    Order.TITLE -> R.string.order_title
}

@Composable
fun ruleText(r: Rule): String = when (r.field) {
    Field.BPM -> if (r.low == r.high) "${r.low} BPM" else stringResource(R.string.bpm_range, r.low, r.high)
    Field.GENRE, Field.ARTIST -> r.values.joinToString(", ")
    Field.QUALITY -> {
        val out = ArrayList<String>()
        for (v in r.values) out += qualityName(Quality.valueOf(v))
        out.joinToString(", ")
    }
    else -> stringResource(optionName(r.field, r.option))
}.ifEmpty { stringResource(R.string.choose_one) }

@Composable
fun rulesText(p: SmartPlaylist): String {
    val out = ArrayList<String>()
    for (r in p.rules) if (r.ready) out += ruleText(r)
    return out.joinToString(if (p.all) " · " else " ${stringResource(R.string.or)} ")
}

/** The cover of a smart playlist is its first rule, in the colour the app gives to that BPM, genre or quality. */
@Composable
fun SmartCover(p: SmartPlaylist, size: Dp) {
    val r = p.rules.firstOrNull { it.ready }
    val days = stringResource(R.string.days)
    var text = ""
    var icon: androidx.compose.ui.graphics.vector.ImageVector? = null
    var color = Color(0xFF6B7280)
    when (r?.field) {
        null -> icon = Icons.rules
        Field.BPM -> {
            color = Color(bpmColor((r.low + r.high) / 2))
            text = if (r.low == r.high) "${r.low}" else "${r.low}\n${r.high}"
        }
        Field.GENRE, Field.ARTIST -> {
            color = Color(paletteFor(r.values[0]))
            text = r.values[0].split(' ').take(2).joinToString("\n")
        }
        Field.QUALITY -> Quality.valueOf(r.values[0]).let {
            color = Color(bpmColor(qualityBpm(it)))
            icon = Icons.of(it)
        }
        Field.LIKE -> {
            icon = if (r.option == "y") Icons.heartFull else Icons.heart
            if (r.option == "y") color = Color(PALETTE[0])
        }
        Field.PLAYS -> {
            color = Color(PALETTE[1])
            text = when (r.option) { "n0" -> "0"; "l5" -> "<5"; "m10" -> "10+"; else -> "20+" }
        }
        Field.ADDED -> {
            color = Color(PALETTE[9])
            text = "${r.option}\n$days"
        }
        Field.LENGTH -> {
            color = Color(PALETTE[7])
            text = when (r.option) { "s" -> "<3"; "m" -> "3–6"; else -> "6+" } + "\nmin"
        }
    }
    Box(
        Modifier.size(size).clip(Corner).background(Brush.linearGradient(listOf(color, mix(color, Color.Black, .48f)))).border(androidx.compose.ui.unit.Dp.Hairline, Outline, Corner),
        Alignment.Center
    ) {
        val longest = text.split('\n').maxOf { it.length }.coerceAtLeast(1)
        if (icon != null) Icon(icon!!, Color.White, size = size * .5f)
        else Label(text, size = (size.value * minOf(.37f, 1.5f / longest)).sp, weight = FontWeight.SemiBold, lines = 2, align = TextAlign.Center)
    }
}
