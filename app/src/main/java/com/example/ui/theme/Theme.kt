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
    val lotus: Color = RoseBlush,
    val lotusContainer: Color = RoseBlushContainer,
    val gold: Color = PearlGold,
    val goldContainer: Color = PearlGoldContainer,
    val cardSurface: Color = DuskCard,
    val elevatedSurface: Color = DuskElevated
)

val LocalJarvisColors = staticCompositionLocalOf { JarvisSemanticColors() }

private val JarvisPortraitColorScheme = darkColorScheme(
    primary = PearlGold,
    onPrimary = Color(0xFF281B05),
    primaryContainer = PearlGoldContainer,
    onPrimaryContainer = ChikankariIvory,
    secondary = RoseBlush,
    onSecondary = Color(0xFF33110E),
    secondaryContainer = RoseBlushContainer,
    onSecondaryContainer = RoseBlushLight,
    tertiary = WarmAmber,
    onTertiary = Color(0xFF2A1B06),
    tertiaryContainer = WarmAmberContainer,
    onTertiaryContainer = WarmAmberLight,
    background = CharcoalNight,
    onBackground = IvoryText,
    surface = DuskSlateSurface,
    onSurface = IvoryText,
    surfaceVariant = DuskCard,
    onSurfaceVariant = WarmMutedText,
    outline = DuskOutline,
    error = CrimsonError,
    onError = Color(0xFF2B050B),
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFFFFD9DE)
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
