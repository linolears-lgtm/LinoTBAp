package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure Kotlin 4-bit IMA-ADPCM audio codec for ultra-lightweight (~4 KB/sec at 8 kHz)
 * two-way intercom streaming over Firestore without native JNI bloat.
 */
object ImaAdpcmCodec {

    private val indexTable = intArrayOf(
        -1, -1, -1, -1, 2, 4, 6, 8,
        -1, -1, -1, -1, 2, 4, 6, 8
    )

    private val stepTable = intArrayOf(
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31,
        34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143,
        157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658,
        724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024,
        3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
    )

    /**
     * Encodes 16-bit PCM mono samples into a self-contained packet:
     * 3-byte header (initial predictor int16 LE + initial step index byte) + packed 4-bit nibbles.
     */
    fun encode(pcm: ShortArray, length: Int = pcm.size): ByteArray {
        val count = length.coerceIn(0, pcm.size)
        if (count == 0) return ByteArray(0)

        var predictor = pcm[0].toInt()
        var index = 0
        val nibbleCount = count - 1
        val out = ByteArray(3 + (nibbleCount + 1) / 2)
        out[0] = (predictor and 0xFF).toByte()
        out[1] = ((predictor shr 8) and 0xFF).toByte()
        out[2] = index.toByte()

        var outPos = 3
        var highNibble = false
        var currentByte = 0

        for (i in 1 until count) {
            val sample = pcm[i].toInt()
            var diff = sample - predictor
            var sign = 0
            if (diff < 0) {
                sign = 8
                diff = -diff
            }

            val step = stepTable[index]
            var delta = 0
            var vpdiff = step shr 3
            if (diff >= step) {
                delta = 4
                diff -= step
                vpdiff += step
            }
            if (diff >= (step shr 1)) {
                delta = delta or 2
                diff -= (step shr 1)
                vpdiff += (step shr 1)
            }
            if (diff >= (step shr 2)) {
                delta = delta or 1
                vpdiff += (step shr 2)
            }

            predictor = if (sign != 0) predictor - vpdiff else predictor + vpdiff
            predictor = predictor.coerceIn(-32768, 32767)

            val code = delta or sign
            index = (index + indexTable[code]).coerceIn(0, 88)

            if (!highNibble) {
                currentByte = code and 0x0F
                highNibble = true
            } else {
                out[outPos++] = (currentByte or ((code and 0x0F) shl 4)).toByte()
                highNibble = false
            }
        }
        if (highNibble && outPos < out.size) {
            out[outPos] = currentByte.toByte()
        }
        return out
    }

    fun decode(encoded: ByteArray): ShortArray {
        if (encoded.size < 3) return ShortArray(0)
        var predictor = ((encoded[1].toInt() shl 8) or (encoded[0].toInt() and 0xFF)).toShort().toInt()
        var index = (encoded[2].toInt() and 0xFF).coerceIn(0, 88)

        val payloadBytes = encoded.size - 3
        val out = ShortArray(1 + payloadBytes * 2)
        out[0] = predictor.toShort()
        var outIdx = 1

        for (i in 3 until encoded.size) {
            val b = encoded[i].toInt() and 0xFF
            for (n in 0..1) {
                val code = if (n == 0) (b and 0x0F) else ((b shr 4) and 0x0F)
                val step = stepTable[index]
                var vpdiff = step shr 3
                if ((code and 4) != 0) vpdiff += step
                if ((code and 2) != 0) vpdiff += step shr 1
                if ((code and 1) != 0) vpdiff += step shr 2

                predictor = if ((code and 8) != 0) predictor - vpdiff else predictor + vpdiff
                predictor = predictor.coerceIn(-32768, 32767)
                index = (index + indexTable[code]).coerceIn(0, 88)

                if (outIdx < out.size) {
                    out[outIdx++] = predictor.toShort()
                }
            }
        }
        return out
    }

    fun computeNormalizedRms(pcm: ShortArray, length: Int = pcm.size): Float {
        val count = length.coerceIn(0, pcm.size)
        if (count == 0) return 0f
        var sumSq = 0.0
        for (i in 0 until count) {
            val v = pcm[i].toDouble() / 32768.0
            sumSq += v * v
        }
        val rms = sqrt(sumSq / count)
        // Boost vocal range for responsive UI meter
        return (rms * 4.2).toFloat().coerceIn(0f, 1f)
    }

    fun isVoiceActive(pcm: ShortArray, length: Int = pcm.size, threshold: Float = 0.045f): Boolean {
        return computeNormalizedRms(pcm, length) >= threshold
    }
}

/**
 * Full-duplex Android AudioRecord + AudioTrack engine with AEC/NoiseSuppressor,
 * 4-bit IMA-ADPCM compression, VAD gating, speaker/earpiece routing, mute, and local Mic Test.
 */
class AdpcmIntercomEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    @Volatile
    var muted: Boolean = false

    @Volatile
    var speakerOn: Boolean = true
        set(value) {
            field = value
            applySpeakerRouting(value)
        }

    @Volatile
    private var running: Boolean = false

    fun isRunning(): Boolean = running

    @SuppressLint("MissingPermission")
    fun startLiveStream(
        loopbackTestOnly: Boolean = false,
        onLocalRms: (Float) -> Unit,
        onEncodedFrame: suspend (adpcmBase64: String, rms: Float, seq: Long) -> Unit
    ): Boolean {
        stop()
        return try {
            val minRecBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SAMPLES * 2)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecBuf * 2
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return false
            }

            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply {
                    enabled = true
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(recorder.audioSessionId)?.apply {
                    enabled = true
                }
            }

            initAudioTrack()
            applySpeakerRouting(speakerOn)

            audioRecord = recorder
            running = true
            recorder.startRecording()

            recordJob = scope.launch {
                val buffer = ShortArray(FRAME_SAMPLES)
                var seq = 0L
                var hangoverFrames = 0
                while (isActive && running) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) continue

                    if (muted) {
                        onLocalRms(0f)
                        continue
                    }

                    val rms = ImaAdpcmCodec.computeNormalizedRms(buffer, read)
                    onLocalRms(rms)

                    if (loopbackTestOnly) {
                        val encoded = ImaAdpcmCodec.encode(buffer, read)
                        val decoded = ImaAdpcmCodec.decode(encoded)
                        playPcm(decoded)
                        continue
                    }

                    val voiceNow = rms >= VAD_THRESHOLD
                    if (voiceNow) {
                        hangoverFrames = 2
                    } else if (hangoverFrames > 0) {
                        hangoverFrames--
                    }

                    if (voiceNow || hangoverFrames > 0) {
                        val encoded = ImaAdpcmCodec.encode(buffer, read)
                        if (encoded.isNotEmpty()) {
                            val b64 = Base64.encodeToString(encoded, Base64.NO_WRAP)
                            seq++
                            try {
                                onEncodedFrame(b64, rms, seq)
                            } catch (e: Exception) {
                                Log.w(TAG, "Frame send skipped: ${e.message}")
                            }
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start intercom engine", e)
            stop()
            false
        }
    }

    fun playEncodedChunk(adpcmBase64: String) {
        if (!running || adpcmBase64.isBlank()) return
        scope.launch {
            try {
                val bytes = Base64.decode(adpcmBase64, Base64.DEFAULT)
                val pcm = ImaAdpcmCodec.decode(bytes)
                if (pcm.isNotEmpty()) {
                    playPcm(pcm)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to decode intercom chunk: ${e.message}")
            }
        }
    }

    private fun initAudioTrack() {
        val minPlayBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_SAMPLES * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minPlayBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        track.play()
        audioTrack = track
    }

    private fun playPcm(pcm: ShortArray) {
        try {
            val track = audioTrack ?: return
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                track.write(pcm, 0, pcm.size)
            }
        } catch (_: Exception) {
            // Safe ignore during teardown
        }
    }

    private fun applySpeakerRouting(enabled: Boolean) {
        try {
            val am = audioManager ?: return
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = enabled
        } catch (_: Exception) {
            // Safe ignore
        }
    }

    fun stop() {
        running = false
        recordJob?.cancel()
        recordJob = null

        try {
            echoCanceler?.release()
        } catch (_: Exception) {}
        echoCanceler = null

        try {
            noiseSuppressor?.release()
        } catch (_: Exception) {}
        noiseSuppressor = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null

        try {
            audioManager?.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {}
    }

    fun release() {
        stop()
        scope.cancel()
    }

    companion object {
        const val SAMPLE_RATE = 8000
        // 350 ms frames => ~2.8 writes/sec during active speech, ultra light on Firestore
        private const val FRAME_SAMPLES = 2800
        private const val VAD_THRESHOLD = 0.045f
        private const val TAG = "AdpcmIntercom"
    }
}
