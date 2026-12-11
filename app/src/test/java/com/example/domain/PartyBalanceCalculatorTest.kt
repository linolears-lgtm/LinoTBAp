package com.example.domain

import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DebtActionMode
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.PaymentMethod
import com.example.data.model.SalesTransaction
import com.example.data.model.WeighingTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PartyBalanceCalculatorTest {

    @Test
    fun signedNetBalance_tracksUnpaidPurchaseAndPaymentToKasbonFlip() {
        val purchase1 = WeighingTransaction(
            id = "tx1",
            sellerName = "Pak Budi",
            commodityName = "Kemiri",
            totalPrice = 1_000_000.0,
            cashPaid = 200_000.0,
            bankPaid = 0.0,
            unpaidAmount = 800_000.0,
            settledAmount = 0.0,
            transactionDateMillis = 1_000L
        )

        // Initially we owe Pak Budi 800,000 => netBalance = -800,000 (Utang Kita)
        val initialSummary = PartyBalanceCalculator.computePartySummaries(
            contacts = emptyList(),
            purchases = listOf(purchase1),
            sales = emptyList(),
            debtEntries = emptyList()
        ).single()
        assertEquals(-800_000.0, initialSummary.netBalance, 0.01)
        assertEquals(0.0, initialSummary.currentReceivable, 0.01)
        assertEquals(800_000.0, initialSummary.currentPayable, 0.01)
        assertEquals(1, initialSummary.unpaidNoteCount)

        // Now we pay (Bayar) 1,000,000: 800,000 settles tx1 (unpaid -> 0, settled -> 800,000),
        // and 200,000 rolls over as +200,000 Piutang / Kasbon!
        val settledPurchase = purchase1.copy(unpaidAmount = 0.0, settledAmount = 800_000.0)
        val bayarEntry = DebtLedgerEntry(
            id = "d1",
            contactType = ContactType.SUPPLIER.name,
            contactName = "Pak Budi",
            entryType = DebtEntryType.PAY_PAYABLE.name,
            paymentMethod = PaymentMethod.CASH.name,
            amount = 1_000_000.0,
            entryDateMillis = 2_000L,
            noteAllocations = listOf("PURCHASE:tx1:800000")
        )

        val afterPay = PartyBalanceCalculator.computePartySummaries(
            contacts = emptyList(),
            purchases = listOf(settledPurchase),
            sales = emptyList(),
            debtEntries = listOf(bayarEntry)
        ).single()

        assertEquals(200_000.0, afterPay.netBalance, 0.01)
        assertEquals(200_000.0, afterPay.currentReceivable, 0.01)
        assertEquals(0.0, afterPay.currentPayable, 0.01)
        assertEquals(0, afterPay.unpaidNoteCount)
    }

    @Test
    fun potongSaldoOnNewPurchase_consumesKasbonWithoutDoubleCountingCash() {
        // Pak Budi previously took +500,000 Kasbon (Bayar)
        val kasbon = DebtLedgerEntry(
            id = "d_kasbon",
            contactType = ContactType.SUPPLIER.name,
            contactName = "Pak Budi",
            entryType = DebtEntryType.GIVE_KASBON.name,
            paymentMethod = PaymentMethod.CASH.name,
            amount = 500_000.0,
            entryDateMillis = 1_000L
        )
        // Next day Pak Budi sells us 1,200,000 worth of goods:
        // Potong Saldo = 500,000 (settledAmount), Cash paid = 700,000, Unpaid = 0
        val purchaseWithOffset = WeighingTransaction(
            id = "tx2",
            sellerName = "Pak Budi",
            commodityName = "Kopi",
            totalPrice = 1_200_000.0,
            cashPaid = 700_000.0,
            bankPaid = 0.0,
            unpaidAmount = 0.0,
            settledAmount = 500_000.0,
            transactionDateMillis = 2_000L
        )

        val summary = PartyBalanceCalculator.computePartySummaries(
            contacts = emptyList(),
            purchases = listOf(purchaseWithOffset),
            sales = emptyList(),
            debtEntries = listOf(kasbon)
        ).single()

        // +500,000 (kasbon) - 500,000 (settledAmount obligation) = 0.0 (Lunas)
        assertEquals(0.0, summary.netBalance, 0.01)
        assertTrue(summary.isSettled)
        assertEquals(700_000.0, summary.cashFlowTotal, 0.01)
    }

    @Test
    fun buyerTitipanAndPotongSaldoOnSale_reconcilesToZero() {
        // Bos Jaya sends us 2,000,000 advance (Terima -> netBalance = -2,000,000 Utang Kita)
        val titipan = DebtLedgerEntry(
            id = "d_titipan",
            contactType = ContactType.BUYER.name,
            contactName = "Bos Jaya",
            entryType = DebtEntryType.RECEIVE_LOAN.name,
            paymentMethod = PaymentMethod.BANK.name,
            amount = 2_000_000.0,
            entryDateMillis = 1_000L
        )
        // We sell 3,500,000 to Bos Jaya: Potong Saldo = 2,000,000, Bank received = 1,000,000, Piutang = 500,000
        val sale = SalesTransaction(
            id = "s1",
            buyerName = "Bos Jaya",
            commodityName = "Kemiri",
            stockSoldKg = 100.0,
            actualSoldKg = 100.0,
            sellPricePerKg = 35_000.0,
            totalRevenue = 3_500_000.0,
            cashReceived = 0.0,
            bankReceived = 1_000_000.0,
            unpaidAmount = 500_000.0,
            settledAmount = 2_000_000.0,
            saleDateMillis = 2_000L
        )

        val summary = PartyBalanceCalculator.computePartySummaries(
            contacts = emptyList(),
            purchases = emptyList(),
            sales = listOf(sale),
            debtEntries = listOf(titipan)
        ).single()

        // -2,000,000 (titipan) + (500,000 + 2,000,000) = +500,000 Piutang
        assertEquals(500_000.0, summary.netBalance, 0.01)
        assertTrue(summary.isReceivable)
        assertEquals(1, summary.unpaidNoteCount)
    }

    @Test
    fun noteAllocationPlan_supportsAutoOldestFifoAndManualSelectionWithExcess() {
        val notes = listOf(
            UnpaidNoteCandidate("n2", isPurchase = true, dateMillis = 2000L, commodityName = "Kopi", totalValue = 400_000.0, currentUnpaid = 400_000.0, currentSettled = 0.0),
            UnpaidNoteCandidate("n1", isPurchase = true, dateMillis = 1000L, commodityName = "Kemiri", totalValue = 300_000.0, currentUnpaid = 300_000.0, currentSettled = 0.0)
        )

        // Auto oldest (FIFO) with 500,000: pays n1 (300k -> Lunas) then 200k of n2 (200k left)
        val fifoPlan = PartyBalanceCalculator.computeNoteAllocationPlan(
            actionMode = DebtActionMode.BAYAR,
            amount = 500_000.0,
            currentNetBalance = -700_000.0,
            candidates = notes,
            allocationMode = NoteAllocationMode.AUTO_OLDEST,
            selectedManualIds = emptySet()
        )
        assertEquals(2, fifoPlan.allocations.size)
        assertEquals("n1", fifoPlan.allocations[0].note.noteId)
        assertEquals(300_000.0, fifoPlan.allocations[0].allocatedAmount, 0.01)
        assertTrue(fifoPlan.allocations[0].willBecomePaid)
        assertEquals("n2", fifoPlan.allocations[1].note.noteId)
        assertEquals(200_000.0, fifoPlan.allocations[1].allocatedAmount, 0.01)
        assertEquals(200_000.0, fifoPlan.allocations[1].remainingAfter, 0.01)
        assertEquals(0.0, fifoPlan.excessAmount, 0.01)
        assertEquals(-200_000.0, fifoPlan.balanceAfter, 0.01)

        // Manual selection of only n2 with 500,000: pays n2 (400k -> Lunas) + 100k excess
        val manualPlan = PartyBalanceCalculator.computeNoteAllocationPlan(
            actionMode = DebtActionMode.BAYAR,
            amount = 500_000.0,
            currentNetBalance = -700_000.0,
            candidates = notes,
            allocationMode = NoteAllocationMode.MANUAL,
            selectedManualIds = setOf("n2")
        )
        assertEquals(1, manualPlan.allocations.size)
        assertEquals("n2", manualPlan.allocations[0].note.noteId)
        assertEquals(400_000.0, manualPlan.totalAllocatedToNotes, 0.01)
        assertEquals(100_000.0, manualPlan.excessAmount, 0.01)
        assertEquals(-200_000.0, manualPlan.balanceAfter, 0.01)
    }

    @Test
    fun initialContactBalances_combineIntoSingleSignedNetBalance() {
        val contact = CustomerContact(
            id = "c1",
            contactType = ContactType.SUPPLIER.name,
            name = "Ibu Sari",
            initialReceivable = 350_000.0,
            initialPayable = 100_000.0
        )
        val summary = PartyBalanceCalculator.computePartySummaries(
            contacts = listOf(contact),
            purchases = emptyList(),
            sales = emptyList(),
            debtEntries = emptyList()
        ).single()

        assertEquals(250_000.0, summary.netBalance, 0.01)
        assertEquals(250_000.0, summary.currentReceivable, 0.01)
        assertEquals(0.0, summary.currentPayable, 0.01)
    }
}
