package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice as AndroidTtsVoice
import android.util.Log
import com.example.data.local.AssistantLanguage
import com.example.data.local.IndianGirlVoicePersona
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice as GeminiVoice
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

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
    private val audioScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentLanguage = AssistantLanguage.HINGLISH
    private var currentPersona = IndianGirlVoicePersona.AANYA
    private var customAssistantName = "JARVIS"
    private var wakeStandbyActive = false
    private var isSingleShotCapture = false

    private var speakJob: Job? = null
    private var ttsPulseJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeMediaPlayer: MediaPlayer? = null

    private val ttsModelsByKey = mutableMapOf<String, GenerativeModel>()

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

    @OptIn(PublicPreviewAPI::class)
    private fun getOrCreateGeminiTtsModel(
        persona: IndianGirlVoicePersona,
        language: AssistantLanguage
    ): GenerativeModel {
        val key = "${persona.geminiVoiceName}_${language.localeTag}"
        return ttsModelsByKey.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.1-flash-tts-preview",
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(
                        voice = GeminiVoice(persona.geminiVoiceName),
                        languageCode = language.localeTag
                    )
                }
            )
        }
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyLocalTtsLanguageAndFemaleVoice(currentLanguage)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _voiceStatus.value = VoiceStatus.SPEAKING
                        startLocalTtsPulse()
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { onSpeechPlaybackFinished() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { onSpeechPlaybackFinished() }
                    }
                })
            } else {
                Log.w(TAG, "TextToSpeech init failed with status=$status")
            }
        }
    }

    fun updateVoiceSettings(
        language: AssistantLanguage,
        persona: IndianGirlVoicePersona,
        assistantName: String
    ) {
        currentLanguage = language
        currentPersona = persona
        customAssistantName = assistantName.ifBlank { "JARVIS" }
        applyLocalTtsLanguageAndFemaleVoice(language)
    }

    private fun applyLocalTtsLanguageAndFemaleVoice(language: AssistantLanguage) {
        if (!ttsReady) return
        val locale = when (language) {
            AssistantLanguage.HINDI -> Locale("hi", "IN")
            AssistantLanguage.HINGLISH, AssistantLanguage.ENGLISH -> Locale("en", "IN")
        }
        val res = tts?.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.US)
        }
        selectBestIndianFemaleVoice(locale)
        tts?.setPitch(1.08f)
        tts?.setSpeechRate(0.97f)
    }

    private fun selectBestIndianFemaleVoice(targetLocale: Locale) {
        val available: Set<AndroidTtsVoice> = runCatching { tts?.voices }.getOrNull().orEmpty()
        if (available.isEmpty()) return

        val indianVoices = available.filter {
            it.locale.country.equals("IN", ignoreCase = true) ||
                it.locale.language.equals(targetLocale.language, ignoreCase = true)
        }
        val femaleHints = listOf("female", "woman", "-f-", "hia", "hie", "hid", "ene", "inf", "wavenet-a", "wavenet-d", "neural2-a", "neural2-d")
        val chosen = indianVoices.firstOrNull { v ->
            val lower = v.name.lowercase()
            femaleHints.any { hint -> lower.contains(hint) }
        } ?: indianVoices.firstOrNull()

        if (chosen != null) {
            runCatching { tts?.voice = chosen }
        }
    }

    fun speak(text: String, enabled: Boolean, useHdHumanVoice: Boolean = true) {
        if (!enabled || text.isBlank()) return
        mainHandler.post {
            stopSpeechPlaybackOnly()
            stopRecognizerInternal()

            if (useHdHumanVoice) {
                speakJob = audioScope.launch {
                    val hdPlayed = trySpeakWithGeminiHumanVoice(text)
                    if (!hdPlayed && isActive) {
                        speakWithLocalTts(text)
                    }
                }
            } else {
                speakWithLocalTts(text)
            }
        }
    }

    private suspend fun trySpeakWithGeminiHumanVoice(text: String): Boolean {
        return try {
            if (FirebaseApp.getApps(appContext).isEmpty() && FirebaseApp.initializeApp(appContext) == null) {
                return false
            }
            _voiceStatus.value = VoiceStatus.SPEAKING
            val model = getOrCreateGeminiTtsModel(currentPersona, currentLanguage)
            val response = withTimeout(12_000L) {
                model.generateContent(text)
            }
            val audioPart = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull { it.mimeType.startsWith("audio/", ignoreCase = true) }

            if (audioPart == null || audioPart.inlineData.isEmpty()) {
                Log.w(TAG, "Gemini TTS returned no inline audio part; falling back to local TTS")
                return false
            }

            playAudioBytes(audioPart.inlineData, audioPart.mimeType)
            onSpeechPlaybackFinished()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini HD TTS unavailable (${e.localizedMessage}); falling back to local Indian female TTS")
            false
        }
    }

    private suspend fun playAudioBytes(bytes: ByteArray, mimeType: String) = withContext(Dispatchers.IO) {
        val lowerMime = mimeType.lowercase()
        if (lowerMime.contains("pcm") || lowerMime.contains("l16")) {
            val rateMatch = Regex("rate=(\\d+)").find(lowerMime)
            val sampleRate = rateMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
            playPcm16Mono(bytes, sampleRate)
        } else {
            val ext = when {
                lowerMime.contains("wav") -> "wav"
                lowerMime.contains("ogg") -> "ogg"
                else -> "mp3"
            }
            playEncodedAudioFile(bytes, ext)
        }
    }

    private suspend fun playPcm16Mono(pcmBytes: ByteArray, sampleRate: Int) = withContext(Dispatchers.IO) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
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
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeAudioTrack = track
        try {
            track.play()
            var offset = 0
            val chunkSize = 2048
            while (offset < pcmBytes.size && isActive) {
                val len = minOf(chunkSize, pcmBytes.size - offset)
                _rmsLevel.value = computePcmRms(pcmBytes, offset, len)
                val written = track.write(pcmBytes, offset, len, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
            }
            runCatching { track.stop() }
        } finally {
            _rmsLevel.value = 0f
            runCatching { track.release() }
            if (activeAudioTrack === track) activeAudioTrack = null
        }
    }

    private fun computePcmRms(buf: ByteArray, offset: Int, len: Int): Float {
        var sumSq = 0.0
        var samples = 0
        var i = offset
        while (i + 1 < offset + len) {
            val lo = buf[i].toInt() and 0xFF
            val hi = buf[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val norm = sample / 32768.0
            sumSq += norm * norm
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sumSq / samples).toFloat()
        return (rms * 3.8f).coerceIn(0f, 1f)
    }

    private suspend fun playEncodedAudioFile(bytes: ByteArray, ext: String) = withContext(Dispatchers.IO) {
        val tempFile = File(appContext.cacheDir, "jarvis_voice_${System.currentTimeMillis()}.$ext")
        tempFile.writeBytes(bytes)
        val latch = kotlinx.coroutines.CompletableDeferred<Unit>()
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            setDataSource(tempFile.absolutePath)
            setOnCompletionListener { latch.complete(Unit) }
            setOnErrorListener { _, _, _ ->
                latch.complete(Unit)
                true
            }
            prepare()
            start()
        }
        activeMediaPlayer = player
        try {
            latch.await()
        } finally {
            runCatching {
                player.stop()
                player.release()
            }
            if (activeMediaPlayer === player) activeMediaPlayer = null
            runCatching { tempFile.delete() }
        }
    }

    private fun speakWithLocalTts(text: String) {
        if (!ttsReady) {
            onSpeechPlaybackFinished()
            return
        }
        _voiceStatus.value = VoiceStatus.SPEAKING
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_${System.currentTimeMillis()}")
    }

    private fun startLocalTtsPulse() {
        ttsPulseJob?.cancel()
        ttsPulseJob = audioScope.launch {
            var t = 0.0
            while (isActive && _voiceStatus.value == VoiceStatus.SPEAKING) {
                val wave = ((kotlin.math.sin(t) * 0.5 + 0.5) * 0.55 + (kotlin.math.sin(t * 2.3) * 0.25 + 0.25)).toFloat()
                _rmsLevel.value = wave.coerceIn(0.18f, 0.92f)
                t += 0.42
                kotlinx.coroutines.delay(55L)
            }
        }
    }

    private fun onSpeechPlaybackFinished() {
        ttsPulseJob?.cancel()
        ttsPulseJob = null
        _rmsLevel.value = 0f
        if (wakeStandbyActive) {
            startRecognizerInternal(singleShot = false)
        } else {
            _voiceStatus.value = VoiceStatus.IDLE
        }
    }

    private fun stopSpeechPlaybackOnly() {
        speakJob?.cancel()
        speakJob = null
        ttsPulseJob?.cancel()
        ttsPulseJob = null
        runCatching { activeAudioTrack?.pause(); activeAudioTrack?.flush(); activeAudioTrack?.release() }
        activeAudioTrack = null
        runCatching { activeMediaPlayer?.stop(); activeMediaPlayer?.release() }
        activeMediaPlayer = null
        tts?.stop()
        _rmsLevel.value = 0f
    }

    fun stopSpeaking() {
        mainHandler.post {
            stopSpeechPlaybackOnly()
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
            stopSpeechPlaybackOnly()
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
                            onVoiceError("Voice input error (${speechErrorText(error)}). You can tap the portrait again or type.")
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
                            val payload = if (stripped.isBlank()) "Hey $customAssistantName" else stripped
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
        val customLower = customAssistantName.trim().lowercase()
        return WAKE_PATTERNS.any { lower.contains(it) } ||
            (customLower.length >= 2 && lower.contains(customLower))
    }

    private fun stripWakeWord(text: String): String {
        val customEscaped = Regex.escape(customAssistantName.trim())
        return text
            .replace(Regex("^(hey|ok|okay|hi|hello)?\\s*(jarvis|जार्विस|$customEscaped)[,:\\s]*", RegexOption.IGNORE_CASE), "")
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
        stopSpeechPlaybackOnly()
        stopRecognizerInternal()
        tts?.shutdown()
        tts = null
        audioScope.cancel()
    }

    companion object {
        private const val TAG = "VoiceController"
        private val WAKE_PATTERNS = listOf("jarvis", "जार्विस", "jarves", "jarvish")
    }
}
