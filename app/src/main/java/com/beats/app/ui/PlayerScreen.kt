@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.beats.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.beats.app.AppContainer
import com.beats.app.data.SongFiles
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun PlayerScreen(container: AppContainer, songId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val song by remember(songId) { container.songDao.observe(songId) }.collectAsState(initial = null)
    val player = container.player
    val isPlaying by player.isPlaying.collectAsState()
    val position by player.position.collectAsState()
    val duration by player.duration.collectAsState()

    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    val current = song
    val fileMissing = current != null && !File(current.filePath).exists()

    LaunchedEffect(current?.id, fileMissing) {
        if (current != null && !fileMissing) player.load(current.id, current.filePath)
    }
    LaunchedEffect(isPlaying) {
        player.refreshPosition()
        while (isPlaying) {
            delay(80)
            player.refreshPosition()
        }
    }
    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    fun saveCopy() {
        val target = song ?: return
        val ok = SongFiles.saveToMusic(context, target)
        val message = if (ok) "Saved to your Music folder, in Beats." else "Could not save the song. Check that Beats can use storage."
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) saveCopy() else Toast.makeText(context, "Allow storage access to save songs to your Music folder.", Toast.LENGTH_LONG).show()
    }

    if (current == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    val peaks = remember(current.peaks) { parsePeaks(current.peaks) }
    val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showRename = true }) {
                Icon(Icons.Rounded.Edit, contentDescription = "Rename song")
            }
            IconButton(onClick = { showDelete = true }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete song")
            }
        }

        Text(current.title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = {}, label = { Text(current.genre) })
            AssistChip(onClick = {}, label = { Text(current.vocals) })
            if (current.mood.isNotBlank()) AssistChip(onClick = {}, label = { Text(current.mood) })
            current.bpm?.let { AssistChip(onClick = {}, label = { Text("$it BPM") }) }
        }

        Spacer(Modifier.height(24.dp))
        if (fileMissing) {
            Text(
                "The audio file for this song is missing from the phone. Delete it and create it again.",
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            Waveform(
                peaks = peaks,
                progress = progress,
                modifier = Modifier.fillMaxWidth().height(110.dp),
                onSeek = { fraction -> player.seekToFraction(fraction) },
            )
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(position), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    formatTime(if (duration > 0) duration else current.durationSec * 1000L),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { player.skipBy(-10_000) }) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "Back 10 seconds", modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.width(16.dp))
                FilledIconButton(onClick = { player.toggle() }, modifier = Modifier.size(72.dp)) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(40.dp),
                    )
                }
                Spacer(Modifier.width(16.dp))
                IconButton(onClick = { player.skipBy(10_000) }) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10 seconds", modifier = Modifier.size(32.dp))
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { SongFiles.share(context, current) },
                enabled = !fileMissing,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share")
            }
            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT < 29 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                    ) {
                        storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        saveCopy()
                    }
                },
                enabled = !fileMissing,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save MP3")
            }
        }

        if (current.prompt.isNotBlank()) {
            SectionTitle("Description")
            Text(current.prompt, style = MaterialTheme.typography.bodyLarge)
        }
        SectionTitle("Lyrics")
        Text(
            current.lyrics.ifBlank { if (current.vocals == "Instrumental") "This song has no vocals." else "No lyrics were saved for this song." },
            style = MaterialTheme.typography.bodyLarge,
            color = if (current.lyrics.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(32.dp))
    }

    if (showRename) {
        var text by remember { mutableStateOf(current.title) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rename song") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    container.renameSong(current.id, text)
                    showRename = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancel") } },
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete this song?") },
            text = { Text("\"${current.title}\" will be removed from this phone. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    player.stop()
                    container.deleteSong(current)
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Keep") } },
        )
    }
}
