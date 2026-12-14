package com.example.domain

import com.example.data.model.BusinessProfile
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeductionType
import com.example.data.model.WeighingTransaction
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class CompactWeighingReceiptLine(
    val index: Int,
    val titleLine: String,
    val formulaLine: String,
    val detailLines: List<String> = emptyList(),
    val netPriceLine: String = "",
    val subtotalText: String = "",
    val commodityName: String,
    val dateMillis: Long,
    val grossWeightKg: Double = 0.0,
    val sackCount: Long = 0L,
    val autoSackDeductionKg: Double = 0.0,
    val otherDeductionKg: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val netWeightKg: Double,
    val totalPrice: Double
)

data class MergedWeighingReceiptData(
    val title: String,
    val sellerName: String,
    val receiptDateMillis: Long = System.currentTimeMillis(),
    val transactions: List<WeighingTransaction>,
    val lines: List<CompactWeighingReceiptLine>,
    val totalNetWeightKg: Double,
    val grandTotal: Double,
    val totalCashPaid: Double,
    val totalBankPaid: Double,
    val totalSettled: Double,
    val totalUnpaid: Double,
    val paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList()
) {
    fun resolvePaymentStatusLabel(): String = when {
        totalUnpaid > 0.5 && (totalCashPaid + totalBankPaid + totalSettled) > 0.5 -> "BAYAR SEBAGIAN"
        totalUnpaid > 0.5 -> "BELUM BAYAR (UTANG)"
        else -> "LUNAS"
    }
}

/**
 * Formats one or more Eceran / Nota 30 weighing transactions into the redesigned Nota Gabungan layout:
 * - Header: Business Header + Tanggal + Penjual only (matching standard Nota Timbang)
 * - Middle: Numbered multi-line breakdown per commodity item:
 *     1. Cengkeh [13/12/26 14:30]
 *        Bruto 10.0 - 0.2 kg (1 krg)
 *        Pot. Lain: -0.3 kg
 *        9.5 kg x 100.000              Rp 950.000
 * - Footer: Starting from Total Harga + Pembayaran & History Bayar + Saldo Nasabah
 */
object CompactWeighingReceiptFormatter {

    private val idLocale = Locale("id", "ID")
    private val dotSymbols = DecimalFormatSymbols(Locale.US)
    private val weightFmt = DecimalFormat("0.0#", dotSymbols)
    private val rupiahGroupingFmt = DecimalFormat("#,###", DecimalFormatSymbols(idLocale))

    private fun formatShortDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yy HH:mm", idLocale)
        return sdf.format(Date(millis))
    }

    fun formatCompactKg(value: Double): String {
        val clean = if (abs(value) < 0.0005) 0.0 else value
        return weightFmt.format(clean)
    }

    fun formatCompactNumber(value: Double): String {
        val rounded = value.roundToLong()
        return rupiahGroupingFmt.format(rounded)
    }

    fun buildLine(index: Int, tx: WeighingTransaction): CompactWeighingReceiptLine {
        val timestampStr = formatShortDateTime(tx.transactionDateMillis)
        val countHint = if (tx.weights.size > 1) " (${tx.weights.size}x)" else ""
        val titleLine = "$index. ${tx.commodityName.ifBlank { "Hasil Bumi" }} [$timestampStr]$countHint"

        val grossStr = formatCompactKg(tx.grossWeightKg)
        val sackKg = tx.autoSackDeductionKg.coerceAtLeast(0.0)
        val rafaksiKg = tx.deductionKg.coerceAtLeast(0.0)
        val netStr = formatCompactKg(tx.netWeightKg)

        val detailLines = buildList {
            if (sackKg > 0.0005) {
                val sackStr = formatCompactKg(sackKg)
                val sackSuffix = if (tx.sackCount > 0) " (${tx.sackCount} krg)" else ""
                add("Bruto $grossStr - $sackStr kg$sackSuffix")
                add("Pot. Karung: -$sackStr kg")
            } else if (rafaksiKg > 0.0005 || tx.sackCount > 0) {
                val sackSuffix = if (tx.sackCount > 0) " (${tx.sackCount} krg)" else ""
                add("Bruto $grossStr kg$sackSuffix")
            }
            if (rafaksiKg > 0.0005) {
                val otherLabel = if (tx.resolvedDeductionType() == DeductionType.PERCENT && tx.deductionValue > 0.0) {
                    "Pot. Lain (${Formatters.formatWeightPlain(tx.deductionValue)}%)"
                } else {
                    "Pot. Lain"
                }
                add("$otherLabel: -${formatCompactKg(rafaksiKg)} kg")
            }
        }

        val priceStr = formatCompactNumber(tx.pricePerKg)
        val netPriceLine = "$netStr kg x $priceStr"
        val subtotalText = Formatters.formatRupiah(tx.totalPrice)

        val weightExpr = buildString {
            append(grossStr)
            if (sackKg > 0.0005) {
                append("-")
                append(formatCompactKg(sackKg))
            }
            if (rafaksiKg > 0.0005) {
                append("-")
                append(formatCompactKg(rafaksiKg))
            }
            if (sackKg > 0.0005 || rafaksiKg > 0.0005) {
                append("=")
                append(netStr)
            } else {
                append("kg")
            }
        }
        val totalStr = formatCompactNumber(tx.totalPrice)
        val formulaLine = "$weightExpr x $priceStr = $totalStr"

        return CompactWeighingReceiptLine(
            index = index,
            titleLine = titleLine,
            formulaLine = formulaLine,
            detailLines = detailLines,
            netPriceLine = netPriceLine,
            subtotalText = subtotalText,
            commodityName = tx.commodityName,
            dateMillis = tx.transactionDateMillis,
            grossWeightKg = tx.grossWeightKg,
            sackCount = tx.sackCount,
            autoSackDeductionKg = sackKg,
            otherDeductionKg = rafaksiKg,
            pricePerKg = tx.pricePerKg,
            netWeightKg = tx.netWeightKg,
            totalPrice = tx.totalPrice
        )
    }

    fun buildMergedData(
        transactions: List<WeighingTransaction>,
        debtEntries: List<DebtLedgerEntry> = emptyList(),
        title: String = "NOTA GABUNGAN TIMBANG"
    ): MergedWeighingReceiptData {
        val ordered = transactions.sortedBy { it.transactionDateMillis }
        val seller = ordered.firstOrNull()?.sellerName?.trim().orEmpty().ifBlank { "Umum" }
        val receiptDate = ordered.lastOrNull()?.transactionDateMillis ?: System.currentTimeMillis()
        val lines = ordered.mapIndexed { idx, tx -> buildLine(idx + 1, tx) }
        val paymentHistory = ReceiptDataBuilder.buildMergedPurchasePaymentHistory(ordered, debtEntries)
        return MergedWeighingReceiptData(
            title = title,
            sellerName = seller,
            receiptDateMillis = receiptDate,
            transactions = ordered,
            lines = lines,
            totalNetWeightKg = ordered.sumOf { it.netWeightKg },
            grandTotal = ordered.sumOf { it.totalPrice },
            totalCashPaid = ordered.sumOf { it.cashPaid },
            totalBankPaid = ordered.sumOf { it.bankPaid },
            totalSettled = ordered.sumOf { it.settledAmount },
            totalUnpaid = ordered.sumOf { it.unpaidAmount },
            paymentHistory = paymentHistory
        )
    }

    fun buildWhatsAppText(
        merged: MergedWeighingReceiptData,
        profile: BusinessProfile,
        partyNetBalance: Double? = null
    ): String {
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        val sb = StringBuilder()
        sb.appendLine("*${businessTitle.uppercase()}*")
        if (profile.businessAddress.isNotBlank()) sb.appendLine(profile.businessAddress)
        if (profile.businessPhone.isNotBlank()) sb.appendLine("Telp/WA: ${profile.businessPhone}")
        sb.appendLine("------------------------------")
        sb.appendLine("*${merged.title.uppercase()}*")
        sb.appendLine("Tanggal : ${Formatters.formatDateTime(merged.receiptDateMillis)}")
        sb.appendLine("Penjual : ${merged.sellerName}")
        sb.appendLine("------------------------------")
        merged.lines.forEach { line ->
            sb.appendLine("*${line.titleLine}*")
            line.detailLines.forEach { d -> sb.appendLine("  $d") }
            sb.appendLine("  ${line.netPriceLine} = *${line.subtotalText}*")
        }
        sb.appendLine("==============================")
        sb.appendLine("*TOTAL HARGA : ${Formatters.formatRupiah(merged.grandTotal)}*")
        sb.appendLine("------------------------------")
        sb.appendLine("*PEMBAYARAN*")
        sb.appendLine("Status : ${merged.resolvePaymentStatusLabel()}")
        if (merged.paymentHistory.isNotEmpty()) {
            sb.appendLine("Riwayat Pembayaran:")
            merged.paymentHistory.forEach { item ->
                sb.appendLine("- ${Formatters.formatDateTime(item.dateMillis)} ${item.label}: ${Formatters.formatRupiah(item.amount)}")
                if (item.detail.isNotBlank()) {
                    sb.appendLine("  Transfer: ${item.detail}")
                }
            }
        } else {
            if (merged.totalSettled > 0.5) {
                sb.appendLine("Potong Saldo : ${Formatters.formatRupiah(merged.totalSettled)}")
            }
            if (merged.totalCashPaid > 0.5) {
                sb.appendLine("Bayar Tunai  : ${Formatters.formatRupiah(merged.totalCashPaid)}")
            }
            if (merged.totalBankPaid > 0.5) {
                sb.appendLine("Bayar Bank   : ${Formatters.formatRupiah(merged.totalBankPaid)}")
            }
        }
        if (merged.totalUnpaid > 0.5) {
            sb.appendLine("Sisa Belum Bayar : *${Formatters.formatRupiah(merged.totalUnpaid)}*")
        }
        val balanceFooter = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
        if (balanceFooter != null) {
            sb.appendLine("------------------------------")
            sb.appendLine("*${balanceFooter.label} : ${Formatters.formatRupiah(balanceFooter.amount)}*")
        }
        sb.appendLine("==============================")
        sb.append("Terima kasih atas kerja samanya.")
        return sb.toString()
    }
}
