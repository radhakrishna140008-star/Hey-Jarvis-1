package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class JarvisSemanticColors(
    val warning: Color = AlertAmber,
    val warningContainer: Color = AmberContainer,
    val verified: Color = VerifiedEmerald,
    val verifiedContainer: Color = EmeraldContainer,
    val cardSurface: Color = SlateCard,
    val elevatedSurface: Color = SlateElevated
)

val LocalJarvisColors = staticCompositionLocalOf { JarvisSemanticColors() }

private val JarvisDarkColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = Color(0xFF002026),
    primaryContainer = ArcCyanContainer,
    onPrimaryContainer = ArcCyanLight,
    secondary = CobaltEnergy,
    onSecondary = Color(0xFF071636),
    secondaryContainer = CobaltContainer,
    onSecondaryContainer = CobaltLight,
    tertiary = VerifiedEmerald,
    onTertiary = Color(0xFF02261B),
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldLight,
    background = ObsidianSpace,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    outline = SlateOutline,
    error = CrimsonError,
    onError = Color(0xFF2B050E),
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFFFFD9DF)
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JarvisTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalJarvisColors provides JarvisSemanticColors()) {
        MaterialTheme(
            colorScheme = JarvisDarkColorScheme,
            typography = Typography,
            shapes = JarvisShapes,
            content = content
        )
    }
}
