package com.sonodial.player

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class Track(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val addedSec: Long,
    val size: Long,
    val ext: String,
    val mime: String
) {
    val lossless get() = isLossless(ext, mime)
    val searchKey = plain("$title $artist $album")
}
