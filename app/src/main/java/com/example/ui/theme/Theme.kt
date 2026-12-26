package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SnopxColorScheme = darkColorScheme(
    primary = CrimsonPulse,
    onPrimary = TextPrimary,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = CrimsonBright,
    secondary = CrimsonBright,
    onSecondary = VoidBlack,
    secondaryContainer = CharcoalPanel,
    onSecondaryContainer = TextPrimary,
    tertiary = OnlineEmerald,
    onTertiary = VoidBlack,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalPanel,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = CharcoalPanel,
    surfaceContainerHigh = GraphiteCard,
    surfaceContainerHighest = CarbonBorder,
    outline = CarbonBorder,
    outlineVariant = Color(0xFF23232D),
    error = DangerRed,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonBright
)

private val SnopxShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SnopxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SnopxColorScheme,
        typography = SnopxTypography,
        shapes = SnopxShapes,
        content = content
    )
}
