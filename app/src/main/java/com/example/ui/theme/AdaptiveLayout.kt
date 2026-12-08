package com.example.ui.theme

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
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
    val isNavigationRailVisible: Boolean = false
) {
    val isCompact: Boolean get() = widthClass == WindowWidthClass.COMPACT
    val isMediumOrLarger: Boolean get() = widthClass != WindowWidthClass.COMPACT
    val isExpanded: Boolean get() = widthClass == WindowWidthClass.EXPANDED

    /**
     * Effective content width inside the active screen (subtracting NavigationRail width when shown).
     */
    val contentWidthDp: Dp
        get() = if (isNavigationRailVisible) (availableWidthDp - 88.dp).coerceAtLeast(320.dp) else availableWidthDp

    /** Show 2 weighing blocks side-by-side when the active screen pane is >= 620.dp wide. */
    val useTwoBlocksPerRow: Boolean get() = contentWidthDp >= 620.dp

    /** Show 2-column card grids on Dashboard, Buku Besar, Sales, and Settings on tablets. */
    val useTwoColumnCards: Boolean get() = contentWidthDp >= 560.dp

    /** Show side-by-side List-Detail panes on Riwayat, Customer, and Staff Today History on wide screens. */
    val useListDetail: Boolean get() = contentWidthDp >= 740.dp

    /** Recommended maximum content width for scrollable columns. */
    val maxContentWidth: Dp
        get() = when (widthClass) {
            WindowWidthClass.COMPACT -> 680.dp
            WindowWidthClass.MEDIUM -> 960.dp
            WindowWidthClass.EXPANDED -> 1280.dp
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
        val info = AdaptiveLayoutInfo(
            widthClass = widthClass,
            availableWidthDp = maxWidth,
            availableHeightDp = maxHeight,
            isNavigationRailVisible = false
        )
        CompositionLocalProvider(LocalAdaptiveLayout provides info) {
            content()
        }
    }
}
