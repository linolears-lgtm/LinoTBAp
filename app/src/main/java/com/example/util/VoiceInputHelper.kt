package com.example.util

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
    data class Numbers(val values: List<String>) : VoiceAction
    data object Undo : VoiceAction
    data object ClearAll : VoiceAction
    data object Stop : VoiceAction
    data class Unrecognized(val rawText: String) : VoiceAction
}

object IndonesianVoiceParser {
    private val undoKeywords = listOf("hapus", "ulang", "ulangi", "batal", "batalkan")
    private val clearKeywords = listOf("kosongkan", "bersihkan semua", "hapus semua", "reset semua")
    private val stopKeywords = listOf("selesai", "berhenti", "stop", "cukup")

    private val basicUnits = mapOf(
        "nol" to 0,
        "kosong" to 0,
        "satu" to 1,
        "se" to 1,
        "dua" to 2,
        "tiga" to 3,
        "empat" to 4,
        "lima" to 5,
        "enam" to 6,
        "tujuh" to 7,
        "delapan" to 8,
        "sembilan" to 9,
        "sepuluh" to 10,
        "sebelas" to 11
    )

    private val idLocale = Locale.forLanguageTag("id-ID")
    private val decimalWordRegex = Regex("\\b(koma|titik|point)\\b")
    private val whitespaceRegex = Regex("\\s+")
    private val spacedDotRegex = Regex("\\s*\\.\\s*")
    private val numberExtractRegex = Regex("\\d+(?:\\.\\d+)?")

    /**
     * Parses a raw Indonesian speech recognition string into either a command
     * (`Undo`, `ClearAll`, `Stop`) or one/multiple decimal weight values.
     */
    fun parse(rawSpeech: String): VoiceAction {
        val cleaned = rawSpeech.trim().lowercase(idLocale)
        if (cleaned.isEmpty()) return VoiceAction.Unrecognized(rawSpeech)

        if (clearKeywords.any { cleaned.contains(it) }) {
            return VoiceAction.ClearAll
        }
        if (stopKeywords.any { cleaned == it || cleaned.startsWith("$it ") || cleaned.endsWith(" $it") || cleaned.contains(" $it ") }) {
            return VoiceAction.Stop
        }
        if (undoKeywords.any { cleaned == it || cleaned.startsWith("$it ") || cleaned.endsWith(" $it") || cleaned.contains(" $it ") }) {
            return VoiceAction.Undo
        }

        val values = extractAllNumbers(cleaned)
        return when {
            values.size == 1 -> VoiceAction.Number(values.first())
            values.size > 1 -> VoiceAction.Numbers(values)
            else -> VoiceAction.Unrecognized(rawSpeech)
        }
    }

    /**
     * Extracts one or more positive numeric weights from spoken Indonesian text,
     * handling compound numbers ("lima puluh dua koma lima" -> "52.5"),
     * "setengah" ("empat puluh setengah" -> "40.5"), and multi-number bursts
     * ("52.5 48 51.2" -> ["52.5", "48", "51.2"]).
     */
    fun extractAllNumbers(cleanedInput: String): List<String> {
        val normalized = cleanedInput
            .replace(",", ".")
            .replace(decimalWordRegex, " . ")
            .replace(";", " ")
            .replace("/", " ")
            .replace(" dan ", " ")
            .replace(" lanjut ", " ")
            .replace(" kilo ", " ")
            .replace(" kg ", " ")

        val rawTokens = normalized.split(whitespaceRegex).filter { it.isNotBlank() }
        val convertedTokens = mutableListOf<String>()
        var i = 0
        while (i < rawTokens.size) {
            val token = rawTokens[i]
            if (token == "setengah") {
                val prev = convertedTokens.lastOrNull()?.toDoubleOrNull()
                if (prev != null && prev == prev.toLong().toDouble()) {
                    convertedTokens[convertedTokens.lastIndex] = formatCleanDecimal(prev + 0.5)
                } else {
                    convertedTokens.add("0.5")
                }
                i++
                continue
            }

            // Try assembling a spoken Indonesian integer phrase (e.g., "lima puluh dua", "seratus lima")
            val (parsedInt, consumed) = tryParseIndonesianInteger(rawTokens, i)
            if (parsedInt != null && consumed > 0) {
                convertedTokens.add(parsedInt.toString())
                i += consumed
            } else {
                convertedTokens.add(token)
                i++
            }
        }

        val rejoined = convertedTokens.joinToString(" ").replace(spacedDotRegex, ".")
        return numberExtractRegex.findAll(rejoined)
            .map { it.value }
            .mapNotNull { raw ->
                val num = raw.toDoubleOrNull()
                if (num != null && num > 0.0 && num <= 9999.9) {
                    formatCleanDecimal(num)
                } else {
                    null
                }
            }
            .toList()
    }

    private fun tryParseIndonesianInteger(tokens: List<String>, start: Int): Pair<Int?, Int> {
        var idx = start
        var total = 0
        var matchedAny = false

        while (idx < tokens.size) {
            val tok = tokens[idx]
            when {
                tok == "seratus" -> {
                    total += 100
                    matchedAny = true
                    idx++
                }
                tok == "sepuluh" -> {
                    total += 10
                    matchedAny = true
                    idx++
                }
                tok == "sebelas" -> {
                    total += 11
                    matchedAny = true
                    idx++
                }
                basicUnits.containsKey(tok) -> {
                    val digit = basicUnits[tok] ?: 0
                    val next = tokens.getOrNull(idx + 1)
                    when (next) {
                        "ratus" -> {
                            total += digit * 100
                            matchedAny = true
                            idx += 2
                        }
                        "puluh" -> {
                            total += digit * 10
                            matchedAny = true
                            idx += 2
                        }
                        "belas" -> {
                            total += 10 + digit
                            matchedAny = true
                            idx += 2
                        }
                        else -> {
                            // If we already accumulated hundreds/tens (e.g. "lima puluh" + "dua"), add unit & stop this number
                            if (matchedAny && total % 10 == 0 && digit in 1..9) {
                                total += digit
                                idx++
                                break
                            } else if (!matchedAny) {
                                total = digit
                                matchedAny = true
                                idx++
                                break
                            } else {
                                break
                            }
                        }
                    }
                }
                else -> break
            }
        }

        return if (matchedAny) total to (idx - start) else null to 0
    }

    private fun formatCleanDecimal(value: Double): String {
        val rounded = kotlin.math.round(value * 10.0) / 10.0
        return if (kotlin.math.abs(rounded - rounded.toLong().toDouble()) < 0.001) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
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
 * Non-stop hands-free Indonesian voice weighing controller combining Android TextToSpeech
 * (id-ID, rate 1.08x) and continuous SpeechRecognizer (id-ID) with:
 * - Anti-echo microphone pause while TTS is speaking
 * - Live RMS signal meter & live partial/final transcript callbacks
 * - Audible confirmation beep + haptic feedback
 * - Multi-number consecutive utterances and voice commands (hapus/ulang, kosongkan, selesai/stop)
 */
class TwoWayVoiceController(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onAction: (VoiceAction) -> Unit,
    private val onFatalError: (String) -> Unit,
    private val onRmsLevelChanged: (Float) -> Unit = {},
    private val onTranscriptChanged: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ttsInitialized = false
    private var ttsFailed = false
    private var pendingSpeech: Pair<String, () -> Unit>? = null
    private val utteranceCallbacks = mutableMapOf<String, () -> Unit>()

    private var speechRecognizer: SpeechRecognizer? = null
    private var toneGenerator: ToneGenerator? = null
    private var isVoiceActive = false
    private var isSystemSpeaking = false
    private var isListening = false
    private var restartRunnable: Runnable? = null

    fun playConfirmFeedback() {
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
        } catch (_: Exception) {
            // Safe ignore on devices without tone hardware
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(45L)
                }
            }
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    private fun ensureTtsInitialized() {
        if (tts != null || ttsFailed) return
        try {
            tts = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = tts
                        if (engine != null) {
                            val localeResult = engine.setLanguage(Locale.forLanguageTag("id-ID"))
                            if (localeResult == TextToSpeech.LANG_MISSING_DATA ||
                                localeResult == TextToSpeech.LANG_NOT_SUPPORTED
                            ) {
                                Log.w(TAG, "Indonesian TTS locale not installed; using default locale")
                            }
                            engine.setSpeechRate(1.08f)
                            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    mainHandler.post {
                                        isSystemSpeaking = true
                                        onRmsLevelChanged(0f)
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

    fun startSession(greeting: String = "Siap menimbang, lanjutkan") {
        mainHandler.post {
            if (!isSpeechAvailable()) {
                onFatalError("Layanan pengenalan suara belum tersedia di perangkat ini.")
                return@post
            }
            cancelScheduledRestart()
            isVoiceActive = true
            onTranscriptChanged("")
            onRmsLevelChanged(0f)
            speakAndThen(greeting) {
                if (isVoiceActive) {
                    scheduleListen(160L)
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
                    scheduleListen(180L)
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
            onRmsLevelChanged(0f)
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
            try {
                toneGenerator?.release()
            } catch (_: Exception) {
                // Safe ignore
            }
            toneGenerator = null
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
        onRmsLevelChanged(0f)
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
        onRmsLevelChanged(0f)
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
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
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
                scheduleListen(420L)
            }
        }
    }

    private fun ensureRecognizer() {
        if (speechRecognizer != null) return
        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                if (!isVoiceActive || isSystemSpeaking) return
                // SpeechRecognizer rmsdB typically ranges from -2 to 10 dB
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                onRmsLevelChanged(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
                onRmsLevelChanged(0f)
            }

            override fun onError(error: Int) {
                isListening = false
                onRmsLevelChanged(0f)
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
                        scheduleListen(480L)
                    }
                    else -> {
                        scheduleListen(260L)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                onRmsLevelChanged(0f)
                if (!isVoiceActive || isSystemSpeaking) return
                val best = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (best.isBlank()) {
                    scheduleListen(220L)
                    return
                }
                onTranscriptChanged(best)
                val action = IndonesianVoiceParser.parse(best)
                when (action) {
                    is VoiceAction.Unrecognized -> {
                        scheduleListen(220L)
                    }
                    else -> {
                        onAction(action)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (!isVoiceActive || isSystemSpeaking) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    onTranscriptChanged(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        speechRecognizer = recognizer
    }

    private fun destroyRecognizer() {
        isListening = false
        onRmsLevelChanged(0f)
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
