package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.example.R

val FrauncesFontFamily = FontFamily(
    Font(R.font.fraunces, FontWeight.Normal),
    Font(R.font.fraunces, FontWeight.SemiBold),
    Font(R.font.fraunces, FontWeight.Bold)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium)
)

val StixTwoMathFontFamily = FontFamily(
    Font(R.font.stix_two_text, FontWeight.Normal),
    Font(R.font.stix_two_text, FontWeight.SemiBold),
    Font(R.font.stix_two_text, FontWeight.Bold)
)

/**
 * Centralized textbook-grade spacing, indentation, and typographic tracking variables
 * shared across lesson reading, worked proofs, Markdown blocks, and KaTeX equation surfaces.
 */
object EditorialSpacing {
    val ReaderHorizontalPadding = 22.dp
    val ReaderVerticalPadding = 24.dp
    val SectionGap = 28.dp
    val SectionInnerGap = 14.dp
    val PreHeadingGap = 20.dp
    val HeadingToBodyGap = 6.dp
    val ParagraphGap = 14.dp
    val ListItemGap = 10.dp
    val DisplayMathVertical = 12.dp
    val DisplayMathInnerPaddingH = 12.dp
    val DisplayMathInnerPaddingV = 10.dp
    val ProofBlockVertical = 14.dp
    val ProofInnerGap = 12.dp
    val ProofStepGap = 16.dp
    val CalloutPaddingH = 16.dp
    val CalloutPaddingV = 14.dp
    val CalloutInnerGap = 8.dp
    val StepBadgeSize = 26.dp
    val StepContentIndent = 38.dp

    val EyebrowTracking = 1.0.sp
    val SubtleEyebrowTracking = 0.85.sp
}

/**
 * Dynamically derives an airy textbook line height proportional to this [TextStyle]'s `fontSize`
 * instead of overriding accessibility/reader font-scale preferences with static `sp` literals.
 */
fun TextStyle.withEditorialLineHeight(
    multiplier: Float = 1.58f,
    fallbackFontSizeSp: Float = 15f
): TextStyle {
    val baseSp = if (fontSize.isSpecified) fontSize.value else fallbackFontSizeSp
    return copy(lineHeight = (baseSp * multiplier).sp)
}

/**
 * Scales a heading or caption proportionally relative to a body reading style so user-selected
 * reading sizes (`fontScale`) keep the entire typographic hierarchy balanced.
 */
fun TextStyle.scaledRelativeTo(
    referenceBodyStyle: TextStyle,
    referenceDefaultBodySp: Float = 14.5f,
    lineHeightRatio: Float = 1.38f
): TextStyle {
    val refSp = if (referenceBodyStyle.fontSize.isSpecified) referenceBodyStyle.fontSize.value else referenceDefaultBodySp
    val scale = (refSp / referenceDefaultBodySp).coerceIn(0.88f, 1.35f)
    val ownSp = if (fontSize.isSpecified) fontSize.value else referenceDefaultBodySp
    val scaledSp = ownSp * scale
    return copy(
        fontSize = scaledSp.sp,
        lineHeight = (scaledSp * lineHeightRatio).sp
    )
}

val CognivaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FrauncesFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.15).sp
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.1).sp
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.5.sp,
        lineHeight = 23.5.sp,
        letterSpacing = 0.05.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 23.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.85.sp
    )
)
