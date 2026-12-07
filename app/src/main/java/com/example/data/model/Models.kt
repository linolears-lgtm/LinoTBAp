package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class DeductionType(val label: String) {
    PERCENT("% (Persen)"),
    KG("Kg (Tetap)");

    companion object {
        fun fromRaw(raw: String?): DeductionType =
            entries.firstOrNull { it.name == raw } ?: PERCENT
    }
}

enum class CatalogType {
    SELLER,
    COMMODITY;

    companion object {
        fun fromRaw(raw: String?): CatalogType =
            entries.firstOrNull { it.name == raw } ?: SELLER
    }
}

@Keep
@IgnoreExtraProperties
data class BusinessProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "UD. Nota Timbang Hasil Bumi",
    val businessAddress: String = "",
    val businessPhone: String = "",
    val appsScriptUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WeighingTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val transactionDateMillis: Long = System.currentTimeMillis(),
    val sellerName: String = "",
    val commodityName: String = "",
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val deductionType: String = DeductionType.PERCENT.name,
    val deductionValue: Double = 0.0,
    val deductionKg: Double = 0.0,
    val netWeightKg: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val totalPrice: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedDeductionType(): DeductionType = DeductionType.fromRaw(deductionType)
}

data class SyncedTransaction(
    val transaction: WeighingTransaction,
    val pendingSync: Boolean
)

@Keep
@IgnoreExtraProperties
data class CatalogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val entryType: String = CatalogType.SELLER.name,
    val name: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): CatalogType = CatalogType.fromRaw(entryType)
}
