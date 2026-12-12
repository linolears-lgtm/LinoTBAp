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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.MenuOpen
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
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

enum class StaffSection(
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val testTag: String
) {
    HOME("Beranda", "Beranda", Icons.Filled.Dashboard, "staff_rail_home"),
    STORE_POS("Kasir Penjualan", "Kasir Toko", Icons.Filled.PointOfSale, "staff_rail_store_pos"),
    STORE_STOCK("Cek Buku Stok", "Buku Stok", Icons.Filled.Inventory2, "staff_rail_store_stock"),
    ECERAN("Nota Eceran", "Eceran", Icons.Filled.ShoppingBag, "staff_rail_eceran"),
    NOTA_30("Nota 30", "Nota 30", Icons.Filled.Speed, "staff_rail_nota_30"),
    NOTA_300("Nota 300", "Nota 300", Icons.Filled.Scale, "staff_rail_nota_300"),
    TODAY_HISTORY("Riwayat Hari Ini", "Riwayat", Icons.Filled.History, "staff_rail_history")
}

@Composable
fun StaffNavigationRail(
    currentSection: StaffSection,
    todayCount: Int,
    onSelectSection: (StaffSection) -> Unit,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    businessTitle: String,
    hasUpdateHighlight: Boolean,
    onRequestUpdateCheck: () -> Unit,
    onRequestAdminUnlock: () -> Unit,
    allowEceran: Boolean = true,
    isEmailLinkedStaff: Boolean = false,
    unackedOrderCount: Int = 0,
    onOpenOrders: () -> Unit = {},
    onCallAdminIntercom: () -> Unit = {},
    onUnlinkStaffAccount: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val animatedWidth by animateDpAsState(
        targetValue = if (isExpanded) SIDEBAR_EXPANDED_WIDTH else SIDEBAR_COLLAPSED_WIDTH,
        animationSpec = tween(durationMillis = 200),
        label = "staff_tablet_sidebar_width"
    )

    Row(modifier = modifier.fillMaxHeight()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .width(animatedWidth)
                .fillMaxHeight()
                .testTag("staff_navigation_rail")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(vertical = 8.dp)
            ) {
                // Header: Brand + Collapse/Expand Toggle (matches AdminNavigationRail)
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
                                .background(MaterialTheme.colorScheme.secondary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Scale,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondary,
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
                                text = "Mode Tablet Karyawan",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1
                            )
                        }
                        IconButton(
                            onClick = onToggleExpanded,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("staff_sidebar_toggle_button")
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
                                .testTag("staff_sidebar_toggle_button")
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

                // Main Staff Destinations
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isExpanded) 10.dp else 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (isExpanded) {
                        Text(
                            text = "MENU KARYAWAN",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                        )
                    }

                    buildList {
                        add(StaffSection.HOME)
                        add(StaffSection.STORE_POS)
                        add(StaffSection.STORE_STOCK)
                        if (allowEceran) add(StaffSection.ECERAN)
                        add(StaffSection.NOTA_30)
                        add(StaffSection.NOTA_300)
                    }.forEach { section ->
                        StaffRailItem(
                            section = section,
                            isSelected = currentSection == section,
                            isExpanded = isExpanded,
                            badgeCount = 0,
                            onClick = { onSelectSection(section) }
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )

                    if (isExpanded) {
                        Text(
                            text = "AKTIVITAS HARI INI",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                        )
                    }

                    StaffRailItem(
                        section = StaffSection.TODAY_HISTORY,
                        isSelected = currentSection == StaffSection.TODAY_HISTORY,
                        isExpanded = isExpanded,
                        badgeCount = todayCount,
                        onClick = { onSelectSection(StaffSection.TODAY_HISTORY) }
                    )
                }

                // Bottom Utility Actions: Play Store Update & Admin PIN Unlock
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isExpanded) 10.dp else 6.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    StaffRailUtilityAction(
                        label = if (unackedOrderCount > 0) "Order ($unackedOrderCount)" else "Order Tim",
                        shortLabel = if (unackedOrderCount > 0) "Order ($unackedOrderCount)" else "Order",
                        icon = Icons.Filled.ReceiptLong,
                        tint = if (unackedOrderCount > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        isExpanded = isExpanded,
                        testTag = "staff_rail_orders_button",
                        onClick = onOpenOrders
                    )
                    StaffRailUtilityAction(
                        label = "Panggil Admin",
                        shortLabel = "Intercom",
                        icon = Icons.Filled.Campaign,
                        tint = MaterialTheme.colorScheme.tertiary,
                        isExpanded = isExpanded,
                        testTag = "staff_rail_intercom_button",
                        onClick = onCallAdminIntercom
                    )
                    StaffRailUtilityAction(
                        label = "Cek Update",
                        shortLabel = "Update",
                        icon = Icons.Filled.SystemUpdate,
                        tint = if (hasUpdateHighlight) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        isExpanded = isExpanded,
                        testTag = "staff_rail_update_button",
                        onClick = onRequestUpdateCheck
                    )
                    StaffRailUtilityAction(
                        label = "Keluar Tim",
                        shortLabel = "Keluar",
                        icon = Icons.AutoMirrored.Filled.ExitToApp,
                        tint = MaterialTheme.colorScheme.error,
                        isExpanded = isExpanded,
                        testTag = "staff_rail_unlink_button",
                        onClick = onUnlinkStaffAccount
                    )
                }
            }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun StaffRailItem(
    section: StaffSection,
    isSelected: Boolean,
    isExpanded: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    if (isExpanded) {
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
                .testTag(section.testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = section.icon,
                contentDescription = section.label,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = section.label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            AnimatedVisibility(
                visible = badgeCount > 0,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondary
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    } else {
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
                .testTag(section.testTag),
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
                if (badgeCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ) {
                                Text(
                                    text = if (badgeCount > 99) "99+" else "$badgeCount",
                                    fontSize = 9.sp
                                )
                            }
                        }
                    ) {
                        Icon(
                            imageVector = section.icon,
                            contentDescription = section.label,
                            tint = iconColor,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = section.label,
                        tint = iconColor,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Text(
                text = section.shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StaffRailUtilityAction(
    label: String,
    shortLabel: String,
    icon: ImageVector,
    tint: Color,
    isExpanded: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    if (isExpanded) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 2.dp)
                .testTag(testTag),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = shortLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
