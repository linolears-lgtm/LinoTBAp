package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FieldDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = AmberSecondary,
    onSecondary = AmberOnSecondary,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberOnContainer,
    tertiary = TealTertiary,
    onTertiary = TealOnTertiary,
    tertiaryContainer = TealContainer,
    onTertiaryContainer = TealOnContainer,
    background = FieldBg,
    onBackground = ChalkOnSurface,
    surface = FieldSurface,
    onSurface = ChalkOnSurface,
    surfaceVariant = FieldSurfaceContainerHigh,
    onSurfaceVariant = MutedSageOnSurfaceVariant,
    surfaceContainerLowest = FieldSurfaceContainerLowest,
    surfaceContainerLow = FieldSurfaceContainerLow,
    surfaceContainer = FieldSurfaceContainer,
    surfaceContainerHigh = FieldSurfaceContainerHigh,
    surfaceContainerHighest = FieldSurfaceContainerHighest,
    outline = FieldOutline,
    outlineVariant = FieldOutlineVariant,
    error = CoralError,
    onError = CoralOnError,
    errorContainer = CoralErrorContainer,
    onErrorContainer = CoralOnErrorContainer
)

private val FieldShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NotaTimbangTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FieldDarkColorScheme,
        typography = Typography,
        shapes = FieldShapes,
        content = content
    )
}
