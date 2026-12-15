package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WorkspaceAccessMode {
    ADMIN,
    STAFF_PIN_LOCKED,
    STAFF_EMAIL_LINKED,
    STAFF_REVOKED
}

enum class StaffMemberStatus {
    ACTIVE,
    REVOKED;

    companion object {
        fun fromRaw(raw: String?): StaffMemberStatus =
            entries.firstOrNull { it.name == raw } ?: REVOKED
    }
}

@Keep
@IgnoreExtraProperties
data class WorkspaceDirectoryEntry(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val businessName: String = "",
    val teamPinSalt: String = "",
    val pairingEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkspacePublicInfo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "UD. Nota Timbang Hasil Bumi",
    val businessAddress: String = "",
    val businessPhone: String = "",
    val defaultStaffAllowEceran: Boolean = true,
    val activeReceiptTemplateId: String = "",
    val activeStoreReceiptTemplateId: String = "",
    val activeLayoutPresetId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val staffUid: String = "",
    val staffEmail: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val status: String = StaffMemberStatus.ACTIVE.name,
    val allowEceran: Boolean = true,
    val submittedPinHash: String = "",
    val lastActiveMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): StaffMemberStatus = StaffMemberStatus.fromRaw(status)
    val activeMember: Boolean
        get() = resolvedStatus() == StaffMemberStatus.ACTIVE
}

@Keep
@IgnoreExtraProperties
data class StaffLink(
    @DocumentId val id: String = "",
    val staffUid: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val businessName: String = "",
    val deviceName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WeighingRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val recordDateMillis: Long = System.currentTimeMillis(),
    val gridCapacity: Long = 300L,
    val partyName: String = "",
    val commodityName: String = "",
    val weights: List<Double> = emptyList(),
    val weightCellIndices: List<Long> = emptyList(),
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val sackTarePerSackKg: Double = 0.0,
    val autoSackDeductionKg: Double = 0.0,
    val moistureDeductionKg: Double = 0.0,
    val dirtDeductionKg: Double = 0.0,
    val netWeightKg: Double = 0.0,
    val note: String = "",
    val sourceDeviceName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SyncedWeighingRecord(
    val record: WeighingRecord,
    val pendingSync: Boolean
)

@Keep
@IgnoreExtraProperties
data class TeamOrderItem(
    val id: String = "",
    val name: String = "",
    val qtyText: String = "",
    val checked: Boolean = false,
    val checkedByName: String = "",
    val productId: String = "",
    val qtyNumeric: Double = 0.0,
    val unit: String = ""
) {
    fun toFirestoreMap(): Map<String, Any> = buildMap {
        put("id", id.take(40))
        put("name", name.trim().take(120))
        put("qtyText", qtyText.trim().take(60))
        put("checked", checked)
        put("checkedByName", checkedByName.trim().take(80))
        if (productId.isNotBlank()) put("productId", productId.trim().take(128))
        if (qtyNumeric > 0.0) put("qtyNumeric", qtyNumeric)
        if (unit.isNotBlank()) put("unit", unit.trim().take(30))
    }
}

@Keep
@IgnoreExtraProperties
data class TeamOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderNumber: String = "",
    val sourceSaleId: String = "",
    val recipientName: String = "",
    val note: String = "",
    val items: List<TeamOrderItem> = emptyList(),
    val targetMemberIds: List<String> = listOf("ALL"),
    val acknowledgedBy: Map<String, Long> = emptyMap(),
    val hasImage: Boolean = false,
    val completed: Boolean = false,
    val createdByName: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun targetsMember(memberKeys: Set<String>): Boolean {
        if (targetMemberIds.isEmpty() || targetMemberIds.contains("ALL")) return true
        return targetMemberIds.any { it in memberKeys }
    }

    fun acknowledgedByAny(memberKeys: Set<String>): Boolean =
        memberKeys.any { acknowledgedBy.containsKey(it) }

    val checkedCount: Int
        get() = items.count { it.checked }
}

@Keep
@IgnoreExtraProperties
data class TeamOrderImage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderId: String = "",
    val imageBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class IntercomStatus {
    LIVE,
    ENDED;

    companion object {
        fun fromRaw(raw: String?): IntercomStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class IntercomSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val initiatorUid: String = "",
    val initiatorDeviceId: String = "",
    val initiatorName: String = "",
    val initiatorAdmin: Boolean = true,
    val targetMemberIds: List<String> = listOf("ALL"),
    val status: String = IntercomStatus.LIVE.name,
    val answeredBy: Map<String, Long> = emptyMap(),
    val startedAtMillis: Long = System.currentTimeMillis(),
    val endedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedStatus(): IntercomStatus = IntercomStatus.fromRaw(status)

    val liveNow: Boolean
        get() = resolvedStatus() == IntercomStatus.LIVE

    val isStaffCallingAdmin: Boolean
        get() = !initiatorAdmin || targetMemberIds.contains("ADMIN_ONLY") || targetMemberIds.contains("ADMIN")

    fun targetsStaffKeys(memberKeys: Set<String>): Boolean {
        if (isStaffCallingAdmin) return false
        if (targetMemberIds.isEmpty() || targetMemberIds.contains("ALL")) return true
        return targetMemberIds.any { it in memberKeys }
    }
}

@Keep
@IgnoreExtraProperties
data class IntercomChunk(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val senderUid: String = "",
    val senderDeviceId: String = "",
    val senderName: String = "",
    val seq: Long = 0L,
    val sampleRate: Long = 8000L,
    val adpcmBase64: String = "",
    val rmsLevel: Double = 0.0,
    val sentAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UplineLink(
    @DocumentId val id: String = "",
    val downlineUid: String = "",
    val downlineEmail: String = "",
    val downlineBusinessName: String = "",
    val uplineEmail: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UplineCommodityStock(
    val commodityName: String = "",
    val availableKg: Double = 0.0,
    val totalSacks: Long = 0L
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "commodityName" to commodityName.trim().take(80),
        "availableKg" to availableKg.coerceAtLeast(0.0),
        "totalSacks" to totalSacks.coerceAtLeast(0L)
    )
}

@Keep
@IgnoreExtraProperties
data class UplineDailyWeighing(
    val dateKey: String = "",
    val commodityName: String = "",
    val totalGrossKg: Double = 0.0,
    val totalNetKg: Double = 0.0,
    val totalSacks: Long = 0L,
    val slipCount: Long = 0L
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "dateKey" to dateKey.trim().take(20),
        "commodityName" to commodityName.trim().take(80),
        "totalGrossKg" to totalGrossKg.coerceAtLeast(0.0),
        "totalNetKg" to totalNetKg.coerceAtLeast(0.0),
        "totalSacks" to totalSacks.coerceAtLeast(0L),
        "slipCount" to slipCount.coerceAtLeast(0L)
    )
}

@Keep
@IgnoreExtraProperties
data class UplineSummary(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessName: String = "",
    val commoditiesStock: List<UplineCommodityStock> = emptyList(),
    val dailyWeighings: List<UplineDailyWeighing> = emptyList(),
    val summaryUpdatedAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class IntercomTargetOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val emailLinked: Boolean
)
