package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val HeliosDaylightColorScheme = lightColorScheme(
    primary = PrimaryTeal,
    onPrimary = Color.White,
    primaryContainer = TealContainer,
    onPrimaryContainer = PrimaryTeal,
    secondary = SecondaryAzure,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = SecondaryAzure,
    tertiary = AccentPeach,
    onTertiary = Color.White,
    tertiaryContainer = PeachContainer,
    onTertiaryContainer = TextPrimary,
    background = BackgroundCanvas,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceContainer,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = SurfaceCard,
    surfaceContainerLow = BackgroundCanvas,
    surfaceContainer = SurfaceContainer,
    surfaceContainerHigh = SurfaceContainerHigh,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = QuarantineCrimson,
    onError = Color.White,
    errorContainer = QuarantineCrimsonBg,
    onErrorContainer = QuarantineCrimson
)

val HeliosShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun HeliosTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = HeliosDaylightColorScheme,
        typography = Typography,
        shapes = HeliosShapes,
        content = content
    )
}
