package com.beats.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.beats.app.data.BeatsDb
import com.beats.app.data.SettingsStore
import com.beats.app.data.Song
import com.beats.app.data.SongDao
import com.beats.app.net.AceClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class BeatsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}

/** Holds the pieces the whole app shares. */
class AppContainer(context: Context) {
    val settings = SettingsStore(context)
    private val db: BeatsDb = Room.databaseBuilder(context, BeatsDb::class.java, "beats.db").build()
    val songDao: SongDao get() = db.songs()
    val client = AceClient()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val generation = GenerationManager(context, settings, db.songs(), client, scope)
    val player: PlayerController by lazy { PlayerController(context) }

    fun deleteSong(song: Song) {
        scope.launch(Dispatchers.IO) {
            runCatching { File(song.filePath).delete() }
            songDao.delete(song.id)
        }
    }

    fun renameSong(id: Long, title: String) {
        scope.launch(Dispatchers.IO) {
            songDao.rename(id, title.trim().ifBlank { "Untitled" })
        }
    }
}
