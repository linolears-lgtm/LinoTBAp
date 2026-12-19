package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.DeliveryNote
import com.example.data.model.StaffDraftKind
import com.example.data.model.StoreSale
import com.example.data.model.SyncedWeighingDraft
import com.example.data.model.UiState
import com.example.data.model.WeighingDraft
import com.example.domain.Formatters
import com.example.ui.components.AdminPinUnlockDialog
import com.example.ui.components.PlayUpdateCheckDialog
import com.example.ui.components.PlayUpdateStatusBanner
import com.example.ui.components.PlayUpdateUiState
import com.example.ui.components.PrintReceiptOptionsDialog
import com.example.ui.components.SIDEBAR_COLLAPSED_WIDTH
import com.example.ui.components.SIDEBAR_EXPANDED_WIDTH
import com.example.ui.components.StaffNavigationRail
import com.example.ui.components.StaffSection
import com.example.ui.components.rememberPlayInAppUpdateController
import com.example.ui.components.screenScaffoldInsets
import com.example.ui.screens.riwayat.EmptyDetailPanePlaceholder
import com.example.ui.screens.store.PartialDeliveryDialog
import com.example.ui.screens.store.StoreInvoiceDetailDialog
import com.example.ui.screens.store.StoreInvoiceInspectTarget
import com.example.ui.screens.store.StoreMonochromePreviewDialog
import com.example.ui.screens.store.StorePosScreen
import com.example.ui.screens.store.StoreStockHistoryScreen
import com.example.ui.screens.store.StoreStockViewerScreen
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.StoreBrightTheme
import com.example.ui.theme.StoreSkyPrimary
import com.example.ui.theme.StoreTealSecondary
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ReceiptExporter
import com.example.util.ThermalReceiptPrinter
import com.example.viewmodel.AppViewModel
import com.example.viewmodel.NotaViewModel
import com.example.viewmodel.StoreViewModel
import java.util.Calendar

private enum class StaffHistoryFilter(val label: String) {
    ALL("Semua"),
    ECERAN("Eceran"),
    NOTA_30("Nota 30"),
    NOTA_300("Nota 300")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffLockedFlow(
    appViewModel: AppViewModel,
    storeViewModel: StoreViewModel,
    nota30ViewModel: NotaViewModel,
    notaEceranViewModel: NotaViewModel,
    nota300ViewModel: NotaViewModel,
    currentActorName: String = "Karyawan",
    allowStaffEceran: Boolean = true,
    isEmailLinkedStaff: Boolean = true,
    unackedOrderCount: Int = 0,
    onOpenStaffOrders: () -> Unit = {},
    onCallAdminIntercom: () -> Unit = {},
    onUnlinkStaffAccount: () -> Unit = {}
) {
    val playUpdateController = rememberPlayInAppUpdateController()
    val effectiveBusinessName by appViewModel.effectiveBusinessName.collectAsStateWithLifecycle()
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()
    val draftsState by appViewModel.weighingDraftsState.collectAsStateWithLifecycle()
    val financialAccounts by appViewModel.financialAccounts.collectAsStateWithLifecycle()
    val storeProducts by storeViewModel.products.collectAsStateWithLifecycle()
    val storeStockSummaries by storeViewModel.stockSummaries.collectAsStateWithLifecycle()
    val storeSales by storeViewModel.sales.collectAsStateWithLifecycle()
    val storePurchases by storeViewModel.purchases.collectAsStateWithLifecycle()
    val storeDeliveryNotes by storeViewModel.deliveryNotes.collectAsStateWithLifecycle()
    val storeStockAdjustments by storeViewModel.stockAdjustments.collectAsStateWithLifecycle()
    val storeSharedContacts by storeViewModel.sharedContacts.collectAsStateWithLifecycle()
    val rootAdaptive = LocalAdaptiveLayout.current

    var activeSection by rememberSaveable { mutableStateOf(StaffSection.HOME) }
    var staffStockHistoryProductId by rememberSaveable { mutableStateOf("") }
    var staffReceiptPreviewSale by remember { mutableStateOf<StoreSale?>(null) }
    var staffDeliveryDialogSale by remember { mutableStateOf<StoreSale?>(null) }
    var staffDeliveryPreviewNote by remember { mutableStateOf<DeliveryNote?>(null) }
    var staffInspectingInvoice by remember { mutableStateOf<StoreInvoiceInspectTarget?>(null) }

    var showPinUnlockDialog by remember { mutableStateOf(false) }
    var showUpdateCheckDialog by remember { mutableStateOf(false) }
    var showUnlinkConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(allowStaffEceran, activeSection) {
        if (!allowStaffEceran && activeSection == StaffSection.ECERAN) {
            activeSection = StaffSection.HOME
        }
    }

    val showRail = rootAdaptive.isMediumOrLarger
    var isSidebarExpanded by rememberSaveable(rootAdaptive.isExpanded) {
        mutableStateOf(rootAdaptive.isExpanded)
    }

    val (startOfTodayMillis, endOfTodayMillis) = remember {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val end = cal.timeInMillis
        start to end
    }

    val todayDrafts = remember(draftsState, startOfTodayMillis, endOfTodayMillis) {
        val all = (draftsState as? UiState.Success)?.data.orEmpty()
        all.filter { synced ->
            synced.draft.weighingDateMillis in startOfTodayMillis until endOfTodayMillis
        }
    }

    val todayStoreSalesCount = remember(storeSales, startOfTodayMillis, endOfTodayMillis) {
        storeSales.count { it.saleDateMillis in startOfTodayMillis until endOfTodayMillis }
    }

    BackHandler(enabled = activeSection != StaffSection.HOME) {
        if (activeSection == StaffSection.STORE_STOCK && staffStockHistoryProductId.isNotBlank()) {
            staffStockHistoryProductId = ""
        } else {
            activeSection = StaffSection.HOME
        }
    }

    val activeSidebarWidth = if (!showRail) {
        0.dp
    } else if (isSidebarExpanded) {
        SIDEBAR_EXPANDED_WIDTH
    } else {
        SIDEBAR_COLLAPSED_WIDTH
    }

    val staffPaneAdaptive = remember(rootAdaptive, showRail, activeSidebarWidth) {
        rootAdaptive.copy(
            isNavigationRailVisible = showRail,
            sidebarWidthDp = activeSidebarWidth
        )
    }

    val hasUpdateHighlight = playUpdateController.state is PlayUpdateUiState.Downloaded ||
        playUpdateController.state is PlayUpdateUiState.UpdateAvailable

    val openUpdateCheck: () -> Unit = {
        showUpdateCheckDialog = true
        playUpdateController.checkForUpdateAndPrompt()
    }

    val openDraftForStaffEdit: (WeighingDraft) -> Unit = { draft ->
        if (draft.canBeEditedByStaff()) {
            when (draft.resolvedDraftKind()) {
                StaffDraftKind.ECERAN -> {
                    notaEceranViewModel.loadDraftForStaffEdit(draft)
                    activeSection = StaffSection.ECERAN
                }
                StaffDraftKind.NOTA_30 -> {
                    nota30ViewModel.loadDraftForStaffEdit(draft)
                    activeSection = StaffSection.NOTA_30
                }
                StaffDraftKind.NOTA_300 -> {
                    nota300ViewModel.loadDraftForStaffEdit(draft)
                    activeSection = StaffSection.NOTA_300
                }
            }
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        if (showRail) {
            StaffNavigationRail(
                currentSection = activeSection,
                todayCount = todayDrafts.size,
                onSelectSection = { activeSection = it },
                isExpanded = isSidebarExpanded,
                onToggleExpanded = { isSidebarExpanded = !isSidebarExpanded },
                businessTitle = effectiveBusinessName,
                hasUpdateHighlight = hasUpdateHighlight,
                onRequestUpdateCheck = openUpdateCheck,
                onRequestAdminUnlock = { showPinUnlockDialog = true },
                allowEceran = allowStaffEceran,
                isEmailLinkedStaff = isEmailLinkedStaff,
                unackedOrderCount = unackedOrderCount,
                onOpenOrders = onOpenStaffOrders,
                onCallAdminIntercom = onCallAdminIntercom,
                onUnlinkStaffAccount = { showUnlinkConfirmDialog = true }
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            CompositionLocalProvider(LocalAdaptiveLayout provides staffPaneAdaptive) {
                when (activeSection) {
                    StaffSection.HOME -> {
                        StaffBerandaScreen(
                            appViewModel = appViewModel,
                            businessTitle = effectiveBusinessName,
                            todayDrafts = todayDrafts,
                            storeSalesTodayCount = todayStoreSalesCount,
                            storeProductCount = storeProducts.size,
                            playUpdateState = playUpdateController.state,
                            allowEceran = allowStaffEceran,
                            isEmailLinkedStaff = isEmailLinkedStaff,
                            unackedOrderCount = unackedOrderCount,
                            onCompleteUpdate = { playUpdateController.completeFlexibleUpdate() },
                            onOpenStorePos = { activeSection = StaffSection.STORE_POS },
                            onOpenStoreStock = {
                                staffStockHistoryProductId = ""
                                activeSection = StaffSection.STORE_STOCK
                            },
                            onOpenEceran = { activeSection = StaffSection.ECERAN },
                            onOpenNota30 = { activeSection = StaffSection.NOTA_30 },
                            onOpenNota300 = { activeSection = StaffSection.NOTA_300 },
                            onOpenTodayHistory = { activeSection = StaffSection.TODAY_HISTORY },
                            onOpenStaffOrders = onOpenStaffOrders,
                            onCallAdminIntercom = onCallAdminIntercom,
                            onRequestUpdateCheck = openUpdateCheck,
                            onRequestAdminUnlock = { showPinUnlockDialog = true },
                            onRequestUnlinkStaff = { showUnlinkConfirmDialog = true }
                        )
                    }

                    StaffSection.STORE_POS -> {
                        StoreBrightTheme {
                            Scaffold(
                                contentWindowInsets = screenScaffoldInsets(),
                                containerColor = MaterialTheme.colorScheme.background,
                                topBar = {
                                    TopAppBar(
                                        title = {
                                            Column {
                                                Text(
                                                    text = "Kasir Penjualan Toko",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Mode Karyawan • Antrean Review Admin",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f)
                                                )
                                            }
                                        },
                                        navigationIcon = {
                                            IconButton(
                                                onClick = { activeSection = StaffSection.HOME },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("staff_store_pos_back_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                    contentDescription = "Kembali ke Beranda Karyawan",
                                                    tint = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            titleContentColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            ) { innerPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    StorePosScreen(
                                        products = storeProducts,
                                        stockSummaries = storeStockSummaries,
                                        salesHistory = storeSales,
                                        deliveryNotes = storeDeliveryNotes,
                                        teamOrders = emptyList(),
                                        contacts = storeSharedContacts,
                                        financialAccounts = financialAccounts,
                                        isStaffRole = true,
                                        canAdminWrite = true,
                                        currentActorName = currentActorName,
                                        onRequireUpgrade = {},
                                        onSaveCustomerContact = { contact, onDone ->
                                            storeViewModel.saveStoreCustomerContact(contact) { res ->
                                                res.onSuccess { onDone(it) }
                                            }
                                        },
                                        onSubmitSale = { sale, onSaved ->
                                            storeViewModel.saveSale(sale) { res ->
                                                res.onSuccess { saved -> onSaved(saved) }
                                            }
                                        },
                                        onOpenReceiptPreview = { staffReceiptPreviewSale = it },
                                        onOpenDeliveryNoteDialog = { staffDeliveryDialogSale = it },
                                        onForwardSaleToStaff = null,
                                        onInspectSaleDetail = {
                                            staffInspectingInvoice = StoreInvoiceInspectTarget.Sale(it)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    StaffSection.STORE_STOCK -> {
                        val inspectedProduct = storeProducts.firstOrNull { it.id == staffStockHistoryProductId }
                        StoreBrightTheme {
                            Scaffold(
                                contentWindowInsets = screenScaffoldInsets(),
                                containerColor = MaterialTheme.colorScheme.background,
                                topBar = {
                                    TopAppBar(
                                        title = {
                                            Column {
                                                Text(
                                                    text = if (inspectedProduct != null) {
                                                        "Riwayat Stok: ${inspectedProduct.name}"
                                                    } else {
                                                        "Cek Buku Stok Toko"
                                                    },
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Tampilan Karyawan (Tanpa Harga Modal)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f)
                                                )
                                            }
                                        },
                                        navigationIcon = {
                                            IconButton(
                                                onClick = {
                                                    if (inspectedProduct != null) {
                                                        staffStockHistoryProductId = ""
                                                    } else {
                                                        activeSection = StaffSection.HOME
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("staff_store_stock_back_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                    contentDescription = "Kembali",
                                                    tint = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        },
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = StoreTealSecondary,
                                            titleContentColor = Color.White
                                        )
                                    )
                                }
                            ) { innerPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    if (inspectedProduct != null) {
                                        StoreStockHistoryScreen(
                                            product = inspectedProduct,
                                            summary = storeStockSummaries[inspectedProduct.id],
                                            sales = storeSales,
                                            purchases = storePurchases,
                                            adjustments = storeStockAdjustments,
                                            isStaffRole = true,
                                            onRequestEditOpeningStock = {},
                                            onInspectInvoice = { staffInspectingInvoice = it }
                                        )
                                    } else {
                                        StoreStockViewerScreen(
                                            products = storeProducts,
                                            stockSummaries = storeStockSummaries,
                                            isStaffRole = true,
                                            canAdminWrite = false,
                                            onRequireUpgrade = {},
                                            onOpenProductHistory = { product ->
                                                staffStockHistoryProductId = product.id
                                            },
                                            onRequestEditOpeningStock = {},
                                            onSaveProduct = {},
                                            onDeleteProduct = {},
                                            onRecordStockLoss = { _, _, _ -> },
                                            onRecordManufacture = { _, _, _, _, _ -> },
                                            onLoadProductPhoto = { storeViewModel.loadProductPhotoBitmap(it) },
                                            onLoadProductPhotoBase64 = { storeViewModel.loadProductPhotoBase64(it) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    StaffSection.ECERAN -> {
                        NotaEceranScreen(
                            appViewModel = appViewModel,
                            notaViewModel = notaEceranViewModel,
                            onNavigateBack = { activeSection = StaffSection.HOME },
                            isStaffLockedMode = true,
                            onOpenStaffTodayHistory = { activeSection = StaffSection.TODAY_HISTORY },
                            onRequestAdminUnlock = { showPinUnlockDialog = true }
                        )
                    }

                    StaffSection.NOTA_30 -> {
                        NotaTimbangScreen(
                            appViewModel = appViewModel,
                            notaViewModel = nota30ViewModel,
                            onNavigateBack = { activeSection = StaffSection.HOME },
                            isStaffLockedMode = true,
                            isStaffDraftMode = true,
                            onOpenStaffTodayHistory = { activeSection = StaffSection.TODAY_HISTORY },
                            onRequestAdminUnlock = { showPinUnlockDialog = true }
                        )
                    }

                    StaffSection.NOTA_300 -> {
                        NotaTimbangScreen(
                            appViewModel = appViewModel,
                            notaViewModel = nota300ViewModel,
                            onNavigateBack = { activeSection = StaffSection.HOME },
                            isStaffLockedMode = true,
                            isStaffDraftMode = true,
                            onOpenStaffTodayHistory = { activeSection = StaffSection.TODAY_HISTORY },
                            onRequestAdminUnlock = { showPinUnlockDialog = true }
                        )
                    }

                    StaffSection.TODAY_HISTORY -> {
                        StaffTodayHistoryScreen(
                            appViewModel = appViewModel,
                            todayDrafts = todayDrafts,
                            draftsState = draftsState,
                            playUpdateState = playUpdateController.state,
                            onNavigateBack = { activeSection = StaffSection.HOME },
                            onEditDraft = openDraftForStaffEdit,
                            onRequestAdminUnlock = { showPinUnlockDialog = true },
                            onRequestUpdateCheck = openUpdateCheck
                        )
                    }
                }
            }
        }
    }

    staffInspectingInvoice?.let { target ->
        StoreBrightTheme {
            StoreInvoiceDetailDialog(
                target = target,
                isStaffRole = true,
                canAdminWrite = false,
                profile = businessProfile,
                deliveryNotes = storeDeliveryNotes,
                teamOrders = emptyList(),
                onDismiss = { staffInspectingInvoice = null },
                onPrintSaleReceipt = { staffReceiptPreviewSale = it },
                onOpenDeliveryNote = { staffDeliveryDialogSale = it },
                onForwardSaleToStaff = null,
                onDeleteSale = {},
                onDeletePurchase = {},
                onDeleteAdjustment = {},
                onUpdateSalePhoto = { saleId, fileName ->
                    storeViewModel.updateSaleDocumentationPhoto(saleId, fileName)
                },
                onReprintDeliveryNote = { dn -> staffDeliveryPreviewNote = dn },
                onDownloadDoPhoto = { fileName, driveId ->
                    appViewModel.downloadDoPhotoFromDrive(fileName, driveId)
                },
                onRequireUpgrade = {}
            )
        }
    }

    staffReceiptPreviewSale?.let { sale ->
        StoreBrightTheme {
            StoreMonochromePreviewDialog(
                title = "Nota Penjualan Toko",
                profile = businessProfile,
                sale = sale,
                recipientPhone = sale.customerPhone,
                onDismiss = { staffReceiptPreviewSale = null }
            )
        }
    }

    staffDeliveryDialogSale?.let { sale ->
        val matchedContact = storeSharedContacts.firstOrNull {
            it.name.trim().equals(sale.customerName.trim(), ignoreCase = true)
        }
        StoreBrightTheme {
            PartialDeliveryDialog(
                sale = sale,
                customerContact = matchedContact,
                createdByName = currentActorName,
                existingDeliveryNotes = storeDeliveryNotes,
                forwardedOrders = emptyList(),
                onReprintExistingDeliveryNote = { existingNote ->
                    staffDeliveryDialogSale = null
                    staffDeliveryPreviewNote = existingNote
                },
                onDownloadDoPhoto = { fileName, driveId ->
                    appViewModel.downloadDoPhotoFromDrive(fileName, driveId)
                },
                onDismiss = { staffDeliveryDialogSale = null },
                onSaveExtraAddress = { contact, extra ->
                    storeViewModel.appendExtraAddressToContact(contact, extra)
                },
                onConfirmDeliveryNote = { note ->
                    storeViewModel.saveDeliveryNote(note) { res ->
                        res.onSuccess { savedNote ->
                            staffDeliveryDialogSale = null
                            staffDeliveryPreviewNote = savedNote
                        }
                    }
                }
            )
        }
    }

    staffDeliveryPreviewNote?.let { dn ->
        val liveNote = storeDeliveryNotes.firstOrNull { it.id == dn.id && dn.id.isNotBlank() } ?: dn
        StoreBrightTheme {
            StoreMonochromePreviewDialog(
                title = if (liveNote.deferredDeliveryOrder) "Nota Antaran D/O (Tanpa Harga)" else "Surat Jalan (Tanpa Harga)",
                profile = businessProfile,
                deliveryNote = liveNote,
                recipientPhone = liveNote.recipientPhone,
                onRecordDeliveryNotePrinted = { noteId ->
                    storeViewModel.recordDeliveryNotePrinted(noteId)
                },
                onDismiss = { staffDeliveryPreviewNote = null }
            )
        }
    }

    if (showPinUnlockDialog) {
        AdminPinUnlockDialog(
            onDismiss = { showPinUnlockDialog = false },
            onVerifyPin = { pin, onSuccess, onError ->
                appViewModel.verifyAdminPinAndUnlockCurrentDevice(
                    enteredPin = pin,
                    onSuccess = onSuccess,
                    onError = onError
                )
            }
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

    if (showUnlinkConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirmDialog = false },
            title = { Text("Keluar dari Gudang Admin?") },
            text = {
                Text("Perangkat ini akan dilepas dari ruang kerja Admin \"$effectiveBusinessName\" dan kembali ke akun Google Anda sendiri.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnlinkConfirmDialog = false
                        onUnlinkStaffAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Keluar Tim")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkConfirmDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun StaffBerandaScreen(
    appViewModel: AppViewModel,
    businessTitle: String,
    todayDrafts: List<SyncedWeighingDraft>,
    storeSalesTodayCount: Int,
    storeProductCount: Int,
    playUpdateState: PlayUpdateUiState,
    allowEceran: Boolean,
    isEmailLinkedStaff: Boolean,
    unackedOrderCount: Int,
    onCompleteUpdate: () -> Unit,
    onOpenStorePos: () -> Unit,
    onOpenStoreStock: () -> Unit,
    onOpenEceran: () -> Unit,
    onOpenNota30: () -> Unit,
    onOpenNota300: () -> Unit,
    onOpenTodayHistory: () -> Unit,
    onOpenStaffOrders: () -> Unit,
    onCallAdminIntercom: () -> Unit,
    onRequestUpdateCheck: () -> Unit,
    onRequestAdminUnlock: () -> Unit,
    onRequestUnlinkStaff: () -> Unit
) {
    val isOnline by appViewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by appViewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val adaptive = LocalAdaptiveLayout.current

    val eceranTodayCount = remember(todayDrafts) {
        todayDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.ECERAN }
    }
    val nota30TodayCount = remember(todayDrafts) {
        todayDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_30 }
    }
    val nota300TodayCount = remember(todayDrafts) {
        todayDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_300 }
    }

    val hasUpdateHighlight = playUpdateState is PlayUpdateUiState.Downloaded ||
        playUpdateState is PlayUpdateUiState.UpdateAvailable

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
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
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header mirroring Admin DashboardScreen
                item(key = "staff_beranda_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = businessTitle.ifBlank {
                                    stringResource(id = R.string.default_business_name)
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Beranda Karyawan • Toko & Timbang Hasil Bumi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!adaptive.isNavigationRailVisible) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (unackedOrderCount > 0) {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClick = onOpenStaffOrders)
                                        .testTag("staff_home_orders_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ReceiptLong,
                                            contentDescription = "Daftar Order Admin",
                                            tint = if (unackedOrderCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Text(
                                            text = if (unackedOrderCount > 0) "Order ($unackedOrderCount)" else "Order",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (unackedOrderCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onCallAdminIntercom,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("staff_home_intercom_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Campaign,
                                        contentDescription = "Panggil Intercom Admin",
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                IconButton(
                                    onClick = onRequestUnlinkStaff,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("staff_home_unlink_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                        contentDescription = "Keluar dari Gudang Admin",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // Connectivity & Cloud Sync Strip
                item(key = "staff_connectivity_strip") {
                    StaffConnectivityStrip(
                        isOnline = isOnline,
                        pendingSyncCount = pendingSyncCount
                    )
                }

                // Play Store In-App Update Banner (if available/downloaded)
                if (playUpdateState is PlayUpdateUiState.UpdateAvailable ||
                    playUpdateState is PlayUpdateUiState.Downloading ||
                    playUpdateState is PlayUpdateUiState.Downloaded
                ) {
                    item(key = "staff_play_update_banner") {
                        PlayUpdateStatusBanner(
                            state = playUpdateState,
                            onCompleteUpdate = onCompleteUpdate
                        )
                    }
                }

                // Section Title: Unified 5-Button Staff Interface (POS Toko on top + Hasil Bumi below)
                item(key = "staff_menu_section_label") {
                    Text(
                        text = "MENU KARYAWAN (TOKO & TIMBANG)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                // Top 2 Buttons ABOVE Nota Eceran: Bright POS Palette Boxes for high contrast on dark background
                item(key = "staff_pos_pair_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StaffBrightPosActionCard(
                            title = "Kasir Penjualan",
                            subtitle = "Buat nota jual & struk toko",
                            badge = "TOKO POS",
                            countText = "$storeSalesTodayCount hari ini",
                            icon = Icons.Filled.PointOfSale,
                            boxBg = Color(0xFFF0F9FF),
                            accentColor = StoreSkyPrimary,
                            titleColor = Color(0xFF0C4A6E),
                            subtitleColor = Color(0xFF334155),
                            testTag = "staff_home_card_store_pos",
                            onClick = onOpenStorePos,
                            modifier = Modifier.weight(1f)
                        )
                        StaffBrightPosActionCard(
                            title = "Cek Buku Stok",
                            subtitle = "Lihat sisa stok & harga jual",
                            badge = "STOK TOKO",
                            countText = "$storeProductCount barang",
                            icon = Icons.Filled.Inventory2,
                            boxBg = Color(0xFFF0FDFA),
                            accentColor = StoreTealSecondary,
                            titleColor = Color(0xFF115E59),
                            subtitleColor = Color(0xFF334155),
                            testTag = "staff_home_card_store_stock",
                            onClick = onOpenStoreStock,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Bottom 3 Hasil Bumi Cards: Nota Eceran, Nota 30, Nota 300
                if (adaptive.useTwoColumnCards || adaptive.useThreeColumnCards) {
                    item(key = "staff_hero_cards_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (allowEceran) {
                                StaffHeroActionCard(
                                    title = "Nota Eceran",
                                    subtitle = "Timbang tunggal, kemasan, harga, bayar, print & WA",
                                    badge = "ECERAN",
                                    countText = "$eceranTodayCount hari ini",
                                    icon = Icons.Filled.ShoppingBag,
                                    accentColor = MaterialTheme.colorScheme.tertiary,
                                    testTag = "staff_home_card_eceran",
                                    onClick = onOpenEceran,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            StaffHeroActionCard(
                                title = "Nota 30",
                                subtitle = "Draf timbangan 30 kotak ringkas + input suara",
                                badge = "DRAF 30",
                                countText = "$nota30TodayCount hari ini",
                                icon = Icons.Filled.Speed,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                testTag = "staff_home_card_nota30",
                                onClick = onOpenNota30,
                                modifier = Modifier.weight(1f)
                            )
                            StaffHeroActionCard(
                                title = "Nota 300",
                                subtitle = "Draf timbangan 300 kotak kapasitas besar + suara",
                                badge = "DRAF 300",
                                countText = "$nota300TodayCount hari ini",
                                icon = Icons.Filled.Scale,
                                accentColor = MaterialTheme.colorScheme.primary,
                                testTag = "staff_home_card_nota300",
                                onClick = onOpenNota300,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    if (allowEceran) {
                        item(key = "staff_hero_card_eceran") {
                            StaffHeroActionCard(
                                title = "Nota Eceran",
                                subtitle = "Timbang tunggal, kemasan, harga, bayar, cetak struk & kirim WA",
                                badge = "ECERAN",
                                countText = "$eceranTodayCount hari ini",
                                icon = Icons.Filled.ShoppingBag,
                                accentColor = MaterialTheme.colorScheme.tertiary,
                                testTag = "staff_home_card_eceran",
                                onClick = onOpenEceran
                            )
                        }
                    }
                    item(key = "staff_hero_card_nota30") {
                        StaffHeroActionCard(
                            title = "Nota 30 (Draf)",
                            subtitle = "Catat timbangan 30 kotak & karung + input suara untuk diproses Admin",
                            badge = "DRAF 30",
                            countText = "$nota30TodayCount hari ini",
                            icon = Icons.Filled.Speed,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            testTag = "staff_home_card_nota30",
                            onClick = onOpenNota30
                        )
                    }
                    item(key = "staff_hero_card_nota300") {
                        StaffHeroActionCard(
                            title = "Nota 300 (Draf)",
                            subtitle = "Catat timbangan 300 kotak & karung + input suara untuk diproses Admin",
                            badge = "DRAF 300",
                            countText = "$nota300TodayCount hari ini",
                            icon = Icons.Filled.Scale,
                            accentColor = MaterialTheme.colorScheme.primary,
                            testTag = "staff_home_card_nota300",
                            onClick = onOpenNota300
                        )
                    }
                }

                // Today's Activity Summary & Quick Access to Riwayat Hari Ini
                item(key = "staff_today_history_section_label") {
                    Text(
                        text = "RIWAYAT & CETAK ULANG",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                item(key = "staff_today_history_card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                            .clickable(onClick = onOpenTodayHistory)
                            .testTag("staff_home_history_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = "Riwayat Hari Ini",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Riwayat Input Hari Ini",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Lihat rincian, cetak ulang struk, kirim WA, atau ubah nota hari ini",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${todayDrafts.size} nota",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Buka Riwayat Hari Ini",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (allowEceran) {
                                    StaffTodayMetricPill(
                                        label = "Eceran",
                                        count = eceranTodayCount,
                                        accent = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                StaffTodayMetricPill(
                                    label = "Nota 30",
                                    count = nota30TodayCount,
                                    accent = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                StaffTodayMetricPill(
                                    label = "Nota 300",
                                    count = nota300TodayCount,
                                    accent = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffConnectivityStrip(
    isOnline: Boolean,
    pendingSyncCount: Int
) {
    val accent = when {
        !isOnline -> MaterialTheme.colorScheme.error
        pendingSyncCount > 0 -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = accent.copy(alpha = 0.11f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.35f), MaterialTheme.shapes.large)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                contentDescription = if (isOnline) "Online" else "Offline",
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = when {
                    !isOnline -> "Offline • Input disimpan lokal & otomatis sinkron saat internet aktif"
                    pendingSyncCount > 0 -> "Online • $pendingSyncCount data sedang disinkronkan ke cloud"
                    else -> "Online & Tersinkron • Semua input langsung terkirim ke Admin"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = when {
                    !isOnline -> Icons.Filled.CloudOff
                    pendingSyncCount > 0 -> Icons.Filled.CloudSync
                    else -> Icons.Filled.CloudDone
                },
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun StaffHeroActionCard(
    title: String,
    subtitle: String,
    badge: String,
    countText: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.16f),
                        MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            )
            .border(1.2.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(accentColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Buka $title",
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun StaffBrightPosActionCard(
    title: String,
    subtitle: String,
    badge: String,
    countText: String,
    icon: ImageVector,
    boxBg: Color,
    accentColor: Color,
    titleColor: Color,
    subtitleColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = boxBg,
        shadowElevation = 3.dp,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .border(1.5.dp, accentColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Buka $title",
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun StaffTodayMetricPill(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = accent.copy(alpha = 0.11f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$count",
                style = TabularNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StaffTodayHistoryScreen(
    appViewModel: AppViewModel,
    todayDrafts: List<SyncedWeighingDraft>,
    draftsState: UiState<List<SyncedWeighingDraft>>,
    playUpdateState: PlayUpdateUiState,
    onNavigateBack: () -> Unit,
    onEditDraft: (WeighingDraft) -> Unit,
    onRequestAdminUnlock: () -> Unit,
    onRequestUpdateCheck: () -> Unit
) {
    val context = LocalContext.current
    val adaptive = LocalAdaptiveLayout.current
    val businessProfile by appViewModel.businessProfile.collectAsStateWithLifecycle()

    var activeFilter by remember { mutableStateOf(StaffHistoryFilter.ALL) }
    var selectedDraftKey by remember { mutableStateOf<String?>(null) }
    var dialogDraft by remember { mutableStateOf<SyncedWeighingDraft?>(null) }
    var pendingPrintDraft by remember { mutableStateOf<WeighingDraft?>(null) }

    val filteredDrafts = remember(todayDrafts, activeFilter) {
        when (activeFilter) {
            StaffHistoryFilter.ALL -> todayDrafts
            StaffHistoryFilter.ECERAN -> todayDrafts.filter { it.draft.resolvedDraftKind() == StaffDraftKind.ECERAN }
            StaffHistoryFilter.NOTA_30 -> todayDrafts.filter { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_30 }
            StaffHistoryFilter.NOTA_300 -> todayDrafts.filter { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_300 }
        }
    }

    val eceranCount = remember(todayDrafts) { todayDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.ECERAN } }
    val nota30Count = remember(todayDrafts) { todayDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_30 } }
    val nota300Count = remember(todayDrafts) { todayDrafts.count { it.draft.resolvedDraftKind() == StaffDraftKind.NOTA_300 } }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Riwayat Hari Ini",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${todayDrafts.size} input hari ini • Cetak ulang, kirim WA, atau ubah nota",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    if (!adaptive.isNavigationRailVisible) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("staff_history_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali ke Beranda"
                            )
                        }
                    }
                },
                actions = {
                    if (!adaptive.isNavigationRailVisible) {
                        IconButton(
                            onClick = onRequestUpdateCheck,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("staff_history_update_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SystemUpdate,
                                contentDescription = "Cek Pembaruan Play Store",
                                tint = if (playUpdateState is PlayUpdateUiState.Downloaded ||
                                    playUpdateState is PlayUpdateUiState.UpdateAvailable
                                ) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        IconButton(
                            onClick = onRequestAdminUnlock,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("staff_history_unlock_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LockOpen,
                                contentDescription = "Buka Akses Admin (PIN)",
                                tint = MaterialTheme.colorScheme.secondary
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Filter Chips Row
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = activeFilter == StaffHistoryFilter.ALL,
                        onClick = { activeFilter = StaffHistoryFilter.ALL },
                        label = { Text("Semua (${todayDrafts.size})") },
                        modifier = Modifier.testTag("staff_history_filter_all")
                    )
                }
                item {
                    FilterChip(
                        selected = activeFilter == StaffHistoryFilter.ECERAN,
                        onClick = { activeFilter = StaffHistoryFilter.ECERAN },
                        label = { Text("Eceran ($eceranCount)") },
                        modifier = Modifier.testTag("staff_history_filter_eceran")
                    )
                }
                item {
                    FilterChip(
                        selected = activeFilter == StaffHistoryFilter.NOTA_30,
                        onClick = { activeFilter = StaffHistoryFilter.NOTA_30 },
                        label = { Text("Nota 30 ($nota30Count)") },
                        modifier = Modifier.testTag("staff_history_filter_nota30")
                    )
                }
                item {
                    FilterChip(
                        selected = activeFilter == StaffHistoryFilter.NOTA_300,
                        onClick = { activeFilter = StaffHistoryFilter.NOTA_300 },
                        label = { Text("Nota 300 ($nota300Count)") },
                        modifier = Modifier.testTag("staff_history_filter_nota300")
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (draftsState) {
                    UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = draftsState.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is UiState.Success -> {
                        if (filteredDrafts.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Inbox,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Belum Ada Input Hari Ini",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Nota Eceran, Draf Nota 30, dan Draf Nota 300 yang Anda simpan hari ini tampil di sini untuk dicetak ulang atau dibagikan ke WhatsApp.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else if (adaptive.useListDetail) {
                            val activeDraft = filteredDrafts.firstOrNull { draftKey(it) == selectedDraftKey }
                                ?: filteredDrafts.firstOrNull()
                            val activeKey = activeDraft?.let { draftKey(it) }

                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(0.44f)
                                        .fillMaxHeight(),
                                    contentPadding = PaddingValues(bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(
                                        items = filteredDrafts,
                                        key = { draftKey(it) },
                                        contentType = { "staff_draft_card" }
                                    ) { syncedDraft ->
                                        val key = draftKey(syncedDraft)
                                        StaffTodayDraftCard(
                                            item = syncedDraft,
                                            isSelected = key == activeKey,
                                            onClick = { selectedDraftKey = key },
                                            onPrintClick = { pendingPrintDraft = syncedDraft.draft }
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(0.56f)
                                        .fillMaxHeight()
                                ) {
                                    if (activeDraft != null) {
                                        StaffDraftDetailPane(
                                            item = activeDraft,
                                            profile = businessProfile,
                                            onEditClick = if (activeDraft.draft.canBeEditedByStaff()) {
                                                { onEditDraft(activeDraft.draft) }
                                            } else {
                                                null
                                            },
                                            onPrintClick = { pendingPrintDraft = activeDraft.draft },
                                            onSharePng = {
                                                shareStaffDraftPng(context, activeDraft.draft, businessProfile)
                                            }
                                        )
                                    } else {
                                        EmptyDetailPanePlaceholder(
                                            title = "Pilih Nota Hari Ini",
                                            subtitle = "Ketuk salah satu nota di sebelah kiri untuk melihat rincian dan mencetak ulang."
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = adaptive.maxContentWidth),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = filteredDrafts,
                                    key = { draftKey(it) },
                                    contentType = { "staff_draft_card" }
                                ) { syncedDraft ->
                                    StaffTodayDraftCard(
                                        item = syncedDraft,
                                        isSelected = false,
                                        onClick = {
                                            selectedDraftKey = draftKey(syncedDraft)
                                            dialogDraft = syncedDraft
                                        },
                                        onPrintClick = { pendingPrintDraft = syncedDraft.draft }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val detailDraft = if (!adaptive.useListDetail) dialogDraft else null
    if (detailDraft != null) {
        AlertDialog(
            onDismissRequest = { dialogDraft = null },
            title = {
                Column {
                    Text(
                        text = detailDraft.draft.partyName,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${detailDraft.draft.commodityName} • ${Formatters.formatDateTime(detailDraft.draft.weighingDateMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StaffDraftDetailContent(
                        item = detailDraft,
                        profile = businessProfile,
                        onEditClick = if (detailDraft.draft.canBeEditedByStaff()) {
                            {
                                dialogDraft = null
                                onEditDraft(detailDraft.draft)
                            }
                        } else {
                            null
                        },
                        onPrintClick = { pendingPrintDraft = detailDraft.draft },
                        onSharePng = { shareStaffDraftPng(context, detailDraft.draft, businessProfile) }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogDraft = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    val printDraft = pendingPrintDraft
    if (printDraft != null) {
        val kind = printDraft.resolvedDraftKind()
        val printTitle = when (kind) {
            StaffDraftKind.ECERAN -> "Print Nota Eceran"
            StaffDraftKind.NOTA_30 -> "Print Slip Timbang 30"
            StaffDraftKind.NOTA_300 -> "Print Slip Timbang 300"
        }
        PrintReceiptOptionsDialog(
            title = printTitle,
            onExportToRawBtApp = {
                if (kind == StaffDraftKind.ECERAN) {
                    ThermalReceiptPrinter.exportPurchaseImageToSystem(
                        context = context,
                        transaction = printDraft.toPreviewPurchaseTransaction(),
                        profile = businessProfile
                    )
                } else {
                    ThermalReceiptPrinter.exportDraftImageToSystem(context, printDraft, businessProfile)
                }
            },
            onPrintViaSystemService = {
                if (kind == StaffDraftKind.ECERAN) {
                    ThermalReceiptPrinter.printPurchaseViaAndroidService(
                        context = context,
                        transaction = printDraft.toPreviewPurchaseTransaction(),
                        profile = businessProfile
                    )
                } else {
                    ThermalReceiptPrinter.printDraftViaAndroidService(context, printDraft, businessProfile)
                }
            },
            onDismiss = { pendingPrintDraft = null }
        )
    }
}

private fun shareStaffDraftPng(
    context: android.content.Context,
    draft: WeighingDraft,
    profile: BusinessProfile
) {
    if (draft.resolvedDraftKind() == StaffDraftKind.ECERAN) {
        ReceiptExporter.shareReceiptPngToWhatsApp(
            context = context,
            transaction = draft.toPreviewPurchaseTransaction(),
            profile = profile
        )
    } else {
        ReceiptExporter.shareDraftReceiptPngToWhatsApp(context, draft, profile)
    }
}

@Composable
private fun StaffTodayDraftCard(
    item: SyncedWeighingDraft,
    isSelected: Boolean,
    onClick: () -> Unit,
    onPrintClick: () -> Unit
) {
    val draft = item.draft
    val kind = draft.resolvedDraftKind()
    val kindColor = when (kind) {
        StaffDraftKind.ECERAN -> MaterialTheme.colorScheme.tertiary
        StaffDraftKind.NOTA_30 -> MaterialTheme.colorScheme.secondary
        StaffDraftKind.NOTA_300 -> MaterialTheme.colorScheme.primary
    }
    val syncColor = if (item.pendingSync) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .border(if (isSelected) 2.dp else 1.dp, borderColor, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("staff_today_history_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = Formatters.formatDateTime(draft.weighingDateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = kindColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = kind.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = kindColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = syncColor.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (item.pendingSync) Icons.Filled.CloudSync else Icons.Filled.CloudDone,
                                contentDescription = if (item.pendingSync) "Antre Sinkron" else "Tersinkron",
                                tint = syncColor,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (item.pendingSync) "Antre" else "Cloud",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = syncColor
                            )
                        }
                    }
                    IconButton(
                        onClick = onPrintClick,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("staff_reprint_item_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Print,
                            contentDescription = "Cetak Ulang",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = draft.partyName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (kind == StaffDraftKind.ECERAN) {
                            "${draft.commodityName} • Netto ${Formatters.formatKg(draft.effectiveNetWeightKg())}"
                        } else {
                            "${draft.commodityName} • ${draft.weights.size} kotak • ${draft.sackCount} krg"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (kind == StaffDraftKind.ECERAN) {
                        Text(
                            text = Formatters.formatRupiah(draft.totalPrice),
                            style = TabularNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (draft.unpaidAmount > 0.5) {
                            Text(
                                text = "Belum Lunas ${Formatters.formatRupiah(draft.unpaidAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                text = "Lunas",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Text(
                            text = Formatters.formatKg(draft.netAfterSackKg),
                            style = TabularNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (draft.autoSackDeductionKg > 0.0) "Pasca Karung" else "Bruto",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Bruto: ${Formatters.formatKg(draft.grossWeightKg)}",
                    style = TabularNumericStyle.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (kind == StaffDraftKind.ECERAN) {
                    Text(
                        text = "@ ${Formatters.formatRupiah(draft.pricePerKg)}/kg",
                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (draft.autoSackDeductionKg > 0.0) {
                    Text(
                        text = "Pot. Karung: -${Formatters.formatKg(draft.autoSackDeductionKg)}",
                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = "Tanpa pot. karung",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun StaffDraftDetailPane(
    item: SyncedWeighingDraft,
    profile: BusinessProfile,
    onEditClick: (() -> Unit)?,
    onPrintClick: () -> Unit,
    onSharePng: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxSize()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StaffDraftDetailContent(
                item = item,
                profile = profile,
                onEditClick = onEditClick,
                onPrintClick = onPrintClick,
                onSharePng = onSharePng
            )
        }
    }
}

@Composable
private fun StaffDraftDetailContent(
    item: SyncedWeighingDraft,
    profile: BusinessProfile,
    onEditClick: (() -> Unit)?,
    onPrintClick: () -> Unit,
    onSharePng: () -> Unit
) {
    val draft = item.draft
    val kind = draft.resolvedDraftKind()

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${profile.businessName.ifBlank { "Nota Timbang" }} • ${kind.label.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = "${draft.partyName} — ${draft.commodityName}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = Formatters.formatDateTime(draft.weighingDateMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (draft.note.isNotBlank()) {
                Text(
                    text = "Catatan: ${draft.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (kind == StaffDraftKind.ECERAN) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StaffDetailLine("Berat Bruto", Formatters.formatKg(draft.grossWeightKg), bold = true)
                if (draft.autoSackDeductionKg > 0.0) {
                    StaffDetailLine(
                        "Pot. Kemasan",
                        "- ${Formatters.formatKg(draft.autoSackDeductionKg)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
                if (draft.deductionKg > 0.0) {
                    val dedLabel = if (draft.resolvedDeductionType() == DeductionType.PERCENT) {
                        "Potongan (${Formatters.formatWeightPlain(draft.deductionValue)}%)"
                    } else {
                        "Potongan (Kg)"
                    }
                    StaffDetailLine(
                        dedLabel,
                        "- ${Formatters.formatKg(draft.deductionKg)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
                StaffDetailLine("Berat Netto", Formatters.formatKg(draft.effectiveNetWeightKg()), bold = true)
                StaffDetailLine("Harga / Kg", Formatters.formatRupiah(draft.pricePerKg))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                StaffDetailLine(
                    label = "Total Harga",
                    value = Formatters.formatRupiah(draft.totalPrice),
                    bold = true,
                    valueColor = MaterialTheme.colorScheme.primary
                )
                if (draft.cashPaid > 0.5) {
                    StaffDetailLine("Kas Tunai", Formatters.formatRupiah(draft.cashPaid))
                }
                if (draft.bankPaid > 0.5) {
                    StaffDetailLine("Kas Bank", Formatters.formatRupiah(draft.bankPaid))
                }
                if (draft.unpaidAmount > 0.5) {
                    StaffDetailLine(
                        "Sisa Belum Bayar",
                        Formatters.formatRupiah(draft.unpaidAmount),
                        bold = true,
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    } else {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StaffDetailLine("Jumlah Kotak", "${draft.weights.size} kotak")
                StaffDetailLine("Jumlah Karung", "${draft.sackCount} karung")
                StaffDetailLine("Berat Bruto", Formatters.formatKg(draft.grossWeightKg), bold = true)
                if (draft.autoSackDeductionKg > 0.0) {
                    val perSack = Formatters.formatWeightPlain(draft.sackTarePerSackKg)
                    StaffDetailLine(
                        "Pot. Karung ($perSack kg/krg)",
                        "- ${Formatters.formatKg(draft.autoSackDeductionKg)}",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                StaffDetailLine(
                    label = if (draft.autoSackDeductionKg > 0.0) "Netto Pasca Karung" else "Total Timbangan",
                    value = Formatters.formatKg(draft.netAfterSackKg),
                    bold = true,
                    valueColor = MaterialTheme.colorScheme.primary
                )
            }
        }

        Text(
            text = "RINCIAN KOTAK TIMBANGAN (${draft.weights.size})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val entries = draft.weights.indices.map { i ->
                val boxNo = draft.weightCellIndices.getOrElse(i) { (i + 1).toLong() }
                "#${boxNo}: ${Formatters.formatWeightPlain(draft.weights[i])}"
            }
            entries.chunked(3).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    row.forEach { cellText ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = cellText,
                                style = TabularNumericStyle.copy(fontSize = 11.sp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                maxLines = 1
                            )
                        }
                    }
                    repeat(3 - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    // Ordinary Edit button (rendered ONLY while editable; zero audit hints or badges)
    if (onEditClick != null) {
        OutlinedButton(
            onClick = onEditClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("staff_history_edit_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Edit Nota", fontWeight = FontWeight.SemiBold)
        }
    }

    Button(
        onClick = onPrintClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("staff_detail_print_button")
    ) {
        Icon(
            imageVector = Icons.Filled.Print,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (kind == StaffDraftKind.ECERAN) {
                "Print Nota (RawBT / Sistem)"
            } else {
                "Print Slip Timbang (RawBT / Sistem)"
            },
            fontWeight = FontWeight.Bold
        )
    }

    Button(
        onClick = onSharePng,
        colors = ButtonDefaults.buttonColors(
            containerColor = WhatsAppGreen,
            contentColor = Color(0xFF042612)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("staff_detail_share_png_button")
    ) {
        Icon(
            imageVector = Icons.Filled.Image,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (kind == StaffDraftKind.ECERAN) {
                "Bagikan Gambar Nota ke WhatsApp"
            } else {
                "Bagikan Gambar Slip ke WhatsApp"
            },
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun StaffDetailLine(
    label: String,
    value: String,
    bold: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TabularNumericStyle.copy(
                fontSize = if (bold) 15.sp else 13.sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            ),
            color = valueColor
        )
    }
}
