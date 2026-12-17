package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.local.AssistantLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class VoiceStatus {
    IDLE,
    WAKE_STANDBY,
    LISTENING,
    SPEAKING
}

class VoiceController(
    context: Context,
    private val onWakeCommandCaptured: (String) -> Unit,
    private val onVoiceError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentLanguage = AssistantLanguage.HINGLISH
    private var wakeStandbyActive = false
    private var isSingleShotCapture = false

    private val _voiceStatus = MutableStateFlow(VoiceStatus.IDLE)
    val voiceStatus: StateFlow<VoiceStatus> = _voiceStatus.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    val isSpeechRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyTtsLanguage(currentLanguage)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _voiceStatus.value = VoiceStatus.SPEAKING
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (wakeStandbyActive) {
                                startRecognizerInternal(singleShot = false)
                            } else {
                                _voiceStatus.value = VoiceStatus.IDLE
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            _voiceStatus.value = if (wakeStandbyActive) VoiceStatus.WAKE_STANDBY else VoiceStatus.IDLE
                        }
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech init failed with status=$status")
            }
        }
    }

    fun setLanguage(language: AssistantLanguage) {
        currentLanguage = language
        applyTtsLanguage(language)
    }

    private fun applyTtsLanguage(language: AssistantLanguage) {
        if (!ttsReady) return
        val locale = when (language) {
            AssistantLanguage.HINDI -> Locale("hi", "IN")
            AssistantLanguage.HINGLISH, AssistantLanguage.ENGLISH -> Locale("en", "IN")
        }
        val res = tts?.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.US)
        }
        tts?.setSpeechRate(1.03f)
    }

    fun speak(text: String, enabled: Boolean) {
        if (!enabled || !ttsReady || text.isBlank()) return
        mainHandler.post {
            stopRecognizerInternal()
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_${System.currentTimeMillis()}")
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            tts?.stop()
            if (_voiceStatus.value == VoiceStatus.SPEAKING) {
                _voiceStatus.value = if (wakeStandbyActive) VoiceStatus.WAKE_STANDBY else VoiceStatus.IDLE
            }
        }
    }

    fun startSingleShotListening() {
        mainHandler.post {
            if (!isSpeechRecognitionAvailable) {
                onVoiceError("Speech recognition service is unavailable on this device. Please type your command below.")
                return@post
            }
            tts?.stop()
            isSingleShotCapture = true
            startRecognizerInternal(singleShot = true)
        }
    }

    fun setWakeStandby(enabled: Boolean) {
        mainHandler.post {
            wakeStandbyActive = enabled
            if (enabled) {
                if (!isSpeechRecognitionAvailable) {
                    wakeStandbyActive = false
                    onVoiceError("Wake-word listening requires Google Speech Recognition on this device.")
                    return@post
                }
                isSingleShotCapture = false
                startRecognizerInternal(singleShot = false)
            } else {
                stopRecognizerInternal()
                _voiceStatus.value = VoiceStatus.IDLE
                _partialTranscript.value = ""
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            isSingleShotCapture = false
            stopRecognizerInternal()
            _voiceStatus.value = if (wakeStandbyActive) VoiceStatus.WAKE_STANDBY else VoiceStatus.IDLE
        }
    }

    private fun startRecognizerInternal(singleShot: Boolean) {
        stopRecognizerInternal()
        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _voiceStatus.value = if (singleShot) VoiceStatus.LISTENING else VoiceStatus.WAKE_STANDBY
                }

                override fun onBeginningOfSpeech() {
                    if (singleShot) _voiceStatus.value = VoiceStatus.LISTENING
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _rmsLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _rmsLevel.value = 0f
                }

                override fun onError(error: Int) {
                    _rmsLevel.value = 0f
                    if (singleShot) {
                        _voiceStatus.value = if (wakeStandbyActive) VoiceStatus.WAKE_STANDBY else VoiceStatus.IDLE
                        if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_CLIENT) {
                            onVoiceError("Voice input error (${speechErrorText(error)}). You can tap the mic again or type.")
                        }
                        if (wakeStandbyActive) {
                            mainHandler.postDelayed({ startRecognizerInternal(singleShot = false) }, 600L)
                        }
                    } else if (wakeStandbyActive) {
                        mainHandler.postDelayed({ startRecognizerInternal(singleShot = false) }, 800L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    _rmsLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val spoken = matches.firstOrNull()?.trim().orEmpty()
                    _partialTranscript.value = ""

                    if (singleShot) {
                        _voiceStatus.value = if (wakeStandbyActive) VoiceStatus.WAKE_STANDBY else VoiceStatus.IDLE
                        if (spoken.isNotBlank()) {
                            onWakeCommandCaptured(stripWakeWord(spoken).ifBlank { spoken })
                        }
                        if (wakeStandbyActive) {
                            mainHandler.postDelayed({ startRecognizerInternal(singleShot = false) }, 650L)
                        }
                    } else if (wakeStandbyActive) {
                        if (containsWakeWord(spoken)) {
                            val stripped = stripWakeWord(spoken)
                            val payload = if (stripped.isBlank()) "Hey Jarvis" else stripped
                            onWakeCommandCaptured(payload)
                        } else {
                            mainHandler.postDelayed({ startRecognizerInternal(singleShot = false) }, 450L)
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (singleShot || containsWakeWord(partial)) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLanguage.localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "SpeechRecognizer start error", e)
            _voiceStatus.value = VoiceStatus.IDLE
            if (singleShot) {
                onVoiceError("Could not start microphone recognition: ${e.localizedMessage}")
            }
        }
    }

    private fun stopRecognizerInternal() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        _rmsLevel.value = 0f
    }

    private fun containsWakeWord(text: String): Boolean {
        val lower = text.lowercase()
        return WAKE_PATTERNS.any { lower.contains(it) }
    }

    private fun stripWakeWord(text: String): String {
        return text
            .replace(Regex("^(hey|ok|okay|hi|hello)?\\s*(jarvis|जार्विस)[,:\\s]*", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun speechErrorText(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        else -> "Recognizer code $error"
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        wakeStandbyActive = false
        stopRecognizerInternal()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        private const val TAG = "VoiceController"
        private val WAKE_PATTERNS = listOf("jarvis", "जार्विस", "jarves", "jarvish")
    }
}
