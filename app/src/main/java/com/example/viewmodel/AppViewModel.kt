package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudSyncRepository
import com.example.data.NotaRepository
import com.example.data.model.BusinessProfile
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
import com.example.data.model.SyncedExpenseEntry
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.SyncedWeighingDraft
import com.example.data.model.UiState
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.CommodityStockSummary
import com.example.domain.FifoCalculator
import com.example.domain.PartyBalanceCalculator
import com.example.domain.PartyLedgerSummary
import com.example.util.DeviceIdentityStore
import com.example.util.NetworkMonitor
import com.example.util.PinSecurityHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
    val totalPayableToSellers: Double = 0.0,
    val totalReceivableFromBuyers: Double = 0.0,
    val activePayablePartyCount: Int = 0,
    val activeReceivablePartyCount: Int = 0
)

class AppViewModel(
    private val repository: NotaRepository,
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

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = networkMonitor.isCurrentlyOnline()
        )

    val businessProfile: StateFlow<BusinessProfile> = repository.observeBusinessProfile(currentUserId)
        .onEach { _profileLoaded.value = true }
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
        .onEach { _devicesLoaded.value = true }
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
                // New unregistered device: locked to Karyawan (Nota 30) automatically if Admin PIN is active
                val initialRole = if (hasPin) DeviceRole.STAFF_NOTA_30 else DeviceRole.ADMIN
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
        expensesState
    ) { txState, saleState, draftState, expState ->
        val txPending = if (txState is UiState.Success) txState.data.count { it.pendingSync } else 0
        val salePending = if (saleState is UiState.Success) saleState.data.count { it.pendingSync } else 0
        val draftPending = if (draftState is UiState.Success) draftState.data.count { it.pendingSync } else 0
        val expPending = if (expState is UiState.Success) expState.data.count { it.pendingSync } else 0
        txPending + salePending + draftPending + expPending
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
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

    private val debtAndExpensesFlow = combine(debtEntries, expensesState) { entries, expState ->
        val expenses = if (expState is UiState.Success) expState.data.map { it.expense } else emptyList()
        entries to expenses
    }

    val financialSummary: StateFlow<FinancialSummary> = combine(
        businessProfile,
        transactionsState,
        salesState,
        partySummaries,
        debtAndExpensesFlow
    ) { profile, txState, saleState, summaries, (entries, expenses) ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()

        val cashOut = purchases.sumOf { it.cashPaid }
        val bankOut = purchases.sumOf { it.bankPaid }
        val cashIn = sales.sumOf { it.cashReceived }
        val bankIn = sales.sumOf { it.bankReceived }

        val debtImpact = PartyBalanceCalculator.computeDebtCashImpact(entries)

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
            currentCashBalance = profile.initialCashBalance + cashIn + debtImpact.cashIn - cashOut - debtImpact.cashOut - cashOutExpenses,
            currentBankBalance = profile.initialBankBalance + bankIn + debtImpact.bankIn - bankOut - debtImpact.bankOut - bankOutExpenses,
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

    fun deleteWeighingDraft(draftId: String, showBanner: Boolean = true) {
        viewModelScope.launch {
            val result = repository.deleteWeighingDraft(
                draftId = draftId,
                isOnline = isOnline.value
            )
            if (showBanner) {
                result.onSuccess {
                    _statusBanner.value = "Draf timbangan 300 berhasil dihapus."
                }.onFailure { err ->
                    _statusBanner.value = "Gagal menghapus draf: ${err.localizedMessage ?: "Coba lagi"}"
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
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.saveDebtEntry(
                entry = entry,
                isOnline = isOnline.value
            )
            result.onSuccess { saved ->
                _statusBanner.value = "${saved.resolvedEntryType().shortLabel} untuk ${saved.contactName} tercatat (${saved.resolvedPaymentMethod().label})."
                onComplete()
            }.onFailure { err ->
                _statusBanner.value = "Gagal mencatat mutasi: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    fun deleteDebtEntry(entryId: String) {
        viewModelScope.launch {
            val result = repository.deleteDebtEntry(
                entryId = entryId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Catatan cicilan/kasbon berhasil dihapus."
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus catatan: ${err.localizedMessage ?: "Coba lagi"}"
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
        if (!PinSecurityHelper.isValidPinFormat(newPin)) {
            onError("PIN Admin harus terdiri dari 4 sampai 6 angka.")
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
                // Ensure the current device is explicitly recorded as ADMIN
                val existingDev = registeredDevices.value.firstOrNull { it.deviceId == currentDeviceId }
                repository.upsertDeviceAccess(
                    deviceId = currentDeviceId,
                    deviceName = existingDev?.deviceName?.ifBlank { defaultDeviceName } ?: defaultDeviceName,
                    role = DeviceRole.ADMIN,
                    existsInCloud = existingDev != null,
                    isOnline = isOnline.value
                )
                deviceIdentityStore.setCachedRole(currentUserId, DeviceRole.ADMIN)
                _statusBanner.value = "PIN Admin berhasil disimpan. Perangkat baru otomatis terkunci Mode Karyawan."
                onSuccess()
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Gagal menyimpan PIN Admin.")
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
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus pengeluaran: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    private companion object {
        const val TAG = "AppViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val MAX_PIN_ATTEMPTS = 5
        const val PIN_COOLDOWN_MILLIS = 30_000L
    }
}
