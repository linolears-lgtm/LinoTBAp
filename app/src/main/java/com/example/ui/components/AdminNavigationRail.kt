package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SIDEBAR_EXPANDED_WIDTH = 236.dp
val SIDEBAR_COLLAPSED_WIDTH = 80.dp

enum class AdminRailSection(val title: String) {
    OPERASIONAL("OPERASIONAL"),
    KEUANGAN("KEUANGAN & DATA"),
    PENGATURAN("PENGATURAN")
}

data class AdminRailDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val section: AdminRailSection,
    val badgeCount: Int = 0,
    val shortLabel: String = label
)

@Composable
fun AdminNavigationRail(
    currentRoute: String?,
    destinations: List<AdminRailDestination>,
    onSelectRoute: (String) -> Unit,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    businessTitle: String = "Nota Timbang",
    modifier: Modifier = Modifier
) {
    val animatedWidth by animateDpAsState(
        targetValue = if (isExpanded) SIDEBAR_EXPANDED_WIDTH else SIDEBAR_COLLAPSED_WIDTH,
        animationSpec = tween(durationMillis = 200),
        label = "tablet_sidebar_width"
    )

    Row(modifier = modifier.fillMaxHeight()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .width(animatedWidth)
                .fillMaxHeight()
                .testTag("admin_navigation_rail")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(vertical = 8.dp)
            ) {
                // Header: Brand + Collapse/Expand Toggle
                if (isExpanded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Scale,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = businessTitle.ifBlank { "Nota Timbang" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Mode Tablet Admin",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1
                            )
                        }
                        IconButton(
                            onClick = onToggleExpanded,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sidebar_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuOpen,
                                contentDescription = "Lipat Menu Samping",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(
                            onClick = onToggleExpanded,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sidebar_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "Buka Menu Samping",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )

                // Scrollable Grouped Destinations
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isExpanded) 10.dp else 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    var lastSection: AdminRailSection? = null
                    destinations.forEach { dest ->
                        val isSelected = currentRoute == dest.route ||
                            (dest.route == "customers" && (currentRoute == "debt_receivable" || currentRoute == "debt_payable")) ||
                            (dest.route == "buku_besar" && (currentRoute == "laporan_global" || currentRoute == "cash_mutation_cash" || currentRoute == "cash_mutation_bank"))

                        if (dest.section != lastSection) {
                            if (lastSection != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                )
                            }
                            if (isExpanded) {
                                Text(
                                    text = dest.section.title,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.8.sp
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(
                                        start = 12.dp,
                                        end = 8.dp,
                                        top = 6.dp,
                                        bottom = 4.dp
                                    )
                                )
                            }
                            lastSection = dest.section
                        }

                        if (isExpanded) {
                            ExpandedSidebarItem(
                                dest = dest,
                                isSelected = isSelected,
                                onClick = { onSelectRoute(dest.route) }
                            )
                        } else {
                            CollapsedSidebarItem(
                                dest = dest,
                                isSelected = isSelected,
                                onClick = { onSelectRoute(dest.route) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ExpandedSidebarItem(
    dest: AdminRailDestination,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(dest.testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = dest.icon,
            contentDescription = dest.label,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = dest.label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        AnimatedVisibility(
            visible = dest.badgeCount > 0,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondary
            ) {
                Text(
                    text = if (dest.badgeCount > 99) "99+" else "${dest.badgeCount}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun CollapsedSidebarItem(
    dest: AdminRailDestination,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val indicatorColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val iconColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val textColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 2.dp)
            .testTag(dest.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(indicatorColor),
            contentAlignment = Alignment.Center
        ) {
            if (dest.badgeCount > 0) {
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ) {
                            Text(
                                text = if (dest.badgeCount > 99) "99+" else "${dest.badgeCount}",
                                fontSize = 9.sp
                            )
                        }
                    }
                ) {
                    Icon(
                        imageVector = dest.icon,
                        contentDescription = dest.label,
                        tint = iconColor,
                        modifier = Modifier.size(21.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = dest.icon,
                    contentDescription = dest.label,
                    tint = iconColor,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Text(
            text = dest.shortLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun buildAdminRailDestinations(
    dashboardRoute: String,
    nota30Route: String,
    notaEceranRoute: String,
    nota300Route: String,
    draftQueueRoute: String,
    pendingDraftCount: Int = 0,
    salesRoute: String,
    expensesRoute: String,
    bukuBesarRoute: String,
    customersRoute: String,
    riwayatRoute: String,
    historicalSummaryRoute: String,
    commoditiesRoute: String,
    devicesRoute: String,
    backupRoute: String
): List<AdminRailDestination> = listOf(
    AdminRailDestination(dashboardRoute, "Beranda", Icons.Filled.Dashboard, "rail_dashboard", AdminRailSection.OPERASIONAL),
    AdminRailDestination(nota30Route, "Nota 30", Icons.Filled.Speed, "rail_nota_30", AdminRailSection.OPERASIONAL),
    AdminRailDestination(notaEceranRoute, "Eceran", Icons.Filled.ShoppingBag, "rail_nota_eceran", AdminRailSection.OPERASIONAL),
    AdminRailDestination(nota300Route, "Nota 300", Icons.Filled.Scale, "rail_nota_300", AdminRailSection.OPERASIONAL),
    AdminRailDestination(draftQueueRoute, "Review Karyawan", Icons.Filled.Inbox, "rail_draft_queue", AdminRailSection.OPERASIONAL, badgeCount = pendingDraftCount, shortLabel = "Review"),
    AdminRailDestination(salesRoute, "Penjualan", Icons.Filled.PointOfSale, "rail_sales", AdminRailSection.OPERASIONAL),
    AdminRailDestination(expensesRoute, "Beban", Icons.AutoMirrored.Filled.ReceiptLong, "rail_expenses", AdminRailSection.KEUANGAN),
    AdminRailDestination(bukuBesarRoute, "Buku Besar", Icons.Filled.AccountBalanceWallet, "rail_buku_besar", AdminRailSection.KEUANGAN),
    AdminRailDestination(customersRoute, "Customer", Icons.Filled.People, "rail_customers", AdminRailSection.KEUANGAN),
    AdminRailDestination(riwayatRoute, "Riwayat", Icons.Filled.History, "rail_riwayat", AdminRailSection.KEUANGAN),
    AdminRailDestination(historicalSummaryRoute, "Rekap Historis", Icons.Filled.Analytics, "rail_rekap_historis", AdminRailSection.KEUANGAN),
    AdminRailDestination(commoditiesRoute, "Hasil Bumi", Icons.Filled.Inventory2, "rail_commodities", AdminRailSection.PENGATURAN),
    AdminRailDestination(devicesRoute, "Akses & PIN", Icons.Filled.AdminPanelSettings, "rail_devices", AdminRailSection.PENGATURAN),
    AdminRailDestination(backupRoute, "Backup & Sync", Icons.Filled.CloudUpload, "rail_data_backup", AdminRailSection.PENGATURAN)
)
