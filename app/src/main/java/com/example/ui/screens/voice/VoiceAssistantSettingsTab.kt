package com.example.ui.screens.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.VoiceTeachingRule
import com.example.domain.VoiceActionRegistry
import com.example.util.SecureKeyStore
import com.example.voice.AcousticVoiceProfiler
import com.example.voice.ByokGeminiVoiceClient
import com.example.voice.VoiceSampleMetrics
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Dedicated Settings Tab: "Asisten AI & Suara" (Module 4)
 * - Part A: BYOK Gemini 2.5 Flash API Key (Android Keystore AES-256-GCM encrypted) + Test & Save
 * - Part B: Auto-Scan UI Action Lockout Table + Guided Owner Voice Calibration (AudioRecord)
 * - Part C: Mode Mengajar (Custom Voice Teaching Rules CRUD)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantSettingsTab(
    secureKeyStore: SecureKeyStore,
    onVoiceEnabledChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apiKeyInput by remember { mutableStateOf(secureKeyStore.getGeminiApiKey()) }
    var showApiKey by remember { mutableStateOf(false) }
    var isKeyConnected by remember { mutableStateOf(secureKeyStore.isGeminiKeyValidated()) }
    var isKeySavedOffline by remember { mutableStateOf(secureKeyStore.isGeminiKeySavedOffline()) }
    var isTestingKey by remember { mutableStateOf(false) }
    var isRefreshingModels by remember { mutableStateOf(false) }
    var selectedModel by remember { mutableStateOf(secureKeyStore.getSelectedGeminiModel()) }
    var availableModels by remember { mutableStateOf(secureKeyStore.getDiscoveredGeminiModels()) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var keyStatusMessage by remember {
        mutableStateOf(
            when {
                secureKeyStore.isGeminiKeyValidated() -> {
                    val active = secureKeyStore.getSelectedGeminiModel().ifBlank { "Auto-Detect saat perintah suara" }
                    "Status: Terhubung | Model Otomatis: $active"
                }
                secureKeyStore.isGeminiKeySavedOffline() -> {
                    "Status: Tersimpan Offline (Belum Dites). Fitur Kalibrasi Suara siap digunakan; tekan 'Tes & Simpan API Key' saat sinyal stabil untuk membuka Asisten Suara Hands-Free."
                }
                else -> {
                    "Belum dikonfigurasi. Masukkan Gemini API Key (format AQ. atau AIza) dari Google AI Studio."
                }
            }
        )
    }
    var isVoiceFeatureEnabled by remember { mutableStateOf(secureKeyStore.isVoiceAssistantEnabled()) }

    var lockedActionIds by remember { mutableStateOf(secureKeyStore.getLockedActionIds()) }
    var ownerBaseline by remember { mutableStateOf(secureKeyStore.getOwnerVoiceBaseline()) }
    var teachingRules by remember { mutableStateOf(secureKeyStore.getTeachingRules()) }

    var showCalibrationDialog by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            showCalibrationDialog = true
        }
    }

    val groupedActions = remember { VoiceActionRegistry.allActions.groupBy { it.moduleName } }
    val activeCalibrationActions = remember(lockedActionIds) {
        VoiceActionRegistry.activeActionsForCalibration(lockedActionIds)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // =========================================================================
        // PART A: BYOK GEMINI API KEY (ENCRYPTED IN ANDROID KEYSTORE)
        // =========================================================================
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Bagian A: Gemini API Key (BYOK)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Terenkripsi lokal di Android Keystore (AES-256)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isKeyConnected) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.testTag("byok_status_badge_active")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Aktif", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else if (isKeySavedOffline) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.testTag("byok_status_badge_offline")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Tersimpan Offline", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("Masukkan Gemini API Key Anda") },
                        placeholder = { Text("AQ... atau AIzaSy...") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Tampilkan / Sembunyikan Key"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("byok_gemini_key_input")
                    )

                    Text(
                        text = keyStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isKeyConnected || isKeySavedOffline) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            isKeyConnected -> MaterialTheme.colorScheme.primary
                            isKeySavedOffline -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("byok_gemini_status_text")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isTestingKey && !isRefreshingModels && apiKeyInput.trim().isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    val cleanKey = apiKeyInput.trim()
                                    isTestingKey = true
                                    keyStatusMessage = "Mendeteksi model Gemini aktif & menguji koneksi (maks. 45 detik)..."
                                    val res = ByokGeminiVoiceClient.testApiKey(cleanKey)
                                    isTestingKey = false
                                    if (res.valid) {
                                        apiKeyInput = cleanKey
                                        secureKeyStore.saveGeminiApiKey(cleanKey, validated = true)
                                        if (res.detectedModel.isNotBlank()) {
                                            secureKeyStore.saveSelectedGeminiModel(res.detectedModel)
                                            selectedModel = res.detectedModel
                                        }
                                        if (res.availableModels.isNotEmpty()) {
                                            secureKeyStore.saveDiscoveredGeminiModels(res.availableModels)
                                            availableModels = res.availableModels
                                        }
                                        isKeyConnected = true
                                        isKeySavedOffline = false
                                        keyStatusMessage = res.message
                                    } else {
                                        isKeyConnected = false
                                        isKeySavedOffline = secureKeyStore.isGeminiKeySavedOffline()
                                        keyStatusMessage = "${res.message} Jika sinyal sedang lambat, gunakan tombol 'Simpan Langsung' di bawah."
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("byok_test_save_key_btn")
                        ) {
                            if (isTestingKey) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Mendeteksi...")
                            } else {
                                Text("Tes & Simpan API Key")
                            }
                        }

                        if (isKeyConnected || isKeySavedOffline || apiKeyInput.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    secureKeyStore.clearGeminiApiKey()
                                    apiKeyInput = ""
                                    selectedModel = ""
                                    availableModels = emptyList()
                                    isKeyConnected = false
                                    isKeySavedOffline = false
                                    isVoiceFeatureEnabled = false
                                    onVoiceEnabledChanged(false)
                                    keyStatusMessage = "API Key dihapus. Fitur Suara dinonaktifkan."
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("byok_clear_key_btn")
                            ) {
                                Text("Hapus")
                            }
                        }
                    }

                    OutlinedButton(
                        enabled = !isTestingKey && !isRefreshingModels && apiKeyInput.trim().isNotEmpty(),
                        onClick = {
                            val cleanKey = apiKeyInput.trim()
                            if (!ByokGeminiVoiceClient.isAcceptableApiKeyFormat(cleanKey)) {
                                keyStatusMessage = "Format API Key tidak valid (kosong, terlalu pendek, atau mengandung spasi)."
                            } else {
                                secureKeyStore.saveGeminiApiKeyOffline(cleanKey)
                                apiKeyInput = cleanKey
                                selectedModel = ""
                                availableModels = emptyList()
                                isKeyConnected = false
                                isKeySavedOffline = true
                                isVoiceFeatureEnabled = false
                                onVoiceEnabledChanged(false)
                                keyStatusMessage = "Status: Tersimpan Offline (Belum Dites). Kunci tersimpan terenkripsi & fitur Kalibrasi Suara siap digunakan. Tekan 'Tes & Simpan API Key' saat sinyal stabil untuk membuka Asisten Suara Hands-Free."
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("byok_save_offline_key_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Simpan Langsung (Tanpa Tes / Offline)")
                    }

                    Text(
                        text = "Jika sinyal seluler sedang sangat lambat, pilih 'Simpan Langsung' agar kunci AQ. atau AIza tetap tersimpan dan kalibrasi suara dapat langsung dipakai.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Auto-Discovery Model Selector & Refresh Button
                    if (isKeyConnected) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExposedDropdownMenuBox(
                                expanded = modelDropdownExpanded,
                                onExpandedChange = {
                                    if (availableModels.isNotEmpty()) {
                                        modelDropdownExpanded = !modelDropdownExpanded
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = selectedModel.ifBlank { "Otomatis (Flash Terbaru)" },
                                    onValueChange = {},
                                    readOnly = true,
                                    singleLine = true,
                                    label = { Text("Model Gemini Aktif (Auto-Detect)") },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelDropdownExpanded)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, availableModels.isNotEmpty())
                                        .testTag("byok_model_dropdown")
                                )
                                ExposedDropdownMenu(
                                    expanded = modelDropdownExpanded,
                                    onDismissRequest = { modelDropdownExpanded = false }
                                ) {
                                    availableModels.forEach { modelOption ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = modelOption,
                                                    fontWeight = if (modelOption == selectedModel) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                selectedModel = modelOption
                                                secureKeyStore.saveSelectedGeminiModel(modelOption)
                                                keyStatusMessage = "Status: Terhubung | Model Terpilih: $modelOption"
                                                modelDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                enabled = !isRefreshingModels && !isTestingKey && apiKeyInput.trim().isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        isRefreshingModels = true
                                        val res = ByokGeminiVoiceClient.testApiKey(apiKeyInput)
                                        isRefreshingModels = false
                                        if (res.valid) {
                                            if (res.detectedModel.isNotBlank()) {
                                                selectedModel = res.detectedModel
                                                secureKeyStore.saveSelectedGeminiModel(res.detectedModel)
                                            }
                                            if (res.availableModels.isNotEmpty()) {
                                                availableModels = res.availableModels
                                                secureKeyStore.saveDiscoveredGeminiModels(res.availableModels)
                                            }
                                            keyStatusMessage = "Daftar model diperbarui (${res.availableModels.size} model) • Aktif: ${res.detectedModel}"
                                        } else {
                                            keyStatusMessage = res.message
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                modifier = Modifier.testTag("byok_refresh_models_btn")
                            ) {
                                if (isRefreshingModels) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Daftar Model", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Text(
                            text = "Jika suatu saat model lama dipensiunkan Google (error 404), aplikasi otomatis mencari model Flash terbaru di latar belakang.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Aktifkan Fitur Asisten Suara Hands-Free", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (isKeySavedOffline && !isKeyConnected) {
                                    "Terkunci hingga 'Tes & Simpan API Key' berhasil online. Fitur Kalibrasi Suara di Bagian B tetap bisa dipakai."
                                } else {
                                    "Saat aktif, perekaman panggilan suara nasabah baru akan diwajibkan untuk mencegah salah rekam."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isVoiceFeatureEnabled,
                            enabled = isKeyConnected,
                            onCheckedChange = { enabled ->
                                isVoiceFeatureEnabled = enabled
                                secureKeyStore.setVoiceAssistantEnabled(enabled)
                                onVoiceEnabledChanged(enabled)
                            },
                            modifier = Modifier.testTag("voice_feature_master_switch")
                        )
                    }
                }
            }
        }

        // =========================================================================
        // PART B: AUTO-SCAN FEATURE LOCKOUT & GUIDED OWNER VOICE CALIBRATION
        // =========================================================================
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Bagian B: Kunci Fitur & Kalibrasi Suara Pemilik", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Hasil Auto-Scan ${VoiceActionRegistry.allActions.size} fungsi UI • Aktif untuk suara: ${activeCalibrationActions.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (ownerBaseline.isCalibrated) {
                                    "Suara Pemilik Terkalibrasi (${ownerBaseline.calibratedActionCount} perintah aktif • Pitch ${ownerBaseline.avgPitchHz.toInt()} Hz)"
                                } else {
                                    "Suara Pemilik belum dikalibrasi. Hanya perintah yang TIDAK dikunci yang akan direkam."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Button(
                                enabled = activeCalibrationActions.isNotEmpty(),
                                onClick = {
                                    if (hasMicPermission) {
                                        showCalibrationDialog = true
                                    } else {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("start_voice_calibration_btn")
                            ) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Mulai Kalibrasi Suara Pemilik (${activeCalibrationActions.size} Perintah)")
                            }
                        }
                    }

                    // Auto-Scan UI Action Lockout Table grouped by module
                    groupedActions.forEach { (moduleName, actions) ->
                        Text(
                            text = "Modul $moduleName",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        actions.forEach { action ->
                            val isLocked = lockedActionIds.contains(action.actionId)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(action.displayTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = if (isLocked) "Dikunci (Suara Ditolak)" else "Aktif • \"${action.samplePhrase}\"",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isLocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = !isLocked,
                                    onCheckedChange = { allowVoice ->
                                        secureKeyStore.setActionLocked(action.actionId, locked = !allowVoice)
                                        lockedActionIds = secureKeyStore.getLockedActionIds()
                                    },
                                    modifier = Modifier.testTag("voice_lock_switch_${action.actionId}")
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }

        // =========================================================================
        // PART C: MODE MENGAJAR (CUSTOM VOICE TEACHING RULES)
        // =========================================================================
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Bagian C: Mode Mengajar (Aturan Kustom)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Ajarkan istilah khusus Anda agar dipahami Gemini",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { showAddRuleDialog = true },
                            modifier = Modifier.testTag("add_voice_teaching_rule_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tambah")
                        }
                    }

                    if (teachingRules.isEmpty()) {
                        Text(
                            text = "Belum ada pelajaran kustom. Contoh: \"Cek Nota Bos\" -> Buka Laporan Laba Rugi & Neraca.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        teachingRules.forEach { rule ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("\"${rule.triggerPhrase}\"", fontWeight = FontWeight.Bold)
                                        Text("-> ${rule.instructionAction}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = teachingRules.filterNot { it.id == rule.id }
                                            secureKeyStore.saveTeachingRules(updated)
                                            teachingRules = updated
                                        }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus Aturan", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Guided Owner Voice Calibration Dialog (AudioRecord on active non-locked commands)
    if (showCalibrationDialog && activeCalibrationActions.isNotEmpty()) {
        val sampleActions = remember(activeCalibrationActions) { activeCalibrationActions.take(5) }
        var stepIdx by remember { mutableIntStateOf(0) }
        var isRecording by remember { mutableStateOf(false) }
        val capturedSamples = remember { mutableStateListOf<VoiceSampleMetrics>() }
        var stepMessage by remember { mutableStateOf("Tekan tombol rekam dan ucapkan contoh kalimat di bawah dengan suara normal Anda.") }

        val currentAction = sampleActions[stepIdx.coerceIn(0, sampleActions.lastIndex)]

        AlertDialog(
            onDismissRequest = { if (!isRecording) showCalibrationDialog = false },
            title = { Text("Kalibrasi Suara Pemilik (${stepIdx + 1}/${sampleActions.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(
                        progress = { (stepIdx + 1).toFloat() / sampleActions.size.toFloat() },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(currentAction.displayTitle, fontWeight = FontWeight.Bold)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "\"${currentAction.samplePhrase}\"",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Text(stepMessage, style = MaterialTheme.typography.bodySmall)
                    Button(
                        enabled = !isRecording,
                        onClick = {
                            scope.launch {
                                isRecording = true
                                stepMessage = "Merekam suara Anda (1.8 detik)..."
                                val res = AcousticVoiceProfiler.recordSample(1800L)
                                isRecording = false
                                res.onSuccess { metrics ->
                                    capturedSamples.add(metrics)
                                    if (stepIdx < sampleActions.lastIndex) {
                                        stepIdx++
                                        stepMessage = "Berhasil direkam! Lanjut ke perintah berikutnya."
                                    } else {
                                        val baseline = AcousticVoiceProfiler.mergeOwnerBaseline(
                                            samples = capturedSamples,
                                            calibratedActionCount = activeCalibrationActions.size
                                        )
                                        secureKeyStore.saveOwnerVoiceBaseline(baseline)
                                        ownerBaseline = baseline
                                        showCalibrationDialog = false
                                    }
                                }.onFailure { err ->
                                    stepMessage = err.message ?: "Gagal merekam suara. Coba lagi."
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("record_calibration_sample_btn")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isRecording) "Sedang Merekam..." else "Rekam Suara (1.8 Detik)")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(enabled = !isRecording, onClick = { showCalibrationDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    // Add Teaching Rule Dialog
    if (showAddRuleDialog) {
        var trigger by remember { mutableStateOf("") }
        var instruction by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Rekam Pelajaran / Aturan Suara Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = trigger,
                        onValueChange = { trigger = it },
                        label = { Text("Kata Pemicu (contoh: Semen Tonasa)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = instruction,
                        onValueChange = { instruction = it },
                        label = { Text("Instruksi / Tindakan UI") },
                        placeholder = { Text("Contoh: Pilih produk Semen 50kg di Mode Toko") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = trigger.trim().isNotEmpty() && instruction.trim().isNotEmpty(),
                    onClick = {
                        val next = teachingRules + VoiceTeachingRule(
                            id = UUID.randomUUID().toString(),
                            triggerPhrase = trigger.trim(),
                            instructionAction = instruction.trim()
                        )
                        secureKeyStore.saveTeachingRules(next)
                        teachingRules = next
                        showAddRuleDialog = false
                    }
                ) { Text("Simpan Aturan") }
            },
            dismissButton = { TextButton(onClick = { showAddRuleDialog = false }) { Text("Batal") } }
        )
    }
}
