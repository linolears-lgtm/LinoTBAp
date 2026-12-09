package com.example.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class AdminRailDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val badgeCount: Int = 0
)

@Composable
fun AdminNavigationRail(
    currentRoute: String?,
    destinations: List<AdminRailDestination>,
    onSelectRoute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationRail(
        modifier = modifier
            .fillMaxHeight()
            .testTag("admin_navigation_rail"),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        windowInsets = WindowInsets.safeDrawing
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            destinations.forEachIndexed { index, dest ->
                val isSelected = currentRoute == dest.route ||
                    (dest.route == "customers" && (currentRoute == "debt_receivable" || currentRoute == "debt_payable")) ||
                    (dest.route == "buku_besar" && (currentRoute == "laporan_global" || currentRoute == "cash_mutation_cash" || currentRoute == "cash_mutation_bank"))

                if (index == 9) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                NavigationRailItem(
                    selected = isSelected,
                    onClick = { onSelectRoute(dest.route) },
                    icon = {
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
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = dest.label,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    label = {
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    alwaysShowLabel = true,
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag(dest.testTag)
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

fun buildAdminRailDestinations(
    dashboardRoute: String,
    nota30Route: String,
    nota300Route: String,
    draftQueueRoute: String,
    pendingDraftCount: Int = 0,
    salesRoute: String,
    expensesRoute: String,
    bukuBesarRoute: String,
    customersRoute: String,
    riwayatRoute: String,
    commoditiesRoute: String,
    devicesRoute: String,
    backupRoute: String
): List<AdminRailDestination> = listOf(
    AdminRailDestination(dashboardRoute, "Beranda", Icons.Filled.Dashboard, "rail_dashboard"),
    AdminRailDestination(nota30Route, "Nota 30", Icons.Filled.Speed, "rail_nota_30"),
    AdminRailDestination(nota300Route, "Nota 300", Icons.Filled.Scale, "rail_nota_300"),
    AdminRailDestination(draftQueueRoute, "Draf 300", Icons.Filled.Inbox, "rail_draft_queue", badgeCount = pendingDraftCount),
    AdminRailDestination(salesRoute, "Jual", Icons.Filled.PointOfSale, "rail_sales"),
    AdminRailDestination(expensesRoute, "Beban", Icons.Filled.ReceiptLong, "rail_expenses"),
    AdminRailDestination(bukuBesarRoute, "Buku Besar", Icons.Filled.AccountBalanceWallet, "rail_buku_besar"),
    AdminRailDestination(customersRoute, "Customer", Icons.Filled.People, "rail_customers"),
    AdminRailDestination(riwayatRoute, "Riwayat", Icons.Filled.History, "rail_riwayat"),
    AdminRailDestination(commoditiesRoute, "Barang", Icons.Filled.Inventory2, "rail_commodities"),
    AdminRailDestination(devicesRoute, "Akses", Icons.Filled.AdminPanelSettings, "rail_devices"),
    AdminRailDestination(backupRoute, "Backup", Icons.Filled.CloudUpload, "rail_data_backup")
)
