package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.example.data.model.OwnerVoiceBaseline
import com.example.domain.CustomerSimilarityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sqrt

data class VoiceSampleMetrics(
    val avgPitchHz: Float,
    val avgZcr: Float,
    val spectralBands: List<Float>,
    val rmsEnergy: Float
) {
    val hasVoiceActivity: Boolean get() = rmsEnergy > 180f
}

/**
 * Lightweight on-device AudioRecord acoustic profiler (16kHz MONO PCM 16-bit) used for:
 * 1. Owner Voice Calibration baseline during setup ("Kalibrasi Suara Pemilik").
 * 2. Customer Name acoustic signature capture ("Rekam Panggilan Suara Nasabah").
 */
object AcousticVoiceProfiler {

    private const val SAMPLE_RATE = 16_000
    private const val BAND_COUNT = 8

    @SuppressLint("MissingPermission")
    suspend fun recordSample(durationMillis: Long = 1800L): Result<VoiceSampleMetrics> = withContext(Dispatchers.IO) {
        runCatching {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            require(minBuf > 0) { "AudioRecord tidak didukung perangkat ini." }

            val totalSamples = ((SAMPLE_RATE * durationMillis) / 1000L).toInt().coerceIn(8000, 48000)
            val pcm = ShortArray(totalSamples)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, 4096)
            )
            require(recorder.state == AudioRecord.STATE_INITIALIZED) { "Gagal menginisialisasi mikrofon." }

            try {
                recorder.startRecording()
                var offset = 0
                while (offset < totalSamples) {
                    val read = recorder.read(pcm, offset, minOf(1024, totalSamples - offset))
                    if (read <= 0) break
                    offset += read
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
            }

            extractMetrics(pcm)
        }
    }

    fun extractMetrics(pcm: ShortArray): VoiceSampleMetrics {
        if (pcm.isEmpty()) {
            return VoiceSampleMetrics(0f, 0f, List(BAND_COUNT) { 0f }, 0f)
        }
        var sumSq = 0.0
        var zeroCrossings = 0
        for (i in pcm.indices) {
            val v = pcm[i].toDouble()
            sumSq += v * v
            if (i > 0 && ((pcm[i - 1] >= 0 && pcm[i] < 0) || (pcm[i - 1] < 0 && pcm[i] >= 0))) {
                zeroCrossings++
            }
        }
        val rms = sqrt(sumSq / pcm.size).toFloat()
        val zcr = zeroCrossings.toFloat() / pcm.size.toFloat()

        // Estimate fundamental pitch via autocorrelation in human vocal range (75 Hz .. 350 Hz)
        val pitchHz = estimatePitchHz(pcm)

        // Compute 8-segment temporal/energy normalized signature vector
        val chunkSize = (pcm.size / BAND_COUNT).coerceAtLeast(1)
        val bands = (0 until BAND_COUNT).map { b ->
            val start = b * chunkSize
            val end = minOf(pcm.size, start + chunkSize)
            var energy = 0.0
            for (i in start until end) energy += abs(pcm[i].toDouble())
            (energy / (end - start).coerceAtLeast(1)).toFloat()
        }
        val maxBand = bands.maxOrNull()?.takeIf { it > 1f } ?: 1f
        val normalizedBands = bands.map { it / maxBand }

        return VoiceSampleMetrics(
            avgPitchHz = pitchHz,
            avgZcr = zcr,
            spectralBands = normalizedBands,
            rmsEnergy = rms
        )
    }

    fun mergeOwnerBaseline(
        samples: List<VoiceSampleMetrics>,
        calibratedActionCount: Int
    ): OwnerVoiceBaseline {
        if (samples.isEmpty()) return OwnerVoiceBaseline()
        val avgPitch = samples.map { it.avgPitchHz }.average().toFloat()
        val avgZcr = samples.map { it.avgZcr }.average().toFloat()
        val avgBands = (0 until BAND_COUNT).map { idx ->
            samples.map { it.spectralBands.getOrElse(idx) { 0f } }.average().toFloat()
        }
        return OwnerVoiceBaseline(
            calibratedAtMillis = System.currentTimeMillis(),
            avgPitchHz = avgPitch,
            avgZcr = avgZcr,
            spectralProfile = avgBands,
            calibratedActionCount = calibratedActionCount
        )
    }

    fun matchesOwnerBaseline(baseline: OwnerVoiceBaseline, sample: VoiceSampleMetrics): Boolean {
        if (!baseline.isCalibrated || !sample.hasVoiceActivity) return true
        val spectralSim = CustomerSimilarityGuard.cosineSimilarity(baseline.spectralProfile, sample.spectralBands)
        val pitchDiff = if (baseline.avgPitchHz > 50f && sample.avgPitchHz > 50f) {
            abs(baseline.avgPitchHz - sample.avgPitchHz) / baseline.avgPitchHz
        } else 0f
        return spectralSim >= 0.55 && pitchDiff <= 0.55f
    }

    private fun estimatePitchHz(pcm: ShortArray): Float {
        val windowLen = minOf(pcm.size, 2048)
        val minLag = SAMPLE_RATE / 350 // ~45
        val maxLag = SAMPLE_RATE / 75  // ~213
        if (windowLen <= maxLag + 1) return 150f

        var bestLag = minLag
        var bestCorr = Double.NEGATIVE_INFINITY
        for (lag in minLag..maxLag) {
            var corr = 0.0
            for (i in 0 until (windowLen - lag) step 2) {
                corr += pcm[i].toDouble() * pcm[i + lag].toDouble()
            }
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        return if (bestLag > 0) SAMPLE_RATE.toFloat() / bestLag.toFloat() else 150f
    }
}
