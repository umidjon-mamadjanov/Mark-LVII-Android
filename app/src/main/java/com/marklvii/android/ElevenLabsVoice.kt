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
    val cyrillic = value.count { it in '\\u0400'..'\\u04FF' }
    val latin = value.count { it in 'a'..'z' || it in '\\u00C0'..'\\u024F' }

    val russianWords = setOf("и", "в", "не", "на", "что", "это", "как", "для", "с", "по", "привет", "спасибо", "пожалуйста", "можно", "будет", "если", "тогда", "почему")
    val uzbekWords = setOf(
        "salom", "assalomu", "alaykum", "men", "sen", "siz", "biz", "ular",
        "uchun", "qanday", "nima", "nega", "qachon", "bugun", "ertaga",
        "rahmat", "iltimos", "mumkin", "kerak", "emas", "haqida", "bilan",
        "yoki", "lekin", "shuning", "demak", "mana", "endi", "yaxshi",
        "tushunarli", "bo'ladi", "bo‘ladi", "qiladi", "qilyapman", "bor",
        "yo'q", "yo‘q", "ham", "hamma", "mening", "sizning", "qayerda"
    )
    val russianCount = words.count { it in russianWords }
    val uzbekCount = words.count { it in uzbekWords }
    val hasUzbekLetters = value.any { it in listOf('ʻ', 'ʼ', '’', '‘', 'ғ', 'қ', 'ў', 'ҳ') }

    // Russian script wins only when it is the dominant script, not for a single quoted word.
    if (cyrillic >= 3 && cyrillic.toFloat() / (cyrillic + latin).coerceAtLeast(1) >= 0.28f) return "ru"
    if (hasUzbekLetters || uzbekCount >= 2 || (uzbekCount == 1 && words.size <= 9)) return "uz"

    // A Latin-script response with no Uzbek markers is most likely English.
    // If the text contains substantial Cyrillic and Latin sections, do not force a language.
    if (cyrillic > 0 && latin > 0 && cyrillic.toFloat() / (cyrillic + latin) < 0.28f) return null
    return "en"
}
