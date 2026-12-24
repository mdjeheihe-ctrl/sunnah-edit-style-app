package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AiVideoStudioColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = OnElectricBlue,
    primaryContainer = ElectricBlueContainer,
    onPrimaryContainer = ElectricBlueBright,
    secondary = CinemaRed,
    onSecondary = TextPrimary,
    secondaryContainer = CinemaRedContainer,
    onSecondaryContainer = CinemaRed,
    tertiary = EmeraldReady,
    onTertiary = StudioBlack,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldReady,
    background = StudioBlack,
    onBackground = TextPrimary,
    surface = StudioCharcoal,
    onSurface = TextPrimary,
    surfaceVariant = StudioPanel,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = StudioCharcoal,
    surfaceContainer = StudioPanel,
    surfaceContainerHigh = StudioPanelElevated,
    outline = StudioBorder,
    outlineVariant = StudioBorder.copy(alpha = 0.6f),
    error = CinemaRed,
    onError = TextPrimary,
    errorContainer = CinemaRedContainer,
    onErrorContainer = CinemaRed
)

private val StudioShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun StudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AiVideoStudioColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
