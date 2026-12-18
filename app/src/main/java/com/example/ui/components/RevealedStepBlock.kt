package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.math.MathDelimiterSanitizer
import com.example.ui.theme.EditorialSpacing
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.cognivaColors
import com.example.ui.theme.withEditorialLineHeight

internal data class ParsedRevealedStep(
    val goal: String,
    val explanation: String,
    val whyValid: String,
    val equationsLatex: List<String>,
    val result: String
)

private val REVEALED_HEADER_REGEX = Regex("""^Step\s+\d+\s+Revealed\s*·[^\n]*\n?""")
private val REVEALED_DISPLAY_MATH_REGEX = Regex("""\$\$([\s\S]+?)\$\$|\\\[([\s\S]+?)\\\]""")
private val LABELED_SECTION_REGEX = Regex(
    """(?m)^\s*(?:\*\*)?(Goal|Why this is valid|Why it works|Result)\s*(?::\s*\*\*|\*\*:\s*|:\s*)""",
    RegexOption.IGNORE_CASE
)
private val CONVERSION_TRANSITION_REGEX = Regex(
    """(?<=[.!?])\s+(?=(?:Similarly|Likewise|Next|Now|Then|Therefore|Finally)\s*[,:]?)"""
)

/**
 * Parses a persisted or live revealed-step message into typed presentation slots without
 * fabricating content for optional sections that are blank.
 */
internal fun parseRevealedStepContent(
    rawContent: String,
    stepPrompt: String = ""
): ParsedRevealedStep {
    val withoutHeader = MathDelimiterSanitizer.normalizeDisplayMathDelimiters(
        rawContent.trim()
            .replace(REVEALED_HEADER_REGEX, "")
            .trim()
    )

    val equations = mutableListOf<String>()
    val withoutDisplayMath = REVEALED_DISPLAY_MATH_REGEX.replace(withoutHeader) { match ->
        val latex = MathDelimiterSanitizer.sanitizeDisplayLatex(
            match.groupValues[1].ifBlank { match.groupValues[2] }
        )
        if (latex.isNotEmpty() && equations.none { it == latex }) {
            equations.add(latex)
        }
        "\n\n"
    }

    var goal = ""
    var whyValid = ""
    var result = ""
    val explanationParts = mutableListOf<String>()

    val matches = LABELED_SECTION_REGEX.findAll(withoutDisplayMath).toList()
    if (matches.isEmpty()) {
        explanationParts.add(withoutDisplayMath.trim())
    } else {
        val leading = withoutDisplayMath.substring(0, matches.first().range.first).trim()
        if (leading.isNotEmpty()) {
            explanationParts.add(leading)
        }
        for (i in matches.indices) {
            val match = matches[i]
            val label = match.groupValues[1].trim().lowercase()
            val contentStart = match.range.last + 1
            val contentEnd = if (i + 1 < matches.size) matches[i + 1].range.first else withoutDisplayMath.length
            val value = withoutDisplayMath.substring(contentStart, contentEnd).trim()
            when (label) {
                "goal" -> if (goal.isBlank()) {
                    val splitParts = value.split(Regex("""\n\s*\n"""), limit = 2)
                    goal = splitParts[0].trim()
                    if (splitParts.size > 1 && splitParts[1].isNotBlank()) {
                        explanationParts.add(splitParts[1].trim())
                    }
                } else {
                    explanationParts.add(value)
                }
                "why this is valid", "why it works" -> {
                    if (whyValid.isBlank()) whyValid = value else explanationParts.add(value)
                }
                "result" -> if (result.isBlank()) result = value else explanationParts.add(value)
                else -> if (value.isNotEmpty()) explanationParts.add(value)
            }
        }
    }

    val normalizedPrompt = stepPrompt.trim().replace(Regex("""\s+"""), " ").lowercase()
    val normalizedGoal = goal.trim().replace(Regex("""\s+"""), " ").lowercase()
    if (normalizedGoal.isNotEmpty() && normalizedGoal == normalizedPrompt) {
        goal = ""
    }

    val rawExplanation = explanationParts
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()

    val formattedExplanation = rawExplanation
        .split(Regex("""\n{2,}"""))
        .flatMap { para ->
            val trimmed = para.trim()
            if (trimmed.contains("Similarly,") || trimmed.contains("Likewise,") || trimmed.contains("Therefore,")) {
                CONVERSION_TRANSITION_REGEX.split(trimmed).map { it.trim() }.filter { it.isNotEmpty() }
            } else {
                listOf(trimmed)
            }
        }
        .joinToString("\n\n")

    return ParsedRevealedStep(
        goal = goal,
        explanation = formattedExplanation,
        whyValid = whyValid,
        equationsLatex = equations,
        result = result
    )
}

@Composable
internal fun RevealedStepBlock(
    parsed: ParsedRevealedStep,
    modifier: Modifier = Modifier,
    headerLabel: String = "REVEALED STEP",
    onSpeakStep: (() -> Unit)? = null,
    isSpeaking: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = if (isDark) Color(0xFF93C5FD) else ScholarCobalt
    val resultAccent = if (isDark) Color(0xFF4ADE80) else MaterialTheme.cognivaColors.verified
    val containerBg = if (isDark) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f)
    }
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.4f else 0.55f)
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(containerBg)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accent.copy(alpha = 0.85f))
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    horizontal = EditorialSpacing.CalloutPaddingH,
                    vertical = EditorialSpacing.CalloutPaddingV
                ),
            verticalArrangement = Arrangement.spacedBy(EditorialSpacing.ProofInnerGap)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = EditorialSpacing.EyebrowTracking
                )
                if (onSpeakStep != null) {
                    StepSpeakerButton(
                        isPlayingThis = isSpeaking,
                        onSpeak = onSpeakStep,
                        contentDescription = "Read revealed step aloud"
                    )
                }
            }

            if (parsed.goal.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "GOAL",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = EditorialSpacing.SubtleEyebrowTracking
                    )
                    MathFormattedText(
                        text = parsed.goal,
                        style = MaterialTheme.typography.bodySmall.withEditorialLineHeight(1.52f, 12.5f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (parsed.explanation.isNotBlank()) {
                AcademicMarkdownMathText(
                    text = parsed.explanation,
                    style = MaterialTheme.typography.bodyMedium.withEditorialLineHeight(1.58f, 14.5f),
                    color = MaterialTheme.colorScheme.onSurface,
                    accentColor = accent
                )
            }

            if (parsed.equationsLatex.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(EditorialSpacing.DisplayMathVertical)
                ) {
                    parsed.equationsLatex.forEach { latex ->
                        EditorialDisplayMathBand(
                            latex = latex,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (parsed.whyValid.isNotBlank()) {
                HorizontalDivider(color = dividerColor)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "WHY IT WORKS",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = EditorialSpacing.SubtleEyebrowTracking
                    )
                    MathFormattedText(
                        text = parsed.whyValid,
                        style = MaterialTheme.typography.bodySmall.withEditorialLineHeight(1.52f, 12.5f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (parsed.result.isNotBlank()) {
                val resultBg = MaterialTheme.cognivaColors.verified.copy(alpha = if (isDark) 0.14f else 0.10f)
                Surface(
                    color = resultBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "RESULT",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = resultAccent,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = EditorialSpacing.SubtleEyebrowTracking
                        )
                        MathFormattedText(
                            text = parsed.result,
                            style = MaterialTheme.typography.bodyMedium
                                .withEditorialLineHeight(1.52f, 14.5f)
                                .copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            elevateStructuralInlineMath = true
                        )
                    }
                }
            }
        }
    }
}
