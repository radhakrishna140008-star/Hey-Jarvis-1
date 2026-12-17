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
    val verifiedContainer: Color = EmeraldVerifiedBg,
    val lotus: Color = LotusPink,
    val lotusContainer: Color = LotusContainer,
    val gold: Color = AntiqueGold,
    val goldContainer: Color = GoldContainer,
    val cardSurface: Color = JadeCard,
    val elevatedSurface: Color = JadeElevated
)

val LocalJarvisColors = staticCompositionLocalOf { JarvisSemanticColors() }

private val JarvisPortraitColorScheme = darkColorScheme(
    primary = EmeraldSilk,
    onPrimary = Color(0xFF032318),
    primaryContainer = EmeraldContainerDeep,
    onPrimaryContainer = EmeraldGlow,
    secondary = LotusPink,
    onSecondary = Color(0xFF340821),
    secondaryContainer = LotusContainer,
    onSecondaryContainer = LotusLight,
    tertiary = AntiqueGold,
    onTertiary = Color(0xFF2B1E03),
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = GoldLight,
    background = ObsidianVelvet,
    onBackground = IvoryText,
    surface = JadeSurface,
    onSurface = IvoryText,
    surfaceVariant = JadeCard,
    onSurfaceVariant = SageMutedText,
    outline = JadeOutline,
    error = CrimsonError,
    onError = Color(0xFF2B050E),
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFFFFD9DF)
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun JarvisTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalJarvisColors provides JarvisSemanticColors()) {
        MaterialTheme(
            colorScheme = JarvisPortraitColorScheme,
            typography = Typography,
            shapes = JarvisShapes,
            content = content
        )
    }
}
