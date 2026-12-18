package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class CognivaSemanticColors(
    val verified: Color,
    val verifiedContainer: Color,
    val partial: Color,
    val partialContainer: Color,
    val unverified: Color,
    val unverifiedContainer: Color,
    val unavailable: Color,
    val unavailableContainer: Color,
    val accentCobalt: Color,
    val accentGold: Color,
    val isDark: Boolean
)

private val LightCognivaSemanticColors = CognivaSemanticColors(
    verified = StatusVerifiedGreen,
    verifiedContainer = StatusVerifiedContainer,
    partial = StatusPartialAmber,
    partialContainer = StatusPartialContainer,
    unverified = StatusUnverifiedSlate,
    unverifiedContainer = StatusUnverifiedContainer,
    unavailable = StatusUnavailableCrimson,
    unavailableContainer = StatusUnavailableContainer,
    accentCobalt = ScholarCobalt,
    accentGold = BrassAmber,
    isDark = false
)

private val DarkCognivaSemanticColors = CognivaSemanticColors(
    verified = DarkStatusVerifiedGreen,
    verifiedContainer = DarkStatusVerifiedContainer,
    partial = DarkStatusPartialAmber,
    partialContainer = DarkStatusPartialContainer,
    unverified = DarkStatusUnverifiedSlate,
    unverifiedContainer = DarkStatusUnverifiedContainer,
    unavailable = DarkStatusUnavailableCrimson,
    unavailableContainer = DarkStatusUnavailableContainer,
    accentCobalt = ScholarCobaltDark,
    accentGold = NightBrass,
    isDark = true
)

val LocalCognivaColors = staticCompositionLocalOf { LightCognivaSemanticColors }

val MaterialTheme.cognivaColors: CognivaSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalCognivaColors.current

private val LightColorScheme = lightColorScheme(
    primary = OxfordNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3F0),
    onPrimaryContainer = OxfordNavy,
    secondary = DeepAcademicTeal,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2ECEE),
    onSecondaryContainer = Color(0xFF0A363A),
    tertiary = BrassAmber,
    onTertiary = Color(0xFF281800),
    tertiaryContainer = Color(0xFFFFECCF),
    onTertiaryContainer = Color(0xFF472A00),
    background = WarmParchment,
    onBackground = SlateInk,
    surface = CrispPaper,
    onSurface = SlateInk,
    surfaceVariant = SoftVellum,
    onSurfaceVariant = MutedInk,
    outline = HairlineStone,
    outlineVariant = Color(0xFFE9E3D7),
    error = StatusUnavailableCrimson,
    onError = Color.White,
    errorContainer = StatusUnavailableContainer,
    onErrorContainer = Color(0xFF410E0B)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF9AC4E8),
    onPrimary = Color(0xFF0B253C),
    primaryContainer = NightNavyContainer,
    onPrimaryContainer = Color(0xFFD6E3F0),
    secondary = NightTeal,
    onSecondary = Color(0xFF073438),
    secondaryContainer = Color(0xFF144B4F),
    onSecondaryContainer = Color(0xFFC2ECEF),
    tertiary = NightBrass,
    onTertiary = Color(0xFF3E2600),
    tertiaryContainer = Color(0xFF5A3900),
    onTertiaryContainer = Color(0xFFFFDFB2),
    background = NightScholarBg,
    onBackground = NightInk,
    surface = NightScholarSurface,
    onSurface = NightInk,
    surfaceVariant = NightScholarSurfaceElevated,
    onSurfaceVariant = NightMutedInk,
    outline = Color(0xFF314459),
    outlineVariant = Color(0xFF223344),
    error = DarkStatusUnavailableCrimson,
    onError = Color(0xFF601410),
    errorContainer = DarkStatusUnavailableContainer,
    onErrorContainer = Color(0xFFF9DEDC)
)

val CognivaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CognivaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val semanticColors = if (darkTheme) DarkCognivaSemanticColors else LightCognivaSemanticColors

    CompositionLocalProvider(LocalCognivaColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CognivaTypography,
            shapes = CognivaShapes,
            content = content
        )
    }
}
