package com.example.smartsplit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SemanticMoneyColors(
    val positive: Color,
    val positiveContainer: Color,
    val negative: Color,
    val negativeContainer: Color,
    val warning: Color
)

val LocalMoneyColors = staticCompositionLocalOf {
    SemanticMoneyColors(
        positive = PositiveLight,
        positiveContainer = PositiveContainerLight,
        negative = NegativeLight,
        negativeContainer = NegativeContainerLight,
        warning = WarningLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = EmeraldOnPrimaryLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = AmberSecondaryLight,
    onSecondary = AmberOnSecondaryLight,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = AmberOnContainerLight,
    tertiary = SlateTertiaryLight,
    tertiaryContainer = SlateContainerLight,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceCardLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    error = NegativeLight,
    errorContainer = NegativeContainerLight
)

/**
 * Light-only Material 3 theme using SmartSplit's emerald-teal fintech palette.
 */
@Composable
fun SmartSplitTheme(
    content: @Composable () -> Unit
) {
    val moneyColors = SemanticMoneyColors(
        positive = PositiveLight,
        positiveContainer = PositiveContainerLight,
        negative = NegativeLight,
        negativeContainer = NegativeContainerLight,
        warning = WarningLight
    )

    CompositionLocalProvider(LocalMoneyColors provides moneyColors) {
        MaterialTheme(
            colorScheme = LightColorScheme,
            typography = SmartSplitTypography,
            shapes = SmartSplitShapes,
            content = content
        )
    }
}
