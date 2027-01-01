package com.sonodial.player

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun Title(text: String, detail: String = "") {
    Label(text, Modifier.padding(horizontal = 20.dp), 18.sp, FontWeight.SemiBold)
    if (detail.isNotEmpty()) Label(detail, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), 13.sp, color = Muted, lines = 6)
}

@Composable
private fun Line(name: String, value: String, accent: Color, focus: Boolean = false, number: Boolean = false, set: (String) -> Unit) {
    Label(name, Modifier.padding(start = 20.dp, top = 10.dp, bottom = 5.dp), 13.sp, color = Soft)
    TextBox(value, "", accent, Modifier.padding(horizontal = 20.dp), focus, type = if (number) KeyboardType.Number else KeyboardType.Text) { set(it) }
}

@Composable
private fun TextAction(text: String, accent: Color, onClick: () -> Unit) =
    Box(Modifier.tap(onClick = onClick).height(40.dp), Alignment.CenterStart) { Label(text, size = 15.sp, weight = FontWeight.SemiBold, color = accent) }

/** A chosen picture, small enough to be a cover. */
private fun shrink(data: ByteArray): ByteArray? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, o)
    if (o.outWidth <= 0) return null
    var sample = 1
    while (minOf(o.outWidth, o.outHeight) / (sample * 2) >= 800) sample *= 2
    val b = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val m = minOf(b.width, b.height)
    val out = ByteArrayOutputStream()
    Bitmap.createBitmap(b, (b.width - m) / 2, (b.height - m) / 2, m, m).compress(Bitmap.CompressFormat.JPEG, 90, out)
    return out.toByteArray()
}

@Composable
fun CoverRow(ui: Ui, t: Track, keys: List<String>, artist: String, album: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<Int?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val p = withContext(Dispatchers.IO) { try { context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let(::shrink) } catch (e: java.io.IOException) { null } }
            if (p != null) ui.vm.saveCover(keys, p)
        }
    }
    Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Thumb(t, Modifier.size(84.dp), Corner, true)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            TextAction(stringResource(R.string.change_cover), ui.accent) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            TextAction(stringResource(status ?: R.string.search_cover), if (status == null) ui.accent else Soft) {
                if (artist.isBlank() || album.isBlank()) status = R.string.cover_needs
                else {
                    status = R.string.searching
                    scope.launch {
                        val c = Info.albumCover(mainArtist(artist), album)
                        if (c.picture != null) ui.vm.saveCover(keys, c.picture)
                        status = if (c.picture != null) null else if (c.answered) R.string.cover_none else R.string.no_connection
                    }
                }
            }
        }
    }
}

@Composable
private fun Save(ui: Ui, ok: Int = R.string.save, enabled: Boolean = true, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.End, Alignment.CenterVertically) {
        Box(Modifier.tap { ui.nav.sheet = null }.height(46.dp).padding(horizontal = 20.dp), Alignment.Center) { Label(stringResource(R.string.cancel), weight = FontWeight.SemiBold) }
        WhiteButton(stringResource(ok), enabled = enabled, onClick = onSave)
    }
}

@Composable
fun EditAlbum(ui: Ui, a: Album) {
    var name by remember { mutableStateOf(a.name) }
    var artist by remember { mutableStateOf(a.artist) }
    var year by remember { mutableStateOf(if (a.year > 0) "${a.year}" else "") }
    Title(stringResource(R.string.edit_album), stringResource(R.string.edit_about))
    CoverRow(ui, a.tracks[0], a.tracks.map { it.key }, artist, name)
    Line(stringResource(R.string.album), name, ui.accent, true) { name = it }
    Line(stringResource(R.string.artist), artist, ui.accent) { artist = it }
    Line(stringResource(R.string.year), year, ui.accent, number = true) { year = it.filter(Char::isDigit).take(4) }
    Save(ui, enabled = name.isNotBlank()) {
        ui.vm.saveAlbum(a, name.trim(), artist.trim(), year.toIntOrNull() ?: 0)
        ui.nav.sheet = null
    }
}

@Composable
fun EditArtist(ui: Ui, name: String) {
    var v by remember { mutableStateOf(name) }
    Title(stringResource(R.string.edit_artist))
    Line(stringResource(R.string.name), v, ui.accent, true) { v = it.take(80) }
    fun keep(to: String) {
        Store.renameArtist(name, to)
        ui.nav.leaveArtist(name)
        ui.vm.refresh()
        ui.nav.sheet = null
    }
    if (Store.artistNames.containsValue(name)) Box(Modifier.padding(horizontal = 20.dp)) { TextAction(stringResource(R.string.restore_name), ui.accent) { keep("") } }
    Save(ui, enabled = v.isNotBlank() && v.trim() != name) { keep(v.trim()) }
}

@Composable
fun EditLyrics(ui: Ui, t: Track) {
    val context = LocalContext.current
    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        if (text.isEmpty()) text = LyricsRepo.text(context, t)
    }
    Title(stringResource(R.string.lyrics), t.title)
    BasicTextField(
        text, { text = it }, Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().focusRequester(focus),
        textStyle = TextStyle(color = Color.White, fontSize = 16.sp, fontFamily = Figtree, lineHeight = 22.sp), cursorBrush = SolidColor(ui.accent), maxLines = 12
    ) { inner ->
        Box(Modifier.fillMaxWidth().heightIn(min = 150.dp).clip(Corner).background(Color(0x1FFFFFFF)).padding(14.dp)) {
            if (text.isEmpty()) Label(stringResource(R.string.lyrics_hint), size = 16.sp, color = Muted, lines = 4)
            inner()
        }
    }
    Save(ui) {
        ui.vm.saveLyrics(t, text)
        ui.nav.sheet = null
    }
}

@Composable
fun Folders(ui: Ui, without: Boolean) {
    val all = remember { ui.vm.folders() }
    var picked by remember { mutableStateOf(if (without) Store.foldersOut else Store.foldersIn) }
    Title(stringResource(if (without) R.string.folders_out else R.string.folders_in), stringResource(if (without) R.string.folders_out_about else R.string.folders_in_about))
    all.forEach { (path, n) ->
        val on = path in picked
        Row(Modifier.fillMaxWidth().tap { picked = if (on) picked - path else picked + path }.padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.folder, Color.White, size = 24.dp)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Label(path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }, size = 16.sp, weight = FontWeight.SemiBold)
                Label("$path · ${songCount(n)}", size = 13.sp, color = Muted)
            }
            Mark(on)
        }
    }
    Save(ui) {
        if (without) Store.keepFolders(Store.foldersIn, picked) else Store.keepFolders(picked, Store.foldersOut)
        ui.vm.refresh()
        ui.nav.sheet = null
    }
}

@Composable
private fun Steps(list: Int, button: Int, url: String) {
    val context = LocalContext.current
    Label(stringResource(list), Modifier.padding(horizontal = 20.dp, vertical = 8.dp), 14.sp, color = Soft, lines = 14)
    Box(Modifier.padding(horizontal = 20.dp)) { TextAction(stringResource(button), Color.White) { browse(context, url) } }
}

fun browse(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: android.content.ActivityNotFoundException) {
        // No browser on this phone.
    }
}

@Composable
fun LastFmForm(ui: Ui) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val a = Store.lastFm
    var key by remember { mutableStateOf(a.key) }
    var secret by remember { mutableStateOf(a.secret) }
    var status by remember { mutableStateOf<Int?>(null) }
    if (a.session.isNotEmpty()) {
        Title("Last.fm", stringResource(R.string.lastfm_on, a.user))
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            WhiteButton(stringResource(R.string.disconnect)) {
                Store.keepLastFm(LastFmAccount(a.key, a.secret))
                ui.nav.sheet = null
            }
        }
        return
    }
    Title("Last.fm", stringResource(R.string.lastfm_about))
    Steps(R.string.lastfm_steps, R.string.lastfm_open, "https://www.last.fm/api/account/create")
    Line("API Key", key, ui.accent, true) { key = it.trim() }
    Line("Shared Secret", secret, ui.accent) { secret = it.trim() }
    status?.let { Label(stringResource(it), Modifier.padding(horizontal = 20.dp, vertical = 10.dp), 14.sp, color = Color(0xFFFFB4A8), lines = 3) }
    Save(ui, R.string.connect, key.length >= 20 && secret.length >= 20) {
        status = R.string.searching
        scope.launch {
            try {
                val url = LastFm.start(key, secret)
                if (url == null) status = R.string.lastfm_wrong
                else {
                    ui.nav.sheet = null
                    browse(context, url)
                }
            } catch (e: java.io.IOException) {
                status = R.string.no_connection
            }
        }
    }
}

@Composable
fun AudiusForm(ui: Ui) {
    var key by remember { mutableStateOf(Store.audiusKey) }
    Title("Audius", stringResource(R.string.audius_about))
    Steps(R.string.audius_steps, R.string.audius_open, "https://audius.co/settings")
    Line("API Key", key, ui.accent, true) { key = it.trim() }
    Save(ui) {
        Store.keepAudiusKey(key)
        ui.nav.sheet = null
    }
}
