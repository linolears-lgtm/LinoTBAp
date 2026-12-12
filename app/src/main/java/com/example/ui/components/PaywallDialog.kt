package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.billing.SubscriptionManager
import com.example.data.model.SubscriptionStatus
import com.example.data.model.SubscriptionUiState

/**
 * Slim global banner shown on Admin views when subscription status is EXPIRED (Read-Only Mode).
 */
@Composable
fun ReadOnlySubscriptionBanner(
    subscriptionState: SubscriptionUiState,
    onOpenPaywall: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!subscriptionState.isExpired) return
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("global_readonly_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Mode Baca Saja",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Mode Read-Only Aktif (Masa Berlaku Habis)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = "Riwayat, laporan & Export tetap terbuka. Berlangganan untuk tambah/edit data & review draf karyawan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.88f)
                )
            }
            Button(
                onClick = onOpenPaywall,
                modifier = Modifier.testTag("readonly_banner_upgrade_button")
            ) {
                Text("Aktifkan", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Google Play Billing Paywall Dialog supporting `premium_monthly` & `premium_yearly`.
 */
@Composable
fun PaywallDialog(
    subscriptionState: SubscriptionUiState,
    reasonMessage: String? = null,
    onSelectPlan: (String) -> Unit,
    onRestorePurchases: () -> Unit,
    onDismiss: () -> Unit
) {
    KeyboardAwareFormDialog(
        onDismissRequest = onDismiss,
        title = "JuBe HasBum Premium",
        subtitle = when (subscriptionState.status) {
            SubscriptionStatus.ACTIVE -> "Langganan aktif • Sisa ${subscriptionState.daysRemaining} hari"
            SubscriptionStatus.TRIAL -> "Masa percobaan gratis • Sisa ${subscriptionState.daysRemaining} hari"
            SubscriptionStatus.EXPIRED -> if (subscriptionState.deviceAlreadyUsedByOtherUid) {
                "Perangkat ini sudah pernah menggunakan Masa Percobaan 90 Hari."
            } else {
                "Masa percobaan / langganan telah berakhir (Mode Read-Only)."
            }
        },
        headerLeading = {
            Icon(
                imageVector = Icons.Filled.WorkspacePremium,
                contentDescription = "Premium",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
        },
        actions = {
            TextButton(
                onClick = onRestorePurchases,
                modifier = Modifier.testTag("paywall_restore_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pulihkan")
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("paywall_close_button")
            ) {
                Text("Tutup")
            }
        }
    ) {
        if (!reasonMessage.isNullOrBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = reasonMessage,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        if (!subscriptionState.billingMessage.isNullOrBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = subscriptionState.billingMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "Akses penuh Hasil Bumi + Mode Toko (Dual-Mode Tablet & HP)",
                "Approval draf karyawan, CAPEX/Prive & Sinkronisasi Kas/Bank",
                "Import & Restore Cadangan Data penuh (khusus akun Aktif)",
                "Asisten Perintah Suara AI Hands-Free & Print Thermal/Surat Jalan"
            ).forEach { benefit ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = benefit,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Plan 1: Yearly (Best Value)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Paket Tahunan (Hemat 2 Bulan)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = subscriptionState.yearlyPriceLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "ID Produk: ${SubscriptionManager.PRODUCT_ID_YEARLY} • Perpanjangan otomatis via Google Play.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
                Button(
                    onClick = { onSelectPlan(SubscriptionManager.PRODUCT_ID_YEARLY) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("paywall_buy_yearly_button")
                ) {
                    Text("Berlangganan Tahunan", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Plan 2: Monthly
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Paket Bulanan Fleksibel",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subscriptionState.monthlyPriceLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Text(
                    text = "ID Produk: ${SubscriptionManager.PRODUCT_ID_MONTHLY} • Batalkan kapan saja di Google Play.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { onSelectPlan(SubscriptionManager.PRODUCT_ID_MONTHLY) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("paywall_buy_monthly_button")
                ) {
                    Text("Berlangganan Bulanan", fontWeight = FontWeight.Bold)
                }
            }
        }

        Text(
            text = "Saat masa berlaku habis, riwayat transaksi, laporan keuangan, dan fitur Export tetap dapat digunakan tanpa biaya. Perangkat Karyawan tetap dapat mengirim draf menunggu review.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
