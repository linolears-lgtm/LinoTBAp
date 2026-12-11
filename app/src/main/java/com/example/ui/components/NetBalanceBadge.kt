package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Formatters
import com.example.ui.theme.TabularNumericStyle
import kotlin.math.abs

data class BalanceBadgeColors(
    val container: Color,
    val content: Color,
    val border: Color,
    val statusLabel: String,
    val formattedValue: String
)

/**
 * High-contrast semantic styling for unified net balance:
 *  - Positive (+, Piutang/Kasbon): deep emerald background + crisp mint text + emerald border
 *  - Negative (−, Utang Kita/Titipan): deep coral-red background + crisp light-red text + coral border
 *  - Zero (Lunas): neutral container + muted chalk text (visually distinct from + green)
 */
@Composable
fun rememberNetBalanceColors(
    netBalance: Double,
    positiveLabel: String = "Piutang",
    negativeLabel: String = "Utang Kita",
    zeroLabel: String = "Lunas"
): BalanceBadgeColors {
    val cs = MaterialTheme.colorScheme
    return when {
        netBalance > 0.5 -> BalanceBadgeColors(
            container = cs.primaryContainer,
            content = cs.onPrimaryContainer,
            border = cs.primary.copy(alpha = 0.78f),
            statusLabel = positiveLabel,
            formattedValue = "+${Formatters.formatRupiah(netBalance)}"
        )

        netBalance < -0.5 -> BalanceBadgeColors(
            container = cs.errorContainer,
            content = cs.onErrorContainer,
            border = cs.error.copy(alpha = 0.78f),
            statusLabel = negativeLabel,
            formattedValue = "−${Formatters.formatRupiah(abs(netBalance))}"
        )

        else -> BalanceBadgeColors(
            container = cs.surfaceContainerHighest,
            content = cs.onSurfaceVariant,
            border = cs.outlineVariant,
            statusLabel = zeroLabel,
            formattedValue = "Rp 0.00"
        )
    }
}

/**
 * Compact high-contrast pill for cards, lists, and simulation arrows (+Rp ... in green, −Rp ... in red, Lunas in neutral).
 */
@Composable
fun NetBalancePill(
    netBalance: Double,
    modifier: Modifier = Modifier,
    showStatusLabel: Boolean = true,
    positiveLabel: String = "Piutang",
    negativeLabel: String = "Utang Kita",
    zeroLabel: String = "Lunas",
    amountFontSize: TextUnit = 13.sp,
    compactZeroAsBadgeOnly: Boolean = false
) {
    val style = rememberNetBalanceColors(
        netBalance = netBalance,
        positiveLabel = positiveLabel,
        negativeLabel = negativeLabel,
        zeroLabel = zeroLabel
    )
    val isZero = abs(netBalance) <= 0.5

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = style.container,
        modifier = modifier.border(1.2.dp, style.border, RoundedCornerShape(10.dp))
    ) {
        if (isZero && compactZeroAsBadgeOnly) {
            Text(
                text = style.statusLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = style.content,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                if (showStatusLabel) {
                    Text(
                        text = style.statusLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = style.content.copy(alpha = 0.9f),
                        maxLines = 1
                    )
                }
                Text(
                    text = style.formattedValue,
                    style = TabularNumericStyle.copy(
                        fontSize = amountFontSize,
                        fontWeight = FontWeight.Bold
                    ),
                    color = style.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Inline single-row high-contrast badge for simulation banners and mutation direction chips.
 */
@Composable
fun InlineSignedBalanceChip(
    netBalance: Double,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 12.sp
) {
    val style = rememberNetBalanceColors(netBalance)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = style.container,
        modifier = modifier.border(1.dp, style.border, RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (abs(netBalance) <= 0.5) "Rp 0.00 (Lunas)" else style.formattedValue,
                style = TabularNumericStyle.copy(fontSize = fontSize, fontWeight = FontWeight.Bold),
                color = style.content,
                maxLines = 1
            )
        }
    }
}

/**
 * High-contrast Bayar (+) / Terima (−) action tag for mutation history rows.
 */
@Composable
fun MutationDirectionBadge(
    isBayar: Boolean,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val bg = if (isBayar) cs.primaryContainer else cs.errorContainer
    val fg = if (isBayar) cs.onPrimaryContainer else cs.onErrorContainer
    val border = if (isBayar) cs.primary.copy(alpha = 0.75f) else cs.error.copy(alpha = 0.75f)
    val label = if (isBayar) "BAYAR (+)" else "TERIMA (−)"

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        modifier = modifier.border(1.dp, border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            ),
            color = fg,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

/**
 * High-contrast live party balance banner shown inside Nota Timbang (Purchase) and Penjualan (Sales)
 * whenever the selected seller/buyer has an active non-zero balance, with 1-tap Potong Saldo CTA
 * when the balance offsets the current note.
 */
@Composable
fun PartyBalanceNotaBanner(
    partyName: String,
    netBalance: Double,
    unpaidNoteCount: Int,
    canOffsetCurrentNote: Boolean,
    appliedOffsetAmount: Double,
    maxApplicableOffset: Double,
    onApplyFullOffset: () -> Unit,
    onClearOffset: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (abs(netBalance) <= 0.5) return
    val style = rememberNetBalanceColors(
        netBalance = netBalance,
        positiveLabel = "Piutang / Kasbon",
        negativeLabel = "Utang Kita / Titipan"
    )
    val cs = MaterialTheme.colorScheme
    val isOffsetActive = appliedOffsetAmount > 0.5

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = style.container,
        modifier = modifier
            .border(1.5.dp, style.border, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(0.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "SALDO ${partyName.uppercase()} • ${style.statusLabel.uppercase()}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = style.content.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = style.formattedValue,
                        style = TabularNumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        color = style.content
                    )
                    if (unpaidNoteCount > 0) {
                        Text(
                            text = "Termasuk $unpaidNoteCount nota sebelumnya yang belum lunas",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = style.content.copy(alpha = 0.82f)
                        )
                    }
                }
            }

            if (canOffsetCurrentNote) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isOffsetActive) {
                        androidx.compose.material3.Button(
                            onClick = onApplyFullOffset,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = cs.surface,
                                contentColor = style.content
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Potong Saldo: ${Formatters.formatRupiah(appliedOffsetAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        androidx.compose.material3.TextButton(
                            onClick = onClearOffset,
                            colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                                contentColor = style.content
                            )
                        ) {
                            Text("Batal", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    } else {
                        val buttonText = if (maxApplicableOffset > 0.5) {
                            "Potong Saldo (${Formatters.formatRupiah(maxApplicableOffset)})"
                        } else {
                            "Potong Saldo Saat Nota Ini"
                        }
                        androidx.compose.material3.Button(
                            onClick = onApplyFullOffset,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = if (netBalance > 0.5) cs.primary else cs.error,
                                contentColor = if (netBalance > 0.5) cs.onPrimary else cs.onError
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = buttonText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

