package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.data.ReceiptActiveThemeHolder
import com.example.data.model.BusinessProfile
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeductionType
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.StoreStockAdjustmentType
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.CompactWeighingReceiptFormatter
import com.example.domain.Formatters
import com.example.domain.LinkedNoteAllocationDetail
import com.example.domain.MergedWeighingReceiptData
import com.example.domain.ReceiptDataBuilder
import com.example.domain.ReceiptPaymentHistoryItem
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

object ReceiptExporter {

    fun buildTextSummary(
        transaction: WeighingTransaction,
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null
    ): String {
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        val rounding = CommodityRules.resolveRoundingBreakdown(
            rawSubtotal = transaction.netWeightKg * transaction.pricePerKg,
            finalTotal = transaction.totalPrice
        )
        val sb = StringBuilder()
        sb.appendLine("*${businessTitle.uppercase()}*")
        if (profile.businessAddress.isNotBlank()) sb.appendLine(profile.businessAddress)
        if (profile.businessPhone.isNotBlank()) sb.appendLine("Telp/WA: ${profile.businessPhone}")
        sb.appendLine("------------------------------")
        sb.appendLine("*NOTA TIMBANG*")
        sb.appendLine("Tanggal : ${Formatters.formatDateTime(transaction.transactionDateMillis)}")
        sb.appendLine("Penjual : ${transaction.sellerName}")
        sb.appendLine("Barang  : ${transaction.commodityName}")
        sb.appendLine("------------------------------")
        sb.appendLine("*Rincian Timbangan (${transaction.weights.size} kotak):*")

        val entries = transaction.weights.indices.map { i ->
            val cellNo = transaction.weightCellIndices.getOrElse(i) { (i + 1).toLong() }
            "#${cellNo}: ${Formatters.formatWeightPlain(transaction.weights[i])} kg"
        }
        entries.chunked(3).forEach { row ->
            sb.appendLine(row.joinToString("  |  "))
        }

        sb.appendLine("------------------------------")
        sb.appendLine("Berat Bruto  : *${Formatters.formatKg(transaction.grossWeightKg)}*")
        sb.appendLine("Jumlah Karung: *${transaction.sackCount} karung*")
        if (transaction.autoSackDeductionKg > 0.0) {
            val perSack = Formatters.formatWeightPlain(transaction.sackTarePerSackKg)
            sb.appendLine("Pot. Karung  : -${Formatters.formatKg(transaction.autoSackDeductionKg)} ($perSack kg/krg)")
        }
        val dedDesc = if (transaction.resolvedDeductionType() == DeductionType.PERCENT) {
            "${Formatters.formatWeightPlain(transaction.deductionValue)}% (${Formatters.formatKg(transaction.deductionKg)})"
        } else {
            Formatters.formatKg(transaction.deductionKg)
        }
        sb.appendLine("Potongan     : $dedDesc")
        sb.appendLine("Berat Netto  : *${Formatters.formatKg(transaction.netWeightKg)}*")
        sb.appendLine("Harga / Kg   : ${Formatters.formatRupiah(transaction.pricePerKg)}")
        if (rounding.hasRounding) {
            sb.appendLine("Subtotal     : ${Formatters.formatRupiah(rounding.rawSubtotal)}")
            sb.appendLine("Pembulatan   : ${Formatters.formatSignedRupiah(rounding.roundingAdjustment)}")
        }
        sb.appendLine("==============================")
        val totalLabel = if (rounding.hasRounding) "TOTAL AKHIR" else "TOTAL HARGA"
        sb.appendLine("*$totalLabel : ${Formatters.formatRupiah(transaction.totalPrice)}*")
        if (paymentHistory.isNotEmpty()) {
            sb.appendLine("------------------------------")
            sb.appendLine("*Riwayat Pembayaran:*")
            paymentHistory.forEach { item ->
                sb.appendLine("• ${Formatters.formatDateTime(item.dateMillis)}")
                sb.appendLine("  ${item.label} : ${Formatters.formatRupiah(item.amount)}")
                if (item.detail.isNotBlank()) {
                    sb.appendLine("  Transfer : ${item.detail}")
                }
            }
            if (transaction.unpaidAmount > 0.5) {
                sb.appendLine("Sisa Belum Bayar : *${Formatters.formatRupiah(transaction.unpaidAmount)}*")
            }
        } else if (transaction.settledAmount > 0.5 || transaction.cashPaid > 0.0 || transaction.bankPaid > 0.0 || transaction.unpaidAmount > 0.0) {
            sb.appendLine("------------------------------")
            val nonOffsetSettled = (transaction.settledAmount - transaction.totalOffsetAmount).coerceAtLeast(0.0)
            if (nonOffsetSettled > 0.5) {
                sb.appendLine("Potong Saldo : ${Formatters.formatRupiah(nonOffsetSettled)}")
            }
            transaction.noteOffsets.forEach { off ->
                if (off.amount > 0.5) {
                    sb.appendLine("Potong Nota (${off.counterpartLabel.ifBlank { "Nota Lain" }}) : ${Formatters.formatRupiah(off.amount)}")
                }
            }
            if (transaction.cashPaid > 0.0) {
                val cashLabel = if (transaction.cashAccountName.isNotBlank()) {
                    "Bayar Tunai (${transaction.cashAccountName})"
                } else {
                    "Bayar Tunai"
                }
                sb.appendLine("$cashLabel : ${Formatters.formatRupiah(transaction.cashPaid)}")
            }
            if (transaction.bankPaid > 0.0) {
                val bankLabel = if (transaction.bankAccountName.isNotBlank()) {
                    "Bayar Bank (${transaction.bankAccountName})"
                } else {
                    "Bayar Bank"
                }
                sb.appendLine("$bankLabel : ${Formatters.formatRupiah(transaction.bankPaid)}")
                if (transaction.bankTransferDetail.isNotBlank()) {
                    sb.appendLine("Transfer Bank: ${transaction.bankTransferDetail}")
                }
            }
            if (transaction.unpaidAmount > 0.0) {
                sb.appendLine("Sisa Belum Bayar : *${Formatters.formatRupiah(transaction.unpaidAmount)}*")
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

    fun shareTextToWhatsApp(
        context: Context,
        transaction: WeighingTransaction,
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null
    ) {
        val text = buildTextSummary(transaction, profile, paymentHistory, partyNetBalance)
        val waPackage = resolveWhatsAppPackage(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (waPackage != null) {
                setPackage(waPackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            if (waPackage != null) {
                context.startActivity(sendIntent)
            } else {
                context.startActivity(Intent.createChooser(sendIntent, "Kirim Ringkasan Nota"))
            }
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(fallback, "Kirim Ringkasan Nota"))
        }
    }

    fun shareReceiptPngToWhatsApp(
        context: Context,
        transaction: WeighingTransaction,
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null
    ): Result<Unit> {
        return try {
            val activePreset = ReceiptActiveThemeHolder.current(context)
            val payload = ReceiptDocumentPayload.fromWeighingTransaction(
                transaction = transaction,
                profile = profile,
                paymentHistory = paymentHistory,
                partyNetBalance = partyNetBalance
            )
            val bitmap = ReceiptCanvasRenderer.render(payload, activePreset).bitmap
            val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(receiptsDir, "nota_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val caption = "Nota Timbang - ${transaction.sellerName} (${transaction.commodityName}) | Total: ${Formatters.formatRupiah(transaction.totalPrice)}"
            val waPackage = resolveWhatsAppPackage(context)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (waPackage != null) {
                    setPackage(waPackage)
                }
            }

            try {
                if (waPackage != null) {
                    context.startActivity(shareIntent)
                } else {
                    val chooser = Intent.createChooser(shareIntent, "Bagikan Gambar Nota")
                    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(chooser)
                }
            } catch (_: Exception) {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(fallback, "Bagikan Gambar Nota"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareStoreSalePngToWhatsApp(
        context: Context,
        sale: StoreSale,
        profile: BusinessProfile,
        customExtraNote: String = ""
    ): Result<Unit> {
        val activePreset = ReceiptActiveThemeHolder.currentStore(context)
        val payload = ReceiptDocumentPayload.fromStoreSale(
            sale = sale,
            profile = profile,
            customExtraNote = customExtraNote
        )
        val caption = "Nota Penjualan ${sale.orderNumber} - ${sale.customerName} | Total: ${Formatters.formatRupiah(sale.totalAmount)}"
        return renderAndSharePayloadPng(
            context = context,
            payload = payload,
            preset = activePreset,
            filePrefix = "invoice_toko",
            caption = caption,
            chooserTitle = "Bagikan Gambar Nota Penjualan"
        )
    }

    fun shareStorePurchasePngToWhatsApp(
        context: Context,
        purchase: StorePurchase,
        profile: BusinessProfile
    ): Result<Unit> {
        val activePreset = ReceiptActiveThemeHolder.currentStore(context)
        val payload = ReceiptDocumentPayload.fromStorePurchase(
            purchase = purchase,
            profile = profile
        )
        val caption = "Nota Pembelian Stok ${purchase.voucherNumber.ifBlank { "BLI" }} - ${purchase.supplierName} | Total: ${Formatters.formatRupiah(purchase.totalAmount)}"
        return renderAndSharePayloadPng(
            context = context,
            payload = payload,
            preset = activePreset,
            filePrefix = "beli_stok",
            caption = caption,
            chooserTitle = "Bagikan Gambar Nota Pembelian"
        )
    }

    fun shareStoreAdjustmentPngToWhatsApp(
        context: Context,
        adjustment: StoreStockAdjustment,
        profile: BusinessProfile,
        hideFifoCost: Boolean = false
    ): Result<Unit> {
        val activePreset = ReceiptActiveThemeHolder.currentStore(context)
        val payload = ReceiptDocumentPayload.fromStoreStockAdjustment(
            adjustment = adjustment,
            profile = profile,
            hideFifoCost = hideFifoCost
        )
        val kind = if (adjustment.resolvedType() == StoreStockAdjustmentType.MANUFACTURE) {
            "Voucher Manufaktur / Rubah Satuan"
        } else {
            "Voucher Lapor Hilang / Rusak"
        }
        val caption = "$kind ${adjustment.voucherNumber.ifBlank { "ADJ" }} - ${adjustment.sourceProductName}"
        return renderAndSharePayloadPng(
            context = context,
            payload = payload,
            preset = activePreset,
            filePrefix = "voucher_stok",
            caption = caption,
            chooserTitle = "Bagikan Gambar Voucher Stok"
        )
    }

    private fun renderAndSharePayloadPng(
        context: Context,
        payload: ReceiptDocumentPayload,
        preset: com.example.data.model.ReceiptDesignPreset,
        filePrefix: String,
        caption: String,
        chooserTitle: String
    ): Result<Unit> {
        return try {
            val bitmap = ReceiptCanvasRenderer.render(payload, preset).bitmap
            val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(receiptsDir, "${filePrefix}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val waPackage = resolveWhatsAppPackage(context)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (waPackage != null) setPackage(waPackage)
            }
            try {
                if (waPackage != null) {
                    context.startActivity(shareIntent)
                } else {
                    val chooser = Intent.createChooser(shareIntent, chooserTitle)
                    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(chooser)
                }
            } catch (_: Exception) {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(fallback, chooserTitle))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareMergedCompactTextToWhatsApp(
        context: Context,
        merged: MergedWeighingReceiptData,
        profile: BusinessProfile,
        partyNetBalance: Double? = null
    ) {
        val text = CompactWeighingReceiptFormatter.buildWhatsAppText(merged, profile, partyNetBalance)
        val waPackage = resolveWhatsAppPackage(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (waPackage != null) setPackage(waPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (waPackage != null) {
                context.startActivity(sendIntent)
            } else {
                context.startActivity(Intent.createChooser(sendIntent, "Kirim Nota Gabungan"))
            }
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(fallback, "Kirim Nota Gabungan"))
        }
    }

    fun shareMergedCompactPngToWhatsApp(
        context: Context,
        merged: MergedWeighingReceiptData,
        profile: BusinessProfile,
        partyNetBalance: Double? = null
    ): Result<Unit> {
        return try {
            val activePreset = ReceiptActiveThemeHolder.current(context)
            val payload = ReceiptDocumentPayload.fromMergedReceipt(
                merged = merged,
                profile = profile,
                partyNetBalance = partyNetBalance
            )
            val bitmap = ReceiptCanvasRenderer.render(payload, activePreset).bitmap
            val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(receiptsDir, "nota_gabungan_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val caption = "${merged.title} - ${merged.sellerName} (${merged.lines.size} item) | Total: ${Formatters.formatRupiah(merged.grandTotal)}"
            val waPackage = resolveWhatsAppPackage(context)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (waPackage != null) setPackage(waPackage)
            }
            try {
                if (waPackage != null) {
                    context.startActivity(shareIntent)
                } else {
                    val chooser = Intent.createChooser(shareIntent, "Bagikan Gambar Nota Gabungan")
                    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(chooser)
                }
            } catch (_: Exception) {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(fallback, "Bagikan Gambar Nota Gabungan"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildFinancialReceiptText(
        entry: DebtLedgerEntry,
        profile: BusinessProfile,
        linkedNotes: List<LinkedNoteAllocationDetail> = emptyList(),
        partyNetBalance: Double? = null
    ): String {
        val isBayar = entry.resolvedEntryType().isBayar
        val hasLinked = linkedNotes.isNotEmpty()
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        val docTitle = when {
            hasLinked && isBayar -> "BUKTI PEMBAYARAN NOTA"
            hasLinked && !isBayar -> "BUKTI PENERIMAAN NOTA"
            isBayar -> "TANDA KIRIM / BAYAR"
            else -> "TANDA TERIMA"
        }
        val sb = StringBuilder()
        sb.appendLine("*${businessTitle.uppercase()}*")
        if (profile.businessAddress.isNotBlank()) sb.appendLine(profile.businessAddress)
        if (profile.businessPhone.isNotBlank()) sb.appendLine("Telp/WA: ${profile.businessPhone}")
        sb.appendLine("------------------------------")
        sb.appendLine("*$docTitle*")
        sb.appendLine("Waktu   : ${Formatters.formatDateTime(entry.entryDateMillis)}")
        sb.appendLine("${if (isBayar) "Kepada" else "Dari"}  : ${entry.contactName}")
        val methodLabel = entry.accountName.ifBlank { entry.resolvedPaymentMethod().label }
        sb.appendLine("Metode  : $methodLabel")
        if (entry.bankTransferDetail.isNotBlank()) {
            sb.appendLine("Transfer: ${entry.bankTransferDetail}")
        }
        sb.appendLine("Nominal : *${Formatters.formatRupiah(entry.amount)}*")
        if (entry.note.isNotBlank()) {
            sb.appendLine("Catatan : ${entry.note}")
        }
        if (hasLinked) {
            val datesJoined = linkedNotes.joinToString(", ") { Formatters.formatDateShort(it.summary.dateMillis) }
            sb.appendLine("------------------------------")
            sb.appendLine(
                if (isBayar) "_Pembayaran untuk nota tgl $datesJoined:_"
                else "_Penerimaan untuk nota tgl $datesJoined:_"
            )
            linkedNotes.forEach { detail ->
                val note = detail.summary
                val kind = if (note.isPurchase) "Nota Timbang" else "Nota Penjualan"
                sb.appendLine("• *$kind* (${Formatters.formatDateTime(note.dateMillis)})")
                sb.appendLine("  Barang : ${note.commodityName} • Netto ${Formatters.formatKg(note.netWeightKg)}")
                sb.appendLine("  Harga  : ${Formatters.formatRupiah(note.pricePerKg)}/kg • Total ${Formatters.formatRupiah(note.totalAmount)}")
                sb.appendLine("  Bayar  : *${Formatters.formatRupiah(detail.allocatedAmount)}* (${note.statusLabel})")
            }
        }
        val balanceFooter = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
        if (balanceFooter != null) {
            sb.appendLine("------------------------------")
            sb.appendLine("*${balanceFooter.label} : ${Formatters.formatRupiah(balanceFooter.amount)}*")
        }
        sb.appendLine("==============================")
        sb.append("Simpan sebagai bukti transaksi yang sah.")
        return sb.toString()
    }

    fun shareFinancialReceiptTextToWhatsApp(
        context: Context,
        entry: DebtLedgerEntry,
        profile: BusinessProfile,
        linkedNotes: List<LinkedNoteAllocationDetail> = emptyList(),
        partyNetBalance: Double? = null
    ) {
        val text = buildFinancialReceiptText(entry, profile, linkedNotes, partyNetBalance)
        val waPackage = resolveWhatsAppPackage(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (waPackage != null) setPackage(waPackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (waPackage != null) {
                context.startActivity(sendIntent)
            } else {
                context.startActivity(Intent.createChooser(sendIntent, "Kirim Bukti Mutasi"))
            }
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(fallback, "Kirim Bukti Mutasi"))
        }
    }

    fun shareFinancialReceiptPngToWhatsApp(
        context: Context,
        entry: DebtLedgerEntry,
        profile: BusinessProfile,
        linkedNotes: List<LinkedNoteAllocationDetail> = emptyList(),
        partyNetBalance: Double? = null
    ): Result<Unit> {
        return try {
            val activePreset = ReceiptActiveThemeHolder.current(context)
            val payload = ReceiptDocumentPayload.fromFinancialMutation(
                entry = entry,
                profile = profile,
                linkedNotes = linkedNotes,
                partyNetBalance = partyNetBalance
            )
            val bitmap = ReceiptCanvasRenderer.render(payload, activePreset).bitmap
            val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(receiptsDir, "bukti_mutasi_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val isBayar = entry.resolvedEntryType().isBayar
            val caption = "${if (isBayar) "Tanda Kirim" else "Tanda Terima"} - ${entry.contactName} | ${Formatters.formatRupiah(entry.amount)}"
            val waPackage = resolveWhatsAppPackage(context)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (waPackage != null) setPackage(waPackage)
            }
            try {
                if (waPackage != null) {
                    context.startActivity(shareIntent)
                } else {
                    val chooser = Intent.createChooser(shareIntent, "Bagikan Bukti Mutasi")
                    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(chooser)
                }
            } catch (_: Exception) {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(fallback, "Bagikan Bukti Mutasi"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildDraftTextSummary(
        draft: WeighingDraft,
        profile: BusinessProfile
    ): String {
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        val sb = StringBuilder()
        sb.appendLine("*${businessTitle.uppercase()}*")
        if (profile.businessAddress.isNotBlank()) sb.appendLine(profile.businessAddress)
        if (profile.businessPhone.isNotBlank()) sb.appendLine("Telp/WA: ${profile.businessPhone}")
        sb.appendLine("------------------------------")
        sb.appendLine("*SLIP TIMBANG SEMENTARA (NOTA 300)*")
        sb.appendLine("Tanggal : ${Formatters.formatDateTime(draft.weighingDateMillis)}")
        sb.appendLine("Nama    : ${draft.partyName}")
        sb.appendLine("Barang  : ${draft.commodityName}")
        if (draft.note.isNotBlank()) {
            sb.appendLine("Catatan : ${draft.note}")
        }
        sb.appendLine("------------------------------")
        sb.appendLine("*Rincian Timbangan (${draft.weights.size} kotak):*")

        val entries = draft.weights.indices.map { i ->
            val cellNo = draft.weightCellIndices.getOrElse(i) { (i + 1).toLong() }
            "#${cellNo}: ${Formatters.formatWeightPlain(draft.weights[i])} kg"
        }
        entries.chunked(3).forEach { row ->
            sb.appendLine(row.joinToString("  |  "))
        }

        sb.appendLine("------------------------------")
        sb.appendLine("Berat Bruto  : *${Formatters.formatKg(draft.grossWeightKg)}*")
        sb.appendLine("Jumlah Karung: *${draft.sackCount} karung*")
        if (draft.autoSackDeductionKg > 0.0) {
            val perSack = Formatters.formatWeightPlain(draft.sackTarePerSackKg)
            sb.appendLine("Pot. Karung  : -${Formatters.formatKg(draft.autoSackDeductionKg)} ($perSack kg/krg)")
        }
        sb.appendLine("==============================")
        val netLabel = if (draft.autoSackDeductionKg > 0.0) "NETTO PASCA KARUNG" else "TOTAL TIMBANGAN"
        sb.appendLine("*$netLabel : ${Formatters.formatKg(draft.netAfterSackKg)}*")
        sb.appendLine("==============================")
        sb.append("_* Catatan timbangan sementara. Potongan lanjutan & harga diisi Admin._")
        return sb.toString()
    }

    fun shareDraftTextToWhatsApp(
        context: Context,
        draft: WeighingDraft,
        profile: BusinessProfile
    ) {
        val text = buildDraftTextSummary(draft, profile)
        val waPackage = resolveWhatsAppPackage(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (waPackage != null) {
                setPackage(waPackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            if (waPackage != null) {
                context.startActivity(sendIntent)
            } else {
                context.startActivity(Intent.createChooser(sendIntent, "Kirim Slip Timbangan"))
            }
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(fallback, "Kirim Slip Timbangan"))
        }
    }

    fun shareDraftReceiptPngToWhatsApp(
        context: Context,
        draft: WeighingDraft,
        profile: BusinessProfile
    ): Result<Unit> {
        return try {
            val activePreset = ReceiptActiveThemeHolder.current(context)
            val payload = ReceiptDocumentPayload.fromDraft(
                draft = draft,
                profile = profile
            )
            val bitmap = ReceiptCanvasRenderer.render(payload, activePreset).bitmap
            val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(receiptsDir, "slip_timbang300_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val caption = "Slip Timbang 300 - ${draft.partyName} (${draft.commodityName}) | Netto Pasca Karung: ${Formatters.formatKg(draft.netAfterSackKg)}"
            val waPackage = resolveWhatsAppPackage(context)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (waPackage != null) {
                    setPackage(waPackage)
                }
            }

            try {
                if (waPackage != null) {
                    context.startActivity(shareIntent)
                } else {
                    val chooser = Intent.createChooser(shareIntent, "Bagikan Slip Timbangan")
                    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(chooser)
                }
            } catch (_: Exception) {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(fallback, "Bagikan Slip Timbangan"))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        return candidates.firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                true
            } catch (_: Throwable) {
                @Suppress("DEPRECATION")
                try {
                    pm.getPackageInfo(pkg, 0)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }
    }

    private fun drawAutoFitText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        basePaint: Paint,
        maxWidth: Float,
        minSize: Float = 22f
    ) {
        val measured = basePaint.measureText(text)
        if (measured <= maxWidth || maxWidth <= 10f) {
            canvas.drawText(text, x, y, basePaint)
            return
        }
        val fitted = Paint(basePaint).apply {
            textSize = (basePaint.textSize * (maxWidth / measured)).coerceAtLeast(minSize)
        }
        canvas.drawText(text, x, y, fitted)
    }

    private fun wrapTextLines(
        text: String,
        paint: Paint,
        maxWidth: Float
    ): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        if (maxWidth <= 20f || paint.measureText(clean) <= maxWidth) return listOf(clean)
        val words = clean.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = ""
        words.forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private data class ColonSummaryRow(
        val label: String,
        val value: String,
        val boldHighlight: Boolean = false
    )

    private fun drawColonAlignedSummaryRows(
        canvas: Canvas,
        rows: List<ColonSummaryRow>,
        startY: Float,
        pad: Float,
        width: Int,
        rowStep: Float = 54f
    ): Float {
        if (rows.isEmpty()) return startY
        val usableWidth = width - pad * 2
        val normalLabelRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }
        val boldLabelRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val colonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 35f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val valueRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 36f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val maxValWidth = rows.maxOf { valueRight.measureText(it.value) }
        val colonGapRight = 18f
        val colonGapLeft = 18f
        val colonX = (width - pad - maxValWidth - colonGapRight)
            .coerceIn(pad + usableWidth * 0.42f, width - pad - 150f)
        val maxLabelWidth = (colonX - colonGapLeft - pad).coerceAtLeast(120f)
        val maxValueWidth = (width - pad - (colonX + colonGapRight)).coerceAtLeast(120f)

        var y = startY
        rows.forEach { row ->
            val lp = if (row.boldHighlight) boldLabelRight else normalLabelRight
            drawAutoFitText(
                canvas = canvas,
                text = row.label,
                x = colonX - colonGapLeft,
                y = y,
                basePaint = lp,
                maxWidth = maxLabelWidth,
                minSize = 23f
            )
            canvas.drawText(":", colonX, y, colonPaint)
            drawAutoFitText(
                canvas = canvas,
                text = row.value,
                x = width - pad,
                y = y,
                basePaint = valueRight,
                maxWidth = maxValueWidth,
                minSize = 23f
            )
            y += rowStep
        }
        return y
    }

    private fun renderReceiptBitmap(
        transaction: WeighingTransaction,
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null
    ): Bitmap {
        val width = 920
        val pad = 36f
        val usableWidth = width - pad * 2
        val cols = 2
        val rows = ceil(transaction.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val rowHeight = 62f
        val headerExtraLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val rounding = CommodityRules.resolveRoundingBreakdown(
            rawSubtotal = transaction.netWeightKg * transaction.pricePerKg,
            finalTotal = transaction.totalPrice
        )
        val extraSummaryRows = (if (transaction.autoSackDeductionKg > 0.0) 1 else 0) +
            (if (rounding.hasRounding) 2 else 0) +
            (if (transaction.settledAmount > 0.5) 1 else 0) +
            (if (transaction.cashPaid > 0.0) 1 else 0) +
            (if (transaction.bankPaid > 0.0) 1 else 0) +
            (if (transaction.unpaidAmount > 0.0) 1 else 0)
        val historyDetailExtra = paymentHistory.count { it.detail.isNotBlank() } * 110
        val historyExtraHeight = if (paymentHistory.isNotEmpty()) {
            110 + paymentHistory.size * 92 + historyDetailExtra
        } else {
            if (transaction.bankTransferDetail.isNotBlank()) 130 else 0
        }
        val balanceFooter = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
        val balanceExtraHeight = if (balanceFooter != null) 140 else 0
        val estimatedHeight = (
            300 +
                headerExtraLines * 42 +
                240 +
                rows * rowHeight.toInt() +
                780 +
                extraSummaryRows * 58 +
                historyExtraHeight +
                balanceExtraHeight
            ).coerceAtLeast(1260)

        val bitmap = Bitmap.createBitmap(width, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Crisp paper-white receipt background for clear readability in WhatsApp chat & thermal printing
        canvas.drawColor(Color.parseColor("#FAFAF7"))

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
        }
        val accentStripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4B840")
        }
        val whiteBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val whiteSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 33f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val monoCellIdxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val monoCellValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val summaryValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 33f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        val cellBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F3")
        }
        val cellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C2D0C8")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        // Top dark-emerald header banner
        val headerHeight = 180f + headerExtraLines * 42f
        canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, headerBgPaint)
        canvas.drawRect(0f, headerHeight, width.toFloat(), headerHeight + 10f, accentStripPaint)

        var y = 74f
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        drawAutoFitText(canvas, businessTitle.uppercase(), width / 2f, y, whiteBoldPaint, usableWidth, 30f)
        y += 46f
        if (profile.businessAddress.isNotBlank()) {
            drawAutoFitText(canvas, profile.businessAddress, width / 2f, y, whiteSubPaint, usableWidth, 22f)
            y += 40f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(canvas, "Telp / WA: ${profile.businessPhone}", width / 2f, y, whiteSubPaint, usableWidth, 22f)
            y += 40f
        }
        canvas.drawText("STRUK NOTA TIMBANG", width / 2f, y + 8f, whiteSubPaint)

        // Metadata section
        y = headerHeight + 62f
        fun drawMetaRow(label: String, value: String) {
            canvas.drawText(label, pad, y, labelPaint)
            drawAutoFitText(
                canvas = canvas,
                text = value,
                x = pad + 195f,
                y = y,
                basePaint = valuePaint,
                maxWidth = width - pad - (pad + 195f),
                minSize = 24f
            )
            y += 46f
        }
        drawMetaRow("Tanggal", Formatters.formatDateTime(transaction.transactionDateMillis))
        drawMetaRow("Penjual", transaction.sellerName)
        drawMetaRow("Barang", "${transaction.commodityName} (${transaction.weights.size} item)")

        y += 10f
        canvas.drawLine(pad, y, width - pad, y, dashPaint)
        y += 46f

        // Weights table header
        val sectionTitlePaint = Paint(valuePaint).apply {
            color = Color.parseColor("#0F3D2E")
            textSize = 30f
        }
        canvas.drawText("RINCIAN TIMBANGAN (KG)", pad, y, sectionTitlePaint)
        y += 24f

        val colGap = 16f
        val colWidth = (width - pad * 2 - colGap * (cols - 1)) / cols

        for (r in 0 until rows) {
            val rowTop = y + r * rowHeight
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= transaction.weights.size) continue
                val left = pad + c * (colWidth + colGap)
                val rect = RectF(left, rowTop, left + colWidth, rowTop + rowHeight - 10f)
                canvas.drawRoundRect(rect, 10f, 10f, cellBgPaint)
                canvas.drawRoundRect(rect, 10f, 10f, cellBorderPaint)

                val boxNo = transaction.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                val weightText = Formatters.formatWeightPlain(transaction.weights[idx])
                canvas.drawText("#$boxNo", left + 16f, rowTop + 37f, monoCellIdxPaint)
                drawAutoFitText(
                    canvas = canvas,
                    text = "$weightText kg",
                    x = left + colWidth - 16f,
                    y = rowTop + 38f,
                    basePaint = monoCellValPaint,
                    maxWidth = colWidth - 130f,
                    minSize = 24f
                )
            }
        }

        y += rows * rowHeight + 26f
        canvas.drawLine(pad, y, width - pad, y, dashPaint)
        y += 48f

        fun drawSummaryRow(label: String, value: String, boldHighlight: Boolean = false) {
            val lp = if (boldHighlight) valuePaint else labelPaint
            val labelWidth = lp.measureText(label)
            val valWidth = summaryValuePaint.measureText(value)
            val gap = 16f
            if (labelWidth + gap + valWidth <= usableWidth) {
                canvas.drawText(label, pad, y, lp)
                canvas.drawText(value, width - pad, y, summaryValuePaint)
            } else {
                val maxLabelW = usableWidth * 0.48f
                drawAutoFitText(canvas, label, pad, y, lp, maxLabelW, 22f)
                drawAutoFitText(canvas, value, width - pad, y, summaryValuePaint, usableWidth - maxLabelW - gap, 22f)
            }
            y += 48f
        }

        val summaryRows = buildList {
            add(ColonSummaryRow("Berat Total (Bruto)", Formatters.formatKg(transaction.grossWeightKg), true))
            add(ColonSummaryRow("Jumlah Karung", "${transaction.sackCount} karung"))
            if (transaction.autoSackDeductionKg > 0.0) {
                val perSack = Formatters.formatWeightPlain(transaction.sackTarePerSackKg)
                add(
                    ColonSummaryRow(
                        "Pot. Karung ($perSack kg/krg)",
                        "- ${Formatters.formatKg(transaction.autoSackDeductionKg)}"
                    )
                )
            }
            val dedLabel = if (transaction.resolvedDeductionType() == DeductionType.PERCENT) {
                "Potongan (${Formatters.formatWeightPlain(transaction.deductionValue)}%)"
            } else {
                "Potongan (Kg)"
            }
            add(ColonSummaryRow(dedLabel, "- ${Formatters.formatKg(transaction.deductionKg)}"))
            add(ColonSummaryRow("Berat Bersih (Netto)", Formatters.formatKg(transaction.netWeightKg), true))
            add(ColonSummaryRow("Harga / Kg", Formatters.formatRupiah(transaction.pricePerKg)))
            if (rounding.hasRounding) {
                add(ColonSummaryRow("Subtotal", Formatters.formatRupiah(rounding.rawSubtotal)))
                add(ColonSummaryRow("Pembulatan", Formatters.formatSignedRupiah(rounding.roundingAdjustment), true))
            }
        }
        y = drawColonAlignedSummaryRows(
            canvas = canvas,
            rows = summaryRows,
            startY = y,
            pad = pad,
            width = width,
            rowStep = 54f
        )

        // Prominent Total Price box (high-contrast pure white & bold for thermal printing)
        y += 10f
        val totalBoxHeight = 136f
        val totalBox = RectF(pad, y, width - pad, y + totalBoxHeight)
        val totalBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
        }
        canvas.drawRoundRect(totalBox, 16f, 16f, totalBgPaint)

        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val totalValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 52f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(
            if (rounding.hasRounding) "TOTAL AKHIR" else "TOTAL HARGA",
            pad + 26f,
            y + 44f,
            totalLabelPaint
        )
        drawAutoFitText(
            canvas = canvas,
            text = Formatters.formatRupiah(transaction.totalPrice),
            x = width - pad - 26f,
            y = y + 109f,
            basePaint = totalValPaint,
            maxWidth = usableWidth - 52f,
            minSize = 30f
        )

        y += totalBoxHeight + 36f
        val transferDetailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        if (paymentHistory.isNotEmpty()) {
            canvas.drawText("RIWAYAT PEMBAYARAN", pad, y, sectionTitlePaint)
            y += 38f
            val timeSmallPaint = Paint(monoCellIdxPaint).apply {
                textSize = 25f
                color = Color.parseColor("#4B5563")
            }
            paymentHistory.forEach { item ->
                canvas.drawText(Formatters.formatDateTime(item.dateMillis), pad, y, timeSmallPaint)
                y += 34f
                drawSummaryRow(item.label, Formatters.formatRupiah(item.amount), boldHighlight = false)
                if (item.detail.isNotBlank()) {
                    val detailLines = wrapTextLines("Transfer: ${item.detail}", transferDetailPaint, usableWidth - 16f)
                    detailLines.forEach { line ->
                        canvas.drawText(line, pad + 12f, y - 10f, transferDetailPaint)
                        y += 32f
                    }
                    y += 4f
                }
            }
            if (transaction.unpaidAmount > 0.5) {
                drawSummaryRow("Sisa Belum Bayar", Formatters.formatRupiah(transaction.unpaidAmount), true)
            }
            y += 8f
        } else if (transaction.settledAmount > 0.5 || transaction.cashPaid > 0.0 || transaction.bankPaid > 0.0 || transaction.unpaidAmount > 0.0) {
            val nonOffsetSettled = (transaction.settledAmount - transaction.totalOffsetAmount).coerceAtLeast(0.0)
            if (nonOffsetSettled > 0.5) {
                drawSummaryRow("Potong Saldo", Formatters.formatRupiah(nonOffsetSettled))
            }
            transaction.noteOffsets.forEach { off ->
                if (off.amount > 0.5) {
                    drawSummaryRow(
                        "Potong Nota (${off.counterpartLabel.ifBlank { "Nota Lain" }})".take(38),
                        Formatters.formatRupiah(off.amount)
                    )
                }
            }
            if (transaction.cashPaid > 0.0) {
                val cashLabel = if (transaction.cashAccountName.isNotBlank()) {
                    "Tunai (${transaction.cashAccountName})"
                } else {
                    "Dibayar Kas Tunai"
                }
                drawSummaryRow(cashLabel, Formatters.formatRupiah(transaction.cashPaid))
            }
            if (transaction.bankPaid > 0.0) {
                val bankLabel = if (transaction.bankAccountName.isNotBlank()) {
                    "Bank (${transaction.bankAccountName})"
                } else {
                    "Dibayar Kas Bank"
                }
                drawSummaryRow(bankLabel, Formatters.formatRupiah(transaction.bankPaid))
                if (transaction.bankTransferDetail.isNotBlank()) {
                    val detailLines = wrapTextLines("Transfer: ${transaction.bankTransferDetail}", transferDetailPaint, usableWidth - 16f)
                    detailLines.forEach { line ->
                        canvas.drawText(line, pad + 12f, y - 10f, transferDetailPaint)
                        y += 32f
                    }
                    y += 4f
                }
            }
            if (transaction.unpaidAmount > 0.0) {
                drawSummaryRow("Sisa Belum Bayar", Formatters.formatRupiah(transaction.unpaidAmount), true)
            }
            y += 12f
        }

        if (balanceFooter != null) {
            val balBoxHeight = 90f
            val balRect = RectF(pad, y, width - pad, y + balBoxHeight)
            val balBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (balanceFooter.isCustomerDebt) "#FFF6F6" else "#F3FCF6")
            }
            val balBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (balanceFooter.isCustomerDebt) "#7F1D1D" else "#14532D")
                style = Paint.Style.STROKE
                strokeWidth = 4f
            }
            val balLabelPaint = Paint(valuePaint).apply {
                color = Color.parseColor(if (balanceFooter.isCustomerDebt) "#450A0A" else "#052E16")
                textSize = 33f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val balValPaint = Paint(summaryValuePaint).apply {
                color = Color.parseColor(if (balanceFooter.isCustomerDebt) "#450A0A" else "#052E16")
                textSize = 36f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawRoundRect(balRect, 12f, 12f, balBg)
            canvas.drawRoundRect(balRect, 12f, 12f, balBorder)
            canvas.drawText("${balanceFooter.label} :", pad + 22f, y + 57f, balLabelPaint)
            drawAutoFitText(
                canvas = canvas,
                text = Formatters.formatRupiah(balanceFooter.amount),
                x = width - pad - 22f,
                y = y + 58f,
                basePaint = balValPaint,
                maxWidth = usableWidth * 0.56f,
                minSize = 24f
            )
            y += balBoxHeight + 28f
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        drawAutoFitText(
            canvas,
            "Dicetak melalui aplikasi Nota Timbang & Buku Besar",
            width / 2f,
            y,
            footerPaint,
            usableWidth,
            20f
        )

        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, (y + 48f).toInt().coerceAtMost(bitmap.height))
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    private fun renderFinancialReceiptBitmap(
        entry: DebtLedgerEntry,
        profile: BusinessProfile,
        linkedNotes: List<LinkedNoteAllocationDetail> = emptyList(),
        partyNetBalance: Double? = null
    ): Bitmap {
        val isBayar = entry.resolvedEntryType().isBayar
        val hasLinked = linkedNotes.isNotEmpty()
        val width = 920
        val pad = 36f
        val usableWidth = width - pad * 2
        val headerExtraLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val balanceFooter = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
        val transferExtraHeight = if (entry.bankTransferDetail.isNotBlank()) 130 else 0
        val estimatedHeight = (
            980 +
                headerExtraLines * 42 +
                transferExtraHeight +
                (if (hasLinked) 140 + linkedNotes.size * 310 else 80) +
                (if (balanceFooter != null) 140 else 0)
            ).coerceAtLeast(1080)

        val bitmap = Bitmap.createBitmap(width, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#FAFAF7"))

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
        }
        val accentStripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4B840")
        }
        val whiteBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val whiteSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 29f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sectionTitlePaint = Paint(valuePaint).apply {
            color = Color.parseColor("#0F3D2E")
            textSize = 29f
        }
        val monoRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 29f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val headerHeight = 180f + headerExtraLines * 42f
        canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, headerBgPaint)
        canvas.drawRect(0f, headerHeight, width.toFloat(), headerHeight + 10f, accentStripPaint)

        var y = 74f
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        drawAutoFitText(canvas, businessTitle.uppercase(), width / 2f, y, whiteBoldPaint, usableWidth, 28f)
        y += 46f
        if (profile.businessAddress.isNotBlank()) {
            drawAutoFitText(canvas, profile.businessAddress, width / 2f, y, whiteSubPaint, usableWidth, 22f)
            y += 40f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(canvas, "Telp / WA: ${profile.businessPhone}", width / 2f, y, whiteSubPaint, usableWidth, 22f)
            y += 40f
        }
        val docTitle = when {
            hasLinked && isBayar -> "BUKTI PEMBAYARAN NOTA"
            hasLinked && !isBayar -> "BUKTI PENERIMAAN NOTA"
            isBayar -> "TANDA KIRIM / BAYAR"
            else -> "TANDA TERIMA"
        }
        canvas.drawText(docTitle, width / 2f, y + 8f, whiteSubPaint)

        y = headerHeight + 60f
        fun drawMetaRow(label: String, value: String) {
            canvas.drawText(label, pad, y, labelPaint)
            drawAutoFitText(
                canvas = canvas,
                text = value,
                x = pad + 195f,
                y = y,
                basePaint = valuePaint,
                maxWidth = width - pad - (pad + 195f),
                minSize = 24f
            )
            y += 46f
        }
        drawMetaRow("Waktu", Formatters.formatDateTime(entry.entryDateMillis))
        drawMetaRow(if (isBayar) "Kepada" else "Dari", entry.contactName)
        drawMetaRow("Jenis", if (isBayar) "Bayar (Uang Keluar)" else "Terima (Uang Masuk)")
        drawMetaRow("Metode", entry.accountName.ifBlank { entry.resolvedPaymentMethod().label })
        if (entry.bankTransferDetail.isNotBlank()) {
            val transferPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F3D2E")
                textSize = 26f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val lines = wrapTextLines("Transfer: ${entry.bankTransferDetail}", transferPaint, usableWidth)
            lines.forEach { line ->
                canvas.drawText(line, pad, y, transferPaint)
                y += 34f
            }
            y += 6f
        }
        if (entry.note.isNotBlank()) {
            drawMetaRow("Catatan", entry.note.take(48))
        }

        y += 12f
        val amountBoxHeight = 132f
        val amountBox = RectF(pad, y, width - pad, y + amountBoxHeight)
        canvas.drawRoundRect(amountBox, 16f, 16f, headerBgPaint)
        val boxTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val boxValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 52f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(
            if (isBayar) "NOMINAL DIBAYARKAN" else "NOMINAL DITERIMA",
            pad + 26f,
            y + 42f,
            boxTitlePaint
        )
        drawAutoFitText(
            canvas = canvas,
            text = Formatters.formatRupiah(entry.amount),
            x = width - pad - 26f,
            y = y + 106f,
            basePaint = boxValPaint,
            maxWidth = usableWidth - 52f,
            minSize = 30f
        )
        y += amountBoxHeight + 36f

        if (hasLinked) {
            val datesJoined = linkedNotes.joinToString(", ") { Formatters.formatDateShort(it.summary.dateMillis) }
            val intro = if (isBayar) {
                "Pembayaran untuk nota tgl $datesJoined"
            } else {
                "Penerimaan untuk nota tgl $datesJoined"
            }
            drawAutoFitText(canvas, intro, pad, y, valuePaint, usableWidth, 24f)
            y += 40f
            canvas.drawText("RINGKASAN NOTA TERTAUT", pad, y, sectionTitlePaint)
            y += 22f

            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F3") }
            val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }
            val miniLbl = Paint(labelPaint).apply { textSize = 27f }
            val miniHeader = Paint(valuePaint).apply {
                color = Color.parseColor("#0F3D2E")
                textSize = 27f
            }

            linkedNotes.forEach { detail ->
                val note = detail.summary
                val cardH = 264f
                val rect = RectF(pad, y, width - pad, y + cardH)
                canvas.drawRoundRect(rect, 12f, 12f, cardBg)
                canvas.drawRoundRect(rect, 12f, 12f, cardBorder)

                var cy = y + 38f
                val iLeft = pad + 20f
                val iRight = width - pad - 20f
                val iWidth = iRight - iLeft
                val kind = if (note.isPurchase) "NOTA TIMBANG" else "NOTA PENJUALAN"
                drawAutoFitText(
                    canvas,
                    "$kind • ${Formatters.formatDateTime(note.dateMillis)}",
                    iLeft,
                    cy,
                    miniHeader,
                    iWidth,
                    22f
                )
                cy += 38f

                fun drawMini(lbl: String, v: String) {
                    canvas.drawText(lbl, iLeft, cy, miniLbl)
                    drawAutoFitText(canvas, v, iRight, cy, monoRightPaint, iWidth * 0.62f, 22f)
                    cy += 36f
                }
                drawMini("Barang", note.commodityName)
                drawMini("Berat Netto", Formatters.formatKg(note.netWeightKg))
                drawMini("Harga / Kg", Formatters.formatRupiah(note.pricePerKg))
                drawMini("Total Nota", Formatters.formatRupiah(note.totalAmount))
                drawMini("Dialokasikan", "${Formatters.formatRupiah(detail.allocatedAmount)} (${note.statusLabel})")

                y += cardH + 20f
            }
        } else {
            val desc = if (isBayar) {
                "Bukti pengiriman dana (panjar / kasbon / non-nota)."
            } else {
                "Bukti penerimaan dana (titipan / pelunasan umum)."
            }
            drawAutoFitText(canvas, desc, pad, y, labelPaint, usableWidth, 23f)
            y += 42f
        }

        if (balanceFooter != null) {
            val balBoxHeight = 90f
            val balRect = RectF(pad, y, width - pad, y + balBoxHeight)
            val balBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (balanceFooter.isCustomerDebt) "#FFF6F6" else "#F3FCF6")
            }
            val balBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(if (balanceFooter.isCustomerDebt) "#7F1D1D" else "#14532D")
                style = Paint.Style.STROKE
                strokeWidth = 4f
            }
            val balLabelPaint = Paint(valuePaint).apply {
                color = Color.parseColor(if (balanceFooter.isCustomerDebt) "#450A0A" else "#052E16")
                textSize = 33f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val balValPaint = Paint(monoRightPaint).apply {
                color = Color.parseColor(if (balanceFooter.isCustomerDebt) "#450A0A" else "#052E16")
                textSize = 36f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawRoundRect(balRect, 12f, 12f, balBg)
            canvas.drawRoundRect(balRect, 12f, 12f, balBorder)
            canvas.drawText("${balanceFooter.label} :", pad + 22f, y + 57f, balLabelPaint)
            drawAutoFitText(
                canvas = canvas,
                text = Formatters.formatRupiah(balanceFooter.amount),
                x = width - pad - 22f,
                y = y + 58f,
                basePaint = balValPaint,
                maxWidth = usableWidth * 0.56f,
                minSize = 24f
            )
            y += balBoxHeight + 28f
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        drawAutoFitText(
            canvas,
            "Simpan sebagai bukti transaksi yang sah.",
            width / 2f,
            y,
            footerPaint,
            usableWidth,
            20f
        )

        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, (y + 48f).toInt().coerceAtMost(bitmap.height))
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    private fun renderDraftReceiptBitmap(
        draft: WeighingDraft,
        profile: BusinessProfile
    ): Bitmap {
        val width = 920
        val pad = 36f
        val usableWidth = width - pad * 2
        val cols = 2
        val rows = ceil(draft.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val rowHeight = 62f
        val headerExtraLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val extraMetaLines = if (draft.note.isNotBlank()) 1 else 0
        val extraSummaryRows = if (draft.autoSackDeductionKg > 0.0) 1 else 0
        val estimatedHeight = (
            300 +
                headerExtraLines * 42 +
                240 +
                extraMetaLines * 48 +
                rows * rowHeight.toInt() +
                540 +
                extraSummaryRows * 52
            ).coerceAtLeast(1050)

        val bitmap = Bitmap.createBitmap(width, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#FAFAF7"))

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
        }
        val accentStripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4B840")
        }
        val whiteBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 46f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val whiteSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#374151")
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 33f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val monoCellIdxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val monoCellValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val summaryValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 33f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        val cellBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F3")
        }
        val cellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C2D0C8")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val headerHeight = 180f + headerExtraLines * 42f
        canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, headerBgPaint)
        canvas.drawRect(0f, headerHeight, width.toFloat(), headerHeight + 10f, accentStripPaint)

        var y = 74f
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        drawAutoFitText(canvas, businessTitle.uppercase(), width / 2f, y, whiteBoldPaint, usableWidth, 30f)
        y += 46f
        if (profile.businessAddress.isNotBlank()) {
            drawAutoFitText(canvas, profile.businessAddress, width / 2f, y, whiteSubPaint, usableWidth, 22f)
            y += 40f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(canvas, "Telp / WA: ${profile.businessPhone}", width / 2f, y, whiteSubPaint, usableWidth, 22f)
            y += 40f
        }
        val slipSubtitle = if (draft.resolvedDraftKind() == com.example.data.model.StaffDraftKind.NOTA_30) {
            "SLIP TIMBANG SEMENTARA (NOTA 30)"
        } else {
            "SLIP TIMBANG SEMENTARA (NOTA 300)"
        }
        canvas.drawText(slipSubtitle, width / 2f, y + 8f, whiteSubPaint)

        y = headerHeight + 62f
        fun drawMetaRow(label: String, value: String) {
            canvas.drawText(label, pad, y, labelPaint)
            drawAutoFitText(
                canvas = canvas,
                text = value,
                x = pad + 195f,
                y = y,
                basePaint = valuePaint,
                maxWidth = width - pad - (pad + 195f),
                minSize = 24f
            )
            y += 46f
        }
        drawMetaRow("Tanggal", Formatters.formatDateTime(draft.weighingDateMillis))
        drawMetaRow("Nama", draft.partyName)
        drawMetaRow("Barang", "${draft.commodityName} (${draft.weights.size} kotak)")
        if (draft.note.isNotBlank()) {
            drawMetaRow("Catatan", draft.note.take(44))
        }

        y += 10f
        canvas.drawLine(pad, y, width - pad, y, dashPaint)
        y += 46f

        val sectionTitlePaint = Paint(valuePaint).apply {
            color = Color.parseColor("#0F3D2E")
            textSize = 30f
        }
        canvas.drawText("RINCIAN TIMBANGAN (KG)", pad, y, sectionTitlePaint)
        y += 24f

        val colGap = 16f
        val colWidth = (width - pad * 2 - colGap * (cols - 1)) / cols
        for (r in 0 until rows) {
            val rowTop = y + r * rowHeight
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= draft.weights.size) continue
                val left = pad + c * (colWidth + colGap)
                val rect = RectF(left, rowTop, left + colWidth, rowTop + rowHeight - 10f)
                canvas.drawRoundRect(rect, 10f, 10f, cellBgPaint)
                canvas.drawRoundRect(rect, 10f, 10f, cellBorderPaint)

                val boxNo = draft.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                val weightText = Formatters.formatWeightPlain(draft.weights[idx])
                canvas.drawText("#$boxNo", left + 16f, rowTop + 37f, monoCellIdxPaint)
                drawAutoFitText(
                    canvas = canvas,
                    text = "$weightText kg",
                    x = left + colWidth - 16f,
                    y = rowTop + 38f,
                    basePaint = monoCellValPaint,
                    maxWidth = colWidth - 130f,
                    minSize = 24f
                )
            }
        }

        y += rows * rowHeight + 26f
        canvas.drawLine(pad, y, width - pad, y, dashPaint)
        y += 48f

        val draftSummaryRows = buildList {
            add(ColonSummaryRow("Berat Total (Bruto)", Formatters.formatKg(draft.grossWeightKg), true))
            add(ColonSummaryRow("Jumlah Karung", "${draft.sackCount} karung"))
            if (draft.autoSackDeductionKg > 0.0) {
                val perSack = Formatters.formatWeightPlain(draft.sackTarePerSackKg)
                add(
                    ColonSummaryRow(
                        "Pot. Karung ($perSack kg/krg)",
                        "- ${Formatters.formatKg(draft.autoSackDeductionKg)}"
                    )
                )
            }
        }
        y = drawColonAlignedSummaryRows(
            canvas = canvas,
            rows = draftSummaryRows,
            startY = y,
            pad = pad,
            width = width,
            rowStep = 54f
        )

        y += 10f
        val netBoxHeight = 136f
        val netBox = RectF(pad, y, width - pad, y + netBoxHeight)
        val netBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
        }
        canvas.drawRoundRect(netBox, 16f, 16f, netBgPaint)

        val netLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val netValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 52f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(
            if (draft.autoSackDeductionKg > 0.0) "NETTO PASCA KARUNG" else "TOTAL TIMBANGAN",
            pad + 26f,
            y + 42f,
            netLabelPaint
        )
        drawAutoFitText(
            canvas = canvas,
            text = Formatters.formatKg(draft.netAfterSackKg),
            x = width - pad - 26f,
            y = y + 106f,
            basePaint = netValPaint,
            maxWidth = usableWidth - 52f,
            minSize = 30f
        )

        y += netBoxHeight + 36f
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        drawAutoFitText(
            canvas,
            "Slip timbangan sementara — potongan lanjutan & harga diisi Admin",
            width / 2f,
            y,
            footerPaint,
            usableWidth,
            20f
        )

        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, (y + 48f).toInt().coerceAtMost(bitmap.height))
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }
}
