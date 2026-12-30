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
import android.speech.tts.Voice
import com.example.model.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class VoiceManager(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceMap: Map<String, Voice> = emptyMap()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _ttsAvailable = MutableStateFlow(false)
    val ttsAvailable: StateFlow<Boolean> = _ttsAvailable.asStateFlow()

    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onSpeechError: ((String) -> Unit)? = null
    private var onSpeechFinished: (() -> Unit)? = null
    private var onListeningEnded: (() -> Unit)? = null

    val isRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(appContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    _ttsAvailable.value = true
                    configureTtsListener()
                    loadVoices()
                } else {
                    ttsReady = false
                    _ttsAvailable.value = false
                }
            }
        }
    }

    private fun configureTtsListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post { _isSpeaking.value = true }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    _isSpeaking.value = false
                    onSpeechFinished?.invoke()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    _isSpeaking.value = false
                    onSpeechFinished?.invoke()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    _isSpeaking.value = false
                    onSpeechFinished?.invoke()
                }
            }
        })
    }

    fun loadVoices() {
        val engine = tts ?: return
        if (!ttsReady) return
        val voices = try {
            engine.voices?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        val sorted = voices
            .filter { !it.isNetworkConnectionRequired }
            .ifEmpty { voices }
            .sortedWith(compareBy({ it.locale.displayLanguage }, { it.name }))
            .take(40)

        voiceMap = sorted.associateBy { it.name }
        _availableVoices.value = sorted.map { voice ->
            val langLabel = voice.locale.displayName.ifBlank { voice.locale.toLanguageTag() }
            VoiceOption(
                name = voice.name,
                label = "${voice.name.substringAfterLast('-').ifBlank { voice.name }} ($langLabel)",
                localeTag = voice.locale.toLanguageTag()
            )
        }
    }

    fun speak(
        text: String,
        preferredVoiceName: String,
        onComplete: (() -> Unit)? = null
    ) {
        val engine = tts
        if (!ttsReady || engine == null) {
            onComplete?.invoke()
            return
        }

        val cleanText = stripMarkdownForSpeech(text).trim()
        if (cleanText.isEmpty()) {
            onComplete?.invoke()
            return
        }

        onSpeechFinished = onComplete
        stopSpeaking()

        val selectedVoice = voiceMap[preferredVoiceName]
        if (selectedVoice != null) {
            engine.voice = selectedVoice
        }

        val utteranceId = UUID.randomUUID().toString()
        engine.speak(cleanText.take(3500), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun previewVoice(preferredVoiceName: String, onComplete: () -> Unit) {
        speak(
            text = "Hello! This is my voice. You can choose another voice from the list.",
            preferredVoiceName = preferredVoiceName,
            onComplete = onComplete
        )
    }

    fun stopSpeaking() {
        onSpeechFinished = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onEnded: () -> Unit = {}
    ) {
        mainHandler.post {
            if (!isRecognitionAvailable) {
                onError("Speech recognition is not available on this device.")
                return@post
            }

            stopSpeaking()
            stopListeningInternal()

            onFinalTranscript = onResult
            onSpeechError = onError
            onListeningEnded = onEnded

            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {
                    if (_isSpeaking.value) stopSpeaking()
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _isListening.value = false
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    val message = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> ""
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Microphone permission is required for voice input."
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue. Please try again."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Network issue during speech recognition."
                        else -> "Speech recognition stopped."
                    }
                    if (message.isNotEmpty()) {
                        onSpeechError?.invoke(message)
                    }
                    onListeningEnded?.invoke()
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    if (best.isNotEmpty()) {
                        onFinalTranscript?.invoke(best)
                    }
                    onListeningEnded?.invoke()
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }

            try {
                recognizer.startListening(intent)
                _isListening.value = true
            } catch (_: Exception) {
                _isListening.value = false
                onError("Could not start microphone listening.")
                onEnded()
            }
        }
    }

    fun stopListening() {
        mainHandler.post { stopListeningInternal() }
    }

    private fun stopListeningInternal() {
        _isListening.value = false
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    fun destroy() {
        mainHandler.post {
            stopListeningInternal()
            stopSpeaking()
            try {
                tts?.shutdown()
            } catch (_: Exception) {
            }
            tts = null
            ttsReady = false
        }
    }

    companion object {
        fun stripMarkdownForSpeech(markdown: String): String {
            return markdown
                .replace(Regex("```[\\s\\S]*?```"), " Code block omitted. ")
                .replace(Regex("`([^`]+)`"), "$1")
                .replace(Regex("!\\[[^\\]]*\\]\\([^)]+\\)"), "")
                .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
                .replace(Regex("https?://\\S+"), "link")
                .replace(Regex("^#{1,6}\\s+", RegexOption.MULTILINE), "")
                .replace(Regex("[*_~]{1,3}"), "")
                .replace(Regex("^\\s*[-*]\\s+", RegexOption.MULTILINE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
