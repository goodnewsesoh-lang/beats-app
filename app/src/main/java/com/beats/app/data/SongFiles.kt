package com.beats.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Sharing a song and saving a copy to the phone's Music folder. */
object SongFiles {

    private fun safeName(title: String): String {
        val cleaned = title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().take(60)
        return cleaned.ifBlank { "Beats song" }
    }

    fun share(context: Context, song: Song) {
        val file = File(song.filePath)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, song.title)
            putExtra(Intent.EXTRA_TEXT, "${song.title} - made with Beats")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Share song").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /** Saves an MP3 copy in Music/Beats. Returns true when it worked. */
    fun saveToMusic(context: Context, song: Song): Boolean {
        val source = File(song.filePath)
        if (!source.exists()) return false
        val name = safeName(song.title) + ".mp3"
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Beats")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return false
                val output = resolver.openOutputStream(uri) ?: return false
                output.use { out -> source.inputStream().use { input -> input.copyTo(out) } }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } else {
                @Suppress("DEPRECATION")
                val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                val dir = File(musicDir, "Beats")
                dir.mkdirs()
                val target = File(dir, name)
                source.copyTo(target, overwrite = true)
                MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf("audio/mpeg"), null)
            }
            return true
        } catch (e: Exception) {
            return false
        }
    }
}
