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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import com.example.BuildConfig
import com.example.data.model.AccountBalanceSummary
import com.example.data.model.CashJournalType
import com.example.data.model.DeviceAccess
import com.example.data.model.DeviceRole
import com.example.data.model.StaffMember
import com.example.data.model.StaffMemberStatus
import com.example.domain.AccountBalanceCalculator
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
import com.example.ui.screens.ledger.CashJournalEntryDialog
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceAccessScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    embedded: Boolean = false
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val adaptive = LocalAdaptiveLayout.current
    val accessState by appViewModel.deviceAccessState.collectAsStateWithLifecycle()
    val devices by appViewModel.registeredDevices.collectAsStateWithLifecycle()
    val staffMembers by appViewModel.staffMembers.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val financialSummary by appViewModel.financialSummary.collectAsStateWithLifecycle()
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
    var pendingDeleteStaff by remember { mutableStateOf<StaffMember?>(null) }
    var topUpStaffWalletAccountId by remember { mutableStateOf<String?>(null) }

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
        contentWindowInsets = if (embedded) WindowInsets(0, 0, 0, 0) else screenScaffoldInsets(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (!embedded) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Akses & Perangkat",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "PIN Admin & Akses Karyawan Email Pribadi",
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

                            if (appViewModel.currentUserEmail.isNotBlank()) {
                                HorizontalDivider(color = accent.copy(alpha = 0.25f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Email Admin untuk Pairing Karyawan",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = appViewModel.currentUserEmail,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(appViewModel.currentUserEmail))
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Email Admin disalin untuk pairing karyawan.")
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("copy_admin_email_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Salin Email Admin",
                                            tint = accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Section Header: Email-Linked Staff Accounts (Primary Dual-Auth Mode)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "KARYAWAN EMAIL PRIBADI (${staffMembers.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Karyawan login memakai akun Google sendiri lalu menautkan Email Admin & PIN di atas. Atur izin Nota Eceran atau cabut akses kapan saja.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (staffMembers.isEmpty()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada karyawan yang menautkan email pribadinya. Pastikan PIN Admin sudah aktif, lalu di HP Karyawan login Google sendiri dan pilih \"Untuk Karyawan\" untuk memasukkan Email Admin & PIN Admin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(staffMembers, key = { "staff_${it.staffUid}" }) { member ->
                        val staffLabel = member.deviceName.ifBlank { member.staffEmail.ifBlank { "Karyawan" } }
                        val staffWallet = AccountBalanceCalculator.findStaffEceranAccount(
                            accounts = multiAccountSnapshot.allAccountSummaries,
                            staffIdOrDeviceId = member.staffUid,
                            staffName = staffLabel
                        )
                        StaffMemberAccessCard(
                            member = member,
                            eceranWallet = staffWallet,
                            onToggleAllowEceran = { allowed ->
                                appViewModel.updateStaffMemberAccess(
                                    member = member,
                                    status = member.resolvedStatus(),
                                    allowEceran = allowed
                                )
                            },
                            onToggleEceranWallet = { enabled ->
                                appViewModel.toggleStaffEceranWallet(
                                    staffId = member.staffUid,
                                    staffName = staffLabel,
                                    enabled = enabled
                                )
                            },
                            onTopUpEceranWallet = {
                                topUpStaffWalletAccountId = staffWallet?.account?.id
                            },
                            onToggleActive = { activeNow ->
                                appViewModel.updateStaffMemberAccess(
                                    member = member,
                                    status = if (activeNow) StaffMemberStatus.ACTIVE else StaffMemberStatus.REVOKED,
                                    allowEceran = member.allowEceran
                                )
                            },
                            onDeleteClick = { pendingDeleteStaff = member }
                        )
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

                // Single-login shared-email staff locking has been removed:
                // all staff must sign in with their own Google email and pair via Admin Email + Admin PIN.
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

    val deleteStaffTarget = pendingDeleteStaff
    if (deleteStaffTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteStaff = null },
            title = { Text("Hapus Karyawan dari Tim?") },
            text = {
                Text(
                    "Karyawan \"${deleteStaffTarget.deviceName.ifBlank { deleteStaffTarget.staffEmail }}\" akan dihapus dan langsung terkunci dari gudang Anda."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        appViewModel.deleteStaffMember(deleteStaffTarget)
                        pendingDeleteStaff = null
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
                TextButton(onClick = { pendingDeleteStaff = null }) {
                    Text("Batal")
                }
            }
        )
    }

    val topUpTargetId = topUpStaffWalletAccountId
    if (topUpTargetId != null) {
        CashJournalEntryDialog(
            initialType = CashJournalType.ACCOUNT_TRANSFER,
            initialFromAccountId = multiAccountSnapshot.defaultCashAccount?.account?.id,
            initialToAccountId = topUpTargetId,
            currentCashBalance = financialSummary.currentCashBalance,
            currentBankBalance = financialSummary.currentBankBalance,
            accountSnapshot = multiAccountSnapshot,
            onDismiss = { topUpStaffWalletAccountId = null },
            onSave = { entry ->
                appViewModel.saveCashJournal(entry)
                topUpStaffWalletAccountId = null
            }
        )
    }
}

@Composable
private fun StaffMemberAccessCard(
    member: StaffMember,
    eceranWallet: AccountBalanceSummary?,
    onToggleAllowEceran: (Boolean) -> Unit,
    onToggleEceranWallet: (Boolean) -> Unit,
    onTopUpEceranWallet: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDeleteClick: () -> Unit
) {
    val active = member.activeMember
    val accent = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.45f), MaterialTheme.shapes.large)
            .testTag("staff_member_card_${member.staffUid}")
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
                            imageVector = if (active) Icons.Filled.Person else Icons.Filled.Block,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = member.deviceName.ifBlank { "HP Karyawan" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = member.staffEmail.ifBlank { member.staffUid.take(12) },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (active) "AKTIF" else "DICABUT",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Izinkan Nota Eceran",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (member.allowEceran) "Karyawan bisa input Eceran, Nota 30 & Nota 300" else "Khusus Nota 30 & Nota 300 (Eceran disembunyikan)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = member.allowEceran,
                    onCheckedChange = onToggleAllowEceran,
                    modifier = Modifier.testTag("staff_allow_eceran_switch_${member.staffUid}")
                )
            }

            if (active || eceranWallet != null) {
                StaffEceranWalletSection(
                    tagSuffix = "staff_${member.staffUid}",
                    wallet = eceranWallet,
                    onToggleWallet = onToggleEceranWallet,
                    onTopUpClick = onTopUpEceranWallet
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onToggleActive(!active) },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("staff_toggle_active_${member.staffUid}")
                ) {
                    Text(
                        text = if (active) "Cabut Akses" else "Aktifkan Kembali",
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("staff_delete_${member.staffUid}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Hapus Karyawan",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceAccessCard(
    device: DeviceAccess,
    isCurrentDevice: Boolean,
    hasAdminPin: Boolean,
    eceranWallet: AccountBalanceSummary?,
    onToggleRole: (DeviceRole) -> Unit,
    onToggleAllowEceran: (Boolean) -> Unit,
    onToggleEceranWallet: (Boolean) -> Unit,
    onTopUpEceranWallet: () -> Unit,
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

                if (role.isStaff) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Izinkan Nota Eceran",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (device.allowEceran) "Tampil Eceran, Nota 30 & 300" else "Sembunyikan Eceran (khusus Nota 30 & 300)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = device.allowEceran,
                            onCheckedChange = onToggleAllowEceran,
                            modifier = Modifier.testTag("device_allow_eceran_switch_${device.deviceId}")
                        )
                    }

                    StaffEceranWalletSection(
                        tagSuffix = "device_${device.deviceId}",
                        wallet = eceranWallet,
                        onToggleWallet = onToggleEceranWallet,
                        onTopUpClick = onTopUpEceranWallet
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
private fun StaffEceranWalletSection(
    tagSuffix: String,
    wallet: AccountBalanceSummary?,
    onToggleWallet: (Boolean) -> Unit,
    onTopUpClick: () -> Unit
) {
    val enabled = wallet != null
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kas Eceran Karyawan (Opsional)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (enabled) {
                        "Aktif khusus karyawan ini — otomatis terpotong saat review nota eceran"
                    } else {
                        "Aktifkan jika ingin memantau uang pegangan beli eceran karyawan ini"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggleWallet,
                modifier = Modifier.testTag("staff_eceran_wallet_switch_$tagSuffix")
            )
        }

        if (wallet != null) {
            val balanceColor = if (wallet.currentBalance < 0.0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.tertiary
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = balanceColor.copy(alpha = 0.11f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, balanceColor.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
                    .testTag("staff_eceran_wallet_summary_$tagSuffix")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = "Saldo Kas Eceran",
                        tint = balanceColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = wallet.account.displayTitle(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = Formatters.formatRupiah(wallet.currentBalance),
                            style = TabularNumericStyle.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = balanceColor
                        )
                    }
                    OutlinedButton(
                        onClick = onTopUpClick,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("staff_eceran_wallet_topup_$tagSuffix")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Isi Saldo",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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
