package com.example.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

sealed interface VoiceAction {
    data class Numbers(val values: List<String>) : VoiceAction
    data object Undo : VoiceAction
    data class Unrecognized(val rawText: String) : VoiceAction
}

object IndonesianVoiceParser {
    private val undoKeywords = setOf("hapus", "batal", "batalkan", "koreksi", "ulang", "undo")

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

    fun parse(rawSpeech: String): VoiceAction {
        val cleaned = rawSpeech.trim().lowercase(Locale("id", "ID"))
        if (cleaned.isEmpty()) return VoiceAction.Unrecognized(rawSpeech)

        val rawTokens = cleaned.split(Regex("\\s+"))
        if (rawTokens.any { it in undoKeywords }) {
            return VoiceAction.Undo
        }

        // Convert spoken decimal words ("koma", "titik") and basic Indonesian number words
        val mapped = cleaned
            .replace(Regex("\\b(koma|titik|point)\\b"), ".")
            .replace(Regex("\\s*\\.\\s*"), ".")
            .replace(",", ".")
            .split(Regex("\\s+"))
            .joinToString(" ") { token -> wordToDigit[token] ?: token }
            .replace(Regex("\\s*\\.\\s*"), ".")

        // Extract all valid positive decimal numbers in sequence
        val regex = Regex("\\d+(?:\\.\\d+)?")
        val numbers = regex.findAll(mapped)
            .map { it.value }
            .filter { (it.toDoubleOrNull() ?: 0.0) > 0.0 }
            .toList()

        return if (numbers.isNotEmpty()) {
            VoiceAction.Numbers(numbers)
        } else {
            VoiceAction.Unrecognized(rawSpeech)
        }
    }
}

class VoiceInputController(
    context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onAction: (VoiceAction) -> Unit,
    private val onError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening() {
        if (!isAvailable()) {
            onError("Layanan pengenalan suara Google tidak tersedia di perangkat ini.")
            return
        }
        if (isListening) {
            stopListening()
            return
        }

        destroyRecognizer()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                isListening = false
                onListeningChanged(false)
                val message = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Gagal merekam audio mikrofon."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Izin mikrofon belum diberikan."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Suara butuh koneksi atau paket bahasa id-ID offline."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Suara tidak dikenali. Ucapkan angka, misal '45 koma 5' atau 'hapus'."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Tidak ada suara terdeteksi."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mesin suara sedang sibuk, coba sebentar lagi."
                    else -> "Gagal mengenali suara (kode $error)."
                }
                onError(message)
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                onListeningChanged(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull().orEmpty()
                if (best.isBlank()) {
                    onError("Tidak ada suara terdeteksi.")
                } else {
                    onAction(IndonesianVoiceParser.parse(best))
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    onPartialText(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        recognizer.startListening(intent)
    }

    fun stopListening() {
        isListening = false
        onListeningChanged(false)
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    fun destroyRecognizer() {
        isListening = false
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
            // Safe ignore
        }
        speechRecognizer = null
    }
}
