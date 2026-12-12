package com.example.ui.screens.customers

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.domain.CustomerSimilarityGuard
import com.example.domain.SimilarityMatchWarning
import com.example.voice.AcousticVoiceProfiler
import kotlinx.coroutines.launch

/**
 * Module 4 Customer Voice Calibration ("Rekam Panggilan Suara Nasabah") & Similarity Guard UI.
 * Strictly enforced as REQUIRED only when Voice Assistant is enabled; optional when Voice is off.
 */
@Composable
fun CustomerVoiceCalibrationSection(
    isVoiceFeatureEnabled: Boolean,
    voiceAlias: String,
    voiceSignature: String,
    similarityWarning: SimilarityMatchWarning?,
    onVoiceAliasChange: (String) -> Unit,
    onVoiceSignatureCaptured: (String) -> Unit,
    testTagPrefix: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    var isRecording by remember { mutableStateOf(false) }
    var recordMessage by remember { mutableStateOf<String?>(null) }

    val startRecording: () -> Unit = {
        scope.launch {
            isRecording = true
            recordMessage = "Merekam pelafalan panggilan nasabah (1.6 detik)..."
            val res = AcousticVoiceProfiler.recordSample(1600L)
            isRecording = false
            res.onSuccess { metrics ->
                val encoded = CustomerSimilarityGuard.encodeAcousticSignature(metrics.spectralBands)
                onVoiceSignatureCaptured(encoded)
                recordMessage = "Panggilan suara nasabah berhasil direkam."
            }.onFailure { err ->
                recordMessage = err.message ?: "Gagal merekam suara. Coba lagi."
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording()
        else recordMessage = "Izin mikrofon diperlukan untuk merekam panggilan suara nasabah."
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = cs.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (similarityWarning != null) cs.error else cs.outlineVariant.copy(alpha = 0.8f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isVoiceFeatureEnabled) {
                        "KALIBRASI SUARA NASABAH (WAJIB — MODE SUARA AKTIF)"
                    } else {
                        "PANGGILAN SUARA NASABAH (OPSIONAL)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isVoiceFeatureEnabled) cs.primary else cs.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedTextField(
                value = voiceAlias,
                onValueChange = { onVoiceAliasChange(it.take(100)) },
                label = { Text("Nama Panggilan Pembeda (Contoh: Pak Budi Bengkel)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_voice_alias_input")
            )

            Button(
                enabled = !isRecording,
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) startRecording()
                    else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_record_voice_callout_btn")
            ) {
                Icon(
                    imageVector = if (voiceSignature.isNotBlank()) Icons.Filled.CheckCircle else Icons.Filled.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        isRecording -> "Sedang Merekam..."
                        voiceSignature.isNotBlank() -> "Rekam Ulang Panggilan Suara (Sudah Tersimpan)"
                        else -> "Rekam Panggilan Suara Nasabah"
                    }
                )
            }

            recordMessage?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = cs.primary)
            }

            if (similarityWarning != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Peringatan Kemiripan Nama",
                            tint = cs.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = similarityWarning.message,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = cs.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}
