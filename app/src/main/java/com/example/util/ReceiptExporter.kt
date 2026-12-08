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
import com.example.data.model.BusinessProfile
import com.example.data.model.DeductionType
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.Formatters
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

object ReceiptExporter {

    fun buildTextSummary(
        transaction: WeighingTransaction,
        profile: BusinessProfile
    ): String {
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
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
        sb.appendLine("==============================")
        sb.appendLine("*TOTAL HARGA : ${Formatters.formatRupiah(transaction.totalPrice)}*")
        if (transaction.cashPaid > 0.0 || transaction.bankPaid > 0.0 || transaction.unpaidAmount > 0.0) {
            sb.appendLine("------------------------------")
            if (transaction.cashPaid > 0.0) {
                sb.appendLine("Bayar Tunai  : ${Formatters.formatRupiah(transaction.cashPaid)}")
            }
            if (transaction.bankPaid > 0.0) {
                sb.appendLine("Bayar Bank   : ${Formatters.formatRupiah(transaction.bankPaid)}")
            }
            if (transaction.unpaidAmount > 0.0) {
                sb.appendLine("Sisa Hutang  : *${Formatters.formatRupiah(transaction.unpaidAmount)}*")
            }
        }
        sb.appendLine("==============================")
        sb.append("Terima kasih atas kerja samanya.")
        return sb.toString()
    }

    fun shareTextToWhatsApp(
        context: Context,
        transaction: WeighingTransaction,
        profile: BusinessProfile
    ) {
        val text = buildTextSummary(transaction, profile)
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
        profile: BusinessProfile
    ): Result<Unit> {
        return try {
            val bitmap = renderReceiptBitmap(transaction, profile)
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
            val bitmap = renderDraftReceiptBitmap(draft, profile)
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

    private fun renderReceiptBitmap(
        transaction: WeighingTransaction,
        profile: BusinessProfile
    ): Bitmap {
        val width = 920
        val pad = 44f
        val cols = 3
        val rows = ceil(transaction.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val rowHeight = 46f
        val headerExtraLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)

        val extraSummaryRows = (if (transaction.autoSackDeductionKg > 0.0) 1 else 0) +
            (if (transaction.cashPaid > 0.0) 1 else 0) +
            (if (transaction.bankPaid > 0.0) 1 else 0) +
            (if (transaction.unpaidAmount > 0.0) 1 else 0)
        val estimatedHeight = (
            220 +
                headerExtraLines * 34 +
                195 +
                rows * rowHeight.toInt() +
                480 +
                extraSummaryRows * 42
            ).coerceAtLeast(900)

        val bitmap = Bitmap.createBitmap(width, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Crisp paper-white receipt background for clear readability in WhatsApp chat & printing
        canvas.drawColor(Color.parseColor("#FAFAF7"))

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
        }
        val accentStripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4B840")
        }
        val whiteBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val whiteSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val monoCellIdxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 20f
            typeface = Typeface.MONOSPACE
        }
        val monoCellValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val summaryValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val cellBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F3")
        }
        val cellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1DBD6")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }

        // Top dark-emerald header banner
        val headerHeight = 148f + headerExtraLines * 34f
        canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, headerBgPaint)
        canvas.drawRect(0f, headerHeight, width.toFloat(), headerHeight + 8f, accentStripPaint)

        var y = 62f
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        canvas.drawText(businessTitle.uppercase(), width / 2f, y, whiteBoldPaint)
        y += 38f
        if (profile.businessAddress.isNotBlank()) {
            canvas.drawText(profile.businessAddress, width / 2f, y, whiteSubPaint)
            y += 32f
        }
        if (profile.businessPhone.isNotBlank()) {
            canvas.drawText("Telp / WA: ${profile.businessPhone}", width / 2f, y, whiteSubPaint)
            y += 32f
        }
        canvas.drawText("STRUK NOTA TIMBANG", width / 2f, y + 8f, whiteSubPaint)

        // Metadata section
        y = headerHeight + 56f
        fun drawMetaRow(label: String, value: String) {
            canvas.drawText(label, pad, y, labelPaint)
            canvas.drawText(value, pad + 185f, y, valuePaint)
            y += 38f
        }
        drawMetaRow("Tanggal", Formatters.formatDateTime(transaction.transactionDateMillis))
        drawMetaRow("Penjual", transaction.sellerName)
        drawMetaRow("Barang", "${transaction.commodityName} (${transaction.weights.size} item)")

        y += 8f
        canvas.drawLine(pad, y, width - pad, y, dashPaint)
        y += 38f

        // Weights table header
        val sectionTitlePaint = Paint(valuePaint).apply {
            color = Color.parseColor("#0F3D2E")
            textSize = 24f
        }
        canvas.drawText("RINCIAN TIMBANGAN (KG)", pad, y, sectionTitlePaint)
        y += 22f

        val colGap = 14f
        val colWidth = (width - pad * 2 - colGap * (cols - 1)) / cols

        for (r in 0 until rows) {
            val rowTop = y + r * rowHeight
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= transaction.weights.size) continue
                val left = pad + c * (colWidth + colGap)
                val rect = RectF(left, rowTop, left + colWidth, rowTop + rowHeight - 8f)
                canvas.drawRoundRect(rect, 8f, 8f, cellBgPaint)
                canvas.drawRoundRect(rect, 8f, 8f, cellBorderPaint)

                val boxNo = transaction.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                val weightText = Formatters.formatWeightPlain(transaction.weights[idx])
                canvas.drawText("#$boxNo", left + 12f, rowTop + 26f, monoCellIdxPaint)
                canvas.drawText("$weightText kg", left + colWidth - 12f, rowTop + 27f, monoCellValPaint)
            }
        }

        y += rows * rowHeight + 24f
        canvas.drawLine(pad, y, width - pad, y, dashPaint)
        y += 42f

        fun drawSummaryRow(label: String, value: String, boldHighlight: Boolean = false) {
            val lp = if (boldHighlight) valuePaint else labelPaint
            canvas.drawText(label, pad, y, lp)
            canvas.drawText(value, width - pad, y, summaryValuePaint)
            y += 40f
        }

        drawSummaryRow("Berat Total (Bruto)", Formatters.formatKg(transaction.grossWeightKg), true)
        drawSummaryRow("Jumlah Karung", "${transaction.sackCount} karung")
        if (transaction.autoSackDeductionKg > 0.0) {
            val perSack = Formatters.formatWeightPlain(transaction.sackTarePerSackKg)
            drawSummaryRow(
                "Potongan Karung ($perSack kg/krg)",
                "- ${Formatters.formatKg(transaction.autoSackDeductionKg)}"
            )
        }
        val dedLabel = if (transaction.resolvedDeductionType() == DeductionType.PERCENT) {
            "Potongan (${Formatters.formatWeightPlain(transaction.deductionValue)}%)"
        } else {
            "Potongan (Kg)"
        }
        drawSummaryRow(dedLabel, "- ${Formatters.formatKg(transaction.deductionKg)}")
        drawSummaryRow("Berat Bersih (Netto)", Formatters.formatKg(transaction.netWeightKg), true)
        drawSummaryRow("Harga / Kg", Formatters.formatRupiah(transaction.pricePerKg))

        // Prominent Total Price box
        y += 12f
        val totalBox = RectF(pad, y, width - pad, y + 92f)
        val totalBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
        }
        canvas.drawRoundRect(totalBox, 14f, 14f, totalBgPaint)

        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A7F3D0")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val totalValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4B840")
            textSize = 38f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("TOTAL HARGA", pad + 26f, y + 57f, totalLabelPaint)
        canvas.drawText(
            Formatters.formatRupiah(transaction.totalPrice),
            width - pad - 26f,
            y + 60f,
            totalValPaint
        )

        y += 126f
        if (transaction.cashPaid > 0.0 || transaction.bankPaid > 0.0 || transaction.unpaidAmount > 0.0) {
            if (transaction.cashPaid > 0.0) {
                drawSummaryRow("Dibayar Kas Tunai", Formatters.formatRupiah(transaction.cashPaid))
            }
            if (transaction.bankPaid > 0.0) {
                drawSummaryRow("Dibayar Kas Bank", Formatters.formatRupiah(transaction.bankPaid))
            }
            if (transaction.unpaidAmount > 0.0) {
                drawSummaryRow("Sisa Hutang", Formatters.formatRupiah(transaction.unpaidAmount), true)
            }
            y += 12f
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 21f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Dicetak melalui aplikasi Nota Timbang & Buku Besar", width / 2f, y, footerPaint)

        return Bitmap.createBitmap(bitmap, 0, 0, width, (y + 36f).toInt().coerceAtMost(bitmap.height))
    }

    private fun renderDraftReceiptBitmap(
        draft: WeighingDraft,
        profile: BusinessProfile
    ): Bitmap {
        val width = 920
        val pad = 44f
        val cols = 3
        val rows = ceil(draft.weights.size / cols.toDouble()).toInt().coerceAtLeast(1)
        val rowHeight = 46f
        val headerExtraLines = (if (profile.businessAddress.isNotBlank()) 1 else 0) +
            (if (profile.businessPhone.isNotBlank()) 1 else 0)
        val extraMetaLines = if (draft.note.isNotBlank()) 1 else 0
        val extraSummaryRows = if (draft.autoSackDeductionKg > 0.0) 1 else 0
        val estimatedHeight = (
            220 +
                headerExtraLines * 34 +
                195 +
                extraMetaLines * 38 +
                rows * rowHeight.toInt() +
                380 +
                extraSummaryRows * 42
            ).coerceAtLeast(780)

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
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val whiteSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val monoCellIdxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 20f
            typeface = Typeface.MONOSPACE
        }
        val monoCellValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val summaryValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val cellBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F3")
        }
        val cellBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1DBD6")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }

        val headerHeight = 148f + headerExtraLines * 34f
        canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, headerBgPaint)
        canvas.drawRect(0f, headerHeight, width.toFloat(), headerHeight + 8f, accentStripPaint)

        var y = 62f
        val businessTitle = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" }
        canvas.drawText(businessTitle.uppercase(), width / 2f, y, whiteBoldPaint)
        y += 38f
        if (profile.businessAddress.isNotBlank()) {
            canvas.drawText(profile.businessAddress, width / 2f, y, whiteSubPaint)
            y += 32f
        }
        if (profile.businessPhone.isNotBlank()) {
            canvas.drawText("Telp / WA: ${profile.businessPhone}", width / 2f, y, whiteSubPaint)
            y += 32f
        }
        canvas.drawText("SLIP TIMBANG SEMENTARA (NOTA 300)", width / 2f, y + 8f, whiteSubPaint)

        y = headerHeight + 56f
        fun drawMetaRow(label: String, value: String) {
            canvas.drawText(label, pad, y, labelPaint)
            canvas.drawText(value, pad + 185f, y, valuePaint)
            y += 38f
        }
        drawMetaRow("Tanggal", Formatters.formatDateTime(draft.weighingDateMillis))
        drawMetaRow("Nama", draft.partyName)
        drawMetaRow("Barang", "${draft.commodityName} (${draft.weights.size} kotak)")
        if (draft.note.isNotBlank()) {
            drawMetaRow("Catatan", draft.note.take(44))
        }

        y += 8f
        canvas.drawLine(pad, y, width - pad, y, dashPaint)
        y += 38f

        val sectionTitlePaint = Paint(valuePaint).apply {
            color = Color.parseColor("#0F3D2E")
            textSize = 24f
        }
        canvas.drawText("RINCIAN TIMBANGAN (KG)", pad, y, sectionTitlePaint)
        y += 22f

        val colGap = 14f
        val colWidth = (width - pad * 2 - colGap * (cols - 1)) / cols
        for (r in 0 until rows) {
            val rowTop = y + r * rowHeight
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= draft.weights.size) continue
                val left = pad + c * (colWidth + colGap)
                val rect = RectF(left, rowTop, left + colWidth, rowTop + rowHeight - 8f)
                canvas.drawRoundRect(rect, 8f, 8f, cellBgPaint)
                canvas.drawRoundRect(rect, 8f, 8f, cellBorderPaint)

                val boxNo = draft.weightCellIndices.getOrElse(idx) { (idx + 1).toLong() }
                val weightText = Formatters.formatWeightPlain(draft.weights[idx])
                canvas.drawText("#$boxNo", left + 12f, rowTop + 26f, monoCellIdxPaint)
                canvas.drawText("$weightText kg", left + colWidth - 12f, rowTop + 27f, monoCellValPaint)
            }
        }

        y += rows * rowHeight + 24f
        canvas.drawLine(pad, y, width - pad, y, dashPaint)
        y += 42f

        fun drawSummaryRow(label: String, value: String, boldHighlight: Boolean = false) {
            val lp = if (boldHighlight) valuePaint else labelPaint
            canvas.drawText(label, pad, y, lp)
            canvas.drawText(value, width - pad, y, summaryValuePaint)
            y += 40f
        }

        drawSummaryRow("Berat Total (Bruto)", Formatters.formatKg(draft.grossWeightKg), true)
        drawSummaryRow("Jumlah Karung", "${draft.sackCount} karung")
        if (draft.autoSackDeductionKg > 0.0) {
            val perSack = Formatters.formatWeightPlain(draft.sackTarePerSackKg)
            drawSummaryRow(
                "Potongan Karung ($perSack kg/krg)",
                "- ${Formatters.formatKg(draft.autoSackDeductionKg)}"
            )
        }

        y += 12f
        val netBox = RectF(pad, y, width - pad, y + 92f)
        val netBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F3D2E")
        }
        canvas.drawRoundRect(netBox, 14f, 14f, netBgPaint)

        val netLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A7F3D0")
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val netValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4B840")
            textSize = 38f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(
            if (draft.autoSackDeductionKg > 0.0) "NETTO PASCA KARUNG" else "TOTAL TIMBANGAN",
            pad + 26f,
            y + 57f,
            netLabelPaint
        )
        canvas.drawText(
            Formatters.formatKg(draft.netAfterSackKg),
            width - pad - 26f,
            y + 60f,
            netValPaint
        )

        y += 124f
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 21f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Slip timbangan sementara — potongan lanjutan & harga diisi Admin", width / 2f, y, footerPaint)

        val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, (y + 36f).toInt().coerceAtMost(bitmap.height))
        if (cropped !== bitmap) bitmap.recycle()
        return cropped
    }
}
