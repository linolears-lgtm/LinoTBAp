package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.BusinessProfile
import com.example.data.model.DeliveryNote
import com.example.data.model.StoreSale
import com.example.domain.Formatters
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ThermalPaperWidth(val label: String, val widthPx: Int, val charsPerLine: Int) {
    MM_58("58mm", 384, 28),
    MM_80("80mm", 576, 36)
}

enum class StorePrintStyle(val label: String) {
    GRAPHIC_CARD("Kartu Bersih"),
    THERMAL_BW("Thermal BW")
}

/**
 * Dual-format POS receipt & Delivery Note (Surat Jalan) renderer and multi-channel print/share dispatcher:
 * - [StorePrintStyle.GRAPHIC_CARD]: Clean structured card format inspired by Hasil Bumi receipts
 * - [StorePrintStyle.THERMAL_BW]: Pure Monochrome (#FFFFFF paper, #000000 ink) 58mm / 80mm thermal format
 * Both formats support optional custom extra notes and append 4 character-lines of pure white bottom
 * feed space to accommodate auto-cutter thermal printers.
 */
object StoreThermalPrinter {

    /** Number of empty character-lines appended at the bottom for auto-cutter thermal printers. */
    const val AUTO_CUTTER_FEED_LINES = 5

    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID"))

    fun mergeNotes(savedNote: String, customExtraNote: String): String {
        val a = savedNote.trim()
        val b = customExtraNote.trim()
        return when {
            a.isEmpty() && b.isEmpty() -> ""
            a.isEmpty() -> b
            b.isEmpty() -> a
            a.equals(b, ignoreCase = true) -> a
            else -> "$a\n$b"
        }
    }

    fun renderStoreSaleBitmap(
        sale: StoreSale,
        profile: BusinessProfile,
        paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM_80,
        style: StorePrintStyle = StorePrintStyle.GRAPHIC_CARD,
        customExtraNote: String = "",
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        return when (style) {
            StorePrintStyle.GRAPHIC_CARD -> renderStoreSaleCardBitmap(sale, profile, customExtraNote, includeAutoCutterFeed)
            StorePrintStyle.THERMAL_BW -> {
                val lines = buildStoreSaleTextLines(sale, profile, paperWidth.charsPerLine, customExtraNote, includeAutoCutterFeed)
                renderMonochromeMonospaceBitmap(lines, paperWidth)
            }
        }
    }

    /**
     * Renders a Delivery Note (Surat Jalan) with STRICTLY ZERO PRICES or financial totals.
     */
    fun renderDeliveryNoteBitmap(
        note: DeliveryNote,
        profile: BusinessProfile,
        paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM_80,
        style: StorePrintStyle = StorePrintStyle.GRAPHIC_CARD,
        customExtraNote: String = "",
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        return when (style) {
            StorePrintStyle.GRAPHIC_CARD -> renderDeliveryNoteCardBitmap(note, profile, customExtraNote, includeAutoCutterFeed)
            StorePrintStyle.THERMAL_BW -> {
                val lines = buildDeliveryNoteTextLines(note, profile, paperWidth.charsPerLine, customExtraNote, includeAutoCutterFeed)
                renderMonochromeMonospaceBitmap(lines, paperWidth)
            }
        }
    }

    fun buildStoreSaleTextLines(
        sale: StoreSale,
        profile: BusinessProfile,
        widthChars: Int = ThermalPaperWidth.MM_58.charsPerLine,
        customExtraNote: String = "",
        includeAutoCutterFeed: Boolean = true
    ): List<String> {
        val w = widthChars.coerceIn(24, 48)
        val sep = "=".repeat(w)
        val dash = "-".repeat(w)
        val out = mutableListOf<String>()

        val bizName = profile.businessName.ifBlank { "BUKU BESAR JUAL BELI" }.uppercase(Locale("id", "ID"))
        out += wrapCenter(bizName, w)
        if (profile.businessAddress.isNotBlank()) out += wrapCenter(profile.businessAddress, w)
        if (profile.businessPhone.isNotBlank()) out += wrapCenter("HP: ${profile.businessPhone}", w)
        out += sep
        out += wrapCenter("INVOICE PENJUALAN TOKO", w)
        out += dash
        out += wrapKeyVal("No   : ", sale.orderNumber.ifBlank { "-" }, w)
        out += wrapKeyVal("Tgl  : ", dateTimeFormat.format(Date(sale.saleDateMillis)), w)
        out += wrapKeyVal("Plgn : ", sale.customerName, w)
        if (sale.customerAddress.isNotBlank()) {
            out += wrapKeyVal("Almt : ", sale.customerAddress, w)
        }
        if (sale.customerPhone.isNotBlank()) {
            out += wrapKeyVal("Telp : ", sale.customerPhone, w)
        }
        if (sale.createdByName.isNotBlank()) {
            out += wrapKeyVal("Kasir: ", sale.createdByName, w)
        }
        if (sale.isPending) {
            out += wrapCenter("[ MENUNGGU REVIEW ADMIN ]", w)
        }
        if (sale.deferredDelivery) {
            out += wrapCenter("[ TUNDA ANTAR / D/O ]", w)
        }
        out += dash

        sale.items.forEachIndexed { index, item ->
            out += wrapText("${index + 1}. ${item.productName}", w)
            val qtyStr = "${formatQty(item.qty)} ${item.unit} x ${Formatters.formatRupiah(item.unitPrice)}"
            val subStr = Formatters.formatRupiah(item.subtotal)
            if (qtyStr.length + 1 + subStr.length <= w) {
                out += leftRight(qtyStr, subStr, w)
            } else {
                out += wrapKeyVal("  ", qtyStr, w)
                out += leftRight("", subStr, w)
            }
        }

        out += dash
        if (abs(sale.roundingAdjustment) >= 0.5) {
            val rawSub = if (sale.subtotalBeforeRounding > 0.5) sale.subtotalBeforeRounding else (sale.totalAmount - sale.roundingAdjustment)
            out += leftRight("Subtotal", Formatters.formatRupiah(rawSub), w)
            out += leftRight("Pembulatan", Formatters.formatSignedRupiah(sale.roundingAdjustment), w)
        }
        out += leftRight("TOTAL TAGIHAN", Formatters.formatRupiah(sale.totalAmount), w)
        if (sale.paymentAllocations.isNotEmpty()) {
            sale.paymentAllocations.forEach { alloc ->
                if (alloc.amount > 0.5) {
                    val label = alloc.accountName.ifBlank { if (alloc.isBank) "Transfer Bank" else "Tunai" }
                    out += leftRight(label, Formatters.formatRupiah(alloc.amount), w)
                }
            }
        } else {
            if (sale.cashReceived > 0.0) {
                val cashLabel = if (sale.cashAccountName.isNotBlank()) "Tunai (${sale.cashAccountName})" else "Tunai"
                out += leftRight(cashLabel, Formatters.formatRupiah(sale.cashReceived), w)
            }
            if (sale.bankReceived > 0.0) {
                val bankLabel = if (sale.bankAccountName.isNotBlank()) "Transfer (${sale.bankAccountName})" else "Transfer Bank"
                out += leftRight(bankLabel, Formatters.formatRupiah(sale.bankReceived), w)
            }
        }
        if (sale.cashTendered > 0.5) {
            out += leftRight("Uang Diterima", Formatters.formatRupiah(sale.cashTendered), w)
            out += leftRight("Kembalian", Formatters.formatRupiah(sale.cashChange), w)
        }
        if (sale.bankTransferDetail.isNotBlank()) {
            out += wrapText(sale.bankTransferDetail, w)
        }
        if (sale.noteOffsets.isNotEmpty()) {
            sale.noteOffsets.forEach { off ->
                if (off.amount > 0.5) {
                    out += leftRight("Potong Nota", Formatters.formatRupiah(off.amount), w)
                    val ref = off.counterpartLabel.ifBlank { "Nota Lain" }
                    out += wrapKeyVal("  Ref: ", ref, w)
                }
            }
        }
        val otherSettled = (sale.settledAmount - sale.totalOffsetAmount).coerceAtLeast(0.0)
        if (otherSettled > 0.5) {
            out += leftRight("Pelunasan Susulan", Formatters.formatRupiah(otherSettled), w)
        }
        if (sale.unpaidAmount > 0.5) {
            out += leftRight("SISA PIUTANG", Formatters.formatRupiah(sale.unpaidAmount), w)
        } else {
            out += centerText("*** LUNAS ***", w)
        }
        val mergedNote = mergeNotes(sale.note, customExtraNote)
        if (mergedNote.isNotBlank()) {
            out += dash
            mergedNote.lines().forEachIndexed { i, ln ->
                if (ln.isNotBlank()) {
                    out += wrapKeyVal(if (i == 0) "Cat  : " else "       ", ln, w)
                }
            }
        }
        out += sep
        out += wrapCenter("Terima Kasih Atas Kepercayaan Anda", w)
        // 5 character-lines of blank feed space for auto-cutter thermal printers
        if (includeAutoCutterFeed) {
            repeat(AUTO_CUTTER_FEED_LINES) { out += "" }
        }
        return out
    }

    /**
     * Delivery Note (Surat Jalan / Nota Antaran) text layout — strictly NO prices or amounts.
     */
    fun buildDeliveryNoteTextLines(
        note: DeliveryNote,
        profile: BusinessProfile,
        widthChars: Int = ThermalPaperWidth.MM_58.charsPerLine,
        customExtraNote: String = "",
        includeAutoCutterFeed: Boolean = true
    ): List<String> {
        val w = widthChars.coerceIn(24, 48)
        val sep = "=".repeat(w)
        val dash = "-".repeat(w)
        val out = mutableListOf<String>()

        val bizName = profile.businessName.ifBlank { "BUKU BESAR JUAL BELI" }.uppercase(Locale("id", "ID"))
        out += wrapCenter(bizName, w)
        if (profile.businessAddress.isNotBlank()) out += wrapCenter(profile.businessAddress, w)
        if (profile.businessPhone.isNotBlank()) out += wrapCenter("HP: ${profile.businessPhone}", w)
        out += sep
        out += wrapCenter(
            if (note.deferredDeliveryOrder) "NOTA ANTARAN D/O" else "NOTA ANTARAN / SURAT JALAN",
            w
        )
        if (note.partialDelivery) {
            out += wrapCenter("( PENGIRIMAN PARSIAL )", w)
        }
        out += dash
        out += wrapKeyVal("No SJ : ", note.deliveryNumber.ifBlank { "-" }, w)
        out += wrapKeyVal("Tgl   : ", dateTimeFormat.format(Date(note.deliveryDateMillis)), w)
        out += wrapKeyVal("Plgn  : ", note.customerName, w)
        out += wrapKeyVal("Penerima: ", note.recipientName.ifBlank { note.customerName }, w)
        out += wrapKeyVal("Alamat: ", note.destinationAddress, w)
        if (note.recipientPhone.isNotBlank()) {
            out += wrapKeyVal("Kontak: ", note.recipientPhone, w)
        }
        out += dash
        out += leftRight("NAMA BARANG", "QTY KIRIM", w)
        out += dash

        note.items.forEachIndexed { idx, item ->
            val nameText = "${idx + 1}. ${item.productName}"
            val qtyText = "${formatQty(item.deliveredQty)} ${item.unit}"
            if (nameText.length + 1 + qtyText.length <= w) {
                out += leftRight(nameText, qtyText, w)
            } else {
                out += wrapText(nameText, w)
                out += leftRight("", qtyText, w)
            }
            if (note.partialDelivery && item.orderedQty > item.deliveredQty) {
                out += wrapKeyVal("   ", "(Order: ${formatQty(item.orderedQty)} ${item.unit})", w)
            }
        }

        val mergedNote = mergeNotes(note.note, customExtraNote)
        if (mergedNote.isNotBlank()) {
            out += dash
            mergedNote.lines().forEachIndexed { i, ln ->
                if (ln.isNotBlank()) {
                    out += wrapKeyVal(if (i == 0) "Cat   : " else "        ", ln, w)
                }
            }
        }
        out += dash
        out += centerText("Penerima Barang", w)
        out += ""
        out += ""
        out += centerText("(................)", w)
        out += sep
        out += wrapCenter("Mohon periksa barang saat diterima", w)
        // 5 character-lines of blank feed space for auto-cutter thermal printers
        if (includeAutoCutterFeed) {
            repeat(AUTO_CUTTER_FEED_LINES) { out += "" }
        }
        return out
    }

    private fun drawAutoFitText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        basePaint: Paint,
        maxWidth: Float,
        minSize: Float = 17f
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

    private fun wrapTextByWidth(
        text: String,
        paint: Paint,
        maxWidth: Float
    ): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        if (maxWidth <= 24f || paint.measureText(clean) <= maxWidth) return listOf(clean)

        val words = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = ""

        fun flushWord(word: String) {
            if (paint.measureText(word) <= maxWidth) {
                current = word
                return
            }
            var chunk = ""
            for (ch in word) {
                val cand = chunk + ch
                if (chunk.isNotEmpty() && paint.measureText(cand) > maxWidth) {
                    lines += chunk
                    chunk = ch.toString()
                } else {
                    chunk = cand
                }
            }
            current = chunk
        }

        for (word in words) {
            if (current.isEmpty()) {
                flushWord(word)
            } else {
                val candidate = "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    lines += current
                    flushWord(word)
                }
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines
    }

    private fun drawCardKeyValueRow(
        canvas: Canvas,
        label: String,
        value: String,
        xLeft: Float,
        xRight: Float,
        y: Float,
        labelPaint: Paint,
        valueRightPaint: Paint,
        minGap: Float = 14f,
        minLabelSize: Float = 17f,
        minValueSize: Float = 18f
    ) {
        val usable = (xRight - xLeft).coerceAtLeast(80f)
        val labelW = labelPaint.measureText(label)
        val valueW = valueRightPaint.measureText(value)
        if (labelW + minGap + valueW <= usable) {
            canvas.drawText(label, xLeft, y, labelPaint)
            canvas.drawText(value, xRight, y, valueRightPaint)
            return
        }
        val maxLabelW = (usable * 0.44f).coerceAtLeast(100f)
        val effectiveLabelW = labelW.coerceAtMost(maxLabelW)
        drawAutoFitText(canvas, label, xLeft, y, labelPaint, maxLabelW, minLabelSize)
        val remainingValueW = (usable - effectiveLabelW - minGap).coerceAtLeast(110f)
        drawAutoFitText(canvas, value, xRight, y, valueRightPaint, remainingValueW, minValueSize)
    }

    /**
     * Compact, proportional graphic card renderer for Invoice Penjualan Toko (576px native thermal width)
     * preserving the Navy/Sky card theme with enlarged legible typography and 4 lines of pure white
     * bottom feed space for auto-cutter printers.
     */
    private fun renderStoreSaleCardBitmap(
        sale: StoreSale,
        profile: BusinessProfile,
        customExtraNote: String,
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        val width = 576
        val outerInset = 6f
        val pad = 16f
        val usableWidth = width - pad * 2f
        val autoCutterSpacePx = if (includeAutoCutterFeed) (32f * AUTO_CUTTER_FEED_LINES).roundToInt() else 0

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0F2FE")
            textSize = 20.5f
            typeface = Typeface.SANS_SERIF
            textAlign = Paint.Align.CENTER
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0C4A6E")
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 22.5f
            typeface = Typeface.SANS_SERIF
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 23.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valueRightPaint = Paint(valuePaint).apply { textAlign = Paint.Align.RIGHT }
        val itemSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 21.5f
            typeface = Typeface.SANS_SERIF
        }
        val itemSubRightPaint = Paint(itemSubPaint).apply { textAlign = Paint.Align.RIGHT }
        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0C4A6E")
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val totalValPaint = Paint(totalLabelPaint).apply {
            textSize = 29.5f
            textAlign = Paint.Align.RIGHT
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 19.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.SANS_SERIF
        }

        val bizName = profile.businessName.ifBlank { "BUKU BESAR JUAL BELI" }.uppercase(Locale("id", "ID"))
        val bizAddrLines = if (profile.businessAddress.isNotBlank()) {
            wrapTextByWidth(profile.businessAddress, headerSubPaint, usableWidth - 12f)
        } else emptyList()
        val custAddrLines = if (sale.customerAddress.isNotBlank()) {
            wrapTextByWidth(sale.customerAddress, itemSubPaint, usableWidth * 0.68f)
        } else emptyList()
        val transferLines = if (sale.bankTransferDetail.isNotBlank()) {
            wrapTextByWidth(sale.bankTransferDetail, itemSubPaint, usableWidth - 12f)
        } else emptyList()
        val mergedNote = mergeNotes(sale.note, customExtraNote)
        val noteLines = if (mergedNote.isNotBlank()) {
            mergedNote.lines().flatMap { ln ->
                if (ln.isBlank()) emptyList() else wrapTextByWidth(ln, itemSubPaint, usableWidth - 24f)
            }
        } else emptyList()

        val payRowsCount = if (sale.paymentAllocations.isNotEmpty()) {
            sale.paymentAllocations.count { it.amount > 0.5 }
        } else {
            (if (sale.cashReceived > 0.0) 1 else 0) + (if (sale.bankReceived > 0.0) 1 else 0)
        }

        val estimatedBufferHeight = (
            650 +
                bizAddrLines.size * 34 +
                custAddrLines.size * 34 +
                sale.items.size * 145 +
                payRowsCount * 42 +
                sale.noteOffsets.size * 72 +
                (if (sale.deferredDelivery) 52 else 0) +
                transferLines.size * 34 +
                noteLines.size * 36 +
                autoCutterSpacePx +
                260
            ).coerceAtLeast(800)

        val bitmap = Bitmap.createBitmap(width, estimatedBufferHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        // Header Banner (Navy #0C4A6E + Sky Accent #0284C7)
        val headerHeight = 52f +
            (bizAddrLines.size * 26f) +
            (if (profile.businessPhone.isNotBlank()) 26f else 0f) +
            50f
        val headerRect = RectF(outerInset, outerInset, width - outerInset, outerInset + headerHeight)
        val headerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0C4A6E") }
        canvas.drawRoundRect(headerRect, 14f, 14f, headerFillPaint)
        canvas.drawRect(
            outerInset,
            outerInset + headerHeight - 14f,
            width - outerInset,
            outerInset + headerHeight,
            headerFillPaint
        )
        canvas.drawRect(
            outerInset,
            outerInset + headerHeight,
            width - outerInset,
            outerInset + headerHeight + 5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0284C7") }
        )

        var y = outerInset + 39f
        drawAutoFitText(canvas, bizName, width / 2f, y, titlePaint, usableWidth - 10f, minSize = 22f)
        y += 26f
        bizAddrLines.forEach { ln ->
            canvas.drawText(ln, width / 2f, y, headerSubPaint)
            y += 26f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(
                canvas,
                "Telp / WA: ${profile.businessPhone}",
                width / 2f,
                y,
                headerSubPaint,
                usableWidth - 10f,
                minSize = 17f
            )
            y += 26f
        }
        val pillRect = RectF(pad + 18f, y - 4f, width - pad - 18f, y + 32f)
        canvas.drawRoundRect(pillRect, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E0F2FE") })
        drawAutoFitText(
            canvas,
            "INVOICE PENJUALAN TOKO",
            width / 2f,
            y + 21f,
            badgePaint,
            pillRect.width() - 20f,
            minSize = 17f
        )

        y = outerInset + headerHeight + 36f

        if (sale.isPending) {
            val pendingRect = RectF(pad, y - 22f, width - pad, y + 14f)
            canvas.drawRoundRect(pendingRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF3C7") })
            drawAutoFitText(
                canvas,
                "MENUNGGU REVIEW ADMIN",
                width / 2f,
                y + 3f,
                Paint(badgePaint).apply { color = Color.parseColor("#92400E"); textSize = 19.5f },
                usableWidth - 16f,
                minSize = 16f
            )
            y += 38f
        }
        if (sale.deferredDelivery) {
            val doRect = RectF(pad, y - 22f, width - pad, y + 14f)
            canvas.drawRoundRect(doRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DBEAFE") })
            drawAutoFitText(
                canvas,
                "MODE TUNDA ANTAR (D/O)",
                width / 2f,
                y + 3f,
                Paint(badgePaint).apply { color = Color.parseColor("#1E40AF"); textSize = 19.5f },
                usableWidth - 16f,
                minSize = 16f
            )
            y += 38f
        }

        // Metadata rows (proportional gap, zero overlap)
        fun drawMeta(k: String, v: String) {
            drawCardKeyValueRow(
                canvas = canvas,
                label = k,
                value = v,
                xLeft = pad,
                xRight = width - pad,
                y = y,
                labelPaint = labelPaint,
                valueRightPaint = valueRightPaint,
                minGap = 14f
            )
            y += 32f
        }
        drawMeta("No. Nota", sale.orderNumber.ifBlank { "-" })
        drawMeta("Tanggal", dateTimeFormat.format(Date(sale.saleDateMillis)))
        drawMeta("Pelanggan", sale.customerName)
        custAddrLines.forEachIndexed { idx, ln ->
            if (idx == 0) canvas.drawText("Alamat", pad, y, labelPaint)
            canvas.drawText(ln, width - pad, y, itemSubRightPaint)
            y += 28f
        }
        if (sale.customerPhone.isNotBlank()) drawMeta("Kontak", sale.customerPhone)
        if (sale.createdByName.isNotBlank()) drawMeta("Kasir", sale.createdByName)

        y += 4f
        // Item Table Header
        canvas.drawRoundRect(
            RectF(pad, y, width - pad, y + 40f),
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
        )
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 19.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("BARANG", pad + 10f, y + 27f, thPaint)
        thPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("SUBTOTAL", width - pad - 10f, y + 27f, thPaint)
        y += 48f

        val rowDivider = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1.5f
        }

        sale.items.forEachIndexed { idx, item ->
            val nameLines = wrapTextByWidth("${idx + 1}. ${item.productName}", valuePaint, usableWidth - 12f)
            nameLines.forEach { ln ->
                canvas.drawText(ln, pad + 6f, y + 20f, valuePaint)
                y += 28f
            }
            val qtyDetail = "${formatQty(item.qty)} ${item.unit} × ${Formatters.formatRupiah(item.unitPrice)}"
            val subText = Formatters.formatRupiah(item.subtotal)
            val qtyW = itemSubPaint.measureText(qtyDetail)
            val subW = valueRightPaint.measureText(subText)
            val innerRight = width - pad - 6f
            val innerLeft = pad + 18f
            val innerUsable = innerRight - innerLeft
            if (qtyW + 14f + subW <= innerUsable) {
                canvas.drawText(qtyDetail, innerLeft, y + 18f, itemSubPaint)
                canvas.drawText(subText, innerRight, y + 19f, valueRightPaint)
                y += 30f
            } else {
                drawAutoFitText(canvas, qtyDetail, innerLeft, y + 18f, itemSubPaint, innerUsable, minSize = 17f)
                y += 27f
                drawAutoFitText(canvas, subText, innerRight, y + 18f, valueRightPaint, innerUsable, minSize = 19f)
                y += 28f
            }
            canvas.drawLine(pad, y, width - pad, y, rowDivider)
            y += 10f
        }

        y += 4f
        if (abs(sale.roundingAdjustment) >= 0.5) {
            val rawSub = if (sale.subtotalBeforeRounding > 0.5) sale.subtotalBeforeRounding else (sale.totalAmount - sale.roundingAdjustment)
            drawCardKeyValueRow(
                canvas, "Subtotal", Formatters.formatRupiah(rawSub),
                pad + 6f, width - pad - 6f, y + 18f, labelPaint, valueRightPaint
            )
            y += 32f
            drawCardKeyValueRow(
                canvas, "Pembulatan", Formatters.formatSignedRupiah(sale.roundingAdjustment),
                pad + 6f, width - pad - 6f, y + 18f, labelPaint, valueRightPaint
            )
            y += 34f
        }

        // Highlighted TOTAL Box
        val totalBoxHeight = 66f
        val totalBox = RectF(pad, y, width - pad, y + totalBoxHeight)
        canvas.drawRoundRect(totalBox, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E0F2FE") })
        canvas.drawRoundRect(
            totalBox,
            12f,
            12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0284C7")
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
            }
        )
        val totalTitleText = "TOTAL TAGIHAN"
        val totalAmountText = Formatters.formatRupiah(sale.totalAmount)
        val totalTitleW = totalLabelPaint.measureText(totalTitleText)
        canvas.drawText(totalTitleText, pad + 14f, y + 42f, totalLabelPaint)
        drawAutoFitText(
            canvas = canvas,
            text = totalAmountText,
            x = width - pad - 14f,
            y = y + 44f,
            basePaint = totalValPaint,
            maxWidth = (usableWidth - 28f - totalTitleW - 14f).coerceAtLeast(150f),
            minSize = 22f
        )
        y += totalBoxHeight + 24f

        // Payment breakdown
        fun drawPaymentRow(k: String, v: String) {
            drawCardKeyValueRow(
                canvas = canvas,
                label = k,
                value = v,
                xLeft = pad + 6f,
                xRight = width - pad - 6f,
                y = y,
                labelPaint = labelPaint,
                valueRightPaint = valueRightPaint,
                minGap = 14f
            )
            y += 32f
        }
        if (sale.paymentAllocations.isNotEmpty()) {
            sale.paymentAllocations.forEach { alloc ->
                if (alloc.amount > 0.5) {
                    val label = alloc.accountName.ifBlank { if (alloc.isBank) "Transfer Bank" else "Tunai" }
                    drawPaymentRow(label, Formatters.formatRupiah(alloc.amount))
                }
            }
        } else {
            if (sale.cashReceived > 0.0) {
                val cashLabel = if (sale.cashAccountName.isNotBlank()) "Tunai (${sale.cashAccountName})" else "Tunai"
                drawPaymentRow(cashLabel, Formatters.formatRupiah(sale.cashReceived))
            }
            if (sale.bankReceived > 0.0) {
                val bankLabel = if (sale.bankAccountName.isNotBlank()) "Transfer (${sale.bankAccountName})" else "Transfer Bank"
                drawPaymentRow(bankLabel, Formatters.formatRupiah(sale.bankReceived))
            }
        }
        if (sale.cashTendered > 0.5) {
            drawPaymentRow("Uang Diterima", Formatters.formatRupiah(sale.cashTendered))
            drawPaymentRow("Kembalian", Formatters.formatRupiah(sale.cashChange))
        }
        if (transferLines.isNotEmpty()) {
            transferLines.forEach { ln ->
                canvas.drawText(ln, pad + 6f, y, itemSubPaint)
                y += 27f
            }
            y += 6f
        }
        if (sale.noteOffsets.isNotEmpty()) {
            sale.noteOffsets.forEach { off ->
                if (off.amount > 0.5) {
                    drawPaymentRow("Potong Nota", Formatters.formatRupiah(off.amount))
                    val refLines = wrapTextByWidth(
                        "Ref: ${off.counterpartLabel.ifBlank { "Nota Lain" }}",
                        itemSubPaint,
                        usableWidth - 20f
                    )
                    refLines.forEach { ln ->
                        canvas.drawText(ln, pad + 14f, y - 8f, itemSubPaint)
                        y += 26f
                    }
                }
            }
            y += 4f
        }
        val cardOtherSettled = (sale.settledAmount - sale.totalOffsetAmount).coerceAtLeast(0.0)
        if (cardOtherSettled > 0.5) {
            drawPaymentRow("Pelunasan Susulan", Formatters.formatRupiah(cardOtherSettled))
        }

        // Paid / Unpaid Status Banner
        val isUnpaid = sale.unpaidAmount > 0.5
        val statusRect = RectF(pad, y, width - pad, y + 48f)
        canvas.drawRoundRect(
            statusRect,
            10f,
            10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isUnpaid) Color.parseColor("#FEE2E2") else Color.parseColor("#DCFCE7")
            }
        )
        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isUnpaid) Color.parseColor("#B91C1C") else Color.parseColor("#166534")
            textSize = 22.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val statusText = if (isUnpaid) {
            "SISA PIUTANG: ${Formatters.formatRupiah(sale.unpaidAmount)}"
        } else {
            "STATUS: LUNAS"
        }
        drawAutoFitText(canvas, statusText, width / 2f, y + 32f, statusPaint, usableWidth - 20f, minSize = 18f)
        y += 62f

        // Optional Extra Note Box
        if (noteLines.isNotEmpty()) {
            val boxH = 38f + noteLines.size * 27f + 12f
            val noteBox = RectF(pad, y, width - pad, y + boxH)
            canvas.drawRoundRect(noteBox, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFBEB") })
            canvas.drawRoundRect(
                noteBox,
                10f,
                10f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F59E0B")
                    style = Paint.Style.STROKE
                    strokeWidth = 1.6f
                }
            )
            canvas.drawText(
                "Catatan Tambahan:",
                pad + 12f,
                y + 27f,
                Paint(valuePaint).apply { textSize = 20.5f }
            )
            var ny = y + 54f
            noteLines.forEach { ln ->
                canvas.drawText(ln, pad + 12f, ny, itemSubPaint)
                ny += 27f
            }
            y += boxH + 14f
        }

        // Footer
        drawAutoFitText(
            canvas,
            "Terima kasih atas kepercayaan Anda",
            width / 2f,
            y + 18f,
            footerPaint,
            usableWidth,
            minSize = 16f
        )
        val cardBottom = y + 36f

        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(RectF(outerInset, outerInset, width - outerInset, cardBottom), 14f, 14f, outerBorderPaint)

        // Crop cleanly with pure white 4-line auto-cutter space below the card border
        val finalHeight = (cardBottom + outerInset + autoCutterSpacePx).roundToInt().coerceAtMost(bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    /**
     * Compact, proportional graphic card renderer for Nota Antaran / Surat Jalan (STRICTLY ZERO PRICES,
     * 576px native thermal width) preserving the Teal card theme, with a single centered Penerima Barang
     * signature box and 4 lines of pure white bottom feed space for auto-cutter printers.
     */
    private fun renderDeliveryNoteCardBitmap(
        note: DeliveryNote,
        profile: BusinessProfile,
        customExtraNote: String,
        includeAutoCutterFeed: Boolean = true
    ): Bitmap {
        val width = 576
        val outerInset = 6f
        val pad = 16f
        val usableWidth = width - pad * 2f
        val autoCutterSpacePx = if (includeAutoCutterFeed) (32f * AUTO_CUTTER_FEED_LINES).roundToInt() else 0

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 31f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCFBF1")
            textSize = 20.5f
            typeface = Typeface.SANS_SERIF
            textAlign = Paint.Align.CENTER
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#115E59")
            textSize = 20.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 22.5f
            typeface = Typeface.SANS_SERIF
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 23.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valueRightPaint = Paint(valuePaint).apply { textAlign = Paint.Align.RIGHT }
        val qtyRightPaint = Paint(valueRightPaint).apply { color = Color.parseColor("#115E59") }
        val itemSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 21.5f
            typeface = Typeface.SANS_SERIF
        }
        val itemSubRightPaint = Paint(itemSubPaint).apply { textAlign = Paint.Align.RIGHT }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 19.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.SANS_SERIF
        }

        val bizName = profile.businessName.ifBlank { "BUKU BESAR JUAL BELI" }.uppercase(Locale("id", "ID"))
        val bizAddrLines = if (profile.businessAddress.isNotBlank()) {
            wrapTextByWidth(profile.businessAddress, headerSubPaint, usableWidth - 12f)
        } else emptyList()
        val destAddrLines = if (note.destinationAddress.isNotBlank()) {
            wrapTextByWidth(note.destinationAddress, itemSubPaint, usableWidth * 0.65f)
        } else emptyList()
        val mergedNote = mergeNotes(note.note, customExtraNote)
        val noteLines = if (mergedNote.isNotBlank()) {
            mergedNote.lines().flatMap { ln ->
                if (ln.isBlank()) emptyList() else wrapTextByWidth(ln, itemSubPaint, usableWidth - 24f)
            }
        } else emptyList()

        val estimatedBufferHeight = (
            700 +
                bizAddrLines.size * 34 +
                destAddrLines.size * 34 +
                note.items.size * 120 +
                noteLines.size * 36 +
                autoCutterSpacePx +
                260
            ).coerceAtLeast(800)

        val bitmap = Bitmap.createBitmap(width, estimatedBufferHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        // Deep Teal Header Banner
        val headerHeight = 52f +
            (bizAddrLines.size * 26f) +
            (if (profile.businessPhone.isNotBlank()) 26f else 0f) +
            50f
        val headerRect = RectF(outerInset, outerInset, width - outerInset, outerInset + headerHeight)
        val headerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#115E59") }
        canvas.drawRoundRect(headerRect, 14f, 14f, headerFillPaint)
        canvas.drawRect(
            outerInset,
            outerInset + headerHeight - 14f,
            width - outerInset,
            outerInset + headerHeight,
            headerFillPaint
        )
        canvas.drawRect(
            outerInset,
            outerInset + headerHeight,
            width - outerInset,
            outerInset + headerHeight + 5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D9488") }
        )

        var y = outerInset + 39f
        drawAutoFitText(canvas, bizName, width / 2f, y, titlePaint, usableWidth - 10f, minSize = 22f)
        y += 26f
        bizAddrLines.forEach { ln ->
            canvas.drawText(ln, width / 2f, y, headerSubPaint)
            y += 26f
        }
        if (profile.businessPhone.isNotBlank()) {
            drawAutoFitText(
                canvas,
                "Telp / WA: ${profile.businessPhone}",
                width / 2f,
                y,
                headerSubPaint,
                usableWidth - 10f,
                minSize = 17f
            )
            y += 26f
        }
        val sjBadgeLabel = when {
            note.deferredDeliveryOrder && note.partialDelivery -> "NOTA ANTARAN D/O (PARSIAL)"
            note.deferredDeliveryOrder -> "NOTA ANTARAN D/O"
            note.partialDelivery -> "NOTA ANTARAN (PARSIAL)"
            else -> "NOTA ANTARAN / SURAT JALAN"
        }
        val pillRect = RectF(pad + 12f, y - 4f, width - pad - 12f, y + 32f)
        canvas.drawRoundRect(pillRect, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CCFBF1") })
        drawAutoFitText(
            canvas,
            sjBadgeLabel,
            width / 2f,
            y + 21f,
            badgePaint,
            pillRect.width() - 18f,
            minSize = 16.5f
        )

        y = outerInset + headerHeight + 36f

        fun drawMeta(k: String, v: String) {
            drawCardKeyValueRow(
                canvas = canvas,
                label = k,
                value = v,
                xLeft = pad,
                xRight = width - pad,
                y = y,
                labelPaint = labelPaint,
                valueRightPaint = valueRightPaint,
                minGap = 14f
            )
            y += 32f
        }
        drawMeta("No. Surat Jalan", note.deliveryNumber.ifBlank { "-" })
        drawMeta("Tanggal", dateTimeFormat.format(Date(note.deliveryDateMillis)))
        drawMeta("Pelanggan", note.customerName)
        drawMeta("Penerima", note.recipientName.ifBlank { note.customerName })
        destAddrLines.forEachIndexed { idx, ln ->
            if (idx == 0) canvas.drawText("Alamat Tujuan", pad, y, labelPaint)
            canvas.drawText(ln, width - pad, y, itemSubRightPaint)
            y += 28f
        }
        if (note.recipientPhone.isNotBlank()) drawMeta("Kontak", note.recipientPhone)

        y += 6f
        // Item Table Header (Strictly NO Prices)
        canvas.drawRoundRect(
            RectF(pad, y, width - pad, y + 40f),
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F0FDFA") }
        )
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#115E59")
            textSize = 19.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("NAMA BARANG", pad + 10f, y + 27f, thPaint)
        thPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("QTY KIRIM", width - pad - 10f, y + 27f, thPaint)
        y += 48f

        val rowDivider = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1.5f
        }
        note.items.forEachIndexed { idx, item ->
            val qtyText = "${formatQty(item.deliveredQty)} ${item.unit}"
            val qtyW = qtyRightPaint.measureText(qtyText).coerceAtMost(usableWidth * 0.36f)
            val maxNameW = (usableWidth - 16f - qtyW - 16f).coerceAtLeast(180f)
            val nameLines = wrapTextByWidth("${idx + 1}. ${item.productName}", valuePaint, maxNameW)

            val firstBaselineY = y + 22f
            nameLines.forEachIndexed { lineIdx, ln ->
                canvas.drawText(ln, pad + 8f, firstBaselineY + lineIdx * 28f, valuePaint)
            }
            drawAutoFitText(
                canvas = canvas,
                text = qtyText,
                x = width - pad - 8f,
                y = firstBaselineY,
                basePaint = qtyRightPaint,
                maxWidth = usableWidth * 0.38f,
                minSize = 18f
            )
            y += nameLines.size * 28f + 4f

            val isPartialRow = note.partialDelivery && item.orderedQty > item.deliveredQty
            if (isPartialRow) {
                canvas.drawText(
                    "Order awal: ${formatQty(item.orderedQty)} ${item.unit}",
                    pad + 22f,
                    y + 18f,
                    itemSubPaint
                )
                y += 28f
            }
            y += 6f
            canvas.drawLine(pad, y, width - pad, y, rowDivider)
            y += 10f
        }

        y += 8f
        if (noteLines.isNotEmpty()) {
            val boxH = 38f + noteLines.size * 27f + 12f
            val noteBox = RectF(pad, y, width - pad, y + boxH)
            canvas.drawRoundRect(noteBox, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFBEB") })
            canvas.drawRoundRect(
                noteBox,
                10f,
                10f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F59E0B")
                    style = Paint.Style.STROKE
                    strokeWidth = 1.6f
                }
            )
            canvas.drawText(
                "Catatan Tambahan:",
                pad + 12f,
                y + 27f,
                Paint(valuePaint).apply { textSize = 20.5f }
            )
            var ny = y + 54f
            noteLines.forEach { ln ->
                canvas.drawText(ln, pad + 12f, ny, itemSubPaint)
                ny += 27f
            }
            y += boxH + 16f
        }

        // Centered single Signature Box (Penerima Barang only)
        val sigBoxW = (usableWidth * 0.62f).coerceAtLeast(300f)
        val sigLeft = (width - sigBoxW) / 2f
        val sigRight = sigLeft + sigBoxW
        val sigRect = RectF(sigLeft, y, sigRight, y + 124f)
        val sigBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
        canvas.drawRoundRect(sigRect, 12f, 12f, sigBorder)
        val sigHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 21.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Penerima Barang", sigRect.centerX(), y + 30f, sigHeadPaint)
        canvas.drawLine(sigLeft + 34f, y + 102f, sigRight - 34f, y + 102f, sigBorder)

        y += 140f
        drawAutoFitText(
            canvas,
            "Mohon periksa kelengkapan barang saat diterima",
            width / 2f,
            y + 16f,
            footerPaint,
            usableWidth,
            minSize = 16f
        )
        val cardBottom = y + 34f

        val outerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(RectF(outerInset, outerInset, width - outerInset, cardBottom), 14f, 14f, outerBorderPaint)

        // Crop cleanly with pure white 4-line auto-cutter space below the card border
        val finalHeight = (cardBottom + outerInset + autoCutterSpacePx).roundToInt().coerceAtMost(bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, finalHeight)
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }

    fun printViaRawBt(
        context: Context,
        lines: List<String>,
        bitmap: Bitmap,
        filePrefix: String,
        style: StorePrintStyle = StorePrintStyle.THERMAL_BW
    ): Result<Unit> = runCatching {
        val pm = context.packageManager
        if (style == StorePrintStyle.THERMAL_BW) {
            // Direct RawBT ESC/POS Base64 text (lines already include 4 auto-cutter blank feed lines)
            val escPosText = lines.joinToString("\n") + "\n"
            val encoded = Base64.encodeToString(escPosText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val rawBtUri = Uri.parse("rawbt:base64,$encoded")
            val rawBtIntent = Intent(Intent.ACTION_VIEW, rawBtUri).apply {
                setPackage("ru.a402d.rawbtprinter")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (rawBtIntent.resolveActivity(pm) != null) {
                context.startActivity(rawBtIntent)
                return@runCatching
            }
        }

        // Graphic card format OR RawBT text fallback: send rendered bitmap (with 4-line white auto-cutter space)
        val uri = saveBitmapToReceiptsCache(context, bitmap, filePrefix)
        val rawBtImageIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            setPackage("ru.a402d.rawbtprinter")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (rawBtImageIntent.resolveActivity(pm) != null) {
            context.startActivity(rawBtImageIntent)
            return@runCatching
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(shareIntent, "Print via RawBT / Printer Thermal").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun printViaAndroidPrintService(
        context: Context,
        bitmap: Bitmap,
        jobName: String
    ): Result<Unit> = runCatching {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("Layanan Print Android tidak tersedia di perangkat ini.")

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val pdf = PdfDocument()
                try {
                    val pageWidth = bitmap.width
                    val pageHeight = bitmap.height
                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
                    val page = pdf.startPage(pageInfo)
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    pdf.finishPage(page)
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        pdf.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    pdf.close()
                }
            }
        }
        val attributes = PrintAttributes.Builder()
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, attributes)
    }

    fun shareTextViaWhatsApp(
        context: Context,
        lines: List<String>,
        phoneNumber: String = ""
    ): Result<Unit> = runCatching {
        // Trim trailing auto-cutter blank feed lines for WhatsApp chat readability
        val trimmedLines = lines.dropLastWhile { it.isBlank() }
        val formattedText = "```\n${trimmedLines.joinToString("\n")}\n```"
        val cleanPhone = normalizeIndonesianPhone(phoneNumber)
        if (cleanPhone.isNotBlank()) {
            val encoded = URLEncoder.encode(formattedText, "UTF-8")
            val waUrl = "https://wa.me/$cleanPhone?text=$encoded"
            val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (waIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(waIntent)
                return@runCatching
            }
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, formattedText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(sendIntent, "Kirim Nota via WhatsApp").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun shareMonochromeImage(
        context: Context,
        bitmap: Bitmap,
        filePrefix: String,
        title: String = "Kirim Gambar Struk"
    ): Result<Unit> = runCatching {
        val uri = saveBitmapToReceiptsCache(context, bitmap, filePrefix)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun saveBitmapToReceiptsCache(context: Context, bitmap: Bitmap, prefix: String): Uri {
        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun renderMonochromeMonospaceBitmap(
        lines: List<String>,
        paperWidth: ThermalPaperWidth
    ): Bitmap {
        val width = paperWidth.widthPx
        val horizontalPadding = if (paperWidth == ThermalPaperWidth.MM_58) 8f else 12f
        val usableWidth = (width - horizontalPadding * 2f).coerceAtLeast(120f)
        val maxLineChars = lines.maxOfOrNull { it.length }?.coerceAtLeast(paperWidth.charsPerLine)
            ?: paperWidth.charsPerLine

        // Fit monospace glyph width tightly to the compact paper character budget for larger, crisper printouts
        val probePaint = Paint().apply {
            typeface = Typeface.MONOSPACE
            textSize = 20f
        }
        val probeCharWidth = probePaint.measureText("M").coerceAtLeast(8f)
        val idealTextSize = 20f * (usableWidth / (maxLineChars * probeCharWidth))
        val textSizePx = if (paperWidth == ThermalPaperWidth.MM_58) {
            idealTextSize.coerceIn(19.5f, 23.5f)
        } else {
            idealTextSize.coerceIn(22.5f, 27.5f)
        }
        val lineHeightPx = (textSizePx * 1.38f).roundToInt()

        val textPaint = Paint().apply {
            color = Color.BLACK
            isAntiAlias = false // Crisp pure black-on-white thermal edges
            typeface = Typeface.MONOSPACE
            textSize = textSizePx
        }
        val boldPaint = Paint(textPaint).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val dividerPaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }

        // Preserve full 4 character-lines of pure white feed space at bottom for auto-cutter
        val totalHeight = (lines.size * lineHeightPx + 44).coerceAtLeast(220)
        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        var y = 30f
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isNotEmpty() && trimmed.all { it == '=' } -> {
                    canvas.drawLine(horizontalPadding, y - 6f, width - horizontalPadding, y - 6f, Paint().apply {
                        color = Color.BLACK
                        strokeWidth = 3f
                    })
                }
                trimmed.isNotEmpty() && trimmed.all { it == '-' } -> {
                    canvas.drawLine(horizontalPadding, y - 6f, width - horizontalPadding, y - 6f, dividerPaint)
                }
                else -> {
                    val isHeaderOrTotal = rawLine.contains("INVOICE PENJUALAN") ||
                        rawLine.contains("NOTA PENJUALAN") ||
                        rawLine.contains("NOTA ANTARAN") ||
                        rawLine.contains("SURAT JALAN") ||
                        rawLine.contains("TOTAL TAGIHAN") ||
                        rawLine.contains("SISA PIUTANG") ||
                        rawLine.contains("*** LUNAS ***")
                    canvas.drawText(
                        rawLine,
                        horizontalPadding,
                        y,
                        if (isHeaderOrTotal) boldPaint else textPaint
                    )
                }
            }
            y += lineHeightPx
        }

        return bitmap
    }

    private fun centerText(text: String, width: Int): String {
        val t = text.trim().take(width)
        val pad = ((width - t.length) / 2).coerceAtLeast(0)
        return " ".repeat(pad) + t
    }

    private fun wrapCenter(text: String, width: Int): List<String> =
        wrapText(text, width).map { centerText(it, width) }

    private fun leftRight(left: String, right: String, width: Int): String {
        val r = right.trim()
        val maxLeft = (width - r.length - 1).coerceAtLeast(1)
        val l = left.trim().take(maxLeft)
        val spaces = (width - l.length - r.length).coerceAtLeast(1)
        return l + " ".repeat(spaces) + r
    }

    private fun wrapKeyVal(prefix: String, value: String, width: Int): List<String> {
        val combined = prefix + value.trim()
        return wrapText(combined, width)
    }

    private fun wrapText(text: String, width: Int): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        for (word in words) {
            if (current.isEmpty()) {
                current.append(word.take(width))
            } else if (current.length + 1 + word.length <= width) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current.clear()
                current.append(word.take(width))
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    private fun formatQty(qty: Double): String {
        val rounded = qty.roundToInt().toDouble()
        return if (abs(qty - rounded) < 0.001) {
            rounded.toInt().toString()
        } else {
            String.format(Locale("id", "ID"), "%.2f", qty)
        }
    }

    private fun normalizeIndonesianPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 8) return ""
        return when {
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("62") -> digits
            else -> digits
        }
    }
}
