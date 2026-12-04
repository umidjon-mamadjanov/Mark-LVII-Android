package com.marklvii.android

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import java.io.File
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

private var BG = Color(0xFF020B12)
private var PANEL = Color(0xFF041722)
private var CYAN = Color(0xFF00DDF5)
private var CYAN2 = Color(0xFF72F3FF)
private var MUTED = Color(0xFF477080)
private var ORANGE = Color(0xFFFF793D)
private var GREEN = Color(0xFF38E6A5)

data class ChatLine(val who: String, val text: String)
data class InstalledApp(val label: String, val packageName: String)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var elevenLabsPlayer: MediaPlayer? = null
    private var detectedSpeechLocale: String? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = android.graphics.Color.rgb(2, 11, 18)
        window.navigationBarColor = android.graphics.Color.rgb(2, 11, 18)
        tts = TextToSpeech(this, this)
        setContent { MarkLVIIApp(
            onListen = { beginListening() },
            onStopVoice = { stopVoice() },
            onSpeak = { speak(it) },
            detectedLocale = { detectedSpeechLocale }
        ) }
    }

    private fun beginListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.RECORD_AUDIO); return
        }
        startListening()
    }

    private fun startListening() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else SpeechRecognizer.createSpeechRecognizer(this)

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                // Do not force Uzbek. Android 14+ is allowed to detect/switch language.
                if (Build.VERSION.SDK_INT >= 34) {
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                    putStringArrayListExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                        arrayListOf("uz-UZ", "en-US", "ru-RU")
                    )
                    putStringArrayListExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                        arrayListOf("uz-UZ", "en-US", "ru-RU")
                    )
                }
            }
            speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { }
                override fun onBeginningOfSpeech() { }
                override fun onRmsChanged(rmsdB: Float) { }
                override fun onBufferReceived(buffer: ByteArray?) { }
                override fun onEndOfSpeech() { }
                override fun onError(error: Int) { }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!text.isNullOrBlank()) {
                        val lang = if (Build.VERSION.SDK_INT >= 34) {
                            results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                        } else null
                        detectedSpeechLocale = lang
                        NativeEvents.onSpeechResult?.invoke(text, lang)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) { }
                override fun onEvent(eventType: Int, params: Bundle?) { }
                override fun onLanguageDetection(results: Bundle) {
                    if (Build.VERSION.SDK_INT >= 34) {
                        detectedSpeechLocale = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                    }
                }
            })
            speechRecognizer?.startListening(intent)
            NativeEvents.onVoiceState?.invoke("LISTENING")
        } catch (e: Exception) {
            NativeEvents.onVoiceState?.invoke("ERROR: ${e.message}")
        }
    }

    private fun stopVoice() {
        speechRecognizer?.cancel()
        tts?.stop()
        elevenLabsPlayer?.let { player -> runCatching { player.stop(); player.release() } }
        elevenLabsPlayer = null
        NativeEvents.onVoiceState?.invoke("STANDBY")
    }

    private fun speak(text: String) {
        val key = ApiKeyStore(this).readElevenLabs()
        if (key.isBlank()) {
            speakWithAndroid(text)
            return
        }
        lifecycleScope.launch {
            try {
                val audio = ElevenLabsVoice.synthesize(
                    apiKey = key,
                    text = text,
                    voiceId = run {
                    val prefs = getSharedPreferences("mark_lvii", Context.MODE_PRIVATE)
                    val preference = when (detectLanguageCode(text)) {
                        "uz" -> "elevenlabs_voice_uz"
                        "ru" -> "elevenlabs_voice_ru"
                        "en" -> "elevenlabs_voice_en"
                        else -> "elevenlabs_voice_default"
                    }
                    prefs.getString(preference, null)
                        ?: prefs.getString("elevenlabs_voice_default", null)
                        ?: ElevenLabsVoice.DEFAULT_VOICE_ID
                }
                )
                val audioFile = withContext(Dispatchers.IO) {
                    File(cacheDir, "marklvii_voice_${System.currentTimeMillis()}.mp3").apply { writeBytes(audio) }
                }
                elevenLabsPlayer?.let { player -> runCatching { player.stop(); player.release() } }
                elevenLabsPlayer = MediaPlayer().apply {
                    setDataSource(audioFile.absolutePath)
                    setOnPreparedListener { player -> player.start() }
                    setOnCompletionListener { player ->
                        player.release()
                        if (elevenLabsPlayer === player) elevenLabsPlayer = null
                        audioFile.delete()
                    }
                    setOnErrorListener { player, _, _ ->
                        player.release()
                        if (elevenLabsPlayer === player) elevenLabsPlayer = null
                        audioFile.delete()
                        speakWithAndroid(text)
                        true
                    }
                    prepareAsync()
                }
            } catch (_: Exception) {
                speakWithAndroid(text)
            }
        }
    }

    private fun speakWithAndroid(text: String) {
        val engine = tts ?: return
        if (!ttsReady) return
        val locale = detectedSpeechLocale?.let { Locale.forLanguageTag(it) } ?: guessLocale(text)
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.getDefault())
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "marklvii-reply")
    }

    private fun guessLocale(text: String): Locale {
        val lower = text.lowercase()
        return when {
            text.any { it in 'а'..'я' || it in 'А'..'Я' } -> Locale("ru")
            listOf(" o‘", " o'", " g‘", " g'", " uchun", " qanday", " salom", " bo‘ladi", " mumkin").any { lower.contains(it) } -> Locale("uz")
            else -> Locale.ENGLISH
        }
    }

    override fun onInit(status: Int) { ttsReady = status == TextToSpeech.SUCCESS }
    override fun onDestroy() {
        speechRecognizer?.destroy()
        elevenLabsPlayer?.let { player -> runCatching { player.stop(); player.release() } }
        elevenLabsPlayer = null
        tts?.stop(); tts?.shutdown()
        super.onDestroy()
    }
}

private object NativeEvents {
    var onSpeechResult: ((String, String?) -> Unit)? = null
    var onVoiceState: ((String) -> Unit)? = null
}

@Composable
private fun MarkLVIIApp(
    onListen: () -> Unit,
    onStopVoice: () -> Unit,
    onSpeak: (String) -> Unit,
    detectedLocale: () -> String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyStore = remember { ApiKeyStore(context) }
    var apiKey by remember { mutableStateOf(keyStore.read()) }
    var elevenLabsKey by remember { mutableStateOf(keyStore.readElevenLabs()) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var showVoiceSettings by remember { mutableStateOf(false) }
    var showApiGuide by remember { mutableStateOf(false) }
    var apiValidation by remember { mutableStateOf<String?>(null) }
    var validatingKeys by remember { mutableStateOf(false) }
    var showApps by remember { mutableStateOf(false) }
    var darkMode by remember { mutableStateOf(context.getSharedPreferences("mark_lvii", Context.MODE_PRIVATE).getBoolean("dark_mode", true)) }
    var updateInfo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var voiceState by remember { mutableStateOf("STANDBY") }
    var status by remember { mutableStateOf(readDeviceStatus(context)) }
    val messages = remember { mutableStateListOf(
        ChatLine("SYSTEM", "MARK LVII native interface initialized."),
        ChatLine("SYSTEM", "Android services ready. Awaiting command.")
    ) }
    val chatScrollState = rememberScrollState()
    val apps = remember { mutableStateListOf<InstalledApp>() }
    fun applyTheme(dark: Boolean, persist: Boolean = true) {
        darkMode = dark
        if (persist) context.getSharedPreferences("mark_lvii", Context.MODE_PRIVATE).edit().putBoolean("dark_mode", dark).apply()
        BG = if (dark) Color(0xFF020B12) else Color(0xFFF2F7FA)
        PANEL = if (dark) Color(0xFF041722) else Color(0xFFFFFFFF)
        CYAN = if (dark) Color(0xFF00DDF5) else Color(0xFF007D9B)
        CYAN2 = if (dark) Color(0xFF72F3FF) else Color(0xFF075B70)
        MUTED = if (dark) Color(0xFF477080) else Color(0xFF607985)
        ORANGE = Color(0xFFFF793D)
        GREEN = if (dark) Color(0xFF38E6A5) else Color(0xFF087A55)
    }
    SideEffect { applyTheme(darkMode, false) }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("mark_lvii", Context.MODE_PRIVATE)
        if (apiKey.isBlank() || elevenLabsKey.isBlank()) showKeyDialog = true
    }

    val currentApiKey by rememberUpdatedState(apiKey)

    DisposableEffect(Unit) {
        NativeEvents.onSpeechResult = { spoken, locale ->
            scope.launch {
                input = spoken
                messages.add(ChatLine("USER", spoken))
                voiceState = "PROCESSING"
                val nativeResult = runNativeCommand(context, spoken)
                if (nativeResult != null) {
                    messages.add(ChatLine("JARVIS", nativeResult)); voiceState = "STANDBY"; onSpeak(nativeResult)
                } else {
                    sendToGemini(currentApiKey, spoken, locale, messages, { busy = it }, { answer ->
                        messages.add(ChatLine("JARVIS", answer)); voiceState = "SPEAKING"; onSpeak(answer)
                    }, { error ->
                        messages.add(ChatLine("SYSTEM", error)); voiceState = "ERROR"
                    })
                }
            }
        }
        NativeEvents.onVoiceState = { voiceState = it }
        onDispose { NativeEvents.onSpeechResult = null; NativeEvents.onVoiceState = null }
    }

    LaunchedEffect(Unit) {
        while (true) { status = readDeviceStatus(context); delay(2500) }
    }
    LaunchedEffect(messages.size) {
        chatScrollState.animateScrollTo(chatScrollState.maxValue)
    }

    Column(
        Modifier.fillMaxSize().background(BG).statusBarsPadding().navigationBarsPadding()
    ) {
        Header(onSettings = { showVoiceSettings = true }, onTheme = { applyTheme(!darkMode) }, onUpdate = {
            scope.launch {
                try {
                    val pair = withContext(Dispatchers.IO) {
                        val req = Request.Builder().url("https://api.github.com/repos/umidjon-mamadjanov/Mark-LVII-Android/releases/latest").header("Accept", "application/vnd.github+json").build()
                        OkHttpClient().newCall(req).execute().use { response ->
                            if (!response.isSuccessful) throw IllegalStateException("GitHub HTTP ${response.code}")
                            val json = JSONObject(response.body?.string().orEmpty())
                            Pair(json.optString("tag_name", ""), json.optString("html_url", "https://github.com/umidjon-mamadjanov/Mark-LVII-Android/releases"))
                        }
                    }
                    updateInfo = pair
                    showUpdateDialog = pair.first.removePrefix("v") != "1.1.0" && pair.first.isNotBlank()
                    if (!showUpdateDialog) messages.add(ChatLine("SYSTEM", "No newer release found or release tag is not configured."))
                } catch (e: Exception) { messages.add(ChatLine("SYSTEM", "Update check failed: ${e.message}")) }
            }
        }, onApps = {
            apps.clear(); apps.addAll(getLaunchableApps(context)); showApps = true
        }, voiceState = voiceState, darkMode = darkMode)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("CPU", status.cpu?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—", Modifier.weight(1f))
                MetricCard("MEMORY", status.memory?.let { "${it.toInt()}%" } ?: "N/A", Modifier.weight(1f))
                MetricCard("BATTERY", status.battery?.let { "$it%" } ?: "N/A", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(330.dp).clip(RoundedCornerShape(8.dp))
                .background(Brush.radialGradient(listOf(Color(0xFF082638), BG), radius = 700f))
                .border(1.dp, Color(0xFF123B4B), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ARC REACTOR", color = MUTED, fontSize = 10.sp, letterSpacing = 3.sp, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(2.dp))
                    ArcReactor(Modifier.fillMaxWidth().height(290.dp), voiceState == "SPEAKING" || voiceState == "LISTENING")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("COMMUNICATIONS", color = CYAN2, fontSize = 10.sp, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                Text(voiceState, color = GREEN, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(5.dp))
            Card(colors = CardDefaults.cardColors(containerColor = PANEL), shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF153B4C))) {
                Column(Modifier.fillMaxWidth().heightIn(min = 84.dp, max = 230.dp).verticalScroll(chatScrollState).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    messages.takeLast(24).forEach { line ->
                        val isError = line.who == "SYSTEM" && (line.text.contains("failed", true) || line.text.contains("unavailable", true) || line.text.contains("HTTP", true))
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isError) Icon(Icons.Outlined.ErrorOutline, contentDescription = "Error", tint = ORANGE, modifier = Modifier.size(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(line.who, color = when (line.who) { "JARVIS" -> GREEN; "USER" -> CYAN2; else -> if (isError) ORANGE else MUTED },
                                    fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold)
                                Text(line.text, color = if (isError) Color(0xFFFFB18E) else if (line.who == "USER") CYAN2 else Color(0xFFB6D0D9),
                                    fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("COMMAND", color = CYAN2, fontSize = 10.sp, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                Text("ANDROID NATIVE", color = MUTED, fontSize = 8.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(PANEL).border(1.dp, Color(0xFF164052), RoundedCornerShape(7.dp)).padding(9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                    textStyle = TextStyle(color = if (darkMode) Color.White else Color(0xFF10232B), fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(CYAN), singleLine = true, decorationBox = { inner ->
                        if (input.isEmpty()) Text("Enter a command...", color = MUTED, fontSize = 12.sp)
                        inner()
                    })
                Text("SEND  ›", color = CYAN, fontSize = 11.sp, modifier = Modifier.clickable {
                    val msg = input.trim()
                    if (msg.isNotEmpty() && !busy) {
                        input = ""; messages.add(ChatLine("USER", msg))
                        scope.launch {
                            val nativeResult = runNativeCommand(context, msg)
                            if (nativeResult != null) {
                                messages.add(ChatLine("JARVIS", nativeResult)); onSpeak(nativeResult)
                            } else {
                                sendToGemini(apiKey, msg, null, messages, { busy = it }, { answer ->
                                    messages.add(ChatLine("JARVIS", answer)); onSpeak(answer)
                                }, { err -> messages.add(ChatLine("SYSTEM", err)) })
                            }
                        }
                    }
                })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                HudButton(if (voiceState == "LISTENING") "LISTENING…" else "MIC / VOICE", Modifier.weight(1f), active = voiceState == "LISTENING", onClick = onListen)
                HudButton("INTERRUPT", Modifier.weight(1f), danger = true, onClick = onStopVoice)
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showVoiceSettings) {
        VoiceSettingsDialog(
            elevenLabsApiKey = elevenLabsKey,
            onDismiss = { showVoiceSettings = false },
            onManageApiKeys = { showKeyDialog = true },
            onPreview = { sample -> onSpeak(sample) }
        )
    }

    if (showKeyDialog) {
        var geminiDraft by remember { mutableStateOf(apiKey) }
        var elevenDraft by remember { mutableStateOf(elevenLabsKey) }
        var showGemini by remember { mutableStateOf(false) }
        var showEleven by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                if (apiKey.isNotBlank() && elevenLabsKey.isNotBlank()) showKeyDialog = false
            },
            title = { Text("AI & VOICE API KEYS", color = CYAN2) },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    Text("Both API keys are required. MARK LVII verifies each key before saving. Keys are encrypted on this device with Android Keystore.", color = MUTED, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("GOOGLE AI STUDIO / GEMINI", color = CYAN2, fontSize = 10.sp, letterSpacing = 1.sp)
                    OutlinedTextField(value = geminiDraft, onValueChange = { geminiDraft = it; apiValidation = null }, label = { Text("Gemini API Key") }, singleLine = true, visualTransformation = if (showGemini) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation())
                    TextButton(onClick = { showApiGuide = true }) { Text("How to get a Gemini key") }
                    Spacer(Modifier.height(8.dp))
                    Text("ELEVENLABS / TTS + STT", color = CYAN2, fontSize = 10.sp, letterSpacing = 1.sp)
                    OutlinedTextField(value = elevenDraft, onValueChange = { elevenDraft = it; apiValidation = null }, label = { Text("ElevenLabs API Key") }, singleLine = true, visualTransformation = if (showEleven) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation())
                    apiValidation?.let { error ->
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = Color(0xFFFF8A70), fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    TextButton(onClick = { showApiGuide = true }) { Text("How to get an ElevenLabs key") }
                    Text("Both keys are required. You can replace them later in Settings. API usage is subject to provider limits and may incur charges.", color = MUTED, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !validatingKeys && geminiDraft.isNotBlank() && elevenDraft.isNotBlank(), onClick = {
                    scope.launch {
                        validatingKeys = true
                        apiValidation = null
                        try {
                            val result = validateProviderKeys(geminiDraft.trim(), elevenDraft.trim())
                            if (result != null) {
                                apiValidation = result
                            } else {
                                val verifiedGemini = geminiDraft.trim()
                                val verifiedEleven = elevenDraft.trim()
                                keyStore.save(verifiedGemini)
                                keyStore.saveElevenLabs(verifiedEleven)
                                apiKey = verifiedGemini
                                elevenLabsKey = verifiedEleven
                                context.getSharedPreferences("mark_lvii", Context.MODE_PRIVATE).edit().putBoolean("api_setup_completed", true).apply()
                                showKeyDialog = false
                            }
                        } catch (e: Exception) {
                            apiValidation = "Could not save API keys securely: ${e.localizedMessage ?: "storage error"}"
                        } finally {
                            validatingKeys = false
                        }
                    }
                }) { Text(if (validatingKeys) "VERIFYING…" else "VERIFY & SAVE") }
            },
            dismissButton = { TextButton(onClick = { showApiGuide = true }) { Text("API GUIDE") } },
            containerColor = PANEL
        )
    }

    if (showApiGuide) {
        AlertDialog(
            onDismissRequest = { showApiGuide = false },
            title = { Text("API SETUP GUIDE", color = CYAN2) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    Text("GOOGLE AI STUDIO", color = CYAN2, fontWeight = FontWeight.Bold)
                    Text("1. Open aistudio.google.com.\n2. Sign in to your Google account.\n3. Open the API keys section.\n4. Create an API key and copy it.\n5. Return to MARK LVII and paste it into the Gemini field.", color = Color.White, fontSize = 12.sp)
                    TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://aistudio.google.com/app/apikey"))) }) { Text("OPEN GOOGLE AI STUDIO") }
                    Spacer(Modifier.height(12.dp))
                    Text("ELEVENLABS", color = CYAN2, fontWeight = FontWeight.Bold)
                    Text("1. Open elevenlabs.io and sign in or create an account.\n2. Open your profile/settings and find API Keys.\n3. Create a key. If permissions can be limited, enable only the speech features MARK LVII needs.\n4. Copy the key and paste it into the ElevenLabs field.\n5. Check your plan, quota and usage limits before using TTS or STT.", color = Color.White, fontSize = 12.sp)
                    TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://elevenlabs.io/app/settings/api-keys"))) }) { Text("OPEN ELEVENLABS API KEYS") }
                    Spacer(Modifier.height(10.dp))
                    Text("SECURITY", color = ORANGE, fontWeight = FontWeight.Bold)
                    Text("Never send API keys to anyone or post them in screenshots, chats, GitHub, or support messages. MARK LVII stores them encrypted locally, but a key used by an app is not completely immune to extraction. Revoke a key in its provider dashboard if you think it was exposed.", color = MUTED, fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { showApiGuide = false }) { Text("CLOSE") } },
            containerColor = PANEL
        )
    }
    if (showUpdateDialog && updateInfo != null) {
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = { Text("MARK LVII update available", color = CYAN2) },
            text = { Text("New release ${updateInfo!!.first} is available on GitHub. Open the release page to review and install it.", color = MUTED) },
            confirmButton = { TextButton(onClick = {
                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(updateInfo!!.second))
                context.startActivity(intent)
                showUpdateDialog = false
            }) { Text("OPEN GITHUB RELEASE") } },
            dismissButton = { TextButton(onClick = { showUpdateDialog = false }) { Text("LATER") } },
            containerColor = PANEL
        )
    }

    if (showApps) {
        AlertDialog(
            onDismissRequest = { showApps = false },
            title = { Text("INSTALLED APPLICATIONS", color = CYAN2) },
            text = {
                if (apps.isEmpty()) Text("No launcher apps were returned by Android PackageManager.", color = MUTED)
                else LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(apps) { app ->
                        Row(Modifier.fillMaxWidth().clickable {
                            val ok = launchApp(context, app)
                            messages.add(ChatLine("ANDROID", if (ok) "Launched ${app.label}" else "Could not launch ${app.label}"))
                            showApps = false
                        }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(app.label, color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
                            Text("OPEN", color = CYAN, fontSize = 10.sp)
                        }
                        HorizontalDivider(color = Color(0xFF163644))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showApps = false }) { Text("CLOSE") } },
            containerColor = PANEL
        )
    }
}

@Composable
private fun Header(onSettings: () -> Unit, onTheme: () -> Unit, onUpdate: () -> Unit, onApps: () -> Unit, voiceState: String, darkMode: Boolean) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF03131E)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Bolt, contentDescription = "MARK LVII", tint = CYAN, modifier = Modifier.size(25.dp))
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            Text("J.A.R.V.I.S", color = Color(0xFFE7F8FC), fontSize = 15.sp,
                letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            Text("MARK LVII  •  PERSONAL AI", color = MUTED, fontSize = 7.sp,
                letterSpacing = .65.sp, maxLines = 1, softWrap = false)
        }
        val statusLabel = when {
            voiceState.startsWith("ERROR") -> "ISSUE"
            voiceState == "LISTENING" -> "LISTEN"
            voiceState == "PROCESSING" || voiceState == "SPEAKING" -> "ACTIVE"
            else -> "READY"
        }
        Text("● $statusLabel", color = if (voiceState.startsWith("ERROR")) ORANGE else GREEN,
            fontSize = 7.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
        @Composable
        fun HeaderAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, action: () -> Unit) {
            IconButton(onClick = action, modifier = Modifier.size(37.dp)) {
                Icon(icon, contentDescription = label, tint = CYAN2, modifier = Modifier.size(20.dp))
            }
        }
        HeaderAction(if (darkMode) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, "Toggle theme", onTheme)
        HeaderAction(Icons.Outlined.Refresh, "Check updates", onUpdate)
        HeaderAction(Icons.Outlined.Settings, "Settings", onSettings)
        HeaderAction(Icons.Outlined.Apps, "Applications", onApps)
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(6.dp)).background(PANEL).border(1.dp, Color(0xFF123746), RoundedCornerShape(6.dp)).padding(9.dp)) {
        Text(label, color = MUTED, fontSize = 8.sp, letterSpacing = 1.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = CYAN2, fontSize = 15.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun HudButton(label: String, modifier: Modifier = Modifier, active: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val color = if (danger) Color(0xFFFF6688) else CYAN
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(if (active) Color(0xFF073541) else PANEL)
        .border(1.dp, if (active) GREEN else color.copy(alpha = .55f), RoundedCornerShape(12.dp))
        .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(if (danger) Icons.Outlined.StopCircle else Icons.Outlined.Mic,
            contentDescription = label, tint = if (active) GREEN else color, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (active) GREEN else color, fontSize = 10.sp, letterSpacing = .8.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun ArcReactor(modifier: Modifier, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "reactorIcon")
    val glow by transition.animateFloat(
        .72f, 1f,
        infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "reactorGlow"
    )
    val rotation by transition.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(if (active) 2200 else 7200, easing = LinearEasing)),
        label = "reactorRotation"
    )
    val coreScale by transition.animateFloat(0.96f, 1.035f,
        infiniteRepeatable(tween(if (active) 650 else 1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "reactorCorePulse")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = minOf(size.width, size.height) * .47f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                Brush.radialGradient(
                    listOf(
                        Color(0xFF00CFFF).copy(alpha = .20f * glow),
                        Color(0xFF0879D5).copy(alpha = .12f * glow),
                        Color.Transparent
                    ),
                    center = center,
                    radius = radius
                ),
                radius,
                center
            )
            drawCircle(
                Color(0xFF28DFFF).copy(alpha = .16f * glow),
                radius * .88f,
                center,
                style = Stroke(radius * .018f)
            )
            val ringRadius = radius * .79f
            drawArc(
                color = CYAN2.copy(alpha = .82f * glow),
                startAngle = rotation,
                sweepAngle = 76f,
                useCenter = false,
                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                size = Size(ringRadius * 2f, ringRadius * 2f),
                style = Stroke(width = (size.minDimension * .012f).coerceAtLeast(2.dp.toPx()), cap = StrokeCap.Round)
            )
            drawArc(
                color = Color(0xFF168BFF).copy(alpha = .72f * glow),
                startAngle = -rotation * 1.35f,
                sweepAngle = 42f,
                useCenter = false,
                topLeft = Offset(center.x - ringRadius * .91f, center.y - ringRadius * .91f),
                size = Size(ringRadius * 1.82f, ringRadius * 1.82f),
                style = Stroke(width = (size.minDimension * .008f).coerceAtLeast(1.5.dp.toPx()), cap = StrokeCap.Round)
            )
        }
        // Reuse the exact launcher artwork so the in-app reactor and app icon cannot drift apart.
        Box(
            Modifier.fillMaxHeight().aspectRatio(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF050B18)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = "MARK LVII Arc Reactor",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = coreScale
                    scaleY = coreScale
                    alpha = 0.92f + (glow * 0.08f)
                }
            )
        }
    }
}

data class DeviceStatus(val cpu: Float?, val memory: Float?, val battery: Int?)

private object AppCpuSampler {
    private var previousTotal: Long? = null
    private var previousIdle: Long? = null

    @Synchronized
    fun samplePercent(): Float? {
        val fields = File("/proc/stat").bufferedReader().use { it.readLine() }
            .trim().split(Regex("\\s+"))
        if (fields.firstOrNull() != "cpu" || fields.size < 5) return null
        val values = fields.drop(1).mapNotNull { it.toLongOrNull() }
        if (values.size < 4) return null
        val total = values.sum()
        val idle = values[3] + (values.getOrNull(4) ?: 0L)
        val oldTotal = previousTotal
        val oldIdle = previousIdle
        previousTotal = total
        previousIdle = idle
        if (oldTotal == null || oldIdle == null) return null
        val totalDelta = total - oldTotal
        val idleDelta = idle - oldIdle
        if (totalDelta <= 0L) return null
        return (((totalDelta - idleDelta).toFloat() / totalDelta) * 100f).coerceIn(0f, 100f)
    }
}

private fun readDeviceStatus(context: Context): DeviceStatus {
    val memory = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo(); am.getMemoryInfo(info)
        if (info.totalMem > 0) ((info.totalMem - info.availMem).toFloat() / info.totalMem * 100f) else null
    } catch (_: Exception) { null }
    val battery = try {
        val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (level >= 0 && scale > 0) (level * 100 / scale) else null
    } catch (_: Exception) { null }
    val cpu = try { AppCpuSampler.samplePercent() } catch (_: Exception) { null }
    return DeviceStatus(cpu, memory, battery)
}

private fun getLaunchableApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .mapNotNull { info ->
            val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: packageName
            InstalledApp(label, packageName)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
}
private fun launchApp(context: Context, app: InstalledApp): Boolean {
    return try {
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: Exception) { false }
}

private fun runNativeCommand(context: Context, raw: String): String? {
    val text = raw.trim()
    val lower = text.lowercase()
    fun openSettings(action: String, fallback: String = Settings.ACTION_SETTINGS): String =
        try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opening the requested Android settings panel."
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(fallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Opening Android Settings."
            } catch (_: Exception) { "This settings panel is not available on this device." }
        }
    fun batteryReport(): String {
        val intent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val state = if (plugged != 0) "charging" else "not charging"
        return if (pct >= 0) "Battery is at $pct percent and is $state." else "Battery information is unavailable."
    }
    fun networkReport(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "The device is currently offline."
        val caps = cm.getNetworkCapabilities(network) ?: return "The device is currently offline."
        val kind = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "an active network"
        }
        return "Internet connection is active through $kind."
    }
    val now = Date()
    if (listOf("what time", "time is it", "current time", "soat", "vaqt nechi", "soat nechchi", "soat nechi").any { lower.contains(it) }) {
        return "The current time is " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(now) + "."
    }
    if (listOf("what date", "today's date", "date today", "bugun sana", "bugungi sana", "sana nima").any { lower.contains(it) }) {
        return "Today is " + SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(now) + "."
    }
    if (listOf("battery", "batareya", "zaryad", "charge level").any { lower.contains(it) }) return batteryReport()
    if (listOf("internet", "network", "wi-fi status", "wifi status", "internet ishlayaptimi", "internet bormi", "tarmoq holati").any { lower.contains(it) }) return networkReport()
    if (listOf("turn on wi-fi", "enable wi-fi", "wifi yoq", "wi-fi yoq", "wi-fi ni yoq", "wifi ni yoq", "internetni yoq").any { lower.contains(it) }) {
        return openSettings(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIFI_SETTINGS)
    }
    if (listOf("turn off wi-fi", "disable wi-fi", "wifi o'chir", "wifi ni o'chir", "wi-fi ni o'chir").any { lower.contains(it) }) {
        return openSettings(Settings.ACTION_WIFI_SETTINGS)
    }
    if (listOf("bluetooth", "bluetooth sozlama").any { lower.contains(it) }) return openSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
    fun open(uri: String): String? = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        "Opening requested service."
    } catch (_: Exception) { "Could not open that service on this device." }

    val appPrefixes = listOf("open ", "launch ", "start ", "och ", "ochib ber ", "ishga tushir ", "ishga tushur ")
    val appPrefix = appPrefixes.firstOrNull { lower.startsWith(it) }
    if (appPrefix != null) {
        val target = lower.removePrefix(appPrefix).trim()
        val app = getLaunchableApps(context).firstOrNull { it.label.lowercase() == target || it.label.lowercase().contains(target) || it.packageName.lowercase().contains(target) }
        if (app != null) return if (launchApp(context, app)) "Opening ${app.label}." else "Could not launch ${app.label}."
    }
    val searchPrefixes = listOf("search ", "google ", "qidir ", "google dan qidir ")
    val searchPrefix = searchPrefixes.firstOrNull { lower.startsWith(it) }
    if (searchPrefix != null) return open("https://www.google.com/search?q=" + android.net.Uri.encode(text.removePrefix(text.take(searchPrefix.length))))
    val youtubePrefixes = listOf("youtube ", "youtube dan qidir ", "find on youtube ", "youtube search ")
    val ytPrefix = youtubePrefixes.firstOrNull { lower.startsWith(it) }
    if (ytPrefix != null) return open("https://www.youtube.com/results?search_query=" + android.net.Uri.encode(text.drop(ytPrefix.length)))
    if (lower.startsWith("call ") || lower.startsWith("qo'ng'iroq ") || lower.startsWith("qongiroq ") || lower.startsWith("telefon qil ")) {
        val target = text.substringAfter(' ').trim()
        val number = target.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (number.length >= 5) {
            return try { context.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + android.net.Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Dialer opened. Review the number and confirm the call." } catch (_: Exception) { "Could not open the phone dialer." }
        }
        return "For now, use a phone number after 'call'. Contact-name lookup will be added with explicit Contacts permission."
    }
    if (lower in listOf("settings", "open settings", "sozlamalar", "sozlamalarni och")) {
        return try { context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Opening Android Settings." } catch (_: Exception) { "Could not open Settings." }
    }
    return null
}

private suspend fun sendToGemini(
    key: String, userText: String, detectedLocale: String?, messages: MutableList<ChatLine>,
    setBusy: (Boolean) -> Unit, onAnswer: (String) -> Unit, onError: (String) -> Unit
) {
    if (key.isBlank()) { onError("Gemini API key is missing. Open Settings and add your key."); return }
    setBusy(true)
    try {
        val localeHint = detectedLocale?.let { "The speech recognizer detected language: $it." } ?: "Infer the language from the user's message."
        val systemText = """
            You are J.A.R.V.I.S., the MARK LVII personal assistant.
            $localeHint
            Reply in the SAME language the user used. Do not translate an English message into Uzbek or Uzbek into English.
            Preserve the user's language and script. If the language is ambiguous, respond in the language of the latest message.
            Be concise, useful, and honest about actions. Do not claim to control another app's screen; the native app-control feature can launch apps only.
        """.trimIndent()
        val contents = JSONArray()
        messages.takeLast(16).filter { it.who == "USER" || it.who == "JARVIS" }.forEach { line ->
            contents.put(JSONObject()
                .put("role", if (line.who == "JARVIS") "model" else "user")
                .put("parts", JSONArray().put(JSONObject().put("text", line.text))))
        }
        if (contents.length() == 0) {
            contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userText))))
        }
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("maxOutputTokens", 1200))
        val response = withContext(Dispatchers.IO) {
            val client = OkHttpClient.Builder()
                .connectTimeout(25, TimeUnit.SECONDS)
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .callTimeout(120, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
            val modelFallbacks = listOf("gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-3.8-flash")
            var resultText: String? = null
            var lastError: String? = null
            for (model in modelFallbacks) {
                var shouldFallback = false
                for (attempt in 0..1) {
                    try {
                        val request = Request.Builder()
                            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key")
                            .post(body.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                        val outcome = client.newCall(request).execute().use { res ->
                            val responseBody = res.body?.string().orEmpty()
                            if (res.isSuccessful) {
                                val json = JSONObject(responseBody)
                                Result.success(json.getJSONArray("candidates").getJSONObject(0)
                                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text"))
                            } else {
                                val friendly = when (res.code) {
                                    429 -> "Gemini is busy (HTTP 429). Trying an alternate model."
                                    500, 502, 503, 504 -> "Gemini is temporarily unavailable (HTTP ${res.code}). Trying an alternate model."
                                    400 -> "Gemini rejected the request (HTTP 400). Check the request format."
                                    401, 403 -> "Gemini did not authorize this request. Check the API key and its permissions."
                                    else -> "Gemini request failed (HTTP ${res.code})."
                                }
                                Result.failure<String>(IllegalStateException(friendly))
                            }
                        }
                        if (outcome.isSuccess) {
                            resultText = outcome.getOrNull()
                            break
                        }
                        lastError = outcome.exceptionOrNull()?.message
                        shouldFallback = lastError?.contains("alternate model") == true
                        if (!shouldFallback || attempt == 1) break
                    } catch (e: java.io.IOException) {
                        lastError = if (e is java.net.SocketTimeoutException)
                            "Gemini connection timed out. Check your internet connection and try again."
                        else "Network connection failed: ${e.localizedMessage ?: "I/O error"}"
                        shouldFallback = true
                        if (attempt == 1) break
                    }
                    kotlinx.coroutines.delay(900L * (attempt + 1))
                }
                if (resultText != null) break
                if (!shouldFallback) break
                kotlinx.coroutines.delay(350L)
            }
            resultText ?: throw IllegalStateException(lastError ?: "Gemini returned an empty response.")
        }
        onAnswer(response.trim())
    } catch (e: Exception) {
        onError("AI request failed: ${e.message ?: "unknown error"}")
    } finally { setBusy(false) }
}

private suspend fun validateProviderKeys(geminiKey: String, elevenLabsKey: String): String? {
    if (geminiKey.isBlank() || elevenLabsKey.isBlank()) return "Both API keys are required."
    return withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS).build()
        try {
            val gemini = Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models").header("x-goog-api-key", geminiKey).get().build()
            client.newCall(gemini).execute().use { response ->
                if (!response.isSuccessful) return@withContext "Google AI Studio key verification failed (HTTP " + response.code + "). Check the key and its API access."
            }
            val eleven = Request.Builder().url("https://api.elevenlabs.io/v1/user").header("xi-api-key", elevenLabsKey).get().build()
            client.newCall(eleven).execute().use { response ->
                if (!response.isSuccessful) return@withContext "ElevenLabs key verification failed (HTTP " + response.code + "). Check the key and its permissions."
            }
            null
        } catch (_: java.net.UnknownHostException) { "No internet connection. Connect and verify both API keys." }
          catch (_: java.net.SocketTimeoutException) { "API verification timed out. Try again." }
          catch (e: Exception) { "Could not verify API keys: " + (e.localizedMessage ?: "network error") }
    }
}

private class ApiKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("mark_lvii_secure", Context.MODE_PRIVATE)
    private val alias = "mark_lvii_gemini_aes"
    private val elevenAlias = "mark_lvii_elevenlabs_aes"
    private fun key(): SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return generator.generateKey()
    }
    private fun keyFor(keyAlias: String): SecretKey {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return generator.generateKey()
    }
    private fun saveValue(value: String, prefix: String, keyAlias: String) {
        if (value.isBlank()) { prefs.edit().remove("${prefix}_cipher").remove("${prefix}_iv").apply(); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyFor(keyAlias))
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("${prefix}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("${prefix}_cipher", Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
    }
    private fun readValue(prefix: String, keyAlias: String): String = try {
        val iv = Base64.decode(prefs.getString("${prefix}_iv", null), Base64.NO_WRAP)
        val data = Base64.decode(prefs.getString("${prefix}_cipher", null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keyFor(keyAlias), GCMParameterSpec(128, iv))
        String(cipher.doFinal(data), Charsets.UTF_8)
    } catch (_: Exception) { "" }
    fun save(value: String) = saveValue(value, "gemini", alias)
    fun read(): String {
        val current = readValue("gemini", alias)
        if (current.isNotBlank()) return current
        // Migrate the original v1.2.0 preview storage format without losing an existing Gemini key.
        return try {
            val iv = Base64.decode(prefs.getString("iv", null), Base64.NO_WRAP)
            val data = Base64.decode(prefs.getString("cipher", null), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keyFor(alias), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8).also { save(it) }
        } catch (_: Exception) { "" }
    }
    fun saveElevenLabs(value: String) = saveValue(value, "elevenlabs", elevenAlias)
    fun readElevenLabs(): String = readValue("elevenlabs", elevenAlias)
}
