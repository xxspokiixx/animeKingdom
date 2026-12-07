package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KuroDarkColorScheme = darkColorScheme(
    primary = ElectricCrimson,
    onPrimary = InkWhite,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = InkWhite,
    secondary = CyberCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = CyberCyan,
    tertiary = AmberGold,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = InkWhite,
    surface = MidnightSurface,
    onSurface = InkWhite,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = MutedSlateText,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = HighSlate,
    outline = SubtleOutline,
    outlineVariant = SubtleOutline.copy(alpha = 0.5f),
    error = ErrorRose,
    onError = InkWhite,
)

val KuroShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun KuroStreamTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = KuroDarkColorScheme,
        typography = KuroTypography,
        shapes = KuroShapes,
        content = content
    )
}
