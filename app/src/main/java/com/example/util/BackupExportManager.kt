package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.BackupJsonCodec
import com.example.data.local.CashJournalEntryDto
import com.example.data.local.CustomerContactDto
import com.example.data.local.ExpenseEntryDto
import com.example.data.local.FullBackupArchive
import com.example.data.local.SalesTransactionDto
import com.example.data.local.WeighingTransactionDto
import com.example.data.local.toModel
import com.example.domain.Formatters
import com.example.domain.PartyLedgerSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupExportManager {

    private const val UTF8_BOM = "\uFEFF"

    private val fileStampFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
    }

    fun suggestedJsonFileName(): String = "nota_timbang_backup_${nowStamp()}.json"

    fun suggestedZipFileName(): String = "nota_timbang_paket_lengkap_${nowStamp()}.zip"

    fun suggestedCsvFileName(prefix: String): String = "${prefix}_${nowStamp()}.csv"

    private fun nowStamp(): String = fileStampFormat.get()!!.format(Date())

    suspend fun writeBytesToUri(
        context: Context,
        uri: Uri,
        bytes: ByteArray
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Gagal membuka tujuan penyimpanan file.")
            out.use { stream ->
                stream.write(bytes)
                stream.flush()
            }
            bytes.size
        }
    }

    suspend fun writeJsonBackupToUri(
        context: Context,
        uri: Uri,
        archive: FullBackupArchive
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val json = BackupJsonCodec.encodeArchivePretty(archive)
            val bytes = json.toByteArray(Charsets.UTF_8)
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Gagal membuka tujuan penyimpanan file backup.")
            out.use { stream ->
                stream.write(bytes)
                stream.flush()
            }
            bytes.size
        }
    }

    suspend fun readJsonBackupFromUri(
        context: Context,
        uri: Uri
    ): Result<FullBackupArchive> = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Gagal membaca file backup yang dipilih.")
            val bytes = input.use { it.readBytes() }
            if (bytes.isEmpty()) error("File backup kosong.")

            // Support restoring directly from either a .zip full archive (extracting photos/ too) or .json file
            if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                var backupJson: String? = null
                ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory) {
                            when {
                                name.equals("backup_lengkap.json", ignoreCase = true) -> {
                                    backupJson = zis.readBytes().toString(Charsets.UTF_8)
                                }
                                name.startsWith("photos/", ignoreCase = true) -> {
                                    val fileName = name.substringAfterLast('/')
                                    if (fileName.isNotBlank() && !fileName.contains("..")) {
                                        val photoBytes = zis.readBytes()
                                        if (photoBytes.isNotEmpty()) {
                                            DoPhotoStorageManager.saveCompressedBytes(context, fileName, photoBytes)
                                        }
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                val rawZipJson = backupJson?.removePrefix(UTF8_BOM)?.trim()
                    ?: error("File ZIP tidak berisi backup_lengkap.json.")
                BackupJsonCodec.decodeArchive(rawZipJson)
                    ?: error("Format JSON di dalam file ZIP tidak dikenali sebagai backup Nota Timbang.")
            } else {
                val raw = bytes.toString(Charsets.UTF_8)
                if (raw.isBlank()) error("File backup kosong.")
                val cleaned = raw.removePrefix(UTF8_BOM).trim()
                BackupJsonCodec.decodeArchive(cleaned)
                    ?: error("Format file JSON tidak dikenali sebagai backup Nota Timbang.")
            }
        }
    }

    suspend fun buildFullZipBytes(
        archive: FullBackupArchive,
        partySummaries: List<PartyLedgerSummary>,
        context: Context? = null
    ): ByteArray = withContext(Dispatchers.IO) {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry("backup_lengkap.json", BackupJsonCodec.encodeArchivePretty(archive))
            addEntry("pembelian.csv", buildPurchasesCsv(archive.transactions))
            addEntry("penjualan.csv", buildSalesCsv(archive.sales))
            addEntry("pengeluaran.csv", buildExpensesCsv(archive.expenses))
            addEntry("jurnal_kas.csv", buildCashJournalsCsv(archive.cashJournals))
            addEntry(
                "kontak_utang_piutang.csv",
                buildContactsCsv(archive.contacts, partySummaries)
            )
            // Bundle all local Tunda Antar (D/O) compressed documentation photos under photos/
            if (context != null) {
                DoPhotoStorageManager.listAllLocalPhotos(context).forEach { file ->
                    runCatching {
                        val photoBytes = file.readBytes()
                        if (photoBytes.isNotEmpty()) {
                            zos.putNextEntry(ZipEntry("photos/${file.name}"))
                            zos.write(photoBytes)
                            zos.closeEntry()
                        }
                    }
                }
            }
        }
        baos.toByteArray()
    }

    suspend fun shareBytesToOtherApps(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        chooserTitle: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply {
                if (!exists()) mkdirs()
            }
            // Keep export cache lean on older phones
            exportDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach {
                runCatching { it.delete() }
            }
            val file = File(exportDir, fileName)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    fun buildPurchasesCsv(items: List<WeighingTransactionDto>): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(
            csvRow(
                "ID",
                "Tanggal",
                "Penjual",
                "Jenis Barang",
                "Kapasitas Nota",
                "Jumlah Kotak",
                "Karung",
                "Bruto (Kg)",
                "Potong Karung (Kg)",
                "Tipe Potongan",
                "Nilai Potongan",
                "Potong Lanjutan (Kg)",
                "Netto (Kg)",
                "Harga/Kg (Rp)",
                "Total Beli (Rp)",
                "Bayar Tunai (Rp)",
                "Bayar Bank (Rp)",
                "Hutang Belum Lunas (Rp)",
                "Rincian Timbangan (Kg)"
            )
        )
        items.sortedByDescending { it.transactionDateMillis }.forEach { tx ->
            sb.appendLine(
                csvRow(
                    tx.id,
                    Formatters.formatDateTime(tx.transactionDateMillis),
                    tx.sellerName,
                    tx.commodityName,
                    "Nota ${tx.gridCapacity}",
                    tx.weights.size.toString(),
                    tx.sackCount.toString(),
                    formatCsvNumber(tx.grossWeightKg),
                    formatCsvNumber(tx.autoSackDeductionKg),
                    tx.deductionType,
                    formatCsvNumber(tx.deductionValue),
                    formatCsvNumber(tx.deductionKg),
                    formatCsvNumber(tx.netWeightKg),
                    formatCsvNumber(tx.pricePerKg),
                    formatCsvNumber(tx.totalPrice),
                    formatCsvNumber(tx.cashPaid),
                    formatCsvNumber(tx.bankPaid),
                    formatCsvNumber(tx.unpaidAmount),
                    tx.weights.joinToString("; ") { formatCsvNumber(it) }
                )
            )
        }
        return sb.toString()
    }

    fun buildSalesCsv(items: List<SalesTransactionDto>): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(
            csvRow(
                "ID",
                "Tanggal",
                "Pembeli",
                "Jenis Barang",
                "Stok Terjual (Kg)",
                "Berat Asli Pembeli (Kg)",
                "Selisih/Susut (Kg)",
                "Harga Jual/Kg (Rp)",
                "Omzet Penjualan (Rp)",
                "Modal Pokok (Rp)",
                "Laba Kotor (Rp)",
                "Terima Tunai (Rp)",
                "Terima Bank (Rp)",
                "Piutang Belum Lunas (Rp)",
                "Rincian Modal"
            )
        )
        items.sortedByDescending { it.saleDateMillis }.forEach { sale ->
            sb.appendLine(
                csvRow(
                    sale.id,
                    Formatters.formatDateTime(sale.saleDateMillis),
                    sale.buyerName,
                    sale.commodityName,
                    formatCsvNumber(sale.stockSoldKg),
                    formatCsvNumber(sale.actualSoldKg),
                    formatCsvNumber(sale.varianceKg),
                    formatCsvNumber(sale.sellPricePerKg),
                    formatCsvNumber(sale.totalRevenue),
                    formatCsvNumber(sale.fifoCostTotal),
                    formatCsvNumber(sale.profitAmount),
                    formatCsvNumber(sale.cashReceived),
                    formatCsvNumber(sale.bankReceived),
                    formatCsvNumber(sale.unpaidAmount),
                    sale.fifoBreakdownSummary
                )
            )
        }
        return sb.toString()
    }

    fun buildExpensesCsv(items: List<ExpenseEntryDto>): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(
            csvRow(
                "ID",
                "Tanggal",
                "Peruntukan",
                "Metode Bayar",
                "Nominal (Rp)",
                "Catatan"
            )
        )
        items.sortedByDescending { it.expenseDateMillis }.forEach { exp ->
            sb.appendLine(
                csvRow(
                    exp.id,
                    Formatters.formatDateTime(exp.expenseDateMillis),
                    exp.categoryName,
                    if (exp.paymentMethod == "BANK") "Kas Bank" else "Kas Tunai",
                    formatCsvNumber(exp.amount),
                    exp.note
                )
            )
        }
        return sb.toString()
    }

    fun buildContactsCsv(
        contacts: List<CustomerContactDto>,
        partySummaries: List<PartyLedgerSummary>
    ): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(
            csvRow(
                "Nama",
                "Kategori",
                "Alamat / Desa",
                "No. Telepon",
                "Piutang Saat Ini (Rp)",
                "Utang Kita Saat Ini (Rp)",
                "Jumlah Transaksi",
                "Total Nilai Transaksi (Rp)"
            )
        )
        if (partySummaries.isNotEmpty()) {
            partySummaries.forEach { summary ->
                sb.appendLine(
                    csvRow(
                        summary.name,
                        summary.contactType.shortBadge,
                        summary.address,
                        summary.phone,
                        formatCsvNumber(summary.currentReceivable),
                        formatCsvNumber(summary.currentPayable),
                        summary.transactionCount.toString(),
                        formatCsvNumber(summary.totalTransactionValue)
                    )
                )
            }
        } else {
            contacts.forEach { c ->
                sb.appendLine(
                    csvRow(
                        c.name,
                        c.contactType,
                        c.address,
                        c.phone,
                        formatCsvNumber(c.initialReceivable),
                        formatCsvNumber(c.initialPayable),
                        "0",
                        "0"
                    )
                )
            }
        }
        return sb.toString()
    }

    fun buildCashJournalsCsv(items: List<CashJournalEntryDto>): String {
        val sb = StringBuilder(UTF8_BOM)
        sb.appendLine(
            csvRow(
                "ID",
                "Tanggal",
                "Jenis Jurnal",
                "Akun",
                "Nominal (Rp)",
                "Dampak Kas Tunai (Rp)",
                "Dampak Kas Bank (Rp)",
                "Catatan"
            )
        )
        items.sortedByDescending { it.entryDateMillis }.forEach { dto ->
            val model = dto.toModel("")
            sb.appendLine(
                csvRow(
                    dto.id,
                    Formatters.formatDateTime(dto.entryDateMillis),
                    model.resolvedEntryType().title,
                    model.resolvedAccount().label,
                    formatCsvNumber(dto.amount),
                    formatCsvNumber(model.cashDelta()),
                    formatCsvNumber(model.bankDelta()),
                    dto.note
                )
            )
        }
        return sb.toString()
    }

    private fun csvRow(vararg cells: String): String =
        cells.joinToString(",") { cell ->
            val sanitized = cell.replace("\r\n", " ").replace("\n", " ")
            if (sanitized.contains(',') || sanitized.contains('"') || sanitized.contains(';')) {
                "\"${sanitized.replace("\"", "\"\"")}\""
            } else {
                sanitized
            }
        }

    private fun formatCsvNumber(value: Double): String {
        if (value == 0.0 || value.isNaN() || value.isInfinite()) return "0"
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        return if (rounded == rounded.toLong().toDouble()) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded)
        }
    }
}
