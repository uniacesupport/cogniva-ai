package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.ai.StepChoicesResult
import com.example.domain.model.DialogueMessageType
import com.example.domain.model.DialogueRole
import com.example.domain.model.VerificationStatus
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.ScholarCobaltDark
import com.example.ui.theme.StatusPartialAmber
import com.example.ui.theme.StatusPartialContainer
import com.example.ui.theme.StatusUnavailableCrimson
import com.example.ui.theme.StatusVerifiedContainer
import com.example.ui.theme.StatusVerifiedGreen

@Composable
fun RoadmapStepItem(
    step: ProblemStepEntity,
    isActive: Boolean,
    isCompleted: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    turnsForStep: List<DialogueTurnEntity>,
    stepChoices: StepChoicesResult?,
    isProcessing: Boolean,
    isGeneratingChoices: Boolean,
    onSelectChoice: (String) -> Unit,
    onDismissChoices: () -> Unit,
    onRetryAttempt: (String) -> Unit,
    onRetryPlan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accentBlue = if (MaterialTheme.colorScheme.background == com.example.ui.theme.NightScholarBg) {
        ScholarCobaltDark
    } else {
        ScholarCobalt
    }

    if (isCompleted && !isActive) {
        // Collapsible completed step row
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .testTag("completed_step_${step.stepIndex}")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Step ${step.stepIndex + 1} completed",
                            tint = StatusVerifiedGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Step ${step.stepIndex + 1}",
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusVerifiedGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StepModePill(
                            independent = step.completedIndependently,
                            creditedFromWork = turnsForStep.isEmpty() && step.completedIndependently
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse step" else "Expand step",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = isExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MathFormattedText(
                            text = step.promptQuestion,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StepDialogueList(
                            turns = turnsForStep,
                            isProcessing = isProcessing,
                            onRetryAttempt = onRetryAttempt
                        )
                    }
                }
            }
        }
        return
    }

    val contentAlpha = if (isActive) 1f else 0.44f
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isActive) "active_step_card" else "upcoming_step_${step.stepIndex}")
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .alpha(contentAlpha),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Step ${step.stepIndex + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        color = accentBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isActive && step.title.isNotBlank()) {
                        Text(
                            text = "· ${step.title}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isActive && isProcessing) {
                    PulsingDotsIndicator(tint = accentBlue)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = if (isActive) "Active step" else "Upcoming step",
                        tint = accentBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            val isPlanFailed = step.verificationStatus == VerificationStatus.FAILED.name
            val hasFailedTurn = turnsForStep.any { it.verificationStatus == VerificationStatus.FAILED.name }

            if (!(isPlanFailed && hasFailedTurn)) {
                MathFormattedText(
                    text = step.promptQuestion,
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (isActive && turnsForStep.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                StepDialogueList(
                    turns = turnsForStep,
                    isProcessing = isProcessing,
                    isPlanFailed = isPlanFailed,
                    onRetryAttempt = onRetryAttempt,
                    onRetryPlan = onRetryPlan
                )
            } else if (isActive && isPlanFailed) {
                OutlinedButton(
                    onClick = onRetryPlan,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("retry_plan_button"),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry Step Planning")
                }
            }

            if (isActive && isProcessing && !isGeneratingChoices) {
                ThinkingStatusRow(
                    label = if (isPlanFailed) "Retrying step planning…" else "Evaluating your reasoning…",
                    tint = accentBlue
                )
            }

            if (isActive && stepChoices != null && stepChoices.stepIndex == step.stepIndex) {
                StepChoicesSelector(
                    choices = stepChoices,
                    enabled = !isProcessing,
                    onSelect = onSelectChoice,
                    onDismiss = onDismissChoices
                )
            }
        }
    }
}

@Composable
fun Stage6VerificationCard(
    turns: List<DialogueTurnEntity>,
    isCompleted: Boolean,
    isProcessing: Boolean,
    onRetryAttempt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = if (isCompleted) StatusVerifiedGreen else ScholarCobalt
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxWidth()
            .testTag("stage_6_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isCompleted) "Final Verification · Mastered" else "Final Verification",
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold
                )
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Session mastered",
                        tint = StatusVerifiedGreen,
                        modifier = Modifier.size(20.dp)
                    )
                } else if (isProcessing) {
                    PulsingDotsIndicator(tint = accentColor)
                }
            }

            StepDialogueList(
                turns = turns,
                isProcessing = isProcessing,
                onRetryAttempt = onRetryAttempt
            )

            if (isProcessing) {
                ThinkingStatusRow(label = "Reviewing your explanation…", tint = accentColor)
            }
        }
    }
}

@Composable
fun StepDialogueList(
    turns: List<DialogueTurnEntity>,
    isProcessing: Boolean = false,
    isPlanFailed: Boolean = false,
    onRetryAttempt: (String) -> Unit,
    onRetryPlan: () -> Unit = {}
) {
    val lastStudentContent = turns.lastOrNull {
        it.role == DialogueRole.STUDENT.name
    }?.content

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        turns.forEachIndexed { index, turn ->
            val role = DialogueRole.entries.firstOrNull { it.name == turn.role } ?: DialogueRole.TUTOR
            val msgType = DialogueMessageType.entries.firstOrNull { it.name == turn.messageType }
                ?: DialogueMessageType.EVALUATION_FEEDBACK
            val status = VerificationStatus.entries.firstOrNull { it.name == turn.verificationStatus }
                ?: VerificationStatus.UNAVAILABLE

            if (role == DialogueRole.STUDENT) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        MathFormattedText(
                            text = turn.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            } else {
                val borderColor = when {
                    status == VerificationStatus.FAILED -> StatusUnavailableCrimson.copy(alpha = 0.45f)
                    msgType == DialogueMessageType.CLARIFICATION_EXPLANATION -> StatusVerifiedGreen.copy(alpha = 0.40f)
                    msgType == DialogueMessageType.HINT -> StatusPartialAmber.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                val bgColor = when {
                    status == VerificationStatus.FAILED -> com.example.ui.theme.StatusUnavailableContainer.copy(alpha = 0.55f)
                    msgType == DialogueMessageType.CLARIFICATION_EXPLANATION -> StatusVerifiedContainer.copy(alpha = 0.48f)
                    msgType == DialogueMessageType.HINT -> StatusPartialContainer.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                }

                Surface(
                    color = bgColor,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val isRevealedTurn = msgType == DialogueMessageType.HINT &&
                                turn.content.contains("Revealed ·")
                            val label = when {
                                status == VerificationStatus.FAILED -> "AI Connection Notice"
                                msgType == DialogueMessageType.CLARIFICATION_EXPLANATION -> "Why Did We Do That?"
                                isRevealedTurn -> "Revealed Explanation"
                                msgType == DialogueMessageType.HINT -> "Guided Hint"
                                msgType == DialogueMessageType.INDEPENDENT_VERIFICATION -> "Independent Check"
                                else -> "Cogniva Tutor"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (status == VerificationStatus.FAILED) StatusUnavailableCrimson else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (status == VerificationStatus.FAILED || status == VerificationStatus.UNAVAILABLE) {
                                VerificationBadge(status = status)
                            }
                        }

                        val displayContent = if (msgType == DialogueMessageType.HINT &&
                            turn.content.contains("Revealed ·") &&
                            turn.content.contains("\n")
                        ) {
                            turn.content.substringAfter("\n")
                        } else {
                            turn.content
                        }
                        MathFormattedText(
                            text = displayContent,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (status == VerificationStatus.FAILED && index == turns.lastIndex) {
                            if (!lastStudentContent.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = { onRetryAttempt(lastStudentContent) },
                                    enabled = !isProcessing,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("retry_turn_button"),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            } else if (isPlanFailed) {
                                OutlinedButton(
                                    onClick = onRetryPlan,
                                    enabled = !isProcessing,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("retry_plan_button"),
                                    contentPadding = PaddingValues(horizontal = 14.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry Step Planning")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepChoicesSelector(
    choices: StepChoicesResult,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("step_choices_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = choices.promptCaption,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Hide choices",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            choices.options.forEach { option ->
                Surface(
                    onClick = { if (enabled) onSelect(option.label) },
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("step_choice_${option.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MathFormattedText(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepModePill(independent: Boolean, creditedFromWork: Boolean = false) {
    Surface(
        color = if (independent) StatusVerifiedContainer else StatusPartialContainer,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = when {
                creditedFromWork -> "Validated"
                independent -> "Independent"
                else -> "Assisted"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (independent) StatusVerifiedGreen else StatusPartialAmber,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun PulsingDotsIndicator(tint: androidx.compose.ui.graphics.Color) {
    val transition = rememberInfiniteTransition(label = "dots_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dots_alpha"
    )
    Icon(
        imageVector = Icons.Rounded.MoreHoriz,
        contentDescription = "Thinking",
        tint = tint.copy(alpha = alpha),
        modifier = Modifier.size(22.dp)
    )
}

@Composable
private fun ThinkingStatusRow(label: String, tint: androidx.compose.ui.graphics.Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = tint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = tint
        )
    }
}
