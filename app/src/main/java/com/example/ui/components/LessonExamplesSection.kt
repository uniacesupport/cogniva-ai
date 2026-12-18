package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ai.ExampleGenerationIntent
import com.example.domain.ai.LessonExample
import com.example.domain.ai.LessonExampleType
import com.example.domain.engine.LessonAdaptiveSupport
import com.example.domain.model.Discipline
import com.example.domain.tts.CognivaTtsManager
import com.example.domain.tts.TtsPlaybackState
import com.example.domain.tts.TtsTrackItem
import com.example.ui.theme.EditorialSpacing
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.cognivaColors
import com.example.ui.theme.scaledRelativeTo
import com.example.ui.theme.withEditorialLineHeight

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LessonExamplesBlock(
    skillId: String,
    skillName: String,
    discipline: Discipline,
    examples: List<LessonExample>,
    activeIntent: ExampleGenerationIntent?,
    suggestedIntent: ExampleGenerationIntent?,
    exampleError: String?,
    bodyMediumStyle: TextStyle,
    ttsManager: CognivaTtsManager?,
    ttsState: TtsPlaybackState,
    onGenerateExample: (ExampleGenerationIntent) -> Unit,
    onClearError: () -> Unit,
    onAskTutorAboutExample: (LessonExample) -> Unit,
    onPracticeSimilar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val exampleAccent = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val revealedMap = remember(skillId) { mutableStateMapOf<String, Boolean>() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        if (examples.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (examples.size == 1) "APPLIED LEARNING EXAMPLE" else "APPLIED LEARNING EXAMPLES (${examples.size})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = exampleAccent,
                    letterSpacing = EditorialSpacing.EyebrowTracking
                )
                Text(
                    text = if (examples.size == 1) {
                        "Work through this applied scenario before checking yourself."
                    } else {
                        "Progressive ${discipline.label.lowercase()} examples adapted to this topic."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            examples.forEachIndexed { idx, ex ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                }
                val isRevealed = revealedMap[ex.id] ?: false
                EditorialLessonExampleBlock(
                    skillId = skillId,
                    index = idx,
                    totalCount = examples.size,
                    example = ex,
                    accentColor = exampleAccent,
                    isWalkthroughRevealed = isRevealed,
                    onToggleReveal = { revealedMap[ex.id] = !isRevealed },
                    bodyMediumStyle = bodyMediumStyle,
                    ttsManager = ttsManager,
                    ttsState = ttsState,
                    onAskTutor = { onAskTutorAboutExample(ex) },
                    onPracticeSimilar = onPracticeSimilar
                )
            }
        }

        // Borderless adaptive example generator section (2x2 clean soft tiles)
        GenerateAnotherExampleSection(
            exampleCount = examples.size,
            maxExamples = LessonAdaptiveSupport.MAX_EXAMPLES_PER_SKILL,
            activeIntent = activeIntent,
            suggestedIntent = suggestedIntent,
            exampleError = exampleError,
            onGenerateExample = onGenerateExample,
            onClearError = onClearError
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorialLessonExampleBlock(
    skillId: String,
    index: Int,
    totalCount: Int,
    example: LessonExample,
    accentColor: Color,
    isWalkthroughRevealed: Boolean,
    onToggleReveal: () -> Unit,
    bodyMediumStyle: TextStyle,
    ttsManager: CognivaTtsManager?,
    ttsState: TtsPlaybackState,
    onAskTutor: () -> Unit,
    onPracticeSimilar: () -> Unit
) {
    val hasQuantSteps = example.exampleType == LessonExampleType.QUANTITATIVE_WALKTHROUGH ||
        example.exampleType == LessonExampleType.PROOF_DERIVATION ||
        example.steps.any { it.equationsLatex.isNotEmpty() } ||
        !example.finalAnswer.isNullOrBlank()
    val hasWalkthrough = example.steps.isNotEmpty() || example.solutionSummary.isNotBlank() || !example.takeaway.isNullOrBlank()
    val resolvedBadge = example.typeLabel.ifBlank { example.exampleType.defaultLabel }
    val resolvedTitle = example.title.ifBlank { if (totalCount > 1) "Example ${index + 1}" else resolvedBadge }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
            .testTag("lesson_example_card_$index"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (totalCount > 1) {
                    "EXAMPLE ${index + 1} · ${resolvedBadge.uppercase()}"
                } else {
                    resolvedBadge.uppercase()
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                ),
                color = accentColor,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            example.intentTag?.let { tag ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = tag.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        MathFormattedText(
            text = resolvedTitle,
            style = MaterialTheme.typography.titleLarge
                .scaledRelativeTo(bodyMediumStyle, lineHeightRatio = 1.35f)
                .copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )

        if (example.contextOrPrompt.isNotBlank()) {
            SmartMathContent(
                text = example.contextOrPrompt,
                style = bodyMediumStyle.withEditorialLineHeight(1.6f),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (example.observations.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                    .background(accentColor.copy(alpha = 0.06f))
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(accentColor.copy(alpha = 0.7f))
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "KEY OBSERVATIONS & CONTEXT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        letterSpacing = 0.8.sp
                    )
                    example.observations.forEach { obs ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                style = bodyMediumStyle.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            MathFormattedText(
                                text = obs,
                                style = bodyMediumStyle.withEditorialLineHeight(1.52f),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (hasWalkthrough) {
            FilledTonalButton(
                onClick = onToggleReveal,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag(if (index == 0) "toggle_worked_solution_button" else "toggle_worked_solution_button_$index")
            ) {
                Icon(
                    imageVector = if (isWalkthroughRevealed) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isWalkthroughRevealed) "Hide Walkthrough"
                    else "Try Yourself First · Reveal Walkthrough"
                )
            }

            AnimatedVisibility(
                visible = isWalkthroughRevealed,
                enter = fadeIn(tween(220)) + expandVertically(tween(260, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(180)) + shrinkVertically(tween(220, easing = FastOutSlowInEasing))
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    if (hasQuantSteps && (example.steps.isNotEmpty() || example.solutionSummary.isNotBlank())) {
                        val parsedSolution = remember(skillId, example.id) {
                            if (example.steps.isNotEmpty()) {
                                SolutionStepParser.fromStructured(
                                    steps = example.steps,
                                    finalAnswer = example.finalAnswer,
                                    conclusion = example.takeaway
                                )
                            } else {
                                SolutionStepParser.parseRaw(example.solutionSummary)
                            }
                        }
                        if (parsedSolution.isStructured) {
                            StructuredSolutionView(
                                solution = parsedSolution,
                                style = bodyMediumStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                enableProgressiveReveal = true,
                                resetKey = "${skillId}_${example.id}",
                                ttsActiveHighlightId = ttsState.activeHighlightId,
                                isPlayingAll = ttsState.isPlaying && ttsState.currentTrack?.id?.startsWith("sol_step_${example.id}_") == true,
                                onSpeakStep = if (ttsManager != null) {
                                    { solStep: ParsedSolutionStep ->
                                        val stepBody = (solStep.blocks.filterIsInstance<SolutionContentBlock.Equation>().joinToString("\n") { it.latex } + "\n" +
                                            solStep.blocks.filterIsInstance<SolutionContentBlock.Explanation>().joinToString("\n") { it.text }).trim()
                                        ttsManager.playSingle(
                                            TtsTrackItem(
                                                id = "sol_step_${example.id}_${solStep.stepNumber}",
                                                title = "Step ${solStep.stepNumber}: ${solStep.title.ifBlank { "Solution" }}",
                                                subtitle = resolvedTitle,
                                                rawContent = stepBody
                                            )
                                        )
                                    }
                                } else null,
                                onTogglePlayAll = if (ttsManager != null) {
                                    {
                                        if (ttsState.isPlaying && ttsState.currentTrack?.id?.startsWith("sol_step_${example.id}_") == true) {
                                            ttsManager.pause()
                                        } else {
                                            val tracks = parsedSolution.steps.map { s ->
                                                val body = (s.blocks.filterIsInstance<SolutionContentBlock.Equation>().joinToString("\n") { it.latex } + "\n" +
                                                    s.blocks.filterIsInstance<SolutionContentBlock.Explanation>().joinToString("\n") { it.text }).trim()
                                                TtsTrackItem(
                                                    id = "sol_step_${example.id}_${s.stepNumber}",
                                                    title = "Step ${s.stepNumber}: ${s.title.ifBlank { "Solution" }}",
                                                    subtitle = resolvedTitle,
                                                    rawContent = body
                                                )
                                            }
                                            ttsManager.playPlaylist(tracks)
                                        }
                                    }
                                } else null,
                                onPracticeExample = null
                            )
                        } else {
                            AcademicMarkdownMathText(
                                text = example.solutionSummary,
                                style = bodyMediumStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                accentColor = accentColor
                            )
                        }
                    } else {
                        // Open, borderless editorial step progression for Biology, Medicine, Law, CS, Humanities
                        example.steps.forEachIndexed { sIdx, step ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        color = accentColor.copy(alpha = 0.14f),
                                        shape = CircleShape,
                                        modifier = Modifier.size(EditorialSpacing.StepBadgeSize)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${sIdx + 1}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = accentColor
                                            )
                                        }
                                    }
                                    MathFormattedText(
                                        text = step.title,
                                        style = MaterialTheme.typography.titleSmall
                                            .scaledRelativeTo(bodyMediumStyle, lineHeightRatio = 1.42f)
                                            .copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (step.explanation.isNotBlank()) {
                                    SmartMathContent(
                                        text = step.explanation,
                                        style = bodyMediumStyle,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                                        modifier = Modifier.padding(start = EditorialSpacing.StepContentIndent)
                                    )
                                }
                            }
                            if (sIdx < example.steps.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f),
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                        if (example.steps.isEmpty() && example.solutionSummary.isNotBlank()) {
                            AcademicMarkdownMathText(
                                text = example.solutionSummary,
                                style = bodyMediumStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                accentColor = accentColor
                            )
                        }
                        example.takeaway?.takeIf { it.isNotBlank() }?.let { note ->
                            EditorialAccentCallout(
                                label = "KEY TAKEAWAY",
                                icon = Icons.Outlined.Biotech,
                                accentColor = accentColor,
                                containerColor = accentColor.copy(alpha = 0.08f)
                            ) {
                                SmartMathContent(
                                    text = note,
                                    style = bodyMediumStyle,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Per-example Socratic follow-up actions (clean inline borderless links)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            TextButton(
                onClick = onAskTutor,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("ask_tutor_about_example_$index")
            ) {
                Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Ask Tutor About This Example")
            }
            TextButton(
                onClick = onPracticeSimilar,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("solve_similar_example_$index")
            ) {
                Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Solve Similar")
            }
        }
    }
}

@Composable
private fun GenerateAnotherExampleSection(
    exampleCount: Int,
    maxExamples: Int,
    activeIntent: ExampleGenerationIntent?,
    suggestedIntent: ExampleGenerationIntent?,
    exampleError: String?,
    onGenerateExample: (ExampleGenerationIntent) -> Unit,
    onClearError: () -> Unit
) {
    val limitReached = exampleCount >= maxExamples
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cobaltAccent = if (isDark) Color(0xFF93C5FD) else ScholarCobalt

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("generate_another_example_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Generate another learning example",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (limitReached) {
                        "Reached the $maxExamples-example cap for this lesson. Try checkpoints or open the tutor."
                    } else {
                        "Choose what you need to understand better."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (exampleCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "$exampleCount / $maxExamples",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (exampleError != null) {
            EditorialAccentCallout(
                label = "COULDN'T GENERATE EXAMPLE",
                icon = Icons.Rounded.ErrorOutline,
                accentColor = MaterialTheme.cognivaColors.unavailable,
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f)
            ) {
                Text(
                    text = exampleError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = onClearError,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Dismiss")
                }
            }
        }

        val topRow = listOf(ExampleGenerationIntent.SIMPLER, ExampleGenerationIntent.DIFFERENT_VARIATION)
        val bottomRow = listOf(ExampleGenerationIntent.MORE_CHALLENGING, ExampleGenerationIntent.REAL_WORLD_APPLICATION)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(topRow, bottomRow).forEach { rowIntents ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowIntents.forEach { intent ->
                        val isGeneratingThis = activeIntent == intent
                        val isSuggested = suggestedIntent == intent && !limitReached
                        val enabled = activeIntent == null && !limitReached
                        IntentChoiceTile(
                            intent = intent,
                            isGeneratingThis = isGeneratingThis,
                            isSuggested = isSuggested,
                            enabled = enabled,
                            cobaltAccent = cobaltAccent,
                            onClick = { onGenerateExample(intent) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IntentChoiceTile(
    intent: ExampleGenerationIntent,
    isGeneratingThis: Boolean,
    isSuggested: Boolean,
    enabled: Boolean,
    cobaltAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon: ImageVector = when (intent) {
        ExampleGenerationIntent.SIMPLER -> Icons.AutoMirrored.Outlined.MenuBook
        ExampleGenerationIntent.DIFFERENT_VARIATION -> Icons.Outlined.Shuffle
        ExampleGenerationIntent.MORE_CHALLENGING -> Icons.AutoMirrored.Rounded.TrendingUp
        ExampleGenerationIntent.REAL_WORLD_APPLICATION -> Icons.Outlined.Science
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSuggested) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
        },
        modifier = modifier
            .defaultMinSize(minHeight = 96.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("generate_example_intent_${intent.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isGeneratingThis) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                        color = cobaltAccent
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSuggested) cobaltAccent else if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (isSuggested) {
                    Surface(
                        color = cobaltAccent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = cobaltAccent,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "Suggested",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = cobaltAccent
                            )
                        }
                    }
                }
            }
            Text(
                text = intent.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled || isGeneratingThis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = intent.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
        }
    }
}
