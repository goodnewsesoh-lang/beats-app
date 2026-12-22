package com.beats.app

import android.content.Context
import com.beats.app.audio.WaveformExtractor
import com.beats.app.data.SettingsStore
import com.beats.app.data.Song
import com.beats.app.data.SongDao
import com.beats.app.net.AceClient
import com.beats.app.net.AceException
import com.beats.app.net.AceProtocol
import com.beats.app.net.SongRequest
import com.beats.app.net.Vocals
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface GenState {
    data object Idle : GenState
    data class Running(val startedAt: Long, val title: String) : GenState
    data class Done(val songId: Long, val title: String) : GenState
    data class Failed(val message: String, val request: SongRequest) : GenState
}

/**
 * Creates one song at a time. It lives for as long as the app process does, so leaving the
 * Create screen does not stop a song that is being made.
 */
class GenerationManager(
    private val context: Context,
    private val settings: SettingsStore,
    private val dao: SongDao,
    private val client: AceClient,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<GenState>(GenState.Idle)
    val state: StateFlow<GenState> = _state.asStateFlow()

    private var job: Job? = null

    fun start(request: SongRequest) {
        if (_state.value is GenState.Running) return
        val key = settings.apiKey.value
        if (key.isBlank()) {
            _state.value = GenState.Failed("Add your ACE Music key in Settings first.", request)
            return
        }
        val title = request.title.trim().ifBlank { AceProtocol.defaultTitle(request) }
        _state.value = GenState.Running(System.currentTimeMillis(), title)
        GenerationService.start(context)

        job = scope.launch {
            try {
                val audio = client.generate(request, key, settings.baseUrl.value)
                if (audio.bytes.size < 2_000) {
                    throw AceException(AceException.Kind.BAD_RESPONSE, "ACE Music sent audio that is too short to play. Try again.")
                }
                val song = withContext(Dispatchers.IO) { saveSong(request, title, audio.bytes, audio.details.lyrics, audio.details.bpm) }
                val id = dao.insert(song)
                _state.value = GenState.Done(id, title)
            } catch (e: CancellationException) {
                _state.value = GenState.Idle
                throw e
            } catch (e: AceException) {
                _state.value = GenState.Failed(e.message ?: "Something went wrong. Try again.", request)
            } catch (e: Exception) {
                _state.value = GenState.Failed("Could not finish the song: ${e.message ?: e.javaClass.simpleName}", request)
            } finally {
                GenerationService.stop(context)
            }
        }
    }

    private fun saveSong(request: SongRequest, title: String, bytes: ByteArray, aiLyrics: String, aiBpm: Int?): Song {
        val dir = File(context.filesDir, "songs").apply { mkdirs() }
        val file = File(dir, "song_${System.currentTimeMillis()}.mp3")
        file.writeBytes(bytes)

        val peaks = WaveformExtractor.extract(file.path)
        val measured = WaveformExtractor.durationSeconds(file.path)
        val lyrics = when {
            request.vocals == Vocals.INSTRUMENTAL -> ""
            request.lyrics.isNotBlank() -> request.lyrics.trim()
            else -> aiLyrics
        }
        return Song(
            title = title,
            genre = request.genre,
            mood = request.mood,
            vocals = request.vocals.label,
            prompt = request.description.trim(),
            lyrics = lyrics,
            bpm = request.bpm ?: aiBpm,
            durationSec = measured ?: request.durationSec,
            filePath = file.path,
            peaks = peaks.joinToString(",") { (it * 1000).toInt().toString() },
            createdAt = System.currentTimeMillis(),
        )
    }

    fun cancel() {
        job?.cancel()
    }

    fun dismiss() {
        if (_state.value !is GenState.Running) _state.value = GenState.Idle
    }
}
