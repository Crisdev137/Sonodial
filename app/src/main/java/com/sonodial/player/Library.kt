package com.sonodial.player

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds the music that is already on the phone. Android keeps this index up to date by itself. */
object Library {
    val COLLECTION =
        if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    @Suppress("DEPRECATION")
    private val folderColumn =
        if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH else MediaStore.MediaColumns.DATA

    suspend fun scan(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE, folderColumn
        )
        val out = ArrayList<Track>()
        context.contentResolver.query(COLLECTION, columns, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(8).orEmpty()
                val duration = c.getLong(5)
                val path = c.getString(10).orEmpty()
                val folder = if (Build.VERSION.SDK_INT >= 29) path else path.substringBeforeLast('/', "") + "/"
                if (!looksLikeMusic(folder, name, duration)) continue
                val id = c.getLong(0)
                out += Track(
                    id = id,
                    uri = ContentUris.withAppendedId(COLLECTION, id),
                    title = known(c.getString(1)).ifEmpty { name.substringBeforeLast('.') },
                    artist = known(c.getString(2)),
                    album = known(c.getString(3)),
                    albumId = c.getLong(4),
                    durationMs = duration,
                    addedSec = c.getLong(6),
                    size = c.getLong(7),
                    ext = name.substringAfterLast('.', ""),
                    mime = c.getString(9).orEmpty()
                )
            }
        }
        out.sortedWith(compareBy<Track> { plain(it.title) }.thenBy { it.id })
    }

    private fun known(s: String?) = s?.trim()?.takeIf { it != MediaStore.UNKNOWN_STRING }.orEmpty()
}
