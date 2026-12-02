package com.marklvii.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Direct ElevenLabs TTS client.
 * API keys are read from the encrypted Android Keystore-backed store and are never logged.
 */
internal object ElevenLabsVoice {
    const val DEFAULT_VOICE_ID = "JBFqnCBsd6RMkjVDRZzb"
    private const val MODEL_ID = "eleven_v3"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    data class Voice(val id: String, val name: String, val labels: Map<String, String>)

    suspend fun listVoices(apiKey: String): List<Voice> = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "ElevenLabs API key is missing." }
        val request = Request.Builder()
            .url("https://api.elevenlabs.io/v1/voices")
            .header("xi-api-key", apiKey)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = try {
                    val root = JSONObject(body)
                    val nested = root.optJSONObject("detail")
                    val status = nested?.optString("status").orEmpty()
                    val message = nested?.optString("message").orEmpty()
                    status to message
                } catch (_: Exception) { "" to "" }
                val reason = when (response.code) {
                    401 -> if (detail.first.contains("permission", ignoreCase = true) ||
                        detail.second.contains("permission", ignoreCase = true) ||
                        detail.second.contains("scope", ignoreCase = true)) {
                        "ElevenLabs key lacks permission to list voices. Enable Voices: Read for this API key."
                    } else {
                        "ElevenLabs rejected the key while loading voices (HTTP 401). If TTS already works, edit the key permissions and enable Voices: Read; otherwise verify or replace the key."
                    }
                    403 -> "ElevenLabs denied access to the voice library (HTTP 403). Check API key scopes and account access."
                    429 -> "ElevenLabs rate limit reached (HTTP 429). Try again later."
                    else -> "Could not load voices (HTTP ${response.code})."
                }
                val detailMessage = detail.second.takeIf { it.isNotBlank() }
                throw IOException(if (detailMessage == null) reason else "$reason $detailMessage")
            }
            val root = JSONObject(body)
            val array = root.optJSONArray("voices") ?: return@use emptyList()
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("voice_id").takeIf { it.isNotBlank() } ?: continue
                    val labelsJson = item.optJSONObject("labels")
                    val labels = mutableMapOf<String, String>()
                    if (labelsJson != null) {
                        val keys = labelsJson.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            labels[key] = labelsJson.optString(key)
                        }
                    }
                    add(Voice(id, item.optString("name", "Voice"), labels))
                }
            }.sortedBy { it.name.lowercase() }
        }
    }

    suspend fun synthesize(apiKey: String, text: String, voiceId: String, languageCode: String? = detectLanguageCode(text)): ByteArray =
        withContext(Dispatchers.IO) {
            require(apiKey.isNotBlank()) { "ElevenLabs API key is missing." }
            require(text.isNotBlank()) { "Speech text is empty." }
            require(text.length <= 5000) { "Speech text is too long for one request." }

            val payload = JSONObject()
                .put("text", text)
                .put("model_id", MODEL_ID)
                .put("voice_settings", JSONObject()
                    .put("stability", 0.5)
                    .put("similarity_boost", 0.75)
                    .put("style", 0.0)
                    .put("use_speaker_boost", true))
            // Only force normalization for a confidently detected single language.
            // Mixed Uzbek/English/Russian text is left to the multilingual model.
            languageCode?.let { payload.put("language_code", it) }

            val request = Request.Builder()
                .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId?output_format=mp3_44100_128")
                .header("xi-api-key", apiKey)
                .header("Accept", "audio/mpeg")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val details = response.body?.string().orEmpty()
                    val message = try {
                        val root = JSONObject(details)
                        root.optJSONObject("detail")?.optString("message")
                            ?: root.optString("message").takeIf { it.isNotBlank() }
                    } catch (_: Exception) { null }
                    val reason = when (response.code) {
                        401 -> "ElevenLabs rejected the API key (HTTP 401). Check the key."
                        403 -> "ElevenLabs denied this voice or feature (HTTP 403). Check key permissions and plan access."
                        429 -> "ElevenLabs usage limit reached (HTTP 429). Check your quota."
                        422 -> "ElevenLabs could not process this text or voice configuration (HTTP 422)."
                        else -> "ElevenLabs TTS request failed (HTTP ${response.code})."
                    }
                    throw IOException(if (message.isNullOrBlank()) reason else "$reason $message")
                }
                response.body?.bytes()?.takeIf { it.isNotEmpty() }
                    ?: throw IOException("ElevenLabs returned an empty audio response.")
            }
        }
}


/**
 * Lightweight language routing for TTS. Uzbek and English are both Latin-script,
 * so Uzbek-specific characters and common function words are used as additional signals.
 * Eleven v3 supports Uzbek, Russian and English.
 */
internal fun detectLanguageCode(text: String): String? {
    val value = text.lowercase()
    val words = value.split(Regex("[^\\p{L}ʻʼ’‘]+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return null

    val cyrillic = value.count { it.code in 0x0400..0x04FF }
    val latin = value.count { it in 'a'..'z' || it.code in 0x00C0..0x024F }
    val scriptTotal = (cyrillic + latin).coerceAtLeast(1)

    val russianWords = setOf(
        "и", "в", "не", "на", "что", "это", "как", "для", "с", "по",
        "привет", "спасибо", "пожалуйста", "можно", "будет", "если",
        "тогда", "почему", "когда", "сейчас", "хорошо", "нужно", "я", "ты", "вы"
    )
    val uzbekWords = setOf(
        "salom", "assalomu", "alaykum", "men", "sen", "siz", "biz", "ular",
        "uchun", "qanday", "nima", "nega", "qachon", "bugun", "ertaga",
        "rahmat", "iltimos", "mumkin", "kerak", "emas", "haqida", "bilan",
        "yoki", "lekin", "shuning", "demak", "mana", "endi", "yaxshi",
        "tushunarli", "bo'ladi", "bo‘ladi", "qiladi", "qilyapman", "bor",
        "yo'q", "yo‘q", "ham", "hamma", "mening", "sizning", "qayerda",
        "qayerga", "qilamiz", "qiling", "bo'lgan", "bo‘lsa", "uchrashamiz"
    )
    val englishWords = setOf(
        "the", "is", "are", "was", "were", "you", "your", "what", "how",
        "why", "when", "where", "can", "could", "would", "should", "please",
        "hello", "thanks", "thank", "this", "that", "with", "from", "have",
        "has", "will", "not", "and", "but", "for", "about", "good", "yes"
    )

    val russianScore = words.count { it in russianWords } * 2 + cyrillic / 5
    val uzbekScore = words.count { it in uzbekWords } * 2 +
        if (value.any { it in listOf('ʻ', 'ʼ', '’', '‘', 'ғ', 'қ', 'ў', 'ҳ') }) 4 else 0
    val englishScore = words.count { it in englishWords } * 2

    // Cyrillic-dominant answers are Russian; short Russian words inside Latin text do not override it.
    val cyrillicRatio = cyrillic.toFloat() / scriptTotal
    if (cyrillic >= 4 && cyrillicRatio >= 0.35f) return "ru"

    // Do not force normalization for genuinely mixed-language sentences.
    val scores = listOf("uz" to uzbekScore, "en" to englishScore, "ru" to russianScore)
        .sortedByDescending { it.second }
    val best = scores[0]
    val second = scores.getOrNull(1)?.second ?: 0
    if (best.second < 2 || best.second - second < 2) return null
    if (best.first == "ru" && cyrillicRatio < 0.25f) return null
    return best.first
}
