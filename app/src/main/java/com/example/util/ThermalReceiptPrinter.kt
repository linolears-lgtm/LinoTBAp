package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.Formatters
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Generates high-contrast monochrome (pure white paper + crisp black ink) thermal receipt PNGs
 * optimized for automatic paper resizing by RawBT (58mm/80mm) and Android Print Service.
 */
object ThermalReceiptPrinter {

    private const val THERMAL_WIDTH = 576 // 80mm thermal standard @ 203 dpi (scales cleanly to 58mm too)
    private const val PAD = 24f

    fun exportPurchaseImageToSystem(
        context: Context,
        transaction: WeighingTransaction,
        profile: BusinessProfile
    ): Result<Unit> = runCatching {
        val bitmap = renderPurchaseThermalBitmap(transaction, profile)
        exportBitmapViaSystemShare(
            context = context,
            bitmap = bitmap,
            filePrefix = "print_nota_beli",
            chooserTitle = "Print Nota via RawBT / Aplikasi Print"
        )
    }

    fun printPurchaseViaAndroidService(
        context: Context,
        transaction: WeighingTransaction,
        profile: BusinessProfile
    ): Result<Unit> = runCatching {
        val bitmap = renderPurchaseThermalBitmap(transaction, profile)
        startAndroidPrintJob(
            context = context,
            bitmap = bitmap,
            jobName = "Nota_Timbang_${transaction.sellerName.take(24)}"
        )
    }

    fun exportSaleImageToSystem(
        context: Context,
        sale: SalesTransaction,
        profile: BusinessProfile
    ): Result<Unit> = runCatching {
        val bitmap = renderSaleThermalBitmap(sale, profile)
        exportBitmapViaSystemShare(
            context = context,
            bitmap = bitmap,
            filePrefix = "print_nota_jual",
            chooserTitle = "Print Nota Penjualan via RawBT / Aplikasi Print"
        )
    }

    fun printSaleViaAndroidService(
        context: Context,
        sale: SalesTransaction,
        profile: BusinessProfile
    ): Result<Unit> = runCatching {
        val bitmap = renderSaleThermalBitmap(sale, profile)
        startAndroidPrintJob(
            context = context,
            bitmap = bitmap,
            jobName = "Nota_Penjualan_${sale.buyerName.take(24)}"
        )
    }

    fun exportDraftImageToSystem(
        context: Context,
        draft: WeighingDraft,
        profile: BusinessProfile
    ): Result<Unit> = runCatching {
        val bitmap = renderDraftThermalBitmap(draft, profile)
        exportBitmapViaSystemShare(
            context = context,
            bitmap = bitmap,
            filePrefix = "print_slip_timbang300",
            chooserTitle = "Print Slip Timbang 300 via RawBT / Aplikasi Print"
        )
    }

    fun printDraftViaAndroidService(
        context: Context,
        draft: WeighingDraft,
        profile: BusinessProfile
    ): Result<Unit> = runCatching {
        val bitmap = renderDraftThermalBitmap(draft, profile)
        startAndroidPrintJob(
            context = context,
            bitmap = bitmap,
            jobName = "Slip_Timbang_${draft.partyName.take(24)}"
        )
    }

    private fun exportBitmapViaSystemShare(
        context: Context,
        bitmap: Bitmap,
        filePrefix: String,
        chooserTitle: String
    ) {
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
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    private fun startAndroidPrintJob(
        context: Context,
        bitmap: Bitmap,
        jobName: String
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error("Layanan cetak Android tidak tersedia di perangkat ini.")
        val adapter = ThermalBitmapPrintAdapter(bitmap = bitmap, docName = "$jobName.pdf")
        val attributes = PrintAttributes.Builder()
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, attributes)
    }

    private fun resolvePurchasePaymentStatus(tx: WeighingTransaction): String {
        val paid = tx.cashPaid + tx.bankPaid
        return when {
            tx.unpaidAmount > 0.5 && paid > 0.5 -> "BAYAR SEBAGIAN (ADA UTANG)"
            tx.unpaidAmount > 0.5 -> "BELUM BAYAR (UTANG)"
            tx.cashPaid > 0.5 && tx.bankPaid > 0.5 -> "LUNAS (TUNAI + BANK)"
            tx.bankPaid > 0.5 -> "LUNAS (TRANSFER BANK)"
            else -> "LUNAS (TUNAI)"
        }
    }

    private fun resolveSalePaymentStatus(sale: SalesTransaction): String {
        val received = sale.cashReceived + sale.bankReceived
        return when {
            sale.unpaidAmount > 0.5 && received > 0.5 -> "BAYAR SEBAGIAN (ADA PIUTANG)"
            sale.unpaidAmount > 0.5 -> "BELUM BAYAR (PIUTANG)"
            sale.cashReceived > 0.5 && sale.bankReceived > 0.5 -> "LUNAS (TUNAI + BANK)"
            sale.bankReceived > 0.5 -> "LUNAS (TRANSFER BANK)"
            else -> "LUNAS (TUNAI)"
        }
    }

    fun renderPurchaseThermalBitmap(
        transaction: WeighingTransaction,
        profile: BusinessProfile
    ): Bitmap {
        val cols = 3
        val rows = ceil(transaction.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val cellHeight = 36f
        val extraHeaderLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val estimatedHeight = (
            360 +
                extraHeaderLines * 28 +
                rows * cellHeight.toInt() +
                640
            ).coerceAtLeast(860)

        val bitmap = Bitmap.createBitmap(THERMAL_WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paints = createThermalPaints()
        var y = 40f

        // Header
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        canvas.drawText(businessTitle.uppercase(), THERMAL_WIDTH / 2f, y, paints.titleCenter)
        y += 28f
        if (profile.businessAddress.isNotBlank()) {
            canvas.drawText(profile.businessAddress.take(46), THERMAL_WIDTH / 2f, y, paints.subCenter)
            y += 24f
        }
        if (profile.businessPhone.isNotBlank()) {
            canvas.drawText("Telp/WA: ${profile.businessPhone}", THERMAL_WIDTH / 2f, y, paints.subCenter)
            y += 24f
        }
        y += 4f
        canvas.drawText("NOTA TIMBANG (PEMBELIAN)", THERMAL_WIDTH / 2f, y, paints.sectionCenter)
        y += 16f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 28f

        // Meta
        fun drawMeta(label: String, value: String) {
            canvas.drawText(label, PAD, y, paints.label)
            canvas.drawText(value, PAD + 142f, y, paints.valueBold)
            y += 28f
        }
        drawMeta("Waktu", Formatters.formatDateTime(transaction.transactionDateMillis))
        drawMeta("Nama", transaction.sellerName.take(28))
        drawMeta("Barang", "${transaction.commodityName} (${transaction.weights.size} ktk)")

        y += 4f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 28f

        // Weighing Grid
        canvas.drawText("DATA TIMBANGAN (KG)", PAD, y, paints.sectionLeft)
        y += 14f

        val colGap = 8f
        val colWidth = (THERMAL_WIDTH - PAD * 2 - colGap * (cols - 1)) / cols
        for (r in 0 until rows) {
            val top = y + r * cellHeight
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= transaction.weights.size) continue
                val left = PAD + c * (colWidth + colGap)
                val rect = RectF(left, top, left + colWidth, top + cellHeight - 4f)
                canvas.drawRect(rect, paints.thinBorder)

                val boxNo = transaction.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                val wText = Formatters.formatWeightPlain(transaction.weights[idx])
                canvas.drawText("#$boxNo", left + 6f, top + 23f, paints.monoSmall)
                canvas.drawText(wText, left + colWidth - 6f, top + 23f, paints.monoBoldRight)
            }
        }

        y += rows * cellHeight + 16f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 30f

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            canvas.drawText(label, PAD, y, if (bold) paints.valueBold else paints.label)
            canvas.drawText(value, THERMAL_WIDTH - PAD, y, if (bold) paints.monoBigBoldRight else paints.monoRight)
            y += 30f
        }

        // Bruto & Sacks
        drawRow("Berat Bruto", Formatters.formatKg(transaction.grossWeightKg), bold = true)
        drawRow("Jumlah Karung", "${transaction.sackCount} karung")

        // Deductions section (crystal clear)
        val totalDeductionKg = transaction.autoSackDeductionKg + transaction.deductionKg
        if (transaction.autoSackDeductionKg > 0.0) {
            val perSack = Formatters.formatWeightPlain(transaction.sackTarePerSackKg)
            drawRow(
                "Pot. Karung ($perSack kg/krg)",
                "- ${Formatters.formatKg(transaction.autoSackDeductionKg)}"
            )
        }
        val manualDedLabel = if (transaction.resolvedDeductionType() == DeductionType.PERCENT) {
            "Potongan (${Formatters.formatWeightPlain(transaction.deductionValue)}%)"
        } else {
            "Potongan (Kg)"
        }
        drawRow(manualDedLabel, "- ${Formatters.formatKg(transaction.deductionKg)}")
        if (transaction.autoSackDeductionKg > 0.0 && transaction.deductionKg > 0.0) {
            drawRow("Total Potongan", "- ${Formatters.formatKg(totalDeductionKg)}", bold = true)
        }

        canvas.drawLine(PAD, y - 14f, THERMAL_WIDTH - PAD, y - 14f, paints.dashedLine)
        y += 12f
        drawRow("BERAT NETTO", Formatters.formatKg(transaction.netWeightKg), bold = true)
        drawRow("Harga / Kg", Formatters.formatRupiah(transaction.pricePerKg))

        // Prominent Total Box (white bg + thick black outline for thermal contrast)
        y += 4f
        val totalRect = RectF(PAD, y, THERMAL_WIDTH - PAD, y + 66f)
        canvas.drawRect(totalRect, paints.thickBorder)
        canvas.drawText("TOTAL HARGA", PAD + 14f, y + 41f, paints.valueBold)
        canvas.drawText(
            Formatters.formatRupiah(transaction.totalPrice),
            THERMAL_WIDTH - PAD - 14f,
            y + 43f,
            paints.totalRight
        )
        y += 92f

        // Payment breakdown
        canvas.drawText("PEMBAYARAN", PAD, y, paints.sectionLeft)
        y += 28f
        drawRow("Status", resolvePurchasePaymentStatus(transaction), bold = true)
        if (transaction.cashPaid > 0.5) {
            drawRow("Kas Tunai", Formatters.formatRupiah(transaction.cashPaid))
        }
        if (transaction.bankPaid > 0.5) {
            drawRow("Kas Bank", Formatters.formatRupiah(transaction.bankPaid))
        }
        if (transaction.unpaidAmount > 0.5) {
            drawRow("SISA UTANG", Formatters.formatRupiah(transaction.unpaidAmount), bold = true)
        }

        y += 6f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 28f
        canvas.drawText("Terima kasih atas kerja samanya.", THERMAL_WIDTH / 2f, y, paints.footerCenter)

        val finalHeight = (y + 36f).roundToInt().coerceAtMost(bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, THERMAL_WIDTH, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    fun renderSaleThermalBitmap(
        sale: SalesTransaction,
        profile: BusinessProfile
    ): Bitmap {
        val cols = 3
        val hasWeighing = sale.hasWeighingDetails
        val weightRows = if (hasWeighing) {
            ceil(sale.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val cellHeight = 36f
        val extraHeaderLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val estimatedHeight = (
            760 +
                extraHeaderLines * 28 +
                if (hasWeighing) 280 + weightRows * cellHeight.toInt() else 0
            ).coerceAtLeast(780)

        val bitmap = Bitmap.createBitmap(THERMAL_WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paints = createThermalPaints()
        var y = 40f

        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        canvas.drawText(businessTitle.uppercase(), THERMAL_WIDTH / 2f, y, paints.titleCenter)
        y += 28f
        if (profile.businessAddress.isNotBlank()) {
            canvas.drawText(profile.businessAddress.take(46), THERMAL_WIDTH / 2f, y, paints.subCenter)
            y += 24f
        }
        if (profile.businessPhone.isNotBlank()) {
            canvas.drawText("Telp/WA: ${profile.businessPhone}", THERMAL_WIDTH / 2f, y, paints.subCenter)
            y += 24f
        }
        y += 4f
        canvas.drawText(
            if (hasWeighing) "NOTA PENJUALAN (TIMBANGAN)" else "NOTA PENJUALAN",
            THERMAL_WIDTH / 2f,
            y,
            paints.sectionCenter
        )
        y += 16f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 28f

        fun drawMeta(label: String, value: String) {
            canvas.drawText(label, PAD, y, paints.label)
            canvas.drawText(value, PAD + 142f, y, paints.valueBold)
            y += 28f
        }
        drawMeta("Waktu", Formatters.formatDateTime(sale.saleDateMillis))
        drawMeta("Buyer", sale.buyerName.take(28))
        val barangMeta = if (hasWeighing) {
            "${sale.commodityName} (${sale.weights.size} ktk)"
        } else {
            sale.commodityName
        }
        drawMeta("Barang", barangMeta)

        y += 6f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 28f

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            canvas.drawText(label, PAD, y, if (bold) paints.valueBold else paints.label)
            canvas.drawText(value, THERMAL_WIDTH - PAD, y, if (bold) paints.monoBigBoldRight else paints.monoRight)
            y += 30f
        }

        if (hasWeighing) {
            canvas.drawText("DATA TIMBANGAN (KG)", PAD, y, paints.sectionLeft)
            y += 14f

            val colGap = 8f
            val colWidth = (THERMAL_WIDTH - PAD * 2 - colGap * (cols - 1)) / cols
            for (r in 0 until weightRows) {
                val top = y + r * cellHeight
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    if (idx >= sale.weights.size) continue
                    val left = PAD + c * (colWidth + colGap)
                    val rect = RectF(left, top, left + colWidth, top + cellHeight - 4f)
                    canvas.drawRect(rect, paints.thinBorder)

                    val boxNo = sale.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                    val wText = Formatters.formatWeightPlain(sale.weights[idx])
                    canvas.drawText("#$boxNo", left + 6f, top + 23f, paints.monoSmall)
                    canvas.drawText(wText, left + colWidth - 6f, top + 23f, paints.monoBoldRight)
                }
            }

            y += weightRows * cellHeight + 16f
            canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
            y += 30f

            drawRow("Berat Bruto", Formatters.formatKg(sale.grossWeightKg), bold = true)
            drawRow("Jumlah Karung", "${sale.sackCount} karung")

            val totalDedKg = sale.autoSackDeductionKg + sale.deductionKg
            if (sale.autoSackDeductionKg > 0.0) {
                val perSack = Formatters.formatWeightPlain(sale.sackTarePerSackKg)
                drawRow(
                    "Pot. Karung ($perSack kg/krg)",
                    "- ${Formatters.formatKg(sale.autoSackDeductionKg)}"
                )
            }
            if (sale.deductionKg > 0.0) {
                val manualLabel = if (sale.resolvedDeductionType() == DeductionType.PERCENT) {
                    "Potongan (${Formatters.formatWeightPlain(sale.deductionValue)}%)"
                } else {
                    "Potongan (${Formatters.formatWeightPlain(sale.deductionValue)} kg)"
                }
                drawRow(manualLabel, "- ${Formatters.formatKg(sale.deductionKg)}")
            }
            if (totalDedKg > 0.0) {
                drawRow("Total Potongan", "- ${Formatters.formatKg(totalDedKg)}", bold = true)
            }

            y += 4f
            canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
            y += 28f
        }

        drawRow(
            if (hasWeighing) "Berat Netto (Jual)" else "Berat Jual",
            Formatters.formatKg(sale.actualSoldKg),
            bold = true
        )
        drawRow("Harga / Kg", Formatters.formatRupiah(sale.sellPricePerKg))

        y += 6f
        val totalRect = RectF(PAD, y, THERMAL_WIDTH - PAD, y + 66f)
        canvas.drawRect(totalRect, paints.thickBorder)
        canvas.drawText("TOTAL HARGA", PAD + 14f, y + 41f, paints.valueBold)
        canvas.drawText(
            Formatters.formatRupiah(sale.totalRevenue),
            THERMAL_WIDTH - PAD - 14f,
            y + 43f,
            paints.totalRight
        )
        y += 92f

        canvas.drawText("PEMBAYARAN", PAD, y, paints.sectionLeft)
        y += 28f
        drawRow("Status", resolveSalePaymentStatus(sale), bold = true)
        if (sale.cashReceived > 0.5) {
            drawRow("Kas Tunai", Formatters.formatRupiah(sale.cashReceived))
        }
        if (sale.bankReceived > 0.5) {
            drawRow("Kas Bank", Formatters.formatRupiah(sale.bankReceived))
        }
        if (sale.unpaidAmount > 0.5) {
            drawRow("SISA PIUTANG", Formatters.formatRupiah(sale.unpaidAmount), bold = true)
        }

        y += 6f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 28f
        canvas.drawText("Terima kasih atas kerja samanya.", THERMAL_WIDTH / 2f, y, paints.footerCenter)

        val finalHeight = (y + 36f).roundToInt().coerceAtMost(bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, THERMAL_WIDTH, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    /**
     * Renders a weighing-only thermal slip for Staff Timbang 300 drafts (no price, no payment, no manual deduction).
     */
    fun renderDraftThermalBitmap(
        draft: WeighingDraft,
        profile: BusinessProfile
    ): Bitmap {
        val cols = 3
        val rows = ceil(draft.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val cellHeight = 36f
        val extraHeaderLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0) +
            (if (draft.note.isNotBlank()) 1 else 0)
        val estimatedHeight = (
            380 +
                extraHeaderLines * 28 +
                rows * cellHeight.toInt() +
                440
            ).coerceAtLeast(700)

        val bitmap = Bitmap.createBitmap(THERMAL_WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paints = createThermalPaints()
        var y = 40f

        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        canvas.drawText(businessTitle.uppercase(), THERMAL_WIDTH / 2f, y, paints.titleCenter)
        y += 28f
        if (profile.businessAddress.isNotBlank()) {
            canvas.drawText(profile.businessAddress.take(46), THERMAL_WIDTH / 2f, y, paints.subCenter)
            y += 24f
        }
        if (profile.businessPhone.isNotBlank()) {
            canvas.drawText("Telp/WA: ${profile.businessPhone}", THERMAL_WIDTH / 2f, y, paints.subCenter)
            y += 24f
        }
        y += 4f
        canvas.drawText("SLIP TIMBANG SEMENTARA (300)", THERMAL_WIDTH / 2f, y, paints.sectionCenter)
        y += 16f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 28f

        fun drawMeta(label: String, value: String) {
            canvas.drawText(label, PAD, y, paints.label)
            canvas.drawText(value, PAD + 142f, y, paints.valueBold)
            y += 28f
        }
        drawMeta("Waktu", Formatters.formatDateTime(draft.weighingDateMillis))
        drawMeta("Nama", draft.partyName.take(28))
        drawMeta("Barang", "${draft.commodityName} (${draft.weights.size} ktk)")
        if (draft.note.isNotBlank()) {
            drawMeta("Catatan", draft.note.take(30))
        }

        y += 4f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 28f

        canvas.drawText("DATA TIMBANGAN (KG)", PAD, y, paints.sectionLeft)
        y += 14f

        val colGap = 8f
        val colWidth = (THERMAL_WIDTH - PAD * 2 - colGap * (cols - 1)) / cols
        for (r in 0 until rows) {
            val top = y + r * cellHeight
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= draft.weights.size) continue
                val left = PAD + c * (colWidth + colGap)
                val rect = RectF(left, top, left + colWidth, top + cellHeight - 4f)
                canvas.drawRect(rect, paints.thinBorder)

                val boxNo = draft.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                val wText = Formatters.formatWeightPlain(draft.weights[idx])
                canvas.drawText("#$boxNo", left + 6f, top + 23f, paints.monoSmall)
                canvas.drawText(wText, left + colWidth - 6f, top + 23f, paints.monoBoldRight)
            }
        }

        y += rows * cellHeight + 16f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 30f

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            canvas.drawText(label, PAD, y, if (bold) paints.valueBold else paints.label)
            canvas.drawText(value, THERMAL_WIDTH - PAD, y, if (bold) paints.monoBigBoldRight else paints.monoRight)
            y += 30f
        }

        drawRow("Berat Bruto", Formatters.formatKg(draft.grossWeightKg), bold = true)
        drawRow("Jumlah Karung", "${draft.sackCount} karung")
        if (draft.autoSackDeductionKg > 0.0) {
            val perSack = Formatters.formatWeightPlain(draft.sackTarePerSackKg)
            drawRow(
                "Pot. Karung ($perSack kg/krg)",
                "- ${Formatters.formatKg(draft.autoSackDeductionKg)}"
            )
        }

        y += 6f
        val netRect = RectF(PAD, y, THERMAL_WIDTH - PAD, y + 66f)
        canvas.drawRect(netRect, paints.thickBorder)
        canvas.drawText(
            if (draft.autoSackDeductionKg > 0.0) "NETTO PASCA KARUNG" else "TOTAL TIMBANGAN",
            PAD + 14f,
            y + 41f,
            paints.valueBold
        )
        canvas.drawText(
            Formatters.formatKg(draft.netAfterSackKg),
            THERMAL_WIDTH - PAD - 14f,
            y + 43f,
            paints.totalRight
        )
        y += 92f

        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 26f
        canvas.drawText("* Catatan timbangan sementara (Draf).", THERMAL_WIDTH / 2f, y, paints.footerCenter)
        y += 22f
        canvas.drawText("Potongan lanjutan & harga diisi Admin.", THERMAL_WIDTH / 2f, y, paints.footerCenter)

        val finalHeight = (y + 36f).roundToInt().coerceAtMost(bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, THERMAL_WIDTH, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    private data class ThermalPaints(
        val titleCenter: Paint,
        val subCenter: Paint,
        val sectionCenter: Paint,
        val sectionLeft: Paint,
        val label: Paint,
        val valueBold: Paint,
        val monoSmall: Paint,
        val monoRight: Paint,
        val monoBoldRight: Paint,
        val monoBigBoldRight: Paint,
        val totalRight: Paint,
        val footerCenter: Paint,
        val solidLine: Paint,
        val dashedLine: Paint,
        val thinBorder: Paint,
        val thickBorder: Paint
    )

    private fun createThermalPaints(): ThermalPaints = ThermalPaints(
        titleCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        },
        subCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 19f
            typeface = Typeface.SANS_SERIF
            textAlign = Paint.Align.CENTER
        },
        sectionCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        },
        sectionLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        },
        label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.SANS_SERIF
        },
        valueBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        },
        monoSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 16f
            typeface = Typeface.MONOSPACE
        },
        monoRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 20f
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.RIGHT
        },
        monoBoldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 19f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        },
        monoBigBoldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        },
        totalRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 28f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        },
        footerCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 18f
            typeface = Typeface.SANS_SERIF
            textAlign = Paint.Align.CENTER
        },
        solidLine = Paint().apply {
            color = Color.BLACK
            strokeWidth = 3f
            style = Paint.Style.STROKE
        },
        dashedLine = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        },
        thinBorder = Paint().apply {
            color = Color.BLACK
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        },
        thickBorder = Paint().apply {
            color = Color.BLACK
            strokeWidth = 3.5f
            style = Paint.Style.STROKE
        }
    )

    private class ThermalBitmapPrintAdapter(
        private val bitmap: Bitmap,
        private val docName: String
    ) : PrintDocumentAdapter() {

        private var mediaAttributes: PrintAttributes? = null

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback?,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback?.onLayoutCancelled()
                return
            }
            mediaAttributes = newAttributes
            val info = PrintDocumentInfo.Builder(docName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback?
        ) {
            if (destination == null) {
                callback?.onWriteFailed("Tujuan cetak tidak tersedia.")
                return
            }
            val pageWidthPts = mediaAttributes?.mediaSize?.widthMils
                ?.let { (it / 1000f * 72f).roundToInt() }
                ?.coerceAtLeast(160)
                ?: 226 // ~80mm width in points
            val aspect = bitmap.height.toFloat() / bitmap.width.toFloat().coerceAtLeast(1f)
            val margin = 8
            val drawWidth = (pageWidthPts - margin * 2).coerceAtLeast(100)
            val drawHeight = (drawWidth * aspect).roundToInt().coerceAtLeast(100)
            val pageHeightPts = drawHeight + margin * 2

            val pdf = PdfDocument()
            try {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onWriteCancelled()
                    return
                }
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPts, pageHeightPts, 1).create()
                val page = pdf.startPage(pageInfo)
                val destRect = Rect(margin, margin, margin + drawWidth, margin + drawHeight)
                page.canvas.drawColor(Color.WHITE)
                page.canvas.drawBitmap(bitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)

                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdf.writeTo(out)
                }
                callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback?.onWriteFailed(e.localizedMessage ?: "Gagal menyiapkan halaman cetak.")
            } finally {
                pdf.close()
            }
        }

        override fun onFinish() {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}
