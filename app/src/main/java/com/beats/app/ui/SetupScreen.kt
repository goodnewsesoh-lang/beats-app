package com.beats.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.beats.app.AppContainer

@Composable
fun SetupScreen(container: AppContainer, onDone: () -> Unit) {
    val context = LocalContext.current
    var key by rememberSaveable { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BeatsMark(Modifier.size(72.dp))
        Spacer(Modifier.height(8.dp))
        Text("Welcome to Beats", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Beats makes songs from a few words. The music is made by ACE Music, so Beats needs your free ACE Music key before it can start.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text("Get your key", style = MaterialTheme.typography.titleMedium)
        Text(
            "Open ACE Music, sign in, and copy your key from the API key page. Then come back and paste it below.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = { openUrl(context, "https://acemusic.ai/api-key") },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Open ACE Music key page")
        }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim() },
            label = { Text("Paste your key here") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                container.settings.setApiKey(key)
                onDone()
            },
            enabled = key.length >= 8,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text("Save key and start")
        }
        Text(
            "Your key stays on this phone, stored in encrypted form. Your song descriptions and lyrics are sent to ACE Music so it can make the music.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
