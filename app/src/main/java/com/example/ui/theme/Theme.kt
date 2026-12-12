package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HandyKeyDarkColorScheme = darkColorScheme(
    primary = WarmCoral,
    onPrimary = WarmCoralOnPrimary,
    primaryContainer = WarmCoralContainer,
    onPrimaryContainer = WarmCoralOnContainer,
    secondary = HardwareEmerald,
    onSecondary = HardwareEmeraldOnSecondary,
    secondaryContainer = HardwareEmeraldContainer,
    onSecondaryContainer = HardwareEmeraldOnContainer,
    tertiary = StudioAmber,
    onTertiary = StudioAmberOnTertiary,
    tertiaryContainer = StudioAmberContainer,
    onTertiaryContainer = StudioAmberOnContainer,
    background = StudioObsidian,
    onBackground = MistInk,
    surface = StudioSurface,
    onSurface = MistInk,
    surfaceVariant = StudioSurfaceContainerHigh,
    onSurfaceVariant = SlateInk,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurfaceContainerLow,
    surfaceContainer = StudioSurfaceContainer,
    surfaceContainerHigh = StudioSurfaceContainerHigh,
    surfaceContainerHighest = StudioSurfaceContainerHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutlineVariant,
    error = StudioError,
    onError = StudioOnError,
    errorContainer = StudioErrorContainer,
    onErrorContainer = StudioOnErrorContainer
)

val HandyKeyShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun HandyKeyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = HandyKeyDarkColorScheme,
        typography = HandyKeyTypography,
        shapes = HandyKeyShapes,
        content = content
    )
}
