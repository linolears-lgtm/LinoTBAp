package com.example.ui.screens.nota

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MenuLayoutScope
import com.example.domain.Formatters
import com.example.ui.components.LocalWorkspaceLayout
import com.example.ui.components.bringIntoViewOnFocus
import com.example.ui.theme.TabularNumericStyle
import com.example.viewmodel.NotaUiState
import com.example.viewmodel.WeighingBlockSnapshot

val VoiceReadyBlue = Color(0xFF0284C7)
val VoiceStopRed = Color(0xFFDC2626)

@Immutable
class FocusRequesterPool(val items: List<FocusRequester>)

@Composable
fun VoiceAssistantControlBar(
    isVoiceActive: Boolean,
    isSystemSpeaking: Boolean,
    activeVoiceBoxNumber: Int?,
    statusText: String,
    voiceRmsLevel: Float = 0f,
    voiceTranscript: String = "",
    onToggleVoice: () -> Unit
) {
    val borderColor = when {
        isSystemSpeaking -> MaterialTheme.colorScheme.secondary
        isVoiceActive -> VoiceStopRed
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, borderColor, MaterialTheme.shapes.large)
            .testTag("voice_assistant_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onToggleVoice,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isVoiceActive) VoiceStopRed else VoiceReadyBlue,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("voice_input_button")
                ) {
                    Icon(
                        imageVector = if (isVoiceActive) Icons.Filled.StopCircle else Icons.Filled.Mic,
                        contentDescription = if (isVoiceActive) "Stop Suara" else "Input Suara",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isVoiceActive) "Stop Suara" else "Suara Non-Stop",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSystemSpeaking) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = "Asisten berbicara",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        } else if (isVoiceActive) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(VoiceStopRed)
                            )
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.titleSmall,
                            color = when {
                                isSystemSpeaking -> MaterialTheme.colorScheme.secondary
                                isVoiceActive -> Color(0xFFFCA5A5)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("voice_status_text")
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = if (isVoiceActive && activeVoiceBoxNumber != null) {
                            if (isSystemSpeaking) {
                                "Asisten membacakan ulang • Kotak #$activeVoiceBoxNumber"
                            } else {
                                "Kotak #$activeVoiceBoxNumber • sebut banyak angka / 'hapus' / 'kosongkan' / 'selesai'"
                            }
                        } else {
                            "Hands-free id-ID • sebut beruntun (mis. 52,5 48) atau 'hapus' / 'selesai'"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isVoiceActive) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isVoiceActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val activeBars = 12
                    val filledBars = ((voiceRmsLevel.coerceIn(0f, 1f)) * activeBars).toInt()
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (b in 0 until activeBars) {
                            val lit = !isSystemSpeaking && b < filledBars
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(if (lit) 14.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSystemSpeaking -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                                            lit && b >= 9 -> VoiceStopRed
                                            lit -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        }
                                    )
                            )
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (voiceTranscript.isNotBlank()) {
                                "\"$voiceTranscript\""
                            } else if (isSystemSpeaking) {
                                "Mic jeda sejenak (anti-gema)..."
                            } else {
                                "Menunggu suara angka..."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (voiceTranscript.isNotBlank()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("voice_live_transcript")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Isolated, skippable weighing block card: receives only its own @Immutable [WeighingBlockSnapshot],
 * a stable [FocusRequesterPool], and stable ViewModel callbacks so typing in one block never
 * recomposes any other visible block on low-CPU devices.
 */
@Composable
fun WeighingBlockCard(
    block: WeighingBlockSnapshot,
    colsPerBlock: Int,
    totalCells: Int,
    activeVoiceCellInBlock: Int?,
    focusRequesterPool: FocusRequesterPool,
    onCellValueChange: (Int, String) -> Unit,
    onMoveToNextCell: (Int) -> Unit
) {
    val menuSpec = LocalWorkspaceLayout.current.menuSpec(MenuLayoutScope.NOTA_TIMBANG)
    val effectiveCols = menuSpec.gridColumns.coerceIn(2, 5)
    val rowsPerBlock = NotaUiState.ROWS_PER_BLOCK
    val cellsPerBlock = rowsPerBlock * colsPerBlock
    val baseIdx = block.blockIndex * cellsPerBlock
    val isBlockVoiceActive = activeVoiceCellInBlock != null
    val padDp = (10f * menuSpec.paddingFactor).dp
    val spaceDp = (6f * menuSpec.paddingFactor).dp

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isBlockVoiceActive) 1.5.dp else 1.dp,
                color = if (isBlockVoiceActive) {
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = MaterialTheme.shapes.medium
            )
    ) {
        Column(
            modifier = Modifier.padding(padDp),
            verticalArrangement = Arrangement.spacedBy((8f * menuSpec.paddingFactor).dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val blockHeader = if (totalCells == NotaUiState.CAPACITY_30) {
                    "BLOK ${block.blockIndex + 1} • KOTAK ${block.startBox}–${block.endBox} (${effectiveCols} Kol)"
                } else {
                    "BLOK ${block.blockIndex + 1} • KOTAK ${block.startBox}–${block.endBox}"
                }
                Text(
                    text = blockHeader,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isBlockVoiceActive) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                if (block.blockTotal > 0.0) {
                    Text(
                        text = Formatters.formatKg(block.blockTotal),
                        style = TabularNumericStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (effectiveCols == colsPerBlock) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spaceDp)
                ) {
                    for (col in 0 until colsPerBlock) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(spaceDp)
                        ) {
                            for (row in 0 until rowsPerBlock) {
                                val localIndex = col * rowsPerBlock + row
                                val cellIndex = baseIdx + localIndex
                                if (cellIndex >= totalCells || localIndex !in block.cellValues.indices) continue
                                WeighingCellInput(
                                    cellIndex = cellIndex,
                                    boxNumber = cellIndex + 1,
                                    value = block.cellValues[localIndex],
                                    isActiveVoiceTarget = activeVoiceCellInBlock == cellIndex,
                                    focusRequester = focusRequesterPool.items[cellIndex],
                                    isLastCell = cellIndex == totalCells - 1,
                                    onCellValueChange = onCellValueChange,
                                    onMoveToNextCell = onMoveToNextCell
                                )
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )

                            val subtotal = block.colSubtotals.getOrElse(col) { 0.0 }
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "Sub K${col + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Formatters.formatWeightPlain(subtotal),
                                        style = TabularNumericStyle.copy(fontSize = 13.sp),
                                        color = if (subtotal > 0.0) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val localIndices = (0 until cellsPerBlock).filter { localIdx ->
                    val cellIndex = baseIdx + localIdx
                    cellIndex < totalCells && localIdx in block.cellValues.indices
                }
                val cellRows = localIndices.chunked(effectiveCols)
                Column(verticalArrangement = Arrangement.spacedBy(spaceDp)) {
                    cellRows.forEach { rowLocalIndices ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spaceDp)
                        ) {
                            rowLocalIndices.forEach { localIndex ->
                                val cellIndex = baseIdx + localIndex
                                Box(modifier = Modifier.weight(1f)) {
                                    WeighingCellInput(
                                        cellIndex = cellIndex,
                                        boxNumber = cellIndex + 1,
                                        value = block.cellValues[localIndex],
                                        isActiveVoiceTarget = activeVoiceCellInBlock == cellIndex,
                                        focusRequester = focusRequesterPool.items[cellIndex],
                                        isLastCell = cellIndex == totalCells - 1,
                                        onCellValueChange = onCellValueChange,
                                        onMoveToNextCell = onMoveToNextCell
                                    )
                                }
                            }
                            repeat((effectiveCols - rowLocalIndices.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeighingCellInput(
    cellIndex: Int,
    boxNumber: Int,
    value: String,
    isActiveVoiceTarget: Boolean,
    focusRequester: FocusRequester,
    isLastCell: Boolean,
    onCellValueChange: (Int, String) -> Unit,
    onMoveToNextCell: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isFilled = value.isNotEmpty()
    val borderWidth = if (isActiveVoiceTarget) 2.dp else 1.dp
    val borderColor = when {
        isActiveVoiceTarget -> MaterialTheme.colorScheme.secondary
        isFilled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val bgColor = when {
        isActiveVoiceTarget -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
        isFilled -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .bringIntoViewOnFocus(breathingRoom = 84.dp)
            .clip(MaterialTheme.shapes.small)
            .background(bgColor)
            .border(borderWidth, borderColor, MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = "$boxNumber",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (isActiveVoiceTarget) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (isActiveVoiceTarget) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
            },
            modifier = Modifier.align(Alignment.TopStart)
        )

        BasicTextField(
            value = value,
            onValueChange = { onCellValueChange(cellIndex, it) },
            singleLine = true,
            textStyle = TabularNumericStyle.copy(
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = if (isLastCell) ImeAction.Done else ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { onMoveToNextCell(cellIndex) }
            ),
            cursorBrush = SolidColor(
                if (isActiveVoiceTarget) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomEnd)
                .padding(top = 12.dp)
                .focusRequester(focusRequester)
                .testTag("weight_cell_$boxNumber"),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = if (isActiveVoiceTarget) "●" else "0",
                            style = TabularNumericStyle.copy(
                                fontSize = if (isActiveVoiceTarget) 12.sp else 14.sp,
                                color = if (isActiveVoiceTarget) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                }
                            )
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}
