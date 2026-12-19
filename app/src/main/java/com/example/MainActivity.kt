package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.authStateFlow
import com.example.auth.signOutFromApp
import com.example.billing.SubscriptionManager
import com.example.data.CloudSyncRepository
import com.example.data.CoordinationRepository
import com.example.data.FirestoreBackupRestorer
import com.example.data.FirestoreProvider
import com.example.data.GoogleDriveSheetsSyncService
import com.example.data.NotaRepository
import com.example.data.local.LocalMirrorRepository
import com.example.data.model.CashJournalType
import com.example.data.model.PaymentMethod
import com.example.data.model.WorkspaceAccessMode
import com.example.ui.components.AdminActiveIntercomMiniBar
import com.example.ui.components.AdminNavigationRail
import com.example.ui.components.AdminSilentIntercomBanner
import com.example.ui.components.PaywallDialog
import com.example.ui.components.PinchZoomImageDialog
import com.example.ui.components.ProvideWorkspaceLayout
import com.example.ui.components.SIDEBAR_COLLAPSED_WIDTH
import com.example.ui.components.SIDEBAR_EXPANDED_WIDTH
import com.example.ui.components.StaffInvasiveIntercomOverlay
import com.example.ui.components.StaffOrderSheetDialog
import com.example.ui.components.buildAdminRailDestinations
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BukuBesarScreen
import com.example.ui.screens.CashMutationScreen
import com.example.ui.screens.CommodityManagerScreen
import com.example.ui.screens.CustomerDirectoryScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DataBackupScreen
import com.example.ui.screens.DebtListMode
import com.example.ui.screens.DebtListScreen
import com.example.ui.screens.DeviceAccessScreen
import com.example.ui.screens.DraftQueueScreen
import com.example.ui.screens.ExpenseBookScreen
import com.example.ui.screens.HistoricalSummaryScreen
import com.example.ui.screens.NotaEceranScreen
import com.example.ui.screens.NotaTimbangScreen
import com.example.ui.screens.OrderIntercomScreen
import com.example.ui.screens.PostLoginRoleGateScreen
import com.example.ui.screens.RiwayatScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsTab
import com.example.ui.screens.StaffLockedFlow
import com.example.ui.screens.StaffRevokedScreen
import com.example.ui.screens.UnifiedSettingsScreen
import com.example.ui.screens.UplineDownlineScreen
import com.example.ui.screens.WeighingRecordsScreen
import com.example.ui.screens.ledger.CashJournalEntryDialog
import com.example.ui.screens.store.StoreHistoryDeleteRequest
import com.example.ui.screens.store.StorePosPaymentMode
import com.example.ui.screens.store.StorePosVoiceItemRequest
import com.example.ui.screens.store.StorePosVoicePrefill
import com.example.ui.screens.store.StoreWorkspaceHost
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.NotaTimbangTheme
import com.example.ui.theme.ProvideAdaptiveLayout
import com.example.ui.theme.WindowWidthClass
import com.example.util.AppPreferencesStore
import com.example.util.DefaultStartupView
import com.example.util.DeviceIdentityStore
import com.example.util.DriveSyncPrefsStore
import com.example.util.NetworkMonitor
import com.example.util.SecureKeyStore
import com.example.util.SyncCursorStore
import com.example.util.configureAppCheck
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.CoordinationViewModel
import com.example.viewmodel.NotaUiState
import com.example.viewmodel.NotaViewModel
import com.example.viewmodel.SalesViewModel
import com.example.viewmodel.StoreViewModel
import com.example.voice.HandsFreeVoiceController
import com.example.voice.VoiceCommandStage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_NOTA_TIMBANG_30 = "nota_timbang_30"
private const val ROUTE_NOTA_ECERAN = "nota_eceran"
private const val ROUTE_NOTA_TIMBANG_300 = "nota_timbang_300"
private const val ROUTE_DRAFT_QUEUE = "draft_queue"
private const val ROUTE_WEIGHING_RECORDS = "weighing_records"
private const val ROUTE_ORDER_INTERCOM = "order_intercom"
private const val ROUTE_UPLINE_DOWNLINE = "upline_downline"
private const val ROUTE_PENJUALAN = "penjualan"
private const val ROUTE_PENGELUARAN = "pengeluaran"
private const val ROUTE_KELOLA_BARANG = "kelola_barang"
private const val ROUTE_BUKU_BESAR = "buku_besar"
private const val ROUTE_LAPORAN_GLOBAL = "laporan_global"
private const val ROUTE_NON_OPERATIONAL = "non_operational"
private const val ROUTE_CASH_MUTATION_CASH = "cash_mutation_cash"
private const val ROUTE_CASH_MUTATION_BANK = "cash_mutation_bank"
private const val ROUTE_CUSTOMERS = "customers"
private const val ROUTE_DEBT_RECEIVABLE = "debt_receivable"
private const val ROUTE_DEBT_PAYABLE = "debt_payable"
private const val ROUTE_RIWAYAT = "riwayat"
private const val ROUTE_REKAP_HISTORIS = "rekap_historis"
private const val ROUTE_DEVICES = "devices"
private const val ROUTE_DATA_BACKUP = "data_backup"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ACTION_CATAT_PEMASUKAN = "action_catat_pemasukan"

private enum class WorkspaceDisplayMode {
    DUAL_VIEW,
    HASIL_BUMI_ONLY,
    TOKO_ONLY
}

class MainActivity : ComponentActivity() {
    private val _sharedImageUri = MutableStateFlow<Uri?>(null)
    private lateinit var subscriptionManager: SubscriptionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        subscriptionManager = SubscriptionManager(applicationContext).also {
            it.startBillingConnection()
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        handleIncomingShareIntent(intent)
        setContent {
            NotaTimbangTheme {
                ProvideAdaptiveLayout {
                    ProvideWorkspaceLayout {
                        AppRoot(
                            subscriptionManager = subscriptionManager,
                            sharedImageUriFlow = _sharedImageUri.asStateFlow(),
                            onConsumeSharedImage = { _sharedImageUri.value = null }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Firebase.auth.currentUser?.uid?.let { uid ->
            subscriptionManager.validateOnResume(uid)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::subscriptionManager.isInitialized) {
            subscriptionManager.release()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mime = intent.type.orEmpty()
        if (!mime.startsWith("image/")) return
        val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (uri != null) {
            _sharedImageUri.value = uri
        }
    }
}

@Composable
private fun AppRoot(
    subscriptionManager: SubscriptionManager,
    sharedImageUriFlow: StateFlow<Uri?>,
    onConsumeSharedImage: () -> Unit
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ })
    } else {
        key(user.uid) {
            AuthenticatedAppNav(
                subscriptionManager = subscriptionManager,
                currentUserId = user.uid,
                userDisplayName = user.displayName,
                userEmail = user.email,
                sharedImageUriFlow = sharedImageUriFlow,
                onConsumeSharedImage = onConsumeSharedImage
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppNav(
    subscriptionManager: SubscriptionManager,
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?,
    sharedImageUriFlow: StateFlow<Uri?>,
    onConsumeSharedImage: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val secureKeyStore = remember(context) { SecureKeyStore(context) }
    val appPrefsStore = remember(context) { AppPreferencesStore(context) }
    var isAdminSessionVerified by remember(currentUserId) {
        mutableStateOf(appPrefsStore.isAdminSessionVerified(currentUserId))
    }

    // Validate 90-day trial / device anti-abuse / Play Billing whenever authenticated session loads
    LaunchedEffect(currentUserId) {
        subscriptionManager.validateOnResume(currentUserId)
    }

    val subscriptionState by subscriptionManager.uiState.collectAsStateWithLifecycle()
    val canAdminWrite = subscriptionState.canAdminWrite
    var paywallReason by remember { mutableStateOf<String?>(null) }

    val appViewModel: AppViewModel = viewModel(
        key = "app_vm_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirestoreProvider.getInstance(app)
                AppViewModel(
                    appContext = app,
                    repository = NotaRepository(db),
                    localMirrorRepository = LocalMirrorRepository(app),
                    backupRestorer = FirestoreBackupRestorer(db),
                    driveSyncService = GoogleDriveSheetsSyncService(),
                    driveSyncPrefsStore = DriveSyncPrefsStore(app),
                    networkMonitor = NetworkMonitor(app),
                    cloudSyncRepository = CloudSyncRepository(),
                    deviceIdentityStore = DeviceIdentityStore(app),
                    currentUserId = currentUserId,
                    coordinationRepository = CoordinationRepository(db),
                    syncCursorStore = SyncCursorStore(app)
                )
            }
        }
    )

    val storeViewModel: StoreViewModel = viewModel(
        key = "store_vm_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirestoreProvider.getInstance(app)
                StoreViewModel(
                    appContext = app,
                    notaRepository = NotaRepository(db),
                    appViewModel = appViewModel,
                    localMirrorRepository = LocalMirrorRepository(app),
                    syncCursorStore = SyncCursorStore(app)
                )
            }
        }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, appViewModel, storeViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                appViewModel.syncAllDeltaNow(force = false)
                storeViewModel.syncStoreDelta(force = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val deviceAccessState by appViewModel.deviceAccessState.collectAsStateWithLifecycle()
    val workspaceAccessMode by appViewModel.workspaceAccessMode.collectAsStateWithLifecycle()
    val activeWorkspaceUid by appViewModel.activeWorkspaceUid.collectAsStateWithLifecycle()
    val activeDeviceDisplayName by appViewModel.activeDeviceDisplayName.collectAsStateWithLifecycle()
    val allowStaffEceran by appViewModel.allowStaffEceran.collectAsStateWithLifecycle()
    val staffLink by appViewModel.staffLink.collectAsStateWithLifecycle()
    val effectiveBusinessName by appViewModel.effectiveBusinessName.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()

    val isStaffWorkspace = workspaceAccessMode == WorkspaceAccessMode.STAFF_EMAIL_LINKED ||
        workspaceAccessMode == WorkspaceAccessMode.STAFF_PIN_LOCKED

    LaunchedEffect(activeWorkspaceUid, isStaffWorkspace) {
        if (activeWorkspaceUid.isNotBlank()) {
            storeViewModel.bindWorkspace(activeWorkspaceUid, isStaffWorkspace)
        }
    }

    if (!deviceAccessState.isInitialized) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Memverifikasi akses perangkat...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    if (workspaceAccessMode == WorkspaceAccessMode.STAFF_REVOKED) {
        StaffRevokedScreen(
            appViewModel = appViewModel,
            adminEmail = staffLink?.adminEmail.orEmpty(),
            businessName = staffLink?.businessName.orEmpty().ifBlank { effectiveBusinessName },
            onSignOutConfirmed = {
                appPrefsStore.clearAdminSessionVerification()
                signOutFromApp(
                    credentialManager = credentialManager,
                    scope = scope
                )
            }
        )
        return
    }

    // Post-login Role Selection Gate ("Admin User" vs "Untuk Karyawan")
    if (workspaceAccessMode == WorkspaceAccessMode.ADMIN && !isAdminSessionVerified) {
        PostLoginRoleGateScreen(
            appViewModel = appViewModel,
            userDisplayName = userDisplayName,
            userEmail = userEmail,
            hasAdminPin = deviceAccessState.hasAdminPin,
            onAdminVerified = {
                appPrefsStore.markAdminSessionVerified(currentUserId)
                isAdminSessionVerified = true
            },
            onSignOut = {
                appPrefsStore.clearAdminSessionVerification()
                signOutFromApp(
                    credentialManager = credentialManager,
                    scope = scope
                )
            }
        )
        return
    }

    val coordinationViewModel: CoordinationViewModel = viewModel(
        key = "coord_vm_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirestoreProvider.getInstance(app)
                CoordinationViewModel(
                    appContext = app,
                    coordinationRepository = CoordinationRepository(db),
                    currentUserId = currentUserId,
                    currentDeviceId = appViewModel.currentDeviceId,
                    activeWorkspaceUidFlow = appViewModel.activeWorkspaceUid,
                    accessModeFlow = appViewModel.workspaceAccessMode,
                    activeDeviceNameFlow = appViewModel.activeDeviceDisplayName,
                    isOnlineFlow = appViewModel.isOnline
                )
            }
        }
    )

    val intercomState by coordinationViewModel.intercomState.collectAsStateWithLifecycle()
    val incomingInvasiveStaffCall by coordinationViewModel.incomingInvasiveStaffCall.collectAsStateWithLifecycle()
    val incomingSilentAdminCall by coordinationViewModel.incomingSilentAdminCall.collectAsStateWithLifecycle()
    val relevantStaffOrders by coordinationViewModel.relevantOrdersForStaff.collectAsStateWithLifecycle()
    val unackedOrderCount by coordinationViewModel.unacknowledgedOrderCount.collectAsStateWithLifecycle()
    val viewingOrderImage by coordinationViewModel.viewingOrderImage.collectAsStateWithLifecycle()
    val loadingOrderImage by coordinationViewModel.loadingOrderImage.collectAsStateWithLifecycle()
    val sharedImageUri by sharedImageUriFlow.collectAsStateWithLifecycle()

    val nota30ViewModel: NotaViewModel = viewModel(
        key = "nota30_vm_$currentUserId",
        factory = viewModelFactory {
            initializer { NotaViewModel(gridCapacity = NotaUiState.CAPACITY_30) }
        }
    )

    val notaEceranViewModel: NotaViewModel = viewModel(
        key = "nota_eceran_vm_$currentUserId",
        factory = viewModelFactory {
            initializer { NotaViewModel(gridCapacity = NotaUiState.CAPACITY_ECERAN) }
        }
    )

    val nota300ViewModel: NotaViewModel = viewModel(
        key = "nota300_vm_$currentUserId",
        factory = viewModelFactory {
            initializer { NotaViewModel(gridCapacity = NotaUiState.CAPACITY_300) }
        }
    )

    // =========================================================================
    // STAFF MODE — Unified 5-Button Interface (Kasir Penjualan & Cek Buku Stok
    // merged directly above Nota Eceran, Nota 30, Nota 300; NO Mode POS switch).
    // =========================================================================
    if (isStaffWorkspace) {
        var showStaffOrdersDialog by remember { mutableStateOf(false) }
        val staffMicLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                coordinationViewModel.startStaffIntercomCallToAdmin()
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            StaffLockedFlow(
                appViewModel = appViewModel,
                storeViewModel = storeViewModel,
                nota30ViewModel = nota30ViewModel,
                notaEceranViewModel = notaEceranViewModel,
                nota300ViewModel = nota300ViewModel,
                currentActorName = activeDeviceDisplayName.ifBlank { userDisplayName ?: "Karyawan" },
                allowStaffEceran = allowStaffEceran,
                isEmailLinkedStaff = true,
                unackedOrderCount = unackedOrderCount,
                onOpenStaffOrders = { showStaffOrdersDialog = true },
                onCallAdminIntercom = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        coordinationViewModel.startStaffIntercomCallToAdmin()
                    } else {
                        staffMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onUnlinkStaffAccount = {
                    appPrefsStore.clearAdminSessionVerification()
                    appViewModel.unlinkFromAdminWorkspace()
                }
            )

            if (incomingInvasiveStaffCall != null || intercomState.activeSession != null) {
                StaffInvasiveIntercomOverlay(
                    incomingSession = incomingInvasiveStaffCall,
                    intercomState = intercomState,
                    onAnswer = { session -> coordinationViewModel.answerIntercomSession(session) },
                    onToggleMute = { coordinationViewModel.toggleIntercomMute() },
                    onToggleSpeaker = { coordinationViewModel.toggleIntercomSpeaker() },
                    onEndCall = { session -> coordinationViewModel.endActiveIntercomSession(session) }
                )
            }

            if (showStaffOrdersDialog) {
                StaffOrderSheetDialog(
                    orders = relevantStaffOrders,
                    myMemberKeys = coordinationViewModel.myMemberKeys,
                    onAcknowledge = { order -> coordinationViewModel.acknowledgeOrder(order) },
                    onToggleItemChecked = { order, itemId ->
                        coordinationViewModel.toggleOrderItemChecked(order, itemId)
                    },
                    onOpenOrderImage = { order -> coordinationViewModel.openOrderImage(order) },
                    onDismiss = { showStaffOrdersDialog = false }
                )
            }

            PinchZoomImageDialog(
                imageData = viewingOrderImage,
                isLoading = loadingOrderImage,
                onDismiss = { coordinationViewModel.closeOrderImageViewer() }
            )
        }
        return
    }

    // =========================================================================
    // ADMIN MODE (DUAL-MODE WORKSPACE + GLOBAL READ-ONLY GUARD + VOICE ASSISTANT)
    // =========================================================================
    val salesViewModel: SalesViewModel = viewModel(
        key = "sales_vm_$currentUserId",
        factory = viewModelFactory {
            initializer { SalesViewModel() }
        }
    )

    val pendingDraftCount by appViewModel.pendingDraftCount.collectAsStateWithLifecycle()
    val weighingOnlyMode by appViewModel.weighingOnlyMode.collectAsStateWithLifecycle()
    val financialSummary by appViewModel.financialSummary.collectAsStateWithLifecycle()
    val multiAccountSnapshot by appViewModel.multiAccountSnapshot.collectAsStateWithLifecycle()
    val partySummaries by appViewModel.partySummaries.collectAsStateWithLifecycle()
    val storeProducts by storeViewModel.products.collectAsStateWithLifecycle()

    var showTabletIncomeDialog by remember { mutableStateOf(false) }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val rootAdaptive = LocalAdaptiveLayout.current

    // Startup view driven by Settings -> General -> Default View preference
    var workspaceMode by rememberSaveable(rootAdaptive.isDualViewCapable) {
        val pref = appPrefsStore.getDefaultStartupView()
        val initial = when (pref) {
            DefaultStartupView.HASIL_BUMI -> WorkspaceDisplayMode.HASIL_BUMI_ONLY
            DefaultStartupView.TOKO -> WorkspaceDisplayMode.TOKO_ONLY
            DefaultStartupView.DUAL_VIEW_TABLET -> if (rootAdaptive.isDualViewCapable) {
                WorkspaceDisplayMode.DUAL_VIEW
            } else {
                WorkspaceDisplayMode.HASIL_BUMI_ONLY
            }
        }
        mutableStateOf(initial)
    }
    var requestedStoreTab by remember { mutableStateOf<Int?>(null) }
    var voicePrefillStoreSale by remember { mutableStateOf<StorePosVoicePrefill?>(null) }
    var voiceAutoPrintEceran by remember { mutableStateOf(false) }
    var pendingRiwayatDeleteTab by remember { mutableStateOf(0) }
    var pendingRiwayatDeleteId by remember { mutableStateOf<String?>(null) }
    var pendingStoreHistoryDelete by remember { mutableStateOf<StoreHistoryDeleteRequest?>(null) }
    var customerShortcutReturnName by remember { mutableStateOf<String?>(null) }
    var pendingOpenCustomerHistoryName by remember { mutableStateOf<String?>(null) }

    val showRail = rootAdaptive.isMediumOrLarger && workspaceMode == WorkspaceDisplayMode.HASIL_BUMI_ONLY
    var isSidebarExpanded by rememberSaveable(rootAdaptive.isExpanded) {
        mutableStateOf(rootAdaptive.isExpanded)
    }

    var settingsInitialTab by rememberSaveable { mutableStateOf(SettingsTab.GENERAL.index) }

    val openPaywall: (String) -> Unit = { reason -> paywallReason = reason }

    val writeProtectedRoutes = remember {
        setOf(
            ROUTE_NOTA_TIMBANG_30,
            ROUTE_NOTA_ECERAN,
            ROUTE_NOTA_TIMBANG_300,
            ROUTE_PENJUALAN,
            ROUTE_PENGELUARAN,
            ROUTE_ACTION_CATAT_PEMASUKAN
        )
    }

    val navigateTopLevel: (String) -> Unit = { targetRoute ->
        if (!canAdminWrite && targetRoute in writeProtectedRoutes) {
            openPaywall("Mode Baca Saja aktif: Masa berlaku berakhir. Silakan berlangganan untuk menambah atau mengubah transaksi.")
        } else if (targetRoute == ROUTE_ACTION_CATAT_PEMASUKAN) {
            showTabletIncomeDialog = true
        } else if (currentRoute != targetRoute) {
            customerShortcutReturnName = null
            navController.navigate(targetRoute) {
                popUpTo(ROUTE_DASHBOARD) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val openSettingsTab: (Int) -> Unit = { tabIndex ->
        settingsInitialTab = tabIndex.coerceIn(0, SettingsTab.entries.lastIndex)
        if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) {
            workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
        }
        navigateTopLevel(ROUTE_SETTINGS)
    }

    // Module 4: Hands-Free Voice Controller wired across Hasil Bumi, Non-Ops & Mode Toko
    val voiceController = remember(context, secureKeyStore) {
        HandsFreeVoiceController(context, scope, secureKeyStore)
    }
    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }
    val voiceState by voiceController.state.collectAsStateWithLifecycle()

    voiceController.canAdminWriteProvider = { canAdminWrite }
    voiceController.knownCustomersProvider = { partySummaries.map { it.name } }
    voiceController.knownStoreProductsProvider = { storeProducts.map { it.name } }
    voiceController.onRequirePaywall = { msg -> openPaywall(msg) }
    voiceController.onCommandParsed = { parsed ->
        when {
            parsed.stage == VoiceCommandStage.CANCEL -> {
                voicePrefillStoreSale = StorePosVoicePrefill(resetOnly = true)
                voiceAutoPrintEceran = false
                "Formulir dibatalkan dan direset."
            }
            parsed.actionId == "hb_nota_eceran" -> {
                if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) {
                    workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                }
                navigateTopLevel(ROUTE_NOTA_ECERAN)
                val firstItem = parsed.items.firstOrNull()
                if (firstItem != null && firstItem.qty > 0.0) {
                    val readyToCommit = notaEceranViewModel.applyVoiceEceranCommand(
                        commodityName = firstItem.productName,
                        weightKg = firstItem.qty,
                        pricePerKg = firstItem.unitPriceOverride,
                        sellerName = parsed.customerName,
                        paymentMethod = parsed.paymentMethod
                    )
                    if (parsed.stage == VoiceCommandStage.COMMIT_AND_PRINT && readyToCommit) {
                        voiceAutoPrintEceran = true
                        notaEceranViewModel.saveTransaction { tx, draftId ->
                            appViewModel.saveWeighingTransaction(tx, draftId)
                        }
                        parsed.spokenReply.ifBlank {
                            "Nota Beli Eceran ${firstItem.productName} disimpan dan siap dicetak."
                        }
                    } else {
                        parsed.spokenReply.ifBlank {
                            "Nota Beli Eceran ${firstItem.productName} sudah diisi. Silakan periksa dan simpan."
                        }
                    }
                } else {
                    "Membuka Nota Beli Eceran."
                }
            }
            parsed.actionId == "toko_pos_jual" || parsed.stage == VoiceCommandStage.PARTIAL_FILL || parsed.stage == VoiceCommandStage.COMMIT_AND_PRINT -> {
                if (!rootAdaptive.isDualViewCapable) {
                    workspaceMode = WorkspaceDisplayMode.TOKO_ONLY
                }
                requestedStoreTab = 0
                val payMode = when (parsed.paymentMethod) {
                    "CASH" -> StorePosPaymentMode.CASH
                    "BANK" -> StorePosPaymentMode.BANK
                    "CREDIT" -> StorePosPaymentMode.CREDIT
                    else -> null
                }
                voicePrefillStoreSale = StorePosVoicePrefill(
                    customerName = parsed.customerName,
                    items = parsed.items.map { StorePosVoiceItemRequest(it.productName, it.qty, it.unitPriceOverride) },
                    paymentMode = payMode,
                    autoCommitAndPrint = parsed.stage == VoiceCommandStage.COMMIT_AND_PRINT
                )
                parsed.spokenReply.ifBlank { "Keranjang kasir toko diperbarui. Silakan konfirmasi pembayaran." }
            }
            parsed.actionId == "toko_cek_stok" -> {
                if (!rootAdaptive.isDualViewCapable) workspaceMode = WorkspaceDisplayMode.TOKO_ONLY
                requestedStoreTab = 1
                "Membuka daftar stok barang toko."
            }
            parsed.actionId == "toko_beli_stok" -> {
                if (!rootAdaptive.isDualViewCapable) workspaceMode = WorkspaceDisplayMode.TOKO_ONLY
                requestedStoreTab = 2
                "Membuka menu pembelian stok supplier."
            }
            parsed.actionId == "toko_review_massal" -> {
                if (!rootAdaptive.isDualViewCapable) workspaceMode = WorkspaceDisplayMode.TOKO_ONLY
                requestedStoreTab = 4
                "Membuka daftar review nota karyawan toko."
            }
            parsed.actionId in setOf("nonops_capex", "nonops_prive", "nonops_pribadi") -> {
                if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                navigateTopLevel(ROUTE_NON_OPERATIONAL)
                "Membuka pencatatan Keuangan Non-Operasional."
            }
            parsed.actionId == "hb_laporan_neraca" -> {
                if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                navigateTopLevel(ROUTE_LAPORAN_GLOBAL)
                "Membuka Laporan Laba Rugi dan Neraca."
            }
            parsed.actionId == "hb_nota_30" -> {
                if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                navigateTopLevel(ROUTE_NOTA_TIMBANG_30)
                "Membuka Nota Timbang 30 Karung."
            }
            parsed.actionId == "hb_nota_300" -> {
                if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                navigateTopLevel(ROUTE_NOTA_TIMBANG_300)
                "Membuka Nota Timbang 300 Karung."
            }
            parsed.actionId == "hb_penjualan_fifo" -> {
                if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                navigateTopLevel(ROUTE_PENJUALAN)
                "Membuka Penjualan Hasil Bumi."
            }
            parsed.actionId == "hb_pengeluaran" -> {
                if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                navigateTopLevel(ROUTE_PENGELUARAN)
                "Membuka Catatan Pengeluaran."
            }
            parsed.actionId == "hb_kasbon_utang" -> {
                if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                navigateTopLevel(ROUTE_CUSTOMERS)
                "Membuka Catatan Nasabah dan Kasbon."
            }
            else -> parsed.spokenReply
        }
    }

    val voiceMicPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) voiceController.startHandsFreeLoop()
    }

    val toggleVoiceHandsFree: () -> Unit = {
        if (voiceState.isActive) {
            voiceController.stopHandsFreeLoop()
        } else if (!secureKeyStore.isGeminiKeyValidated()) {
            openSettingsTab(SettingsTab.VOICE_AI.index)
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) voiceController.startHandsFreeLoop()
            else voiceMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val railDestinations = remember(pendingDraftCount, weighingOnlyMode) {
        buildAdminRailDestinations(
            dashboardRoute = ROUTE_DASHBOARD,
            nota30Route = ROUTE_NOTA_TIMBANG_30,
            notaEceranRoute = ROUTE_NOTA_ECERAN,
            nota300Route = ROUTE_NOTA_TIMBANG_300,
            draftQueueRoute = ROUTE_DRAFT_QUEUE,
            pendingDraftCount = pendingDraftCount,
            weighingRecordsRoute = ROUTE_WEIGHING_RECORDS,
            orderIntercomRoute = ROUTE_ORDER_INTERCOM,
            weighingOnlyMode = weighingOnlyMode,
            salesRoute = ROUTE_PENJUALAN,
            expensesRoute = ROUTE_PENGELUARAN,
            incomeOtherRoute = ROUTE_ACTION_CATAT_PEMASUKAN,
            bukuBesarRoute = ROUTE_BUKU_BESAR,
            customersRoute = ROUTE_CUSTOMERS,
            riwayatRoute = ROUTE_RIWAYAT,
            historicalSummaryRoute = ROUTE_REKAP_HISTORIS,
            settingsRoute = ROUTE_SETTINGS
        )
    }

    LaunchedEffect(sharedImageUri) {
        val uri = sharedImageUri
        if (uri != null) {
            coordinationViewModel.onIncomingSharedImage(uri)
            onConsumeSharedImage()
            navigateTopLevel(ROUTE_ORDER_INTERCOM)
        }
    }

    val activeSidebarWidth = if (!showRail) {
        0.dp
    } else if (isSidebarExpanded) {
        SIDEBAR_EXPANDED_WIDTH
    } else {
        SIDEBAR_COLLAPSED_WIDTH
    }

    val hasilBumiPaneAdaptive = remember(rootAdaptive, workspaceMode, showRail, activeSidebarWidth) {
        if (workspaceMode == WorkspaceDisplayMode.DUAL_VIEW && rootAdaptive.isDualViewCapable) {
            val halfW = (rootAdaptive.availableWidthDp / 2f).coerceAtLeast(360.dp)
            rootAdaptive.copy(
                widthClass = WindowWidthClass.COMPACT,
                availableWidthDp = halfW,
                isNavigationRailVisible = false,
                sidebarWidthDp = 0.dp
            )
        } else {
            rootAdaptive.copy(
                isNavigationRailVisible = showRail,
                sidebarWidthDp = activeSidebarWidth
            )
        }
    }

    val hasilBumiPaneContent: @Composable () -> Unit = {
        Row(modifier = Modifier.fillMaxSize()) {
            if (showRail) {
                AdminNavigationRail(
                    currentRoute = currentRoute,
                    destinations = railDestinations,
                    onSelectRoute = navigateTopLevel,
                    isExpanded = isSidebarExpanded,
                    onToggleExpanded = { isSidebarExpanded = !isSidebarExpanded },
                    businessTitle = businessProfile.businessName
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                CompositionLocalProvider(LocalAdaptiveLayout provides hasilBumiPaneAdaptive) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_DASHBOARD
                    ) {
                        composable(ROUTE_DASHBOARD) {
                            DashboardScreen(
                                appViewModel = appViewModel,
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                onNavigateToNota30 = { navigateTopLevel(ROUTE_NOTA_TIMBANG_30) },
                                onNavigateToNotaEceran = { navigateTopLevel(ROUTE_NOTA_ECERAN) },
                                onNavigateToNota300 = { navigateTopLevel(ROUTE_NOTA_TIMBANG_300) },
                                onNavigateToDraftQueue = { navigateTopLevel(ROUTE_DRAFT_QUEUE) },
                                onNavigateToSales = { navigateTopLevel(ROUTE_PENJUALAN) },
                                onNavigateToExpenses = { navigateTopLevel(ROUTE_PENGELUARAN) },
                                onNavigateToBukuBesar = { navigateTopLevel(ROUTE_BUKU_BESAR) },
                                onNavigateToNonOperational = { navigateTopLevel(ROUTE_NON_OPERATIONAL) },
                                onNavigateToCashMutation = { method ->
                                    navController.navigate(
                                        if (method == PaymentMethod.CASH) ROUTE_CASH_MUTATION_CASH else ROUTE_CASH_MUTATION_BANK
                                    )
                                },
                                onNavigateToCustomers = { navigateTopLevel(ROUTE_CUSTOMERS) },
                                onNavigateToReceivableList = { navController.navigate(ROUTE_DEBT_RECEIVABLE) },
                                onNavigateToPayableList = { navController.navigate(ROUTE_DEBT_PAYABLE) },
                                onNavigateToRiwayat = { navigateTopLevel(ROUTE_RIWAYAT) },
                                onNavigateToHistoricalSummary = { navigateTopLevel(ROUTE_REKAP_HISTORIS) },
                                onNavigateToSettings = { tabIndex -> openSettingsTab(tabIndex) },
                                onNavigateToWeighingRecords = { navigateTopLevel(ROUTE_WEIGHING_RECORDS) },
                                onNavigateToOrderIntercom = { navigateTopLevel(ROUTE_ORDER_INTERCOM) },
                                subscriptionState = subscriptionState,
                                onOpenPaywall = { openPaywall("Aktifkan Langganan Premium untuk membuka akses tulis penuh & Restore data.") },
                                showStoreSwitchButton = !rootAdaptive.isDualViewCapable,
                                onSwitchToStoreMode = { workspaceMode = WorkspaceDisplayMode.TOKO_ONLY },
                                isVoiceHandsFreeActive = voiceState.isActive,
                                onToggleVoiceHandsFree = toggleVoiceHandsFree,
                                onSignOutConfirmed = {
                                    appPrefsStore.clearAdminSessionVerification()
                                    signOutFromApp(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }

                        composable(ROUTE_NOTA_TIMBANG_30) {
                            NotaTimbangScreen(
                                appViewModel = appViewModel,
                                notaViewModel = nota30ViewModel,
                                onNavigateBack = {
                                    customerShortcutReturnName = null
                                    navController.popBackStack()
                                },
                                onOpenCommodityManager = { openSettingsTab(SettingsTab.COMMODITIES.index) },
                                onReturnAfterSave = customerShortcutReturnName?.let { targetName ->
                                    {
                                        pendingOpenCustomerHistoryName = targetName
                                        customerShortcutReturnName = null
                                        navigateTopLevel(ROUTE_CUSTOMERS)
                                    }
                                }
                            )
                        }

                        composable(ROUTE_NOTA_ECERAN) {
                            NotaEceranScreen(
                                appViewModel = appViewModel,
                                notaViewModel = notaEceranViewModel,
                                onNavigateBack = {
                                    customerShortcutReturnName = null
                                    navController.popBackStack()
                                },
                                voiceAutoPrintPending = voiceAutoPrintEceran,
                                onConsumeVoiceAutoPrint = { voiceAutoPrintEceran = false },
                                onReturnAfterSave = customerShortcutReturnName?.let { targetName ->
                                    {
                                        pendingOpenCustomerHistoryName = targetName
                                        customerShortcutReturnName = null
                                        navigateTopLevel(ROUTE_CUSTOMERS)
                                    }
                                }
                            )
                        }

                        composable(ROUTE_NOTA_TIMBANG_300) {
                            NotaTimbangScreen(
                                appViewModel = appViewModel,
                                notaViewModel = nota300ViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenCommodityManager = { openSettingsTab(SettingsTab.COMMODITIES.index) },
                                onSendToSales = { draft ->
                                    salesViewModel.applyWeighingDraft(draft)
                                    navigateTopLevel(ROUTE_PENJUALAN)
                                }
                            )
                        }

                        composable(ROUTE_DRAFT_QUEUE) {
                            DraftQueueScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onEditEceranInForm = { draft ->
                                    if (!canAdminWrite) {
                                        openPaywall("Menyetujui draf karyawan memerlukan langganan aktif.")
                                    } else {
                                        notaEceranViewModel.loadFromWeighingDraft(draft)
                                        navigateTopLevel(ROUTE_NOTA_ECERAN)
                                    }
                                },
                                onProcessNota30Purchase = { draft ->
                                    if (!canAdminWrite) {
                                        openPaywall("Menyetujui draf karyawan memerlukan langganan aktif.")
                                    } else {
                                        nota30ViewModel.loadFromWeighingDraft(draft)
                                        navigateTopLevel(ROUTE_NOTA_TIMBANG_30)
                                    }
                                },
                                onProcessNota300Purchase = { draft ->
                                    if (!canAdminWrite) {
                                        openPaywall("Menyetujui draf karyawan memerlukan langganan aktif.")
                                    } else {
                                        nota300ViewModel.loadFromWeighingDraft(draft)
                                        navigateTopLevel(ROUTE_NOTA_TIMBANG_300)
                                    }
                                },
                                onProcessAsSale = { draft ->
                                    if (!canAdminWrite) {
                                        openPaywall("Menyetujui draf karyawan memerlukan langganan aktif.")
                                    } else {
                                        salesViewModel.applyWeighingDraft(draft.toWeighingSaleDraft())
                                        navigateTopLevel(ROUTE_PENJUALAN)
                                    }
                                }
                            )
                        }

                        composable(ROUTE_WEIGHING_RECORDS) {
                            WeighingRecordsScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_ORDER_INTERCOM) {
                            OrderIntercomScreen(
                                appViewModel = appViewModel,
                                coordinationViewModel = coordinationViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_UPLINE_DOWNLINE) {
                            UplineDownlineScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_PENJUALAN) {
                            SalesScreen(
                                appViewModel = appViewModel,
                                salesViewModel = salesViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenNota300ForSale = { navigateTopLevel(ROUTE_NOTA_TIMBANG_300) },
                                onWeighingDraftConsumed = {
                                    nota300ViewModel.resetForm()
                                }
                            )
                        }

                        composable(ROUTE_PENGELUARAN) {
                            ExpenseBookScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToGlobalReport = { navigateTopLevel(ROUTE_LAPORAN_GLOBAL) }
                            )
                        }

                        composable(ROUTE_KELOLA_BARANG) {
                            CommodityManagerScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_BUKU_BESAR) {
                            BukuBesarScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToExpenses = { navigateTopLevel(ROUTE_PENGELUARAN) },
                                onNavigateToCashMutation = { method ->
                                    navController.navigate(
                                        if (method == PaymentMethod.CASH) ROUTE_CASH_MUTATION_CASH else ROUTE_CASH_MUTATION_BANK
                                    )
                                },
                                canWrite = canAdminWrite,
                                onRequireUpgrade = openPaywall
                            )
                        }

                        composable(ROUTE_LAPORAN_GLOBAL) {
                            BukuBesarScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToExpenses = { navigateTopLevel(ROUTE_PENGELUARAN) },
                                onNavigateToCashMutation = { method ->
                                    navController.navigate(
                                        if (method == PaymentMethod.CASH) ROUTE_CASH_MUTATION_CASH else ROUTE_CASH_MUTATION_BANK
                                    )
                                },
                                initialTab = 2,
                                canWrite = canAdminWrite,
                                onRequireUpgrade = openPaywall
                            )
                        }

                        composable(ROUTE_NON_OPERATIONAL) {
                            BukuBesarScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToExpenses = { navigateTopLevel(ROUTE_PENGELUARAN) },
                                onNavigateToCashMutation = { method ->
                                    navController.navigate(
                                        if (method == PaymentMethod.CASH) ROUTE_CASH_MUTATION_CASH else ROUTE_CASH_MUTATION_BANK
                                    )
                                },
                                initialTab = 3,
                                canWrite = canAdminWrite,
                                onRequireUpgrade = openPaywall
                            )
                        }

                        composable(ROUTE_CASH_MUTATION_CASH) {
                            CashMutationScreen(
                                appViewModel = appViewModel,
                                initialAccount = PaymentMethod.CASH,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_CASH_MUTATION_BANK) {
                            CashMutationScreen(
                                appViewModel = appViewModel,
                                initialAccount = PaymentMethod.BANK,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_CUSTOMERS) {
                            CustomerDirectoryScreen(
                                appViewModel = appViewModel,
                                storeViewModel = storeViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                initialOpenPartyName = pendingOpenCustomerHistoryName,
                                onConsumeInitialOpenParty = { pendingOpenCustomerHistoryName = null },
                                onShortcutTimbangEceran = { sellerName ->
                                    if (!canAdminWrite) {
                                        openPaywall("Mode Baca Saja aktif: Masa berlaku berakhir. Silakan berlangganan untuk menambah transaksi.")
                                    } else {
                                        notaEceranViewModel.prefillForCustomerShortcut(sellerName)
                                        navigateTopLevel(ROUTE_NOTA_ECERAN)
                                        customerShortcutReturnName = sellerName
                                    }
                                },
                                onShortcutNota30 = { sellerName ->
                                    if (!canAdminWrite) {
                                        openPaywall("Mode Baca Saja aktif: Masa berlaku berakhir. Silakan berlangganan untuk menambah transaksi.")
                                    } else {
                                        nota30ViewModel.prefillForCustomerShortcut(sellerName)
                                        navigateTopLevel(ROUTE_NOTA_TIMBANG_30)
                                        customerShortcutReturnName = sellerName
                                    }
                                },
                                onNavigateToHasilBumiRiwayatDelete = { tabIndex, targetId ->
                                    pendingRiwayatDeleteTab = tabIndex
                                    pendingRiwayatDeleteId = targetId
                                    navigateTopLevel(ROUTE_RIWAYAT)
                                },
                                onNavigateToStoreHistoryDelete = { isSale, targetId, searchHint ->
                                    pendingStoreHistoryDelete = StoreHistoryDeleteRequest(
                                        isSale = isSale,
                                        targetId = targetId,
                                        searchQuery = searchHint
                                    )
                                    if (workspaceMode == WorkspaceDisplayMode.HASIL_BUMI_ONLY) {
                                        workspaceMode = if (rootAdaptive.isDualViewCapable) {
                                            WorkspaceDisplayMode.DUAL_VIEW
                                        } else {
                                            WorkspaceDisplayMode.TOKO_ONLY
                                        }
                                    }
                                }
                            )
                        }

                        composable(ROUTE_DEBT_RECEIVABLE) {
                            DebtListScreen(
                                appViewModel = appViewModel,
                                initialMode = DebtListMode.RECEIVABLE,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_DEBT_PAYABLE) {
                            DebtListScreen(
                                appViewModel = appViewModel,
                                initialMode = DebtListMode.PAYABLE,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_RIWAYAT) {
                            RiwayatScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                initialTab = pendingRiwayatDeleteTab,
                                initialDeleteTargetId = pendingRiwayatDeleteId,
                                onConsumeInitialDeleteTarget = { pendingRiwayatDeleteId = null }
                            )
                        }

                        composable(ROUTE_REKAP_HISTORIS) {
                            HistoricalSummaryScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_DEVICES) {
                            DeviceAccessScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_DATA_BACKUP) {
                            DataBackupScreen(
                                appViewModel = appViewModel,
                                onNavigateBack = { navController.popBackStack() },
                                canImportRestore = subscriptionState.canImportRestore,
                                onRequireActiveSubscription = openPaywall,
                                onSyncDeltaNow = {
                                    appViewModel.syncAllDeltaNow(force = true)
                                    storeViewModel.syncStoreDelta(force = true)
                                }
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            UnifiedSettingsScreen(
                                appViewModel = appViewModel,
                                initialTab = settingsInitialTab,
                                canImportRestore = subscriptionState.canImportRestore,
                                onRequireActiveSubscription = openPaywall,
                                onVoiceEnabledChanged = { enabled ->
                                    if (!enabled && voiceState.isActive) {
                                        voiceController.stopHandsFreeLoop()
                                    }
                                },
                                onDefaultStartupViewChanged = { pref ->
                                    workspaceMode = when (pref) {
                                        DefaultStartupView.HASIL_BUMI -> WorkspaceDisplayMode.HASIL_BUMI_ONLY
                                        DefaultStartupView.TOKO -> WorkspaceDisplayMode.TOKO_ONLY
                                        DefaultStartupView.DUAL_VIEW_TABLET -> if (rootAdaptive.isDualViewCapable) {
                                            WorkspaceDisplayMode.DUAL_VIEW
                                        } else {
                                            WorkspaceDisplayMode.HASIL_BUMI_ONLY
                                        }
                                    }
                                },
                                onSyncDeltaNow = {
                                    appViewModel.syncAllDeltaNow(force = true)
                                    storeViewModel.syncStoreDelta(force = true)
                                },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    val storePaneAdaptive = remember(rootAdaptive, workspaceMode) {
        if (workspaceMode == WorkspaceDisplayMode.DUAL_VIEW && rootAdaptive.isDualViewCapable) {
            val halfW = (rootAdaptive.availableWidthDp / 2f).coerceAtLeast(360.dp)
            rootAdaptive.copy(
                widthClass = WindowWidthClass.COMPACT,
                availableWidthDp = halfW,
                isNavigationRailVisible = false,
                sidebarWidthDp = 0.dp
            )
        } else {
            rootAdaptive.copy(
                isNavigationRailVisible = false,
                sidebarWidthDp = 0.dp
            )
        }
    }

    val storePaneContent: @Composable () -> Unit = {
        CompositionLocalProvider(LocalAdaptiveLayout provides storePaneAdaptive) {
            StoreWorkspaceHost(
                appViewModel = appViewModel,
                storeViewModel = storeViewModel,
                coordinationViewModel = coordinationViewModel,
                profile = businessProfile,
                isStaffRole = false,
                canAdminWrite = canAdminWrite,
                currentActorName = userDisplayName?.takeIf { it.isNotBlank() } ?: "Admin",
                showSwitchToHasilBumiButton = !rootAdaptive.isDualViewCapable,
                onSwitchToHasilBumi = { workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY },
                onRequireUpgrade = openPaywall,
                voicePrefillSaleTrigger = voicePrefillStoreSale,
                onConsumeVoicePrefill = { voicePrefillStoreSale = null },
                requestedTabIndex = requestedStoreTab,
                onConsumeRequestedTab = { requestedStoreTab = null },
                onNavigateToHasilBumiRiwayatDelete = { tabIndex, targetId ->
                    pendingRiwayatDeleteTab = tabIndex
                    pendingRiwayatDeleteId = targetId
                    if (workspaceMode == WorkspaceDisplayMode.TOKO_ONLY) {
                        workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY
                    }
                    navigateTopLevel(ROUTE_RIWAYAT)
                },
                pendingHistoryDeleteRequest = pendingStoreHistoryDelete,
                onConsumePendingHistoryDeleteRequest = { pendingStoreHistoryDelete = null },
                applyStatusBarPadding = !rootAdaptive.isDualViewCapable
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Tablet Dual-View Mode Switcher Bar (>= 768dp)
            if (rootAdaptive.isDualViewCapable) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = workspaceMode == WorkspaceDisplayMode.DUAL_VIEW,
                                onClick = { workspaceMode = WorkspaceDisplayMode.DUAL_VIEW },
                                leadingIcon = { Icon(Icons.Filled.Splitscreen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Dual-View 50/50", fontSize = 12.sp) },
                                modifier = Modifier.testTag("tablet_mode_dual_view")
                            )
                            FilterChip(
                                selected = workspaceMode == WorkspaceDisplayMode.HASIL_BUMI_ONLY,
                                onClick = { workspaceMode = WorkspaceDisplayMode.HASIL_BUMI_ONLY },
                                leadingIcon = { Icon(Icons.Filled.Agriculture, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Fullscreen Hasil Bumi", fontSize = 12.sp) },
                                modifier = Modifier.testTag("tablet_mode_hasil_bumi")
                            )
                            FilterChip(
                                selected = workspaceMode == WorkspaceDisplayMode.TOKO_ONLY,
                                onClick = { workspaceMode = WorkspaceDisplayMode.TOKO_ONLY },
                                leadingIcon = { Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Fullscreen Toko", fontSize = 12.sp) },
                                modifier = Modifier.testTag("tablet_mode_toko")
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = voiceState.isActive,
                                onClick = toggleVoiceHandsFree,
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (voiceState.isActive) Icons.Filled.Mic else Icons.Filled.MicOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (voiceState.isActive) "Suara Aktif" else "Suara", fontSize = 12.sp) },
                                modifier = Modifier.testTag("tablet_voice_toggle_chip")
                            )
                            if (subscriptionState.isExpired || subscriptionState.isTrial) {
                                FilterChip(
                                    selected = subscriptionState.isExpired,
                                    onClick = { openPaywall("Kelola atau upgrade paket langganan Premium Anda.") },
                                    leadingIcon = { Icon(Icons.Filled.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = {
                                        Text(
                                            text = if (subscriptionState.isExpired) "Read-Only • Upgrade" else "Trial ${subscriptionState.daysRemaining}h",
                                            fontSize = 12.sp
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Main Workspace Body (Dual-View Split-Screen vs Fullscreen Hasil Bumi vs Fullscreen Toko)
            Box(modifier = Modifier.weight(1f)) {
                when {
                    rootAdaptive.isDualViewCapable && workspaceMode == WorkspaceDisplayMode.DUAL_VIEW -> {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                hasilBumiPaneContent()
                            }
                            VerticalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                storePaneContent()
                            }
                        }
                    }
                    workspaceMode == WorkspaceDisplayMode.TOKO_ONLY -> {
                        storePaneContent()
                    }
                    else -> {
                        hasilBumiPaneContent()
                    }
                }
            }
        }

        // Live Hands-Free Voice Assistant Status Strip
        if (voiceState.isActive) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 18.dp)
                    .fillMaxWidth()
                    .testTag("hands_free_voice_status_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "Asisten Suara Aktif",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = when {
                                    voiceState.isProcessing -> "Memproses Gemini 2.5 Flash..."
                                    voiceState.isSpeaking -> "Asisten sedang berbicara..."
                                    voiceState.isListening -> "Mendengarkan perintah suara..."
                                    else -> "Mode Suara Hands-Free Aktif"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = voiceState.lastTranscript.ifBlank { voiceState.lastFeedback },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { voiceController.stopHandsFreeLoop() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Matikan Mode Suara")
                    }
                }
            }
        }

        // Admin strictly SILENT incoming intercom banner (Staff -> Admin)
        val silentCall = incomingSilentAdminCall
        if (silentCall != null) {
            AdminSilentIntercomBanner(
                session = silentCall,
                onAnswer = { session ->
                    coordinationViewModel.answerIntercomSession(session)
                    navigateTopLevel(ROUTE_ORDER_INTERCOM)
                },
                onDismiss = { sessionId ->
                    coordinationViewModel.dismissSilentAdminBanner(sessionId)
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        } else if (intercomState.activeSession != null && currentRoute != ROUTE_ORDER_INTERCOM) {
            AdminActiveIntercomMiniBar(
                intercomState = intercomState,
                onToggleMute = { coordinationViewModel.toggleIntercomMute() },
                onEndCall = { coordinationViewModel.endActiveIntercomSession() },
                onOpenIntercomScreen = { navigateTopLevel(ROUTE_ORDER_INTERCOM) },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        PinchZoomImageDialog(
            imageData = viewingOrderImage,
            isLoading = loadingOrderImage,
            onDismiss = { coordinationViewModel.closeOrderImageViewer() }
        )

        if (showTabletIncomeDialog) {
            CashJournalEntryDialog(
                initialType = CashJournalType.INCOME_OTHER,
                initialAccount = PaymentMethod.BANK,
                currentCashBalance = financialSummary.currentCashBalance,
                currentBankBalance = financialSummary.currentBankBalance,
                accountSnapshot = multiAccountSnapshot,
                onDismiss = { showTabletIncomeDialog = false },
                onSave = { entry ->
                    appViewModel.saveCashJournal(entry)
                    showTabletIncomeDialog = false
                }
            )
        }

        // Global Paywall Dialog (Module 1)
        paywallReason?.let { reason ->
            PaywallDialog(
                subscriptionState = subscriptionState,
                reasonMessage = reason,
                onSelectPlan = { productId ->
                    activity?.let { act ->
                        subscriptionManager.launchSubscriptionPurchase(act, productId)
                    }
                },
                onRestorePurchases = {
                    subscriptionManager.queryActivePurchasesAndSync(userTriggered = true)
                },
                onDismiss = { paywallReason = null }
            )
        }
    }
}
