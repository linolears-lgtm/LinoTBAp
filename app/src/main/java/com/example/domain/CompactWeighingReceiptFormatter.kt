package com.example.domain

import com.example.data.model.BusinessProfile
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
    val commodityName: String,
    val dateMillis: Long,
    val netWeightKg: Double,
    val totalPrice: Double
)

data class MergedWeighingReceiptData(
    val title: String,
    val sellerName: String,
    val transactions: List<WeighingTransaction>,
    val lines: List<CompactWeighingReceiptLine>,
    val totalNetWeightKg: Double,
    val grandTotal: Double,
    val totalCashPaid: Double,
    val totalBankPaid: Double,
    val totalSettled: Double,
    val totalUnpaid: Double
)

/**
 * Formats one or more Eceran / Nota 30 weighing transactions into the ultra-compact receipt layout:
 *   1. Cengkeh [12/12/26]
 *   10.0-0.2-0.3=9.5 x 100.000 = 950.000
 *   2. Tangkai Cengkeh [12/12/26]
 *   1.0-0.1-0.1=0.8 x 50.000 = 40.000
 */
object CompactWeighingReceiptFormatter {

    private val idLocale = Locale("id", "ID")
    private val dotSymbols = DecimalFormatSymbols(Locale.US)
    private val weightFmt = DecimalFormat("0.0#", dotSymbols)
    private val rupiahGroupingFmt = DecimalFormat("#,###", DecimalFormatSymbols(idLocale))

    private fun formatShortDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yy", idLocale)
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
        val dateStr = formatShortDate(tx.transactionDateMillis)
        val countHint = if (tx.weights.size > 1) " (${tx.weights.size}x)" else ""
        val titleLine = "$index. ${tx.commodityName.ifBlank { "Hasil Bumi" }} [$dateStr]$countHint"

        val grossStr = formatCompactKg(tx.grossWeightKg)
        val sackKg = tx.autoSackDeductionKg.coerceAtLeast(0.0)
        val rafaksiKg = tx.deductionKg.coerceAtLeast(0.0)
        val netStr = formatCompactKg(tx.netWeightKg)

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
        val priceStr = formatCompactNumber(tx.pricePerKg)
        val totalStr = formatCompactNumber(tx.totalPrice)
        val formulaLine = "$weightExpr x $priceStr = $totalStr"

        return CompactWeighingReceiptLine(
            index = index,
            titleLine = titleLine,
            formulaLine = formulaLine,
            commodityName = tx.commodityName,
            dateMillis = tx.transactionDateMillis,
            netWeightKg = tx.netWeightKg,
            totalPrice = tx.totalPrice
        )
    }

    fun buildMergedData(
        transactions: List<WeighingTransaction>,
        title: String = "NOTA GABUNGAN TIMBANG"
    ): MergedWeighingReceiptData {
        val ordered = transactions.sortedBy { it.transactionDateMillis }
        val seller = ordered.firstOrNull()?.sellerName?.trim().orEmpty().ifBlank { "Umum" }
        val lines = ordered.mapIndexed { idx, tx -> buildLine(idx + 1, tx) }
        return MergedWeighingReceiptData(
            title = title,
            sellerName = seller,
            transactions = ordered,
            lines = lines,
            totalNetWeightKg = ordered.sumOf { it.netWeightKg },
            grandTotal = ordered.sumOf { it.totalPrice },
            totalCashPaid = ordered.sumOf { it.cashPaid },
            totalBankPaid = ordered.sumOf { it.bankPaid },
            totalSettled = ordered.sumOf { it.settledAmount },
            totalUnpaid = ordered.sumOf { it.unpaidAmount }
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
        sb.appendLine("*${merged.title}* (${merged.lines.size} item)")
        sb.appendLine("Nasabah : ${merged.sellerName}")
        sb.appendLine("Cetak   : ${Formatters.formatDateTime(System.currentTimeMillis())}")
        sb.appendLine("------------------------------")
        merged.lines.forEach { line ->
            sb.appendLine(line.titleLine)
            sb.appendLine(line.formulaLine)
        }
        sb.appendLine("==============================")
        sb.appendLine("Total Netto : ${Formatters.formatKg(merged.totalNetWeightKg)}")
        sb.appendLine("*TOTAL : ${Formatters.formatRupiah(merged.grandTotal)}*")
        if (merged.totalSettled > 0.5 || merged.totalCashPaid > 0.5 || merged.totalBankPaid > 0.5 || merged.totalUnpaid > 0.5) {
            sb.appendLine("------------------------------")
            if (merged.totalSettled > 0.5) {
                sb.appendLine("Potong Saldo : ${Formatters.formatRupiah(merged.totalSettled)}")
            }
            if (merged.totalCashPaid > 0.5) {
                sb.appendLine("Bayar Tunai  : ${Formatters.formatRupiah(merged.totalCashPaid)}")
            }
            if (merged.totalBankPaid > 0.5) {
                sb.appendLine("Bayar Bank   : ${Formatters.formatRupiah(merged.totalBankPaid)}")
            }
            if (merged.totalUnpaid > 0.5) {
                sb.appendLine("Belum Bayar  : *${Formatters.formatRupiah(merged.totalUnpaid)}*")
            }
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
