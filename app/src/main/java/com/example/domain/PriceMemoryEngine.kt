package com.example.domain

import com.example.data.model.WeighingTransaction
import com.example.util.AppPreferencesStore
import java.util.Locale
import kotlin.math.abs

data class PriceChangeReminder(
    val sellerName: String,
    val commodityName: String,
    val customerLastPrice: Double,
    val latestCashPrice: Double
)

data class PriceLookupResult(
    val suggestedPricePerKg: Double?,
    val latestCashNonMemberPrice: Double?,
    val customerLastPrice: Double?,
    val reminder: PriceChangeReminder?
)

/**
 * Resolves default price/kg across Nota Eceran, Nota 30, and Nota 300:
 * - Remembers the last cash non-member (tanpa nama / umum) price per commodity.
 * - For recorded customers, surfaces a one-time price-change reminder whenever their
 *   last recorded price differs from the latest cash non-member price, until the
 *   cash non-member price changes again.
 */
object PriceMemoryEngine {

    private val idLocale = Locale("id", "ID")
    const val CASH_NON_MEMBER_LABEL = "Umum / Cash Eceran"

    private fun normalize(raw: String): String =
        raw.trim().lowercase(idLocale).replace(Regex("\\s+"), " ")

    fun isCashNonMemberSeller(sellerName: String): Boolean {
        val norm = normalize(sellerName)
        return norm.isEmpty() ||
            norm == normalize(CASH_NON_MEMBER_LABEL) ||
            norm == "cash (non-langganan)" ||
            norm == "umum" ||
            norm == "tunai" ||
            norm == "pembeli umum" ||
            norm == "cash" ||
            norm == "non-langganan" ||
            norm.startsWith("umum /")
    }

    fun resolveLatestCashNonMemberPrice(
        commodityName: String,
        transactions: List<WeighingTransaction>,
        prefs: AppPreferencesStore
    ): Double? {
        val targetCommodity = normalize(commodityName)
        if (targetCommodity.isEmpty()) return null

        val latestTx = transactions
            .asSequence()
            .filter { tx ->
                tx.pricePerKg > 0.5 &&
                    normalize(tx.commodityName) == targetCommodity &&
                    isCashNonMemberSeller(tx.sellerName)
            }
            .maxByOrNull { it.transactionDateMillis }

        val cached = prefs.getLastCashCommodityPrice(commodityName)
        return when {
            latestTx != null && cached != null -> {
                if (cached.second >= latestTx.transactionDateMillis) cached.first else latestTx.pricePerKg
            }
            latestTx != null -> latestTx.pricePerKg
            cached != null -> cached.first
            else -> null
        }
    }

    fun resolveCustomerLastPrice(
        sellerName: String,
        commodityName: String,
        transactions: List<WeighingTransaction>
    ): Double? {
        val targetSeller = normalize(sellerName)
        val targetCommodity = normalize(commodityName)
        if (targetSeller.isEmpty() || targetCommodity.isEmpty() || isCashNonMemberSeller(sellerName)) {
            return null
        }
        return transactions
            .asSequence()
            .filter { tx ->
                tx.pricePerKg > 0.5 &&
                    normalize(tx.commodityName) == targetCommodity &&
                    normalize(tx.sellerName) == targetSeller
            }
            .maxByOrNull { it.transactionDateMillis }
            ?.pricePerKg
    }

    private fun resolveLatestAnyCommodityPrice(
        commodityName: String,
        transactions: List<WeighingTransaction>
    ): Double? {
        val targetCommodity = normalize(commodityName)
        if (targetCommodity.isEmpty()) return null
        return transactions
            .asSequence()
            .filter { tx ->
                tx.pricePerKg > 0.5 && normalize(tx.commodityName) == targetCommodity
            }
            .maxByOrNull { it.transactionDateMillis }
            ?.pricePerKg
    }

    fun resolveDefaultPriceAndReminder(
        sellerName: String,
        isCashNonMember: Boolean,
        commodityName: String,
        transactions: List<WeighingTransaction>,
        prefs: AppPreferencesStore
    ): PriceLookupResult {
        val cashPrice = resolveLatestCashNonMemberPrice(commodityName, transactions, prefs)
        val anyPrice = resolveLatestAnyCommodityPrice(commodityName, transactions)

        if (isCashNonMember || isCashNonMemberSeller(sellerName)) {
            return PriceLookupResult(
                suggestedPricePerKg = cashPrice ?: anyPrice,
                latestCashNonMemberPrice = cashPrice,
                customerLastPrice = null,
                reminder = null
            )
        }

        val customerPrice = resolveCustomerLastPrice(sellerName, commodityName, transactions)
        // Recommended default: fill with latest cash non-member price when available, else customer's last price, else latest commodity price.
        val defaultPrice = cashPrice ?: customerPrice ?: anyPrice

        val reminder = if (
            cashPrice != null &&
            customerPrice != null &&
            abs(cashPrice - customerPrice) >= 0.5
        ) {
            val acknowledged = prefs.getAcknowledgedCashPriceForCustomer(sellerName, commodityName)
            if (acknowledged == null || abs(acknowledged - cashPrice) >= 0.5) {
                PriceChangeReminder(
                    sellerName = sellerName.trim(),
                    commodityName = commodityName.trim(),
                    customerLastPrice = customerPrice,
                    latestCashPrice = cashPrice
                )
            } else {
                null
            }
        } else {
            null
        }

        return PriceLookupResult(
            suggestedPricePerKg = defaultPrice,
            latestCashNonMemberPrice = cashPrice,
            customerLastPrice = customerPrice,
            reminder = reminder
        )
    }

    fun recordSavedTransactionPriceMemory(
        transaction: WeighingTransaction,
        transactions: List<WeighingTransaction>,
        prefs: AppPreferencesStore
    ) {
        if (transaction.pricePerKg <= 0.5 || transaction.commodityName.isBlank()) return
        if (isCashNonMemberSeller(transaction.sellerName)) {
            prefs.saveLastCashCommodityPrice(
                commodityName = transaction.commodityName,
                pricePerKg = transaction.pricePerKg,
                timestampMillis = transaction.transactionDateMillis.coerceAtLeast(System.currentTimeMillis())
            )
        } else {
            val currentCashPrice = resolveLatestCashNonMemberPrice(
                commodityName = transaction.commodityName,
                transactions = transactions,
                prefs = prefs
            )
            if (currentCashPrice != null) {
                prefs.markCashPriceAcknowledgedForCustomer(
                    sellerName = transaction.sellerName,
                    commodityName = transaction.commodityName,
                    cashPricePerKg = currentCashPrice
                )
            }
        }
    }
}
