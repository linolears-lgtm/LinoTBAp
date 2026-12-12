package com.example.ui.theme

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class WindowWidthClass {
    COMPACT,   // < 600.dp (Phone portrait)
    MEDIUM,    // 600.dp .. 839.dp (Tablet portrait / unfolded foldable)
    EXPANDED   // >= 840.dp (Tablet landscape / wide screen)
}

@Immutable
data class AdaptiveLayoutInfo(
    val widthClass: WindowWidthClass = WindowWidthClass.COMPACT,
    val availableWidthDp: Dp = 400.dp,
    val availableHeightDp: Dp = 800.dp,
    val isNavigationRailVisible: Boolean = false,
    val sidebarWidthDp: Dp = 0.dp
) {
    val isCompact: Boolean get() = widthClass == WindowWidthClass.COMPACT
    val isMediumOrLarger: Boolean get() = widthClass != WindowWidthClass.COMPACT
    val isExpanded: Boolean get() = widthClass == WindowWidthClass.EXPANDED
    val isLandscape: Boolean get() = availableWidthDp > availableHeightDp

    /**
     * Effective content width inside the active screen (subtracting current sidebar width).
     */
    val contentWidthDp: Dp
        get() {
            val reserved = when {
                !isNavigationRailVisible -> 0.dp
                sidebarWidthDp > 0.dp -> sidebarWidthDp
                else -> 80.dp
            }
            return (availableWidthDp - reserved).coerceAtLeast(320.dp)
        }

    /** Show 2 weighing blocks side-by-side when the active weighing pane is >= 600.dp wide. */
    val useTwoBlocksPerRow: Boolean get() = contentWidthDp >= 600.dp

    /** Show 2-column card grids on portrait and landscape tablets. */
    val useTwoColumnCards: Boolean get() = contentWidthDp >= 540.dp

    /** Show 3-column card grids on spacious landscape tablets. */
    val useThreeColumnCards: Boolean get() = contentWidthDp >= 860.dp

    /** Show 4 KPI tiles in a single horizontal executive row on wide landscape tablets. */
    val useFourColumnKpi: Boolean get() = contentWidthDp >= 820.dp

    /**
     * Show 2-pane POS / workstation layouts (Input/Filter left, Live Summary/Results right)
     * on Nota Timbang, Nota Eceran, Penjualan, and Rekap Historis.
     * Activates on both landscape tablets and portrait tablets when the sidebar is collapsed.
     */
    val useSplitPane: Boolean get() = contentWidthDp >= 680.dp

    /**
     * Show side-by-side List-Detail panes on Riwayat, Customer, Draf 300, and Staff Today History.
     * Activates on both landscape and portrait tablets when sufficient width is available.
     */
    val useListDetail: Boolean get() = contentWidthDp >= 660.dp

    /**
     * Tablet Dual-View Split-Screen (>= 768.dp): Left 50% Hasil Bumi + Right 50% Mode Toko.
     */
    val isDualViewCapable: Boolean get() = availableWidthDp >= 768.dp

    /** Recommended maximum content width for single-scroll columns. */
    val maxContentWidth: Dp
        get() = when (widthClass) {
            WindowWidthClass.COMPACT -> 680.dp
            WindowWidthClass.MEDIUM -> 1040.dp
            WindowWidthClass.EXPANDED -> 1440.dp
        }
}

val LocalAdaptiveLayout = compositionLocalOf { AdaptiveLayoutInfo() }

@Composable
fun ProvideAdaptiveLayout(
    content: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthClass = when {
            maxWidth >= 840.dp -> WindowWidthClass.EXPANDED
            maxWidth >= 600.dp -> WindowWidthClass.MEDIUM
            else -> WindowWidthClass.COMPACT
        }
        val info = remember(widthClass, maxWidth, maxHeight) {
            AdaptiveLayoutInfo(
                widthClass = widthClass,
                availableWidthDp = maxWidth,
                availableHeightDp = maxHeight,
                isNavigationRailVisible = false,
                sidebarWidthDp = 0.dp
            )
        }
        CompositionLocalProvider(LocalAdaptiveLayout provides info) {
            content()
        }
    }
}
