package com.example.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.example.data.local.BackupJsonCodec
import com.example.data.local.FullBackupArchive
import com.example.data.local.toModel
import com.example.domain.Formatters
import com.example.domain.PartyLedgerSummary
import com.example.viewmodel.FinancialSummary
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveSyncOutcome(
    val folderId: String,
    val spreadsheetId: String,
    val spreadsheetUrl: String,
    val backupFileId: String,
    val syncedAtMillis: Long,
    val summaryMessage: String
)

data class DrivePhotoUploadOutcome(
    val appFolderId: String,
    val photosFolderId: String,
    val driveFileId: String
)

object GoogleDriveAuthHelper {
    val REQUIRED_SCOPES: List<Scope> = listOf(
        Scope("https://www.googleapis.com/auth/drive.file"),
        Scope("https://www.googleapis.com/auth/spreadsheets")
    )

    private fun buildRequest(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(REQUIRED_SCOPES)
            .build()

    suspend fun requestAuthorization(activity: Activity): AuthorizationResult =
        Identity.getAuthorizationClient(activity)
            .authorize(buildRequest())
            .await()

    fun extractAuthorizationFromIntent(context: Context, data: Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(context)
            .getAuthorizationResultFromIntent(data)

    suspend fun tryGetSilentAccessToken(context: Context): String? = runCatching {
        val result = Identity.getAuthorizationClient(context.applicationContext)
            .authorize(buildRequest())
            .await()
        if (!result.hasResolution()) result.accessToken else null
    }.getOrNull()
}

class GoogleDriveSheetsSyncService {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun syncAllToGoogleDriveAndSheets(
        accessToken: String,
        archive: FullBackupArchive,
        financialSummary: FinancialSummary,
        partySummaries: List<PartyLedgerSummary>,
        existingFolderId: String,
        existingSpreadsheetId: String,
        existingBackupFileId: String
    ): Result<DriveSyncOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val businessName = archive.businessName.ifBlank { "Nota Timbang" }
            val folderId = ensureAppFolder(accessToken, existingFolderId)
            val (sheetId, sheetUrl) = ensureSpreadsheet(
                accessToken = accessToken,
                folderId = folderId,
                existingSpreadsheetId = existingSpreadsheetId,
                businessName = businessName
            )

            ensureRequiredTabs(accessToken, sheetId)
            clearAndWriteSpreadsheetTabs(
                accessToken = accessToken,
                spreadsheetId = sheetId,
                archive = archive,
                financialSummary = financialSummary,
                partySummaries = partySummaries
            )

            val backupFileId = uploadJsonBackup(
                accessToken = accessToken,
                folderId = folderId,
                existingFileId = existingBackupFileId,
                archive = archive
            )

            val now = System.currentTimeMillis()
            val summary = "${archive.transactions.size} beli • ${archive.sales.size} jual • ${archive.expenses.size} beban tersinkron ke Sheets & Drive"
            DriveSyncOutcome(
                folderId = folderId,
                spreadsheetId = sheetId,
                spreadsheetUrl = sheetUrl,
                backupFileId = backupFileId,
                syncedAtMillis = now,
                summaryMessage = summary
            )
        }
    }

    suspend fun downloadBackupFromDrive(
        accessToken: String,
        existingFolderId: String,
        existingBackupFileId: String
    ): Result<FullBackupArchive> = withContext(Dispatchers.IO) {
        runCatching {
            val fileId = resolveBackupFileId(
                accessToken = accessToken,
                existingFolderId = existingFolderId,
                existingBackupFileId = existingBackupFileId
            ) ?: error("Belum ditemukan file backup di Google Drive akun ini.")

            val req = Request.Builder()
                .url("$DRIVE_API_BASE/files/$fileId?alt=media")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val bodyStr = executeForString(req)
            BackupJsonCodec.decodeArchive(bodyStr)
                ?: error("Format file backup di Google Drive tidak valid.")
        }
    }

    suspend fun uploadJpegPhotoToDrive(
        accessToken: String,
        existingFolderId: String,
        existingPhotosFolderId: String,
        fileName: String,
        jpegBytes: ByteArray
    ): Result<DrivePhotoUploadOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val appFolderId = ensureAppFolder(accessToken, existingFolderId)
            val photosFolderId = ensurePhotosFolder(accessToken, appFolderId, existingPhotosFolderId)
            val cleanName = fileName.replace("'", "").ifBlank { "do_photo_${System.currentTimeMillis()}.jpg" }

            val existingQuery =
                "'$photosFolderId' in parents and name = '$cleanName' and trashed = false"
            val existingFileId = findFirstFileId(accessToken, existingQuery)
            val jpegMedia = "image/jpeg".toMediaType()

            val fileId = if (existingFileId != null) {
                val patchReq = Request.Builder()
                    .url("$DRIVE_UPLOAD_BASE/files/$existingFileId?uploadType=media&fields=id")
                    .header("Authorization", "Bearer $accessToken")
                    .patch(jpegBytes.toRequestBody(jpegMedia))
                    .build()
                JSONObject(executeForString(patchReq)).getString("id")
            } else {
                val boundary = "nota_photo_boundary_${System.currentTimeMillis()}"
                val metadata = JSONObject().apply {
                    put("name", cleanName)
                    put("mimeType", "image/jpeg")
                    put("parents", JSONArray().put(photosFolderId))
                }
                val prefixBytes = buildString {
                    append("--$boundary\r\n")
                    append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                    append(metadata.toString())
                    append("\r\n--$boundary\r\n")
                    append("Content-Type: image/jpeg\r\n\r\n")
                }.toByteArray(Charsets.UTF_8)
                val suffixBytes = "\r\n--$boundary--".toByteArray(Charsets.UTF_8)
                val fullPayload = ByteArray(prefixBytes.size + jpegBytes.size + suffixBytes.size)
                System.arraycopy(prefixBytes, 0, fullPayload, 0, prefixBytes.size)
                System.arraycopy(jpegBytes, 0, fullPayload, prefixBytes.size, jpegBytes.size)
                System.arraycopy(suffixBytes, 0, fullPayload, prefixBytes.size + jpegBytes.size, suffixBytes.size)

                val createReq = Request.Builder()
                    .url("$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id")
                    .header("Authorization", "Bearer $accessToken")
                    .post(fullPayload.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
                    .build()
                JSONObject(executeForString(createReq)).getString("id")
            }

            DrivePhotoUploadOutcome(
                appFolderId = appFolderId,
                photosFolderId = photosFolderId,
                driveFileId = fileId
            )
        }
    }

    suspend fun downloadPhotoBytesFromDrive(
        accessToken: String,
        driveFileId: String
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$DRIVE_API_BASE/files/$driveFileId?alt=media")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { response ->
                val bytes = response.body?.bytes() ?: ByteArray(0)
                if (!response.isSuccessful) {
                    val msg = if (response.code == 401 || response.code == 403) {
                        "Izin Google Drive kedaluwarsa (${response.code}). Hubungkan ulang Google Drive."
                    } else {
                        "Gagal mengunduh foto dari Google Drive (HTTP ${response.code})."
                    }
                    error(msg)
                }
                if (bytes.isEmpty()) error("File foto kosong di Google Drive.")
                bytes
            }
        }
    }

    private fun ensurePhotosFolder(
        accessToken: String,
        appFolderId: String,
        existingPhotosFolderId: String
    ): String {
        if (existingPhotosFolderId.isNotBlank() && isFileAlive(accessToken, existingPhotosFolderId)) {
            return existingPhotosFolderId
        }
        val query =
            "'$appFolderId' in parents and name = '$PHOTOS_SUBFOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        findFirstFileId(accessToken, query)?.let { return it }

        val metadata = JSONObject().apply {
            put("name", PHOTOS_SUBFOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
            put("parents", JSONArray().put(appFolderId))
        }
        val req = Request.Builder()
            .url("$DRIVE_API_BASE/files?fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(metadata.toString().toRequestBody(jsonMedia))
            .build()
        return JSONObject(executeForString(req)).getString("id")
    }

    private fun ensureAppFolder(accessToken: String, existingFolderId: String): String {
        if (existingFolderId.isNotBlank() && isFileAlive(accessToken, existingFolderId)) {
            return existingFolderId
        }
        val query = "name = '$APP_FOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        findFirstFileId(accessToken, query)?.let { return it }

        val metadata = JSONObject().apply {
            put("name", APP_FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }
        val req = Request.Builder()
            .url("$DRIVE_API_BASE/files?fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(metadata.toString().toRequestBody(jsonMedia))
            .build()
        val res = JSONObject(executeForString(req))
        return res.getString("id")
    }

    private fun ensureSpreadsheet(
        accessToken: String,
        folderId: String,
        existingSpreadsheetId: String,
        businessName: String
    ): Pair<String, String> {
        if (existingSpreadsheetId.isNotBlank() && isFileAlive(accessToken, existingSpreadsheetId)) {
            return existingSpreadsheetId to "https://docs.google.com/spreadsheets/d/$existingSpreadsheetId"
        }

        val query = "'$folderId' in parents and mimeType = 'application/vnd.google-apps.spreadsheet' and trashed = false"
        findFirstFileId(accessToken, query)?.let { foundId ->
            return foundId to "https://docs.google.com/spreadsheets/d/$foundId"
        }

        val createBody = JSONObject().apply {
            put("properties", JSONObject().put("title", "Buku Besar - $businessName"))
            val sheetsArr = JSONArray()
            REQUIRED_TABS.forEach { tabName ->
                sheetsArr.put(JSONObject().put("properties", JSONObject().put("title", tabName)))
            }
            put("sheets", sheetsArr)
        }

        val createReq = Request.Builder()
            .url(SHEETS_API_BASE)
            .header("Authorization", "Bearer $accessToken")
            .post(createBody.toString().toRequestBody(jsonMedia))
            .build()
        val created = JSONObject(executeForString(createReq))
        val sheetId = created.getString("spreadsheetId")
        val sheetUrl = created.optString("spreadsheetUrl")
            .ifBlank { "https://docs.google.com/spreadsheets/d/$sheetId" }

        // Move spreadsheet into our app folder in Google Drive
        runCatching {
            val moveReq = Request.Builder()
                .url("$DRIVE_API_BASE/files/$sheetId?addParents=$folderId&removeParents=root&fields=id,parents")
                .header("Authorization", "Bearer $accessToken")
                .patch("{}".toRequestBody(jsonMedia))
                .build()
            executeForString(moveReq)
        }

        return sheetId to sheetUrl
    }

    private fun ensureRequiredTabs(accessToken: String, spreadsheetId: String) {
        val metaReq = Request.Builder()
            .url("$SHEETS_API_BASE/$spreadsheetId?fields=sheets.properties.title")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val meta = JSONObject(executeForString(metaReq))
        val existingTitles = mutableSetOf<String>()
        val sheetsArr = meta.optJSONArray("sheets") ?: JSONArray()
        for (i in 0 until sheetsArr.length()) {
            val title = sheetsArr.optJSONObject(i)
                ?.optJSONObject("properties")
                ?.optString("title")
                .orEmpty()
            if (title.isNotEmpty()) existingTitles.add(title)
        }

        val missing = REQUIRED_TABS.filter { it !in existingTitles }
        if (missing.isEmpty()) return

        val requestsArr = JSONArray()
        missing.forEach { tabTitle ->
            requestsArr.put(
                JSONObject().put(
                    "addSheet",
                    JSONObject().put("properties", JSONObject().put("title", tabTitle))
                )
            )
        }
        val batchReq = Request.Builder()
            .url("$SHEETS_API_BASE/$spreadsheetId:batchUpdate")
            .header("Authorization", "Bearer $accessToken")
            .post(JSONObject().put("requests", requestsArr).toString().toRequestBody(jsonMedia))
            .build()
        executeForString(batchReq)
    }

    private fun clearAndWriteSpreadsheetTabs(
        accessToken: String,
        spreadsheetId: String,
        archive: FullBackupArchive,
        financialSummary: FinancialSummary,
        partySummaries: List<PartyLedgerSummary>
    ) {
        // 1. Clear all 6 tabs so removed transactions do not leave stale trailing rows
        val clearRanges = JSONArray()
        REQUIRED_TABS.forEach { tab -> clearRanges.put("'$tab'!A:Z") }
        val clearReq = Request.Builder()
            .url("$SHEETS_API_BASE/$spreadsheetId/values:batchClear")
            .header("Authorization", "Bearer $accessToken")
            .post(JSONObject().put("ranges", clearRanges).toString().toRequestBody(jsonMedia))
            .build()
        executeForString(clearReq)

        // 2. Write all 7 tabs in one atomic batchUpdate
        val dataArr = JSONArray().apply {
            put(buildValueRange(TAB_SUMMARY, buildSummaryRows(archive, financialSummary)))
            put(buildValueRange(TAB_PURCHASES, buildPurchasesRows(archive)))
            put(buildValueRange(TAB_SALES, buildSalesRows(archive)))
            put(buildValueRange(TAB_EXPENSES, buildExpensesRows(archive)))
            put(buildValueRange(TAB_CASH_JOURNALS, buildCashJournalsRows(archive)))
            put(buildValueRange(TAB_CONTACTS, buildContactsRows(archive, partySummaries)))
            put(buildValueRange(TAB_DRAFTS, buildDraftsRows(archive)))
        }
        val body = JSONObject().apply {
            put("valueInputOption", "USER_ENTERED")
            put("data", dataArr)
        }
        val writeReq = Request.Builder()
            .url("$SHEETS_API_BASE/$spreadsheetId/values:batchUpdate")
            .header("Authorization", "Bearer $accessToken")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        executeForString(writeReq)
    }

    private fun uploadJsonBackup(
        accessToken: String,
        folderId: String,
        existingFileId: String,
        archive: FullBackupArchive
    ): String {
        val jsonContent = BackupJsonCodec.encodeArchivePretty(archive)
        val targetFileId = resolveBackupFileId(accessToken, folderId, existingFileId)

        if (targetFileId != null) {
            val patchReq = Request.Builder()
                .url("$DRIVE_UPLOAD_BASE/files/$targetFileId?uploadType=media&fields=id")
                .header("Authorization", "Bearer $accessToken")
                .patch(jsonContent.toRequestBody(jsonMedia))
                .build()
            val res = JSONObject(executeForString(patchReq))
            return res.getString("id")
        }

        val boundary = "nota_timbang_boundary_${System.currentTimeMillis()}"
        val metadata = JSONObject().apply {
            put("name", BACKUP_FILE_NAME)
            put("mimeType", "application/json")
            put("parents", JSONArray().put(folderId))
        }
        val multipartBody = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString())
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(jsonContent)
            append("\r\n--$boundary--")
        }
        val createReq = Request.Builder()
            .url("$DRIVE_UPLOAD_BASE/files?uploadType=multipart&fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()
        val res = JSONObject(executeForString(createReq))
        return res.getString("id")
    }

    private fun resolveBackupFileId(
        accessToken: String,
        existingFolderId: String,
        existingBackupFileId: String
    ): String? {
        if (existingBackupFileId.isNotBlank() && isFileAlive(accessToken, existingBackupFileId)) {
            return existingBackupFileId
        }
        val query = if (existingFolderId.isNotBlank()) {
            "'$existingFolderId' in parents and name = '$BACKUP_FILE_NAME' and trashed = false"
        } else {
            "name = '$BACKUP_FILE_NAME' and trashed = false"
        }
        return findFirstFileId(accessToken, query)
    }

    private fun isFileAlive(accessToken: String, fileId: String): Boolean {
        return runCatching {
            val req = Request.Builder()
                .url("$DRIVE_API_BASE/files/$fileId?fields=id,trashed")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            val res = JSONObject(executeForString(req))
            !res.optBoolean("trashed", false)
        }.getOrDefault(false)
    }

    private fun findFirstFileId(accessToken: String, query: String): String? {
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("$DRIVE_API_BASE/files?q=$encodedQ&fields=files(id,name)&pageSize=1")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val res = JSONObject(executeForString(req))
        val files = res.optJSONArray("files") ?: return null
        return if (files.length() > 0) files.optJSONObject(0)?.optString("id")?.ifBlank { null } else null
    }

    private fun executeForString(request: Request): String {
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val hint = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                val msg = if (response.code == 401 || response.code == 403) {
                    "Izin Google Drive/Sheets kedaluwarsa atau belum diberikan (${response.code}). Silakan ketuk Hubungkan Ulang."
                } else {
                    "Gagal menghubungi Google Drive/Sheets (HTTP ${response.code})${if (hint.isNotBlank()) ": $hint" else ""}"
                }
                error(msg)
            }
            return body
        }
    }

    private fun buildValueRange(tabName: String, rows: List<List<Any>>): JSONObject {
        val valuesArr = JSONArray()
        rows.forEach { row ->
            val rowArr = JSONArray()
            row.forEach { cell -> rowArr.put(cell) }
            valuesArr.put(rowArr)
        }
        return JSONObject().apply {
            put("range", "'$tabName'!A1")
            put("majorDimension", "ROWS")
            put("values", valuesArr)
        }
    }

    private fun buildSummaryRows(
        archive: FullBackupArchive,
        summary: FinancialSummary
    ): List<List<Any>> {
        val totalRevenue = archive.sales.sumOf { it.totalRevenue }
        val totalFifo = archive.sales.sumOf { it.fifoCostTotal }
        val grossProfit = archive.sales.sumOf { it.profitAmount }
        val totalExpenses = archive.expenses.sumOf { it.amount }
        val netProfit = grossProfit - totalExpenses

        return listOf(
            listOf("RINGKASAN BUKU BESAR & NERACA USAHA", ""),
            listOf("Nama Usaha", archive.businessName.ifBlank { "UD. Nota Timbang Hasil Bumi" }),
            listOf("Terakhir Sinkron", Formatters.formatDateTime(System.currentTimeMillis())),
            listOf("", ""),
            listOf("POSISI KAS & UTANG/PIUTANG", "NILAI (RP)"),
            listOf("Saldo Kas Tunai", round2(summary.currentCashBalance)),
            listOf("Saldo Kas Bank", round2(summary.currentBankBalance)),
            listOf("Total Kas (Tunai + Bank)", round2(summary.currentCashBalance + summary.currentBankBalance)),
            listOf("Total Piutang (Hak Tagih)", round2(summary.totalReceivableFromBuyers)),
            listOf("Total Utang Usaha (Kewajiban)", round2(summary.totalPayableToSellers)),
            listOf("", ""),
            listOf("AKUMULASI LABA RUGI KESELURUHAN", "NILAI (RP)"),
            listOf("Total Omzet Penjualan (${archive.sales.size} nota)", round2(totalRevenue)),
            listOf("Total Modal Pokok", round2(totalFifo)),
            listOf("Laba Kotor", round2(grossProfit)),
            listOf("Total Beban Pengeluaran (${archive.expenses.size} catatan)", round2(totalExpenses)),
            listOf("Laba Bersih Usaha", round2(netProfit)),
            listOf("", ""),
            listOf("JUMLAH DATA TERSIMPAN", "CATATAN"),
            listOf("Pembelian (Nota 30, Eceran & 300)", archive.transactions.size),
            listOf("Penjualan", archive.sales.size),
            listOf("Pengeluaran", archive.expenses.size),
            listOf("Jurnal Kas (Pindah/Modal/Koreksi)", archive.cashJournals.size),
            listOf("Kontak Nasabah & Buyer", archive.contacts.size),
            listOf("Mutasi Cicilan / Kasbon", archive.debtEntries.size),
            listOf("Draf Timbang 300 Menunggu", archive.weighingDrafts.size)
        )
    }

    private fun buildPurchasesRows(archive: FullBackupArchive): List<List<Any>> {
        val rows = mutableListOf<List<Any>>()
        rows.add(
            listOf(
                "Tanggal", "Penjual", "Barang", "Nota", "Kotak", "Karung",
                "Bruto (Kg)", "Potong Karung (Kg)", "Potong Lanjutan (Kg)", "Netto (Kg)",
                "Harga/Kg", "Total Beli", "Tunai", "Bank", "Hutang", "Rincian Kotak"
            )
        )
        archive.transactions.sortedByDescending { it.transactionDateMillis }.forEach { tx ->
            rows.add(
                listOf(
                    Formatters.formatDateTime(tx.transactionDateMillis),
                    tx.sellerName,
                    tx.commodityName,
                    "Nota ${tx.gridCapacity}",
                    tx.weights.size,
                    tx.sackCount,
                    round2(tx.grossWeightKg),
                    round2(tx.autoSackDeductionKg),
                    round2(tx.deductionKg),
                    round2(tx.netWeightKg),
                    round2(tx.pricePerKg),
                    round2(tx.totalPrice),
                    round2(tx.cashPaid),
                    round2(tx.bankPaid),
                    round2(tx.unpaidAmount),
                    tx.weights.joinToString("; ") { round2(it).toString() }
                )
            )
        }
        return rows
    }

    private fun buildSalesRows(archive: FullBackupArchive): List<List<Any>> {
        val rows = mutableListOf<List<Any>>()
        rows.add(
            listOf(
                "Tanggal", "Pembeli", "Barang", "Stok Keluar (Kg)", "Berat Asli (Kg)",
                "Selisih (Kg)", "Harga Jual/Kg", "Omzet", "Modal Pokok", "Laba Kotor",
                "Tunai", "Bank", "Piutang", "Rincian Modal"
            )
        )
        archive.sales.sortedByDescending { it.saleDateMillis }.forEach { sale ->
            rows.add(
                listOf(
                    Formatters.formatDateTime(sale.saleDateMillis),
                    sale.buyerName,
                    sale.commodityName,
                    round2(sale.stockSoldKg),
                    round2(sale.actualSoldKg),
                    round2(sale.varianceKg),
                    round2(sale.sellPricePerKg),
                    round2(sale.totalRevenue),
                    round2(sale.fifoCostTotal),
                    round2(sale.profitAmount),
                    round2(sale.cashReceived),
                    round2(sale.bankReceived),
                    round2(sale.unpaidAmount),
                    sale.fifoBreakdownSummary
                )
            )
        }
        return rows
    }

    private fun buildExpensesRows(archive: FullBackupArchive): List<List<Any>> {
        val rows = mutableListOf<List<Any>>()
        rows.add(listOf("Tanggal", "Peruntukan", "Metode Bayar", "Nominal (Rp)", "Catatan"))
        archive.expenses.sortedByDescending { it.expenseDateMillis }.forEach { exp ->
            rows.add(
                listOf(
                    Formatters.formatDateTime(exp.expenseDateMillis),
                    exp.categoryName,
                    if (exp.paymentMethod == "BANK") "Kas Bank" else "Kas Tunai",
                    round2(exp.amount),
                    exp.note
                )
            )
        }
        return rows
    }

    private fun buildContactsRows(
        archive: FullBackupArchive,
        partySummaries: List<PartyLedgerSummary>
    ): List<List<Any>> {
        val rows = mutableListOf<List<Any>>()
        rows.add(
            listOf(
                "Nama", "Kategori", "Alamat / Desa", "Telepon",
                "Piutang Saat Ini", "Utang Saat Ini", "Jumlah Transaksi", "Total Nilai Transaksi"
            )
        )
        if (partySummaries.isNotEmpty()) {
            partySummaries.forEach { p ->
                rows.add(
                    listOf(
                        p.name,
                        p.contactType.shortBadge,
                        p.address,
                        p.phone,
                        round2(p.currentReceivable),
                        round2(p.currentPayable),
                        p.transactionCount,
                        round2(p.totalTransactionValue)
                    )
                )
            }
        } else {
            archive.contacts.forEach { c ->
                rows.add(
                    listOf(
                        c.name,
                        c.contactType,
                        c.address,
                        c.phone,
                        round2(c.initialReceivable),
                        round2(c.initialPayable),
                        0.0,
                        0.0
                    )
                )
            }
        }
        return rows
    }

    private fun buildDraftsRows(archive: FullBackupArchive): List<List<Any>> {
        val rows = mutableListOf<List<Any>>()
        rows.add(
            listOf(
                "Tanggal", "Nama Orang", "Barang", "Kotak", "Karung",
                "Bruto (Kg)", "Potong Karung (Kg)", "Netto Sementara (Kg)", "Perangkat", "Catatan"
            )
        )
        archive.weighingDrafts.sortedByDescending { it.weighingDateMillis }.forEach { d ->
            rows.add(
                listOf(
                    Formatters.formatDateTime(d.weighingDateMillis),
                    d.partyName,
                    d.commodityName,
                    d.weights.size,
                    d.sackCount,
                    round2(d.grossWeightKg),
                    round2(d.autoSackDeductionKg),
                    round2(d.netAfterSackKg),
                    d.createdByDeviceName,
                    d.note
                )
            )
        }
        return rows
    }

    private fun buildCashJournalsRows(archive: FullBackupArchive): List<List<Any>> {
        val rows = mutableListOf<List<Any>>()
        rows.add(
            listOf(
                "Tanggal", "Jenis Jurnal", "Akun", "Nominal (Rp)",
                "Dampak Kas Tunai", "Dampak Kas Bank", "Catatan"
            )
        )
        archive.cashJournals.sortedByDescending { it.entryDateMillis }.forEach { dto ->
            val model = dto.toModel("")
            rows.add(
                listOf(
                    Formatters.formatDateTime(dto.entryDateMillis),
                    model.resolvedEntryType().title,
                    model.resolvedAccount().label,
                    round2(dto.amount),
                    round2(model.cashDelta()),
                    round2(model.bankDelta()),
                    dto.note
                )
            )
        }
        return rows
    }

    private fun round2(value: Double): Double =
        if (value.isNaN() || value.isInfinite()) 0.0 else kotlin.math.round(value * 100.0) / 100.0

    companion object {
        private const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
        private const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"
        private const val SHEETS_API_BASE = "https://sheets.googleapis.com/v4/spreadsheets"
        private const val APP_FOLDER_NAME = "Nota Timbang & Buku Besar"
        private const val PHOTOS_SUBFOLDER_NAME = "Foto Dokumentasi D-O"
        private const val BACKUP_FILE_NAME = "backup_nota_timbang_latest.json"

        private const val TAB_SUMMARY = "Ringkasan Neraca"
        private const val TAB_PURCHASES = "Pembelian"
        private const val TAB_SALES = "Penjualan"
        private const val TAB_EXPENSES = "Pengeluaran"
        private const val TAB_CASH_JOURNALS = "Jurnal Kas"
        private const val TAB_CONTACTS = "Kontak & Hutang"
        private const val TAB_DRAFTS = "Draf 300"

        private val REQUIRED_TABS = listOf(
            TAB_SUMMARY,
            TAB_PURCHASES,
            TAB_SALES,
            TAB_EXPENSES,
            TAB_CASH_JOURNALS,
            TAB_CONTACTS,
            TAB_DRAFTS
        )
    }
}
