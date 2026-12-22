package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorBorderSubtle = StudioBorder.copy(alpha = 0.55f)

private val StudioDarkColorScheme = darkColorScheme(
    primary = SignalAmber,
    onPrimary = OnAmber,
    primaryContainer = SignalAmberDim,
    onPrimaryContainer = SignalAmberLight,
    secondary = WaveformTeal,
    onSecondary = OnTeal,
    secondaryContainer = WaveformTealDim,
    onSecondaryContainer = StudioPurpleLight,
    tertiary = CoralPulse,
    onTertiary = ObsidianBg,
    tertiaryContainer = CoralPulseDim,
    onTertiaryContainer = CoralPulse,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioBorder,
    outline = StudioBorder,
    outlineVariant = ColorBorderSubtle,
    error = CoralPulse,
    onError = ObsidianBg,
    errorContainer = CoralPulseDim,
    onErrorContainer = CoralPulse,
)

private val StudioLightColorScheme = lightColorScheme(
    primary = AmberLightPrimary,
    onPrimary = IvorySurface,
    secondary = TealLightSecondary,
    onSecondary = IvorySurface,
    background = IvoryBg,
    onBackground = InkPrimary,
    surface = IvorySurface,
    onSurface = InkPrimary,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = InkSecondary,
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun ShrotiStudioTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content,
    )
}
