package com.example.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.core.NetworkMonitor
import com.example.i18n.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Locale

private const val TTS_TAG = "EnocVoiceSynthesizer"
const val MODEL_GEMINI_TTS_31 = "gemini-3.1-flash-tts-preview"

data class VoicePlaybackState(
    val activeMessageId: String? = null,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val engineLabel: String = "",
)

/**
 * Dual-tier Voice Synthesizer for Enoc:
 *  1) Online billing-free neural voice via Firebase AI Logic (gemini-3.1-flash-tts-preview, zero API key).
 *  2) Automatic 100% local offline fallback via Android native TextToSpeech.
 */
@OptIn(PublicPreviewAPI::class)
class EnocVoiceSynthesizer(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    private var playJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var androidTts: TextToSpeech? = null
    private var androidTtsReady: Boolean = false

    private val geminiTtsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_GEMINI_TTS_31,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice("Charon"),
                )
            },
        )
    }

    fun toggleSpeak(messageId: String, rawMarkdown: String, language: AppLanguage) {
        if (_state.value.activeMessageId == messageId && (_state.value.isLoading || _state.value.isPlaying)) {
            stop()
            return
        }
        stop()

        val script = sanitizeForSpeech(rawMarkdown).take(1_400)
        if (script.isBlank()) return

        playJob = scope.launch {
            _state.value = VoicePlaybackState(
                activeMessageId = messageId,
                isLoading = true,
                isPlaying = false,
                engineLabel = "Gemini 3.1 TTS",
            )

            val isOnline = NetworkMonitor.currentStatus(appContext).isOnline
            if (isOnline) {
                val playedCloud = tryPlayGeminiTts(messageId, script)
                if (playedCloud) return@launch
            }

            // Automatic seamless fallback to 100% local Android TextToSpeech
            playWithAndroidTts(messageId, script, language)
        }
    }

    private suspend fun tryPlayGeminiTts(messageId: String, script: String): Boolean {
        return try {
            val audioPart = withTimeout(22_000L) {
                val resp = geminiTtsModel.generateContent(script)
                resp.candidates.firstOrNull()?.content?.parts
                    ?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull { it.mimeType.startsWith("audio/") }
            }
            val rawBytes = audioPart?.inlineData ?: return false
            if (rawBytes.size < 100) return false

            val pcmData = if (rawBytes.size > 44 &&
                rawBytes[0] == 'R'.code.toByte() &&
                rawBytes[1] == 'I'.code.toByte() &&
                rawBytes[2] == 'F'.code.toByte() &&
                rawBytes[3] == 'F'.code.toByte()
            ) {
                rawBytes.copyOfRange(44, rawBytes.size)
            } else {
                rawBytes
            }

            _state.value = VoicePlaybackState(
                activeMessageId = messageId,
                isLoading = false,
                isPlaying = true,
                engineLabel = "Gemini 3.1 TTS",
            )
            playPcm24kMono(pcmData)
            _state.value = VoicePlaybackState()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TTS_TAG, "Gemini 3.1 TTS unavailable (${e.localizedMessage}); switching to local Android TTS")
            false
        }
    }

    private suspend fun playPcm24kMono(pcmBytes: ByteArray) = withContext(Dispatchers.IO) {
        val sampleRate = 24_000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf.coerceAtLeast(minOf(pcmBytes.size, 65_536)))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioTrack = track
        try {
            track.play()
            var offset = 0
            val chunkSize = 8_192
            while (offset < pcmBytes.size && audioTrack === track) {
                val len = minOf(chunkSize, pcmBytes.size - offset)
                val written = track.write(pcmBytes, offset, len)
                if (written <= 0) break
                offset += written
            }
            track.stop()
        } catch (e: Exception) {
            Log.w(TTS_TAG, "AudioTrack playback interrupted: ${e.localizedMessage}")
        } finally {
            runCatching { track.release() }
            if (audioTrack === track) audioTrack = null
        }
    }

    private fun playWithAndroidTts(messageId: String, script: String, language: AppLanguage) {
        val locale = when (language) {
            AppLanguage.ES -> Locale("es", "ES")
            AppLanguage.EN -> Locale.US
            AppLanguage.PT -> Locale("pt", "BR")
            AppLanguage.FR -> Locale.FRANCE
        }

        val startSpeaking: (TextToSpeech) -> Unit = { tts ->
            tts.language = locale
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _state.value = VoicePlaybackState(
                        activeMessageId = messageId,
                        isLoading = false,
                        isPlaying = true,
                        engineLabel = "TTS Local",
                    )
                }

                override fun onDone(utteranceId: String?) {
                    if (_state.value.activeMessageId == messageId) {
                        _state.value = VoicePlaybackState()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    if (_state.value.activeMessageId == messageId) {
                        _state.value = VoicePlaybackState()
                    }
                }
            })
            _state.value = VoicePlaybackState(
                activeMessageId = messageId,
                isLoading = false,
                isPlaying = true,
                engineLabel = "TTS Local",
            )
            tts.speak(script, TextToSpeech.QUEUE_FLUSH, null, messageId)
        }

        val existing = androidTts
        if (existing != null && androidTtsReady) {
            startSpeaking(existing)
            return
        }

        androidTts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                androidTtsReady = true
                androidTts?.let { startSpeaking(it) }
            } else {
                androidTtsReady = false
                if (_state.value.activeMessageId == messageId) {
                    _state.value = VoicePlaybackState()
                }
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
        runCatching { androidTts?.stop() }
        _state.value = VoicePlaybackState()
    }

    fun release() {
        stop()
        runCatching { androidTts?.shutdown() }
        androidTts = null
        androidTtsReady = false
        scope.cancel()
    }

    private fun sanitizeForSpeech(raw: String): String {
        return raw
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("https?://\\S+"), " ")
            .replace(Regex("[#*_`~>|]"), " ")
            .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
