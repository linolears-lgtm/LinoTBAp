package com.example.ui.components

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Standard edge-to-edge Scaffold insets (strictly excluding IME so bottomBar / content can handle
 * IME padding cleanly without double-stacking and collapsing the viewport).
 */
@Composable
fun screenScaffoldInsets(): WindowInsets =
    WindowInsets.systemBars.union(WindowInsets.displayCutout)

/**
 * Applies Scaffold innerPadding, consumes it so child IME/nav insets do not double-stack, and adds
 * IME padding so scrollable lists and forms stay cleanly above the soft keyboard.
 */
fun Modifier.scaffoldImeContentPadding(innerPadding: PaddingValues): Modifier =
    this
        .padding(innerPadding)
        .consumeWindowInsets(innerPadding)
        .imePadding()

/**
 * Tracks whether the soft keyboard (IME) is currently visible as a State<Boolean>.
 */
@Composable
fun rememberIsImeVisible(): State<Boolean> {
    val density = LocalDensity.current
    val isVisible = WindowInsets.ime.getBottom(density) > 0
    return rememberUpdatedState(isVisible)
}

/**
 * Tracks whether the soft keyboard (IME) is currently visible as a plain Boolean.
 */
@Composable
fun rememberIsKeyboardVisible(): Boolean {
    val density = LocalDensity.current
    return WindowInsets.ime.getBottom(density) > 0
}

/**
 * Automatically scrolls the focused text field or weighing cell into view with extra bottom
 * breathing space (default 80.dp) so focused inputs are never occluded by the soft keyboard.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bringIntoViewOnFocusWithMargin(extraBottomDp: Dp = 80.dp): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var componentSize = remember { IntSize.Zero }

    this
        .onSizeChanged { componentSize = it }
        .bringIntoViewRequester(requester)
        .onFocusEvent { state ->
            if (state.isFocused) {
                scope.launch {
                    delay(120L)
                    val extraPx = with(density) { extraBottomDp.toPx() }
                    val rect = Rect(
                        left = 0f,
                        top = 0f,
                        right = componentSize.width.toFloat().coerceAtLeast(1f),
                        bottom = componentSize.height.toFloat().coerceAtLeast(1f) + extraPx
                    )
                    requester.bringIntoView(rect)
                }
            }
        }
}

/**
 * Convenience alias used across forms & dialogs across the app — always ensures 80.dp margin
 * below the focused field so keyboards never cover inputs.
 */
fun Modifier.bringIntoViewOnFocus(breathingRoom: Dp = 80.dp): Modifier =
    bringIntoViewOnFocusWithMargin(breathingRoom)

/**
 * Keyboard-aware scrollable modal dialog (String title + actions overload).
 */
@Composable
fun KeyboardAwareFormDialog(
    onDismissRequest: () -> Unit,
    title: String,
    subtitle: String? = null,
    headerLeading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    KeyboardAwareFormDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (headerLeading != null) {
                    headerLeading()
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        buttons = actions,
        content = content
    )
}

/**
 * Keyboard-aware scrollable modal dialog (Composable title + buttons overload).
 */
@Composable
fun KeyboardAwareFormDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    buttons: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .imePadding()
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraLarge)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)
                ) {
                    title()
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = buttons
                )
            }
        }
    }
}

/**
 * Play-Store-safe notification & in-app alert controller:
 * - High-priority sound/vibration channel for Staff Order & Staff Incoming Intercom alerts
 * - Silent low-priority channel for Staff -> Admin Intercom calls (never interrupts Admin)
 * - In-app repeating chime + vibration helper that stops immediately once acknowledged.
 */
object TeamAlertNotifier {

    const val CHANNEL_STAFF_URGENT = "team_staff_urgent_alerts"
    const val CHANNEL_ADMIN_SILENT = "team_admin_silent_intercom"

    private const val NOTIF_ID_ORDER = 4101
    private const val NOTIF_ID_INTERCOM_STAFF = 4102
    private const val NOTIF_ID_INTERCOM_ADMIN = 4103

    private val chimeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeChimeJob: Job? = null

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val staffChannel = NotificationChannel(
            CHANNEL_STAFF_URGENT,
            "Order & Panggilan Admin",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Peringatan order baru tanpa harga dan panggilan intercom dari Admin."
            enableVibration(true)
        }
        val adminSilentChannel = NotificationChannel(
            CHANNEL_ADMIN_SILENT,
            "Panggilan Karyawan (Senyap)",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Notifikasi senyap tanpa suara saat karyawan memanggil intercom ke Admin."
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(staffChannel)
        nm.createNotificationChannel(adminSilentChannel)
    }

    fun startRepeatingAlert(context: Context) {
        stopRepeatingAlert(context)
        val appContext = context.applicationContext
        activeChimeJob = chimeScope.launch {
            var tg: ToneGenerator? = null
            try {
                tg = ToneGenerator(AudioManager.STREAM_ALARM, 85)
            } catch (_: Exception) {
                try {
                    tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                } catch (_: Exception) {}
            }
            try {
                while (isActive) {
                    try {
                        tg?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 420)
                    } catch (_: Exception) {}
                    vibratePulse(appContext, 360L)
                    delay(1450L)
                }
            } finally {
                try {
                    tg?.release()
                } catch (_: Exception) {}
            }
        }
    }

    fun stopRepeatingAlert(context: Context? = null) {
        activeChimeJob?.cancel()
        activeChimeJob = null
        if (context != null) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIF_ID_ORDER)
            nm?.cancel(NOTIF_ID_INTERCOM_STAFF)
        }
    }

    fun notifyStaffOrder(context: Context, title: String, body: String) {
        postNotification(
            context = context,
            channelId = CHANNEL_STAFF_URGENT,
            notifId = NOTIF_ID_ORDER,
            title = title,
            body = body,
            priority = NotificationCompat.PRIORITY_HIGH,
            silent = false
        )
    }

    fun notifyStaffIntercom(context: Context, callerName: String) {
        postNotification(
            context = context,
            channelId = CHANNEL_STAFF_URGENT,
            notifId = NOTIF_ID_INTERCOM_STAFF,
            title = "Panggilan Intercom dari $callerName",
            body = "Ketuk untuk membuka saluran suara 2 arah.",
            priority = NotificationCompat.PRIORITY_HIGH,
            silent = false
        )
    }

    fun notifyAdminSilentIntercom(context: Context, callerName: String) {
        postNotification(
            context = context,
            channelId = CHANNEL_ADMIN_SILENT,
            notifId = NOTIF_ID_INTERCOM_ADMIN,
            title = "Intercom masuk dari $callerName",
            body = "Notifikasi senyap — ketuk di aplikasi untuk menjawab.",
            priority = NotificationCompat.PRIORITY_LOW,
            silent = true
        )
    }

    fun clearAdminSilentIntercom(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIF_ID_INTERCOM_ADMIN)
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notifId: Int,
        title: String,
        body: String,
        priority: Int,
        silent: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureChannels(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(priority)
            .setAutoCancel(true)
            .setSilent(silent)
            .setContentIntent(pi)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(notifId, builder.build())
    }

    private fun vibratePulse(context: Context, durationMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(durationMs)
                }
            }
        } catch (_: Exception) {}
    }
}
