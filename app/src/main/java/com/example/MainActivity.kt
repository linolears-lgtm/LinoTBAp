package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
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
import com.example.data.CloudSyncRepository
import com.example.data.FirestoreBackupRestorer
import com.example.data.FirestoreProvider
import com.example.data.GoogleDriveSheetsSyncService
import com.example.data.NotaRepository
import com.example.data.local.LocalMirrorRepository
import com.example.data.model.PaymentMethod
import com.example.ui.components.AdminNavigationRail
import com.example.ui.components.SIDEBAR_COLLAPSED_WIDTH
import com.example.ui.components.SIDEBAR_EXPANDED_WIDTH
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
import com.example.ui.screens.RiwayatScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.StaffLockedFlow
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.NotaTimbangTheme
import com.example.ui.theme.ProvideAdaptiveLayout
import com.example.util.DeviceIdentityStore
import com.example.util.DriveSyncPrefsStore
import com.example.util.NetworkMonitor
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.NotaUiState
import com.example.viewmodel.NotaViewModel
import com.example.viewmodel.SalesViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_NOTA_TIMBANG_30 = "nota_timbang_30"
private const val ROUTE_NOTA_ECERAN = "nota_eceran"
private const val ROUTE_NOTA_TIMBANG_300 = "nota_timbang_300"
private const val ROUTE_DRAFT_QUEUE = "draft_queue"
private const val ROUTE_PENJUALAN = "penjualan"
private const val ROUTE_PENGELUARAN = "pengeluaran"
private const val ROUTE_KELOLA_BARANG = "kelola_barang"
private const val ROUTE_BUKU_BESAR = "buku_besar"
private const val ROUTE_LAPORAN_GLOBAL = "laporan_global"
private const val ROUTE_CASH_MUTATION_CASH = "cash_mutation_cash"
private const val ROUTE_CASH_MUTATION_BANK = "cash_mutation_bank"
private const val ROUTE_CUSTOMERS = "customers"
private const val ROUTE_DEBT_RECEIVABLE = "debt_receivable"
private const val ROUTE_DEBT_PAYABLE = "debt_payable"
private const val ROUTE_RIWAYAT = "riwayat"
private const val ROUTE_REKAP_HISTORIS = "rekap_historis"
private const val ROUTE_DEVICES = "devices"
private const val ROUTE_DATA_BACKUP = "data_backup"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            NotaTimbangTheme {
                ProvideAdaptiveLayout {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ })
    } else {
        key(user.uid) {
            AuthenticatedAppNav(
                currentUserId = user.uid,
                userDisplayName = user.displayName,
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun AuthenticatedAppNav(
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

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
                    currentUserId = currentUserId
                )
            }
        }
    )

    val deviceAccessState by appViewModel.deviceAccessState.collectAsStateWithLifecycle()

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

    // Staff locked mode strictly limits access to Nota Eceran, Nota 30 (Draf), Nota 300 (Draf),
    // and Today's History with adaptive phone/tablet navigation — never allocates Admin SalesViewModel.
    if (deviceAccessState.effectiveRole.isStaff) {
        StaffLockedFlow(
            appViewModel = appViewModel,
            nota30ViewModel = nota30ViewModel,
            notaEceranViewModel = notaEceranViewModel,
            nota300ViewModel = nota300ViewModel
        )
        return
    }

    val salesViewModel: SalesViewModel = viewModel(
        key = "sales_vm_$currentUserId",
        factory = viewModelFactory {
            initializer { SalesViewModel() }
        }
    )

    val pendingDraftCount by appViewModel.pendingDraftCount.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val rootAdaptive = LocalAdaptiveLayout.current
    val showRail = rootAdaptive.isMediumOrLarger
    var isSidebarExpanded by rememberSaveable(rootAdaptive.isExpanded) {
        mutableStateOf(rootAdaptive.isExpanded)
    }

    val railDestinations = remember(pendingDraftCount) {
        buildAdminRailDestinations(
            dashboardRoute = ROUTE_DASHBOARD,
            nota30Route = ROUTE_NOTA_TIMBANG_30,
            notaEceranRoute = ROUTE_NOTA_ECERAN,
            nota300Route = ROUTE_NOTA_TIMBANG_300,
            draftQueueRoute = ROUTE_DRAFT_QUEUE,
            pendingDraftCount = pendingDraftCount,
            salesRoute = ROUTE_PENJUALAN,
            expensesRoute = ROUTE_PENGELUARAN,
            bukuBesarRoute = ROUTE_BUKU_BESAR,
            customersRoute = ROUTE_CUSTOMERS,
            riwayatRoute = ROUTE_RIWAYAT,
            historicalSummaryRoute = ROUTE_REKAP_HISTORIS,
            commoditiesRoute = ROUTE_KELOLA_BARANG,
            devicesRoute = ROUTE_DEVICES,
            backupRoute = ROUTE_DATA_BACKUP
        )
    }

    val navigateTopLevel: (String) -> Unit = { targetRoute ->
        if (currentRoute != targetRoute) {
            navController.navigate(targetRoute) {
                popUpTo(ROUTE_DASHBOARD) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val activeSidebarWidth = if (!showRail) {
        0.dp
    } else if (isSidebarExpanded) {
        SIDEBAR_EXPANDED_WIDTH
    } else {
        SIDEBAR_COLLAPSED_WIDTH
    }

    val adminPaneAdaptive = remember(rootAdaptive, showRail, activeSidebarWidth) {
        rootAdaptive.copy(
            isNavigationRailVisible = showRail,
            sidebarWidthDp = activeSidebarWidth
        )
    }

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
            CompositionLocalProvider(LocalAdaptiveLayout provides adminPaneAdaptive) {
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
                            onNavigateToCustomers = { navigateTopLevel(ROUTE_CUSTOMERS) },
                            onNavigateToReceivableList = { navController.navigate(ROUTE_DEBT_RECEIVABLE) },
                            onNavigateToPayableList = { navController.navigate(ROUTE_DEBT_PAYABLE) },
                            onNavigateToRiwayat = { navigateTopLevel(ROUTE_RIWAYAT) },
                            onNavigateToHistoricalSummary = { navigateTopLevel(ROUTE_REKAP_HISTORIS) },
                            onNavigateToCommodities = { navigateTopLevel(ROUTE_KELOLA_BARANG) },
                            onNavigateToDevices = { navigateTopLevel(ROUTE_DEVICES) },
                            onNavigateToDataBackup = { navigateTopLevel(ROUTE_DATA_BACKUP) },
                            onSignOutConfirmed = {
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
                            onNavigateBack = { navController.popBackStack() },
                            onOpenCommodityManager = { navigateTopLevel(ROUTE_KELOLA_BARANG) }
                        )
                    }

                    composable(ROUTE_NOTA_ECERAN) {
                        NotaEceranScreen(
                            appViewModel = appViewModel,
                            notaViewModel = notaEceranViewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_NOTA_TIMBANG_300) {
                        NotaTimbangScreen(
                            appViewModel = appViewModel,
                            notaViewModel = nota300ViewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onOpenCommodityManager = { navigateTopLevel(ROUTE_KELOLA_BARANG) },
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
                                notaEceranViewModel.loadFromWeighingDraft(draft)
                                navigateTopLevel(ROUTE_NOTA_ECERAN)
                            },
                            onProcessNota30Purchase = { draft ->
                                nota30ViewModel.loadFromWeighingDraft(draft)
                                navigateTopLevel(ROUTE_NOTA_TIMBANG_30)
                            },
                            onProcessNota300Purchase = { draft ->
                                nota300ViewModel.loadFromWeighingDraft(draft)
                                navigateTopLevel(ROUTE_NOTA_TIMBANG_300)
                            },
                            onProcessAsSale = { draft ->
                                salesViewModel.applyWeighingDraft(draft.toWeighingSaleDraft())
                                navigateTopLevel(ROUTE_PENJUALAN)
                            }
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
                            }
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
                            initialTab = 2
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
                            onNavigateBack = { navController.popBackStack() }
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
                            onNavigateBack = { navController.popBackStack() }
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
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
