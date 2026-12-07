package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudSyncRepository
import com.example.data.NotaRepository
import com.example.data.model.BusinessProfile
import com.example.data.model.CatalogType
import com.example.data.model.SyncedTransaction
import com.example.data.model.UiState
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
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

class AppViewModel(
    private val repository: NotaRepository,
    private val networkMonitor: NetworkMonitor,
    private val cloudSyncRepository: CloudSyncRepository,
    private val currentUserId: String
) : ViewModel() {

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

    val pendingSyncCount: StateFlow<Int> = transactionsState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.count { it.pendingSync }
                else -> 0
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0
        )

    val savedSellers: StateFlow<List<String>> = combine(catalogFlow, transactionsState) { catalog, txState ->
        val map = linkedMapOf<String, String>()
        catalog.filter { it.resolvedType() == CatalogType.SELLER }.forEach { entry ->
            val key = entry.name.trim().lowercase(Locale("id", "ID"))
            if (key.isNotEmpty() && key !in map) map[key] = entry.name.trim()
        }
        if (txState is UiState.Success) {
            txState.data.forEach { synced ->
                val name = synced.transaction.sellerName.trim()
                val key = name.lowercase(Locale("id", "ID"))
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.sortedBy { it.lowercase(Locale("id", "ID")) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    val savedCommodities: StateFlow<List<String>> = combine(catalogFlow, transactionsState) { catalog, txState ->
        val map = linkedMapOf<String, String>()
        CommodityRules.defaultCommodities.forEach { item ->
            map[item.lowercase(Locale("id", "ID"))] = item
        }
        catalog.filter { it.resolvedType() == CatalogType.COMMODITY }.forEach { entry ->
            val name = entry.name.trim()
            val key = name.lowercase(Locale("id", "ID"))
            if (key.isNotEmpty() && key !in map) map[key] = name
        }
        if (txState is UiState.Success) {
            txState.data.forEach { synced ->
                val name = synced.transaction.commodityName.trim()
                val key = name.lowercase(Locale("id", "ID"))
                if (key.isNotEmpty() && key !in map) map[key] = name
            }
        }
        map.values.toList()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = CommodityRules.defaultCommodities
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

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            val result = repository.deleteTransaction(
                transactionId = transactionId,
                isOnline = isOnline.value
            )
            result.onSuccess {
                _statusBanner.value = "Transaksi berhasil dihapus permanen."
            }.onFailure { err ->
                _statusBanner.value = "Gagal menghapus transaksi: ${err.localizedMessage ?: "Coba lagi"}"
            }
        }
    }

    suspend fun saveWeighingTransaction(transaction: WeighingTransaction): Result<WeighingTransaction> {
        val knownSellers = savedSellers.value
            .map { it.lowercase(Locale("id", "ID")) }
            .toSet()
        val knownCommodities = savedCommodities.value
            .map { it.lowercase(Locale("id", "ID")) }
            .toSet()
        val result = repository.saveTransaction(
            transaction = transaction,
            knownSellers = knownSellers,
            knownCommodities = knownCommodities,
            isOnline = isOnline.value
        )
        result.onSuccess { saved ->
            // Optionally forward to Google Apps Script webhook when URL is configured and device is online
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

    private companion object {
        const val TAG = "AppViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
