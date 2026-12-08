package com.example.util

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
import java.util.Locale
import java.util.UUID

sealed interface VoiceAction {
    data class Number(val value: String) : VoiceAction
    data object Undo : VoiceAction
    data class Unrecognized(val rawText: String) : VoiceAction
}

object IndonesianVoiceParser {
    private val undoKeywords = setOf("hapus", "batal", "batalkan")

    private val wordToDigit = mapOf(
        "nol" to "0",
        "kosong" to "0",
        "satu" to "1",
        "dua" to "2",
        "tiga" to "3",
        "empat" to "4",
        "lima" to "5",
        "enam" to "6",
        "tujuh" to "7",
        "delapan" to "8",
        "sembilan" to "9",
        "sepuluh" to "10",
        "sebelas" to "11",
        "setengah" to "0.5"
    )

    private val idLocale = Locale("id", "ID")
    private val decimalWordRegex = Regex("\\b(koma|titik|point)\\b")
    private val whitespaceRegex = Regex("\\s+")
    private val spacedDotRegex = Regex("\\s*\\.\\s*")
    private val numberExtractRegex = Regex("\\d+(?:\\.\\d+)?")

    fun parse(rawSpeech: String): VoiceAction {
        val cleaned = rawSpeech.trim().lowercase(idLocale)
        if (cleaned.isEmpty()) return VoiceAction.Unrecognized(rawSpeech)

        if (undoKeywords.any { cleaned.contains(it) }) {
            return VoiceAction.Undo
        }

        val mapped = cleaned
            .replace(decimalWordRegex, ".")
            .replace(",", ".")
            .split(whitespaceRegex)
            .joinToString(" ") { token -> wordToDigit[token] ?: token }
            .replace(spacedDotRegex, ".")

        val match = numberExtractRegex.find(mapped)
        val number = match?.value
        return if (number != null && (number.toDoubleOrNull() ?: 0.0) > 0.0) {
            VoiceAction.Number(number)
        } else {
            VoiceAction.Unrecognized(rawSpeech)
        }
    }

    /**
     * Converts decimal dots (e.g. "45.5") into natural Indonesian speech ("45 koma 5")
     * so TextToSpeech pronounces weights clearly.
     */
    fun toSpokenIndonesianNumber(value: String): String {
        return value.replace(".", " koma ")
    }
}

/**
 * Two-way interactive Indonesian voice assistant controller combining Android TextToSpeech
 * (id-ID, rate 1.05x) and continuous SpeechRecognizer (id-ID) with an anti-echo guard
 * (`isSystemSpeaking`) so the microphone never hears its own spoken confirmation.
 */
class TwoWayVoiceController(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onAction: (VoiceAction) -> Unit,
    private val onFatalError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ttsInitialized = false
    private var ttsFailed = false
    private var pendingSpeech: Pair<String, () -> Unit>? = null
    private val utteranceCallbacks = mutableMapOf<String, () -> Unit>()

    private var speechRecognizer: SpeechRecognizer? = null
    private var isVoiceActive = false
    private var isSystemSpeaking = false
    private var isListening = false
    private var restartRunnable: Runnable? = null

    /**
     * Lazy TTS bootstrap: avoids spawning Android's TextToSpeech service & allocating
     * 30-60 MB of RAM on low-RAM phones until the user actually taps "Input Suara".
     */
    private fun ensureTtsInitialized() {
        if (tts != null || ttsFailed) return
        try {
            tts = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = tts
                        if (engine != null) {
                            val localeResult = engine.setLanguage(Locale("id", "ID"))
                            if (localeResult == TextToSpeech.LANG_MISSING_DATA ||
                                localeResult == TextToSpeech.LANG_NOT_SUPPORTED
                            ) {
                                Log.w(TAG, "Indonesian TTS locale not installed; using default locale")
                            }
                            engine.setSpeechRate(1.05f)
                            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    mainHandler.post {
                                        isSystemSpeaking = true
                                        onSpeakingChanged(true)
                                    }
                                }

                                override fun onDone(utteranceId: String?) {
                                    mainHandler.post {
                                        handleUtteranceFinished(utteranceId)
                                    }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    mainHandler.post {
                                        handleUtteranceFinished(utteranceId)
                                    }
                                }

                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    mainHandler.post {
                                        handleUtteranceFinished(utteranceId)
                                    }
                                }
                            })
                            ttsInitialized = true
                            val queued = pendingSpeech
                            pendingSpeech = null
                            if (queued != null && isVoiceActive) {
                                speakInternal(queued.first, queued.second)
                            }
                        }
                    } else {
                        ttsFailed = true
                        val queued = pendingSpeech
                        pendingSpeech = null
                        queued?.second?.invoke()
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TextToSpeech unavailable: ${e.message}")
            ttsFailed = true
        }
    }

    fun isSpeechAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startSession(greeting: String = "Silakan mulai sebut angka") {
        mainHandler.post {
            if (!isSpeechAvailable()) {
                onFatalError("Layanan pengenalan suara belum tersedia di perangkat ini.")
                return@post
            }
            cancelScheduledRestart()
            isVoiceActive = true
            speakAndThen(greeting) {
                if (isVoiceActive) {
                    scheduleListen(180L)
                }
            }
        }
    }

    fun speakAndResume(
        text: String,
        onAfterSpeech: () -> Unit = {},
        resumeListening: Boolean = true
    ) {
        mainHandler.post {
            cancelScheduledRestart()
            pauseRecognizerForSpeech()
            speakAndThen(text) {
                onAfterSpeech()
                if (resumeListening && isVoiceActive) {
                    scheduleListen(200L)
                }
            }
        }
    }

    fun stopSession() {
        mainHandler.post {
            isVoiceActive = false
            isSystemSpeaking = false
            pendingSpeech = null
            utteranceCallbacks.clear()
            cancelScheduledRestart()
            destroyRecognizer()
            try {
                tts?.stop()
            } catch (_: Exception) {
                // Safe ignore
            }
            onSpeakingChanged(false)
        }
    }

    fun destroy() {
        stopSession()
        mainHandler.post {
            try {
                tts?.shutdown()
            } catch (_: Exception) {
                // Safe ignore
            }
            tts = null
        }
    }

    private fun speakAndThen(text: String, onComplete: () -> Unit) {
        ensureTtsInitialized()
        if (ttsFailed || tts == null) {
            isSystemSpeaking = false
            onSpeakingChanged(false)
            onComplete()
            return
        }
        if (!ttsInitialized) {
            pendingSpeech = text to onComplete
            // Fallback timeout in case TTS engine never invokes init callback
            mainHandler.postDelayed({
                val stillPending = pendingSpeech
                if (!ttsInitialized && stillPending != null) {
                    pendingSpeech = null
                    ttsFailed = true
                    stillPending.second.invoke()
                }
            }, 1500L)
            return
        }
        speakInternal(text, onComplete)
    }

    private fun speakInternal(text: String, onComplete: () -> Unit) {
        val engine = tts
        if (engine == null) {
            onComplete()
            return
        }
        pauseRecognizerForSpeech()
        isSystemSpeaking = true
        onSpeakingChanged(true)
        val utteranceId = UUID.randomUUID().toString()
        utteranceCallbacks[utteranceId] = onComplete
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            handleUtteranceFinished(utteranceId)
        }
    }

    private fun handleUtteranceFinished(utteranceId: String?) {
        isSystemSpeaking = false
        onSpeakingChanged(false)
        val callback = if (utteranceId != null) utteranceCallbacks.remove(utteranceId) else null
        callback?.invoke()
    }

    private fun scheduleListen(delayMs: Long) {
        cancelScheduledRestart()
        val runnable = Runnable {
            if (isVoiceActive && !isSystemSpeaking) {
                startListeningNow()
            }
        }
        restartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun cancelScheduledRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun pauseRecognizerForSpeech() {
        isListening = false
        try {
            speechRecognizer?.cancel()
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    private fun startListeningNow() {
        if (!isVoiceActive || isSystemSpeaking) return
        if (isListening) return

        ensureRecognizer()
        val recognizer = speechRecognizer ?: return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            isListening = true
            recognizer.startListening(intent)
        } catch (e: Exception) {
            isListening = false
            Log.w(TAG, "SpeechRecognizer startListening failed: ${e.message}")
            destroyRecognizer()
            if (isVoiceActive && !isSystemSpeaking) {
                scheduleListen(450L)
            }
        }
    }

    private fun ensureRecognizer() {
        if (speechRecognizer != null) return
        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                if (!isVoiceActive || isSystemSpeaking) return
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        stopSession()
                        onFatalError("Izin mikrofon belum diberikan.")
                    }
                    SpeechRecognizer.ERROR_AUDIO -> {
                        stopSession()
                        onFatalError("Gagal merekam audio dari mikrofon.")
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        destroyRecognizer()
                        scheduleListen(500L)
                    }
                    else -> {
                        // Continuous loop: silence / no-match / timeout automatically restarts listening
                        scheduleListen(300L)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                if (!isVoiceActive || isSystemSpeaking) return
                val best = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (best.isBlank()) {
                    scheduleListen(250L)
                    return
                }
                val action = IndonesianVoiceParser.parse(best)
                when (action) {
                    is VoiceAction.Unrecognized -> {
                        // Keep continuous loop listening smoothly if background speech had no number/command
                        scheduleListen(250L)
                    }
                    else -> {
                        onAction(action)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        speechRecognizer = recognizer
    }

    private fun destroyRecognizer() {
        isListening = false
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
            // Safe ignore
        }
        speechRecognizer = null
    }

    private companion object {
        const val TAG = "TwoWayVoice"
    }
}
