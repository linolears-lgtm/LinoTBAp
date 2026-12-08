package com.example.domain

import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import java.util.Locale

data class PartyLedgerSummary(
    val key: String,
    val contactType: ContactType,
    val name: String,
    val address: String,
    val phone: String,
    val savedContact: CustomerContact?,
    val initialReceivable: Double,
    val initialPayable: Double,
    val transactionReceivable: Double,
    val transactionPayable: Double,
    val totalKasbonGiven: Double,
    val totalReceivablePaid: Double,
    val totalLoanReceived: Double,
    val totalPayablePaid: Double,
    val currentReceivable: Double,
    val currentPayable: Double,
    val transactionCount: Int,
    val totalTransactionValue: Double,
    val cashFlowTotal: Double,
    val bankFlowTotal: Double,
    val debtEntryCount: Int
)

data class DebtCashImpact(
    val cashIn: Double = 0.0,
    val cashOut: Double = 0.0,
    val bankIn: Double = 0.0,
    val bankOut: Double = 0.0
)

object PartyBalanceCalculator {

    private val idLocale = Locale("id", "ID")

    fun normalizeName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase(idLocale)

    fun partyKey(contactType: ContactType, name: String): String =
        "${contactType.name}::${normalizeName(name)}"

    fun computePartySummaries(
        contacts: List<CustomerContact>,
        purchases: List<WeighingTransaction>,
        sales: List<SalesTransaction>,
        debtEntries: List<DebtLedgerEntry>
    ): List<PartyLedgerSummary> {
        val contactMap = linkedMapOf<String, CustomerContact>()
        contacts.forEach { contact ->
            val cleanName = contact.name.trim()
            if (cleanName.isNotEmpty()) {
                val key = partyKey(contact.resolvedContactType(), cleanName)
                if (key !in contactMap) {
                    contactMap[key] = contact
                }
            }
        }

        val purchasesByKey = purchases
            .filter { it.sellerName.trim().isNotEmpty() }
            .groupBy { partyKey(ContactType.SUPPLIER, it.sellerName) }

        val salesByKey = sales
            .filter { it.buyerName.trim().isNotEmpty() }
            .groupBy { partyKey(ContactType.BUYER, it.buyerName) }

        val debtByKey = debtEntries
            .filter { it.contactName.trim().isNotEmpty() }
            .groupBy { partyKey(it.resolvedContactType(), it.contactName) }

        val allKeys = linkedSetOf<String>()
        allKeys.addAll(contactMap.keys)
        allKeys.addAll(purchasesByKey.keys)
        allKeys.addAll(salesByKey.keys)
        allKeys.addAll(debtByKey.keys)

        return allKeys.mapNotNull { key ->
            val saved = contactMap[key]
            val partyPurchases = purchasesByKey[key].orEmpty()
            val partySales = salesByKey[key].orEmpty()
            val partyDebts = debtByKey[key].orEmpty()

            val contactType = saved?.resolvedContactType()
                ?: partyDebts.firstOrNull()?.resolvedContactType()
                ?: if (partySales.isNotEmpty()) ContactType.BUYER else ContactType.SUPPLIER

            val displayName = saved?.name?.trim()?.takeIf { it.isNotEmpty() }
                ?: partyPurchases.firstOrNull()?.sellerName?.trim()?.takeIf { it.isNotEmpty() }
                ?: partySales.firstOrNull()?.buyerName?.trim()?.takeIf { it.isNotEmpty() }
                ?: partyDebts.firstOrNull()?.contactName?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null

            val initialReceivable = (saved?.initialReceivable ?: 0.0).coerceAtLeast(0.0)
            val initialPayable = (saved?.initialPayable ?: 0.0).coerceAtLeast(0.0)

            val txReceivable = if (contactType == ContactType.BUYER) {
                partySales.sumOf { it.unpaidAmount.coerceAtLeast(0.0) }
            } else {
                0.0
            }
            val txPayable = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.unpaidAmount.coerceAtLeast(0.0) }
            } else {
                0.0
            }

            var kasbonGiven = 0.0
            var receivablePaid = 0.0
            var loanReceived = 0.0
            var payablePaid = 0.0

            partyDebts.forEach { entry ->
                val amt = entry.amount.coerceAtLeast(0.0)
                when (entry.resolvedEntryType()) {
                    DebtEntryType.GIVE_KASBON -> kasbonGiven += amt
                    DebtEntryType.RECEIVE_RECEIVABLE -> receivablePaid += amt
                    DebtEntryType.RECEIVE_LOAN -> loanReceived += amt
                    DebtEntryType.PAY_PAYABLE -> payablePaid += amt
                }
            }

            val currentReceivable = (initialReceivable + txReceivable + kasbonGiven - receivablePaid)
                .coerceAtLeast(0.0)
            val currentPayable = (initialPayable + txPayable + loanReceived - payablePaid)
                .coerceAtLeast(0.0)

            val txCount = if (contactType == ContactType.SUPPLIER) partyPurchases.size else partySales.size
            val totalTxValue = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.totalPrice }
            } else {
                partySales.sumOf { it.totalRevenue }
            }
            val cashFlow = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.cashPaid }
            } else {
                partySales.sumOf { it.cashReceived }
            }
            val bankFlow = if (contactType == ContactType.SUPPLIER) {
                partyPurchases.sumOf { it.bankPaid }
            } else {
                partySales.sumOf { it.bankReceived }
            }

            PartyLedgerSummary(
                key = key,
                contactType = contactType,
                name = displayName,
                address = saved?.address?.trim().orEmpty(),
                phone = saved?.phone?.trim().orEmpty(),
                savedContact = saved,
                initialReceivable = initialReceivable,
                initialPayable = initialPayable,
                transactionReceivable = txReceivable,
                transactionPayable = txPayable,
                totalKasbonGiven = kasbonGiven,
                totalReceivablePaid = receivablePaid,
                totalLoanReceived = loanReceived,
                totalPayablePaid = payablePaid,
                currentReceivable = currentReceivable,
                currentPayable = currentPayable,
                transactionCount = txCount,
                totalTransactionValue = totalTxValue,
                cashFlowTotal = cashFlow,
                bankFlowTotal = bankFlow,
                debtEntryCount = partyDebts.size
            )
        }.sortedBy { it.name.lowercase(idLocale) }
    }

    fun computeDebtCashImpact(debtEntries: List<DebtLedgerEntry>): DebtCashImpact {
        var cashIn = 0.0
        var cashOut = 0.0
        var bankIn = 0.0
        var bankOut = 0.0

        debtEntries.forEach { entry ->
            val amt = entry.amount.coerceAtLeast(0.0)
            val isInflow = entry.resolvedEntryType().isCashInflow
            when (entry.resolvedPaymentMethod()) {
                PaymentMethod.CASH -> if (isInflow) cashIn += amt else cashOut += amt
                PaymentMethod.BANK -> if (isInflow) bankIn += amt else bankOut += amt
            }
        }
        return DebtCashImpact(
            cashIn = cashIn,
            cashOut = cashOut,
            bankIn = bankIn,
            bankOut = bankOut
        )
    }
}
