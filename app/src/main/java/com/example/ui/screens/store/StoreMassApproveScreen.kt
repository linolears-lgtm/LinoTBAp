package com.example.ui.screens.store

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.StoreSale
import com.example.domain.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StoreMassApproveScreen(
    pendingSales: List<StoreSale>,
    canAdminWrite: Boolean,
    onRequireUpgrade: (String) -> Unit,
    onApproveSelected: (List<StoreSale>) -> Unit,
    onRejectSale: (String) -> Unit,
    onPreviewReceipt: (StoreSale) -> Unit,
    onOpenDeliveryNote: (StoreSale) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedMap = remember(pendingSales.map { it.id }) {
        mutableStateMapOf<String, Boolean>().apply {
            pendingSales.forEach { put(it.id, true) }
        }
    }
    val allSelected = pendingSales.isNotEmpty() && pendingSales.all { selectedMap[it.id] == true }
    val selectedSales = pendingSales.filter { selectedMap[it.id] == true }
    val sdf = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID")) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Review & Approve Massal Karyawan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Centang nota yang valid untuk memotong stok & memperbarui saldo kas secara massal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (pendingSales.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Semua nota penjualan karyawan sudah direview!",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            // Select All + Mass Approve Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = allSelected,
                        onCheckedChange = { checked ->
                            pendingSales.forEach { selectedMap[it.id] = checked }
                        },
                        modifier = Modifier.testTag("store_mass_approve_select_all")
                    )
                    Text(
                        text = "Pilih Semua (${selectedSales.size}/${pendingSales.size})",
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    enabled = selectedSales.isNotEmpty(),
                    onClick = {
                        if (!canAdminWrite) {
                            onRequireUpgrade("Menyetujui (Approve) nota karyawan memerlukan langganan aktif.")
                        } else {
                            onApproveSelected(selectedSales)
                        }
                    },
                    modifier = Modifier.testTag("store_mass_approve_button")
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Approve Massal (${selectedSales.size})")
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(pendingSales, key = { it.id }) { sale ->
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = selectedMap[sale.id] == true,
                                    onCheckedChange = { selectedMap[sale.id] = it }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${sale.customerName} • ${sale.orderNumber}",
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Oleh: ${sale.createdByName.ifBlank { "Karyawan" }} • ${sdf.format(Date(sale.saleDateMillis))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = Formatters.formatRupiah(sale.totalAmount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            sale.items.forEach { item ->
                                Text(
                                    text = "• ${item.productName}: ${if (item.qty % 1.0 == 0.0) item.qty.toInt() else item.qty} ${item.unit} x ${Formatters.formatRupiah(item.unitPrice)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onPreviewReceipt(sale) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Nota")
                                }
                                OutlinedButton(
                                    onClick = { onOpenDeliveryNote(sale) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Surat Jalan")
                                }
                                IconButton(
                                    onClick = {
                                        if (!canAdminWrite) {
                                            onRequireUpgrade("Menolak/menghapus draf karyawan memerlukan langganan aktif.")
                                        } else {
                                            onRejectSale(sale.id)
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Tolak Nota", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
