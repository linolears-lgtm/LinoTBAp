package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import com.example.BuildConfig
import com.example.data.model.DeviceAccess
import com.example.data.model.DeviceRole
import com.example.domain.Formatters
import com.example.ui.components.ForgotAdminPinResetDialog
import com.example.ui.components.KeyboardAwareFormDialog
import com.example.ui.components.PlayUpdateCheckDialog
import com.example.ui.components.PlayUpdateStatusBanner
import com.example.ui.components.PlayUpdateUiState
import com.example.ui.components.SetAdminPinDialog
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.components.rememberPlayInAppUpdateController
import com.example.ui.components.scaffoldImeContentPadding
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceAccessScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val accessState by appViewModel.deviceAccessState.collectAsStateWithLifecycle()
    val devices by appViewModel.registeredDevices.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()
    val playUpdateController = rememberPlayInAppUpdateController()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showPinDialog by remember { mutableStateOf(false) }
    var showForgotPinDialog by remember { mutableStateOf(false) }
    var showUpdateCheckDialog by remember { mutableStateOf(false) }
    var pendingLockCurrentRole by remember { mutableStateOf<DeviceRole?>(null) }
    var pendingRenameDevice by remember { mutableStateOf<DeviceAccess?>(null) }
    var pendingDeleteDevice by remember { mutableStateOf<DeviceAccess?>(null) }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            appViewModel.clearStatusBanner()
        }
    }

    val sortedDevices = remember(devices, accessState.currentDeviceId) {
        devices.sortedWith(
            compareByDescending<DeviceAccess> { it.deviceId == accessState.currentDeviceId }
                .thenByDescending { it.lastActiveMillis }
        )
    }

    Scaffold(
        contentWindowInsets = screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Akses & Perangkat",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Single Auth • Multi-Level Admin & Karyawan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                navigationIcon = {
                    if (!adaptive.isNavigationRailVisible) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("devices_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .scaffoldImeContentPadding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = adaptive.maxContentWidth),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // PIN Admin Security Card
                item {
                    val hasPin = accessState.hasAdminPin
                    val accent = if (hasPin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = accent.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, accent.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = accent.copy(alpha = 0.2f),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (hasPin) Icons.Filled.VerifiedUser else Icons.Filled.Security,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasPin) "PIN Admin Aktif" else "PIN Admin Belum Diatur",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = accent
                                    )
                                    Text(
                                        text = if (hasPin) {
                                            "Perangkat baru yang login akun Google ini otomatis terkunci Mode Karyawan (Eceran, Nota 30 & 300)."
                                        } else {
                                            "Buat PIN Admin dulu agar HP/tablet karyawan bisa dikunci khusus Eceran, Nota 30 & Nota 300."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { showPinDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("manage_admin_pin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Password,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (hasPin) "Ubah PIN Admin" else "Buat PIN Admin",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Pembaruan Aplikasi (Google Play Store) Card
                item {
                    val updateState = playUpdateController.state
                    val isHighlight = updateState is PlayUpdateUiState.Downloaded ||
                        updateState is PlayUpdateUiState.UpdateAvailable
                    val updateAccent = if (isHighlight) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.tertiary
                    }
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (isHighlight) updateAccent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                                shape = MaterialTheme.shapes.large
                            )
                            .testTag("device_app_update_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = updateAccent.copy(alpha = 0.18f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.SystemUpdate,
                                            contentDescription = "Pembaruan Google Play",
                                            tint = updateAccent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Pembaruan Aplikasi (Google Play)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Versi terpasang: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            PlayUpdateStatusBanner(
                                state = updateState,
                                onCompleteUpdate = { playUpdateController.completeFlexibleUpdate() }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        showUpdateCheckDialog = true
                                        playUpdateController.checkForUpdateAndPrompt()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("device_check_update_button")
                                ) {
                                    Text(
                                        text = "Cek Pembaruan",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { playUpdateController.openPlayStore() },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("device_open_play_store_button")
                                ) {
                                    Text(
                                        text = "Play Store",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick Lock Current Device Card
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Kunci Perangkat Ini untuk Karyawan",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mode Karyawan hanya mengakses Nota Eceran, Draf Nota 30, dan Draf Nota 300. Seluruh input masuk antrean Review Karyawan untuk diperiksa 1-per-1 oleh Admin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!accessState.hasAdminPin) {
                                OutlinedButton(
                                    onClick = { showPinDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("lock_current_device_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Buat PIN Admin untuk Mulai Mengunci",
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { pendingLockCurrentRole = DeviceRole.STAFF_NOTA_30_300 },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("lock_current_device_nota30_300_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Kunci ke Mode Karyawan (Eceran, Nota 30 & 300)",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Section Header: Registered Devices
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PERANGKAT TERDAFTAR (${sortedDevices.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Ubah peran HP karyawan secara jarak jauh (real-time) dari HP Admin ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (sortedDevices.isEmpty()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada perangkat lain yang terdaftar. Install aplikasi di HP karyawan lalu login dengan akun Google yang sama.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else if (adaptive.useTwoColumnCards) {
                    items(
                        items = sortedDevices.chunked(2),
                        key = { pair -> pair.joinToString("_") { it.deviceId } }
                    ) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            pair.forEach { device ->
                                val isCurrent = device.deviceId == accessState.currentDeviceId
                                Box(modifier = Modifier.weight(1f)) {
                                    DeviceAccessCard(
                                        device = device,
                                        isCurrentDevice = isCurrent,
                                        hasAdminPin = accessState.hasAdminPin,
                                        onToggleRole = { targetRole ->
                                            if (isCurrent && targetRole.isStaff) {
                                                if (!accessState.hasAdminPin) {
                                                    showPinDialog = true
                                                } else {
                                                    pendingLockCurrentRole = targetRole
                                                }
                                            } else {
                                                appViewModel.updateDeviceRole(
                                                    device = device,
                                                    newRole = targetRole,
                                                    onError = { err ->
                                                        scope.launch { snackbarHostState.showSnackbar(err) }
                                                    }
                                                )
                                            }
                                        },
                                        onRenameClick = { pendingRenameDevice = device },
                                        onDeleteClick = { pendingDeleteDevice = device }
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(
                        items = sortedDevices,
                        key = { it.deviceId }
                    ) { device ->
                        val isCurrent = device.deviceId == accessState.currentDeviceId
                        DeviceAccessCard(
                            device = device,
                            isCurrentDevice = isCurrent,
                            hasAdminPin = accessState.hasAdminPin,
                            onToggleRole = { targetRole ->
                                if (isCurrent && targetRole.isStaff) {
                                    if (!accessState.hasAdminPin) {
                                        showPinDialog = true
                                    } else {
                                        pendingLockCurrentRole = targetRole
                                    }
                                } else {
                                    appViewModel.updateDeviceRole(
                                        device = device,
                                        newRole = targetRole,
                                        onError = { err ->
                                            scope.launch { snackbarHostState.showSnackbar(err) }
                                        }
                                    )
                                }
                            },
                            onRenameClick = { pendingRenameDevice = device },
                            onDeleteClick = { pendingDeleteDevice = device }
                        )
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        SetAdminPinDialog(
            hasExistingPin = accessState.hasAdminPin,
            onDismiss = { showPinDialog = false },
            onSavePin = { oldPin, newPin, onSuccess, onError ->
                appViewModel.setOrUpdateAdminPin(
                    newPin = newPin,
                    currentPinIfRequired = oldPin,
                    onSuccess = onSuccess,
                    onError = onError
                )
            },
            onForgotPinClick = if (accessState.hasAdminPin) {
                {
                    showPinDialog = false
                    showForgotPinDialog = true
                }
            } else {
                null
            }
        )
    }

    if (showForgotPinDialog) {
        ForgotAdminPinResetDialog(
            appViewModel = appViewModel,
            onDismiss = { showForgotPinDialog = false },
            onResetSuccess = { showForgotPinDialog = false }
        )
    }

    if (showUpdateCheckDialog) {
        PlayUpdateCheckDialog(
            state = playUpdateController.state,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
            onCheckNow = { playUpdateController.checkForUpdateAndPrompt() },
            onCompleteUpdate = { playUpdateController.completeFlexibleUpdate() },
            onOpenPlayStore = { playUpdateController.openPlayStore() },
            onDismiss = {
                showUpdateCheckDialog = false
                playUpdateController.resetStatus()
            }
        )
    }

    val targetLockRole = pendingLockCurrentRole
    if (targetLockRole != null) {
        val roleDesc = "Perangkat ini akan langsung berpindah ke Mode Karyawan (Nota Eceran, Draf Nota 30, Draf Nota 300 & Riwayat Hari Ini). Seluruh input akan masuk antrean Review Karyawan di Admin. Anda bisa membuka kembali Mode Admin kapan saja dengan PIN Admin."
        AlertDialog(
            onDismissRequest = { pendingLockCurrentRole = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            },
            title = { Text("Kunci ke Mode Karyawan?") },
            text = { Text(roleDesc) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingLockCurrentRole = null
                        appViewModel.lockCurrentDeviceToStaff(
                            targetRole = targetLockRole,
                            onError = { err ->
                                scope.launch { snackbarHostState.showSnackbar(err) }
                            }
                        )
                    },
                    modifier = Modifier.testTag("confirm_lock_current_device_button")
                ) {
                    Text("Ya, Kunci Sekarang", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLockCurrentRole = null }) {
                    Text("Batal")
                }
            }
        )
    }

    val renameTarget = pendingRenameDevice
    if (renameTarget != null) {
        RenameDeviceDialog(
            currentName = renameTarget.deviceName,
            onDismiss = { pendingRenameDevice = null },
            onSave = { updatedName ->
                appViewModel.renameDevice(
                    device = renameTarget,
                    newName = updatedName,
                    onComplete = { pendingRenameDevice = null }
                )
            }
        )
    }

    val deleteTarget = pendingDeleteDevice
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteDevice = null },
            title = { Text("Hapus Perangkat dari Daftar?") },
            text = {
                Text(
                    "Perangkat \"${deleteTarget.deviceName}\" akan dihapus dari daftar. Jika perangkat tersebut masih login dengan akun Google yang sama saat PIN Admin aktif, ia akan otomatis terdaftar kembali sebagai Mode Karyawan."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteDeviceRecord(deleteTarget)
                        pendingDeleteDevice = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDevice = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun DeviceAccessCard(
    device: DeviceAccess,
    isCurrentDevice: Boolean,
    hasAdminPin: Boolean,
    onToggleRole: (DeviceRole) -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val role = device.resolvedRole()
    val isStaff = role.isStaff
    val accent = when (role) {
        DeviceRole.ADMIN -> MaterialTheme.colorScheme.primary
        DeviceRole.STAFF_NOTA_30 -> MaterialTheme.colorScheme.secondary
        DeviceRole.STAFF_NOTA_30_300 -> MaterialTheme.colorScheme.tertiary
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isCurrentDevice) accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.large
            )
            .testTag("device_access_card_${device.deviceId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.18f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isStaff) Icons.Filled.PhoneAndroid else Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = device.deviceName.ifBlank { "Perangkat Android" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isCurrentDevice) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "HP Ini",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = role.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        if (device.lastActiveMillis > 0L) {
                            Text(
                                text = Formatters.formatDateTime(device.lastActiveMillis),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "LEVEL AKSES PERANGKAT",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = role == DeviceRole.ADMIN,
                        onClick = { if (role != DeviceRole.ADMIN) onToggleRole(DeviceRole.ADMIN) },
                        label = { Text("Admin (Penuh)", fontSize = 12.sp, maxLines = 1) },
                        leadingIcon = if (role == DeviceRole.ADMIN) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.LockOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("role_chip_admin_${device.deviceId}")
                    )
                    FilterChip(
                        selected = role.isStaff,
                        enabled = hasAdminPin || !isCurrentDevice,
                        onClick = {
                            if (!role.isStaff) onToggleRole(DeviceRole.STAFF_NOTA_30_300)
                        },
                        label = { Text("Karyawan", fontSize = 12.sp, maxLines = 1) },
                        leadingIcon = if (role.isStaff) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("role_chip_nota30_300_${device.deviceId}")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = onRenameClick,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Ubah Nama Perangkat",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (!isCurrentDevice) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Hapus Perangkat",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenameDeviceDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = "Ubah Nama Perangkat",
        actions = {
            TextButton(onClick = onDismiss) { Text("Batal") }
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = { onSave(name.trim()) },
                modifier = Modifier.testTag("save_rename_device_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(80) },
            label = { Text("Label Perangkat (mis. HP Timbangan 1)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus()
                .testTag("rename_device_input")
        )
    }
}
