package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ai.LessonPracticeFormat
import com.example.domain.ai.LessonPracticeQuestion
import com.example.domain.engine.LessonAdaptiveSupport
import com.example.domain.engine.LessonCheckpointAttemptState
import com.example.domain.model.VerificationStatus
import com.example.ui.theme.EditorialSpacing
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.cognivaColors
import com.example.ui.theme.withEditorialLineHeight

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LessonPracticeCheckpointsBlock(
    courseId: String,
    skillId: String,
    isMastered: Boolean,
    questions: List<LessonPracticeQuestion>,
    checkpointStates: Map<String, LessonCheckpointAttemptState>,
    bodyMediumStyle: TextStyle,
    onSelectChoice: (questionId: String, choiceIndex: Int) -> Unit,
    onUpdateText: (questionId: String, text: String) -> Unit,
    onToggleHint: (questionId: String) -> Unit,
    onSubmitAnswer: (LessonPracticeQuestion) -> Unit,
    onResetAttempt: (questionId: String) -> Unit,
    onSetMastery: (courseId: String, skillId: String, isMastered: Boolean) -> Unit,
    onAskTutorAboutCheckpoint: (LessonPracticeQuestion) -> Unit,
    onOpenPracticeQuiz: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (questions.isEmpty()) return

    var activeIndex by remember(skillId, questions.size) { mutableIntStateOf(0) }
    val clampedIdx = activeIndex.coerceIn(0, questions.lastIndex)
    val activeQuestion = questions[clampedIdx]
    val activeState = checkpointStates[activeQuestion.id] ?: LessonCheckpointAttemptState()

    val passedCount = questions.count { q -> checkpointStates[q.id]?.evaluation?.isCorrect == true }
    val allPassedIndependently = LessonAdaptiveSupport.areAllCheckpointsPassedIndependently(
        questions = questions,
        statesByQuestionId = checkpointStates
    )
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentBlue = if (isDark) Color(0xFF93C5FD) else ScholarCobalt

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("lesson_practice_checkpoints_section")
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Quiz,
                    contentDescription = null,
                    tint = accentBlue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (questions.size == 1) "UNDERSTANDING CHECKPOINT" else "PROGRESSIVE CHECKPOINTS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentBlue,
                    letterSpacing = 0.9.sp
                )
            }
            if (questions.size > 1) {
                Surface(
                    color = if (passedCount == questions.size) {
                        MaterialTheme.cognivaColors.verified.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "$passedCount / ${questions.size} passed",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (passedCount == questions.size) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Progressive selector pills (borderless tonal pills) when there are multiple checkpoints
        if (questions.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                questions.forEachIndexed { idx, q ->
                    val st = checkpointStates[q.id]
                    val eval = st?.evaluation
                    val selected = idx == clampedIdx
                    val pillColor = when {
                        eval?.isCorrect == true -> MaterialTheme.cognivaColors.verified.copy(alpha = if (selected) 0.22f else 0.12f)
                        eval != null && !eval.isCorrect -> MaterialTheme.cognivaColors.unavailable.copy(alpha = if (selected) 0.2f else 0.11f)
                        selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                    }
                    val shortStage = q.difficultyLabel.ifBlank { q.format.label }
                    Surface(
                        color = pillColor,
                        shape = RoundedCornerShape(999.dp),
                        onClick = { activeIndex = idx },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("checkpoint_selector_pill_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (eval?.isCorrect == true) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.cognivaColors.verified,
                                    modifier = Modifier.size(14.dp)
                                )
                            } else if (eval != null && !eval.isCorrect) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.cognivaColors.partial,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = "${idx + 1}. $shortStage",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Clean borderless metadata caption row
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val stageMeta = listOfNotNull(
                activeQuestion.format.label.takeIf { it.isNotBlank() }?.uppercase(),
                activeQuestion.difficultyLabel.takeIf { it.isNotBlank() }?.uppercase()
            ).joinToString(" · ")
            if (stageMeta.isNotBlank()) {
                Text(
                    text = stageMeta,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Question Prompt
        MathFormattedText(
            text = activeQuestion.prompt,
            style = bodyMediumStyle.withEditorialLineHeight(1.6f).copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            elevateStructuralInlineMath = true
        )

        val evaluation = activeState.evaluation
        val isSubmitted = evaluation != null

        // Answer Input Area: Borderless tonal choices OR soft-filled borderless text field
        if (activeQuestion.choices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                activeQuestion.choices.forEachIndexed { idx, choice ->
                    val isSelected = activeState.selectedChoiceIndex == idx
                    val isCorrectChoice = idx == activeQuestion.correctChoiceIndex
                    val targetBgCol = when {
                        isSubmitted && isCorrectChoice -> if (isDark) MaterialTheme.cognivaColors.verified.copy(alpha = 0.18f) else MaterialTheme.cognivaColors.verifiedContainer.copy(alpha = 0.65f)
                        isSubmitted && isSelected && !isCorrectChoice -> if (isDark) MaterialTheme.cognivaColors.unavailable.copy(alpha = 0.2f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.46f else 0.6f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                    }
                    val bgCol by animateColorAsState(
                        targetValue = targetBgCol,
                        animationSpec = tween(durationMillis = AcademicMotion.FAST_DURATION_MS),
                        label = "cp_bg_${activeQuestion.id}_$idx"
                    )
                    Surface(
                        color = bgCol,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isSubmitted && !activeState.isEvaluating) {
                                onSelectChoice(activeQuestion.id, idx)
                            }
                            .testTag("checkpoint_choice_${clampedIdx}_$idx")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = when {
                                    isSubmitted && isCorrectChoice -> MaterialTheme.cognivaColors.verified
                                    isSubmitted && isSelected && !isCorrectChoice -> MaterialTheme.cognivaColors.unavailable
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = ('A' + idx).toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected || (isSubmitted && isCorrectChoice)) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            MathFormattedText(
                                text = choice,
                                style = bodyMediumStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        } else {
            val isNumeric = activeQuestion.format == LessonPracticeFormat.NUMERIC_INPUT
            val unitSuffix = activeQuestion.expectedUnit?.takeIf { it.isNotBlank() }
            var textFieldValue by remember(activeQuestion.id) {
                mutableStateOf(
                    TextFieldValue(
                        text = activeState.textAnswer,
                        selection = TextRange(activeState.textAnswer.length)
                    )
                )
            }
            LaunchedEffect(activeState.textAnswer) {
                if (textFieldValue.text != activeState.textAnswer) {
                    textFieldValue = TextFieldValue(
                        text = activeState.textAnswer,
                        selection = TextRange(activeState.textAnswer.length)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(
                    value = textFieldValue,
                    onValueChange = { updated ->
                        textFieldValue = updated
                        if (updated.text != activeState.textAnswer) {
                            onUpdateText(activeQuestion.id, updated.text)
                        }
                    },
                    enabled = !isSubmitted && !activeState.isEvaluating,
                    label = {
                        Text(
                            if (isNumeric) {
                                if (unitSuffix != null) "Enter value (include unit: $unitSuffix)" else "Enter numerical value"
                            } else {
                                "Write your answer & brief reasoning"
                            }
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    ),
                    singleLine = isNumeric,
                    minLines = if (isNumeric) 1 else 3,
                    maxLines = if (isNumeric) 1 else 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("checkpoint_text_input_$clampedIdx")
                )
                if (!isSubmitted && !activeState.isEvaluating) {
                    ContextualStemMathToolbar(
                        collapsible = true,
                        onInsertSymbol = { sym ->
                            val next = insertSymbolIntoFieldValue(textFieldValue, sym)
                            textFieldValue = next
                            onUpdateText(activeQuestion.id, next.text)
                        }
                    )
                }
            }
        }

        // Optional Socratic Hint Toggle
        if (activeQuestion.hint.isNotBlank()) {
            TextButton(
                onClick = { onToggleHint(activeQuestion.id) },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("checkpoint_hint_toggle_$clampedIdx")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lightbulb,
                    contentDescription = null,
                    tint = MaterialTheme.cognivaColors.partial,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (activeState.isHintVisible) {
                        "Hide Socratic hint"
                    } else if (activeState.usedHint) {
                        "Show hint again (assisted)"
                    } else {
                        "Need a hint? (marks checkpoint as assisted)"
                    },
                    color = MaterialTheme.cognivaColors.partial
                )
            }

            AnimatedVisibility(visible = activeState.isHintVisible) {
                EditorialAccentCallout(
                    label = "SOCRATIC HINT",
                    icon = Icons.Outlined.Lightbulb,
                    accentColor = MaterialTheme.cognivaColors.partial,
                    containerColor = MaterialTheme.cognivaColors.partialContainer.copy(alpha = 0.4f)
                ) {
                    SmartMathContent(
                        text = activeQuestion.hint,
                        style = MaterialTheme.typography.bodySmall.withEditorialLineHeight(1.55f, 12.5f),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Submit Button OR Graded Feedback Callout
        val canSubmit = if (activeQuestion.choices.isNotEmpty()) {
            activeState.selectedChoiceIndex != null
        } else {
            activeState.textAnswer.isNotBlank()
        }

        AnimatedContent(
            targetState = evaluation,
            transitionSpec = { AcademicMotion.choiceFeedbackTransform() },
            label = "checkpoint_feedback_${activeQuestion.id}"
        ) { eval ->
            if (eval == null) {
                Button(
                    onClick = { onSubmitAnswer(activeQuestion) },
                    enabled = canSubmit && !activeState.isEvaluating,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("submit_lesson_quick_check")
                ) {
                    if (activeState.isEvaluating) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Checking Reasoning…")
                    } else {
                        Text("Check Answer")
                    }
                }
            } else {
                val isUnavailable = eval.verificationStatus == VerificationStatus.FAILED ||
                    eval.verificationStatus == VerificationStatus.UNAVAILABLE
                val gotItRight = eval.isCorrect
                val accent = when {
                    isUnavailable -> MaterialTheme.cognivaColors.unavailable
                    gotItRight -> MaterialTheme.cognivaColors.verified
                    else -> MaterialTheme.cognivaColors.partial
                }
                val bg = when {
                    isUnavailable -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                    gotItRight -> MaterialTheme.cognivaColors.verifiedContainer.copy(alpha = if (isDark) 0.25f else 0.55f)
                    else -> MaterialTheme.cognivaColors.partialContainer.copy(alpha = if (isDark) 0.22f else 0.45f)
                }
                val label = when {
                    isUnavailable -> "GRADING UNAVAILABLE"
                    gotItRight && activeState.usedHint -> "CORRECT (WITH HINT)"
                    gotItRight -> "SPOT ON"
                    else -> "NOT QUITE — REVIEW"
                }
                val icon = when {
                    isUnavailable -> Icons.Rounded.ErrorOutline
                    gotItRight -> Icons.Default.CheckCircle
                    else -> Icons.Rounded.WarningAmber
                }

                EditorialAccentCallout(
                    label = label,
                    icon = icon,
                    accentColor = accent,
                    containerColor = bg
                ) {
                    SmartMathContent(
                        text = eval.feedbackText,
                        style = MaterialTheme.typography.bodySmall.withEditorialLineHeight(1.55f, 12.5f),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!gotItRight && activeQuestion.explanation.isNotBlank() && eval.feedbackText != activeQuestion.explanation && !isUnavailable) {
                        SmartMathContent(
                            text = activeQuestion.explanation,
                            style = MaterialTheme.typography.bodySmall.withEditorialLineHeight(1.55f, 12.5f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        if (isMastered || allPassedIndependently) {
                            Surface(
                                color = MaterialTheme.cognivaColors.verified.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.cognivaColors.verified,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (allPassedIndependently) {
                                            "Mastered · Independent Checkpoints Passed"
                                        } else {
                                            "Skill Mastered"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.cognivaColors.verified
                                    )
                                }
                            }
                        } else if (gotItRight && activeState.usedHint) {
                            Surface(
                                color = MaterialTheme.cognivaColors.partial.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Assisted · Complete all checkpoints hint-free or pass Practice Quiz to earn automatic mastery",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.cognivaColors.partial,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        } else if (gotItRight && questions.size > 1 && clampedIdx < questions.lastIndex) {
                            FilledTonalButton(
                                onClick = { activeIndex = clampedIdx + 1 },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("next_checkpoint_button")
                            ) {
                                Text("Next Checkpoint")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        } else if (gotItRight && !isMastered && !activeState.usedHint && questions.size == 1) {
                            FilledTonalButton(
                                onClick = { onSetMastery(courseId, skillId, true) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Mastered")
                            }
                        }

                        TextButton(
                            onClick = { onResetAttempt(activeQuestion.id) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("retry_lesson_quick_check")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Try Again")
                        }

                        if (!gotItRight) {
                            TextButton(
                                onClick = { onAskTutorAboutCheckpoint(activeQuestion) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("ask_tutor_checkpoint_button")
                            ) {
                                Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Guide Me (Socratic)")
                            }
                        }

                        FilledTonalButton(
                            onClick = onOpenPracticeQuiz,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("lesson_quick_check_adaptive_quiz_button")
                        ) {
                            Icon(Icons.Outlined.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Practice Quiz")
                        }
                    }
                }
            }
        }
    }
}
