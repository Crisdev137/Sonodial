package com.sonodial.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private sealed interface Pick {
    data object Fields : Pick
    data class Value(val at: Int) : Pick
    data object Sort : Pick
    data object Limit : Pick
}

@Composable
private fun matchText(ready: Boolean, n: Int) = when {
    !ready -> stringResource(R.string.add_rule_first)
    n == 0 -> stringResource(R.string.match_none)
    n == 1 -> stringResource(R.string.match_one)
    else -> stringResource(R.string.match_many, n)
}

@Composable
private fun limitText(n: Int) = if (n == 0) stringResource(R.string.no_limit) else songCount(n)

@Composable
fun SmartEditor(ui: Ui, start: SmartPlaylist) {
    val nav = ui.nav
    val focus = LocalFocusManager.current
    val new = start.id.isEmpty()
    var p by remember { mutableStateOf(start) }
    var pick by remember { mutableStateOf<Pick?>(null) }
    var shown by remember { mutableStateOf<Pick?>(null) }
    if (pick != null && shown != pick) shown = pick
    val ready = p.rules.any { it.ready }
    val found = remember(p.rules, p.all, p.order, ui.catalog) { ui.vm.find(p) }
    val cut = p.cut(found.size)
    val fallback = p.rules.firstOrNull { it.ready }?.let { ruleText(it) }.orEmpty()
    BackHandler(pick == null) { nav.draft = null }

    fun keep() {
        val rules = p.rules.filter { it.ready }
        if (rules.isEmpty()) {
            pick = Pick.Fields
            return
        }
        val saved = Store.keepSmart(p.copy(rules = rules, name = p.name.trim().ifEmpty { fallback }))
        nav.draft = null
        nav.open(Screen.SmartPage(saved.id))
    }

    Column(Modifier.fillMaxSize().background(Background).tap { focus.clearFocus() }.statusBarsPadding().imePadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.tap { nav.draft = null }.height(56.dp).padding(horizontal = 16.dp), Alignment.Center) { Label(stringResource(R.string.cancel)) }
            Label(stringResource(if (new) R.string.smart_playlist else R.string.edit_rules), Modifier.weight(1f), 17.sp, FontWeight.SemiBold, align = TextAlign.Center)
            Box(Modifier.tap { keep() }.height(56.dp).padding(horizontal = 16.dp), Alignment.Center) { Label(stringResource(if (new) R.string.create else R.string.save), weight = FontWeight.SemiBold, color = ui.accent) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SmartCover(p, 88.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Label(stringResource(R.string.name), Modifier.padding(bottom = 5.dp), 13.sp, color = Soft)
                    TextBox(p.name, fallback.ifEmpty { stringResource(R.string.playlist_name) }, ui.accent, focus = new, onDone = { focus.clearFocus() }) { p = p.copy(name = it.take(60)) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Label(stringResource(R.string.rules), size = 20.sp, weight = FontWeight.SemiBold)
                Row(Modifier.clip(Corner).background(Color(0xFF242426)).padding(3.dp)) {
                    for ((all, name) in listOf(true to R.string.all, false to R.string.any)) {
                        val on = p.all == all
                        Box(Modifier.clip(ThumbCorner).background(if (on) Color.White else Color.Transparent).tap { p = p.copy(all = all) }.height(34.dp).padding(horizontal = 14.dp), Alignment.Center) {
                            Label(stringResource(name), size = 14.sp, weight = FontWeight.SemiBold, color = if (on) Color.Black else Color.White)
                        }
                    }
                }
            }
            p.rules.forEachIndexed { i, r ->
                Row(Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(Corner).background(Color(0xFF1E1E20)).tap { focus.clearFocus(); pick = Pick.Value(i) }.padding(start = 14.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label(stringResource(fieldName(r.field)), size = 13.sp, color = Muted)
                        Label(ruleText(r), size = 16.sp, weight = FontWeight.SemiBold, lines = 2)
                    }
                    IconButton(Icons.close, stringResource(R.string.remove_rule), Soft, size = 19.dp) { p = p.copy(rules = p.rules.filterIndexed { n, _ -> n != i }) }
                }
            }
            Row(Modifier.fillMaxWidth().clip(Corner).border(1.dp, Outline, Corner).tap { focus.clearFocus(); pick = Pick.Fields }.height(50.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.plusCircle, ui.accent, size = 22.dp)
                Label(stringResource(R.string.add_rule), Modifier.padding(start = 12.dp), weight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(18.dp))
            for ((name, value, to) in listOf(Triple(R.string.sort_by, stringResource(orderName(p.order)), Pick.Sort), Triple(R.string.maximum, limitText(p.limit), Pick.Limit)))
                Row(Modifier.fillMaxWidth().tap { focus.clearFocus(); pick = to }.height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(stringResource(name), Modifier.weight(1f))
                    Label(value, color = Muted)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.chevron, Muted, size = 17.dp)
                }
            Spacer(Modifier.height(20.dp))
        }
        Column(Modifier.fillMaxWidth().background(Color(0xFF19191B)).padding(vertical = 14.dp)) {
            Label(matchText(ready, found.size), Modifier.padding(horizontal = 16.dp), 16.sp, FontWeight.SemiBold)
            if (cut < found.size) Label(stringResource(R.string.showing_first, cut), Modifier.padding(horizontal = 16.dp), 13.sp, color = Muted)
            if (found.isEmpty()) Label(stringResource(R.string.smart_fills), Modifier.padding(horizontal = 16.dp), 13.sp, color = Muted, lines = 2)
            else LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(found.take(minOf(cut, 14)), key = { it.id }) { Thumb(it, Modifier.size(44.dp), ThumbCorner) }
            }
        }
    }

    val s = shown ?: return
    BottomPanel(ui.vm.cover, pick != null, { pick = null }, { if (pick == null) shown = null }) {
        when (s) {
            Pick.Fields -> {
                Heading(stringResource(R.string.add_rule))
                Field.entries.forEach { f ->
                    val old = p.rules.indexOfFirst { it.field == f }
                    Option(stringResource(fieldName(f)), if (old >= 0) ruleText(p.rules[old]) else stringResource(fieldHint(f)), null) {
                        if (old < 0) p = p.copy(rules = p.rules + Rule(f, option = FIELD_DEFAULT[f].orEmpty()))
                        pick = Pick.Value(if (old < 0) p.rules.lastIndex else old)
                    }
                }
            }
            Pick.Sort -> {
                Heading(stringResource(R.string.sort_by))
                Order.entries.forEach { o -> Option(stringResource(orderName(o)), "", p.order == o) { p = p.copy(order = o); pick = null } }
            }
            Pick.Limit -> {
                Heading(stringResource(R.string.maximum))
                listOf(10, 25, 50, 100, 0).forEach { n -> Option(limitText(n), "", p.limit == n) { p = p.copy(limit = n); pick = null } }
            }
            is Pick.Value -> {
                val r = p.rules.getOrNull(s.at)
                if (r != null) {
                    Row(Modifier.fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Label(stringResource(fieldName(r.field)), Modifier.weight(1f).padding(horizontal = 20.dp), 18.sp, FontWeight.SemiBold)
                        Box(Modifier.tap { pick = null }.height(44.dp).padding(horizontal = 14.dp), Alignment.Center) { Label(stringResource(R.string.done), weight = FontWeight.SemiBold, color = ui.accent) }
                    }
                    Values(ui, r) { new -> p = p.copy(rules = p.rules.mapIndexed { i, x -> if (i == s.at) new else x }) }
                    Label(matchText(ready, found.size), Modifier.padding(horizontal = 20.dp, vertical = 12.dp), 14.sp, color = Soft)
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Label(text, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp), 18.sp, FontWeight.SemiBold)

@Composable
private fun Option(name: String, detail: String, on: Boolean?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Label(name, size = 16.sp, weight = FontWeight.SemiBold)
            if (detail.isNotEmpty()) Label(detail, size = 13.sp, color = Muted)
        }
        if (on != null) Mark(on)
    }
}

@Composable
private fun Values(ui: Ui, r: Rule, set: (Rule) -> Unit) {
    fun flip(v: String) = set(r.copy(values = if (v in r.values) r.values - v else r.values + v))
    when (r.field) {
        Field.BPM -> {
            Label(if (r.low == r.high) "${r.low}" else "${r.low} – ${r.high}", Modifier.fillMaxWidth().padding(vertical = 6.dp), 40.sp, FontWeight.SemiBold, align = TextAlign.Center, numbers = true)
            for ((name, value) in listOf(R.string.from to r.low, R.string.to to r.high)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.SpaceBetween) {
                    Label(stringResource(name), size = 14.sp, color = Soft)
                    Label("$value BPM", size = 14.sp, color = Soft, numbers = true)
                }
                Line((value - 60) / 140f, stringResource(name), Modifier.fillMaxWidth().padding(horizontal = 20.dp), scrolls = true, onChange = {
                    val v = 60 + (it * 140).roundToInt()
                    set(if (name == R.string.from) r.copy(low = v, high = maxOf(v, r.high)) else r.copy(high = v, low = minOf(v, r.low)))
                })
            }
            val left = ui.catalog.own.count { it.bpm == 0 }
            if (left > 0) Label(stringResource(R.string.without_bpm, left), Modifier.padding(horizontal = 20.dp, vertical = 4.dp), 14.sp, color = Muted, lines = 2)
            val run = ui.vm.analyzing
            if (run != null) Label(stringResource(R.string.analyzing, run.first, run.second), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), 15.sp, FontWeight.SemiBold, ui.accent, numbers = true)
            else if (ui.vm.withoutBpm().isNotEmpty()) Label(stringResource(R.string.analyze_bpm), Modifier.tap { ui.vm.analyzeBpm() }.padding(horizontal = 20.dp, vertical = 8.dp), 15.sp, FontWeight.SemiBold, ui.accent)
        }
        Field.QUALITY -> Quality.entries.reversed().forEach { q -> Option(qualityName(q), "", q.name in r.values) { flip(q.name) } }
        Field.GENRE -> {
            val names = remember(ui.catalog) { (ui.catalog.genres.map { it.name } + r.values).distinct() }
            if (names.isEmpty()) Label(stringResource(R.string.no_genres), Modifier.padding(horizontal = 20.dp), 14.sp, color = Muted, lines = 3)
            names.forEach { Option(it, "", it in r.values) { flip(it) } }
        }
        Field.ARTIST -> {
            val names = remember(ui.catalog) { (ui.catalog.artists.map { it.name } + r.values).distinct() }
            names.forEach { Option(it, "", it in r.values) { flip(it) } }
        }
        else -> FIELD_OPTIONS[r.field].orEmpty().forEach { o -> Option(stringResource(optionName(r.field, o)), "", r.option == o) { set(r.copy(option = o)) } }
    }
}
