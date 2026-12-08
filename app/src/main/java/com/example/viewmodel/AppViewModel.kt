package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudSyncRepository
import com.example.data.NotaRepository
import com.example.data.model.BusinessProfile
import com.example.data.model.CatalogType
import com.example.data.model.CommodityConfig
import com.example.data.model.SalesTransaction
import com.example.data.model.SyncedSale
import com.example.data.model.SyncedTransaction
import com.example.data.model.UiState
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.CommodityStockSummary
import com.example.domain.FifoCalculator
import com.example.util.NetworkMonitor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

data class FinancialSummary(
    val initialCashBalance: Double = 0.0,
    val initialBankBalance: Double = 0.0,
    val currentCashBalance: Double = 0.0,
    val currentBankBalance: Double = 0.0,
    val totalCashOutPurchases: Double = 0.0,
    val totalBankOutPurchases: Double = 0.0,
    val totalCashInSales: Double = 0.0,
    val totalBankInSales: Double = 0.0,
    val totalPayableToSellers: Double = 0.0,
    val totalReceivableFromBuyers: Double = 0.0
)

class AppViewModel(
    private val repository: NotaRepository,
    private val networkMonitor: NetworkMonitor,
    private val cloudSyncRepository: CloudSyncRepository,
    private val currentUserId: String
) : ViewModel() {

    private val idLocale = Locale("id", "ID")

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = networkMonitor.isCurrentlyOnline()
        )

    val businessProfile: StateFlow<BusinessProfile> = repository.observeBusinessProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing business profile", firestoreError ?: error)
            emit(BusinessProfile(id = currentUserId, userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = BusinessProfile(id = currentUserId, userId = currentUserId)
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

    val pendingSyncCount: StateFlow<Int> = combine(transactionsState, salesState) { txState, saleState ->
        val txPending = if (txState is UiState.Success) txState.data.count { it.pendingSync } else 0
        val salePending = if (saleState is UiState.Success) saleState.data.count { it.pendingSync } else 0
        txPending + salePending
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = 0
    )

    val savedSellers: StateFlow<List<String>> = combine(catalogFlow, transactionsState) { catalog, txState ->
        val map = linkedMapOf<String, String>()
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
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    val savedBuyers: StateFlow<List<String>> = combine(catalogFlow, salesState) { catalog, saleState ->
        val map = linkedMapOf<String, String>()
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
    }.stateIn(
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
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = CommodityRules.defaultCommodities
    )

    val financialSummary: StateFlow<FinancialSummary> = combine(
        businessProfile,
        transactionsState,
        salesState
    ) { profile, txState, saleState ->
        val purchases = if (txState is UiState.Success) txState.data.map { it.transaction } else emptyList()
        val sales = if (saleState is UiState.Success) saleState.data.map { it.sale } else emptyList()

        val cashOut = purchases.sumOf { it.cashPaid }
        val bankOut = purchases.sumOf { it.bankPaid }
        val payable = purchases.sumOf { it.unpaidAmount }

        val cashIn = sales.sumOf { it.cashReceived }
        val bankIn = sales.sumOf { it.bankReceived }
        val receivable = sales.sumOf { it.unpaidAmount }

        FinancialSummary(
            initialCashBalance = profile.initialCashBalance,
            initialBankBalance = profile.initialBankBalance,
            currentCashBalance = profile.initialCashBalance + cashIn - cashOut,
            currentBankBalance = profile.initialBankBalance + bankIn - bankOut,
            totalCashOutPurchases = cashOut,
            totalBankOutPurchases = bankOut,
            totalCashInSales = cashIn,
            totalBankInSales = bankIn,
            totalPayableToSellers = payable,
            totalReceivableFromBuyers = receivable
        )
    }.stateIn(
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
    }.stateIn(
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

    suspend fun saveWeighingTransaction(transaction: WeighingTransaction): Result<WeighingTransaction> {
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

    suspend fun saveSalesTransaction(sale: SalesTransaction): Result<SalesTransaction> {
        val knownBuyers = savedBuyers.value
            .map { it.lowercase(idLocale) }
            .toSet()
        return repository.saveSale(
            sale = sale,
            knownBuyers = knownBuyers,
            isOnline = isOnline.value
        )
    }

    private companion object {
        const val TAG = "AppViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
