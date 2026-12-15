package com.example.ui.screens.store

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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalMall
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Store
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
import com.example.data.model.CustomerContact
import com.example.data.model.FinancialAccount
import com.example.data.model.FinancialAccountType
import com.example.data.model.StoreProduct
import com.example.data.model.StorePurchase
import com.example.data.model.StorePurchaseItem
import com.example.domain.Formatters
import com.example.domain.PaymentAllocationDraft
import com.example.domain.PaymentAllocationHelper
import com.example.domain.StoreProductLedgerSummary
import com.example.domain.TransferDetailFormatter
import com.example.data.model.MenuLayoutScope
import com.example.ui.components.CurrencyVisualTransformation
import com.example.ui.components.MultiAccountPaymentSection
import com.example.ui.components.ProvideMenuLayoutScale
import com.example.ui.theme.LocalAdaptiveLayout
import com.example.ui.theme.TabularNumericStyle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

private data class PurchaseCartLine(
    val lineKey: String = UUID.randomUUID().toString(),
    val productId: String,
    val productName: String,
    val unit: String,
    val qtyText: String,
    val buyPriceText: String
) {
    val qty: Double get() = qtyText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val buyPrice: Double get() = buyPriceText.filter(Char::isDigit).toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val subtotal: Double get() = qty * buyPrice
}

/**
 * Clean Nota-300 quality Store Purchasing (Beli Stok Supplier) screen with:
 * - Supplier dropdown (unified contacts + manual typing)
 * - Clean item rows with CurrencyVisualTransformation
 * - Flexible "Pembayaran" split (Tunai + Bank + Sandingkan Rekening Supplier + Tempo/Utang)
 * - Sticky floating Subtotal & Simpan Pembelian bar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorePurchasingScreen(
    products: List<StoreProduct>,
    stockSummaries: Map<String, StoreProductLedgerSummary> = emptyMap(),
    purchasesHistory: List<StorePurchase>,
    contacts: List<CustomerContact>,
    financialAccounts: List<FinancialAccount>,
    canAdminWrite: Boolean,
    onRequireUpgrade: (String) -> Unit,
    onSubmitPurchase: (StorePurchase) -> Unit,
    onInspectPurchaseDetail: ((StorePurchase) -> Unit)? = null,
    initialSupplierName: String? = null,
    onConsumeInitialSupplierName: () -> Unit = {},
    onReturnAfterSave: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val adaptive = LocalAdaptiveLayout.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var supplierName by remember { mutableStateOf("") }
    var selectedSupplierContact by remember { mutableStateOf<CustomerContact?>(null) }
    var supplierDropdownOpen by remember { mutableStateOf(false) }
    var showProductPicker by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    val cart = remember { mutableStateListOf<PurchaseCartLine>() }
    val itemFocusRequesters = remember { mutableMapOf<String, Pair<FocusRequester, FocusRequester>>() }
    var pendingFocusQtyLineKey by remember { mutableStateOf<String?>(null) }
    var paymentPreset by remember { mutableStateOf("FULL_CASH") } // FULL_CASH, FULL_BANK, CUSTOM, CREDIT
    var supplierBankName by remember { mutableStateOf("") }
    var supplierBankAccount by remember { mutableStateOf("") }
    var supplierBankHolder by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingFocusQtyLineKey, cart.size, showProductPicker) {
        val targetKey = pendingFocusQtyLineKey
        if (targetKey != null && !showProductPicker) {
            delay(120)
            val targetRequesters = itemFocusRequesters[targetKey]
            if (targetRequesters != null) {
                runCatching { targetRequesters.first.requestFocus() }
                keyboardController?.show()
                pendingFocusQtyLineKey = null
            }
        }
    }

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
            PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "sp_pay_1")
        )
    }

    val totalAmount = cart.sumOf { it.subtotal }

    LaunchedEffect(totalAmount, paymentPreset, defaultCashAcc?.id, defaultBankAcc?.id) {
        when (paymentPreset) {
            "FULL_CASH" -> {
                val row = PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, totalAmount, "sp_pay_cash")
                paymentDrafts.clear()
                paymentDrafts.add(row)
            }
            "FULL_BANK" -> {
                val row = PaymentAllocationHelper.buildSingleRow(defaultBankAcc, FinancialAccountType.BANK, totalAmount, "sp_pay_bank")
                paymentDrafts.clear()
                paymentDrafts.add(row)
            }
            "CREDIT" -> {
                val row = PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "sp_pay_credit")
                paymentDrafts.clear()
                paymentDrafts.add(row)
            }
        }
    }

    LaunchedEffect(initialSupplierName, contacts) {
        val target = initialSupplierName?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        supplierName = target
        selectedSupplierContact = contacts.firstOrNull {
            it.name.trim().equals(target, ignoreCase = true)
        }
        onConsumeInitialSupplierName()
    }

    LaunchedEffect(selectedSupplierContact?.id) {
        val c = selectedSupplierContact
        if (c != null) {
            supplierBankName = c.bankName
            supplierBankAccount = c.bankAccountNumber
            supplierBankHolder = c.bankAccountHolder.ifBlank { c.name }
        }
    }

    val paySummary = PaymentAllocationHelper.summarize(paymentDrafts.toList(), totalAmount)
    val cashOut = paySummary.cashTotal
    val bankOut = paySummary.bankTotal
    val totalPaid = paySummary.totalPaid
    val unpaidAmount = paySummary.remainingUnpaid
    val overpaidAmount = paySummary.overpaidAmount

    val chosenBankAcc = bankAccounts.firstOrNull { it.id == paySummary.primaryBankAccountId } ?: defaultBankAcc
    val bankTransferPreview = if (bankOut > 0.5 || paymentDrafts.any { it.isBank }) {
        TransferDetailFormatter.buildPurchaseTransferDetail(
            warehouseBank = chosenBankAcc,
            customerBankName = supplierBankName,
            customerAccountNumber = supplierBankAccount,
            customerAccountHolder = supplierBankHolder
        )
    } else ""

    val submitPurchaseAction: () -> Unit = {
        val zeroQtyLine = cart.firstOrNull { it.qty <= 0.0 }
        if (!canAdminWrite) {
            onRequireUpgrade("Mencatat pembelian stok supplier memerlukan langganan aktif.")
        } else if (supplierName.trim().isEmpty()) {
            errorMessage = "Nama supplier wajib diisi atau dipilih."
        } else if (cart.isEmpty()) {
            errorMessage = "Tambahkan minimal 1 barang pembelian dengan jumlah & harga beli valid."
        } else if (zeroQtyLine != null) {
            errorMessage = "Isi jumlah (Qty) lebih dari 0 untuk ${zeroQtyLine.productName}."
            pendingFocusQtyLineKey = zeroQtyLine.lineKey
        } else if (totalAmount <= 0.5) {
            errorMessage = "Tambahkan minimal 1 barang pembelian dengan jumlah & harga beli valid."
        } else if (paySummary.isOverpaid) {
            errorMessage = "Total bayar melebihi nilai pembelian. Kurangi nominal metode pembayaran."
        } else {
            onSubmitPurchase(
                StorePurchase(
                    purchaseDateMillis = System.currentTimeMillis(),
                    supplierName = supplierName.trim(),
                    items = cart.map {
                        StorePurchaseItem(
                            productId = it.productId,
                            productName = it.productName,
                            unit = it.unit,
                            qty = it.qty,
                            buyPrice = it.buyPrice,
                            subtotal = it.subtotal
                        )
                    },
                    totalAmount = totalAmount,
                    cashPaid = cashOut,
                    bankPaid = bankOut,
                    unpaidAmount = unpaidAmount,
                    cashAccountId = if (cashOut > 0.5) paySummary.primaryCashAccountId else "",
                    cashAccountName = if (cashOut > 0.5) paySummary.primaryCashAccountName else "",
                    bankAccountId = if (bankOut > 0.5) paySummary.primaryBankAccountId else "",
                    bankAccountName = if (bankOut > 0.5) paySummary.primaryBankAccountName else "",
                    paymentAllocations = paySummary.allocations,
                    note = buildString {
                        if (noteText.isNotBlank()) append(noteText.trim())
                        if (bankTransferPreview.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(bankTransferPreview)
                        }
                    }
                )
            )
            cart.clear()
            itemFocusRequesters.clear()
            supplierName = ""
            selectedSupplierContact = null
            paymentPreset = "FULL_CASH"
            paymentDrafts.clear()
            paymentDrafts.add(PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "sp_pay_1"))
            noteText = ""
            errorMessage = null
            onReturnAfterSave?.invoke()
        }
    }

    val filteredSuppliers = remember(contacts, supplierName) {
        if (supplierName.isBlank()) contacts.take(30)
        else contacts.filter { it.name.contains(supplierName, ignoreCase = true) }.take(25)
    }

    ProvideMenuLayoutScale(MenuLayoutScope.STORE_PURCHASING) { menuSpec ->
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
                item(key = "purchase_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Beli Stok Supplier",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Otomatis masuk antrean modal FIFO & utang supplier",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showHistoryDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("store_purchase_history_btn")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Riwayat (${purchasesHistory.size})", fontSize = 12.sp)
                        }
                    }
                }

                // 1. Supplier Selector Dropdown
                item(key = "purchase_supplier_card") {
                    StoreCleanSectionCard(title = "1. SUPPLIER") {
                        ExposedDropdownMenuBox(
                            expanded = supplierDropdownOpen && filteredSuppliers.isNotEmpty(),
                            onExpandedChange = { supplierDropdownOpen = it }
                        ) {
                            OutlinedTextField(
                                value = supplierName,
                                onValueChange = {
                                    supplierName = it
                                    selectedSupplierContact = contacts.firstOrNull { c -> c.name.equals(it.trim(), ignoreCase = true) }
                                    supplierDropdownOpen = true
                                },
                                label = { Text("Nama Supplier *") },
                                placeholder = { Text("Ketik atau pilih supplier terdaftar...") },
                                leadingIcon = {
                                    Icon(Icons.Default.Store, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = supplierDropdownOpen)
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryEditable, true)
                                    .testTag("store_purchase_supplier_input")
                            )
                            ExposedDropdownMenu(
                                expanded = supplierDropdownOpen && filteredSuppliers.isNotEmpty(),
                                onDismissRequest = { supplierDropdownOpen = false }
                            ) {
                                filteredSuppliers.forEach { c ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(c.name, fontWeight = FontWeight.SemiBold)
                                                if (c.address.isNotBlank() || c.phone.isNotBlank()) {
                                                    Text(
                                                        text = listOf(c.address, c.phone).filter { it.isNotBlank() }.joinToString(" • "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            supplierName = c.name
                                            selectedSupplierContact = c
                                            supplierDropdownOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Daftar Barang Stok Masuk
                item(key = "purchase_items_card") {
                    StoreCleanSectionCard(title = "2. DAFTAR BARANG BELI (${cart.size})") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = { showProductPicker = true },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.testTag("store_purchase_add_item_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Pilih Barang", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (cart.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Belum ada barang dipilih. Tekan 'Pilih Barang' untuk menambah stok masuk.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            cart.forEachIndexed { idx, line ->
                                val (qtyFocusRequester, priceFocusRequester) = itemFocusRequesters.getOrPut(line.lineKey) {
                                    FocusRequester() to FocusRequester()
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
                                            Text(
                                                text = "${idx + 1}. ${line.productName} (${line.unit})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = {
                                                    itemFocusRequesters.remove(line.lineKey)
                                                    cart.removeAt(idx)
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("store_purchase_remove_item_btn_$idx")
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Hapus barang", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = line.qtyText,
                                                onValueChange = { raw ->
                                                    cart[idx] = line.copy(qtyText = applyCompactZeroQtyEdit(line.qtyText, raw))
                                                    errorMessage = null
                                                },
                                                label = { Text("Qty") },
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Decimal,
                                                    imeAction = ImeAction.Next
                                                ),
                                                keyboardActions = KeyboardActions(
                                                    onNext = {
                                                        runCatching { priceFocusRequester.requestFocus() }
                                                    }
                                                ),
                                                singleLine = true,
                                                modifier = Modifier
                                                    .width(84.dp)
                                                    .focusRequester(qtyFocusRequester)
                                                    .testTag("store_purchase_qty_input_$idx")
                                            )
                                            OutlinedTextField(
                                                value = line.buyPriceText,
                                                onValueChange = {
                                                    cart[idx] = line.copy(buyPriceText = it.filter(Char::isDigit))
                                                    errorMessage = null
                                                },
                                                label = { Text("Harga Beli / ${line.unit}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                                                    .testTag("store_purchase_price_input_$idx")
                                            )
                                            if (isLastRow) {
                                                FilledTonalIconButton(
                                                    onClick = { showProductPicker = true },
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                    ),
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("store_purchase_quick_add_item_btn")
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
                                            Text("Subtotal item", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = Formatters.formatRupiah(line.subtotal),
                                                style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Pembayaran (Dynamic Multi-Account Builder + Sandingkan Rekening + Utang Supplier)
                item(key = "purchase_payment_card") {
                    StoreCleanSectionCard(title = "3. PEMBAYARAN") {
                        MultiAccountPaymentSection(
                            drafts = paymentDrafts.toList(),
                            summary = paySummary,
                            targetInvoiceAmount = totalAmount,
                            availableAccounts = activeAccounts,
                            isOutgoingPayment = true,
                            allowUnpaid = true,
                            unpaidLabel = "Masuk Utang ke Supplier",
                            creditChipLabel = "Tempo / Utang Supplier",
                            counterpartyBankTitle = "Sandingkan Rekening Tujuan Supplier (Opsional)",
                            counterpartyBankName = supplierBankName,
                            counterpartyAccountNumber = supplierBankAccount,
                            counterpartyAccountHolder = supplierBankHolder,
                            transferPreview = bankTransferPreview,
                            onCounterpartyBankChange = { bank, accNo, holder ->
                                supplierBankName = bank
                                supplierBankAccount = accNo
                                supplierBankHolder = holder
                            },
                            onSelectFullCash = {
                                paymentPreset = "FULL_CASH"
                                paymentDrafts.clear()
                                paymentDrafts.add(
                                    PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, totalAmount, "sp_pay_cash")
                                )
                                errorMessage = null
                            },
                            onSelectFullBank = {
                                paymentPreset = "FULL_BANK"
                                paymentDrafts.clear()
                                paymentDrafts.add(
                                    PaymentAllocationHelper.buildSingleRow(defaultBankAcc, FinancialAccountType.BANK, totalAmount, "sp_pay_bank")
                                )
                                errorMessage = null
                            },
                            onSelectUnpaid = {
                                paymentPreset = "CREDIT"
                                paymentDrafts.clear()
                                paymentDrafts.add(
                                    PaymentAllocationHelper.buildSingleRow(defaultCashAcc, FinancialAccountType.CASH, 0.0, "sp_pay_credit")
                                )
                                errorMessage = null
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
                                    val rem = (totalAmount - otherSum).coerceAtLeast(0.0)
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
                                        rowId = "sp_pay_${System.nanoTime()}"
                                    )
                                )
                            },
                            onRemovePaymentRow = { idx ->
                                if (paymentDrafts.size > 1 && idx in paymentDrafts.indices) {
                                    paymentPreset = "CUSTOM"
                                    paymentDrafts.removeAt(idx)
                                }
                            },
                            testTagPrefix = "store_purchase_pay"
                        )

                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("No. Faktur Supplier / Catatan (Opsional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        errorMessage?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                item(key = "purchase_bottom_pad") {
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        // Sticky Floating Subtotal & Simpan Pembelian Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TOTAL BELI (${cart.size} item)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatRupiah(totalAmount),
                        style = TabularNumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val payInfo = if (unpaidAmount > 1.0) {
                        "Bayar ${Formatters.formatRupiah(totalPaid)} • Utang ${Formatters.formatRupiah(unpaidAmount)}"
                    } else if (totalAmount > 0.5) {
                        "Lunas (${Formatters.formatRupiah(totalPaid)})"
                    } else ""
                    if (payInfo.isNotBlank()) {
                        Text(
                            text = payInfo,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = submitPurchaseAction,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .height(submitBtnHeight)
                        .testTag("store_purchase_submit_btn")
                ) {
                    Icon(Icons.Default.LocalMall, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Simpan Beli", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        }
    }

    // Product Picker Dialog
    if (showProductPicker) {
        var search by remember { mutableStateOf("") }
        val searchFocusRequester = remember { FocusRequester() }
        val filtered = products.filter {
            search.isBlank() || it.name.contains(search, ignoreCase = true) || it.unit.contains(search, ignoreCase = true)
        }
        val addSelectedProduct: (StoreProduct) -> Unit = { prod ->
            val newLine = PurchaseCartLine(
                productId = prod.id,
                productName = prod.name,
                unit = prod.unit,
                qtyText = "0",
                buyPriceText = prod.referenceBuyPrice.roundToLong().toString()
            )
            cart.add(newLine)
            errorMessage = null
            showProductPicker = false
            pendingFocusQtyLineKey = newLine.lineKey
        }
        LaunchedEffect(Unit) {
            delay(100)
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
        }
        AlertDialog(
            onDismissRequest = { showProductPicker = false },
            title = { Text("Pilih Barang Stok Masuk", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Cari barang...") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (filtered.size == 1) {
                                    addSelectedProduct(filtered.first())
                                }
                            }
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                            .testTag("store_purchase_product_search_input")
                    )
                    LazyColumn(modifier = Modifier.height(310.dp)) {
                        items(filtered, key = { it.id.ifBlank { it.name } }) { prod ->
                            val liveQty = stockSummaries[prod.id]?.closingQty ?: prod.stockQty
                            val avgCost = stockSummaries[prod.id]?.weightedAverageUnitCost ?: prod.referenceBuyPrice
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { addSelectedProduct(prod) }
                                    .padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "Stok: ${Formatters.formatWeightPlain(liveQty)} ${prod.unit} • Modal avg: ${Formatters.formatRupiah(avgCost)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = Formatters.formatRupiah(prod.referenceBuyPrice),
                                    style = TabularNumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showProductPicker = false }) { Text("Tutup") } }
        )
    }

    // Recent Purchases History Dialog
    if (showHistoryDialog) {
        val sdf = remember { SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID")) }
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Riwayat Pembelian Stok", fontWeight = FontWeight.Bold) },
            text = {
                if (purchasesHistory.isEmpty()) {
                    Text("Belum ada riwayat pembelian stok.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(modifier = Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(purchasesHistory.take(40), key = { it.id.ifBlank { it.purchaseDateMillis.toString() } }) { p ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable {
                                        showHistoryDialog = false
                                        onInspectPurchaseDetail?.invoke(p)
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(p.supplierName, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = Formatters.formatRupiah(p.totalAmount),
                                            style = TabularNumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Text(
                                        text = "${p.voucherNumber.ifBlank { "BLI" }} • ${sdf.format(Date(p.purchaseDateMillis))} • ${p.items.size} item" +
                                            if (p.unpaidAmount > 0.5) " • Utang ${Formatters.formatRupiah(p.unpaidAmount)}" else " • Lunas",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (p.unpaidAmount > 0.5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistoryDialog = false }) { Text("Tutup") } }
        )
    }
}
