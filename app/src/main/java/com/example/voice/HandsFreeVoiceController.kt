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
import com.example.domain.VoiceActionRegistry
import com.example.util.SecureKeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

data class HandsFreeVoiceState(
    val isActive: Boolean = false,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isProcessing: Boolean = false,
    val lastTranscript: String = "",
    val lastFeedback: String = ""
)

/**
 * Continuous Hands-Free Voice Loop (SpeechRecognizer + Indonesian TextToSpeech) with:
 * - Automatic SpeechRecognizer pause during TTS playback (zero echo loop).
 * - Selective Feature Lockout enforcement.
 * - Global Read-Only Subscription Guard enforcement (voice write blocked -> Paywall).
 * - HTTP 429 Quota Exceeded spoken alert.
 * - Universal "Batal" / "Reset form" recovery.
 */
class HandsFreeVoiceController(
    context: Context,
    private val scope: CoroutineScope,
    private val secureKeyStore: SecureKeyStore
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isLoopEnabled = false

    private val _state = MutableStateFlow(HandsFreeVoiceState())
    val state: StateFlow<HandsFreeVoiceState> = _state.asStateFlow()

    // Live providers wired by MainActivity
    var canAdminWriteProvider: () -> Boolean = { true }
    var knownCustomersProvider: () -> List<String> = { emptyList() }
    var knownStoreProductsProvider: () -> List<String> = { emptyList() }
    var onRequirePaywall: (String) -> Unit = {}
    var onCommandParsed: (ParsedVoiceCommand) -> String? = { null }

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("id", "ID")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _state.value = _state.value.copy(isSpeaking = true, isListening = false)
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            _state.value = _state.value.copy(isSpeaking = false)
                            if (isLoopEnabled) startListeningInternal()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            _state.value = _state.value.copy(isSpeaking = false)
                            if (isLoopEnabled) startListeningInternal()
                        }
                    }
                })
                ttsReady = true
            }
        }
    }

    fun startHandsFreeLoop() {
        if (!secureKeyStore.isGeminiKeyValidated()) {
            _state.value = _state.value.copy(
                isActive = false,
                lastFeedback = "Aktifkan & tes Gemini API Key terlebih dahulu di Pengaturan Asisten AI & Suara."
            )
            return
        }
        isLoopEnabled = true
        _state.value = _state.value.copy(
            isActive = true,
            lastFeedback = "Mode Suara Hands-Free aktif. Silakan bicara perintah Anda."
        )
        speak("Mode suara aktif. Silakan bicara perintah Anda.")
    }

    fun stopHandsFreeLoop() {
        isLoopEnabled = false
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
            runCatching { tts?.stop() }
            _state.value = _state.value.copy(
                isActive = false,
                isListening = false,
                isSpeaking = false,
                isProcessing = false
            )
        }
    }

    fun speak(message: String) {
        if (message.isBlank()) return
        mainHandler.post {
            // Pause SpeechRecognizer immediately before speaking to avoid echo
            runCatching { speechRecognizer?.stopListening() }
            _state.value = _state.value.copy(isListening = false, lastFeedback = message)
            if (ttsReady && tts != null) {
                tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "utt_${System.currentTimeMillis()}")
            } else if (isLoopEnabled) {
                mainHandler.postDelayed({ if (isLoopEnabled) startListeningInternal() }, 1200L)
            }
        }
    }

    private fun startListeningInternal() {
        if (!isLoopEnabled || _state.value.isSpeaking) return
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.value = _state.value.copy(
                isActive = false,
                lastFeedback = "Layanan pengenalan suara Google tidak tersedia di perangkat ini."
            )
            return
        }

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(isListening = true)
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        _state.value = _state.value.copy(isListening = false)
                    }

                    override fun onError(error: Int) {
                        _state.value = _state.value.copy(isListening = false)
                        if (isLoopEnabled && !_state.value.isSpeaking && !_state.value.isProcessing) {
                            mainHandler.postDelayed({ startListeningInternal() }, 900L)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        _state.value = _state.value.copy(isListening = false, lastTranscript = text)
                        if (text.isNotEmpty()) {
                            handleTranscript(text)
                        } else if (isLoopEnabled) {
                            mainHandler.postDelayed({ startListeningInternal() }, 600L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        runCatching { speechRecognizer?.startListening(intent) }
    }

    private fun handleTranscript(transcript: String) {
        scope.launch {
            _state.value = _state.value.copy(isProcessing = true)
            val lockedIds = secureKeyStore.getLockedActionIds()
            val parsed = ByokGeminiVoiceClient.parseVoiceCommand(
                apiKey = secureKeyStore.getGeminiApiKey(),
                transcript = transcript,
                allActions = VoiceActionRegistry.allActions,
                lockedActionIds = lockedIds,
                teachingRules = secureKeyStore.getTeachingRules(),
                knownCustomers = knownCustomersProvider(),
                knownStoreProducts = knownStoreProductsProvider(),
                selectedModel = secureKeyStore.getSelectedGeminiModel(),
                onModelRecovered = { newModel, availableModels ->
                    secureKeyStore.saveSelectedGeminiModel(newModel)
                    if (availableModels.isNotEmpty()) {
                        secureKeyStore.saveDiscoveredGeminiModels(availableModels)
                    }
                }
            )
            _state.value = _state.value.copy(isProcessing = false)

            // 1. Quota 429 handling
            if (parsed.quotaExceeded) {
                speak("Kuota Gemini API harian habis, silakan ganti API Key atau gunakan input manual.")
                return@launch
            }

            // 2. Selective Lockout Guard
            if (parsed.stage == VoiceCommandStage.LOCKED ||
                (parsed.actionId.isNotBlank() && lockedIds.contains(parsed.actionId))
            ) {
                speak("Fitur tersebut sedang dikunci di pengaturan suara.")
                return@launch
            }

            // 3. Global Read-Only Guard (Module 1): expired Admin cannot execute write commands via voice
            val descriptor = VoiceActionRegistry.findById(parsed.actionId)
            val isWriteAttempt = descriptor?.isWriteAction == true ||
                parsed.stage == VoiceCommandStage.PARTIAL_FILL ||
                parsed.stage == VoiceCommandStage.COMMIT_AND_PRINT

            if (isWriteAttempt && !canAdminWriteProvider()) {
                val msg = "Masa berlaku langganan telah berakhir. Silakan berlangganan untuk mencatat transaksi."
                mainHandler.post { onRequirePaywall(msg) }
                speak(msg)
                return@launch
            }

            // 4. Dispatch to app UI / ViewModel
            val customReply = onCommandParsed(parsed)
            val finalSpeech = customReply?.takeIf { it.isNotBlank() }
                ?: parsed.spokenReply.takeIf { it.isNotBlank() }
                ?: parsed.errorMessage
                ?: "Perintah tidak dikenali, silakan ulangi."
            speak(finalSpeech)
        }
    }

    fun release() {
        stopHandsFreeLoop()
        runCatching { tts?.shutdown() }
        tts = null
    }
}
