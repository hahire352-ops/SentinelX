package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SentinelAccents(
    val shield: Color = EmeraldShield,
    val shieldContainer: Color = EmeraldDim,
    val cyan: Color = CyanKey,
    val cyanContainer: Color = CyanDim,
    val warning: Color = AmberWarn,
    val warningContainer: Color = AmberDim,
    val danger: Color = CrimsonAlert,
    val dangerContainer: Color = CrimsonDim,
    val note: Color = VioletNote,
    val noteContainer: Color = VioletDim,
    val border: Color = HairlineBorder,
    val borderSoft: Color = HairlineSoft,
    val surfaceElevated: Color = SlateElevated
)

val LocalSentinelAccents = staticCompositionLocalOf { SentinelAccents() }

private val SentinelDarkColorScheme = darkColorScheme(
    primary = EmeraldShield,
    onPrimary = InkInverse,
    primaryContainer = EmeraldDim,
    onPrimaryContainer = EmeraldBright,
    secondary = CyanKey,
    onSecondary = ObsidianDeep,
    secondaryContainer = CyanDim,
    onSecondaryContainer = CyanKey,
    tertiary = VioletNote,
    onTertiary = ObsidianDeep,
    tertiaryContainer = VioletDim,
    onTertiaryContainer = VioletNote,
    background = Obsidian,
    onBackground = InkPrimary,
    surface = SlateSurface,
    onSurface = InkPrimary,
    surfaceVariant = GraphiteCard,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianDeep,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateElevated,
    surfaceContainerHigh = GraphiteCard,
    surfaceContainerHighest = Color(0xFF223044),
    outline = HairlineBorder,
    outlineVariant = HairlineSoft,
    error = CrimsonAlert,
    onError = Color(0xFF2D060D),
    errorContainer = CrimsonDim,
    onErrorContainer = CrimsonAlert
)

val SentinelShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object SentinelTheme {
    val accents: SentinelAccents
        @Composable
        get() = LocalSentinelAccents.current
}

@Composable
fun SentinelXTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalSentinelAccents provides SentinelAccents()) {
        MaterialTheme(
            colorScheme = SentinelDarkColorScheme,
            typography = SentinelTypography,
            shapes = SentinelShapes,
            content = content
        )
    }
}
