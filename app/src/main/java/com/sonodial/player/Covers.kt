package com.sonodial.player

import android.content.Context
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Covers chosen by the person or found online. They are kept in the app: the music files are never touched. */
object Covers {
    private fun folder(context: Context) = File(context.filesDir, "covers").apply { mkdirs() }

    fun file(context: Context, t: Track): File? = Store.covers[t.key]?.let { File(folder(context), it) }?.takeIf { it.exists() }

    suspend fun save(context: Context, keys: List<String>, picture: ByteArray) {
        val name = MessageDigest.getInstance("SHA-1").digest(picture).joinToString("") { "%02x".format(it) }
        withContext(Dispatchers.IO) { File(folder(context), name).writeBytes(picture) }
        withContext(Dispatchers.Main) {
            Store.keepCovers(keys.associateWith { name })
            Art.clear()
        }
    }
}
