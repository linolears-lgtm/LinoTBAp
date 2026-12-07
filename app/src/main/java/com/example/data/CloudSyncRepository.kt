package com.example.data

import com.example.data.model.WeighingTransaction
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class AppsScriptPayload(
    val transactionId: String,
    val transactionDateMillis: Long,
    val businessName: String,
    val sellerName: String,
    val commodityName: String,
    val weights: List<Double>,
    val grossWeightKg: Double,
    val sackCount: Long,
    val deductionType: String,
    val deductionValue: Double,
    val deductionKg: Double,
    val netWeightKg: Double,
    val pricePerKg: Double,
    val totalPrice: Double
)

private interface AppsScriptApi {
    @POST
    suspend fun pushTransaction(
        @Url webAppUrl: String,
        @Body payload: AppsScriptPayload
    ): Response<ResponseBody>
}

/**
 * Kelas siap pakai untuk meneruskan data Nota Timbang ke Google Apps Script / Google Sheets
 * (opsional sebagai pendamping sinkronisasi utama Firebase Firestore).
 * Cukup tempel URL Web App Google Apps Script pada menu Pengaturan Usaha di dalam aplikasi.
 */
class CloudSyncRepository {
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val api: AppsScriptApi = Retrofit.Builder()
        .baseUrl("https://script.google.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(AppsScriptApi::class.java)

    suspend fun pushToAppsScript(
        webAppUrl: String,
        businessName: String,
        transaction: WeighingTransaction
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val trimmedUrl = webAppUrl.trim()
        if (!trimmedUrl.startsWith("https://")) {
            return@withContext Result.failure(
                IllegalArgumentException("URL Google Apps Script harus diawali https://")
            )
        }
        try {
            val payload = AppsScriptPayload(
                transactionId = transaction.id,
                transactionDateMillis = transaction.transactionDateMillis,
                businessName = businessName,
                sellerName = transaction.sellerName,
                commodityName = transaction.commodityName,
                weights = transaction.weights,
                grossWeightKg = transaction.grossWeightKg,
                sackCount = transaction.sackCount,
                deductionType = transaction.deductionType,
                deductionValue = transaction.deductionValue,
                deductionKg = transaction.deductionKg,
                netWeightKg = transaction.netWeightKg,
                pricePerKg = transaction.pricePerKg,
                totalPrice = transaction.totalPrice
            )
            val response = api.pushTransaction(trimmedUrl, payload)
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(
                    IllegalStateException("Webhook gagal dengan kode HTTP ${response.code()}")
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
