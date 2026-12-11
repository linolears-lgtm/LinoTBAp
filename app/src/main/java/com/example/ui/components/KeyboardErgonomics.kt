package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

/**
 * Returns true while the software keyboard (IME) is visible on screen.
 * Used to temporarily hide bottom navigation / chrome or collapse bottom docks while typing.
 */
@Composable
fun rememberIsKeyboardVisible(): Boolean {
    val density = LocalDensity.current
    return WindowInsets.ime.getBottom(density) > 0
}

/**
 * Clean edge-to-edge Scaffold insets excluding IME so screen content can consume [PaddingValues]
 * and apply [imePadding] once without double-padding.
 */
@Composable
fun screenScaffoldInsets(): WindowInsets {
    return WindowInsets.safeDrawing.exclude(WindowInsets.ime)
}

/**
 * Applies Scaffold [innerPadding], consumes it, and then applies [imePadding] cleanly with zero
 * double-padding across Android gesture and 3-button navigation modes.
 */
fun Modifier.scaffoldImeContentPadding(innerPadding: PaddingValues): Modifier = this
    .padding(innerPadding)
    .consumeWindowInsets(innerPadding)
    .imePadding()

/**
 * Automatically scrolls the nearest scrollable ancestor so the focused input field plus
 * [breathingRoom] (default 80.dp) below it stays clearly visible above the Android keyboard,
 * both immediately upon gaining focus (e.g. via Next key) and after the IME animation settles.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bringIntoViewOnFocus(
    breathingRoom: Dp = 80.dp,
    extraTopRoom: Dp = 12.dp
): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    var isFocused by remember { mutableStateOf(false) }
    var componentSize by remember { mutableStateOf(IntSize.Zero) }

    val extraBottomPx = with(density) { breathingRoom.toPx() }
    val extraTopPx = with(density) { extraTopRoom.toPx() }

    LaunchedEffect(isFocused, imeBottomPx) {
        if (isFocused) {
            // Immediate request for smooth Next-key transitions while keyboard is already open
            withFrameNanos { }
            val width = componentSize.width.toFloat().coerceAtLeast(1f)
            val height = componentSize.height.toFloat().coerceAtLeast(1f)
            val rect = Rect(
                left = 0f,
                top = -extraTopPx,
                right = width,
                bottom = height + extraBottomPx
            )
            requester.bringIntoView(rect)
            // Re-trigger once keyboard animation finishes settling
            delay(180L)
            if (isFocused) {
                requester.bringIntoView(rect)
            }
        }
    }

    this
        .bringIntoViewRequester(requester)
        .onGloballyPositioned { coordinates ->
            componentSize = coordinates.size
        }
        .onFocusEvent { focusState ->
            isFocused = focusState.isFocused
        }
}

/**
 * Keyboard-aware dialog wrapper for all form dialogs.
 * Shifts smoothly above the Android keyboard via [imePadding], keeps the title header and action
 * buttons sticky and always visible, and makes the form body smoothly scrollable in between.
 */
@Composable
fun KeyboardAwareFormDialog(
    onDismissRequest: () -> Unit,
    title: String,
    subtitle: String? = null,
    maxWidth: Dp = 540.dp,
    headerLeading: (@Composable () -> Unit)? = null,
    scrollableBody: Boolean = true,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxWidth),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Sticky Title Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (headerLeading != null) {
                            headerLeading()
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Scrollable Form Body (wraps content when short, scrolls cleanly when IME shrinks height)
                    val bodyModifier = if (scrollableBody) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    }
                    Column(
                        modifier = bodyModifier,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Sticky Action Footer (always visible above keyboard)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions
                    )
                }
            }
        }
    }
}

/**
 * Overload of [KeyboardAwareFormDialog] accepting custom composable [title] and [buttons] slots,
 * used by form dialogs with rich sticky headers (e.g. tab strips or live balance badges).
 */
@Composable
fun KeyboardAwareFormDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    maxWidth: Dp = 540.dp,
    scrollableBody: Boolean = true,
    buttons: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxWidth),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Sticky Composable Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp)
                    ) {
                        title()
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Scrollable Form Body (wraps content when short, scrolls cleanly when IME shrinks height)
                    val bodyModifier = if (scrollableBody) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    }
                    Column(
                        modifier = bodyModifier,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Sticky Action Footer (always visible above keyboard)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        content = buttons
                    )
                }
            }
        }
    }
}

