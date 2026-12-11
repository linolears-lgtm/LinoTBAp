package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallException
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallErrorCode
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Opens this app's official listing in Google Play Store, automatically falling back
 * to the HTTPS Play Store web page if the Play Store app is unavailable.
 */
fun openPlayStoreAppListing(context: Context): Result<Unit> {
    val packageName = context.packageName
    val marketIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("market://details?id=$packageName")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val webIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    return runCatching {
        context.startActivity(marketIntent)
    }.recoverCatching {
        context.startActivity(webIntent)
    }.onFailure {
        Toast.makeText(
            context,
            "Tidak dapat membuka Google Play Store pada perangkat ini.",
            Toast.LENGTH_LONG
        ).show()
    }
}

sealed interface PlayUpdateUiState {
    data object Idle : PlayUpdateUiState
    data object Checking : PlayUpdateUiState
    data object UpToDate : PlayUpdateUiState
    data class UpdateAvailable(val availableVersionCode: Int) : PlayUpdateUiState
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytesToDownload: Long
    ) : PlayUpdateUiState {
        val progressFraction: Float?
            get() = if (totalBytesToDownload > 0L) {
                (bytesDownloaded.toFloat() / totalBytesToDownload.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
    }
    data object Downloaded : PlayUpdateUiState
    data object CancelledByUser : PlayUpdateUiState
    data class FallbackToPlayStore(val message: String) : PlayUpdateUiState
}

@Stable
class PlayInAppUpdateController(
    private val context: Context,
    private val appUpdateManager: AppUpdateManager,
    private val updateFlowLauncher: ActivityResultLauncher<IntentSenderRequest>
) {
    var state by mutableStateOf<PlayUpdateUiState>(PlayUpdateUiState.Idle)
        private set

    internal fun onInstallStatusChanged(
        status: Int,
        bytesDownloaded: Long,
        totalBytesToDownload: Long
    ) {
        when (status) {
            InstallStatus.PENDING,
            InstallStatus.DOWNLOADING -> {
                state = PlayUpdateUiState.Downloading(
                    bytesDownloaded = bytesDownloaded,
                    totalBytesToDownload = totalBytesToDownload
                )
            }
            InstallStatus.DOWNLOADED -> {
                state = PlayUpdateUiState.Downloaded
            }
            InstallStatus.INSTALLED -> {
                state = PlayUpdateUiState.UpToDate
            }
            InstallStatus.CANCELED -> {
                state = PlayUpdateUiState.CancelledByUser
            }
            InstallStatus.FAILED -> {
                state = PlayUpdateUiState.FallbackToPlayStore(
                    "Unduhan pembaruan di dalam aplikasi gagal. Anda tetap dapat memperbarui langsung melalui halaman Google Play Store."
                )
            }
        }
    }

    internal fun onActivityResult(resultCode: Int) {
        when (resultCode) {
            Activity.RESULT_OK -> {
                if (state is PlayUpdateUiState.UpdateAvailable || state is PlayUpdateUiState.Checking) {
                    state = PlayUpdateUiState.Downloading(0L, 0L)
                }
            }
            Activity.RESULT_CANCELED -> {
                state = PlayUpdateUiState.CancelledByUser
            }
            else -> {
                state = PlayUpdateUiState.FallbackToPlayStore(
                    "Popup pembaruan tidak selesai dijalankan. Silakan buka halaman Google Play Store untuk melanjutkan."
                )
            }
        }
    }

    /**
     * Checks for a stalled immediate update or already-downloaded flexible update on ON_RESUME.
     */
    fun checkPendingOnResume() {
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> {
                        state = PlayUpdateUiState.Downloaded
                    }
                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                        runCatching {
                            appUpdateManager.startUpdateFlowForResult(
                                info,
                                updateFlowLauncher,
                                AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                            )
                        }
                    }
                }
            }
    }

    /**
     * Queries Google Play for available updates and launches the official In-App Update popup
     * (Flexible preferred, Immediate fallback) when a newer build exists.
     */
    fun checkForUpdateAndPrompt() {
        if (state is PlayUpdateUiState.Checking) return
        state = PlayUpdateUiState.Checking

        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> {
                        state = PlayUpdateUiState.Downloaded
                    }
                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE -> {
                        val updateType = when {
                            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
                            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
                            else -> null
                        }
                        if (updateType != null) {
                            state = PlayUpdateUiState.UpdateAvailable(info.availableVersionCode())
                            val started = runCatching {
                                appUpdateManager.startUpdateFlowForResult(
                                    info,
                                    updateFlowLauncher,
                                    AppUpdateOptions.newBuilder(updateType).build()
                                )
                            }.getOrDefault(false)
                            if (!started) {
                                state = PlayUpdateUiState.FallbackToPlayStore(
                                    "Pembaruan tersedia di Google Play, namun popup tidak dapat dibuka di perangkat ini. Tekan tombol di bawah untuk memperbarui lewat Play Store."
                                )
                            }
                        } else {
                            state = PlayUpdateUiState.FallbackToPlayStore(
                                "Pembaruan tersedia di Google Play Store. Silakan buka halaman Play Store untuk memperbarui aplikasi."
                            )
                        }
                    }
                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                        state = PlayUpdateUiState.Downloading(0L, 0L)
                        runCatching {
                            appUpdateManager.startUpdateFlowForResult(
                                info,
                                updateFlowLauncher,
                                AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                            )
                        }
                    }
                    else -> {
                        state = PlayUpdateUiState.UpToDate
                    }
                }
            }
            .addOnFailureListener { error ->
                val errorCode = (error as? InstallException)?.errorCode
                val friendlyMessage = when (errorCode) {
                    InstallErrorCode.ERROR_APP_NOT_OWNED ->
                        "Aplikasi pada perangkat ini belum dipasang langsung dari Google Play Store, sehingga popup In-App Update tidak aktif. Buka halaman Play Store untuk memeriksa atau memasang rilis resmi."
                    InstallErrorCode.ERROR_PLAY_STORE_NOT_FOUND ->
                        "Layanan Google Play Store tidak tersedia atau belum diperbarui di perangkat ini. Anda dapat membuka halaman Play Store melalui browser."
                    InstallErrorCode.ERROR_API_NOT_AVAILABLE ->
                        "Versi Play Store di perangkat ini belum mendukung pembaruan di dalam aplikasi. Buka halaman Play Store secara langsung."
                    else ->
                        "Tidak dapat memeriksa pembaruan otomatis saat ini. Pastikan internet aktif atau buka langsung halaman Google Play Store."
                }
                state = PlayUpdateUiState.FallbackToPlayStore(friendlyMessage)
            }
    }

    fun completeFlexibleUpdate() {
        runCatching {
            appUpdateManager.completeUpdate()
        }.onFailure {
            openPlayStore()
        }
    }

    fun openPlayStore() {
        openPlayStoreAppListing(context)
    }

    fun resetStatus() {
        if (state !is PlayUpdateUiState.Downloading && state !is PlayUpdateUiState.Downloaded) {
            state = PlayUpdateUiState.Idle
        }
    }
}

@Composable
fun rememberPlayInAppUpdateController(): PlayInAppUpdateController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val appUpdateManager = remember(context) {
        AppUpdateManagerFactory.create(context.applicationContext)
    }

    var controllerRef by remember { mutableStateOf<PlayInAppUpdateController?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        controllerRef?.onActivityResult(result.resultCode)
    }

    val controller = remember(context, appUpdateManager, launcher) {
        PlayInAppUpdateController(
            context = context,
            appUpdateManager = appUpdateManager,
            updateFlowLauncher = launcher
        ).also { controllerRef = it }
    }

    DisposableEffect(appUpdateManager, controller) {
        val listener = InstallStateUpdatedListener { installState ->
            controller.onInstallStatusChanged(
                status = installState.installStatus(),
                bytesDownloaded = installState.bytesDownloaded(),
                totalBytesToDownload = installState.totalBytesToDownload()
            )
        }
        appUpdateManager.registerListener(listener)
        onDispose {
            appUpdateManager.unregisterListener(listener)
        }
    }

    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                controller.checkPendingOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return controller
}

/**
 * Compact banner shown whenever a Google Play Flexible update is downloading in the background
 * or finished downloading and ready for one-tap restart & install.
 */
@Composable
fun PlayUpdateStatusBanner(
    state: PlayUpdateUiState,
    onCompleteUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = state is PlayUpdateUiState.Downloading || state is PlayUpdateUiState.Downloaded
    AnimatedVisibility(visible = visible, modifier = modifier) {
        val accent = MaterialTheme.colorScheme.primary
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
                .testTag("play_update_status_banner")
        ) {
            when (state) {
                is PlayUpdateUiState.Downloading -> {
                    val progress = state.progressFraction
                    val pctText = progress?.let { "${(it * 100).toInt()}%" } ?: "Mengunduh..."
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Mengunduh pembaruan",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Mengunduh pembaruan Google Play ($pctText)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                is PlayUpdateUiState.Downloaded -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Pembaruan siap dipasang",
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pembaruan siap dipasang",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Muat ulang aplikasi untuk menyelesaikan pemasangan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Button(
                            onClick = onCompleteUpdate,
                            modifier = Modifier.testTag("play_update_complete_button")
                        ) {
                            Text("Mulai Ulang", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

/**
 * Streamlined dialog for checking and installing official Google Play Store updates
 * (used in Pengaturan Admin and Menu HP Karyawan).
 */
@Composable
fun PlayUpdateCheckDialog(
    state: PlayUpdateUiState,
    currentVersionCode: Int,
    currentVersionName: String,
    onCheckNow: () -> Unit,
    onCompleteUpdate: () -> Unit,
    onOpenPlayStore: () -> Unit,
    onDismiss: () -> Unit
) {
    val isChecking = state is PlayUpdateUiState.Checking
    val isDownloading = state is PlayUpdateUiState.Downloading
    val isDownloaded = state is PlayUpdateUiState.Downloaded

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = when (state) {
                    is PlayUpdateUiState.UpToDate -> Icons.Filled.CheckCircle
                    is PlayUpdateUiState.Downloaded -> Icons.Filled.RestartAlt
                    else -> Icons.Filled.SystemUpdate
                },
                contentDescription = "Pembaruan Google Play",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = when (state) {
                    is PlayUpdateUiState.Downloaded -> "Pembaruan Siap Dipasang"
                    is PlayUpdateUiState.Downloading -> "Mengunduh Pembaruan..."
                    is PlayUpdateUiState.UpToDate -> "Aplikasi Sudah Terbaru"
                    else -> "Cek Pembaruan Play Store"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Versi terpasang",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "v$currentVersionName (Build $currentVersionCode)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                when (state) {
                    is PlayUpdateUiState.Idle -> {
                        Text(
                            text = "Pembaruan aplikasi kini dikelola resmi melalui Google Play Store. Tekan Cek Pembaruan untuk memeriksa versi terbaru secara otomatis.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is PlayUpdateUiState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Menghubungi Google Play Store...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    is PlayUpdateUiState.UpdateAvailable -> {
                        Text(
                            text = "Versi baru (Build ${state.availableVersionCode}) ditemukan di Google Play. Ikuti popup resmi Google Play untuk mulai mengunduh.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is PlayUpdateUiState.Downloading -> {
                        val progress = state.progressFraction
                        val pctText = progress?.let { "${(it * 100).toInt()}%" } ?: "Berjalan..."
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Sedang mengunduh pembaruan dari Google Play ($pctText). Anda boleh menutup jendela ini dan tetap bertransaksi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (progress != null) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                    is PlayUpdateUiState.Downloaded -> {
                        Text(
                            text = "Unduhan pembaruan selesai. Tekan Mulai Ulang & Pasang untuk langsung memperbarui aplikasi ke versi terbaru.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is PlayUpdateUiState.UpToDate -> {
                        Text(
                            text = "Aplikasi Anda sudah menggunakan versi terbaru yang tersedia di Google Play Store.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    is PlayUpdateUiState.CancelledByUser -> {
                        Text(
                            text = "Pembaruan dibatalkan. Anda bisa mengecek kembali kapan saja atau membuka halaman aplikasi di Google Play Store.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is PlayUpdateUiState.FallbackToPlayStore -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                OutlinedButton(
                    onClick = onOpenPlayStore,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("play_update_open_store_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buka Halaman Play Store", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            if (isDownloaded) {
                Button(
                    onClick = {
                        onCompleteUpdate()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("play_update_dialog_install_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mulai Ulang & Pasang", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    enabled = !isChecking && !isDownloading,
                    onClick = onCheckNow,
                    modifier = Modifier.testTag("play_update_dialog_check_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isChecking) "Memeriksa..." else "Cek Pembaruan",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}
