package com.beats.app

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Plays one song at a time. All calls must come from the main thread. */
class PlayerController(context: Context) {

    private val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private var loadedId: Long = -1

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    _duration.value = player.duration.coerceAtLeast(0L)
                }
                if (playbackState == Player.STATE_ENDED) {
                    player.pause()
                    player.seekTo(0)
                    _position.value = 0L
                }
            }
        })
    }

    fun load(songId: Long, path: String) {
        if (loadedId == songId) return
        loadedId = songId
        _position.value = 0L
        _duration.value = 0L
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        player.prepare()
    }

    fun toggle() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekToFraction(fraction: Float) {
        val total = player.duration
        if (total > 0) {
            val target = (total * fraction.coerceIn(0f, 1f)).toLong()
            player.seekTo(target)
            _position.value = target
        }
    }

    fun skipBy(milliseconds: Long) {
        val total = player.duration
        if (total <= 0) return
        val target = (player.currentPosition + milliseconds).coerceIn(0L, total)
        player.seekTo(target)
        _position.value = target
    }

    fun refreshPosition() {
        _position.value = player.currentPosition
    }

    fun stop() {
        player.pause()
        player.clearMediaItems()
        loadedId = -1
        _position.value = 0L
        _duration.value = 0L
        _isPlaying.value = false
    }
}
