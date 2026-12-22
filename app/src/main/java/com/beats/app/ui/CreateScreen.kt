@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.beats.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.beats.app.AppContainer
import com.beats.app.GenState
import com.beats.app.net.SongRequest
import com.beats.app.net.Vocals
import com.beats.app.ui.theme.Amber
import com.beats.app.ui.theme.Coral
import kotlinx.coroutines.delay

val GENRES = listOf(
    "Afrobeats", "Amapiano", "Gospel", "Hip-hop", "R&B", "Trap", "Drill",
    "Afro-fusion", "Highlife", "Dancehall", "Reggae", "Pop", "Soul", "Lo-fi",
)
val MOODS = listOf("Happy", "Romantic", "Energetic", "Chill", "Sad", "Worship", "Dark", "Party")
val INSTRUMENTS = listOf(
    "Piano", "Guitar", "Log drum", "Saxophone", "Strings", "Synth",
    "808 bass", "Talking drum", "Choir", "Trumpet",
)
val DURATIONS = listOf(30 to "30 sec", 60 to "1 min", 120 to "2 min", 180 to "3 min")
val LANGUAGES = listOf(
    "en" to "English", "fr" to "French", "es" to "Spanish", "pt" to "Portuguese",
    "de" to "German", "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese",
)

@Composable
fun CreateScreen(
    container: AppContainer,
    onOpenSong: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val apiKey by container.settings.apiKey.collectAsState()
    val genState by container.generation.state.collectAsState()

    var description by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("Afrobeats") }
    var vocalsName by rememberSaveable { mutableStateOf(Vocals.FEMALE.name) }
    var mood by rememberSaveable { mutableStateOf("Happy") }
    var instrumentsCsv by rememberSaveable { mutableStateOf("") }
    var autoTempo by rememberSaveable { mutableStateOf(true) }
    var bpm by rememberSaveable { mutableStateOf(100f) }
    var duration by rememberSaveable { mutableStateOf(60) }
    var language by rememberSaveable { mutableStateOf("en") }
    var lyrics by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var languageMenu by remember { mutableStateOf(false) }

    val vocals = Vocals.valueOf(vocalsName)
    val running = genState is GenState.Running
    val instruments = instrumentsCsv.split(',').filter { it.isNotBlank() }.toSet()
    val scroll = rememberScrollState()

    // Ask once for permission to show the "creating your song" notification (Android 13 and newer).
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Bring the progress or result card into view when it appears.
    LaunchedEffect(genState) { scroll.animateScrollTo(0) }

    fun buildRequest() = SongRequest(
        title = title,
        genre = genre,
        description = description,
        vocals = vocals,
        mood = mood,
        instruments = INSTRUMENTS.filter { it in instruments },
        bpm = if (autoTempo) null else bpm.toInt(),
        durationSec = duration,
        lyrics = if (vocals == Vocals.INSTRUMENTAL) "" else lyrics,
        language = language,
    )

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("Create a song", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Describe it, pick a style, and Beats makes the music.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        if (apiKey.isBlank()) {
            NoticeCard(
                "Add your ACE Music key to start creating.",
                "Open Settings",
                onOpenSettings,
            )
            Spacer(Modifier.height(12.dp))
        }

        when (val state = genState) {
            is GenState.Running -> {
                GeneratingCard(state.title, state.startedAt, onCancel = { container.generation.cancel() })
                Spacer(Modifier.height(12.dp))
            }
            is GenState.Done -> {
                DoneCard(
                    title = state.title,
                    onPlay = {
                        container.generation.dismiss()
                        onOpenSong(state.songId)
                    },
                    onDismiss = { container.generation.dismiss() },
                )
                Spacer(Modifier.height(12.dp))
            }
            is GenState.Failed -> {
                ErrorCard(
                    message = state.message,
                    onRetry = { container.generation.dismiss(); container.generation.start(state.request) },
                    onDismiss = { container.generation.dismiss() },
                )
                Spacer(Modifier.height(12.dp))
            }
            GenState.Idle -> Unit
        }

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Describe your song") },
            placeholder = { Text("A joyful song about a new beginning, with a catchy chorus") },
            minLines = 3,
            maxLines = 6,
            enabled = !running,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle("Genre")
        ChipGroup(GENRES, setOf(genre)) { if (!running) genre = it }

        SectionTitle("Voice")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Vocals.entries.forEach { option ->
                FilterChip(
                    selected = vocals == option,
                    onClick = { if (!running) vocalsName = option.name },
                    label = { Text(option.label) },
                    leadingIcon = {
                        Icon(
                            when (option) {
                                Vocals.MALE -> Icons.Rounded.Person
                                Vocals.FEMALE -> Icons.Rounded.Mic
                                Vocals.INSTRUMENTAL -> Icons.Rounded.MusicNote
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }
        }

        SectionTitle("Mood")
        ChipGroup(MOODS, setOf(mood)) { if (!running) mood = it }

        SectionTitle("Instruments (optional)")
        ChipGroup(INSTRUMENTS, instruments) { picked ->
            if (!running) {
                val next = if (picked in instruments) instruments - picked else instruments + picked
                instrumentsCsv = next.joinToString(",")
            }
        }

        SectionTitle("Tempo")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = autoTempo, onCheckedChange = { if (!running) autoTempo = it })
            Spacer(Modifier.width(12.dp))
            Text(
                if (autoTempo) "Let the AI choose the tempo" else "${bpm.toInt()} beats per minute",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (!autoTempo) {
            Slider(
                value = bpm,
                onValueChange = { bpm = it },
                valueRange = 60f..180f,
                enabled = !running,
            )
        }

        SectionTitle("Length")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DURATIONS.forEach { (seconds, label) ->
                FilterChip(
                    selected = duration == seconds,
                    onClick = { if (!running) duration = seconds },
                    label = { Text(label) },
                )
            }
        }

        if (vocals != Vocals.INSTRUMENTAL) {
            SectionTitle("Singing language")
            Box {
                OutlinedButton(onClick = { languageMenu = true }, enabled = !running) {
                    Text(LANGUAGES.firstOrNull { it.first == language }?.second ?: "English")
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                    LANGUAGES.forEach { (code, name) ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                language = code
                                languageMenu = false
                            },
                        )
                    }
                }
            }

            SectionTitle("Lyrics (optional)")
            OutlinedTextField(
                value = lyrics,
                onValueChange = { lyrics = it },
                placeholder = { Text("[Verse 1]\nWrite your own words here") },
                supportingText = { Text("Leave this empty and the AI writes the lyrics for you.") },
                minLines = 4,
                maxLines = 12,
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        SectionTitle("Title (optional)")
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            singleLine = true,
            enabled = !running,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                if (apiKey.isBlank()) onOpenSettings() else container.generation.start(buildRequest())
            },
            enabled = !running,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (running) "Creating your song" else "Create song", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun NoticeCard(message: String, action: String, onAction: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onPrimaryContainer)
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun GeneratingCard(title: String, startedAt: Long, onCancel: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val elapsed = ((now - startedAt) / 1000).coerceAtLeast(0)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            EqualizerBars(Modifier.size(width = 96.dp, height = 56.dp))
            Spacer(Modifier.height(16.dp))
            Text("Making \"$title\"", style = MaterialTheme.typography.titleMedium)
            Text(
                "${elapsed / 60}:${"%02d".format(elapsed % 60)} so far. You can switch to another app while you wait.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

@Composable
private fun EqualizerBars(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val durations = listOf(620, 480, 760, 540, 690)
    val levels = durations.mapIndexed { index, ms ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Reverse),
            label = "bar$index",
        )
    }
    Canvas(modifier) {
        val count = levels.size
        val gap = size.width * 0.08f
        val bar = (size.width - gap * (count - 1)) / count
        val brush = Brush.verticalGradient(listOf(Amber, Coral))
        levels.forEachIndexed { index, level ->
            val barHeight = size.height * level.value
            drawRoundRect(
                brush = brush,
                topLeft = Offset(index * (bar + gap), (size.height - barHeight) / 2),
                size = Size(bar, barHeight),
                cornerRadius = CornerRadius(bar / 2),
            )
        }
    }
}

@Composable
private fun DoneCard(title: String, onPlay: () -> Unit, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "\"$title\" is ready",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPlay) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Play")
                }
                TextButton(onClick = onDismiss) { Text("Make another") }
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRetry) { Text("Try again") }
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
    }
}
