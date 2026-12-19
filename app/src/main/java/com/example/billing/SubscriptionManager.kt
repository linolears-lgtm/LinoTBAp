package com.example.billing

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.provider.Settings
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.data.FirestoreProvider
import com.example.data.model.BusinessProfile
import com.example.data.model.SubscriptionStatus
import com.example.data.model.SubscriptionUiState
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

/**
 * Module 1: 90-Day Free Trial, Device Anti-Abuse (`registered_devices/{deviceId}`),
 * Server-Time Validation on `onResume`, Global Read-Only Mode, and Google Play Billing KTX.
 */
class SubscriptionManager(
    context: Context
) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirestoreProvider.getInstance(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(SubscriptionUiState())
    val uiState: StateFlow<SubscriptionUiState> = _uiState.asStateFlow()

    @Volatile
    private var currentUid: String? = null

    @Volatile
    private var lastValidatedUid: String? = null

    @Volatile
    private var lastValidatedAtMillis: Long = 0L

    @Volatile
    private var isValidationInFlight: Boolean = false

    @Volatile
    private var monthlyProductDetails: ProductDetails? = null

    @Volatile
    private var yearlyProductDetails: ProductDetails? = null

    private var billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    @SuppressLint("HardwareIds")
    fun computeStableDeviceKey(): String {
        val rawAndroidId = runCatching {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "unknown-device" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("jubehasbum_dev_v1:$rawAndroidId".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(32)
        return "dev_$hex"
    }

    private fun hashPurchaseToken(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(48)
    }

    /**
     * Connects to Google Play Billing and refreshes product details + active purchases.
     */
    fun startBillingConnection() {
        if (billingClient.isReady) {
            querySubscriptionProducts()
            queryActivePurchasesAndSync()
            return
        }
        runCatching {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        _uiState.update { it.copy(isBillingReady = true) }
                        querySubscriptionProducts()
                        queryActivePurchasesAndSync()
                    } else {
                        _uiState.update {
                            it.copy(
                                isBillingReady = false,
                                billingMessage = "Google Play Billing belum siap (${result.debugMessage})"
                            )
                        }
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _uiState.update { it.copy(isBillingReady = false) }
                }
            })
        }
    }

    private fun querySubscriptionProducts() {
        if (!billingClient.isReady) return
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_YEARLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                queryProductDetailsResult.productDetailsList.forEach { detail ->
                    val formatted = detail.subscriptionOfferDetails
                        ?.firstOrNull()
                        ?.pricingPhases
                        ?.pricingPhaseList
                        ?.firstOrNull()
                        ?.formattedPrice
                    when (detail.productId) {
                        PRODUCT_ID_MONTHLY -> {
                            monthlyProductDetails = detail
                            if (!formatted.isNullOrBlank()) {
                                _uiState.update { it.copy(monthlyPriceLabel = "$formatted / bulan") }
                            }
                        }
                        PRODUCT_ID_YEARLY -> {
                            yearlyProductDetails = detail
                            if (!formatted.isNullOrBlank()) {
                                _uiState.update { it.copy(yearlyPriceLabel = "$formatted / tahun") }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Queries existing Google Play subscriptions on startup / restore and syncs to Firestore.
     */
    fun queryActivePurchasesAndSync(userTriggered: Boolean = false) {
        if (!billingClient.isReady) {
            if (userTriggered) {
                _uiState.update { it.copy(billingMessage = "Menghubungkan ke Google Play...") }
                startBillingConnection()
            }
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
            val validSub = purchases.firstOrNull { purchase ->
                purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                    purchase.products.any { it == PRODUCT_ID_MONTHLY || it == PRODUCT_ID_YEARLY }
            }
            if (validSub != null) {
                scope.launch {
                    handleVerifiedPurchase(validSub)
                }
            } else if (userTriggered) {
                _uiState.update {
                    it.copy(billingMessage = "Tidak ditemukan langganan Google Play aktif di akun ini.")
                }
            }
        }
    }

    /**
     * Launches Google Play Billing flow for `premium_monthly` or `premium_yearly`.
     */
    fun launchSubscriptionPurchase(activity: Activity, productId: String): Result<Unit> {
        if (!billingClient.isReady) {
            startBillingConnection()
            return Result.failure(IllegalStateException("Google Play Billing sedang menghubungkan. Coba lagi sebentar."))
        }
        val details = when (productId) {
            PRODUCT_ID_MONTHLY -> monthlyProductDetails
            PRODUCT_ID_YEARLY -> yearlyProductDetails
            else -> null
        } ?: return Result.failure(
            IllegalStateException("Produk '$productId' belum tersedia di Play Console untuk akun pengujian ini.")
        )
        val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
            ?: return Result.failure(IllegalStateException("Penawaran langganan tidak ditemukan."))

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        val launchResult = billingClient.launchBillingFlow(activity, flowParams)
        return if (launchResult.responseCode == BillingClient.BillingResponseCode.OK) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Gagal membuka Google Play Billing: ${launchResult.debugMessage}"))
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases.orEmpty()
                    .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                    .forEach { purchase ->
                        scope.launch { handleVerifiedPurchase(purchase) }
                    }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _uiState.update { it.copy(billingMessage = "Pembayaran dibatalkan.") }
            }
            else -> {
                _uiState.update {
                    it.copy(billingMessage = "Status Google Play Billing: ${billingResult.debugMessage}")
                }
            }
        }
    }

    private suspend fun handleVerifiedPurchase(purchase: Purchase) {
        if (!purchase.isAcknowledged) {
            val ackParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            runCatching {
                billingClient.acknowledgePurchase(ackParams) { /* handled */ }
            }
        }
        val uid = currentUid ?: return
        val productId = purchase.products.firstOrNull {
            it == PRODUCT_ID_MONTHLY || it == PRODUCT_ID_YEARLY
        } ?: PRODUCT_ID_MONTHLY
        val durationDays = if (productId == PRODUCT_ID_YEARLY) 366L else 32L
        val nowServerMillis = fetchAuthoritativeServerTimeMillis(uid)
        val expiryMillis = nowServerMillis + TimeUnit.DAYS.toMillis(durationDays)
        val tokenHash = hashPurchaseToken(purchase.purchaseToken)

        runCatching {
            db.collection("users").document(uid)
                .set(
                    mapOf(
                        "subscriptionStatus" to SubscriptionStatus.ACTIVE.raw,
                        "activeProductId" to productId,
                        "purchaseTokenHash" to tokenHash,
                        "subscriptionExpiryDate" to Timestamp(Date(expiryMillis)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
        }
        _uiState.update {
            it.copy(
                status = SubscriptionStatus.ACTIVE,
                activeProductId = productId,
                subscriptionExpiryMillis = expiryMillis,
                daysRemaining = durationDays.toInt(),
                billingMessage = "Langganan Premium berhasil diaktifkan!"
            )
        }
    }

    /**
     * Called on sign-in AND on every `MainActivity.onResume()` to validate trial/subscription
     * against authoritative Firestore server time and `registered_devices/{deviceId}`,
     * throttled to at most once every 30 minutes per user to conserve Firestore reads.
     */
    fun validateOnResume(uid: String, force: Boolean = false) {
        if (uid.isBlank()) return
        val nowMs = System.currentTimeMillis()
        if (isValidationInFlight && currentUid == uid) return
        if (!force &&
            lastValidatedUid == uid &&
            (nowMs - lastValidatedAtMillis) < VALIDATE_COOLDOWN_MILLIS &&
            _uiState.value.status != SubscriptionStatus.EXPIRED
        ) {
            return
        }
        currentUid = uid
        isValidationInFlight = true
        scope.launch {
            _uiState.update { it.copy(isValidating = true) }
            try {
                val deviceId = computeStableDeviceKey()
                val userRef = db.collection("users").document(uid)
                val deviceRef = db.collection("registered_devices").document(deviceId)

                // 1. Read user doc once from server (fallback to cache if offline)
                val userSnap = runCatching { userRef.get(Source.SERVER).await() }
                    .getOrElse { userRef.get().await() }

                val existingProfile = userSnap.toObject(BusinessProfile::class.java)
                val existingStatusRaw = userSnap.getString("subscriptionStatus")
                val existingTrialEndsAt = userSnap.getTimestamp("trialEndsAt")
                val existingSubExpiry = userSnap.getTimestamp("subscriptionExpiryDate")
                val existingProductId = userSnap.getString("activeProductId").orEmpty()
                val existingUpdatedAtMillis = userSnap.getTimestamp("updatedAt")?.toDate()?.time ?: 0L

                val isAlreadyVerifiedActiveSubscriber = existingTrialEndsAt != null &&
                    existingProfile?.deviceId == deviceId &&
                    existingStatusRaw == SubscriptionStatus.ACTIVE.raw

                val deviceSnap = if (isAlreadyVerifiedActiveSubscriber) {
                    null
                } else {
                    runCatching { deviceRef.get(Source.SERVER).await() }
                        .getOrElse { deviceRef.get().await() }
                }

                val deviceFirstUid = deviceSnap?.getString("firstUid").orEmpty()
                val isDeviceAbuse = deviceSnap != null &&
                    deviceSnap.exists() &&
                    deviceFirstUid.isNotBlank() &&
                    deviceFirstUid != uid

                // Register device if unclaimed
                if (deviceSnap != null && !deviceSnap.exists()) {
                    runCatching {
                        deviceRef.set(
                            mapOf(
                                "deviceId" to deviceId,
                                "firstUid" to uid,
                                "registeredAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }

                val localClockNow = System.currentTimeMillis()
                val needsServerClockProbe = existingTrialEndsAt == null ||
                    (existingUpdatedAtMillis - localClockNow) > CLOCK_ROLLBACK_TOLERANCE_MILLIS
                val serverNowMillis = if (needsServerClockProbe) {
                    fetchAuthoritativeServerTimeMillis(uid)
                } else {
                    maxOf(localClockNow, existingUpdatedAtMillis)
                }

                // First-time trial initialization on user document
                if (existingTrialEndsAt == null) {
                    val trialEndMillis = if (isDeviceAbuse) {
                        serverNowMillis - 1000L
                    } else {
                        serverNowMillis + TimeUnit.DAYS.toMillis(TRIAL_DURATION_DAYS)
                    }
                    val initialStatus = if (isDeviceAbuse) {
                        SubscriptionStatus.EXPIRED
                    } else {
                        SubscriptionStatus.TRIAL
                    }

                    val initPayload = hashMapOf<String, Any>(
                        "userId" to uid,
                        "businessName" to (existingProfile?.businessName?.ifBlank { "UD. Nota Timbang Hasil Bumi" }
                            ?: "UD. Nota Timbang Hasil Bumi"),
                        "deviceId" to deviceId,
                        "subscriptionStatus" to initialStatus.raw,
                        "trialEndsAt" to Timestamp(Date(trialEndMillis)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!userSnap.exists() || existingProfile?.createdAt == null) {
                        initPayload["createdAt"] = FieldValue.serverTimestamp()
                    }
                    runCatching {
                        userRef.set(initPayload, SetOptions.merge()).await()
                    }

                    val evaluated = evaluateSubscriptionWindow(
                        status = initialStatus,
                        trialEndsAtMillis = trialEndMillis,
                        subscriptionExpiryMillis = 0L,
                        serverNowMillis = serverNowMillis,
                        deviceAbuse = isDeviceAbuse
                    )
                    _uiState.update {
                        it.copy(
                            status = evaluated.status,
                            trialEndsAtMillis = trialEndMillis,
                            daysRemaining = evaluated.daysRemaining,
                            deviceAlreadyUsedByOtherUid = isDeviceAbuse,
                            isValidating = false
                        )
                    }
                } else {
                    val trialEndMillis = existingTrialEndsAt.toDate().time
                    val subExpiryMillis = existingSubExpiry?.toDate()?.time ?: 0L
                    val storedStatus = SubscriptionStatus.fromRaw(existingStatusRaw)

                    val evaluated = evaluateSubscriptionWindow(
                        status = storedStatus,
                        trialEndsAtMillis = trialEndMillis,
                        subscriptionExpiryMillis = subExpiryMillis,
                        serverNowMillis = serverNowMillis,
                        deviceAbuse = isDeviceAbuse && storedStatus == SubscriptionStatus.TRIAL
                    )

                    // Persist transition to expired if server clock passed deadline
                    if (evaluated.status == SubscriptionStatus.EXPIRED && storedStatus != SubscriptionStatus.EXPIRED) {
                        runCatching {
                            userRef.set(
                                mapOf(
                                    "subscriptionStatus" to SubscriptionStatus.EXPIRED.raw,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                ),
                                SetOptions.merge()
                            ).await()
                        }
                    }

                    _uiState.update {
                        it.copy(
                            status = evaluated.status,
                            trialEndsAtMillis = trialEndMillis,
                            subscriptionExpiryMillis = subExpiryMillis,
                            activeProductId = existingProductId,
                            daysRemaining = evaluated.daysRemaining,
                            deviceAlreadyUsedByOtherUid = isDeviceAbuse,
                            isValidating = false
                        )
                    }
                }

                lastValidatedUid = uid
                lastValidatedAtMillis = System.currentTimeMillis()

                // Also sync Play Billing active purchases in background
                queryActivePurchasesAndSync(userTriggered = false)
            } catch (_: Exception) {
                _uiState.update { it.copy(isValidating = false) }
            } finally {
                isValidationInFlight = false
            }
        }
    }

    /**
     * Obtains authoritative server clock from Firestore without relying solely on local device time.
     */
    private suspend fun fetchAuthoritativeServerTimeMillis(uid: String): Long {
        return try {
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get(Source.SERVER).await()
            if (snap.exists()) {
                userRef.update("updatedAt", FieldValue.serverTimestamp()).await()
                val refreshed = userRef.get(Source.SERVER).await()
                refreshed.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
            } else {
                System.currentTimeMillis()
            }
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(billingMessage = null) }
    }

    fun release() {
        runCatching { billingClient.endConnection() }
    }

    companion object {
        private const val VALIDATE_COOLDOWN_MILLIS: Long = 30L * 60L * 1000L
        private const val CLOCK_ROLLBACK_TOLERANCE_MILLIS: Long = 10L * 60L * 1000L
        /** Easily adjustable constant for testing (e.g. change to 0 or short window during QA). */
        const val TRIAL_DURATION_DAYS: Long = 90L
        const val PRODUCT_ID_MONTHLY = "premium_monthly"
        const val PRODUCT_ID_YEARLY = "premium_yearly"

        data class EvaluationResult(
            val status: SubscriptionStatus,
            val daysRemaining: Int
        )

        /**
         * Pure deterministic subscription & trial window evaluator (unit-testable).
         */
        fun evaluateSubscriptionWindow(
            status: SubscriptionStatus,
            trialEndsAtMillis: Long,
            subscriptionExpiryMillis: Long,
            serverNowMillis: Long,
            deviceAbuse: Boolean
        ): EvaluationResult {
            val dayMs = TimeUnit.DAYS.toMillis(1L).toDouble()
            if (status == SubscriptionStatus.ACTIVE) {
                if (subscriptionExpiryMillis > 0L && serverNowMillis > subscriptionExpiryMillis) {
                    return EvaluationResult(SubscriptionStatus.EXPIRED, 0)
                }
                val remDays = if (subscriptionExpiryMillis > 0L) {
                    ceil(((subscriptionExpiryMillis - serverNowMillis).coerceAtLeast(0L)) / dayMs).toInt()
                } else {
                    30
                }
                return EvaluationResult(SubscriptionStatus.ACTIVE, remDays)
            }

            if (deviceAbuse || status == SubscriptionStatus.EXPIRED) {
                return EvaluationResult(SubscriptionStatus.EXPIRED, 0)
            }

            // Trial status
            return if (serverNowMillis > trialEndsAtMillis) {
                EvaluationResult(SubscriptionStatus.EXPIRED, 0)
            } else {
                val remDays = ceil(((trialEndsAtMillis - serverNowMillis).coerceAtLeast(0L)) / dayMs).toInt()
                EvaluationResult(SubscriptionStatus.TRIAL, remDays.coerceAtLeast(0))
            }
        }
    }
}
