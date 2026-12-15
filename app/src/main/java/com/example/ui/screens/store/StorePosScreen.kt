package com.example.ui.screens.store

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ContactType
import com.example.data.model.CustomerContact
import com.example.data.model.DeliveryNote
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.StoreProduct
import com.example.data.model.StoreSale
import com.example.data.model.StoreSaleItem
import com.example.data.model.TeamOrder
import com.example.domain.CommodityRules
import com.example.domain.DeliveryNoteDeductionHelper
import com.example.domain.Formatters
import com.example.domain.PaymentAllocationHelper
import com.example.domain.StoreFilterEngine
import com.example.domain.StoreProductLedgerSummary
import com.example.domain.ThousandRoundingMode
import com.example.domain.TransferDetailFormatter
import com.example.data.model.MenuLayoutScope
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.DocumentationPhotoPickerCard
import com.example.ui.components.MultiAccountPaymentSection
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val WALK_IN_LABEL = "Pendatang / Tunai"

/**
 * Shared smart Qty input normalizer for POS Sales & Supplier Purchasing:
 * when the default value is "0" and the user types a digit (e.g. "05" or "50"),
 * automatically overwrites the default "0" with the typed digit ("5"),
 * while cleanly preserving decimal entry ("0." / "0,") and backspace to empty.
 */
internal fun applyCompactZeroQtyEdit(previousText: String, newRawText: String): String {
    val sanitized = buildString {
        var dotSeen = false
        for (ch in newRawText) {
            when {
                ch.isDigit() -> append(ch)
                (ch == '.' || ch == ',') && !dotSeen -> {
                    append('.')
                    dotSeen = true
                }
            }
        }
    }
    if (sanitized.isEmpty()) return ""
    if (previousText == "0") {
        if (sanitized == "00") return "0"
        if (sanitized == "0." || sanitized == ".0" || sanitized == ".") return "0."
        if (sanitized.length == 2 && sanitized.startsWith("0") && sanitized[1].isDigit()) {
            return sanitized.substring(1)
        }
        if (sanitized.length == 2 && sanitized.endsWith("0") && sanitized[0].isDigit()) {
            return sanitized.substring(0, 1)
        }
    }
    if (sanitized == ".") return "0."
    return sanitized
}

private data class PosCartLine(
    val lineKey: String = UUID.randomUUID().toString(),
    val productId: String,
    val productName: String,
    val unit: String,
    val buyPrice: Double,
    val qtyText: String,
    val unitPriceText: String,
    val customerLastPrice: Double? = null
) {
    val qty: Double get() = qtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val unitPrice: Double get() = unitPriceText.filter(Char::isDigit).toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val subtotal: Double get() = qty * unitPrice
}

enum class StorePosPaymentMode(val label: String) {
    CASH("Tunai"),
    BANK("Transfer Bank"),
    CREDIT("Tempo / Piutang")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorePosScreen(
    products: List<StoreProduct>,
    stockSummaries: Map<String, StoreProductLedgerSummary> = emptyMap(),
    salesHistory: List<StoreSale>,
    deliveryNotes: List<DeliveryNote> = emptyList(),
    teamOrders: List<TeamOrder> = emptyList(),
    contacts: List<CustomerContact>,
    financialAccounts: List<FinancialAccount>,
    isStaffRole: Boolean,
    canAdminWrite: Boolean,
    currentActorName: String,
    voicePrefillSaleTrigger: StorePosVoicePrefill? = null,
    onConsumeVoicePrefill: () -> Unit = {},
    onRequireUpgrade: (String) -> Unit,
    onSaveCustomerContact: (CustomerContact, (CustomerContact) -> Unit) -> Unit,
    onSubmitSale: (StoreSale, (StoreSale) -> Unit) -> Unit,
    onOpenReceiptPreview: (StoreSale) -> Unit,
    onOpenDeliveryNoteDialog: (StoreSale) -> Unit,
    onForwardSaleToStaff: ((StoreSale) -> Unit)? = null,
    onInspectSaleDetail: ((StoreSale) -> Unit)? = null,
    initialCustomerName: String? = null,
    onConsumeInitialCustomerName: () -> Unit = {},
    onReturnAfterSave: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val adaptive = LocalAdaptiveLayout.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Customer dropdown: null = Pendatang / Tunai (default!)
    var selectedContact by remember { mutableStateOf<CustomerContact?>(null) }
    var customerDropdownOpen by remember { mutableStateOf(false) }
    var walkInOptionalName by remember { mutableStateOf("") }
    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var showProductPicker by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    val cart = remember { mutableStateListOf<PosCartLine>() }
    val itemFocusRequesters = remember { mutableMapOf<String, Pair<FocusRequester, FocusRequester>>() }
    var pendingFocusQtyLineKey by remember { mutableStateOf<String?>(null) }

    // Compact Rp 1.000 Rounding mode (directly adjusts grandTotal + printed as Pembulatan line)
    var roundingMode by remember { mutableStateOf(ThousandRoundingMode.NONE) }

    // Dynamic Multi-Account Payment Builder ("Pembayaran")
    var paymentPreset by remember { mutableStateOf("FULL_CASH") } // FULL_CASH, FULL_BANK, CUSTOM, CREDIT
    var cashTenderedText by remember { mutableStateOf("") }
    var isCashTenderedExpanded by remember { mutableStateOf(false) }
    var pendingFocusCashTendered by remember { mutableStateOf(false) }
    var cashTenderedPromptHint by remember { mutableStateOf(false) }
    val cashTenderedFocusRequester = remember { FocusRequester() }
    var noteText by remember { mutableStateOf("") }
    var isDeferredDelivery by remember { mutableStateOf(false) }
    var doPhotoFileName by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lastSavedSale by remember { mutableStateOf<StoreSale?>(null) }

    // Counterparty bank pairing (editable, auto-prefilled from selectedContact)
    var customerBankName by remember { mutableStateOf("") }
    var customerBankAccount by remember { mutableStateOf("") }
    var customerBankHolder by remember { mutableStateOf("") }

    val activeAccounts = remember(financialAccounts) {
        financialAccounts.filter { !it.archived }
    }
    val cashAccounts = remember(activeAccounts) {
        activeAccounts.filter { it.resolvedType() == FinancialAccountType.CASH }
    }
    val bankAccounts = remember(activeAccounts) {
        activeAccounts.filter { it.resolvedType() == FinancialAccountType.BANK }
    }
    val defaultCashAcc = remember(cashAccounts) {
        cashAccounts.firstOrNull { it.defaultQuickPay } ?: cashAccounts.firstOrNull()
    }
    val defaultBankAcc = remember(bankAccounts) {
        bankAccounts.firstOrNull()
    }

    val paymentDrafts = remember {
        mutableStateListOf(
            PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "pos_pay_1")
        )
    }

    val isWalkIn = selectedContact == null
    val rawSubtotal = cart.sumOf { it.subtotal }
    val (grandTotal, roundingAdjustment) = PaymentAllocationHelper.applyKasirThousandRounding(rawSubtotal, roundingMode)

    // Keep FULL_CASH / FULL_BANK / CREDIT synced automatically when cart total or rounding changes
    LaunchedEffect(grandTotal, paymentPreset, defaultCashAcc?.id, defaultBankAcc?.id) {
        when (paymentPreset) {
            "FULL_CASH" -> {
                val row = PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, grandTotal, "pos_pay_cash")
                paymentDrafts.clear()
                paymentDrafts.add(row)
            }
            "FULL_BANK" -> {
                val row = PaymentAllocationHelper.buildSingleRow(defaultBankAcc, FinancialAccountType.BANK, grandTotal, "pos_pay_bank")
                paymentDrafts.clear()
                paymentDrafts.add(row)
            }
            "CREDIT" -> {
                val row = PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "pos_pay_credit")
                paymentDrafts.clear()
                paymentDrafts.add(row)
            }
        }
    }

    // Prefill customer when opened via floating shortcut from Toko customer history
    LaunchedEffect(initialCustomerName, contacts) {
        val target = initialCustomerName?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        val matched = contacts.firstOrNull { it.name.trim().equals(target, ignoreCase = true) }
        if (matched != null) {
            selectedContact = matched
            walkInOptionalName = ""
        } else {
            selectedContact = CustomerContact(
                contactType = ContactType.BUYER.name,
                name = target
            )
            walkInOptionalName = ""
        }
        onConsumeInitialCustomerName()
    }

    // Sync counterparty bank info when customer changes
    LaunchedEffect(selectedContact?.id) {
        val c = selectedContact
        if (c != null) {
            customerBankName = c.bankName
            customerBankAccount = c.bankAccountNumber
            customerBankHolder = c.bankAccountHolder.ifBlank { c.name }
        } else {
            customerBankName = ""
            customerBankAccount = ""
            customerBankHolder = ""
            if (paymentPreset == "CREDIT") paymentPreset = "FULL_CASH"
        }
    }

    val paySummary = PaymentAllocationHelper.summarize(paymentDrafts.toList(), grandTotal)
    val cashIn = paySummary.cashTotal
    val bankIn = paySummary.bankTotal
    val totalPaid = paySummary.totalPaid
    val unpaidAmount = paySummary.remainingUnpaid
    val overpaidAmount = paySummary.overpaidAmount

    // Cash tendered & change (ONLY applies when receiving Cash > 0 in Kasir Toko)
    val cashTenderedValue = if (cashIn > 0.5) {
        cashTenderedText.filter(Char::isDigit).toDoubleOrNull() ?: 0.0
    } else 0.0
    val cashChangeValue = if (cashIn > 0.5 && cashTenderedValue >= cashIn - 0.5) {
        (cashTenderedValue - cashIn).coerceAtLeast(0.0)
    } else 0.0
    val cashShortfallValue = if (cashIn > 0.5 && cashTenderedValue > 0.5 && cashTenderedValue < cashIn - 0.5) {
        (cashIn - cashTenderedValue).coerceAtLeast(0.0)
    } else 0.0

    val activeCustomerName = if (isWalkIn) {
        walkInOptionalName.trim().ifBlank { WALK_IN_LABEL }
    } else {
        selectedContact?.name.orEmpty()
    }

    val chosenBankAcc = bankAccounts.firstOrNull { it.id == paySummary.primaryBankAccountId } ?: defaultBankAcc
    val bankTransferPreview = if (bankIn > 0.5 || paymentDrafts.any { it.isBank }) {
        TransferDetailFormatter.buildSaleTransferDetail(
            warehouseBank = chosenBankAcc,
            customerBankName = customerBankName,
            customerAccountNumber = customerBankAccount,
            customerAccountHolder = customerBankHolder
        )
    } else ""

    // Auto-focus newly added (or re-picked) item's Qty field once the Product Picker closes
    LaunchedEffect(pendingFocusQtyLineKey, cart.size, showProductPicker) {
        val targetKey = pendingFocusQtyLineKey ?: return@LaunchedEffect
        if (showProductPicker) return@LaunchedEffect
        if (cart.none { it.lineKey == targetKey }) {
            pendingFocusQtyLineKey = null
            return@LaunchedEffect
        }
        delay(120)
        val qtyRequester = itemFocusRequesters[targetKey]?.first
        if (qtyRequester != null) {
            runCatching { qtyRequester.requestFocus() }
            keyboardController?.show()
            pendingFocusQtyLineKey = null
        }
    }

    // Collapse cash tendered bar when cash payment is no longer active
    LaunchedEffect(cashIn <= 0.5 || grandTotal <= 0.5) {
        if (cashIn <= 0.5 || grandTotal <= 0.5) {
            isCashTenderedExpanded = false
            cashTenderedPromptHint = false
            pendingFocusCashTendered = false
        }
    }

    // Auto-focus Uang Diterima input after auto-expanding on Simpan
    LaunchedEffect(pendingFocusCashTendered, isCashTenderedExpanded) {
        if (pendingFocusCashTendered && isCashTenderedExpanded) {
            delay(160)
            runCatching { cashTenderedFocusRequester.requestFocus() }
            keyboardController?.show()
            pendingFocusCashTendered = false
        }
    }

    val submitSaleAction: (Boolean) -> Unit = { autoPrintAfter ->
        val zeroQtyLine = cart.firstOrNull { it.qty <= 0.0 }
        if (!isStaffRole && !canAdminWrite) {
            onRequireUpgrade("Mencatat transaksi penjualan Toko memerlukan langganan aktif.")
        } else if (cart.isEmpty()) {
            errorMessage = "Tambahkan minimal 1 barang dengan jumlah & harga valid."
        } else if (zeroQtyLine != null) {
            errorMessage = "Isi jumlah (Qty) lebih dari 0 untuk '${zeroQtyLine.productName}', atau hapus baris tersebut."
            pendingFocusQtyLineKey = zeroQtyLine.lineKey
        } else if (grandTotal <= 0.5) {
            errorMessage = "Tambahkan minimal 1 barang dengan jumlah & harga valid."
        } else if (paySummary.isOverpaid) {
            errorMessage = "Total pembayaran melebihi nilai nota. Kurangi nominal metode pembayaran."
        } else if (isWalkIn && unpaidAmount > 1.0) {
            errorMessage = "Pembeli $WALK_IN_LABEL harus dibayar lunas. Pilih pelanggan terdaftar untuk transaksi piutang/tempo."
        } else if (!autoPrintAfter && cashIn > 0.5 && cashTenderedValue <= 0.5 && !isCashTenderedExpanded) {
            // First manual save press with empty Cash Tendered while collapsed: expand & focus so cashier can enter it;
            // pressing Save a second time while already expanded saves normally even if left empty.
            isCashTenderedExpanded = true
            cashTenderedPromptHint = true
            pendingFocusCashTendered = true
            errorMessage = null
        } else {
            val effectiveTendered = if (cashIn > 0.5 && cashTenderedValue > 0.5) cashTenderedValue else 0.0
            val effectiveChange = if (effectiveTendered >= cashIn - 0.5 && cashIn > 0.5) {
                (effectiveTendered - cashIn).coerceAtLeast(0.0)
            } else 0.0

            val saleObj = StoreSale(
                saleDateMillis = System.currentTimeMillis(),
                customerName = activeCustomerName,
                customerAddress = selectedContact?.address.orEmpty(),
                customerPhone = selectedContact?.phone.orEmpty(),
                quickCashSale = isWalkIn,
                items = cart.map {
                    StoreSaleItem(
                        productId = it.productId,
                        productName = it.productName,
                        unit = it.unit,
                        qty = it.qty,
                        unitPrice = it.unitPrice,
                        buyPrice = it.buyPrice,
                        subtotal = it.subtotal
                    )
                },
                subtotalBeforeRounding = rawSubtotal,
                roundingAdjustment = roundingAdjustment,
                totalAmount = grandTotal,
                cashReceived = cashIn,
                bankReceived = bankIn,
                cashTendered = effectiveTendered,
                cashChange = effectiveChange,
                unpaidAmount = unpaidAmount,
                createdByName = currentActorName,
                cashAccountId = if (cashIn > 0.5) paySummary.primaryCashAccountId else "",
                cashAccountName = if (cashIn > 0.5) paySummary.primaryCashAccountName else "",
                bankAccountId = if (bankIn > 0.5) paySummary.primaryBankAccountId else "",
                bankAccountName = if (bankIn > 0.5) paySummary.primaryBankAccountName else "",
                paymentAllocations = paySummary.allocations,
                bankTransferDetail = bankTransferPreview,
                note = noteText.trim(),
                deferredDelivery = isDeferredDelivery,
                documentationPhotoFileName = if (isDeferredDelivery) doPhotoFileName else ""
            )
            errorMessage = null
            onSubmitSale(saleObj) { saved ->
                lastSavedSale = saved
                cart.clear()
                itemFocusRequesters.clear()
                roundingMode = ThousandRoundingMode.NONE
                paymentPreset = "FULL_CASH"
                paymentDrafts.clear()
                paymentDrafts.add(PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "pos_pay_1"))
                cashTenderedText = ""
                isCashTenderedExpanded = false
                cashTenderedPromptHint = false
                noteText = ""
                isDeferredDelivery = false
                doPhotoFileName = ""
                if (autoPrintAfter) {
                    onOpenReceiptPreview(saved)
                } else {
                    onReturnAfterSave?.invoke()
                }
            }
        }
    }

    // Apply Voice Assistant prefill trigger (Scenario A & B)
    LaunchedEffect(voicePrefillSaleTrigger) {
        val trigger = voicePrefillSaleTrigger ?: return@LaunchedEffect
        if (trigger.resetOnly) {
            cart.clear()
            itemFocusRequesters.clear()
            roundingMode = ThousandRoundingMode.NONE
            paymentPreset = "FULL_CASH"
            paymentDrafts.clear()
            paymentDrafts.add(PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "pos_pay_1"))
            cashTenderedText = ""
            isCashTenderedExpanded = false
            cashTenderedPromptHint = false
            noteText = ""
            isDeferredDelivery = false
            doPhotoFileName = ""
            errorMessage = null
            onConsumeVoicePrefill()
            return@LaunchedEffect
        }
        if (trigger.customerName.isNotBlank()) {
            val matched = contacts.firstOrNull { it.name.equals(trigger.customerName, ignoreCase = true) }
                ?: contacts.firstOrNull { it.name.contains(trigger.customerName, ignoreCase = true) }
            if (matched != null) {
                selectedContact = matched
                walkInOptionalName = ""
            } else {
                selectedContact = null
                walkInOptionalName = trigger.customerName
            }
        }
        if (trigger.items.isNotEmpty()) {
            cart.clear()
            val custName = selectedContact?.name.orEmpty()
            trigger.items.forEach { req ->
                val prod = products.firstOrNull { it.name.equals(req.productName, ignoreCase = true) }
                    ?: products.firstOrNull { it.name.contains(req.productName, ignoreCase = true) }
                if (prod != null) {
                    val lastCustPrice = if (custName.isNotBlank()) {
                        StoreFilterEngine.findCustomerLastPrice(salesHistory, custName, prod.id)
                    } else null
                    val chosenPrice = req.unitPriceOverride ?: lastCustPrice ?: prod.referenceSellPrice
                    val avgCost = stockSummaries[prod.id]?.weightedAverageUnitCost ?: prod.referenceBuyPrice
                    cart.add(
                        PosCartLine(
                            productId = prod.id,
                            productName = prod.name,
                            unit = prod.unit,
                            buyPrice = avgCost,
                            qtyText = Formatters.formatInputDecimal(req.qty),
                            unitPriceText = chosenPrice.roundToLong().toString(),
                            customerLastPrice = lastCustPrice
                        )
                    )
                }
            }
        }
        when (trigger.paymentMode) {
            StorePosPaymentMode.CASH -> paymentPreset = "FULL_CASH"
            StorePosPaymentMode.BANK -> paymentPreset = "FULL_BANK"
            StorePosPaymentMode.CREDIT -> if (selectedContact != null) paymentPreset = "CREDIT"
            null -> {}
        }
        onConsumeVoicePrefill()
        if (trigger.autoCommitAndPrint && cart.isNotEmpty()) {
            val tot = PaymentAllocationHelper.applyKasirThousandRounding(cart.sumOf { it.subtotal }, roundingMode).first
            if (paymentPreset == "FULL_CASH") {
                paymentDrafts.clear()
                paymentDrafts.add(PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, tot, "pos_pay_cash"))
            } else if (paymentPreset == "FULL_BANK") {
                paymentDrafts.clear()
                paymentDrafts.add(PaymentAllocationHelper.buildSingleRow(defaultBankAcc, FinancialAccountType.BANK, tot, "pos_pay_bank"))
            }
            submitSaleAction(true)
        }
    }

    ProvideMenuLayoutScale(MenuLayoutScope.STORE_POS) { menuSpec ->
        val spacingDp = (10f * menuSpec.paddingFactor).dp
        val submitBtnHeight = (50f * menuSpec.safeButtonScale).coerceAtLeast(48f).dp

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = adaptive.maxContentWidth),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(spacingDp)
                ) {
                // Header Row
                item(key = "pos_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isStaffRole) "Kasir Penjualan (Karyawan)" else "Kasir Penjualan Toko",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Pilih pelanggan, tambah barang, atur pembayaran",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showHistoryDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("store_pos_history_button")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Riwayat (${salesHistory.size})", fontSize = 12.sp)
                        }
                    }
                }

                // Last Saved Sale Quick Action Card
                lastSavedSale?.let { saved ->
                    item(key = "pos_last_saved") {
                        val lastDnSummary = remember(saved, deliveryNotes, teamOrders) {
                            DeliveryNoteDeductionHelper.summarizeForSale(saved, deliveryNotes, teamOrders)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Nota ${saved.orderNumber} tersimpan • ${saved.customerName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (lastDnSummary.hasBeenPrinted) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        }
                                    ) {
                                        Text(
                                            text = lastDnSummary.deliveryStatusBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (saved.deferredDelivery) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Text(
                                                text = "TUNDA ANTAR (D/O)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (lastDnSummary.hasForwardedStaffOrders) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Text(
                                                text = "Forward Karyawan",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (saved.isPending) {
                                    Text(
                                        text = "Menunggu Review Admin • Nota & Surat Jalan tetap bisa langsung dicetak.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onOpenReceiptPreview(saved) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("store_pos_print_last_receipt")
                                    ) {
                                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Print Nota", fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenDeliveryNoteDialog(saved) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("store_pos_create_last_sj")
                                    ) {
                                        Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(if (saved.deferredDelivery) "Antar D/O" else "Surat Jalan", fontSize = 12.sp)
                                    }
                                }
                                if (!isStaffRole && onForwardSaleToStaff != null) {
                                    OutlinedButton(
                                        onClick = {
                                            if (!canAdminWrite) {
                                                onRequireUpgrade("Meneruskan nota ke karyawan memerlukan langganan aktif.")
                                            } else {
                                                onForwardSaleToStaff(saved)
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("store_pos_forward_last_sale_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Forward ke Checklist Karyawan (Tanpa Harga)", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // 1. Pelanggan Dropdown (Default: Pendatang / Tunai)
                item(key = "pos_customer_card") {
                    StoreCleanSectionCard(title = "1. PELANGGAN") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExposedDropdownMenuBox(
                                expanded = customerDropdownOpen,
                                onExpandedChange = { customerDropdownOpen = it },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = selectedContact?.name ?: WALK_IN_LABEL,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Pilih Pelanggan") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerDropdownOpen)
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                                        .testTag("store_pos_customer_dropdown")
                                )
                                ExposedDropdownMenu(
                                    expanded = customerDropdownOpen,
                                    onDismissRequest = { customerDropdownOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(WALK_IN_LABEL, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                                Text("Transaksi langsung lunas (non-langganan)", style = MaterialTheme.typography.labelSmall)
                                            }
                                        },
                                        onClick = {
                                            selectedContact = null
                                            customerDropdownOpen = false
                                        }
                                    )
                                    if (contacts.isNotEmpty()) {
                                        HorizontalDivider()
                                    }
                                    contacts.forEach { c ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(c.name, fontWeight = FontWeight.SemiBold)
                                                    val sub = listOfNotNull(
                                                        c.address.takeIf { it.isNotBlank() },
                                                        c.phone.takeIf { it.isNotBlank() }
                                                    ).joinToString(" • ")
                                                    if (sub.isNotBlank()) {
                                                        Text(
                                                            text = sub,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {
                                                selectedContact = c
                                                // Auto-refresh customer-specific last prices for existing cart lines
                                                cart.forEachIndexed { idx, line ->
                                                    val lp = StoreFilterEngine.findCustomerLastPrice(salesHistory, c.name, line.productId)
                                                    if (lp != null) {
                                                        cart[idx] = line.copy(
                                                            unitPriceText = lp.roundToLong().toString(),
                                                            customerLastPrice = lp
                                                        )
                                                    }
                                                }
                                                customerDropdownOpen = false
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    if (!isStaffRole && !canAdminWrite) {
                                        onRequireUpgrade("Menambah pelanggan baru memerlukan langganan aktif.")
                                    } else {
                                        showAddCustomerDialog = true
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
                                modifier = Modifier.testTag("store_pos_add_customer_btn")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = "Tambah Pelanggan", modifier = Modifier.size(18.dp))
                            }
                        }

                        if (isWalkIn) {
                            OutlinedTextField(
                                value = walkInOptionalName,
                                onValueChange = { walkInOptionalName = it },
                                label = { Text("Nama Pembeli Pendatang (Opsional)") },
                                placeholder = { Text(WALK_IN_LABEL) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            selectedContact?.let { c ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Alamat: ${c.address.ifBlank { "-" }}" +
                                            if (c.phone.isNotBlank()) " • HP: ${c.phone}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Daftar Barang (Nota 300 style)
                item(key = "pos_items_card") {
                    StoreCleanSectionCard(title = "2. DAFTAR BARANG (${cart.size})") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = { showProductPicker = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("store_pos_add_item_btn")
                            ) {
                                Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Tambah Barang", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (cart.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Keranjang masih kosong. Tekan 'Tambah Barang' untuk memilih produk.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            cart.forEachIndexed { idx, line ->
                                val (qtyFocusRequester, priceFocusRequester) = remember(line.lineKey) {
                                    itemFocusRequesters.getOrPut(line.lineKey) { FocusRequester() to FocusRequester() }
                                }
                                val isLastRow = idx == cart.lastIndex
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${idx + 1}. ${line.productName} (${line.unit})",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                line.customerLastPrice?.let { lp ->
                                                    Text(
                                                        text = "Harga terakhir pelanggan: ${Formatters.formatRupiah(lp)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.secondary
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    itemFocusRequesters.remove(line.lineKey)
                                                    cart.removeAt(idx)
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Hapus barang", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = line.qtyText,
                                                onValueChange = { raw ->
                                                    cart[idx] = line.copy(qtyText = applyCompactZeroQtyEdit(line.qtyText, raw))
                                                    errorMessage = null
                                                },
                                                label = { Text("Qty", maxLines = 1) },
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Decimal,
                                                    imeAction = ImeAction.Next
                                                ),
                                                keyboardActions = KeyboardActions(
                                                    onNext = { runCatching { priceFocusRequester.requestFocus() } }
                                                ),
                                                singleLine = true,
                                                modifier = Modifier
                                                    .width(84.dp)
                                                    .focusRequester(qtyFocusRequester)
                                                    .testTag("store_pos_qty_input_$idx")
                                            )
                                            OutlinedTextField(
                                                value = line.unitPriceText,
                                                onValueChange = {
                                                    cart[idx] = line.copy(unitPriceText = it.filter(Char::isDigit))
                                                    errorMessage = null
                                                },
                                                label = { Text("Harga / ${line.unit}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                prefix = { Text("Rp ") },
                                                visualTransformation = CurrencyVisualTransformation,
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Number,
                                                    imeAction = ImeAction.Next
                                                ),
                                                keyboardActions = KeyboardActions(
                                                    onNext = { showProductPicker = true },
                                                    onDone = { showProductPicker = true }
                                                ),
                                                singleLine = true,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .focusRequester(priceFocusRequester)
                                                    .testTag("store_pos_price_input_$idx")
                                            )
                                            if (isLastRow) {
                                                FilledTonalIconButton(
                                                    onClick = { showProductPicker = true },
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                    ),
                                                    modifier = Modifier
                                                        .padding(top = 6.dp)
                                                        .size(48.dp)
                                                        .testTag("store_pos_quick_add_item_btn")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Add,
                                                        contentDescription = "Tambah barang baru"
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Subtotal item",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = Formatters.formatRupiah(line.subtotal),
                                                style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }

                            // Compact Mini-Subtotal & Rp 1.000 Rounding Box (directly below cart items)
                            val hasSubThousand = CommodityRules.needsThousandRounding(rawSubtotal)
                            val downPreview = CommodityRules.applyThousandRounding(rawSubtotal, ThousandRoundingMode.DOWN)
                            val upPreview = CommodityRules.applyThousandRounding(rawSubtotal, ThousandRoundingMode.UP)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .testTag("store_pos_rounding_box")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Subtotal Barang",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = Formatters.formatRupiah(rawSubtotal),
                                            style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (hasSubThousand || roundingMode != ThousandRoundingMode.NONE) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Bulatkan:",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FilterChip(
                                                selected = roundingMode == ThousandRoundingMode.DOWN,
                                                onClick = { roundingMode = ThousandRoundingMode.DOWN },
                                                label = {
                                                    Text("↓ ${Formatters.formatRupiah(downPreview)}", fontSize = 11.sp)
                                                },
                                                modifier = Modifier.testTag("store_pos_round_down_chip")
                                            )
                                            FilterChip(
                                                selected = roundingMode == ThousandRoundingMode.UP,
                                                onClick = { roundingMode = ThousandRoundingMode.UP },
                                                label = {
                                                    Text("↑ ${Formatters.formatRupiah(upPreview)}", fontSize = 11.sp)
                                                },
                                                modifier = Modifier.testTag("store_pos_round_up_chip")
                                            )
                                            FilterChip(
                                                selected = roundingMode == ThousandRoundingMode.NONE,
                                                onClick = { roundingMode = ThousandRoundingMode.NONE },
                                                label = { Text("Asli", fontSize = 11.sp) },
                                                modifier = Modifier.testTag("store_pos_round_none_chip")
                                            )
                                        }
                                    }
                                    if (abs(roundingAdjustment) >= 0.5) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Pembulatan",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            Text(
                                                text = Formatters.formatSignedRupiah(roundingAdjustment),
                                                style = TabularNumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                                color = if (roundingAdjustment < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Pembayaran (Dynamic Multi-Account Builder + Sandingkan Rekening + Piutang/Tempo)
                item(key = "pos_payment_card") {
                    StoreCleanSectionCard(title = "3. PEMBAYARAN") {
                        MultiAccountPaymentSection(
                            drafts = paymentDrafts.toList(),
                            summary = paySummary,
                            targetInvoiceAmount = grandTotal,
                            availableAccounts = activeAccounts,
                            isOutgoingPayment = false,
                            allowUnpaid = !isWalkIn,
                            unpaidLabel = "Masuk Piutang Pelanggan",
                            creditChipLabel = "Tempo / Piutang",
                            counterpartyBankTitle = "Sandingkan Rekening Pelanggan (Opsional)",
                            counterpartyBankName = customerBankName,
                            counterpartyAccountNumber = customerBankAccount,
                            counterpartyAccountHolder = customerBankHolder,
                            transferPreview = bankTransferPreview,
                            onCounterpartyBankChange = { bank, accNo, holder ->
                                customerBankName = bank
                                customerBankAccount = accNo
                                customerBankHolder = holder
                            },
                            onSelectFullCash = {
                                paymentPreset = "FULL_CASH"
                                paymentDrafts.clear()
                                paymentDrafts.add(
                                    PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, grandTotal, "pos_pay_cash")
                                )
                                errorMessage = null
                            },
                            onSelectFullBank = {
                                paymentPreset = "FULL_BANK"
                                paymentDrafts.clear()
                                paymentDrafts.add(
                                    PaymentAllocationHelper.buildSingleRow(defaultBankAcc, FinancialAccountType.BANK, grandTotal, "pos_pay_bank")
                                )
                                errorMessage = null
                            },
                            onSelectUnpaid = {
                                if (!isWalkIn) {
                                    paymentPreset = "CREDIT"
                                    paymentDrafts.clear()
                                    paymentDrafts.add(
                                        PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "pos_pay_credit")
                                    )
                                    errorMessage = null
                                }
                            },
                            onUpdateRowAccount = { idx, acc ->
                                if (idx in paymentDrafts.indices) {
                                    paymentPreset = "CUSTOM"
                                    paymentDrafts[idx] = paymentDrafts[idx].copy(
                                        accountId = acc.id,
                                        accountName = acc.name,
                                        accountType = acc.resolvedType()
                                    )
                                }
                            },
                            onUpdateRowAmount = { idx, digits ->
                                if (idx in paymentDrafts.indices) {
                                    paymentPreset = "CUSTOM"
                                    paymentDrafts[idx] = paymentDrafts[idx].copy(amountText = digits)
                                    errorMessage = null
                                }
                            },
                            onFillRowRemaining = { idx ->
                                if (idx in paymentDrafts.indices) {
                                    paymentPreset = "CUSTOM"
                                    val otherSum = paymentDrafts.filterIndexed { i, _ -> i != idx }.sumOf { it.amount }
                                    val rem = (grandTotal - otherSum).coerceAtLeast(0.0)
                                    paymentDrafts[idx] = paymentDrafts[idx].copy(
                                        amountText = if (rem > 0.5) rem.roundToLong().toString() else ""
                                    )
                                    errorMessage = null
                                }
                            },
                            onAddPaymentRow = {
                                paymentPreset = "CUSTOM"
                                val nextAcc = PaymentAllocationHelper.pickNextAccount(activeAccounts, paymentDrafts)
                                paymentDrafts.add(
                                    PaymentAllocationHelper.buildSingleRow(
                                        account = nextAcc,
                                        fallbackType = nextAcc?.resolvedType() ?: FinancialAccountType.BANK,
                                        amount = paySummary.remainingUnpaid,
                                        rowId = "pos_pay_${System.nanoTime()}"
                                    )
                                )
                            },
                            onRemovePaymentRow = { idx ->
                                if (paymentDrafts.size > 1 && idx in paymentDrafts.indices) {
                                    paymentPreset = "CUSTOM"
                                    paymentDrafts.removeAt(idx)
                                }
                            },
                            hideAccountPickerForStaff = isStaffRole,
                            testTagPrefix = "store_pos_pay"
                        )

                        // Mode Tunda Antar (D/O) + Foto Dokumentasi Pendukung
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDeferredDelivery) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (isDeferredDelivery) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Mode Pengantaran Barang",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isDeferredDelivery) {
                                                "Tunda Antar (D/O): Penjualan dibukukan (FIFO), barang dititip sampai dibuatkan Nota Antaran D/O."
                                            } else {
                                                "Langsung bawa / antar normal"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilterChip(
                                        selected = isDeferredDelivery,
                                        onClick = { isDeferredDelivery = !isDeferredDelivery },
                                        label = {
                                            Text(
                                                text = if (isDeferredDelivery) "Tunda Antar (D/O) ✓" else "Tunda Antar (D/O)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.LocalShipping,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("store_pos_deferred_delivery_toggle")
                                    )
                                }

                                AnimatedVisibility(visible = isDeferredDelivery) {
                                    DocumentationPhotoPickerCard(
                                        title = "Foto Bukti Tunda Antar (D/O) — Opsional",
                                        subtitle = "1 foto utama bukti nota/barang (tersimpan lokal & backup Google Drive)",
                                        photoFileName = doPhotoFileName,
                                        filePrefix = "do_sale",
                                        onPhotoSelected = { doPhotoFileName = it },
                                        onRemovePhoto = { doPhotoFileName = "" },
                                        testTagPrefix = "store_pos_do_photo"
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("Catatan Nota (Opsional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        errorMessage?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                item(key = "pos_bottom_pad") {
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        // Sticky Floating Bottom Dock:
        // Top strip (ONLY when Cash > 0): Uang Diterima (Tunai) & Kembalian (separate from Payment Methods)
        // Bottom row: Subtotal & Simpan Transaksi
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                if (cashIn > 0.5 && grandTotal > 0.5) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("store_pos_cash_tendered_bar")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Compact collapsible toggle header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        isCashTenderedExpanded = !isCashTenderedExpanded
                                        cashTenderedPromptHint = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                    .testTag("store_pos_cash_tendered_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Payments,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Uang Diterima",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    val compactStatus = when {
                                        cashShortfallValue > 0.5 -> "• Kurang ${Formatters.formatRupiah(cashShortfallValue)}"
                                        cashTenderedValue > 0.5 && cashChangeValue > 0.5 -> "• Kembali ${Formatters.formatRupiah(cashChangeValue)}"
                                        cashTenderedValue > 0.5 -> "• Uang Pas"
                                        else -> "• Belum diisi"
                                    }
                                    Text(
                                        text = compactStatus,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (cashTenderedValue > 0.5) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (cashShortfallValue > 0.5) {
                                            MaterialTheme.colorScheme.error
                                        } else if (cashTenderedValue > 0.5) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = if (isCashTenderedExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                    contentDescription = if (isCashTenderedExpanded) "Tutup Uang Diterima" else "Buka Uang Diterima",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = isCashTenderedExpanded,
                                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(150))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (cashTenderedPromptHint && cashTenderedText.isEmpty()) {
                                        Text(
                                            text = "Isi nominal uang tunai diterima, atau tekan Simpan lagi untuk lanjut tanpa mengisi.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = cashTenderedText,
                                            onValueChange = {
                                                cashTenderedText = it.filter(Char::isDigit)
                                                cashTenderedPromptHint = false
                                            },
                                            label = { Text("Uang Diterima (Tunai)", fontSize = 11.sp) },
                                            placeholder = { Text(Formatters.formatCurrencyForInput(cashIn)) },
                                            prefix = { Text("Rp ") },
                                            visualTransformation = CurrencyVisualTransformation,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Number,
                                                imeAction = ImeAction.Done
                                            ),
                                            singleLine = true,
                                            textStyle = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                            modifier = Modifier
                                                .weight(1.15f)
                                                .focusRequester(cashTenderedFocusRequester)
                                                .testTag("store_pos_cash_tendered_input")
                                        )
                                        Column(
                                            modifier = Modifier.weight(0.85f),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Text(
                                                text = when {
                                                    cashShortfallValue > 0.5 -> "KURANG TUNAI"
                                                    else -> "KEMBALIAN"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = if (cashShortfallValue > 0.5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = Formatters.formatRupiah(
                                                    if (cashShortfallValue > 0.5) cashShortfallValue else cashChangeValue
                                                ),
                                                style = TabularNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold),
                                                color = if (cashShortfallValue > 0.5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("store_pos_cash_change_text")
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = abs(cashTenderedValue - cashIn) <= 0.5 && cashTenderedValue > 0.5,
                                            onClick = {
                                                cashTenderedText = cashIn.roundToLong().toString()
                                                cashTenderedPromptHint = false
                                            },
                                            label = { Text("Uang Pas", fontSize = 11.sp) },
                                            modifier = Modifier.testTag("store_pos_tendered_exact_chip")
                                        )
                                        listOf(10_000L to "+10rb", 50_000L to "+50rb", 100_000L to "+100rb").forEach { (inc, lbl) ->
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    val current = cashTenderedText.filter(Char::isDigit).toLongOrNull() ?: 0L
                                                    cashTenderedText = (current + inc).toString()
                                                    cashTenderedPromptHint = false
                                                },
                                                label = { Text(lbl, fontSize = 11.sp) }
                                            )
                                        }
                                        if (cashTenderedText.isNotEmpty()) {
                                            TextButton(
                                                onClick = { cashTenderedText = "" },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) {
                                                Text("Reset", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (abs(roundingAdjustment) >= 0.5) {
                                "TOTAL NOTA (${cart.size} item • Bulat)"
                            } else {
                                "SUBTOTAL (${cart.size} item)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = Formatters.formatRupiah(grandTotal),
                            style = TabularNumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val paySummaryLine = buildString {
                            if (cashIn > 0.5) append("Tunai ${Formatters.formatRupiah(cashIn)}")
                            if (bankIn > 0.5) {
                                if (isNotEmpty()) append(" • ")
                                append("Bank ${Formatters.formatRupiah(bankIn)}")
                            }
                            if (unpaidAmount > 1.0) {
                                if (isNotEmpty()) append(" • ")
                                append("Sisa ${Formatters.formatRupiah(unpaidAmount)}")
                            }
                        }
                        if (paySummaryLine.isNotBlank()) {
                            Text(
                                text = paySummaryLine,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = { submitSaleAction(false) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(submitBtnHeight)
                            .testTag("store_pos_submit_sale_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isStaffRole) "Kirim Nota" else "Simpan Transaksi",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        }
    }

    // Product Picker Dialog (shows live FIFO closing stock & customer last price)
    if (showProductPicker) {
        var search by remember { mutableStateOf("") }
        val searchFocusRequester = remember { FocusRequester() }
        val filtered = products.filter {
            search.isBlank() || it.name.contains(search, ignoreCase = true) || it.unit.contains(search, ignoreCase = true)
        }
        val selectProduct: (StoreProduct) -> Unit = { prod ->
            val avgCost = stockSummaries[prod.id]?.weightedAverageUnitCost ?: prod.referenceBuyPrice
            val custLastPrice = selectedContact?.let { c ->
                StoreFilterEngine.findCustomerLastPrice(salesHistory, c.name, prod.id)
            }
            val effectivePrice = custLastPrice ?: prod.referenceSellPrice
            val existingIdx = cart.indexOfFirst { it.productId == prod.id }
            val focusedKey = if (existingIdx >= 0) {
                val old = cart[existingIdx]
                if (old.qty > 0.0) {
                    val nextQty = old.qty + 1.0
                    cart[existingIdx] = old.copy(qtyText = Formatters.formatInputDecimal(nextQty))
                }
                old.lineKey
            } else {
                val newLine = PosCartLine(
                    productId = prod.id,
                    productName = prod.name,
                    unit = prod.unit,
                    buyPrice = avgCost,
                    qtyText = "0",
                    unitPriceText = effectivePrice.roundToLong().toString(),
                    customerLastPrice = custLastPrice
                )
                cart.add(newLine)
                newLine.lineKey
            }
            errorMessage = null
            showProductPicker = false
            pendingFocusQtyLineKey = focusedKey
        }
        LaunchedEffect(Unit) {
            delay(100)
            runCatching { searchFocusRequester.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = { showProductPicker = false },
            title = { Text("Pilih Barang ke Keranjang", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Cari nama barang...") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (filtered.size == 1) selectProduct(filtered.first())
                            }
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                    )
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(filtered, key = { it.id.ifBlank { it.name } }) { prod ->
                            val liveQty = stockSummaries[prod.id]?.closingQty ?: prod.stockQty
                            val custLastPrice = selectedContact?.let { c ->
                                StoreFilterEngine.findCustomerLastPrice(salesHistory, c.name, prod.id)
                            }
                            val effectivePrice = custLastPrice ?: prod.referenceSellPrice
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectProduct(prod) }
                                    .padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "Stok: ${Formatters.formatWeightPlain(liveQty)} ${prod.unit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (liveQty <= 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (custLastPrice != null) {
                                        Text(
                                            text = "Harga terakhir pelanggan: ${Formatters.formatRupiah(custLastPrice)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                Text(
                                    text = Formatters.formatRupiah(effectivePrice),
                                    style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProductPicker = false }) { Text("Tutup") }
            }
        )
    }

    // Add New Customer Dialog
    if (showAddCustomerDialog) {
        var custName by remember { mutableStateOf("") }
        var custAddress by remember { mutableStateOf("") }
        var custPhone by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddCustomerDialog = false },
            title = { Text("Tambah Pelanggan Toko", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pelanggan tersimpan otomatis ke Database Nasabah Terpadu. Alamat wajib diisi untuk Surat Jalan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = custName,
                        onValueChange = { custName = it },
                        label = { Text("Nama Pelanggan *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = custAddress,
                        onValueChange = { custAddress = it },
                        label = { Text("Alamat Lengkap (Wajib) *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = custPhone,
                        onValueChange = { custPhone = it },
                        label = { Text("No. HP / WhatsApp") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (custName.trim().isEmpty()) {
                        err = "Nama pelanggan wajib diisi."
                        return@Button
                    }
                    if (custAddress.trim().isEmpty()) {
                        err = "Alamat wajib diisi untuk pelanggan Mode Toko."
                        return@Button
                    }
                    onSaveCustomerContact(
                        CustomerContact(
                            contactType = ContactType.BUYER.name,
                            storeContactType = ContactType.BUYER.name,
                            name = custName.trim(),
                            address = custAddress.trim(),
                            phone = custPhone.trim()
                        )
                    ) { savedContact ->
                        selectedContact = savedContact
                        showAddCustomerDialog = false
                    }
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCustomerDialog = false }) { Text("Batal") }
            }
        )
    }

    // Store Sales History Dialog
    if (showHistoryDialog) {
        val sdf = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID")) }
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Riwayat Penjualan Toko", fontWeight = FontWeight.Bold) },
            text = {
                if (salesHistory.isEmpty()) {
                    Text("Belum ada riwayat penjualan toko.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(modifier = Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(salesHistory.take(40), key = { it.id.ifBlank { it.orderNumber } }) { s ->
                            val histDnSummary = DeliveryNoteDeductionHelper.summarizeForSale(s, deliveryNotes, teamOrders)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable {
                                        showHistoryDialog = false
                                        onInspectSaleDetail?.invoke(s) ?: onOpenReceiptPreview(s)
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(s.customerName, fontWeight = FontWeight.Bold)
                                        Text(
                                            Formatters.formatRupiah(s.totalAmount),
                                            style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "${s.orderNumber} • ${sdf.format(Date(s.saleDateMillis))} • ${s.resolvedApprovalStatus().label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (histDnSummary.hasBeenPrinted) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else if (histDnSummary.hasDeliveryNote) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            }
                                        ) {
                                            Text(
                                                text = histDnSummary.deliveryStatusBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (histDnSummary.hasBeenPrinted) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (histDnSummary.hasForwardedStaffOrders) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.tertiaryContainer
                                            ) {
                                                Text(
                                                    text = "Forward Tim (${histDnSummary.matchingForwardedOrders.size})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                showHistoryDialog = false
                                                onOpenReceiptPreview(s)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Nota", fontSize = 11.sp) }
                                        OutlinedButton(
                                            onClick = {
                                                showHistoryDialog = false
                                                onOpenDeliveryNoteDialog(s)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Surat Jalan", fontSize = 11.sp) }
                                        if (!isStaffRole && onForwardSaleToStaff != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    if (!canAdminWrite) {
                                                        onRequireUpgrade("Meneruskan nota ke karyawan memerlukan langganan aktif.")
                                                    } else {
                                                        showHistoryDialog = false
                                                        onForwardSaleToStaff(s)
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Forward", fontSize = 11.sp) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("Tutup") }
            }
        )
    }
}

@Composable
internal fun StoreCleanSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

data class StorePosVoiceItemRequest(
    val productName: String,
    val qty: Double,
    val unitPriceOverride: Double? = null
)

data class StorePosVoicePrefill(
    val customerName: String = "",
    val items: List<StorePosVoiceItemRequest> = emptyList(),
    val paymentMode: StorePosPaymentMode? = null,
    val autoCommitAndPrint: Boolean = false,
    val resetOnly: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)
