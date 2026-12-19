package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.GoogleDriveAuthHelper
import com.example.data.local.BackupJsonCodec
import com.example.data.local.FullBackupArchive
import com.example.data.local.LocalStorageStats
import com.example.domain.Formatters
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import com.example.util.BackupExportManager
import com.example.util.DriveSyncConfig
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PendingDriveAction {
    SYNC_NOW,
    RESTORE_FROM_DRIVE
}

private enum class CsvExportKind(val label: String, val filePrefix: String) {
    PURCHASES("CSV Pembelian", "pembelian"),
    SALES("CSV Penjualan", "penjualan"),
    EXPENSES("CSV Pengeluaran", "pengeluaran"),
    CASH_JOURNALS("CSV Jurnal Kas", "jurnal_kas"),
    CONTACTS("CSV Kontak & Hutang", "kontak_utang_piutang")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DataBackupScreen(
    appViewModel: AppViewModel,
    onNavigateBack: () -> Unit,
    embedded: Boolean = false,
    canImportRestore: Boolean = true,
    onRequireActiveSubscription: ((String) -> Unit)? = null,
    onSyncDeltaNow: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val adaptive = LocalAdaptiveLayout.current

    val localStats by appViewModel.localStorageStats.collectAsStateWithLifecycle()
    val driveConfig by appViewModel.driveSyncConfig.collectAsStateWithLifecycle()
    val isDriveSyncing by appViewModel.isDriveSyncing.collectAsStateWithLifecycle()
    val driveSyncError by appViewModel.driveSyncError.collectAsStateWithLifecycle()
    val isDeltaSyncing by appViewModel.isDeltaSyncing.collectAsStateWithLifecycle()
    val lastDeltaSyncMillis by appViewModel.lastDeltaSyncMillis.collectAsStateWithLifecycle()
    val driveBootstrapSummary by appViewModel.driveBootstrapSummary.collectAsStateWithLifecycle()
    val isOnline by appViewModel.isOnline.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val statusBanner by appViewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var isLocalBusy by remember { mutableStateOf(false) }
    var pendingDriveAction by remember { mutableStateOf(PendingDriveAction.SYNC_NOW) }
    var pendingCsvKind by remember { mutableStateOf(CsvExportKind.PURCHASES) }
    var previewRestoreArchive by remember { mutableStateOf<FullBackupArchive?>(null) }
    var previewRestoreSource by remember { mutableStateOf("") }
    var isRestoring by remember { mutableStateOf(false) }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        appViewModel.clearStatusBanner()
    }

    fun executeDriveActionWithToken(token: String, action: PendingDriveAction) {
        when (action) {
            PendingDriveAction.SYNC_NOW -> {
                appViewModel.syncToGoogleDriveNow(accessToken = token, showBanner = true)
            }

            PendingDriveAction.RESTORE_FROM_DRIVE -> {
                appViewModel.downloadBackupFromDriveForPreview(
                    accessToken = token,
                    onLoaded = { archive ->
                        previewRestoreSource = "Google Drive Pribadi"
                        previewRestoreArchive = archive
                    },
                    onError = { errMsg ->
                        scope.launch { snackbarHostState.showSnackbar(errMsg) }
                    }
                )
            }
        }
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            runCatching {
                GoogleDriveAuthHelper.extractAuthorizationFromIntent(context, result.data)
            }.onSuccess { authResult ->
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    executeDriveActionWithToken(token, pendingDriveAction)
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar("Token akses Google Drive tidak diterima. Silakan coba lagi.")
                    }
                }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        "Gagal memproses izin Google Drive: ${err.localizedMessage ?: "Coba lagi"}"
                    )
                }
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin Google Drive dibatalkan.")
            }
        }
    }

    fun startGoogleDriveAuth(action: PendingDriveAction) {
        if (!isOnline) {
            scope.launch {
                snackbarHostState.showSnackbar("Sedang offline. Sambungkan internet untuk sinkron ke Google Drive.")
            }
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            scope.launch { snackbarHostState.showSnackbar("Tidak dapat membuka dialog izin Google.") }
            return
        }
        pendingDriveAction = action
        scope.launch {
            runCatching {
                GoogleDriveAuthHelper.requestAuthorization(activity)
            }.onSuccess { authResult ->
                if (authResult.hasResolution()) {
                    val intentSender = authResult.pendingIntent?.intentSender
                    if (intentSender != null) {
                        driveAuthLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    } else {
                        snackbarHostState.showSnackbar("Dialog persetujuan Google tidak tersedia.")
                    }
                } else {
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        executeDriveActionWithToken(token, action)
                    } else {
                        snackbarHostState.showSnackbar("Token Google Drive kosong. Coba hubungkan ulang.")
                    }
                }
            }.onFailure { err ->
                snackbarHostState.showSnackbar(
                    "Gagal meminta izin Google Drive: ${err.localizedMessage ?: "Pastikan akun Google aktif"}"
                )
            }
        }
    }

    // SAF Launchers (Zero Storage Permissions — Google Play Policy Compliant)
    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isLocalBusy = true
            try {
                val archive = appViewModel.buildCurrentBackupArchive()
                val res = BackupExportManager.writeJsonBackupToUri(context, uri, archive)
                res.onSuccess { bytes ->
                    snackbarHostState.showSnackbar(
                        "Backup JSON tersimpan (${formatFileSize(bytes.toLong())}, ${archive.totalRecords} catatan)."
                    )
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Gagal menyimpan backup: ${err.localizedMessage ?: "Coba lagi"}")
                }
            } finally {
                isLocalBusy = false
            }
        }
    }

    val openJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isLocalBusy = true
            try {
                val res = BackupExportManager.readJsonBackupFromUri(context, uri)
                res.onSuccess { archive ->
                    previewRestoreSource = "File Backup Lokal (.json / .zip)"
                    previewRestoreArchive = archive
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: "File backup tidak valid.")
                }
            } finally {
                isLocalBusy = false
            }
        }
    }

    val createZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isLocalBusy = true
            try {
                val archive = appViewModel.buildCurrentBackupArchive()
                val photoCount = com.example.util.DoPhotoStorageManager.listAllLocalPhotos(context).size
                val zipBytes = BackupExportManager.buildFullZipBytes(archive, partySummaries, context)
                val res = BackupExportManager.writeBytesToUri(context, uri, zipBytes)
                res.onSuccess { bytes ->
                    val photoNote = if (photoCount > 0) " + $photoCount Foto D/O" else ""
                    snackbarHostState.showSnackbar(
                        "Paket Lengkap ZIP (JSON + 5 CSV Excel$photoNote) tersimpan (${formatFileSize(bytes.toLong())})."
                    )
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Gagal menyimpan ZIP: ${err.localizedMessage ?: "Coba lagi"}")
                }
            } finally {
                isLocalBusy = false
            }
        }
    }

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val selectedKind = pendingCsvKind
        scope.launch {
            isLocalBusy = true
            try {
                val archive = appViewModel.buildCurrentBackupArchive()
                val csv = withContext(Dispatchers.Default) {
                    when (selectedKind) {
                        CsvExportKind.PURCHASES -> BackupExportManager.buildPurchasesCsv(archive.transactions)
                        CsvExportKind.SALES -> BackupExportManager.buildSalesCsv(archive.sales)
                        CsvExportKind.EXPENSES -> BackupExportManager.buildExpensesCsv(archive.expenses)
                        CsvExportKind.CASH_JOURNALS -> BackupExportManager.buildCashJournalsCsv(archive.cashJournals)
                        CsvExportKind.CONTACTS -> BackupExportManager.buildContactsCsv(archive.contacts, partySummaries)
                    }
                }
                val res = BackupExportManager.writeBytesToUri(context, uri, csv.toByteArray(Charsets.UTF_8))
                res.onSuccess { bytes ->
                    snackbarHostState.showSnackbar(
                        "${selectedKind.label} tersimpan (${formatFileSize(bytes.toLong())}) — siap buka di Excel."
                    )
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Gagal menyimpan CSV: ${err.localizedMessage ?: "Coba lagi"}")
                }
            } finally {
                isLocalBusy = false
            }
        }
    }

    Scaffold(
        contentWindowInsets = if (embedded) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!embedded) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Pusat Data & Backup",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Lokal HP • Google Drive/Sheets • Ekspor Mandiri",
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
                                    .testTag("backup_back_button")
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
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = adaptive.maxContentWidth),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isDriveSyncing || isLocalBusy || isRestoring) {
                    item(key = "backup_progress", contentType = "progress") {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                        )
                    }
                }

                // 1. Local On-Device Room SQLite Status Card
                item(key = "local_storage_card", contentType = "local_card") {
                    LocalDeviceStorageCard(
                        stats = localStats,
                        isDeltaSyncing = isDeltaSyncing,
                        lastDeltaSyncMillis = lastDeltaSyncMillis,
                        isOnline = isOnline,
                        bootstrapSummary = driveBootstrapSummary,
                        onSyncDeltaNow = {
                            if (onSyncDeltaNow != null) onSyncDeltaNow() else appViewModel.syncAllDeltaNow(force = true)
                        }
                    )
                }

                // 2. Google Drive & Google Sheets Sync Card (Personal 15 GB Quota)
                item(key = "google_drive_card", contentType = "drive_card") {
                    GoogleDriveSheetsCard(
                        config = driveConfig,
                        isSyncing = isDriveSyncing,
                        isOnline = isOnline,
                        errorMessage = driveSyncError,
                        onConnectOrSync = { startGoogleDriveAuth(PendingDriveAction.SYNC_NOW) },
                        onToggleAutoSync = { appViewModel.setDriveAutoSync(it) },
                        onOpenSpreadsheet = { url ->
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Tidak dapat membuka tautan Google Sheets.")
                                }
                            }
                        },
                        onRestoreFromDrive = {
                            if (canImportRestore) {
                                startGoogleDriveAuth(PendingDriveAction.RESTORE_FROM_DRIVE)
                            } else {
                                onRequireActiveSubscription?.invoke(
                                    "Fitur Import / Restore cadangan khusus untuk pelanggan Premium Aktif. Fitur Export tetap terbuka gratis."
                                )
                            }
                        },
                        onDisconnect = { appViewModel.disconnectGoogleDrive() }
                    )
                }

                // 3. Portable JSON Backup & Restore (For Other Clouds / Transfer Phone)
                item(key = "portable_json_card", contentType = "json_card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.large
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Storage,
                                    contentDescription = "Backup Mandiri JSON",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Backup Mandiri (.json) & Cloud Lain",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Simpan ke memori HP atau kirim ke OneDrive, Dropbox, Nextcloud, Telegram, WA, atau PC",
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
                                    onClick = {
                                        createJsonLauncher.launch(BackupExportManager.suggestedJsonFileName())
                                    },
                                    enabled = !isLocalBusy && !isRestoring,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_json_backup_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Simpan JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            isLocalBusy = true
                                            try {
                                                val archive = appViewModel.buildCurrentBackupArchive()
                                                val bytes = withContext(Dispatchers.Default) {
                                                    BackupJsonCodec.encodeArchivePretty(archive)
                                                        .toByteArray(Charsets.UTF_8)
                                                }
                                                BackupExportManager.shareBytesToOtherApps(
                                                    context = context,
                                                    fileName = BackupExportManager.suggestedJsonFileName(),
                                                    mimeType = "application/json",
                                                    bytes = bytes,
                                                    chooserTitle = "Bagikan Backup Nota Timbang (.json)"
                                                ).onFailure { err ->
                                                    snackbarHostState.showSnackbar(
                                                        "Gagal membagikan file: ${err.localizedMessage ?: "Coba lagi"}"
                                                    )
                                                }
                                            } finally {
                                                isLocalBusy = false
                                            }
                                        }
                                    },
                                    enabled = !isLocalBusy && !isRestoring,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("share_json_backup_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Kirim Cloud", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    if (canImportRestore) {
                                        openJsonLauncher.launch(arrayOf("application/json", "application/zip", "text/plain", "*/*"))
                                    } else {
                                        onRequireActiveSubscription?.invoke(
                                            "Fitur Import / Restore file JSON khusus untuk pelanggan Premium Aktif. Fitur Export tetap dapat digunakan."
                                        )
                                    }
                                },
                                enabled = !isLocalBusy && !isRestoring,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("import_json_backup_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (canImportRestore) {
                                        "Pulihkan / Impor dari File Backup (.json)"
                                    } else {
                                        "Pulihkan / Impor (.json) • Khusus Langganan Aktif"
                                    }
                                )
                            }
                        }
                    }
                }

                // 4. CSV / Excel & Complete ZIP Archive Card
                item(key = "csv_excel_card", contentType = "csv_card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.large
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.TableChart,
                                    contentDescription = "Ekspor CSV Excel",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ekspor CSV / Microsoft Excel & Paket ZIP",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Format UTF-8 BOM agar langsung rapi saat dibuka di Excel atau Google Sheets",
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
                                    onClick = {
                                        createZipLauncher.launch(BackupExportManager.suggestedZipFileName())
                                    },
                                    enabled = !isLocalBusy && !isRestoring,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.tertiary,
                                        contentColor = MaterialTheme.colorScheme.onTertiary
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_zip_archive_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderZip,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Simpan ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }

                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            isLocalBusy = true
                                            try {
                                                val archive = appViewModel.buildCurrentBackupArchive()
                                                val zipBytes = BackupExportManager.buildFullZipBytes(
                                                    archive,
                                                    partySummaries,
                                                    context
                                                )
                                                BackupExportManager.shareBytesToOtherApps(
                                                    context = context,
                                                    fileName = BackupExportManager.suggestedZipFileName(),
                                                    mimeType = "application/zip",
                                                    bytes = zipBytes,
                                                    chooserTitle = "Bagikan Paket Arsip Lengkap (.zip)"
                                                ).onFailure { err ->
                                                    snackbarHostState.showSnackbar(
                                                        "Gagal membagikan ZIP: ${err.localizedMessage ?: "Coba lagi"}"
                                                    )
                                                }
                                            } finally {
                                                isLocalBusy = false
                                            }
                                        }
                                    },
                                    enabled = !isLocalBusy && !isRestoring,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("share_zip_archive_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Bagikan ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "ATAU EKSPOR CSV PER BUKU:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CsvExportKind.entries.forEach { kind ->
                                    OutlinedButton(
                                        onClick = {
                                            pendingCsvKind = kind
                                            createCsvLauncher.launch(
                                                BackupExportManager.suggestedCsvFileName(kind.filePrefix)
                                            )
                                        },
                                        enabled = !isLocalBusy && !isRestoring,
                                        modifier = Modifier
                                            .height(44.dp)
                                            .testTag("export_csv_${kind.filePrefix}")
                                    ) {
                                        Text(kind.label, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Architecture Clarity Footer
                item(key = "sync_info_footer", contentType = "footer") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                MaterialTheme.shapes.medium
                            )
                    ) {
                        Text(
                            text = "Info Arsitektur 3 Lapis: Data selalu tersimpan permanen di memori lokal HP (SQLite), sinkron cepat real-time antar HP Admin & Karyawan via Firebase, serta tersalin ke Google Drive & Sheets pribadi Anda (kuota 15 GB akun Google Anda sendiri).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                item(key = "backup_bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Restore Preview Confirmation Dialog
    val restoreTarget = previewRestoreArchive
    if (restoreTarget != null) {
        AlertDialog(
            onDismissRequest = { if (!isRestoring) previewRestoreArchive = null },
            title = { Text("Konfirmasi Pulihkan Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sumber: $previewRestoreSource",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Usaha: ${restoreTarget.businessName.ifBlank { "-" }}\nTanggal Backup: ${Formatters.formatDateTime(restoreTarget.exportedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "• Pembelian: ${restoreTarget.transactions.size} nota\n" +
                            "• Penjualan: ${restoreTarget.sales.size} nota\n" +
                            "• Pengeluaran: ${restoreTarget.expenses.size} catatan\n" +
                            "• Jurnal Kas: ${restoreTarget.cashJournals.size} entri\n" +
                            "• Kontak Customer: ${restoreTarget.contacts.size} profil\n" +
                            "• Mutasi Utang/Piutang: ${restoreTarget.debtEntries.size} entri\n" +
                            "• Jenis Barang: ${restoreTarget.commodities.size} barang\n" +
                            "• Draf 300: ${restoreTarget.weighingDrafts.size} draf",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Mode Gabungkan (Merge): data backup ditambahkan/diperbarui ke database HP dan Firebase tanpa menghapus transaksi baru yang belum ada di file backup.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isRestoring = true
                        appViewModel.restoreFromBackupArchive(restoreTarget) {
                            isRestoring = false
                            previewRestoreArchive = null
                        }
                    },
                    enabled = !isRestoring,
                    modifier = Modifier.testTag("confirm_restore_backup_button")
                ) {
                    if (isRestoring) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Pulihkan & Gabungkan")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { previewRestoreArchive = null },
                    enabled = !isRestoring
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun LocalDeviceStorageCard(
    stats: LocalStorageStats,
    isDeltaSyncing: Boolean,
    lastDeltaSyncMillis: Long,
    isOnline: Boolean,
    bootstrapSummary: String?,
    onSyncDeltaNow: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                MaterialTheme.shapes.large
            )
            .testTag("local_storage_status_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhoneAndroid,
                        contentDescription = "Database Lokal HP",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Database Lokal HP (SQLite Permanen)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (stats.lastMirrorMillis > 0L) {
                                "Tersimpan lokal • ${Formatters.formatDateTime(stats.lastMirrorMillis)}"
                            } else {
                                "Aktif menyimpan otomatis di memori HP"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = formatFileSize(stats.databaseSizeBytes),
                        style = TabularNumericStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LocalStatPill(
                    label = "Pembelian",
                    value = "${stats.transactionsCount}",
                    modifier = Modifier.weight(1f)
                )
                LocalStatPill(
                    label = "Penjualan",
                    value = "${stats.salesCount}",
                    modifier = Modifier.weight(1f)
                )
                LocalStatPill(
                    label = "Pengeluaran",
                    value = "${stats.expensesCount}",
                    modifier = Modifier.weight(1f)
                )
                LocalStatPill(
                    label = "Kontak",
                    value = "${stats.contactsCount}",
                    modifier = Modifier.weight(1f)
                )
            }
            if (stats.cashJournalsCount > 0) {
                Text(
                    text = "Termasuk ${stats.cashJournalsCount} jurnal kas & pindah saldo tersimpan lokal.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mode Hemat Kuota Aktif • Baca Lokal + Delta Cloud",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (lastDeltaSyncMillis > 0L) {
                            "Sinkron delta terakhir: ${Formatters.formatDateTime(lastDeltaSyncMillis)}"
                        } else {
                            "Menunggu sinkronisasi delta awal"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onSyncDeltaNow,
                    enabled = !isDeltaSyncing && isOnline,
                    modifier = Modifier.testTag("sync_delta_now_button")
                ) {
                    if (isDeltaSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync...", fontSize = 12.sp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sinkron Delta Sekarang", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (!bootstrapSummary.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = bootstrapSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = TabularNumericStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GoogleDriveSheetsCard(
    config: DriveSyncConfig,
    isSyncing: Boolean,
    isOnline: Boolean,
    errorMessage: String?,
    onConnectOrSync: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onOpenSpreadsheet: (String) -> Unit,
    onRestoreFromDrive: () -> Unit,
    onDisconnect: () -> Unit
) {
    val badgeColor: Color = when {
        isSyncing -> MaterialTheme.colorScheme.secondary
        config.isConnected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeIcon: ImageVector = when {
        isSyncing -> Icons.Filled.CloudSync
        config.isConnected -> Icons.Filled.CloudDone
        else -> Icons.Filled.CloudUpload
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (config.isConnected) {
                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                MaterialTheme.shapes.large
            )
            .testTag("google_drive_sheets_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = "Google Drive & Sheets",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Google Drive & Google Sheets Pribadi",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pakai kuota 15 GB akun Google Anda sendiri (6 tab Sheets + backup JSON)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = when {
                            isSyncing -> "Sync..."
                            config.isConnected -> "Terhubung"
                            else -> "Belum"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (config.lastSyncMillis > 0L) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Sinkron terakhir: ${Formatters.formatDateTime(config.lastSyncMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (config.lastSyncSummary.isNotBlank()) {
                            Text(
                                text = config.lastSyncSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (config.isConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Sync ke Drive & Sheets",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Perbarui Google Sheets otomatis tiap transaksi disimpan",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.autoSyncEnabled,
                        onCheckedChange = onToggleAutoSync,
                        modifier = Modifier.testTag("drive_auto_sync_switch")
                    )
                }
            }

            Button(
                onClick = onConnectOrSync,
                enabled = !isSyncing && isOnline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("drive_sync_now_button")
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Menyinkronkan ke Google Drive & Sheets...")
                } else {
                    Icon(
                        imageVector = if (config.isConnected) Icons.Filled.CloudSync else Icons.Filled.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (config.isConnected) {
                            "Sinkronkan ke Google Sheets & Drive Sekarang"
                        } else {
                            "Hubungkan Google Drive & Sheets Sekarang"
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (config.spreadsheetUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onOpenSpreadsheet(config.spreadsheetUrl) },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("open_google_sheets_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Buka Sheets", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                OutlinedButton(
                    onClick = onRestoreFromDrive,
                    enabled = !isSyncing && isOnline,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("restore_from_drive_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pulihkan Drive", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (config.isConnected) {
                TextButton(
                    onClick = onDisconnect,
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("disconnect_drive_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.LinkOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Putuskan Auto-Sync Drive",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${(bytes / 1024.0).let { kotlin.math.round(it * 10.0) / 10.0 }} KB"
        else -> "${(bytes / (1024.0 * 1024.0)).let { kotlin.math.round(it * 100.0) / 100.0 }} MB"
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
