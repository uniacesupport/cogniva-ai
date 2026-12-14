package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.StatusVerifiedContainer
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.StixTwoMathFontFamily

/**
 * Universal smart renderer: renders multi-step mathematical/STEM solutions in an airy textbook layout
 * via [StructuredSolutionView], and falls back to [MathFormattedText] for prose and single equations.
 */
@Composable
fun SmartMathContent(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified
) {
    val parsed = remember(text) { SolutionStepParser.parseRaw(text) }
    if (parsed.isStructured) {
        StructuredSolutionView(
            solution = parsed,
            style = style,
            color = color,
            enableProgressiveReveal = false,
            modifier = modifier
        )
    } else if (hasMarkdownBlockSyntax(text)) {
        AcademicMarkdownMathText(
            text = text,
            modifier = modifier,
            style = style,
            color = color
        )
    } else {
        MathFormattedText(
            text = text,
            modifier = modifier,
            style = style,
            color = color
        )
    }
}

/**
 * Renders a step-by-step STEM solution with clean step headings, generous spacing,
 * centered display equations via offline KaTeX, a highlighted Final Result box,
 * optional progressive step-by-step self-test mode, and Socratic Tutor follow-up action.
 */
@Composable
fun StructuredSolutionView(
    solution: ParsedWorkedSolution,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface,
    enableProgressiveReveal: Boolean = false,
    resetKey: Any? = solution,
    ttsActiveHighlightId: String? = null,
    isPlayingAll: Boolean = false,
    onSpeakStep: ((ParsedSolutionStep) -> Unit)? = null,
    onTogglePlayAll: (() -> Unit)? = null,
    onPracticeExample: (() -> Unit)? = null
) {
    val resolvedColor = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val stepAccent = if (isDark) Color(0xFFA78BFA) else ScholarCobalt
    val totalSteps = solution.steps.size
    var stepByStepMode by remember(resetKey) { mutableStateOf(false) }
    var revealedStepCount by remember(resetKey) { mutableIntStateOf(1) }

    val visibleCount = if (enableProgressiveReveal && stepByStepMode) {
        revealedStepCount.coerceIn(1, totalSteps.coerceAtLeast(1))
    } else {
        totalSteps
    }
    val allStepsVisible = visibleCount >= totalSteps

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Optional intro (e.g., problem statement before Step 1 in Knowledge Base entries)
        solution.intro?.takeIf { it.isNotBlank() }?.let { introText ->
            MathFormattedText(
                text = introText,
                style = style.copy(fontWeight = FontWeight.Medium, lineHeight = 22.sp),
                color = resolvedColor
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }

        // Progressive Reveal & Audio Mode Switcher
        if ((enableProgressiveReveal && totalSteps > 1) || onTogglePlayAll != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (enableProgressiveReveal && totalSteps > 1) {
                    FilterChip(
                        selected = !stepByStepMode,
                        onClick = { stepByStepMode = false },
                        label = { Text("All Steps", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("solution_mode_all_chip")
                    )
                    FilterChip(
                        selected = stepByStepMode,
                        onClick = {
                            stepByStepMode = true
                            revealedStepCount = 1
                        },
                        label = { Text("Step-by-Step", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("solution_mode_progressive_chip")
                    )
                }
                if (onTogglePlayAll != null && totalSteps > 0) {
                    FilterChip(
                        selected = isPlayingAll,
                        onClick = onTogglePlayAll,
                        leadingIcon = {
                            Icon(
                                imageVector = if (isPlayingAll) Icons.Rounded.Pause else Icons.Outlined.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                if (isPlayingAll) "Pause Voice" else "Listen to All",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("solution_listen_all_chip")
                    )
                }
            }
        }

        // Steps
        solution.steps.take(visibleCount).forEachIndexed { idx, step ->
            StaggeredCardEntrance(index = if (stepByStepMode) 0 else idx) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val isThisStepSpeaking = ttsActiveHighlightId == "sol_step_${step.stepNumber}"
                val badgeBgColor by animateColorAsState(
                    targetValue = if (isThisStepSpeaking) stepAccent.copy(alpha = 0.28f) else stepAccent.copy(alpha = if (isDark) 0.18f else 0.12f),
                    animationSpec = tween(durationMillis = AcademicMotion.FAST_DURATION_MS),
                    label = "solution_step_badge_bg_${step.stepNumber}"
                )

                // Step Header Row with clean circular numbered badge and speaker
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = badgeBgColor,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, stepAccent.copy(alpha = if (isThisStepSpeaking) 0.85f else 0.4f)),
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${step.stepNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = stepAccent
                            )
                        }
                    }

                    MathFormattedText(
                        text = step.title.ifBlank { "Step ${step.stepNumber}" },
                        style = style.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 22.sp
                        ),
                        color = resolvedColor,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 2.dp)
                    )

                    if (onSpeakStep != null) {
                        StepSpeakerButton(
                            isPlayingThis = isThisStepSpeaking,
                            onSpeak = { onSpeakStep(step) },
                            contentDescription = "Read Step ${step.stepNumber} aloud"
                        )
                    }
                }

                // Step Body Blocks (Prose + Spacious Centered Display Equations)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 38.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    step.blocks.forEach { block ->
                        when (block) {
                            is SolutionContentBlock.Explanation -> {
                                MathFormattedText(
                                    text = block.text,
                                    style = style.copy(lineHeight = 23.sp),
                                    color = resolvedColor.copy(alpha = 0.92f)
                                )
                            }
                            is SolutionContentBlock.Equation -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    KatexEquationView(
                                        latex = block.latex,
                                        style = style.copy(fontFamily = StixTwoMathFontFamily),
                                        color = resolvedColor
                                    )
                                }
                            }
                        }
                    }
                }

                if (idx < visibleCount - 1) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
            }
            }
        }

        // Next Step Reveal Button when in progressive mode
        AnimatedVisibility(
            visible = enableProgressiveReveal && stepByStepMode && !allStepsVisible,
            enter = fadeIn(tween(180)) + expandVertically(tween(220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(180, easing = FastOutSlowInEasing))
        ) {
            FilledTonalButton(
                onClick = { revealedStepCount = (revealedStepCount + 1).coerceAtMost(totalSteps) },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("reveal_next_solution_step_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Reveal Step ${revealedStepCount + 1} of $totalSteps")
            }
        }

        // Boxed Final Result & Concluding Summary (only once all steps are visible)
        AnimatedVisibility(
            visible = allStepsVisible && (!solution.finalAnswerLatex.isNullOrBlank() || !solution.conclusion.isNullOrBlank()),
            enter = fadeIn(tween(220)) +
                expandVertically(tween(240, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 6 }
        ) {
            val resultBg = if (isDark) {
                StatusVerifiedGreen.copy(alpha = 0.14f)
            } else {
                StatusVerifiedContainer.copy(alpha = 0.45f)
            }
            val resultAccent = if (isDark) Color(0xFF4ADE80) else StatusVerifiedGreen
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                solution.finalAnswerLatex?.takeIf { it.isNotBlank() }?.let { finalLatex ->
                    Surface(
                        color = resultBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.25.dp, resultAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = resultAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "FINAL RESULT",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = resultAccent,
                                    letterSpacing = 1.0.sp
                                )
                            }
                            KatexEquationView(
                                latex = finalLatex,
                                style = style.copy(
                                    fontFamily = StixTwoMathFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = resolvedColor
                            )
                        }
                    }
                }

                solution.conclusion?.takeIf { it.isNotBlank() }?.let { conclusionText ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        Text(
                            text = "CONCLUSION",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = stepAccent,
                            letterSpacing = 1.0.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        MathFormattedText(
                            text = conclusionText,
                            style = style.copy(
                                fontWeight = FontWeight.Normal,
                                lineHeight = 23.sp
                            ),
                            color = resolvedColor
                        )
                    }
                }
            }
        }

        // Optional Practice-Like-This shortcut right under the completed Worked Example
        AnimatedVisibility(
            visible = allStepsVisible && onPracticeExample != null,
            enter = fadeIn(tween(220)) + expandVertically(tween(220, easing = FastOutSlowInEasing))
        ) {
            onPracticeExample?.let { practiceAction ->
                OutlinedButton(
                    onClick = practiceAction,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("worked_example_practice_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Practice a Problem Like This in Tutor")
                }
            }
        }
    }
}
