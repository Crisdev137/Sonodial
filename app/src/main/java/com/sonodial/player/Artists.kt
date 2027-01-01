package com.sonodial.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The photo of the artist. Until it arrives, or if there is none, the cover of one of the songs. */
@Composable
fun ArtistPhoto(a: Group, modifier: Modifier, shape: Shape, card: Boolean = false) {
    val context = LocalContext.current
    var photo by remember(a.name) { mutableStateOf(Info.cachedPhoto(a.name)) }
    LaunchedEffect(a.name, Store.autoInfo) { if (photo == null) photo = Info.photo(context, a.name) }
    val p = photo
    if (p == null) Thumb(a.tracks[0], modifier, shape, card)
    else Box(modifier.clip(shape).border(1.dp, Outline, shape)) { Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

/** What Wikipedia says about an artist, or about one of their albums. */
@Composable
fun About(name: String, artist: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    var text by remember(name) { mutableStateOf("") }
    var open by remember(name) { mutableStateOf(false) }
    LaunchedEffect(name, Store.autoInfo) { text = Info.about(context, name, artist, lang).orEmpty() }
    if (text.isNotEmpty()) Column(modifier.tap { open = !open }.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Label(text, size = 15.sp, color = Soft, lines = if (open) 60 else 3)
        Label(stringResource(if (open) R.string.less else R.string.more) + " · Wikipedia", Modifier.padding(top = 3.dp), 13.sp, FontWeight.SemiBold, Muted)
    }
}
