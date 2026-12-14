package com.example.util

import com.example.data.model.BusinessProfile
import com.example.data.model.DebtEntryType
import com.example.data.model.DebtLedgerEntry
import com.example.data.model.DeductionType
import com.example.data.model.DeliveryNote
import com.example.data.model.PaymentMethod
import com.example.data.model.ReceiptThemeMode
import com.example.data.model.StorePurchase
import com.example.data.model.StoreSale
import com.example.data.model.StoreStockAdjustment
import com.example.data.model.StoreStockAdjustmentType
import com.example.data.model.WeighingDraft
import com.example.data.model.WeighingTransaction
import com.example.domain.CommodityRules
import com.example.domain.Formatters
import com.example.domain.LinkedNoteAllocationDetail
import com.example.domain.MergedWeighingReceiptData
import com.example.domain.PartyBalanceFooter
import com.example.domain.ReceiptDataBuilder
import com.example.domain.ReceiptPaymentHistoryItem
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class ReceiptSampleMode(val label: String, val themeMode: ReceiptThemeMode) {
    TIMBANG("Nota Timbang", ReceiptThemeMode.HASIL_BUMI),
    GABUNGAN("Nota Gabungan", ReceiptThemeMode.HASIL_BUMI),
    KEUANGAN("Nota Keuangan", ReceiptThemeMode.HASIL_BUMI),
    DRAFT("Draft Timbang", ReceiptThemeMode.HASIL_BUMI),
    TOKO_INVOICE("Invoice Toko", ReceiptThemeMode.STORE),
    TOKO_SURAT_JALAN("Surat Jalan", ReceiptThemeMode.STORE),
    TOKO_BELI_STOK("Beli Stok", ReceiptThemeMode.STORE),
    TOKO_VOUCHER("Voucher Stok", ReceiptThemeMode.STORE)
}

data class ReceiptWeightCellItem(
    val indexLabel: String,
    val weightText: String
)

data class ReceiptLineItem(
    val title: String,
    val detailLines: List<String> = emptyList(),
    val leftFormula: String = "",
    val rightAmount: String = ""
)

data class ReceiptSummaryRow(
    val label: String,
    val value: String,
    val emphasized: Boolean = false
)

/**
 * Unified receipt document model consumed by ReceiptCanvasRenderer so every PNG export and
 * in-app preview (Weighing, Merged, Draft, Financial Mutation, Store Sale, Delivery Note)
 * follows the user's active ReceiptDesignPreset seamlessly.
 */
data class ReceiptDocumentPayload(
    val businessName: String,
    val businessAddress: String,
    val businessPhone: String,
    val receiptTitle: String,
    val partyLabel: String,
    val partyValue: String,
    val dateTimeText: String,
    val commodityLabel: String,
    val commodityValue: String,
    val itemsSectionTitle: String,
    val weightCells: List<ReceiptWeightCellItem> = emptyList(),
    val lineItems: List<ReceiptLineItem> = emptyList(),
    val summaryRows: List<ReceiptSummaryRow> = emptyList(),
    val grandTotalLabel: String = "",
    val grandTotalValue: String = "",
    val paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
    val extraPaymentLines: List<ReceiptSummaryRow> = emptyList(),
    val unpaidLabel: String = "",
    val unpaidValue: String = "",
    val partyBalance: PartyBalanceFooter? = null,
    val extraFooterNote: String = ""
) {
    companion object {
        private val qtyFmt = DecimalFormat("0.##", DecimalFormatSymbols(Locale("id", "ID")))

        fun fromWeighingTransaction(
            transaction: WeighingTransaction,
            profile: BusinessProfile,
            paymentHistory: List<ReceiptPaymentHistoryItem> = emptyList(),
            partyNetBalance: Double? = null
        ): ReceiptDocumentPayload {
            val rounding = CommodityRules.resolveRoundingBreakdown(
                rawSubtotal = transaction.netWeightKg * transaction.pricePerKg,
                finalTotal = transaction.totalPrice
            )
            val cells = transaction.weights.indices.map { i ->
                val cellNo = transaction.weightCellIndices.getOrElse(i) { (i + 1).toLong() }
                ReceiptWeightCellItem(
                    indexLabel = "#$cellNo",
                    weightText = "${Formatters.formatWeightPlain(transaction.weights[i])} kg"
                )
            }
            val summary = buildList {
                add(ReceiptSummaryRow("Berat Bruto", Formatters.formatKg(transaction.grossWeightKg)))
                add(ReceiptSummaryRow("Jumlah Karung", "${transaction.sackCount} karung"))
                if (transaction.autoSackDeductionKg > 0.0) {
                    val perSack = Formatters.formatWeightPlain(transaction.sackTarePerSackKg)
                    add(
                        ReceiptSummaryRow(
                            "Pot. Karung ($perSack kg/krg)",
                            "-${Formatters.formatKg(transaction.autoSackDeductionKg)}"
                        )
                    )
                }
                val dedDesc = if (transaction.resolvedDeductionType() == DeductionType.PERCENT) {
                    "${Formatters.formatWeightPlain(transaction.deductionValue)}% (${Formatters.formatKg(transaction.deductionKg)})"
                } else {
                    Formatters.formatKg(transaction.deductionKg)
                }
                add(ReceiptSummaryRow("Potongan", dedDesc))
                add(ReceiptSummaryRow("Berat Netto", Formatters.formatKg(transaction.netWeightKg), emphasized = true))
                add(ReceiptSummaryRow("Harga / Kg", Formatters.formatRupiah(transaction.pricePerKg)))
                if (rounding.hasRounding) {
                    add(ReceiptSummaryRow("Subtotal", Formatters.formatRupiah(rounding.rawSubtotal)))
                    add(ReceiptSummaryRow("Pembulatan", Formatters.formatSignedRupiah(rounding.roundingAdjustment)))
                }
            }

            val fallbackPay = buildList {
                if (paymentHistory.isEmpty()) {
                    val nonOffsetSettled = (transaction.settledAmount - transaction.totalOffsetAmount).coerceAtLeast(0.0)
                    if (nonOffsetSettled > 0.5) {
                        add(ReceiptSummaryRow("Potong Saldo", Formatters.formatRupiah(nonOffsetSettled)))
                    }
                    transaction.noteOffsets.forEach { off ->
                        if (off.amount > 0.5) {
                            add(
                                ReceiptSummaryRow(
                                    "Potong Nota (${off.counterpartLabel.ifBlank { "Nota Lain" }})",
                                    Formatters.formatRupiah(off.amount)
                                )
                            )
                        }
                    }
                    if (transaction.cashPaid > 0.0) {
                        val lbl = if (transaction.cashAccountName.isNotBlank()) "Bayar Tunai (${transaction.cashAccountName})" else "Bayar Tunai"
                        add(ReceiptSummaryRow(lbl, Formatters.formatRupiah(transaction.cashPaid)))
                    }
                    if (transaction.bankPaid > 0.0) {
                        val lbl = if (transaction.bankAccountName.isNotBlank()) "Bayar Bank (${transaction.bankAccountName})" else "Bayar Bank"
                        add(ReceiptSummaryRow(lbl, Formatters.formatRupiah(transaction.bankPaid)))
                        if (transaction.bankTransferDetail.isNotBlank()) {
                            add(ReceiptSummaryRow("Transfer", transaction.bankTransferDetail))
                        }
                    }
                }
            }

            return ReceiptDocumentPayload(
                businessName = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" },
                businessAddress = profile.businessAddress,
                businessPhone = profile.businessPhone,
                receiptTitle = "STRUK NOTA TIMBANG",
                partyLabel = "Penjual",
                partyValue = transaction.sellerName,
                dateTimeText = Formatters.formatDateTime(transaction.transactionDateMillis),
                commodityLabel = "Barang",
                commodityValue = transaction.commodityName,
                itemsSectionTitle = "Rincian Timbangan (${transaction.weights.size} kotak)",
                weightCells = cells,
                summaryRows = summary,
                grandTotalLabel = if (rounding.hasRounding) "TOTAL AKHIR" else "TOTAL HARGA",
                grandTotalValue = Formatters.formatRupiah(transaction.totalPrice),
                paymentHistory = paymentHistory,
                extraPaymentLines = fallbackPay,
                unpaidLabel = if (transaction.unpaidAmount > 0.5) "Sisa Belum Bayar" else "",
                unpaidValue = if (transaction.unpaidAmount > 0.5) Formatters.formatRupiah(transaction.unpaidAmount) else "",
                partyBalance = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
            )
        }

        fun fromMergedReceipt(
            merged: MergedWeighingReceiptData,
            profile: BusinessProfile,
            partyNetBalance: Double? = null
        ): ReceiptDocumentPayload {
            val items = merged.lines.map { line ->
                ReceiptLineItem(
                    title = line.titleLine,
                    detailLines = line.detailLines,
                    leftFormula = line.netPriceLine.ifBlank { line.formulaLine },
                    rightAmount = line.subtotalText.ifBlank { Formatters.formatRupiah(line.totalPrice) }
                )
            }
            val summary = buildList {
                add(ReceiptSummaryRow("Total Item", "${merged.lines.size} transaksi"))
                add(ReceiptSummaryRow("Total Berat Netto", Formatters.formatKg(merged.totalNetWeightKg), emphasized = true))
                add(ReceiptSummaryRow("Status Bayar", merged.resolvePaymentStatusLabel(), emphasized = true))
            }
            val fallbackPay = buildList {
                if (merged.paymentHistory.isEmpty()) {
                    if (merged.totalSettled > 0.5) {
                        add(ReceiptSummaryRow("Potong Saldo", Formatters.formatRupiah(merged.totalSettled)))
                    }
                    if (merged.totalCashPaid > 0.5) {
                        add(ReceiptSummaryRow("Bayar Tunai", Formatters.formatRupiah(merged.totalCashPaid)))
                    }
                    if (merged.totalBankPaid > 0.5) {
                        add(ReceiptSummaryRow("Bayar Bank", Formatters.formatRupiah(merged.totalBankPaid)))
                    }
                }
            }
            return ReceiptDocumentPayload(
                businessName = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" },
                businessAddress = profile.businessAddress,
                businessPhone = profile.businessPhone,
                receiptTitle = merged.title.ifBlank { "NOTA GABUNGAN" }.uppercase(),
                partyLabel = "Penjual",
                partyValue = merged.sellerName,
                dateTimeText = Formatters.formatDateTime(merged.receiptDateMillis),
                commodityLabel = "Ringkasan",
                commodityValue = "${merged.lines.size} item timbangan",
                itemsSectionTitle = "Rincian Nota Gabungan",
                lineItems = items,
                summaryRows = summary,
                grandTotalLabel = "TOTAL GABUNGAN",
                grandTotalValue = Formatters.formatRupiah(merged.grandTotal),
                paymentHistory = merged.paymentHistory,
                extraPaymentLines = fallbackPay,
                unpaidLabel = if (merged.totalUnpaid > 0.5) "Sisa Belum Bayar" else "",
                unpaidValue = if (merged.totalUnpaid > 0.5) Formatters.formatRupiah(merged.totalUnpaid) else "",
                partyBalance = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
            )
        }

        fun fromDraft(
            draft: WeighingDraft,
            profile: BusinessProfile
        ): ReceiptDocumentPayload {
            val cells = draft.weights.indices.map { i ->
                val cellNo = draft.weightCellIndices.getOrElse(i) { (i + 1).toLong() }
                ReceiptWeightCellItem(
                    indexLabel = "#$cellNo",
                    weightText = "${Formatters.formatWeightPlain(draft.weights[i])} kg"
                )
            }
            val summary = buildList {
                add(ReceiptSummaryRow("Berat Bruto", Formatters.formatKg(draft.grossWeightKg)))
                add(ReceiptSummaryRow("Jumlah Karung", "${draft.sackCount} karung"))
                if (draft.autoSackDeductionKg > 0.0) {
                    val perSack = Formatters.formatWeightPlain(draft.sackTarePerSackKg)
                    add(ReceiptSummaryRow("Pot. Karung ($perSack kg/krg)", "-${Formatters.formatKg(draft.autoSackDeductionKg)}"))
                }
                add(ReceiptSummaryRow("Berat Setelah Karung", Formatters.formatKg(draft.netAfterSackKg), emphasized = true))
                if (draft.createdByDeviceName.isNotBlank()) {
                    add(ReceiptSummaryRow("Ditimbang Oleh", draft.createdByDeviceName))
                }
                if (draft.note.isNotBlank()) {
                    add(ReceiptSummaryRow("Catatan", draft.note))
                }
            }
            return ReceiptDocumentPayload(
                businessName = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" },
                businessAddress = profile.businessAddress,
                businessPhone = profile.businessPhone,
                receiptTitle = "SLIP DRAFT TIMBANGAN",
                partyLabel = "Penjual",
                partyValue = draft.partyName,
                dateTimeText = Formatters.formatDateTime(draft.weighingDateMillis),
                commodityLabel = "Barang",
                commodityValue = draft.commodityName,
                itemsSectionTitle = "Rincian Berat (${draft.weights.size} kotak)",
                weightCells = cells,
                summaryRows = summary,
                grandTotalLabel = "NETTO SEMENTARA",
                grandTotalValue = Formatters.formatKg(draft.netAfterSackKg),
                extraFooterNote = "Draft timbangan — harga & pelunasan menunggu verifikasi Admin."
            )
        }

        fun fromFinancialMutation(
            entry: DebtLedgerEntry,
            profile: BusinessProfile,
            contactPhone: String = "",
            linkedNotes: List<LinkedNoteAllocationDetail> = emptyList(),
            partyNetBalance: Double? = null
        ): ReceiptDocumentPayload {
            val typeTitle = when (entry.resolvedEntryType()) {
                DebtEntryType.RECEIVE_RECEIVABLE -> "TERIMA BAYAR PIUTANG"
                DebtEntryType.GIVE_KASBON -> "BERI PINJAMAN / KASBON"
                DebtEntryType.PAY_PAYABLE -> "PEMBAYARAN UTANG"
                DebtEntryType.RECEIVE_LOAN -> "TERIMA TITIPAN / SIMPANAN"
            }
            val methodLabel = when (entry.resolvedPaymentMethod()) {
                PaymentMethod.CASH -> if (entry.accountName.isNotBlank()) "Tunai (${entry.accountName})" else "Tunai"
                PaymentMethod.BANK -> if (entry.accountName.isNotBlank()) "Transfer Bank (${entry.accountName})" else "Transfer Bank"
            }
            val linkedItems = linkedNotes.mapIndexed { idx, detail ->
                val s = detail.summary
                ReceiptLineItem(
                    title = "${idx + 1}. ${s.commodityName} (${Formatters.formatDateShort(s.dateMillis)})",
                    detailLines = listOf("Status: ${s.statusLabel}"),
                    leftFormula = "${Formatters.formatKg(s.netWeightKg)} • Total ${Formatters.formatRupiah(s.totalAmount)}",
                    rightAmount = Formatters.formatRupiah(detail.allocatedAmount)
                )
            }
            val summary = buildList {
                add(ReceiptSummaryRow("Jenis Mutasi", typeTitle, emphasized = true))
                add(ReceiptSummaryRow("Metode Bayar", methodLabel))
                if (entry.bankTransferDetail.isNotBlank()) {
                    add(ReceiptSummaryRow("Detail Transfer", entry.bankTransferDetail))
                }
                if (contactPhone.isNotBlank()) {
                    add(ReceiptSummaryRow("Kontak", contactPhone))
                }
                if (entry.note.isNotBlank()) {
                    add(ReceiptSummaryRow("Keterangan", entry.note))
                }
            }
            return ReceiptDocumentPayload(
                businessName = profile.businessName.ifBlank { "NOTA TIMBANG HASIL BUMI" },
                businessAddress = profile.businessAddress,
                businessPhone = profile.businessPhone,
                receiptTitle = "BUKTI MUTASI KEUANGAN",
                partyLabel = "Nama Pihak",
                partyValue = entry.contactName,
                dateTimeText = Formatters.formatDateTime(entry.entryDateMillis),
                commodityLabel = "Transaksi",
                commodityValue = typeTitle,
                itemsSectionTitle = if (linkedItems.isNotEmpty()) "Alokasi Nota Terkait (${linkedItems.size})" else "",
                lineItems = linkedItems,
                summaryRows = summary,
                grandTotalLabel = "NOMINAL TRANSAKSI",
                grandTotalValue = Formatters.formatRupiah(entry.amount),
                partyBalance = ReceiptDataBuilder.buildPartyBalanceFooter(partyNetBalance)
            )
        }

        fun fromStoreSale(
            sale: StoreSale,
            profile: BusinessProfile,
            customExtraNote: String = ""
        ): ReceiptDocumentPayload {
            val items = sale.items.mapIndexed { idx, item ->
                ReceiptLineItem(
                    title = "${idx + 1}. ${item.productName}",
                    leftFormula = "${qtyFmt.format(item.qty)} ${item.unit} x ${Formatters.formatRupiah(item.unitPrice)}",
                    rightAmount = Formatters.formatRupiah(item.subtotal)
                )
            }
            val summary = buildList {
                if (sale.subtotalBeforeRounding > 0.5 && kotlin.math.abs(sale.roundingAdjustment) > 0.5) {
                    add(ReceiptSummaryRow("Subtotal", Formatters.formatRupiah(sale.subtotalBeforeRounding)))
                    add(ReceiptSummaryRow("Pembulatan", Formatters.formatSignedRupiah(sale.roundingAdjustment)))
                }
                if (sale.cashTendered > 0.5) {
                    add(ReceiptSummaryRow("Uang Diterima", Formatters.formatRupiah(sale.cashTendered)))
                }
                if (sale.cashChange > 0.5) {
                    add(ReceiptSummaryRow("Kembalian", Formatters.formatRupiah(sale.cashChange), emphasized = true))
                }
                if (sale.customerAddress.isNotBlank()) {
                    add(ReceiptSummaryRow("Alamat", sale.customerAddress))
                }
                if (sale.note.isNotBlank()) {
                    add(ReceiptSummaryRow("Catatan", sale.note))
                }
            }
            val payLines = buildList {
                if (sale.paymentAllocations.isNotEmpty()) {
                    sale.paymentAllocations.forEach { alloc ->
                        if (alloc.amount > 0.5) {
                            add(ReceiptSummaryRow("Bayar (${alloc.accountName.ifBlank { alloc.accountType }})", Formatters.formatRupiah(alloc.amount)))
                        }
                    }
                } else {
                    if (sale.cashReceived > 0.5) add(ReceiptSummaryRow("Bayar Tunai", Formatters.formatRupiah(sale.cashReceived)))
                    if (sale.bankReceived > 0.5) add(ReceiptSummaryRow("Bayar Transfer", Formatters.formatRupiah(sale.bankReceived)))
                }
                if (sale.settledAmount > 0.5) {
                    add(ReceiptSummaryRow("Potong Saldo", Formatters.formatRupiah(sale.settledAmount)))
                }
                if (sale.bankTransferDetail.isNotBlank()) {
                    add(ReceiptSummaryRow("Info Transfer", sale.bankTransferDetail))
                }
            }
            return ReceiptDocumentPayload(
                businessName = profile.businessName.ifBlank { "TOKO & GUDANG" },
                businessAddress = profile.businessAddress,
                businessPhone = profile.businessPhone,
                receiptTitle = if (sale.deferredDelivery) "INVOICE TOKO (D/O)" else "INVOICE PENJUALAN TOKO",
                partyLabel = "Pelanggan",
                partyValue = sale.customerName,
                dateTimeText = Formatters.formatDateTime(sale.saleDateMillis),
                commodityLabel = "No. Order",
                commodityValue = sale.orderNumber.ifBlank { "-" },
                itemsSectionTitle = "Daftar Barang (${sale.items.size} item)",
                lineItems = items,
                summaryRows = summary,
                grandTotalLabel = "TOTAL TAGIHAN",
                grandTotalValue = Formatters.formatRupiah(sale.totalAmount),
                extraPaymentLines = payLines,
                unpaidLabel = if (sale.unpaidAmount > 0.5) "Sisa Belum Bayar" else "",
                unpaidValue = if (sale.unpaidAmount > 0.5) Formatters.formatRupiah(sale.unpaidAmount) else "",
                extraFooterNote = customExtraNote.trim()
            )
        }

        fun fromDeliveryNote(
            note: DeliveryNote,
            profile: BusinessProfile,
            customExtraNote: String = ""
        ): ReceiptDocumentPayload {
            val items = note.items.mapIndexed { idx, item ->
                ReceiptLineItem(
                    title = "${idx + 1}. ${item.productName}",
                    leftFormula = "Order: ${qtyFmt.format(item.orderedQty)} ${item.unit}",
                    rightAmount = "Antar: ${qtyFmt.format(item.deliveredQty)} ${item.unit}"
                )
            }
            val summary = buildList {
                add(ReceiptSummaryRow("Penerima", note.recipientName.ifBlank { note.customerName }))
                if (note.destinationAddress.isNotBlank()) {
                    add(ReceiptSummaryRow("Alamat Tujuan", note.destinationAddress))
                }
                if (note.recipientPhone.isNotBlank()) {
                    add(ReceiptSummaryRow("Telp Penerima", note.recipientPhone))
                }
                if (note.note.isNotBlank()) {
                    add(ReceiptSummaryRow("Catatan", note.note))
                }
                if (note.forwardedDeductionNote.isNotBlank()) {
                    add(ReceiptSummaryRow("Info Pengiriman", note.forwardedDeductionNote))
                }
            }
            val totalQty = note.items.sumOf { it.deliveredQty }
            return ReceiptDocumentPayload(
                businessName = profile.businessName.ifBlank { "TOKO & GUDANG" },
                businessAddress = profile.businessAddress,
                businessPhone = profile.businessPhone,
                receiptTitle = if (note.partialDelivery) "SURAT JALAN (PARSIAL)" else "SURAT JALAN / ANTARAN",
                partyLabel = "Pelanggan",
                partyValue = note.customerName,
                dateTimeText = Formatters.formatDateTime(note.deliveryDateMillis),
                commodityLabel = "No. Surat Jalan",
                commodityValue = note.deliveryNumber,
                itemsSectionTitle = "Barang Diantar (${note.items.size} item)",
                lineItems = items,
                summaryRows = summary,
                grandTotalLabel = "TOTAL QTY ANTAR",
                grandTotalValue = "${qtyFmt.format(totalQty)} item",
                extraFooterNote = customExtraNote.trim().ifBlank { "Harap periksa jumlah barang saat diterima." }
            )
        }

        fun fromStorePurchase(
            purchase: StorePurchase,
            profile: BusinessProfile
        ): ReceiptDocumentPayload {
            val items = purchase.items.mapIndexed { idx, item ->
                ReceiptLineItem(
                    title = "${idx + 1}. ${item.productName}",
                    leftFormula = "${qtyFmt.format(item.qty)} ${item.unit} x ${Formatters.formatRupiah(item.buyPrice)}",
                    rightAmount = Formatters.formatRupiah(item.subtotal)
                )
            }
            val summary = buildList {
                add(ReceiptSummaryRow("Jumlah Item", "${purchase.items.size} jenis barang"))
                if (purchase.note.isNotBlank()) {
                    add(ReceiptSummaryRow("Catatan / Faktur", purchase.note))
                }
            }
            val payLines = buildList {
                if (purchase.paymentAllocations.isNotEmpty()) {
                    purchase.paymentAllocations.forEach { alloc ->
                        if (alloc.amount > 0.5) {
                            val prefix = if (alloc.isBank) "Transfer" else "Tunai"
                            add(ReceiptSummaryRow("$prefix (${alloc.accountName.ifBlank { alloc.accountType }})", Formatters.formatRupiah(alloc.amount)))
                        }
                    }
                } else {
                    if (purchase.cashPaid > 0.5) {
                        add(ReceiptSummaryRow("Bayar Tunai (${purchase.cashAccountName.ifBlank { "Kas" }})", Formatters.formatRupiah(purchase.cashPaid)))
                    }
                    if (purchase.bankPaid > 0.5) {
                        add(ReceiptSummaryRow("Transfer Bank (${purchase.bankAccountName.ifBlank { "Bank" }})", Formatters.formatRupiah(purchase.bankPaid)))
                    }
                }
                purchase.noteOffsets.forEach { off ->
                    if (off.amount > 0.5) {
                        add(ReceiptSummaryRow("Potong Nota (${off.counterpartLabel.ifBlank { "Nota" }})", Formatters.formatRupiah(off.amount)))
                    }
                }
                if (purchase.settledAmount > 0.5) {
                    add(ReceiptSummaryRow("Bayar Susulan", Formatters.formatRupiah(purchase.settledAmount)))
                }
            }
            return ReceiptDocumentPayload(
                businessName = profile.businessName.ifBlank { "TOKO & GUDANG" },
                businessAddress = profile.businessAddress,
                businessPhone = profile.businessPhone,
                receiptTitle = "NOTA PEMBELIAN STOK",
                partyLabel = "Supplier",
                partyValue = purchase.supplierName.ifBlank { "Supplier Umum" },
                dateTimeText = Formatters.formatDateTime(purchase.purchaseDateMillis),
                commodityLabel = "No. Faktur",
                commodityValue = purchase.voucherNumber.ifBlank { "BLI" },
                itemsSectionTitle = "Barang Dibeli (${purchase.items.size} item)",
                lineItems = items,
                summaryRows = summary,
                grandTotalLabel = "TOTAL PEMBELIAN",
                grandTotalValue = Formatters.formatRupiah(purchase.totalAmount),
                extraPaymentLines = payLines,
                unpaidLabel = if (purchase.unpaidAmount > 0.5) "Sisa Utang Supplier" else "",
                unpaidValue = if (purchase.unpaidAmount > 0.5) Formatters.formatRupiah(purchase.unpaidAmount) else "",
                extraFooterNote = "Bukti pencatatan pembelian & penambahan stok gudang."
            )
        }

        fun fromStoreStockAdjustment(
            adjustment: StoreStockAdjustment,
            profile: BusinessProfile,
            hideFifoCost: Boolean = false
        ): ReceiptDocumentPayload {
            val isManufacture = adjustment.resolvedType() == StoreStockAdjustmentType.MANUFACTURE
            val items = buildList {
                add(
                    ReceiptLineItem(
                        title = if (isManufacture) "1. Barang Sumber (Keluar)" else "1. Barang Hilang / Rusak",
                        detailLines = listOf(adjustment.sourceProductName),
                        leftFormula = "Qty Keluar",
                        rightAmount = "${qtyFmt.format(adjustment.sourceQty)} ${adjustment.sourceUnit}"
                    )
                )
                if (isManufacture) {
                    add(
                        ReceiptLineItem(
                            title = "2. Barang Hasil (Masuk)",
                            detailLines = listOf(adjustment.targetProductName),
                            leftFormula = "Qty Masuk",
                            rightAmount = "${qtyFmt.format(adjustment.targetQty)} ${adjustment.targetUnit}"
                        )
                    )
                }
            }
            val summary = buildList {
                add(
                    ReceiptSummaryRow(
                        "Tipe Voucher",
                        if (isManufacture) "Manufaktur / Rubah Satuan" else "Lapor Hilang / Rusak",
                        emphasized = true
                    )
                )
                if (!hideFifoCost && adjustment.totalFifoCost > 0.5) {
                    add(ReceiptSummaryRow("Modal FIFO Keluar", Formatters.formatRupiah(adjustment.totalFifoCost)))
                }
                if (isManufacture && !hideFifoCost && adjustment.targetDerivedUnitCost > 0.5) {
                    add(
                        ReceiptSummaryRow(
                            "Modal Baru / ${adjustment.targetUnit}",
                            Formatters.formatRupiah(adjustment.targetDerivedUnitCost),
                            emphasized = true
                        )
                    )
                }
                if (adjustment.reason.isNotBlank()) {
                    add(ReceiptSummaryRow("Keterangan", adjustment.reason))
                }
            }
            return ReceiptDocumentPayload(
                businessName = profile.businessName.ifBlank { "TOKO & GUDANG" },
                businessAddress = profile.businessAddress,
                businessPhone = profile.businessPhone,
                receiptTitle = if (isManufacture) "VOUCHER MANUFAKTUR STOK" else "VOUCHER LAPOR HILANG / RUSAK",
                partyLabel = "Jenis Voucher",
                partyValue = if (isManufacture) "Manufaktur / Rubah Satuan" else "Lapor Hilang / Rusak",
                dateTimeText = Formatters.formatDateTime(adjustment.adjustmentDateMillis),
                commodityLabel = "No. Voucher",
                commodityValue = adjustment.voucherNumber.ifBlank { "ADJ" },
                itemsSectionTitle = "Rincian Penyesuaian Stok",
                lineItems = items,
                summaryRows = summary,
                grandTotalLabel = if (isManufacture) "HASIL KONVERSI" else if (!hideFifoCost) "NILAI KERUGIAN FIFO" else "QTY DILAPORKAN",
                grandTotalValue = when {
                    isManufacture -> "${qtyFmt.format(adjustment.targetQty)} ${adjustment.targetUnit}"
                    !hideFifoCost -> Formatters.formatRupiah(adjustment.totalFifoCost)
                    else -> "${qtyFmt.format(adjustment.sourceQty)} ${adjustment.sourceUnit}"
                },
                extraFooterNote = "Dokumen internal penyesuaian stok gudang."
            )
        }

        fun samplePayload(
            mode: ReceiptSampleMode,
            profile: BusinessProfile,
            manyItemsSimulation: Boolean = false
        ): ReceiptDocumentPayload {
            val now = System.currentTimeMillis()
            val safeProfile = profile.copy(
                businessName = profile.businessName.ifBlank { "UD. SUMBER HASIL BUMI" },
                businessAddress = profile.businessAddress.ifBlank { "Jl. Raya Pasar Sentral No. 18" },
                businessPhone = profile.businessPhone.ifBlank { "0812-3456-7890" }
            )
            return when (mode) {
                ReceiptSampleMode.TIMBANG -> {
                    val cellCount = if (manyItemsSimulation) 24 else 4
                    val cells = (1..cellCount).map { idx ->
                        val w = 47.0 + ((idx * 3) % 8) * 0.5
                        ReceiptWeightCellItem("#$idx", "${Formatters.formatWeightPlain(w)} kg")
                    }
                    val totalGross = if (manyItemsSimulation) 1184.5 else 201.0
                    val totalNet = if (manyItemsSimulation) 1172.5 else 199.0
                    val totalPriceText = if (manyItemsSimulation) "Rp 134.837.500" else "Rp 22.885.000"
                    ReceiptDocumentPayload(
                        businessName = safeProfile.businessName,
                        businessAddress = safeProfile.businessAddress,
                        businessPhone = safeProfile.businessPhone,
                        receiptTitle = "STRUK NOTA TIMBANG",
                        partyLabel = "Penjual",
                        partyValue = "Pak Hendra Wijaya",
                        dateTimeText = Formatters.formatDateTime(now),
                        commodityLabel = "Barang",
                        commodityValue = "Cengkeh Kering Super",
                        itemsSectionTitle = "Rincian Timbangan ($cellCount kotak)",
                        weightCells = cells,
                        summaryRows = listOf(
                            ReceiptSummaryRow("Berat Bruto", Formatters.formatKg(totalGross)),
                            ReceiptSummaryRow("Jumlah Karung", "$cellCount karung"),
                            ReceiptSummaryRow("Pot. Karung (0.5 kg/krg)", "-${Formatters.formatKg(cellCount * 0.5)}"),
                            ReceiptSummaryRow("Berat Netto", Formatters.formatKg(totalNet), emphasized = true),
                            ReceiptSummaryRow("Harga / Kg", "Rp 115.000"),
                            ReceiptSummaryRow("Subtotal", totalPriceText)
                        ),
                        grandTotalLabel = "TOTAL AKHIR",
                        grandTotalValue = totalPriceText,
                        paymentHistory = listOf(
                            ReceiptPaymentHistoryItem(
                                dateMillis = now - 3600_000L,
                                label = "Bayar Tunai (Kas Utama)",
                                amount = 10_000_000.0
                            ),
                            ReceiptPaymentHistoryItem(
                                dateMillis = now,
                                label = "Bayar Bank (BRI)",
                                amount = if (manyItemsSimulation) 124_837_500.0 else 12_885_000.0,
                                detail = "Transfer BRI a.n. HENDRA"
                            )
                        ),
                        partyBalance = PartyBalanceFooter(
                            label = "Sisa Simpanan",
                            amount = 1_250_000.0,
                            isCustomerDebt = false
                        )
                    )
                }

                ReceiptSampleMode.GABUNGAN -> {
                    val baseLines = listOf(
                        ReceiptLineItem("1. Cengkeh [09:15]", listOf("Bruto 25.0 - 0.5 kg (1 krg)"), "24.5 kg x 115.000", "Rp 2.817.500"),
                        ReceiptLineItem("2. Kopi Robusta [10:40]", listOf("Bruto 40.0 - 1.0 kg (2 krg)"), "39.0 kg x 58.000", "Rp 2.262.000")
                    )
                    val allLines = if (manyItemsSimulation) {
                        val commodities = listOf("Cengkeh", "Kopi Robusta", "Kemiri Kupas", "Kakao Kering", "Lada Putih", "Pala Biji", "Vanili", "Kopra")
                        (1..10).map { i ->
                            val c = commodities[(i - 1) % commodities.size]
                            ReceiptLineItem("$i. $c [0${8 + (i % 4)}:${10 + i * 3}]", listOf("Bruto ${30 + i * 2}.0 - 1.0 kg (2 krg)"), "${29 + i * 2}.0 kg x 65.000", "Rp ${2 + i}.150.000")
                        }
                    } else baseLines
                    ReceiptDocumentPayload(
                        businessName = safeProfile.businessName,
                        businessAddress = safeProfile.businessAddress,
                        businessPhone = safeProfile.businessPhone,
                        receiptTitle = "NOTA GABUNGAN ECERAN",
                        partyLabel = "Penjual",
                        partyValue = "Ibu Siti Rahma",
                        dateTimeText = Formatters.formatDateTime(now),
                        commodityLabel = "Ringkasan",
                        commodityValue = "${allLines.size} item timbangan",
                        itemsSectionTitle = "Rincian Nota Gabungan (${allLines.size} transaksi)",
                        lineItems = allLines,
                        summaryRows = listOf(
                            ReceiptSummaryRow("Total Item", "${allLines.size} transaksi"),
                            ReceiptSummaryRow("Total Berat Netto", if (manyItemsSimulation) "380,0 kg" else "63,5 kg", emphasized = true),
                            ReceiptSummaryRow("Status Bayar", "LUNAS", emphasized = true)
                        ),
                        grandTotalLabel = "TOTAL GABUNGAN",
                        grandTotalValue = if (manyItemsSimulation) "Rp 31.450.000" else "Rp 5.079.500",
                        paymentHistory = listOf(
                            ReceiptPaymentHistoryItem(
                                dateMillis = now,
                                label = "Bayar Tunai (Kas Utama)",
                                amount = if (manyItemsSimulation) 31_450_000.0 else 5_079_500.0
                            )
                        )
                    )
                }

                ReceiptSampleMode.KEUANGAN -> ReceiptDocumentPayload(
                    businessName = safeProfile.businessName,
                    businessAddress = safeProfile.businessAddress,
                    businessPhone = safeProfile.businessPhone,
                    receiptTitle = "BUKTI MUTASI KEUANGAN",
                    partyLabel = "Nama Pihak",
                    partyValue = "Pak Rahmat",
                    dateTimeText = Formatters.formatDateTime(now),
                    commodityLabel = "Transaksi",
                    commodityValue = "PEMBAYARAN UTANG",
                    itemsSectionTitle = "Alokasi Nota Terkait (${if (manyItemsSimulation) 6 else 1})",
                    lineItems = if (manyItemsSimulation) {
                        (1..6).map { i ->
                            ReceiptLineItem(
                                title = "$i. Cengkeh (${10 + i} Des 2026)",
                                detailLines = listOf("Status: LUNAS"),
                                leftFormula = "${50 + i * 10},0 kg • Total Rp ${5 + i}.500.000",
                                rightAmount = "Rp 2.500.000"
                            )
                        }
                    } else {
                        listOf(
                            ReceiptLineItem(
                                title = "1. Cengkeh (12 Des 2026)",
                                detailLines = listOf("Status: LUNAS"),
                                leftFormula = "120,0 kg • Total Rp 13.800.000",
                                rightAmount = "Rp 5.000.000"
                            )
                        )
                    },
                    summaryRows = listOf(
                        ReceiptSummaryRow("Jenis Mutasi", "Pembayaran Utang", emphasized = true),
                        ReceiptSummaryRow("Metode Bayar", "Transfer Bank (BRI)"),
                        ReceiptSummaryRow("Keterangan", "Pelunasan nota transaksi")
                    ),
                    grandTotalLabel = "NOMINAL TRANSAKSI",
                    grandTotalValue = if (manyItemsSimulation) "Rp 15.000.000" else "Rp 5.000.000",
                    partyBalance = PartyBalanceFooter(
                        label = "Sisa Utang",
                        amount = 2_500_000.0,
                        isCustomerDebt = true
                    )
                )

                ReceiptSampleMode.DRAFT -> {
                    val count = if (manyItemsSimulation) 20 else 2
                    ReceiptDocumentPayload(
                        businessName = safeProfile.businessName,
                        businessAddress = safeProfile.businessAddress,
                        businessPhone = safeProfile.businessPhone,
                        receiptTitle = "SLIP DRAFT TIMBANGAN",
                        partyLabel = "Penjual",
                        partyValue = "Pak Darman",
                        dateTimeText = Formatters.formatDateTime(now),
                        commodityLabel = "Barang",
                        commodityValue = "Kemiri Kupas",
                        itemsSectionTitle = "Rincian Berat ($count kotak)",
                        weightCells = (1..count).map { i ->
                            ReceiptWeightCellItem("#$i", "${Formatters.formatWeightPlain(44.0 + (i % 5) * 0.5)} kg")
                        },
                        summaryRows = listOf(
                            ReceiptSummaryRow("Berat Bruto", if (manyItemsSimulation) "910,0 kg" else "90,5 kg"),
                            ReceiptSummaryRow("Jumlah Karung", "$count karung"),
                            ReceiptSummaryRow("Berat Setelah Karung", if (manyItemsSimulation) "900,0 kg" else "89,5 kg", emphasized = true),
                            ReceiptSummaryRow("Ditimbang Oleh", "Staf Gudang 1")
                        ),
                        grandTotalLabel = "NETTO SEMENTARA",
                        grandTotalValue = if (manyItemsSimulation) "900,0 kg" else "89,5 kg",
                        extraFooterNote = "Menunggu verifikasi harga oleh Admin."
                    )
                }

                ReceiptSampleMode.TOKO_INVOICE -> {
                    val catalog = listOf(
                        Triple("Pupuk Urea 50kg", "5 zak x Rp 310.000", "Rp 1.550.000"),
                        Triple("Herbisida Roundup 1L", "4 btl x Rp 85.000", "Rp 340.000"),
                        Triple("Semen Tonasa 50kg", "10 zak x Rp 72.000", "Rp 720.000"),
                        Triple("Paku Kayu 7cm", "3 kg x Rp 24.000", "Rp 72.000"),
                        Triple("Cat Tembok 5kg Putih", "2 pail x Rp 145.000", "Rp 290.000"),
                        Triple("Karung Plastik 50kg", "25 lbr x Rp 3.500", "Rp 87.500"),
                        Triple("Tali Rafia Gulung Besar", "4 rol x Rp 18.000", "Rp 72.000"),
                        Triple("Beras Premium 25kg", "3 zak x Rp 345.000", "Rp 1.035.000"),
                        Triple("Minyak Goreng 2L", "6 pouch x Rp 36.000", "Rp 216.000"),
                        Triple("Gula Pasir 1kg", "12 bks x Rp 17.500", "Rp 210.000"),
                        Triple("Pipa PVC 3/4 Inch", "8 btg x Rp 28.000", "Rp 224.000"),
                        Triple("Kawat Bendrat", "5 kg x Rp 26.000", "Rp 130.000"),
                        Triple("Cangkul Baja Cap Buaya", "2 pcs x Rp 95.000", "Rp 190.000"),
                        Triple("Terpal A12 4x6m", "1 lbr x Rp 215.000", "Rp 215.000")
                    )
                    val shown = if (manyItemsSimulation) catalog else catalog.take(3)
                    ReceiptDocumentPayload(
                        businessName = safeProfile.businessName,
                        businessAddress = safeProfile.businessAddress,
                        businessPhone = safeProfile.businessPhone,
                        receiptTitle = "INVOICE PENJUALAN TOKO",
                        partyLabel = "Pelanggan",
                        partyValue = "Toko Makmur Jaya",
                        dateTimeText = Formatters.formatDateTime(now),
                        commodityLabel = "No. Order",
                        commodityValue = "TK-2026-088",
                        itemsSectionTitle = "Daftar Barang (${shown.size} item)",
                        lineItems = shown.mapIndexed { idx, (name, formula, amount) ->
                            ReceiptLineItem("${idx + 1}. $name", leftFormula = formula, rightAmount = amount)
                        },
                        summaryRows = listOf(
                            ReceiptSummaryRow("Subtotal", if (manyItemsSimulation) "Rp 5.351.500" else "Rp 2.610.000"),
                            ReceiptSummaryRow("Uang Diterima", if (manyItemsSimulation) "Rp 5.500.000" else "Rp 2.700.000"),
                            ReceiptSummaryRow("Kembalian", if (manyItemsSimulation) "Rp 148.500" else "Rp 90.000", emphasized = true)
                        ),
                        grandTotalLabel = "TOTAL TAGIHAN",
                        grandTotalValue = if (manyItemsSimulation) "Rp 5.351.500" else "Rp 2.610.000",
                        extraPaymentLines = listOf(
                            ReceiptSummaryRow("Bayar Tunai (Kas Toko)", if (manyItemsSimulation) "Rp 5.351.500" else "Rp 2.610.000")
                        )
                    )
                }

                ReceiptSampleMode.TOKO_SURAT_JALAN -> {
                    val items = if (manyItemsSimulation) {
                        (1..12).map { i ->
                            ReceiptLineItem(
                                title = "$i. Material Proyek Paket #$i",
                                leftFormula = "Order: ${10 + i} unit",
                                rightAmount = "Antar: ${8 + i} unit"
                            )
                        }
                    } else {
                        listOf(
                            ReceiptLineItem("1. Semen Tonasa 50kg", leftFormula = "Order: 20 zak", rightAmount = "Antar: 10 zak"),
                            ReceiptLineItem("2. Besi Beton 10mm", leftFormula = "Order: 15 btg", rightAmount = "Antar: 15 btg")
                        )
                    }
                    ReceiptDocumentPayload(
                        businessName = safeProfile.businessName,
                        businessAddress = safeProfile.businessAddress,
                        businessPhone = safeProfile.businessPhone,
                        receiptTitle = "SURAT JALAN / ANTARAN",
                        partyLabel = "Pelanggan",
                        partyValue = "CV. Bangun Karya",
                        dateTimeText = Formatters.formatDateTime(now),
                        commodityLabel = "No. Surat Jalan",
                        commodityValue = "SJ-2026-041",
                        itemsSectionTitle = "Barang Diantar (${items.size} item • Tanpa Harga)",
                        lineItems = items,
                        summaryRows = listOf(
                            ReceiptSummaryRow("Penerima", "Mandor Agus"),
                            ReceiptSummaryRow("Alamat Tujuan", "Jl. Poros Selatan KM 4"),
                            ReceiptSummaryRow("Telp Penerima", "0813-9876-5432")
                        ),
                        grandTotalLabel = "TOTAL QTY ANTAR",
                        grandTotalValue = if (manyItemsSimulation) "174 unit" else "25 item",
                        extraFooterNote = "Harap periksa jumlah barang saat diterima (Surat Jalan tanpa nominal harga)."
                    )
                }

                ReceiptSampleMode.TOKO_BELI_STOK -> {
                    val items = if (manyItemsSimulation) {
                        (1..10).map { i ->
                            ReceiptLineItem(
                                title = "$i. Stok Gudang Item #$i",
                                leftFormula = "${10 + i * 2} dos x Rp 120.000",
                                rightAmount = "Rp ${1 + i}.440.000"
                            )
                        }
                    } else {
                        listOf(
                            ReceiptLineItem("1. Pupuk NPK Mutiara 50kg", leftFormula = "20 zak x Rp 420.000", rightAmount = "Rp 8.400.000"),
                            ReceiptLineItem("2. Semen Tonasa 50kg", leftFormula = "50 zak x Rp 61.000", rightAmount = "Rp 3.050.000")
                        )
                    }
                    ReceiptDocumentPayload(
                        businessName = safeProfile.businessName,
                        businessAddress = safeProfile.businessAddress,
                        businessPhone = safeProfile.businessPhone,
                        receiptTitle = "NOTA PEMBELIAN STOK",
                        partyLabel = "Supplier",
                        partyValue = "PT. Distributor Agro Utama",
                        dateTimeText = Formatters.formatDateTime(now),
                        commodityLabel = "No. Faktur",
                        commodityValue = "BLI-2026-019",
                        itemsSectionTitle = "Barang Dibeli (${items.size} item)",
                        lineItems = items,
                        summaryRows = listOf(
                            ReceiptSummaryRow("Jumlah Item", "${items.size} jenis barang"),
                            ReceiptSummaryRow("Catatan / Faktur", "Pengiriman truk ekspedisi pagi")
                        ),
                        grandTotalLabel = "TOTAL PEMBELIAN",
                        grandTotalValue = if (manyItemsSimulation) "Rp 28.600.000" else "Rp 11.450.000",
                        extraPaymentLines = listOf(
                            ReceiptSummaryRow("Transfer (Bank BCA)", "Rp 7.000.000")
                        ),
                        unpaidLabel = "Sisa Utang Supplier",
                        unpaidValue = if (manyItemsSimulation) "Rp 21.600.000" else "Rp 4.450.000",
                        extraFooterNote = "Bukti pencatatan pembelian & penambahan stok gudang."
                    )
                }

                ReceiptSampleMode.TOKO_VOUCHER -> ReceiptDocumentPayload(
                    businessName = safeProfile.businessName,
                    businessAddress = safeProfile.businessAddress,
                    businessPhone = safeProfile.businessPhone,
                    receiptTitle = "VOUCHER MANUFAKTUR STOK",
                    partyLabel = "Petugas",
                    partyValue = "Admin Gudang",
                    dateTimeText = Formatters.formatDateTime(now),
                    commodityLabel = "No. Voucher",
                    commodityValue = "ADJ-2026-012",
                    itemsSectionTitle = "Rincian Penyesuaian Stok",
                    lineItems = listOf(
                        ReceiptLineItem("1. Barang Sumber (Keluar)", listOf("Beras Karung 50kg"), "Qty Keluar", "2 karung"),
                        ReceiptLineItem("2. Barang Hasil (Masuk)", listOf("Beras Eceran 1kg"), "Qty Masuk", "100 kg")
                    ),
                    summaryRows = listOf(
                        ReceiptSummaryRow("Tipe Voucher", "Manufaktur / Rubah Satuan", emphasized = true),
                        ReceiptSummaryRow("Modal FIFO Keluar", "Rp 1.280.000"),
                        ReceiptSummaryRow("Modal Baru / kg", "Rp 12.800", emphasized = true),
                        ReceiptSummaryRow("Keterangan", "Buka karung untuk jual eceran harian")
                    ),
                    grandTotalLabel = "HASIL KONVERSI",
                    grandTotalValue = "100 kg",
                    extraFooterNote = "Dokumen internal penyesuaian stok gudang."
                )
            }
        }
    }
}
