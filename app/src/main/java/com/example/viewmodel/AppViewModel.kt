package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudSyncRepository
import com.example.data.DriveSyncOutcome
import com.example.data.FirestoreBackupRestorer
import com.example.data.GoogleDriveAuthHelper
import com.example.data.GoogleDriveSheetsSyncService
import com.example.data.NotaRepository
import com.example.data.RestoreExistingIds
import com.example.data.RestoreResultSummary
import com.example.data.local.FullBackupArchive
import com.example.data.local.LocalMirrorRepository
import com.example.data.local.LocalStorageStats
import com.example.data.local.toDto
import com.example.data.model.BusinessProfile
import com.example.data.model.CashJournalEntry
import com.example.data.model.CatalogType
import com.example.data.model.CommodityConfig
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeviceAccess
import com.example.data.model.DeviceRole
import com.example.data.model.ExpenseEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.SyncedCashJournalEntry
import com.example.data.model.SyncedExpenseEntry
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.SyncedWeighingDraft
import com.example.data.model.UiState
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CashMutationCalculator
import com.example.domain.CommodityRules
import com.example.domain.CommodityStockSummary
import com.example.domain.FifoCalculator
import com.example.domain.PartyBalanceCalculator
import com.example.domain.PartyLedgerSummary
import com.example.domain.shouldTriggerSheetsSyncReminder
import com.example.util.DeviceIdentityStore
import com.example.util.DriveSyncConfig
import com.example.util.DriveSyncPrefsStore
import com.example.util.NetworkMonitor
import com.example.util.PinSecurityHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class DeviceAccessState(
    val isInitialized: Boolean = false,
    val currentDeviceId: String = "",
    val currentDeviceName: String = "",
    val effectiveRole: DeviceRole = DeviceRole.STAFF_NOTA_30,
    val hasAdminPin: Boolean = false,
    val currentDeviceRecord: DeviceAccess? = null
)

data class FinancialSummary(
    val initialCashBalance: Double = 0.0,
    val initialBankBalance: Double = 0.0,
    val currentCashBalance: Double = 0.0,
    val currentBankBalance: Double = 0.0,
    val totalCashOutPurchases: Double = 0.0,
    val totalBankOutPurchases: Double = 0.0,
    val totalCashInSales: Double = 0.0,
    val totalBankInSales: Double = 0.0,
    val totalDebtCashIn: Double = 0.0,
    val totalDebtCashOut: Double = 0.0,
    val totalDebtBankIn: Double = 0.0,
    val totalDebtBankOut: Double = 0.0,
    val totalCashOutExpenses: Double = 0.0,
    val totalBankOutExpenses: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val totalJournalCashIn: Double = 0.0,
    val totalJournalCashOut: Double = 0.0,
    val totalJournalBankIn: Double = 0.0,
    val totalJournalBankOut: Double = 0.0,
    val totalPayableToSellers: Double = 0.0,
    val totalReceivableFromBuyers: Double = 0.0,
    val activePayablePartyCount: Int = 0,
    val activeReceivablePartyCount: Int = 0
)

class AppViewModel(
    private val appContext: Context,
    private val repository: NotaRepository,
    private val localMirrorRepository: LocalMirrorRepository,
    private val backupRestorer: FirestoreBackupRestorer,
    private val driveSyncService: GoogleDriveSheetsSyncService,
    private val driveSyncPrefsStore: DriveSyncPrefsStore,
    private val networkMonitor: NetworkMonitor,
    private val cloudSyncRepository: CloudSyncRepository,
    private val deviceIdentityStore: DeviceIdentityStore,
    private val currentUserId: String
) : ViewModel() {

    private val idLocale = Locale("id", "ID")
    val currentDeviceId: String = deviceIdentityStore.getOrCreateDeviceId()
    val defaultDeviceName: String = deviceIdentityStore.getDefaultDeviceName()

    private val _profileLoaded = MutableStateFlow(false)
    private val _devicesLoaded = MutableStateFlow(false)
    private var hasAutoRegisteredDevice = false
    private var consecutiveFailedPinAttempts = 0
    private var pinLockoutUntilMillis = 0L
    private var driveAutoSyncJob: Job? = null

    val localStorageStats: StateFlow<LocalStorageStats> =
        localMirrorRepository.observeStorageStats(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = LocalStorageStats()
            )

    private val _driveSyncConfig = MutableStateFlow(driveSyncPrefsStore.load(currentUserId))
    val driveSyncConfig: StateFlow<DriveSyncConfig> = _driveSyncConfig.asStateFlow()

    private val _isDriveSyncing = MutableStateFlow(false)
    val isDriveSyncing: StateFlow<Boolean> = _isDriveSyncing.asStateFlow()

    private val _driveSyncError = MutableStateFlow<String?>(null)
    val driveSyncError: StateFlow<String?> = _driveSyncError.asStateFlow()

    val currentUserEmail: String
        get() = Firebase.auth.currentUser?.email?.trim().orEmpty()

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = networkMonitor.isCurrentlyOnline()
        )

    val businessProfile: StateFlow<BusinessProfile> = repository.observeBusinessProfile(currentUserId)
        .onEach { profile ->
            _profileLoaded.value = true
            viewModelScope.launch {
                runCatching { localMirrorRepository.mirrorBusinessProfile(currentUserId, profile) }
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing business profile", firestoreError ?: error)
            _profileLoaded.value = true
            emit(BusinessProfile(id = currentUserId, userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = BusinessProfile(id = currentUserId, userId = currentUserId)
        )

    val registeredDevices: StateFlow<List<DeviceAccess>> = repository.observeDevices(currentUserId)
        .onEach { devices ->
            _devicesLoaded.value = true
            viewModelScope.launch {
                runCatching { localMirrorRepository.mirrorDevices(currentUserId, devices) }
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing devices", firestoreError ?: error)
            _devicesLoaded.value = true
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val deviceAccessState: StateFlow<DeviceAccessState> = combine(
        businessProfile,
        registeredDevices,
        _profileLoaded,
        _devicesLoaded
    ) { profile, devices, profileReady, devicesReady ->
        val cachedRole = deviceIdentityStore.getCachedRole(currentUserId)
        val cachedPin = deviceIdentityStore.getCachedPinEnabled(currentUserId)
        val ready = profileReady && devicesReady
        val hasPin = if (ready) profile.hasAdminPin else cachedPin
        val record = devices.firstOrNull { it.deviceId == currentDeviceId }

        val effectiveRole = when {
            !ready -> {
                // Fail-closed: if previously locked or unknown on first boot, wait before showing Admin
                cachedRole ?: DeviceRole.STAFF_NOTA_30
            }
            record != null -> {
                val role = if (!hasPin) DeviceRole.ADMIN else record.resolvedRole()
                deviceIdentityStore.setCachedRole(currentUserId, role)
                deviceIdentityStore.setCachedPinEnabled(currentUserId, hasPin)
                role
            }
            else -> {
                // New unregistered device: locked to Karyawan (Eceran, Nota 30 & 300) automatically if Admin PIN is active
                val initialRole = if (hasPin) DeviceRole.STAFF_NOTA_30_300 else DeviceRole.ADMIN
                deviceIdentityStore.setCachedRole(currentUserId, initialRole)
                deviceIdentityStore.setCachedPinEnabled(currentUserId, hasPin)
                if (!hasAutoRegisteredDevice) {
                    hasAutoRegisteredDevice = true
                    registerCurrentDeviceInternal(initialRole)
                }
                initialRole
            }
        }

        DeviceAccessState(
            isInitialized = ready || cachedRole?.isStaff == true,
            currentDeviceId = currentDeviceId,
            currentDeviceName = record?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
            effectiveRole = effectiveRole,
            hasAdminPin = hasPin,
            currentDeviceRecord = record
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = DeviceAccessState(
            isInitialized = deviceIdentityStore.getCachedRole(currentUserId)?.isStaff == true,
            currentDeviceId = currentDeviceId,
            currentDeviceName = defaultDeviceName,
            effectiveRole = deviceIdentityStore.getCachedRole(currentUserId) ?: DeviceRole.STAFF_NOTA_30,
            hasAdminPin = deviceIdentityStore.getCachedPinEnabled(currentUserId)
        )
    )

    private val firestoreCommoditiesFlow: StateFlow<List<CommodityConfig>> =
        repository.observeCommodities(currentUserId)
            .onEach { list ->
                viewModelScope.launch {
                    runCatching { localMirrorRepository.mirrorCommodities(currentUserId, list) }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing commodities", firestoreError ?: error)
                emit(emptyList())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val commodityConfigs: StateFlow<List<CommodityConfig>> = firestoreCommoditiesFlow
        .map { saved ->
            if (saved.isEmpty()) CommodityRules.defaultCommodityConfigs else saved
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CommodityRules.defaultCommodityConfigs
        )

    val transactionsState: StateFlow<UiState<List<SyncedTransaction>>> =
        repository.observeTransactions(currentUserId)
            .onEach { list ->
                viewModelScope.launch {
                    runCatching {
                        localMirrorRepository.mirrorTransactions(
                            currentUserId,
                            list.map { it.transaction }
                        )
                    }
                }
            }
            .map<List<SyncedTransaction>, UiState<List<SyncedTransaction>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing transactions", rootError)
                emit(UiState.Error(rootError.message ?: "Gagal memuat data transaksi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val salesState: StateFlow<UiState<List<SyncedSale>>> =
        repository.observeSales(currentUserId)
            .onEach { list ->
                viewModelScope.launch {
                    runCatching {
                        localMirrorRepository.mirrorSales(currentUserId, list.map { it.sale })
                    }
                }
            }
            .map<List<SyncedSale>, UiState<List<SyncedSale>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing sales", rootError)
                emit(UiState.Error(rootError.message ?: "Gagal memuat data penjualan."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val catalogFlow = repository.observeCatalog(currentUserId)
        .onEach { list ->
            viewModelScope.launch {
                runCatching { localMirrorRepository.mirrorCatalog(currentUserId, list) }
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing catalog", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val contacts: StateFlow<List<CustomerContact>> = repository.observeContacts(currentUserId)
        .onEach { list ->
            viewModelScope.launch {
                runCatching { localMirrorRepository.mirrorContacts(currentUserId, list) }
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing contacts", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val debtEntries: StateFlow<List<DebtLedgerEntry>> = repository.observeDebtEntries(currentUserId)
        .onEach { list ->
            viewModelScope.launch {
                runCatching { localMirrorRepository.mirrorDebtEntries(currentUserId, list) }
            }
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing debtEntries", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val weighingDraftsState: StateFlow<UiState<List<SyncedWeighingDraft>>> =
        repository.observeWeighingDrafts(currentUserId)
            .onEach { list ->
                viewModelScope.launch {
                    runCatching {
                        localMirrorRepository.mirrorWeighingDrafts(
                            currentUserId,
                            list.map { it.draft }
                        )
                    }
                }
            }
            .map<List<SyncedWeighingDraft>, UiState<List<SyncedWeighingDraft>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing weighingDrafts", rootError)
                emit(UiState.Error(rootError.message ?: "Gagal memuat antrean draf timbangan."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val expensesState: StateFlow<UiState<List<SyncedExpenseEntry>>> =
        repository.observeExpenses(currentUserId)
            .onEach { list ->
                viewModelScope.launch {
                    runCatching {
                        localMirrorRepository.mirrorExpenses(
                            currentUserId,
                            list.map { it.expense }
                        )
                    }
                }
            }
            .map<List<SyncedExpenseEntry>, UiState<List<SyncedExpenseEntry>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing expenses", rootError)
                emit(UiState.Error(rootError.message ?: "Gagal memuat buku pengeluaran."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val cashJournalsState: StateFlow<UiState<List<SyncedCashJournalEntry>>> =
        repository.observeCashJournals(currentUserId)
            .onEach { list ->
                viewModelScope.launch {
                    runCatching {
                        localMirrorRepository.mirrorCashJournals(
                            currentUserId,
                            list.map { it.entry }
                        )
                    }
                }
            }
            .map<List<SyncedCashJournalEntry>, UiState<List<SyncedCashJournalEntry>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cashJournals", rootError)
                emit(UiState.Error(rootError.message ?: "Gagal memuat jurnal kas."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val pendingDraftCount: StateFlow<Int> = weighingDraftsState
        .map { state -> if (state is UiState.Success) state.data.size else 0 }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val pendingSyncCount: StateFlow<Int> = combine(
        transactionsState,
        salesState,
        weighingDraftsState,
        expensesState,
        cashJournalsState
    ) { txState, saleState, draftState, expState, journalState ->
        val txPending = if (txState is UiState.Success) txState.data.count { it.pendingSync } else 0
        val salePending = if (saleState is UiState.Success) saleState.data.count { it.pendingSync } else 0
        val draftPending = if (draftState is UiState.Success) draftState.data.count { it.pendingSync } else 0
        val expPending = if (expState is UiState.Success) expState.data.count { it.pendingSync } else 0
        val journalPending = if (journalState is UiState.Success) journalState.data.count { it.pendingSync } else 0
        txPending + salePending + draftPending + expPending + journalPending
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val totalTransactionCount: StateFlow<Int> = combine(
        transactionsState,
        salesState,
        expensesState,
        debtEntries,
        cashJournalsState
    ) { txState, saleState, expState, debts, journalState ->
        val txCount = if (txState is UiState.Success) txState.data.size else 0
        val saleCount = if (saleState is UiState.Success) saleState.data.size else 0
        val expCount = if (expState is UiState.Success) expState.data.size else 0
        val journalCount = if (journalState is UiState.Success) journalState.data.size else 0
        txCount + saleCount + expCount + debts.size + journalCount
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val shouldShowSheetsSyncReminder: StateFlow<Boolean> = combine(
        totalTransactionCount,
        driveSyncConfig
    ) { totalCount, syncCfg ->
        shouldTriggerSheetsSyncReminder(
            totalTransactionCount = totalCount,
            isDriveConnected = syncCfg.isConnected,
            lastSyncMillis = syncCfg.lastSyncMillis,
            nowMillis = System.currentTimeMillis()
        )
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = false
        )

    val savedSellers: StateFlow<List<String>> = combine(contacts, catalogFlow, transactionsState) { contactList, catalog, txState ->
        val map = linkedMapOf<String, String>()
        contactList.filter { it.resolvedContactType() == ContactType.SUPPLIER }.forEach { entry ->
            val key = entry.name.trim().lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        catalog.filter { it.resolvedType() == CatalogType.SELLER }.forEach { entry ->
            val key = entry.name.trim().lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        if (txState is UiState.Success) {
            txState.data.forEach { synced ->
                val name = synced.transaction.sellerName.trim()
                val key = name.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.sortedBy { it.lowercase(idLocale) }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val savedBuyers: StateFlow<List<String>> = combine(contacts, catalogFlow, salesState) { contactList, catalog, saleState ->
        val map = linkedMapOf<String, String>()
        contactList.filter { it.resolvedContactType() == ContactType.BUYER }.forEach { entry ->
            val key = entry.name.trim().lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        catalog.filter { it.resolvedType() == CatalogType.BUYER }.forEach { entry ->
            val key = entry.name.trim().lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        if (saleState is UiState.Success) {
            saleState.data.forEach { synced ->
                val name = synced.sale.buyerName.trim()
                val key = name.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.sortedBy { it.lowercase(idLocale) }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val allPartyNames: StateFlow<List<String>> = combine(
        savedSellers,
        savedBuyers,
        weighingDraftsState
    ) { sellers, buyers, draftState ->
        val map = linkedMapOf<String, String>()
        (sellers + buyers).forEach { name ->
            val clean = name.trim()
            val key = clean.lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = clean
        }
        if (draftState is UiState.Success) {
            draftState.data.forEach { synced ->
                val clean = synced.draft.partyName.trim()
                val key = clean.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = clean
            }
        }
        map.values.sortedBy { it.lowercase(idLocale) }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val savedCommodities: StateFlow<List<String>> = combine(
        commodityConfigs,
        catalogFlow,
        transactionsState
    ) { configs, catalog, txState ->
        val map = linkedMapOf<String, String>()
        configs.forEach { cfg ->
            val name = cfg.name.trim()
            val key = name.lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = name
        }
        catalog.filter { it.resolvedType() == CatalogType.COMMODITY }.forEach { entry ->
            val name = entry.name.trim()
            val key = name.lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = name
        }
        if (txState is UiState.Success) {
            txState.data.forEach { synced ->
                val name = synced.transaction.commodityName.trim()
                val key = name.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.toList()
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CommodityRules.defaultCommodities
        )

    val savedExpenseCategories: StateFlow<List<String>> = combine(
        catalogFlow,
        expensesState
    ) { catalog, expState ->
        val map = linkedMapOf<String, String>()
        catalog.filter { it.resolvedType() == CatalogType.EXPENSE_CATEGORY }.forEach { entry ->
            val name = entry.name.trim()
            val key = name.lowercase(idLocale)
            if (key.isNotEmpty() && key !in map) map[key] = name
        }
        if (expState is UiState.Success) {
            expState.data.forEach { synced ->
                val name = synced.expense.categoryName.trim()
                val key = name.lowercase(idLocale)
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.sortedBy { it.lowercase(idLocale) }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    val partySummaries: StateFlow<List<PartyLedgerSummary>> = combine(
        contacts,
        transactionsState,
        salesState,
        debtEntries
    ) { contactList, txState, saleState, entries ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()
        PartyBalanceCalculator.computePartySummaries(
            contacts = contactList,
            purchases = purchases,
            sales = sales,
            debtEntries = entries
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val debtExpensesAndJournalsFlow = combine(
        debtEntries,
        expensesState,
        cashJournalsState
    ) { entries, expState, journalState ->
        val expenses = if (expState is UiState.Success) expState.data.map { it.expense } else emptyList()
        val journals = if (journalState is UiState.Success) journalState.data.map { it.entry } else emptyList()
        Triple(entries, expenses, journals)
    }

    val financialSummary: StateFlow<FinancialSummary> = combine(
        businessProfile,
        transactionsState,
        salesState,
        partySummaries,
        debtExpensesAndJournalsFlow
    ) { profile, txState, saleState, summaries, (entries, expenses, journals) ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()

        val cashOut = purchases.sumOf { it.cashPaid }
        val bankOut = purchases.sumOf { it.bankPaid }
        val cashIn = sales.sumOf { it.cashReceived }
        val bankIn = sales.sumOf { it.bankReceived }

        val debtImpact = PartyBalanceCalculator.computeDebtCashImpact(entries)
        val journalImpact = CashMutationCalculator.computeJournalImpact(journals)

        val cashOutExpenses = expenses
            .filter { it.resolvedPaymentMethod() == PaymentMethod.CASH }
            .sumOf { it.amount.coerceAtLeast(0.0) }
        val bankOutExpenses = expenses
            .filter { it.resolvedPaymentMethod() == PaymentMethod.BANK }
            .sumOf { it.amount.coerceAtLeast(0.0) }

        val totalPayable = summaries.sumOf { it.currentPayable }
        val totalReceivable = summaries.sumOf { it.currentReceivable }
        val payableCount = summaries.count { it.currentPayable > 0.5 }
        val receivableCount = summaries.count { it.currentReceivable > 0.5 }

        FinancialSummary(
            initialCashBalance = profile.initialCashBalance,
            initialBankBalance = profile.initialBankBalance,
            currentCashBalance = profile.initialCashBalance +
                cashIn + debtImpact.cashIn + journalImpact.cashIn -
                cashOut - debtImpact.cashOut - cashOutExpenses - journalImpact.cashOut,
            currentBankBalance = profile.initialBankBalance +
                bankIn + debtImpact.bankIn + journalImpact.bankIn -
                bankOut - debtImpact.bankOut - bankOutExpenses - journalImpact.bankOut,
            totalCashOutPurchases = cashOut,
            totalBankOutPurchases = bankOut,
            totalCashInSales = cashIn,
            totalBankInSales = bankIn,
            totalDebtCashIn = debtImpact.cashIn,
            totalDebtCashOut = debtImpact.cashOut,
            totalDebtBankIn = debtImpact.bankIn,
            totalDebtBankOut = debtImpact.bankOut,
            totalCashOutExpenses = cashOutExpenses,
            totalBankOutExpenses = bankOutExpenses,
            totalExpenses = cashOutExpenses + bankOutExpenses,
            totalJournalCashIn = journalImpact.cashIn,
            totalJournalCashOut = journalImpact.cashOut,
            totalJournalBankIn = journalImpact.bankIn,
            totalJournalBankOut = journalImpact.bankOut,
            totalPayableToSellers = totalPayable,
            totalReceivableFromBuyers = totalReceivable,
            activePayablePartyCount = payableCount,
            activeReceivablePartyCount = receivableCount
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = FinancialSummary()
        )

    val commodityStocks: StateFlow<List<CommodityStockSummary>> = combine(
        transactionsState,
        salesState
    ) { txState, saleState ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()
        FifoCalculator.computeAllCommodityStocks(purchases, sales)
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun saveBusinessProfile(
        businessName: String,
        businessAddress: String,
        businessPhone: String,
        appsScriptUrl: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveBusinessProfile(
                businessName = businessName,
                businessAddress = businessAddress,
                businessPhone = businessPhone,
                appsScriptUrl = appsScriptUrl,
                existingProfile = businessProfile.value
            )
            result.onSuccess {
                _statusBanner.value = "Pengaturan usaha berhasil disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan pengaturan: ${err.localizedMessage ?: "Kesalahan tidak diketahui"}"
            }
        }
    }

    fun saveInitialBalances(
        initialCashBalance: Double,
        initialBankBalance: Double,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveInitialBalances(
                initialCashBalance = initialCashBalance,
                initialBankBalance = initialBankBalance,
                existingProfile = businessProfile.value,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Saldo awal kas tunai & bank berhasil disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan saldo awal: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun saveCommodityConfig(
        config: CommodityConfig,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val isFirstCustomization = firestoreCommoditiesFlow.value.isEmpty()
            val seedOthers = if (isFirstCustomization) {
                CommodityRules.defaultCommodityConfigs.filterNot {
                    it.id == config.id ||
                        it.name.trim().lowercase(idLocale) == config.name.trim().lowercase(idLocale)
                }
            } else {
                emptyList()
            }
            val result = repository.saveCommodityConfig(
                config = config,
                seedBatchIfEmpty = seedOthers,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Jenis barang \"${it.name}\" berhasil disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan jenis barang: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteCommodityConfig(config: CommodityConfig) {
        val currentList = commodityConfigs.value
        if (currentList.size <= 1) {
            _statusBanner.value = "Minimal harus tersisa 1 jenis barang."
            return
        }
        viewModelScope.launch {
            val isFirstCustomization = firestoreCommoditiesFlow.value.isEmpty()
            val seedRemaining = if (isFirstCustomization) {
                CommodityRules.defaultCommodityConfigs.filterNot { it.id == config.id }
            } else {
                emptyList()
            }
            val result = repository.deleteCommodityConfig(
                commodityId = config.id,
                seedRemainingIfEmpty = seedRemaining,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Jenis barang \"${config.name}\" berhasil dihapus."
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus jenis barang: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            val result = repository.deleteTransaction(
                transactionId = transactionId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Transaksi pembelian berhasil dihapus."
                scheduleDriveAutoSyncIfEnabled()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus transaksi: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteSale(saleId: String) {
        viewModelScope.launch {
            val result = repository.deleteSale(
                saleId = saleId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Transaksi penjualan berhasil dihapus."
                scheduleDriveAutoSyncIfEnabled()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus penjualan: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    suspend fun saveWeighingTransaction(
        transaction: WeighingTransaction,
        sourceDraftId: String? = null
    ): Result<WeighingTransaction> {
        val knownSellers = savedSellers.value
            .map { it.lowercase(idLocale) }
            .toSet()
        val knownCommodities = savedCommodities.value
            .map { it.lowercase(idLocale) }
            .toSet()
        val result = repository.saveTransaction(
            transaction = transaction,
            knownSellers = knownSellers,
            knownCommodities = knownCommodities,
            isOnline = isOnline.value
        )
        result.onSuccess { saved ->
            if (!sourceDraftId.isNullOrBlank()) {
                viewModelScope.launch {
                    repository.deleteWeighingDraft(
                        draftId = sourceDraftId,
                        isOnline = isOnline.value
                    )
                }
            }
            scheduleDriveAutoSyncIfEnabled()
            val scriptUrl = businessProfile.value.appsScriptUrl.trim()
            if (scriptUrl.startsWith("https://") && isOnline.value) {
                viewModelScope.launch {
                    cloudSyncRepository.pushToAppsScript(
                        webAppUrl = scriptUrl,
                        businessName = businessProfile.value.businessName,
                        transaction = saved
                    ).onFailure { err ->
                        Log.w(TAG, "Optional Apps Script push failed: ${err.message}")
                    }
                }
            }
        }
        return result
    }

    suspend fun saveSalesTransaction(
        sale: SalesTransaction,
        sourceDraftId: String? = null
    ): Result<SalesTransaction> {
        val knownBuyers = savedBuyers.value
            .map { it.lowercase(idLocale) }
            .toSet()
        val result = repository.saveSale(
            sale = sale,
            knownBuyers = knownBuyers,
            isOnline = isOnline.value
        )
        result.onSuccess {
            if (!sourceDraftId.isNullOrBlank()) {
                viewModelScope.launch {
                    repository.deleteWeighingDraft(
                        draftId = sourceDraftId,
                        isOnline = isOnline.value
                    )
                }
            }
            scheduleDriveAutoSyncIfEnabled()
        }
        return result
    }

    suspend fun saveWeighingDraft(draft: WeighingDraft): Result<WeighingDraft> {
        val deviceName = deviceAccessState.value.currentDeviceName.ifBlank { defaultDeviceName }
        val enriched = draft.copy(
            createdByDeviceId = currentDeviceId,
            createdByDeviceName = deviceName
        )
        return repository.saveWeighingDraft(
            draft = enriched,
            isOnline = isOnline.value
        )
    }

    suspend fun updateWeighingDraftByStaff(
        originalDraft: WeighingDraft,
        editedDraft: WeighingDraft
    ): Result<WeighingDraft> {
        val deviceName = deviceAccessState.value.currentDeviceName.ifBlank { defaultDeviceName }
        return repository.updateWeighingDraftWithStaffEdit(
            originalDraft = originalDraft,
            editedDraft = editedDraft,
            editedByDeviceName = deviceName,
            isOnline = isOnline.value
        )
    }

    fun approveEceranDraftToTransaction(
        draft: WeighingDraft,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val previewTx = draft.toPreviewPurchaseTransaction()
            val result = saveWeighingTransaction(
                transaction = previewTx,
                sourceDraftId = draft.id.ifBlank { null }
            )
            result.onSuccess {
                _statusBanner.value = "Nota Eceran \"${draft.partyName}\" disetujui dan masuk Buku Besar."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyetujui Nota Eceran: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteWeighingDraft(draftId: String, showBanner: Boolean = true) {
        viewModelScope.launch {
            val result = repository.deleteWeighingDraft(
                draftId = draftId,
                isOnline = isOnline.value
            )
            if (showBanner) {
                result.onSuccess {
                    _statusBanner.value = "Item antrean review karyawan berhasil dihapus."
                }.onFailure { err ->
                    _statusBanner.value = "Gagal menghapus item antrean: ${err.localizedMessage ?: "Coba lagi"}"
                }
            }
        }
    }

    fun saveContact(
        contact: CustomerContact,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveContact(
                contact = contact,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                _statusBanner.value = "Profil \"${saved.name}\" berhasil disimpan."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menyimpan profil: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteContact(
        contactId: String,
        contactName: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.deleteContact(
                contactId = contactId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Profil \"$contactName\" berhasil dihapus."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus profil: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun saveDebtEntry(
        entry: DebtLedgerEntry,
        allocations: List<com.example.domain.PlannedNoteAllocation> = emptyList(),
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveDebtEntry(
                entry = entry,
                allocations = allocations,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                val linkedInfo = if (allocations.isNotEmpty()) {
                    val paidCount = allocations.count { it.willBecomePaid }
                    if (paidCount > 0) " • $paidCount nota lunas" else " • ${allocations.size} nota diperbarui"
                } else {
                    ""
                }
                _statusBanner.value = "${saved.resolvedEntryType().simplifiedActionLabel} untuk ${saved.contactName} tercatat (${saved.resolvedPaymentMethod().label}$linkedInfo)."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal mencatat mutasi: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteDebtEntry(entry: DebtLedgerEntry) {
        viewModelScope.launch {
            val txState = transactionsState.value
            val saleState = salesState.value
            val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
            val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()

            val result = repository.deleteDebtEntry(
                entry = entry,
                purchases = purchases,
                sales = sales,
                isOnline = isOnline.value
            )
            result.onSuccess {
                val reverted = entry.parsedNoteAllocations().size
                _statusBanner.value = if (reverted > 0) {
                    "Mutasi dihapus & sisa $reverted nota terkait dikembalikan."
                } else {
                    "Mutasi berhasil dihapus."
                }
                scheduleDriveAutoSyncIfEnabled()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus mutasi: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    // ==================== MULTI-DEVICE ACCESS & ADMIN PIN ====================

    private fun registerCurrentDeviceInternal(role: DeviceRole) {
        viewModelScope.launch {
            repository.upsertDeviceAccess(
                deviceId = currentDeviceId,
                deviceName = defaultDeviceName,
                role = role,
                existsInCloud = false,
                isOnline = isOnline.value
            )
        }
    }

    fun setOrUpdateAdminPin(
        newPin: String,
        currentPinIfRequired: String = "",
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (!PinSecurityHelper.isValidNewAdminPinFormat(newPin)) {
            onError("PIN Admin harus tepat 4 angka.")
            return
        }
        val profile = businessProfile.value
        viewModelScope.launch {
            if (profile.hasAdminPin) {
                val matchesOld = withContext(Dispatchers.Default) {
                    PinSecurityHelper.verifyPin(
                        pin = currentPinIfRequired,
                        saltHex = profile.adminPinSalt,
                        expectedHashHex = profile.adminPinHash
                    )
                }
                if (!matchesOld) {
                    onError("PIN Admin lama tidak cocok.")
                    return@launch
                }
            }

            val (salt, hash) = withContext(Dispatchers.Default) {
                val generatedSalt = PinSecurityHelper.generateSaltHex()
                val computedHash = PinSecurityHelper.hashPin(newPin, generatedSalt)
                generatedSalt to computedHash
            }

            val pinResult = repository.saveAdminPin(
                adminPinHash = hash,
                adminPinSalt = salt,
                existingProfile = profile,
                isOnline = isOnline.value
            )
            pinResult.onSuccess {
                deviceIdentityStore.setCachedPinEnabled(currentUserId, true)
                val existingDev = registeredDevices.value.firstOrNull { it.deviceId == currentDeviceId }
                repository.upsertDeviceAccess(
                    deviceId = currentDeviceId,
                    deviceName = existingDev?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
                    role = DeviceRole.ADMIN,
                    existsInCloud = existingDev != null,
                    isOnline = isOnline.value
                )
                deviceIdentityStore.setCachedRole(currentUserId, DeviceRole.ADMIN)
                _statusBanner.value = "PIN Admin 4 angka berhasil disimpan."
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal menyimpan PIN Admin.")
            }
        }
    }

    /**
     * Verifies the Admin PIN before allowing sensitive actions such as deleting history entries.
     */
    fun verifyAdminPinForAction(
        enteredPin: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val now = System.currentTimeMillis()
        if (now < pinLockoutUntilMillis) {
            val remainingSec = ((pinLockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
            onError("Terlalu banyak percobaan salah. Coba lagi dalam $remainingSec detik.")
            return
        }
        val profile = businessProfile.value
        if (!profile.hasAdminPin) {
            onError("PIN Admin 4 angka belum diatur. Atur PIN terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            val valid = withContext(Dispatchers.Default) {
                PinSecurityHelper.verifyPin(
                    pin = enteredPin,
                    saltHex = profile.adminPinSalt,
                    expectedHashHex = profile.adminPinHash
                )
            }
            if (!valid) {
                consecutiveFailedPinAttempts += 1
                if (consecutiveFailedPinAttempts >= MAX_PIN_ATTEMPTS) {
                    pinLockoutUntilMillis = System.currentTimeMillis() + PIN_COOLDOWN_MILLIS
                    consecutiveFailedPinAttempts = 0
                    onError("PIN salah 5 kali. Tunggu 30 detik sebelum mencoba lagi.")
                } else {
                    val left = MAX_PIN_ATTEMPTS - consecutiveFailedPinAttempts
                    onError("PIN Admin salah. Sisa percobaan: $left")
                }
                return@launch
            }
            consecutiveFailedPinAttempts = 0
            pinLockoutUntilMillis = 0L
            onSuccess()
        }
    }

    /**
     * Resets the 4-digit Admin PIN after the active owner re-authenticates their Google account.
     */
    fun resetAdminPinAfterGoogleReAuth(
        verifiedGoogleEmail: String,
        newPin: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val activeEmail = currentUserEmail
        if (activeEmail.isBlank() || !verifiedGoogleEmail.trim().equals(activeEmail, ignoreCase = true)) {
            onError("Akun Google yang dipilih tidak cocok dengan akun pemilik aktif ($activeEmail).")
            return
        }
        if (!PinSecurityHelper.isValidNewAdminPinFormat(newPin)) {
            onError("PIN Admin baru harus tepat 4 angka.")
            return
        }
        val profile = businessProfile.value
        viewModelScope.launch {
            val (salt, hash) = withContext(Dispatchers.Default) {
                val generatedSalt = PinSecurityHelper.generateSaltHex()
                val computedHash = PinSecurityHelper.hashPin(newPin, generatedSalt)
                generatedSalt to computedHash
            }
            val pinResult = repository.saveAdminPin(
                adminPinHash = hash,
                adminPinSalt = salt,
                existingProfile = profile,
                isOnline = isOnline.value
            )
            pinResult.onSuccess {
                consecutiveFailedPinAttempts = 0
                pinLockoutUntilMillis = 0L
                deviceIdentityStore.setCachedPinEnabled(currentUserId, true)
                _statusBanner.value = "PIN Admin 4 angka berhasil disetel ulang."
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal menyetel ulang PIN Admin.")
            }
        }
    }

    fun verifyAdminPinAndUnlockCurrentDevice(
        enteredPin: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val now = System.currentTimeMillis()
        if (now < pinLockoutUntilMillis) {
            val remainingSec = ((pinLockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
            onError("Terlalu banyak percobaan salah. Coba lagi dalam $remainingSec detik.")
            return
        }
        val profile = businessProfile.value
        if (!profile.hasAdminPin) {
            onError("PIN Admin belum diatur di akun ini.")
            return
        }
        viewModelScope.launch {
            val valid = withContext(Dispatchers.Default) {
                PinSecurityHelper.verifyPin(
                    pin = enteredPin,
                    saltHex = profile.adminPinSalt,
                    expectedHashHex = profile.adminPinHash
                )
            }
            if (!valid) {
                consecutiveFailedPinAttempts += 1
                if (consecutiveFailedPinAttempts >= MAX_PIN_ATTEMPTS) {
                    pinLockoutUntilMillis = System.currentTimeMillis() + PIN_COOLDOWN_MILLIS
                    consecutiveFailedPinAttempts = 0
                    onError("PIN salah 5 kali. Tunggu 30 detik sebelum mencoba lagi.")
                } else {
                    val left = MAX_PIN_ATTEMPTS - consecutiveFailedPinAttempts
                    onError("PIN Admin salah. Sisa percobaan: $left")
                }
                return@launch
            }

            consecutiveFailedPinAttempts = 0
            pinLockoutUntilMillis = 0L
            val existingDev = registeredDevices.value.firstOrNull { it.deviceId == currentDeviceId }
            val result = repository.upsertDeviceAccess(
                deviceId = currentDeviceId,
                deviceName = existingDev?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
                role = DeviceRole.ADMIN,
                existsInCloud = existingDev != null,
                isOnline = isOnline.value
            )
            result.onSuccess {
                deviceIdentityStore.setCachedRole(currentUserId, DeviceRole.ADMIN)
                _statusBanner.value = "Mode Admin berhasil dibuka pada perangkat ini."
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal membuka akses perangkat.")
            }
        }
    }

    fun updateDeviceRole(
        device: DeviceAccess,
        newRole: DeviceRole,
        onError: (String) -> Unit = {}
    ) {
        if (newRole.isStaff && !businessProfile.value.hasAdminPin) {
            onError("Buat PIN Admin terlebih dahulu sebelum mengunci perangkat ke Mode Karyawan.")
            return
        }
        viewModelScope.launch {
            val result = repository.upsertDeviceAccess(
                deviceId = device.deviceId,
                deviceName = device.deviceName.ifBlank { defaultDeviceName },
                role = newRole,
                existsInCloud = true,
                isOnline = isOnline.value
            )
            result.onSuccess {
                if (device.deviceId == currentDeviceId) {
                    deviceIdentityStore.setCachedRole(currentUserId, newRole)
                }
                val actionLabel = when (newRole) {
                    DeviceRole.STAFF_NOTA_30 -> "diatur ke Mode Karyawan (Nota 30 Saja)"
                    DeviceRole.STAFF_NOTA_30_300 -> "diatur ke Mode Karyawan (Nota 30 + Timbang 300)"
                    DeviceRole.ADMIN -> "dibuka menjadi Admin (Akses Penuh)"
                }
                _statusBanner.value = "${device.deviceName} $actionLabel."
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal mengubah peran perangkat.")
            }
        }
    }

    fun lockCurrentDeviceToStaff(
        targetRole: DeviceRole = DeviceRole.STAFF_NOTA_30,
        onError: (String) -> Unit = {}
    ) {
        if (!businessProfile.value.hasAdminPin) {
            onError("Buat PIN Admin terlebih dahulu sebelum mengunci perangkat ini.")
            return
        }
        val staffRole = if (targetRole.isStaff) targetRole else DeviceRole.STAFF_NOTA_30
        val existingDev = registeredDevices.value.firstOrNull { it.deviceId == currentDeviceId }
        viewModelScope.launch {
            val result = repository.upsertDeviceAccess(
                deviceId = currentDeviceId,
                deviceName = existingDev?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
                role = staffRole,
                existsInCloud = existingDev != null,
                isOnline = isOnline.value
            )
            result.onSuccess {
                deviceIdentityStore.setCachedRole(currentUserId, staffRole)
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal mengunci perangkat.")
            }
        }
    }

    fun renameDevice(
        device: DeviceAccess,
        newName: String,
        onComplete: () -> Unit = {}
    ) {
        val clean = newName.trim().take(80)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val result = repository.upsertDeviceAccess(
                deviceId = device.deviceId,
                deviceName = clean,
                role = device.resolvedRole(),
                existsInCloud = true,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Nama perangkat diubah menjadi \"$clean\"."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal mengganti nama perangkat: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteDeviceRecord(device: DeviceAccess) {
        if (device.deviceId == currentDeviceId) {
            _statusBanner.value = "Tidak dapat menghapus perangkat yang sedang dipakai."
            return
        }
        viewModelScope.launch {
            val result = repository.deleteDeviceAccess(
                deviceId = device.deviceId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Perangkat \"${device.deviceName}\" dihapus dari daftar."
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus perangkat: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun saveExpense(
        entry: ExpenseEntry,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val knownCatKeys = catalogFlow.value
                .filter { it.resolvedType() == CatalogType.EXPENSE_CATEGORY }
                .map { it.name.trim().lowercase(idLocale) }
                .toSet()
            val result = repository.saveExpense(
                entry = entry,
                knownCategories = knownCatKeys,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                _statusBanner.value = if (isOnline.value) {
                    "Pengeluaran \"${saved.categoryName}\" tersimpan & memotong ${saved.resolvedPaymentMethod().label}."
                } else {
                    "Pengeluaran \"${saved.categoryName}\" tersimpan offline & menunggu sinkron cloud."
                }
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal menyimpan pengeluaran."
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun updateExpense(
        entry: ExpenseEntry,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val knownCatKeys = catalogFlow.value
                .filter { it.resolvedType() == CatalogType.EXPENSE_CATEGORY }
                .map { it.name.trim().lowercase(idLocale) }
                .toSet()
            val result = repository.updateExpense(
                entry = entry,
                knownCategories = knownCatKeys,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                _statusBanner.value = "Pengeluaran \"${saved.categoryName}\" berhasil diperbarui."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal memperbarui pengeluaran."
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun deleteExpense(expenseId: String, categoryLabel: String = "") {
        viewModelScope.launch {
            val result = repository.deleteExpense(
                expenseId = expenseId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                val suffix = if (categoryLabel.isNotBlank()) " \"$categoryLabel\"" else ""
                _statusBanner.value = "Pengeluaran$suffix dihapus & saldo kas disesuaikan."
                scheduleDriveAutoSyncIfEnabled()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus pengeluaran: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun saveCashJournal(
        entry: CashJournalEntry,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveCashJournal(
                entry = entry,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                _statusBanner.value = "Jurnal \"${saved.resolvedEntryType().shortLabel}\" disimpan & saldo kas diperbarui."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal menyimpan jurnal kas."
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun updateCashJournal(
        entry: CashJournalEntry,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.updateCashJournal(
                entry = entry,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                _statusBanner.value = "Jurnal \"${saved.resolvedEntryType().shortLabel}\" berhasil diperbarui."
                scheduleDriveAutoSyncIfEnabled()
                onComplete()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal memperbarui jurnal kas."
                _statusBanner.value = msg
                onError(msg)
            }
        }
    }

    fun deleteCashJournal(entryId: String, label: String = "") {
        viewModelScope.launch {
            val result = repository.deleteCashJournal(
                entryId = entryId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                val suffix = if (label.isNotBlank()) " \"$label\"" else ""
                _statusBanner.value = "Jurnal$suffix dihapus & saldo kas disesuaikan."
                scheduleDriveAutoSyncIfEnabled()
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus jurnal kas: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    // ==================== LOCAL BACKUP, RESTORE & GOOGLE DRIVE/SHEETS ====================

    suspend fun buildCurrentBackupArchive(): FullBackupArchive = withContext(Dispatchers.Default) {
        val localFallback = localMirrorRepository.buildArchiveFromLocal(currentUserId)
        val liveProfile = businessProfile.value
        val liveTx = (transactionsState.value as? UiState.Success)?.data?.map { it.transaction.toDto() }
        val liveSales = (salesState.value as? UiState.Success)?.data?.map { it.sale.toDto() }
        val liveExpenses = (expensesState.value as? UiState.Success)?.data?.map { it.expense.toDto() }
        val liveCashJournals = (cashJournalsState.value as? UiState.Success)?.data?.map { it.entry.toDto() }
        val liveDrafts = (weighingDraftsState.value as? UiState.Success)?.data?.map { it.draft.toDto() }
        val liveCommodities = firestoreCommoditiesFlow.value.map { it.toDto() }
        val liveCatalog = catalogFlow.value.map { it.toDto() }
        val liveContacts = contacts.value.map { it.toDto() }
        val liveDebts = debtEntries.value.map { it.toDto() }

        FullBackupArchive(
            schemaVersion = FullBackupArchive.CURRENT_SCHEMA_VERSION,
            exportedAtMillis = System.currentTimeMillis(),
            businessName = liveProfile.businessName.ifBlank { localFallback.businessName },
            profile = liveProfile.toDto(),
            commodities = liveCommodities.ifEmpty { localFallback.commodities },
            catalog = liveCatalog.ifEmpty { localFallback.catalog },
            contacts = liveContacts.ifEmpty { localFallback.contacts },
            transactions = liveTx ?: localFallback.transactions,
            sales = liveSales ?: localFallback.sales,
            debtEntries = liveDebts.ifEmpty { localFallback.debtEntries },
            weighingDrafts = liveDrafts ?: localFallback.weighingDrafts,
            expenses = liveExpenses ?: localFallback.expenses,
            cashJournals = liveCashJournals ?: localFallback.cashJournals
        )
    }

    fun restoreFromBackupArchive(
        archive: FullBackupArchive,
        onComplete: (Result<RestoreResultSummary>) -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                localMirrorRepository.upsertArchiveLocally(currentUserId, archive)
            }
            val existingIds = RestoreExistingIds(
                profileExists = businessProfile.value.createdAt != null,
                commodityIds = firestoreCommoditiesFlow.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                catalogIds = catalogFlow.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                contactIds = contacts.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                transactionIds = (transactionsState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.transaction.id.ifBlank { null } }?.toSet().orEmpty(),
                saleIds = (salesState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.sale.id.ifBlank { null } }?.toSet().orEmpty(),
                debtEntryIds = debtEntries.value.mapNotNull { it.id.ifBlank { null } }.toSet(),
                draftIds = (weighingDraftsState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.draft.id.ifBlank { null } }?.toSet().orEmpty(),
                expenseIds = (expensesState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.expense.id.ifBlank { null } }?.toSet().orEmpty(),
                cashJournalIds = (cashJournalsState.value as? UiState.Success)?.data
                    ?.mapNotNull { it.entry.id.ifBlank { null } }?.toSet().orEmpty()
            )
            val result = backupRestorer.mergeRestoreArchive(
                archive = archive,
                existingProfile = businessProfile.value,
                existingIds = existingIds,
                isOnline = isOnline.value
            )
            result.onSuccess { summary ->
                _statusBanner.value = "Berhasil memulihkan ${summary.restoredCount} catatan ke HP & Firebase."
            }.onFailure { err ->
                _statusBanner.value = "Restore lokal berhasil, tetapi sync cloud gagal: ${err.localizedMessage ?: "Coba lagi"}"
            }
            onComplete(result)
        }
    }

    fun setDriveAutoSync(enabled: Boolean) {
        val updated = _driveSyncConfig.value.copy(autoSyncEnabled = enabled)
        _driveSyncConfig.value = updated
        driveSyncPrefsStore.save(currentUserId, updated)
        if (enabled) {
            scheduleDriveAutoSyncIfEnabled()
        }
    }

    fun disconnectGoogleDrive() {
        driveAutoSyncJob?.cancel()
        driveSyncPrefsStore.clearConnection(currentUserId)
        _driveSyncConfig.value = driveSyncPrefsStore.load(currentUserId)
        _driveSyncError.value = null
        _statusBanner.value = "Koneksi otomatis Google Drive & Sheets diputus."
    }

    fun syncToGoogleDriveNow(
        accessToken: String,
        showBanner: Boolean = true,
        onComplete: (Result<DriveSyncOutcome>) -> Unit = {}
    ) {
        if (_isDriveSyncing.value) return
        viewModelScope.launch {
            _isDriveSyncing.value = true
            _driveSyncError.value = null
            try {
                val archive = buildCurrentBackupArchive()
                val current = _driveSyncConfig.value
                val result = driveSyncService.syncAllToGoogleDriveAndSheets(
                    accessToken = accessToken,
                    archive = archive,
                    financialSummary = financialSummary.value,
                    partySummaries = partySummaries.value,
                    existingFolderId = current.folderId,
                    existingSpreadsheetId = current.spreadsheetId,
                    existingBackupFileId = current.backupFileId
                )
                result.onSuccess { outcome ->
                    val updated = current.copy(
                        isConnected = true,
                        folderId = outcome.folderId,
                        spreadsheetId = outcome.spreadsheetId,
                        spreadsheetUrl = outcome.spreadsheetUrl,
                        backupFileId = outcome.backupFileId,
                        lastSyncMillis = outcome.syncedAtMillis,
                        lastSyncSummary = outcome.summaryMessage
                    )
                    _driveSyncConfig.value = updated
                    driveSyncPrefsStore.save(currentUserId, updated)
                    if (showBanner) {
                        _statusBanner.value = "Google Drive & Sheets diperbarui: ${outcome.summaryMessage}"
                    }
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Gagal sinkron ke Google Drive/Sheets."
                    _driveSyncError.value = msg
                    if (showBanner) {
                        _statusBanner.value = msg
                    }
                }
                onComplete(result)
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    fun downloadBackupFromDriveForPreview(
        accessToken: String,
        onLoaded: (FullBackupArchive) -> Unit,
        onError: (String) -> Unit
    ) {
        if (_isDriveSyncing.value) return
        viewModelScope.launch {
            _isDriveSyncing.value = true
            _driveSyncError.value = null
            try {
                val current = _driveSyncConfig.value
                val result = driveSyncService.downloadBackupFromDrive(
                    accessToken = accessToken,
                    existingFolderId = current.folderId,
                    existingBackupFileId = current.backupFileId
                )
                result.onSuccess { archive ->
                    onLoaded(archive)
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Gagal mengunduh backup dari Google Drive."
                    _driveSyncError.value = msg
                    onError(msg)
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    private fun scheduleDriveAutoSyncIfEnabled() {
        val cfg = _driveSyncConfig.value
        if (!cfg.isConnected || !cfg.autoSyncEnabled) return
        if (!isOnline.value) return
        if (deviceAccessState.value.effectiveRole.isStaff) return

        driveAutoSyncJob?.cancel()
        driveAutoSyncJob = viewModelScope.launch {
            delay(DRIVE_AUTO_SYNC_DEBOUNCE_MILLIS)
            val token = GoogleDriveAuthHelper.tryGetSilentAccessToken(appContext)
            if (!token.isNullOrBlank()) {
                syncToGoogleDriveNow(accessToken = token, showBanner = false)
            }
        }
    }

    private companion object {
        const val TAG = "AppViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val MAX_PIN_ATTEMPTS = 5
        const val PIN_COOLDOWN_MILLIS = 30_000L
        const val DRIVE_AUTO_SYNC_DEBOUNCE_MILLIS = 4_000L
    }
}
