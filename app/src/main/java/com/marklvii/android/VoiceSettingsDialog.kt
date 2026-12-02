package com.marklvii.android

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.weight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun VoiceSettingsDialog(
    elevenLabsApiKey: String,
    onDismiss: () -> Unit,
    onManageApiKeys: () -> Unit,
    onPreview: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("mark_lvii", android.content.Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var voices by remember { mutableStateOf<List<ElevenLabsVoice.Voice>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedUz by remember { mutableStateOf(prefs.getString("elevenlabs_voice_uz", ElevenLabsVoice.DEFAULT_VOICE_ID) ?: ElevenLabsVoice.DEFAULT_VOICE_ID) }
    var selectedEn by remember { mutableStateOf(prefs.getString("elevenlabs_voice_en", ElevenLabsVoice.DEFAULT_VOICE_ID) ?: ElevenLabsVoice.DEFAULT_VOICE_ID) }
    var selectedRu by remember { mutableStateOf(prefs.getString("elevenlabs_voice_ru", ElevenLabsVoice.DEFAULT_VOICE_ID) ?: ElevenLabsVoice.DEFAULT_VOICE_ID) }

    LaunchedEffect(elevenLabsApiKey) {
        if (elevenLabsApiKey.isBlank()) {
            error = "Add your ElevenLabs API key in API settings first."
        } else {
            loading = true
            error = null
            try {
                voices = ElevenLabsVoice.listVoices(elevenLabsApiKey)
                if (voices.isEmpty()) error = "No voices were returned by ElevenLabs."
            } catch (e: Exception) {
                error = e.message ?: "Could not load ElevenLabs voices."
            } finally {
                loading = false
            }
        }
    }

    fun saveVoice(language: String, id: String) {
        when (language) {
            "uz" -> selectedUz = id
            "en" -> selectedEn = id
            "ru" -> selectedRu = id
        }
        prefs.edit().putString("elevenlabs_voice_$language", id).apply()
    }

    @Composable
    fun voiceRow(language: String, title: String, selected: String, sample: String) {
        var expanded by remember { mutableStateOf(false) }
        val currentName = voices.firstOrNull { it.id == selected }?.name
            ?: if (selected == ElevenLabsVoice.DEFAULT_VOICE_ID) "Default ElevenLabs voice" else "Saved voice"
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF071E2B))
                .border(1.dp, Color(0xFF16465D), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = Color(0xFF72F3FF), fontSize = 13.sp)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(currentName, color = Color.White, fontSize = 13.sp)
                Text(voices.firstOrNull { it.id == selected }?.labels?.let { labels ->
                    listOfNotNull(labels["accent"], labels["gender"], labels["age"]).joinToString(" • ").ifBlank { null }
                } ?: "Select a voice from your ElevenLabs library", color = Color(0xFF7897A5), fontSize = 10.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { expanded = true }) { Text("CHOOSE VOICE", color = Color(0xFF72F3FF), fontSize = 12.sp) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        saveVoice(language, selected)
                        onPreview(sample)
                    }) { Text("TEST", color = Color(0xFF38E6A5), fontSize = 12.sp) }
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                    voices.forEach { voice ->
                        DropdownMenuItem(
                            text = { Text(voice.name) },
                            onClick = { saveVoice(language, voice.id); expanded = false }
                        )
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("VOICE SETTINGS", color = Color(0xFF72F3FF)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Choose a separate ElevenLabs voice for each response language. Your choices are stored on this device.", color = Color(0xFF7897A5), fontSize = 12.sp)
                if (loading) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Color(0xFF00DDF5), modifier = Modifier.height(22.dp))
                    Text("Loading your ElevenLabs voices…", color = Color.White, fontSize = 12.sp)
                }
                error?.let { Text(it, color = Color(0xFFFF9A80), fontSize = 11.sp) }
                voiceRow("uz", "O‘ZBEKCHA", selectedUz, "Assalomu alaykum. Men JARVIS, sizning shaxsiy yordamchingizman.")
                voiceRow("en", "ENGLISH", selectedEn, "Hello. I am JARVIS, your personal AI assistant.")
                voiceRow("ru", "РУССКИЙ", selectedRu, "Здравствуйте. Я JARVIS, ваш персональный помощник.")
                TextButton(onClick = {
                    scope.launch {
                        loading = true
                        error = null
                        try { voices = ElevenLabsVoice.listVoices(elevenLabsApiKey) }
                        catch (e: Exception) { error = e.message ?: "Voice refresh failed." }
                        finally { loading = false }
                    }
                }, enabled = !loading && elevenLabsApiKey.isNotBlank()) { Text("REFRESH VOICE LIBRARY") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("DONE") } },
        dismissButton = { TextButton(onClick = { onDismiss(); onManageApiKeys() }) { Text("API KEYS") } },
        containerColor = Color(0xFF041722)
    )
}
