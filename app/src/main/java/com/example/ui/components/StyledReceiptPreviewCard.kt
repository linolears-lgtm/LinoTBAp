package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ReceiptActiveThemeHolder
import com.example.data.model.ReceiptThemeMode
import com.example.util.ReceiptCanvasRenderer
import com.example.util.ReceiptDocumentPayload

/**
 * Live WYSIWYG receipt preview card rendered with the currently active ReceiptDesignPreset
 * for the given mode (Mode Hasil Bumi or Mode Toko), ensuring in-app previews match exported PNGs 1:1.
 */
@Composable
fun StyledReceiptPreviewCard(
    payload: ReceiptDocumentPayload,
    contentDescription: String,
    modifier: Modifier = Modifier,
    themeMode: ReceiptThemeMode = ReceiptThemeMode.HASIL_BUMI,
    showThemeBadge: Boolean = true
) {
    val context = LocalContext.current
    remember(context) {
        ReceiptActiveThemeHolder.ensureInitialized(context)
        true
    }
    val activePresetFlow = remember(themeMode) {
        if (themeMode == ReceiptThemeMode.STORE) {
            ReceiptActiveThemeHolder.activeStorePreset
        } else {
            ReceiptActiveThemeHolder.activePreset
        }
    }
    val activePreset by activePresetFlow.collectAsStateWithLifecycle()

    val rendered = remember(payload, activePreset) {
        ReceiptCanvasRenderer.render(payload = payload, preset = activePreset)
    }

    DisposableEffect(rendered) {
        onDispose {
            if (!rendered.bitmap.isRecycled) {
                rendered.bitmap.recycle()
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("styled_receipt_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showThemeBadge) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Tema ${themeMode.shortLabel}: ${activePreset.name}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = rendered.bitmap.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
