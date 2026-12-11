package com.example.domain

import com.example.data.model.DeductionType
import com.example.data.model.StaffDraftKind
import com.example.data.model.WeighingDraft
import kotlin.math.abs

data class StaffFieldChange(
    val label: String,
    val beforeText: String,
    val afterText: String,
    val deltaText: String? = null,
    val isCritical: Boolean = false
)

data class StaffWeightCellChange(
    val boxNumber: Long,
    val beforeWeightKg: Double?,
    val afterWeightKg: Double?
) {
    fun formatSummary(): String {
        val beforeStr = beforeWeightKg?.let { Formatters.formatKg(it) } ?: "(kosong)"
        val afterStr = afterWeightKg?.let { Formatters.formatKg(it) } ?: "(dihapus)"
        val delta = when {
            beforeWeightKg != null && afterWeightKg != null -> {
                val diff = afterWeightKg - beforeWeightKg
                if (abs(diff) > 0.0005) {
                    val sign = if (diff > 0) "+" else "-"
                    " ($sign${Formatters.formatKg(abs(diff))})"
                } else {
                    ""
                }
            }
            else -> ""
        }
        return "Kotak #$boxNumber: $beforeStr → $afterStr$delta"
    }
}

data class StaffEditDiffReport(
    val wasEdited: Boolean,
    val editedAtMillis: Long,
    val editedByDeviceName: String,
    val fieldChanges: List<StaffFieldChange>,
    val cellChanges: List<StaffWeightCellChange>
) {
    val hasAnyDifference: Boolean
        get() = fieldChanges.isNotEmpty() || cellChanges.isNotEmpty()
}

/**
 * Pure domain calculator that compares the immutable first-saved snapshot against the
 * current staff-edited draft so Admin can inspect exact before/after numbers during 1-by-1 review.
 */
object StaffEditAuditCalculator {

    private const val WEIGHT_EPSILON = 0.0005
    private const val MONEY_EPSILON = 0.5

    fun computeDiff(draft: WeighingDraft): StaffEditDiffReport {
        val original = draft.originalSnapshot
        if (!draft.wasEditedByStaff() || original == null) {
            return StaffEditDiffReport(
                wasEdited = draft.wasEditedByStaff(),
                editedAtMillis = draft.editedAtMillis,
                editedByDeviceName = draft.editedByDeviceName,
                fieldChanges = emptyList(),
                cellChanges = emptyList()
            )
        }

        val kind = draft.resolvedDraftKind()
        val fieldChanges = mutableListOf<StaffFieldChange>()

        if (original.partyName.trim() != draft.partyName.trim()) {
            fieldChanges.add(
                StaffFieldChange(
                    label = "Nama Pihak",
                    beforeText = original.partyName.ifBlank { "-" },
                    afterText = draft.partyName.ifBlank { "-" }
                )
            )
        }

        if (original.commodityName.trim() != draft.commodityName.trim()) {
            fieldChanges.add(
                StaffFieldChange(
                    label = "Jenis Barang",
                    beforeText = original.commodityName.ifBlank { "-" },
                    afterText = draft.commodityName.ifBlank { "-" },
                    isCritical = true
                )
            )
        }

        if (abs(original.grossWeightKg - draft.grossWeightKg) > WEIGHT_EPSILON) {
            val delta = draft.grossWeightKg - original.grossWeightKg
            fieldChanges.add(
                StaffFieldChange(
                    label = "Berat Bruto",
                    beforeText = Formatters.formatKg(original.grossWeightKg),
                    afterText = Formatters.formatKg(draft.grossWeightKg),
                    deltaText = formatSignedKg(delta),
                    isCritical = true
                )
            )
        }

        if (kind == StaffDraftKind.ECERAN) {
            if (abs(original.autoSackDeductionKg - draft.autoSackDeductionKg) > WEIGHT_EPSILON) {
                val delta = draft.autoSackDeductionKg - original.autoSackDeductionKg
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Pot. Kemasan",
                        beforeText = Formatters.formatKg(original.autoSackDeductionKg),
                        afterText = Formatters.formatKg(draft.autoSackDeductionKg),
                        deltaText = formatSignedKg(delta),
                        isCritical = true
                    )
                )
            }

            if (
                original.resolvedDeductionType() != draft.resolvedDeductionType() ||
                abs(original.deductionValue - draft.deductionValue) > WEIGHT_EPSILON ||
                abs(original.deductionKg - draft.deductionKg) > WEIGHT_EPSILON
            ) {
                val beforeUnit = formatDeduction(original.resolvedDeductionType(), original.deductionValue, original.deductionKg)
                val afterUnit = formatDeduction(draft.resolvedDeductionType(), draft.deductionValue, draft.deductionKg)
                val deltaKg = draft.deductionKg - original.deductionKg
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Pot. Tambahan",
                        beforeText = beforeUnit,
                        afterText = afterUnit,
                        deltaText = if (abs(deltaKg) > WEIGHT_EPSILON) formatSignedKg(deltaKg) else null,
                        isCritical = true
                    )
                )
            }

            val origNet = if (original.netWeightKg > 0.0) original.netWeightKg else original.netAfterSackKg
            val currNet = draft.effectiveNetWeightKg()
            if (abs(origNet - currNet) > WEIGHT_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Berat Netto",
                        beforeText = Formatters.formatKg(origNet),
                        afterText = Formatters.formatKg(currNet),
                        deltaText = formatSignedKg(currNet - origNet),
                        isCritical = true
                    )
                )
            }

            if (abs(original.pricePerKg - draft.pricePerKg) > MONEY_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Harga / Kg",
                        beforeText = Formatters.formatRupiah(original.pricePerKg),
                        afterText = Formatters.formatRupiah(draft.pricePerKg),
                        deltaText = formatSignedRupiah(draft.pricePerKg - original.pricePerKg),
                        isCritical = true
                    )
                )
            }

            if (abs(original.totalPrice - draft.totalPrice) > MONEY_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Total Harga",
                        beforeText = Formatters.formatRupiah(original.totalPrice),
                        afterText = Formatters.formatRupiah(draft.totalPrice),
                        deltaText = formatSignedRupiah(draft.totalPrice - original.totalPrice),
                        isCritical = true
                    )
                )
            }

            if (abs(original.cashPaid - draft.cashPaid) > MONEY_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Bayar Tunai",
                        beforeText = Formatters.formatRupiah(original.cashPaid),
                        afterText = Formatters.formatRupiah(draft.cashPaid),
                        deltaText = formatSignedRupiah(draft.cashPaid - original.cashPaid),
                        isCritical = true
                    )
                )
            }

            if (abs(original.bankPaid - draft.bankPaid) > MONEY_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Bayar Bank",
                        beforeText = Formatters.formatRupiah(original.bankPaid),
                        afterText = Formatters.formatRupiah(draft.bankPaid),
                        deltaText = formatSignedRupiah(draft.bankPaid - original.bankPaid),
                        isCritical = true
                    )
                )
            }

            if (abs(original.unpaidAmount - draft.unpaidAmount) > MONEY_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Belum Lunas",
                        beforeText = Formatters.formatRupiah(original.unpaidAmount),
                        afterText = Formatters.formatRupiah(draft.unpaidAmount),
                        deltaText = formatSignedRupiah(draft.unpaidAmount - original.unpaidAmount),
                        isCritical = true
                    )
                )
            }

            if (abs(original.settledAmount - draft.settledAmount) > MONEY_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Potong Saldo",
                        beforeText = Formatters.formatRupiah(original.settledAmount),
                        afterText = Formatters.formatRupiah(draft.settledAmount),
                        deltaText = formatSignedRupiah(draft.settledAmount - original.settledAmount),
                        isCritical = true
                    )
                )
            }
        } else {
            if (original.sackCount != draft.sackCount) {
                val delta = draft.sackCount - original.sackCount
                val sign = if (delta > 0) "+" else ""
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Jumlah Karung",
                        beforeText = "${original.sackCount} krg",
                        afterText = "${draft.sackCount} krg",
                        deltaText = "$sign$delta krg",
                        isCritical = true
                    )
                )
            }

            if (abs(original.autoSackDeductionKg - draft.autoSackDeductionKg) > WEIGHT_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Pot. Karung",
                        beforeText = Formatters.formatKg(original.autoSackDeductionKg),
                        afterText = Formatters.formatKg(draft.autoSackDeductionKg),
                        deltaText = formatSignedKg(draft.autoSackDeductionKg - original.autoSackDeductionKg),
                        isCritical = true
                    )
                )
            }

            if (abs(original.netAfterSackKg - draft.netAfterSackKg) > WEIGHT_EPSILON) {
                fieldChanges.add(
                    StaffFieldChange(
                        label = "Pasca Karung",
                        beforeText = Formatters.formatKg(original.netAfterSackKg),
                        afterText = Formatters.formatKg(draft.netAfterSackKg),
                        deltaText = formatSignedKg(draft.netAfterSackKg - original.netAfterSackKg),
                        isCritical = true
                    )
                )
            }
        }

        if (original.note.trim() != draft.note.trim()) {
            fieldChanges.add(
                StaffFieldChange(
                    label = "Catatan",
                    beforeText = original.note.ifBlank { "(kosong)" },
                    afterText = draft.note.ifBlank { "(kosong)" }
                )
            )
        }

        // Box-by-box diff for Nota 30 and Nota 300 (skip for single-weight Eceran since Bruto already shows it)
        val cellChanges = if (kind != StaffDraftKind.ECERAN) {
            computeWeightCellChanges(
                beforeWeights = original.weights,
                beforeIndices = original.weightCellIndices,
                afterWeights = draft.weights,
                afterIndices = draft.weightCellIndices
            )
        } else {
            emptyList()
        }

        return StaffEditDiffReport(
            wasEdited = true,
            editedAtMillis = draft.editedAtMillis,
            editedByDeviceName = draft.editedByDeviceName,
            fieldChanges = fieldChanges,
            cellChanges = cellChanges
        )
    }

    private fun computeWeightCellChanges(
        beforeWeights: List<Double>,
        beforeIndices: List<Long>,
        afterWeights: List<Double>,
        afterIndices: List<Long>
    ): List<StaffWeightCellChange> {
        val beforeMap = linkedMapOf<Long, Double>()
        beforeWeights.forEachIndexed { idx, w ->
            val boxNo = beforeIndices.getOrElse(idx) { (idx + 1).toLong() }
            beforeMap[boxNo] = w
        }
        val afterMap = linkedMapOf<Long, Double>()
        afterWeights.forEachIndexed { idx, w ->
            val boxNo = afterIndices.getOrElse(idx) { (idx + 1).toLong() }
            afterMap[boxNo] = w
        }
        val allBoxes = (beforeMap.keys + afterMap.keys).sorted()
        val changes = mutableListOf<StaffWeightCellChange>()
        for (box in allBoxes) {
            val b = beforeMap[box]
            val a = afterMap[box]
            val changed = when {
                b == null && a != null -> true
                b != null && a == null -> true
                b != null && a != null -> abs(b - a) > WEIGHT_EPSILON
                else -> false
            }
            if (changed) {
                changes.add(
                    StaffWeightCellChange(
                        boxNumber = box,
                        beforeWeightKg = b,
                        afterWeightKg = a
                    )
                )
            }
        }
        return changes
    }

    private fun formatSignedKg(delta: Double): String {
        val sign = if (delta >= 0.0) "+" else "-"
        return "$sign${Formatters.formatKg(abs(delta))}"
    }

    private fun formatSignedRupiah(delta: Double): String {
        val sign = if (delta >= 0.0) "+" else "-"
        return "$sign${Formatters.formatRupiah(abs(delta))}"
    }

    private fun formatDeduction(type: DeductionType, value: Double, kg: Double): String {
        if (value <= WEIGHT_EPSILON && kg <= WEIGHT_EPSILON) return "0 kg"
        return when (type) {
            DeductionType.PERCENT -> "${Formatters.formatWeightPlain(value)}% (${Formatters.formatKg(kg)})"
            DeductionType.KG -> Formatters.formatKg(kg)
        }
    }
}
