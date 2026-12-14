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
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeductionType
import com.example.data.model.SalesTransaction
import com.example.data.model.StaffDraftKind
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
import kotlin.math.roundToInt

/**
 * Generates high-contrast monochrome (pure white paper + crisp black ink) thermal receipt PNGs
 * optimized for clear legibility on both 58mm and 80mm thermal printers via RawBT and Android Print Service.
 */
object ThermalReceiptPrinter {

    private const val THERMAL_WIDTH = 576 // 80mm thermal standard @ 203 dpi (scales cleanly to 58mm / 384px)
    private const val PAD = 16f

    /** Number of empty white lines appended at the bottom of printed receipts for auto-cutter thermal printers. */
    const val AUTO_CUTTER_FEED_LINES = 5
    const val AUTO_CUTTER_LINE_HEIGHT_PX = 36f

    fun autoCutterBottomSpacePx(includeAutoCutterFeed: Boolean): Int =
        if (includeAutoCutterFeed) (AUTO_CUTTER_FEED_LINES * AUTO_CUTTER_LINE_HEIGHT_PX).roundToInt() else 0

    fun exportPurchaseImageToSystem(
        context: Context,
        transaction: WeighingTransaction,
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null
    ): Result<Unit> = runCatching {
        val bitmap = renderPurchaseThermalBitmap(transaction, profile, paymentHistory, partyNetBalance)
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
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null
    ): Result<Unit> = runCatching {
        val bitmap = renderPurchaseThermalBitmap(transaction, profile, paymentHistory, partyNetBalance)
        startAndroidPrintJob(
            context = context,
            bitmap = bitmap,
            jobName = "Nota_Timbang_${transaction.sellerName.take(24)}"
        )
    }

    fun exportSaleImageToSystem(
        context: Context,
        sale: SalesTransaction,
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null
    ): Result<Unit> = runCatching {
        val bitmap = renderSaleThermalBitmap(sale, profile, paymentHistory, partyNetBalance)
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
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null
    ): Result<Unit> = runCatching {
        val bitmap = renderSaleThermalBitmap(sale, profile, paymentHistory, partyNetBalance)
        startAndroidPrintJob(
            context = context,
            bitmap = bitmap,
            jobName = "Nota_Penjualan_${sale.buyerName.take(24)}"
        )
    }

    fun exportFinancialReceiptToSystem(
        context: Context,
        entry: DebtLedgerEntry,
        profile: BusinessProfile,
        linkedNotes: List<LinkedNoteAllocationDetail> = emptyList(),
        partyNetBalance: Double? = null
    ): Result<Unit> = runCatching {
        val bitmap = renderFinancialReceiptThermalBitmap(entry, profile, linkedNotes, partyNetBalance)
        exportBitmapViaSystemShare(
            context = context,
            bitmap = bitmap,
            filePrefix = if (entry.resolvedEntryType().isBayar) "print_tanda_kirim" else "print_tanda_terima",
            chooserTitle = "Print Bukti Mutasi via RawBT / Aplikasi Print"
        )
    }

    fun printFinancialReceiptViaAndroidService(
        context: Context,
        entry: DebtLedgerEntry,
        profile: BusinessProfile,
        linkedNotes: List<LinkedNoteAllocationDetail> = emptyList(),
        partyNetBalance: Double? = null
    ): Result<Unit> = runCatching {
        val bitmap = renderFinancialReceiptThermalBitmap(entry, profile, linkedNotes, partyNetBalance)
        startAndroidPrintJob(
            context = context,
            bitmap = bitmap,
            jobName = "Bukti_Mutasi_${entry.contactName.take(24)}"
        )
    }

    fun exportDraftImageToSystem(
        context: Context,
        draft: WeighingDraft,
        profile: BusinessProfile
    ): Result<Unit> = runCatching {
        val bitmap = renderDraftThermalBitmap(draft, profile)
        val isNota30 = draft.resolvedDraftKind() == StaffDraftKind.NOTA_30
        exportBitmapViaSystemShare(
            context = context,
            bitmap = bitmap,
            filePrefix = if (isNota30) "print_slip_timbang30" else "print_slip_timbang300",
            chooserTitle = if (isNota30) {
                "Print Slip Timbang 30 via RawBT / Aplikasi Print"
            } else {
                "Print Slip Timbang 300 via RawBT / Aplikasi Print"
            }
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

    fun exportMergedCompactToSystem(
        context: Context,
        merged: MergedWeighingReceiptData,
        profile: BusinessProfile,
        partyNetBalance: Double? = null
    ): Result<Unit> = runCatching {
        val bitmap = renderMergedCompactThermalBitmap(merged, profile, partyNetBalance)
        exportBitmapViaSystemShare(
            context = context,
            bitmap = bitmap,
            filePrefix = "print_nota_gabungan",
            chooserTitle = "Print Nota Gabungan via RawBT / Aplikasi Print"
        )
    }

    fun printMergedCompactViaAndroidService(
        context: Context,
        merged: MergedWeighingReceiptData,
        profile: BusinessProfile,
        partyNetBalance: Double? = null
    ): Result<Unit> = runCatching {
        val bitmap = renderMergedCompactThermalBitmap(merged, profile, partyNetBalance)
        startAndroidPrintJob(
            context = context,
            bitmap = bitmap,
            jobName = "Nota_Gabungan_${merged.sellerName.take(24)}"
        )
    }

    fun renderMergedCompactThermalBitmap(
        merged: MergedWeighingReceiptData,
        profile: BusinessProfile,
        partyNetBalance: Double? = null,
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        val paints = createThermalPaints()
        val usableWidth = THERMAL_WIDTH - PAD * 2
        val autoCutterSpacePx = autoCutterBottomSpacePx(includeAutoCutterFeed)

        val itemTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val itemDetailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 23f
            typeface = Typeface.MONOSPACE
        }
        val itemSubtotalRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 25f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val itemEstimatedHeight = merged.lines.sumOf { line ->
            76 + line.detailLines.size * 34 + 44
        }
        val historyDetailExtra = merged.paymentHistory.count { it.detail.isNotBlank() } * 110
        val historyExtraHeight = if (merged.paymentHistory.isNotEmpty()) {
            110 + merged.paymentHistory.size * 78 + historyDetailExtra
        } else {
            200
        }
        val balanceExtraHeight = if (ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance) != null) 130 else 0
        val estimatedHeight = (
            620 +
                itemEstimatedHeight +
                historyExtraHeight +
                balanceExtraHeight +
                autoCutterSpacePx
            ).coerceAtLeast(1000 + autoCutterSpacePx)

        val bitmap = Bitmap.createBitmap(THERMAL_WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        var y = 48f
        // Business Header (matching standard Nota Timbang)
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }.uppercase()
        drawAutoFitText(canvas, businessTitle, THERMAL_WIDTH / 2f, y, paints.titleCenter, usableWidth, 24f)
        y += 38f

        if (profile.businessAddress.isNotBlank()) {
            wrapThermalLines(profile.businessAddress, paints.subCenter, usableWidth).forEach { line ->
                canvas.drawText(line, THERMAL_WIDTH / 2f, y, paints.subCenter)
                y += 30f
            }
        }
        if (profile.businessPhone.isNotBlank()) {
            canvas.drawText("Telp/WA: ${profile.businessPhone}", THERMAL_WIDTH / 2f, y, paints.subCenter)
            y += 30f
        }

        y += 6f
        drawAutoFitText(
            canvas,
            merged.title.uppercase(),
            THERMAL_WIDTH / 2f,
            y,
            paints.sectionCenter,
            usableWidth,
            20f
        )
        y += 20f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 36f

        // Header Meta: Tanggal + Penjual ONLY (matching standard Nota Timbang)
        fun drawMeta(label: String, value: String) {
            canvas.drawText(label, PAD, y, paints.label)
            drawAutoFitText(
                canvas = canvas,
                text = value,
                x = PAD + 132f,
                y = y,
                basePaint = paints.valueBold,
                maxWidth = THERMAL_WIDTH - PAD - (PAD + 132f),
                minSize = 19f
            )
            y += 38f
        }
        drawMeta("Tanggal", Formatters.formatDateTime(merged.receiptDateMillis))
        drawMeta("Penjual", merged.sellerName.take(30))

        y += 4f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 34f

        // Middle: Numbered multi-line breakdown per purchased commodity
        // Bottom row of each item: [netto] x [harga/kg] on left, subtotal right-aligned on right
        // (automatically drops subtotal onto its own right-aligned bottom row if width is tight).
        val indentX = PAD + 14f
        val detailMaxWidth = THERMAL_WIDTH - PAD - indentX
        merged.lines.forEachIndexed { idx, line ->
            drawAutoFitText(canvas, line.titleLine, PAD, y, itemTitlePaint, usableWidth, 18f)
            y += 32f

            line.detailLines.forEach { detail ->
                drawAutoFitText(canvas, detail, indentX, y, itemDetailPaint, detailMaxWidth, 17f)
                y += 30f
            }

            val leftExpr = line.netPriceLine.ifBlank { line.formulaLine }
            val rightTotal = line.subtotalText.ifBlank { Formatters.formatRupiah(line.totalPrice) }
            val leftWidth = itemDetailPaint.measureText(leftExpr)
            val rightWidth = itemSubtotalRightPaint.measureText(rightTotal)
            if (leftWidth + rightWidth + 14f <= detailMaxWidth) {
                canvas.drawText(leftExpr, indentX, y, itemDetailPaint)
                canvas.drawText(rightTotal, THERMAL_WIDTH - PAD, y, itemSubtotalRightPaint)
                y += 34f
            } else {
                drawAutoFitText(canvas, leftExpr, indentX, y, itemDetailPaint, detailMaxWidth, 17f)
                y += 30f
                drawAutoFitText(canvas, rightTotal, THERMAL_WIDTH - PAD, y, itemSubtotalRightPaint, detailMaxWidth, 18f)
                y += 34f
            }

            if (idx < merged.lines.lastIndex) {
                canvas.drawLine(PAD, y - 16f, THERMAL_WIDTH - PAD, y - 16f, paints.thinBorder)
                y += 6f
            }
        }

        // Footer starting from TOTAL HARGA + PEMBAYARAN + History Bayar (matching standard Nota Timbang)
        y += 4f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 16f

        y = drawTotalBox(
            canvas = canvas,
            topY = y,
            title = "TOTAL HARGA",
            amountText = Formatters.formatRupiah(merged.grandTotal),
            paints = paints
        )

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            drawKeyValueRow(
                canvas = canvas,
                label = label,
                value = value,
                y = y,
                labelPaint = if (bold) paints.valueBold else paints.label,
                valuePaint = if (bold) paints.monoBigBoldRight else paints.monoRight
            )
            y += 40f
        }

        canvas.drawText("PEMBAYARAN", PAD, y, paints.sectionLeft)
        y += 36f
        drawRow("Status", merged.resolvePaymentStatusLabel(), bold = true)
        if (merged.paymentHistory.isNotEmpty()) {
            y = drawPaymentHistoryLines(canvas, y - 8f, merged.paymentHistory, paints)
            if (merged.totalUnpaid > 0.5) {
                drawRow("Sisa Belum Bayar", Formatters.formatRupiah(merged.totalUnpaid), bold = true)
            }
        } else {
            if (merged.totalSettled > 0.5) {
                drawRow("Potong Saldo", Formatters.formatRupiah(merged.totalSettled))
            }
            if (merged.totalCashPaid > 0.5) {
                drawRow("Bayar Tunai", Formatters.formatRupiah(merged.totalCashPaid))
            }
            if (merged.totalBankPaid > 0.5) {
                drawRow("Bayar Bank", Formatters.formatRupiah(merged.totalBankPaid))
            }
            if (merged.totalUnpaid > 0.5) {
                drawRow("Sisa Belum Bayar", Formatters.formatRupiah(merged.totalUnpaid), bold = true)
            }
        }

        y = drawPartyBalanceFooterBox(canvas, y, partyNetBalance, paints)

        y += 8f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 34f
        drawAutoFitText(canvas, "Terima kasih atas kerja samanya.", THERMAL_WIDTH / 2f, y, paints.footerCenter, usableWidth, 18f)

        val finalHeight = (y + 42f + autoCutterSpacePx).roundToInt().coerceIn(240, bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, THERMAL_WIDTH, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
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
        val settled = tx.settledAmount
        return when {
            tx.unpaidAmount > 0.5 && (paid + settled) > 0.5 -> "SEBAGIAN (UTANG)"
            tx.unpaidAmount > 0.5 -> "BELUM BAYAR (UTANG)"
            settled > 0.5 && paid <= 0.5 -> "LUNAS (POTONG SALDO)"
            settled > 0.5 -> "LUNAS (+POTONG SALDO)"
            tx.cashPaid > 0.5 && tx.bankPaid > 0.5 -> "LUNAS (TUNAI+BANK)"
            tx.bankPaid > 0.5 -> "LUNAS (BANK)"
            else -> "LUNAS (TUNAI)"
        }
    }

    private fun resolveSalePaymentStatus(sale: SalesTransaction): String {
        val received = sale.cashReceived + sale.bankReceived
        val settled = sale.settledAmount
        return when {
            sale.unpaidAmount > 0.5 && (received + settled) > 0.5 -> "SEBAGIAN (PIUTANG)"
            sale.unpaidAmount > 0.5 -> "BELUM BAYAR (PIUTANG)"
            settled > 0.5 && received <= 0.5 -> "LUNAS (POTONG SALDO)"
            settled > 0.5 -> "LUNAS (+POTONG SALDO)"
            sale.cashReceived > 0.5 && sale.bankReceived > 0.5 -> "LUNAS (TUNAI+BANK)"
            sale.bankReceived > 0.5 -> "LUNAS (BANK)"
            else -> "LUNAS (TUNAI)"
        }
    }

    private fun drawAutoFitText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        basePaint: Paint,
        maxWidth: Float,
        minSize: Float = 18f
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

    private fun drawKeyValueRow(
        canvas: Canvas,
        label: String,
        value: String,
        y: Float,
        labelPaint: Paint,
        valuePaint: Paint
    ) {
        val usableWidth = THERMAL_WIDTH - PAD * 2
        val labelWidth = labelPaint.measureText(label)
        val valueWidth = valuePaint.measureText(value)
        val gap = 12f
        if (labelWidth + gap + valueWidth <= usableWidth) {
            canvas.drawText(label, PAD, y, labelPaint)
            canvas.drawText(value, THERMAL_WIDTH - PAD, y, valuePaint)
        } else {
            val maxLabelWidth = (usableWidth * 0.48f).coerceAtLeast(120f)
            val actualLabelWidth = labelWidth.coerceAtMost(maxLabelWidth)
            drawAutoFitText(canvas, label, PAD, y, labelPaint, maxLabelWidth, minSize = 18f)
            val remainingForValue = (usableWidth - actualLabelWidth - gap).coerceAtLeast(120f)
            drawAutoFitText(canvas, value, THERMAL_WIDTH - PAD, y, valuePaint, remainingForValue, minSize = 18f)
        }
    }

    private fun drawTotalBox(
        canvas: Canvas,
        topY: Float,
        title: String,
        amountText: String,
        paints: ThermalPaints
    ): Float {
        val boxHeight = 100f
        val rect = RectF(PAD, topY, THERMAL_WIDTH - PAD, topY + boxHeight)
        canvas.drawRect(rect, paints.thickBorder)
        canvas.drawText(title, PAD + 14f, topY + 34f, paints.sectionLeft)
        drawAutoFitText(
            canvas = canvas,
            text = amountText,
            x = THERMAL_WIDTH - PAD - 14f,
            y = topY + 84f,
            basePaint = paints.totalRight,
            maxWidth = THERMAL_WIDTH - PAD * 2 - 28f,
            minSize = 24f
        )
        return topY + boxHeight + 28f
    }

    private data class ThermalColonRow(
        val label: String,
        val value: String,
        val bold: Boolean = false,
        val drawDividerBefore: Boolean = false
    )

    private fun drawThermalColonRows(
        canvas: Canvas,
        rows: List<ThermalColonRow>,
        startY: Float,
        paints: ThermalPaints,
        rowStep: Float = 45f
    ): Float {
        if (rows.isEmpty()) return startY
        val usableWidth = THERMAL_WIDTH - PAD * 2
        val normalLabelRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 29.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }
        val boldLabelRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val colonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 30.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val valueRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 31f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val maxValWidth = rows.maxOf { valueRight.measureText(it.value) }
        val gapRight = 10f
        val gapLeft = 10f
        val colonX = (THERMAL_WIDTH - PAD - maxValWidth - gapRight)
            .coerceIn(PAD + usableWidth * 0.42f, THERMAL_WIDTH - PAD - 110f)
        val maxLabelWidth = (colonX - gapLeft - PAD).coerceAtLeast(90f)
        val maxValueWidth = (THERMAL_WIDTH - PAD - (colonX + gapRight)).coerceAtLeast(90f)

        var y = startY
        rows.forEach { row ->
            if (row.drawDividerBefore) {
                canvas.drawLine(PAD, y - 16f, THERMAL_WIDTH - PAD, y - 16f, paints.dashedLine)
                y += 18f
            }
            val lp = if (row.bold) boldLabelRight else normalLabelRight
            drawAutoFitText(
                canvas = canvas,
                text = row.label,
                x = colonX - gapLeft,
                y = y,
                basePaint = lp,
                maxWidth = maxLabelWidth,
                minSize = 19f
            )
            canvas.drawText(":", colonX, y, colonPaint)
            drawAutoFitText(
                canvas = canvas,
                text = row.value,
                x = THERMAL_WIDTH - PAD,
                y = y,
                basePaint = valueRight,
                maxWidth = maxValueWidth,
                minSize = 19f
            )
            y += rowStep
        }
        return y
    }

    private fun drawPartyBalanceFooterBox(
        canvas: Canvas,
        startY: Float,
        partyNetBalance: Double?,
        paints: ThermalPaints
    ): Float {
        val footer = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance) ?: return startY
        var y = startY + 6f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 14f
        val boxHeight = 72f
        val rect = RectF(PAD, y, THERMAL_WIDTH - PAD, y + boxHeight)
        canvas.drawRect(rect, paints.thickBorder)
        drawKeyValueRow(
            canvas = canvas,
            label = " ${footer.label} :",
            value = "${Formatters.formatRupiah(footer.amount)} ",
            y = y + 47f,
            labelPaint = paints.valueBold,
            valuePaint = paints.monoBigBoldRight
        )
        return y + boxHeight + 16f
    }

    private fun wrapThermalLines(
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

    private fun drawPaymentHistoryLines(
        canvas: Canvas,
        startY: Float,
        paymentHistory: List<ReceiptPaymentHistoryItem>,
        paints: ThermalPaints
    ): Float {
        if (paymentHistory.isEmpty()) return startY
        var y = startY + 6f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 34f
        canvas.drawText("RIWAYAT PEMBAYARAN", PAD, y, paints.sectionLeft)
        y += 34f
        val usableWidth = THERMAL_WIDTH - PAD * 2
        paymentHistory.forEach { item ->
            val timeStr = Formatters.formatDateTime(item.dateMillis)
            drawAutoFitText(
                canvas = canvas,
                text = timeStr,
                x = PAD,
                y = y,
                basePaint = paints.monoSmall,
                maxWidth = usableWidth,
                minSize = 18f
            )
            y += 30f
            drawKeyValueRow(
                canvas = canvas,
                label = item.label,
                value = Formatters.formatRupiah(item.amount),
                y = y,
                labelPaint = paints.label,
                valuePaint = paints.monoBoldRight
            )
            y += 34f
            if (item.detail.isNotBlank()) {
                val detailLines = wrapThermalLines("Transfer: ${item.detail}", paints.monoSmall, usableWidth - 8f)
                detailLines.forEach { line ->
                    canvas.drawText(line, PAD + 6f, y, paints.monoSmall)
                    y += 28f
                }
                y += 4f
            } else {
                y += 2f
            }
        }
        return y
    }

    fun renderPurchaseThermalBitmap(
        transaction: WeighingTransaction,
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null,
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        val autoCutterSpacePx = autoCutterBottomSpacePx(includeAutoCutterFeed)
        val cols = 2
        val rows = ceil(transaction.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val cellHeight = 52f
        val extraHeaderLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val historyDetailExtra = paymentHistory.count { it.detail.isNotBlank() } * 110
        val historyExtraHeight = if (paymentHistory.isNotEmpty()) {
            90 + paymentHistory.size * 76 + historyDetailExtra
        } else {
            if (transaction.bankTransferDetail.isNotBlank()) 120 else 0
        }
        val balanceExtraHeight = if (ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance) != null) 120 else 0
        val estimatedHeight = (
            480 +
                extraHeaderLines * 36 +
                rows * cellHeight.toInt() +
                980 +
                historyExtraHeight +
                balanceExtraHeight +
                autoCutterSpacePx
            ).coerceAtLeast(1200 + autoCutterSpacePx)

        val bitmap = Bitmap.createBitmap(THERMAL_WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paints = createThermalPaints()
        val usableWidth = THERMAL_WIDTH - PAD * 2
        var y = 48f

        // Header
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        drawAutoFitText(canvas, businessTitle.uppercase(), THERMAL_WIDTH / 2f, y, paints.titleCenter, usableWidth, 24f)
        y += 38f
        if (profile.businessAddress.isNotBlank()) {
            drawAutoFitText(canvas, profile.businessAddress.take(46), THERMAL_WIDTH / 2f, y, paints.subCenter, usableWidth, 18f)
            y += 32f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(canvas, "Telp/WA: ${profile.businessPhone}", THERMAL_WIDTH / 2f, y, paints.subCenter, usableWidth, 18f)
            y += 32f
        }
        y += 6f
        drawAutoFitText(canvas, "NOTA TIMBANG (PEMBELIAN)", THERMAL_WIDTH / 2f, y, paints.sectionCenter, usableWidth, 20f)
        y += 20f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 36f

        // Meta
        fun drawMeta(label: String, value: String) {
            canvas.drawText(label, PAD, y, paints.label)
            drawAutoFitText(
                canvas = canvas,
                text = value,
                x = PAD + 132f,
                y = y,
                basePaint = paints.valueBold,
                maxWidth = THERMAL_WIDTH - PAD - (PAD + 132f),
                minSize = 19f
            )
            y += 38f
        }
        drawMeta("Waktu", Formatters.formatDateTime(transaction.transactionDateMillis))
        drawMeta("Nama", transaction.sellerName.take(30))
        drawMeta("Barang", "${transaction.commodityName} (${transaction.weights.size} ktk)")

        y += 6f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 36f

        // Weighing Grid (2 roomy columns for 58mm readability)
        canvas.drawText("DATA TIMBANGAN (KG)", PAD, y, paints.sectionLeft)
        y += 16f

        val colGap = 10f
        val colWidth = (THERMAL_WIDTH - PAD * 2 - colGap * (cols - 1)) / cols
        for (r in 0 until rows) {
            val top = y + r * cellHeight
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= transaction.weights.size) continue
                val left = PAD + c * (colWidth + colGap)
                val rect = RectF(left, top, left + colWidth, top + cellHeight - 6f)
                canvas.drawRect(rect, paints.thinBorder)

                val boxNo = transaction.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                val wText = Formatters.formatWeightPlain(transaction.weights[idx])
                canvas.drawText("#$boxNo", left + 10f, top + 33f, paints.monoSmall)
                drawAutoFitText(
                    canvas = canvas,
                    text = wText,
                    x = left + colWidth - 10f,
                    y = top + 34f,
                    basePaint = paints.monoBoldRight,
                    maxWidth = colWidth - 96f,
                    minSize = 20f
                )
            }
        }

        y += rows * cellHeight + 18f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 38f

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            drawKeyValueRow(
                canvas = canvas,
                label = label,
                value = value,
                y = y,
                labelPaint = if (bold) paints.valueBold else paints.label,
                valuePaint = if (bold) paints.monoBigBoldRight else paints.monoRight
            )
            y += 40f
        }

        val rounding = CommodityRules.resolveRoundingBreakdown(
            rawSubtotal = transaction.netWeightKg * transaction.pricePerKg,
            finalTotal = transaction.totalPrice
        )
        val totalDeductionKg = transaction.autoSackDeductionKg + transaction.deductionKg
        val manualDedLabel = if (transaction.resolvedDeductionType() == DeductionType.PERCENT) {
            "Potongan (${Formatters.formatWeightPlain(transaction.deductionValue)}%)"
        } else {
            "Potongan (Kg)"
        }
        val purchaseSummaryRows = buildList {
            add(ThermalColonRow("Berat Bruto", Formatters.formatKg(transaction.grossWeightKg), bold = true))
            add(ThermalColonRow("Jumlah Karung", "${transaction.sackCount} karung"))
            if (transaction.autoSackDeductionKg > 0.0) {
                val perSack = Formatters.formatWeightPlain(transaction.sackTarePerSackKg)
                add(ThermalColonRow("Pot. Karung ($perSack kg)", "- ${Formatters.formatKg(transaction.autoSackDeductionKg)}"))
            }
            add(ThermalColonRow(manualDedLabel, "- ${Formatters.formatKg(transaction.deductionKg)}"))
            if (transaction.autoSackDeductionKg > 0.0 && transaction.deductionKg > 0.0) {
                add(ThermalColonRow("Total Potongan", "- ${Formatters.formatKg(totalDeductionKg)}", bold = true))
            }
            add(ThermalColonRow("Berat Netto", Formatters.formatKg(transaction.netWeightKg), bold = true, drawDividerBefore = true))
            add(ThermalColonRow("Harga / Kg", Formatters.formatRupiah(transaction.pricePerKg)))
            if (rounding.hasRounding) {
                add(ThermalColonRow("Subtotal", Formatters.formatRupiah(rounding.rawSubtotal)))
                add(ThermalColonRow("Pembulatan", Formatters.formatSignedRupiah(rounding.roundingAdjustment), bold = true))
            }
        }
        y = drawThermalColonRows(canvas, purchaseSummaryRows, y, paints, rowStep = 45f)

        // Prominent Total Box
        y += 4f
        y = drawTotalBox(
            canvas = canvas,
            topY = y,
            title = if (rounding.hasRounding) "TOTAL AKHIR" else "TOTAL HARGA",
            amountText = Formatters.formatRupiah(transaction.totalPrice),
            paints = paints
        )

        // Payment breakdown
        canvas.drawText("PEMBAYARAN", PAD, y, paints.sectionLeft)
        y += 36f
        drawRow("Status", resolvePurchasePaymentStatus(transaction), bold = true)
        if (paymentHistory.isNotEmpty()) {
            y = drawPaymentHistoryLines(canvas, y - 8f, paymentHistory, paints)
            if (transaction.unpaidAmount > 0.5) {
                drawRow("Sisa Belum Bayar", Formatters.formatRupiah(transaction.unpaidAmount), bold = true)
            }
        } else {
            val nonOffsetSettled = (transaction.settledAmount - transaction.totalOffsetAmount).coerceAtLeast(0.0)
            if (nonOffsetSettled > 0.5) {
                drawRow("Potong Saldo", Formatters.formatRupiah(nonOffsetSettled))
            }
            transaction.noteOffsets.forEach { off ->
                if (off.amount > 0.5) {
                    val lbl = "Potong Nota (${off.counterpartLabel.ifBlank { "Nota Lain" }})"
                    drawRow(lbl.take(36), Formatters.formatRupiah(off.amount))
                }
            }
            if (transaction.cashPaid > 0.5) {
                val cashLabel = if (transaction.cashAccountName.isNotBlank()) {
                    "Tunai (${transaction.cashAccountName})"
                } else {
                    "Kas Tunai"
                }
                drawRow(cashLabel, Formatters.formatRupiah(transaction.cashPaid))
            }
            if (transaction.bankPaid > 0.5) {
                val bankLabel = if (transaction.bankAccountName.isNotBlank()) {
                    "Bank (${transaction.bankAccountName})"
                } else {
                    "Kas Bank"
                }
                drawRow(bankLabel, Formatters.formatRupiah(transaction.bankPaid))
                if (transaction.bankTransferDetail.isNotBlank()) {
                    val detailLines = wrapThermalLines(
                        "Transfer: ${transaction.bankTransferDetail}",
                        paints.monoSmall,
                        usableWidth - 8f
                    )
                    detailLines.forEach { line ->
                        canvas.drawText(line, PAD + 6f, y - 6f, paints.monoSmall)
                        y += 28f
                    }
                    y += 4f
                }
            }
            if (transaction.unpaidAmount > 0.5) {
                drawRow("Sisa Belum Bayar", Formatters.formatRupiah(transaction.unpaidAmount), bold = true)
            }
        }

        y = drawPartyBalanceFooterBox(canvas, y, partyNetBalance, paints)

        y += 8f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 34f
        drawAutoFitText(canvas, "Terima kasih atas kerja samanya.", THERMAL_WIDTH / 2f, y, paints.footerCenter, usableWidth, 18f)

        val finalHeight = (y + 42f + autoCutterSpacePx).roundToInt().coerceAtMost(bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, THERMAL_WIDTH, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    fun renderSaleThermalBitmap(
        sale: SalesTransaction,
        profile: BusinessProfile,
        paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
        partyNetBalance: Double? = null,
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        val autoCutterSpacePx = autoCutterBottomSpacePx(includeAutoCutterFeed)
        val cols = 2
        val hasWeighing = sale.hasWeighingDetails
        val weightRows = if (hasWeighing) {
            ceil(sale.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val cellHeight = 52f
        val extraHeaderLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val historyDetailExtra = paymentHistory.count { it.detail.isNotBlank() } * 110
        val historyExtraHeight = if (paymentHistory.isNotEmpty()) {
            90 + paymentHistory.size * 76 + historyDetailExtra
        } else {
            if (sale.bankTransferDetail.isNotBlank()) 120 else 0
        }
        val balanceExtraHeight = if (ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance) != null) 120 else 0
        val estimatedHeight = (
            1100 +
                extraHeaderLines * 36 +
                (if (hasWeighing) 420 + weightRows * cellHeight.toInt() else 0) +
                historyExtraHeight +
                balanceExtraHeight +
                autoCutterSpacePx
            ).coerceAtLeast(1150 + autoCutterSpacePx)

        val bitmap = Bitmap.createBitmap(THERMAL_WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paints = createThermalPaints()
        val usableWidth = THERMAL_WIDTH - PAD * 2
        var y = 48f

        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        drawAutoFitText(canvas, businessTitle.uppercase(), THERMAL_WIDTH / 2f, y, paints.titleCenter, usableWidth, 24f)
        y += 38f
        if (profile.businessAddress.isNotBlank()) {
            drawAutoFitText(canvas, profile.businessAddress.take(46), THERMAL_WIDTH / 2f, y, paints.subCenter, usableWidth, 18f)
            y += 32f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(canvas, "Telp/WA: ${profile.businessPhone}", THERMAL_WIDTH / 2f, y, paints.subCenter, usableWidth, 18f)
            y += 32f
        }
        y += 6f
        drawAutoFitText(
            canvas,
            if (hasWeighing) "NOTA PENJUALAN (TIMBANGAN)" else "NOTA PENJUALAN",
            THERMAL_WIDTH / 2f,
            y,
            paints.sectionCenter,
            usableWidth,
            20f
        )
        y += 20f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 36f

        fun drawMeta(label: String, value: String) {
            canvas.drawText(label, PAD, y, paints.label)
            drawAutoFitText(
                canvas = canvas,
                text = value,
                x = PAD + 132f,
                y = y,
                basePaint = paints.valueBold,
                maxWidth = THERMAL_WIDTH - PAD - (PAD + 132f),
                minSize = 19f
            )
            y += 38f
        }
        drawMeta("Waktu", Formatters.formatDateTime(sale.saleDateMillis))
        drawMeta("Buyer", sale.buyerName.take(30))
        val barangMeta = if (hasWeighing) {
            "${sale.commodityName} (${sale.weights.size} ktk)"
        } else {
            sale.commodityName
        }
        drawMeta("Barang", barangMeta)

        y += 6f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 36f

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            drawKeyValueRow(
                canvas = canvas,
                label = label,
                value = value,
                y = y,
                labelPaint = if (bold) paints.valueBold else paints.label,
                valuePaint = if (bold) paints.monoBigBoldRight else paints.monoRight
            )
            y += 40f
        }

        if (hasWeighing) {
            canvas.drawText("DATA TIMBANGAN (KG)", PAD, y, paints.sectionLeft)
            y += 16f

            val colGap = 10f
            val colWidth = (THERMAL_WIDTH - PAD * 2 - colGap * (cols - 1)) / cols
            for (r in 0 until weightRows) {
                val top = y + r * cellHeight
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    if (idx >= sale.weights.size) continue
                    val left = PAD + c * (colWidth + colGap)
                    val rect = RectF(left, top, left + colWidth, top + cellHeight - 6f)
                    canvas.drawRect(rect, paints.thinBorder)

                    val boxNo = sale.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                    val wText = Formatters.formatWeightPlain(sale.weights[idx])
                    canvas.drawText("#$boxNo", left + 10f, top + 33f, paints.monoSmall)
                    drawAutoFitText(
                        canvas = canvas,
                        text = wText,
                        x = left + colWidth - 10f,
                        y = top + 34f,
                        basePaint = paints.monoBoldRight,
                        maxWidth = colWidth - 96f,
                        minSize = 20f
                    )
                }
            }

            y += weightRows * cellHeight + 18f
            canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
            y += 38f
        }

        val saleRounding = CommodityRules.resolveRoundingBreakdown(
            rawSubtotal = sale.actualSoldKg * sale.sellPricePerKg,
            finalTotal = sale.totalRevenue
        )
        val saleSummaryRows = buildList {
            if (hasWeighing) {
                add(ThermalColonRow("Berat Bruto", Formatters.formatKg(sale.grossWeightKg), bold = true))
                add(ThermalColonRow("Jumlah Karung", "${sale.sackCount} karung"))
                val totalDedKg = sale.autoSackDeductionKg + sale.deductionKg
                if (sale.autoSackDeductionKg > 0.0) {
                    val perSack = Formatters.formatWeightPlain(sale.sackTarePerSackKg)
                    add(ThermalColonRow("Pot. Karung ($perSack kg)", "- ${Formatters.formatKg(sale.autoSackDeductionKg)}"))
                }
                if (sale.deductionKg > 0.0) {
                    val manualLabel = if (sale.resolvedDeductionType() == DeductionType.PERCENT) {
                        "Potongan (${Formatters.formatWeightPlain(sale.deductionValue)}%)"
                    } else {
                        "Potongan (${Formatters.formatWeightPlain(sale.deductionValue)} kg)"
                    }
                    add(ThermalColonRow(manualLabel, "- ${Formatters.formatKg(sale.deductionKg)}"))
                }
                if (totalDedKg > 0.0) {
                    add(ThermalColonRow("Total Potongan", "- ${Formatters.formatKg(totalDedKg)}", bold = true))
                }
            }
            add(
                ThermalColonRow(
                    label = if (hasWeighing) "Berat Netto (Jual)" else "Berat Jual",
                    value = Formatters.formatKg(sale.actualSoldKg),
                    bold = true,
                    drawDividerBefore = hasWeighing
                )
            )
            add(ThermalColonRow("Harga / Kg", Formatters.formatRupiah(sale.sellPricePerKg)))
            if (saleRounding.hasRounding) {
                add(ThermalColonRow("Subtotal", Formatters.formatRupiah(saleRounding.rawSubtotal)))
                add(ThermalColonRow("Pembulatan", Formatters.formatSignedRupiah(saleRounding.roundingAdjustment), bold = true))
            }
        }
        y = drawThermalColonRows(canvas, saleSummaryRows, y, paints, rowStep = 45f)

        y += 6f
        y = drawTotalBox(
            canvas = canvas,
            topY = y,
            title = if (saleRounding.hasRounding) "TOTAL AKHIR" else "TOTAL HARGA",
            amountText = Formatters.formatRupiah(sale.totalRevenue),
            paints = paints
        )

        canvas.drawText("PEMBAYARAN", PAD, y, paints.sectionLeft)
        y += 36f
        drawRow("Status", resolveSalePaymentStatus(sale), bold = true)
        if (paymentHistory.isNotEmpty()) {
            y = drawPaymentHistoryLines(canvas, y - 8f, paymentHistory, paints)
            if (sale.unpaidAmount > 0.5) {
                drawRow("Sisa Belum Bayar", Formatters.formatRupiah(sale.unpaidAmount), bold = true)
            }
        } else {
            val nonOffsetSettled = (sale.settledAmount - sale.totalOffsetAmount).coerceAtLeast(0.0)
            if (nonOffsetSettled > 0.5) {
                drawRow("Potong Saldo", Formatters.formatRupiah(nonOffsetSettled))
            }
            sale.noteOffsets.forEach { off ->
                if (off.amount > 0.5) {
                    val lbl = "Potong Nota (${off.counterpartLabel.ifBlank { "Nota Lain" }})"
                    drawRow(lbl.take(36), Formatters.formatRupiah(off.amount))
                }
            }
            if (sale.cashReceived > 0.5) {
                val cashLabel = if (sale.cashAccountName.isNotBlank()) {
                    "Tunai (${sale.cashAccountName})"
                } else {
                    "Kas Tunai"
                }
                drawRow(cashLabel, Formatters.formatRupiah(sale.cashReceived))
            }
            if (sale.bankReceived > 0.5) {
                val bankLabel = if (sale.bankAccountName.isNotBlank()) {
                    "Bank (${sale.bankAccountName})"
                } else {
                    "Kas Bank"
                }
                drawRow(bankLabel, Formatters.formatRupiah(sale.bankReceived))
                if (sale.bankTransferDetail.isNotBlank()) {
                    val detailLines = wrapThermalLines(
                        "Transfer: ${sale.bankTransferDetail}",
                        paints.monoSmall,
                        usableWidth - 8f
                    )
                    detailLines.forEach { line ->
                        canvas.drawText(line, PAD + 6f, y - 6f, paints.monoSmall)
                        y += 28f
                    }
                    y += 4f
                }
            }
            if (sale.unpaidAmount > 0.5) {
                drawRow("Sisa Belum Bayar", Formatters.formatRupiah(sale.unpaidAmount), bold = true)
            }
        }

        y = drawPartyBalanceFooterBox(canvas, y, partyNetBalance, paints)

        y += 8f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 34f
        drawAutoFitText(canvas, "Terima kasih atas kerja samanya.", THERMAL_WIDTH / 2f, y, paints.footerCenter, usableWidth, 18f)

        val finalHeight = (y + 42f + autoCutterSpacePx).roundToInt().coerceAtMost(bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, THERMAL_WIDTH, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    /**
     * Renders either:
     * - Bukti Bayar / Bukti Terima Nota (with compact miniature duplicate note cards) if linked to notes, OR
     * - Tanda Kirim / Tanda Terima (Remittance Advice) if standalone (panjar/kasbon/titipan).
     */
    fun renderFinancialReceiptThermalBitmap(
        entry: DebtLedgerEntry,
        profile: BusinessProfile,
        linkedNotes: List<LinkedNoteAllocationDetail> = emptyList(),
        partyNetBalance: Double? = null,
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        val autoCutterSpacePx = autoCutterBottomSpacePx(includeAutoCutterFeed)
        val isBayar = entry.resolvedEntryType().isBayar
        val hasLinked = linkedNotes.isNotEmpty()
        val extraHeaderLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val transferExtraHeight = if (entry.bankTransferDetail.isNotBlank()) 120 else 0
        val linkedHeight = if (hasLinked) 110 + linkedNotes.size * 270 else 0
        val balanceExtraHeight = if (ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance) != null) 120 else 0
        val estimatedHeight = (
            880 + extraHeaderLines * 36 + transferExtraHeight + linkedHeight + balanceExtraHeight + autoCutterSpacePx
            ).coerceAtLeast(980 + autoCutterSpacePx)

        val bitmap = Bitmap.createBitmap(THERMAL_WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paints = createThermalPaints()
        val usableWidth = THERMAL_WIDTH - PAD * 2
        var y = 48f

        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        drawAutoFitText(canvas, businessTitle.uppercase(), THERMAL_WIDTH / 2f, y, paints.titleCenter, usableWidth, 24f)
        y += 38f
        if (profile.businessAddress.isNotBlank()) {
            drawAutoFitText(canvas, profile.businessAddress.take(46), THERMAL_WIDTH / 2f, y, paints.subCenter, usableWidth, 18f)
            y += 32f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(canvas, "Telp/WA: ${profile.businessPhone}", THERMAL_WIDTH / 2f, y, paints.subCenter, usableWidth, 18f)
            y += 32f
        }
        y += 6f
        val docTitle = when {
            hasLinked && isBayar -> "BUKTI PEMBAYARAN NOTA"
            hasLinked && !isBayar -> "BUKTI PENERIMAAN NOTA"
            isBayar -> "TANDA KIRIM / BAYAR"
            else -> "TANDA TERIMA"
        }
        drawAutoFitText(canvas, docTitle, THERMAL_WIDTH / 2f, y, paints.sectionCenter, usableWidth, 20f)
        y += 20f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 36f

        fun drawMeta(label: String, value: String) {
            canvas.drawText(label, PAD, y, paints.label)
            drawAutoFitText(
                canvas = canvas,
                text = value,
                x = PAD + 148f,
                y = y,
                basePaint = paints.valueBold,
                maxWidth = THERMAL_WIDTH - PAD - (PAD + 148f),
                minSize = 19f
            )
            y += 38f
        }

        drawMeta("Waktu", Formatters.formatDateTime(entry.entryDateMillis))
        drawMeta(if (isBayar) "Kepada" else "Dari", entry.contactName.take(30))
        drawMeta("Jenis", if (isBayar) "Bayar (Uang Keluar)" else "Terima (Uang Masuk)")
        drawMeta("Metode", entry.accountName.ifBlank { entry.resolvedPaymentMethod().label })
        if (entry.bankTransferDetail.isNotBlank()) {
            val detailLines = wrapThermalLines("Transfer: ${entry.bankTransferDetail}", paints.monoSmall, usableWidth)
            detailLines.forEach { line ->
                canvas.drawText(line, PAD, y, paints.monoSmall)
                y += 28f
            }
            y += 6f
        }
        if (entry.note.isNotBlank()) {
            drawMeta("Ket.", entry.note.take(36))
        }

        y += 6f
        y = drawTotalBox(
            canvas = canvas,
            topY = y,
            title = if (isBayar) "NOMINAL DIBAYARKAN" else "NOMINAL DITERIMA",
            amountText = Formatters.formatRupiah(entry.amount),
            paints = paints
        )

        if (hasLinked) {
            val datesJoined = linkedNotes.joinToString(", ") {
                Formatters.formatDateShort(it.summary.dateMillis)
            }
            val explanation = if (isBayar) {
                "Pembayaran untuk nota tgl $datesJoined"
            } else {
                "Penerimaan untuk nota tgl $datesJoined"
            }
            drawAutoFitText(canvas, explanation, PAD, y, paints.valueBold, usableWidth, 19f)
            y += 32f
            canvas.drawText("RINGKASAN NOTA TERTAUT", PAD, y, paints.sectionLeft)
            y += 16f

            linkedNotes.forEach { detail ->
                val note = detail.summary
                val cardTop = y
                val cardHeight = 228f
                val cardRect = RectF(PAD, cardTop, THERMAL_WIDTH - PAD, cardTop + cardHeight)
                canvas.drawRect(cardRect, paints.thinBorder)

                var cy = cardTop + 32f
                val innerLeft = PAD + 12f
                val innerRight = THERMAL_WIDTH - PAD - 12f
                val innerWidth = innerRight - innerLeft

                fun drawMiniRow(lbl: String, v: String, bold: Boolean = false) {
                    val lp = if (bold) paints.monoSmall else paints.monoSmall
                    val vp = if (bold) paints.monoBoldRight else paints.monoRight
                    canvas.drawText(lbl, innerLeft, cy, lp)
                    drawAutoFitText(canvas, v, innerRight, cy, vp, innerWidth * 0.62f, 18f)
                    cy += 32f
                }

                val headerKind = if (note.isPurchase) "NOTA TIMBANG" else "NOTA PENJUALAN"
                drawAutoFitText(
                    canvas,
                    "$headerKind • ${Formatters.formatDateTime(note.dateMillis)}",
                    innerLeft,
                    cy,
                    paints.monoSmall,
                    innerWidth,
                    18f
                )
                cy += 32f
                drawMiniRow("Barang", note.commodityName.take(24))
                drawMiniRow("Netto", Formatters.formatKg(note.netWeightKg))
                drawMiniRow("Harga/Kg", Formatters.formatRupiah(note.pricePerKg))
                drawMiniRow("Total Nota", Formatters.formatRupiah(note.totalAmount), bold = true)
                drawMiniRow("Dialokasikan", Formatters.formatRupiah(detail.allocatedAmount), bold = true)
                drawMiniRow("Status Nota", note.statusLabel)

                y = cardTop + cardHeight + 16f
            }
        } else {
            val purposeText = if (isBayar) {
                "Bukti pengiriman dana (panjar / kasbon / non-nota)."
            } else {
                "Bukti penerimaan dana (titipan / pelunasan umum)."
            }
            drawAutoFitText(canvas, purposeText, PAD, y, paints.label, usableWidth, 19f)
            y += 32f
        }

        y = drawPartyBalanceFooterBox(canvas, y, partyNetBalance, paints)

        y += 8f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 34f
        drawAutoFitText(canvas, "Simpan sebagai bukti transaksi yang sah.", THERMAL_WIDTH / 2f, y, paints.footerCenter, usableWidth, 18f)

        val finalHeight = (y + 42f + autoCutterSpacePx).roundToInt().coerceAtMost(bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, THERMAL_WIDTH, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    /**
     * Renders a weighing-only thermal slip for Staff Timbang 300 drafts (no price, no payment, no manual deduction).
     */
    fun renderDraftThermalBitmap(
        draft: WeighingDraft,
        profile: BusinessProfile,
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        val autoCutterSpacePx = autoCutterBottomSpacePx(includeAutoCutterFeed)
        val cols = 2
        val rows = ceil(draft.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val cellHeight = 52f
        val extraHeaderLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0) +
            (if (draft.note.isNotBlank()) 1 else 0)
        val estimatedHeight = (
            520 +
                extraHeaderLines * 36 +
                rows * cellHeight.toInt() +
                660 +
                autoCutterSpacePx
            ).coerceAtLeast(1000 + autoCutterSpacePx)

        val bitmap = Bitmap.createBitmap(THERMAL_WIDTH, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paints = createThermalPaints()
        val usableWidth = THERMAL_WIDTH - PAD * 2
        var y = 48f

        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        drawAutoFitText(canvas, businessTitle.uppercase(), THERMAL_WIDTH / 2f, y, paints.titleCenter, usableWidth, 24f)
        y += 38f
        if (profile.businessAddress.isNotBlank()) {
            drawAutoFitText(canvas, profile.businessAddress.take(46), THERMAL_WIDTH / 2f, y, paints.subCenter, usableWidth, 18f)
            y += 32f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(canvas, "Telp/WA: ${profile.businessPhone}", THERMAL_WIDTH / 2f, y, paints.subCenter, usableWidth, 18f)
            y += 32f
        }
        y += 6f
        val slipHeader = if (draft.resolvedDraftKind() == StaffDraftKind.NOTA_30) {
            "SLIP TIMBANG SEMENTARA (30)"
        } else {
            "SLIP TIMBANG SEMENTARA (300)"
        }
        drawAutoFitText(canvas, slipHeader, THERMAL_WIDTH / 2f, y, paints.sectionCenter, usableWidth, 20f)
        y += 20f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 36f

        fun drawMeta(label: String, value: String) {
            canvas.drawText(label, PAD, y, paints.label)
            drawAutoFitText(
                canvas = canvas,
                text = value,
                x = PAD + 132f,
                y = y,
                basePaint = paints.valueBold,
                maxWidth = THERMAL_WIDTH - PAD - (PAD + 132f),
                minSize = 19f
            )
            y += 38f
        }
        drawMeta("Waktu", Formatters.formatDateTime(draft.weighingDateMillis))
        drawMeta("Nama", draft.partyName.take(30))
        drawMeta("Barang", "${draft.commodityName} (${draft.weights.size} ktk)")
        if (draft.note.isNotBlank()) {
            drawMeta("Catatan", draft.note.take(34))
        }

        y += 6f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 36f

        canvas.drawText("DATA TIMBANGAN (KG)", PAD, y, paints.sectionLeft)
        y += 16f

        val colGap = 10f
        val colWidth = (THERMAL_WIDTH - PAD * 2 - colGap * (cols - 1)) / cols
        for (r in 0 until rows) {
            val top = y + r * cellHeight
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= draft.weights.size) continue
                val left = PAD + c * (colWidth + colGap)
                val rect = RectF(left, top, left + colWidth, top + cellHeight - 6f)
                canvas.drawRect(rect, paints.thinBorder)

                val boxNo = draft.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                val wText = Formatters.formatWeightPlain(draft.weights[idx])
                canvas.drawText("#$boxNo", left + 10f, top + 33f, paints.monoSmall)
                drawAutoFitText(
                    canvas = canvas,
                    text = wText,
                    x = left + colWidth - 10f,
                    y = top + 34f,
                    basePaint = paints.monoBoldRight,
                    maxWidth = colWidth - 96f,
                    minSize = 20f
                )
            }
        }

        y += rows * cellHeight + 18f
        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.dashedLine)
        y += 38f

        val draftRows = buildList {
            add(ThermalColonRow("Berat Bruto", Formatters.formatKg(draft.grossWeightKg), bold = true))
            add(ThermalColonRow("Jumlah Karung", "${draft.sackCount} karung"))
            if (draft.autoSackDeductionKg > 0.0) {
                val perSack = Formatters.formatWeightPlain(draft.sackTarePerSackKg)
                add(ThermalColonRow("Pot. Karung ($perSack kg)", "- ${Formatters.formatKg(draft.autoSackDeductionKg)}"))
            }
        }
        y = drawThermalColonRows(canvas, draftRows, y, paints, rowStep = 45f)

        y += 6f
        y = drawTotalBox(
            canvas = canvas,
            topY = y,
            title = if (draft.autoSackDeductionKg > 0.0) "NETTO PASCA KARUNG" else "TOTAL TIMBANGAN",
            amountText = Formatters.formatKg(draft.netAfterSackKg),
            paints = paints
        )

        canvas.drawLine(PAD, y, THERMAL_WIDTH - PAD, y, paints.solidLine)
        y += 34f
        drawAutoFitText(canvas, "* Catatan timbangan sementara (Draf).", THERMAL_WIDTH / 2f, y, paints.footerCenter, usableWidth, 18f)
        y += 30f
        drawAutoFitText(canvas, "Potongan lanjutan & harga diisi Admin.", THERMAL_WIDTH / 2f, y, paints.footerCenter, usableWidth, 18f)

        val finalHeight = (y + 42f + autoCutterSpacePx).roundToInt().coerceAtMost(bitmap.height)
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
            textSize = 38f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        },
        subCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        },
        sectionCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 29f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        },
        sectionLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        },
        label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        },
        valueBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        },
        monoSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 23f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        },
        monoRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 27f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        },
        monoBoldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 29f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        },
        monoBigBoldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 29f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        },
        totalRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 40f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        },
        footerCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        },
        solidLine = Paint().apply {
            color = Color.BLACK
            strokeWidth = 3.5f
            style = Paint.Style.STROKE
        },
        dashedLine = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
        },
        thinBorder = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
            style = Paint.Style.STROKE
        },
        thickBorder = Paint().apply {
            color = Color.BLACK
            strokeWidth = 4f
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
            val margin = 4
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
