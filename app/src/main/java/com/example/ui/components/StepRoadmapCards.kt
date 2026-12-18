package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.ai.StepChoicesResult
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.DialogueMessageType
import com.example.domain.model.DialogueRole
import com.example.domain.model.StepInstructionalRole
import com.example.domain.model.TutoringMode
import com.example.domain.model.VerificationStatus
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.ScholarCobaltDark
import com.example.ui.theme.cognivaColors

private enum class StepCardPhase {
    UPCOMING,
    ACTIVE,
    COMPLETED
}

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
    tutoringMode: TutoringMode = TutoringMode.GUIDED_SOCRATIC,
    isReadOnly: Boolean = false,
    isRegenerating: Boolean = false,
    isSpeaking: Boolean = false,
    onSpeakStep: (() -> Unit)? = null,
    onSpeakRevealedTurn: ((turnId: Long, content: String) -> Unit)? = null,
    speakingTurnId: Long? = null,
    onClarifyStep: (() -> Unit)? = null,
    onDisputeStep: (() -> Unit)? = null,
    onRegenerateStep: (() -> Unit)? = null,
    dependencyBadge: String? = null,
    modifier: Modifier = Modifier
) {
    val roleLabel = StepInstructionalRole.fromStored(step.stepRole)?.label
    val accentBlue = if (MaterialTheme.colorScheme.background == com.example.ui.theme.NightScholarBg) {
        ScholarCobaltDark
    } else {
        ScholarCobalt
    }

    val targetPhase = when {
        isCompleted && !isActive -> StepCardPhase.COMPLETED
        isActive -> StepCardPhase.ACTIVE
        else -> StepCardPhase.UPCOMING
    }

    val cardBgColor by animateColorAsState(
        targetValue = when (targetPhase) {
            StepCardPhase.ACTIVE -> accentBlue.copy(alpha = 0.045f)
            StepCardPhase.COMPLETED -> MaterialTheme.colorScheme.surface
            StepCardPhase.UPCOMING -> MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "step_card_bg"
    )

    val railWidth by animateDpAsState(
        targetValue = if (targetPhase == StepCardPhase.ACTIVE) 3.5.dp else 0.dp,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "step_active_rail_width"
    )

    val railAlpha by animateFloatAsState(
        targetValue = if (targetPhase == StepCardPhase.ACTIVE) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "step_active_rail_alpha"
    )

    Surface(
        color = cardBgColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag(
                when (targetPhase) {
                    StepCardPhase.COMPLETED -> "completed_step_${step.stepIndex}"
                    StepCardPhase.ACTIVE -> "active_step_card"
                    StepCardPhase.UPCOMING -> "upcoming_step_${step.stepIndex}"
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Subtle vertical focus indicator gliding onto the active step
            Box(
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .padding(vertical = 10.dp)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .graphicsLayer { alpha = railAlpha }
                    .background(accentBlue)
            )

            AnimatedContent(
                targetState = targetPhase,
                transitionSpec = {
                    AcademicMotion.stepPhaseContentTransform() using
                        SizeTransform(
                            clip = false,
                            sizeAnimationSpec = { _, _ ->
                                tween(durationMillis = 280, easing = FastOutSlowInEasing)
                            }
                        )
                },
                label = "step_phase_transition",
                modifier = Modifier.weight(1f)
            ) { phase ->
                if (phase == StepCardPhase.COMPLETED) {
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (isExpanded) 180f else 0f,
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        label = "step_chevron_rotation"
                    )
                    val checkScale = remember(step.id) { Animatable(0.65f) }
                    LaunchedEffect(step.id) {
                        checkScale.animateTo(
                            targetValue = 1f,
                            animationSpec = AcademicMotion.CompletionPopSpring
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleExpand)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)),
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
                                    tint = MaterialTheme.cognivaColors.verified,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer {
                                            scaleX = checkScale.value
                                            scaleY = checkScale.value
                                        }
                                )
                                Text(
                                    text = "Step ${step.stepIndex + 1}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.cognivaColors.verified,
                                    fontWeight = FontWeight.SemiBold
                                )
                                MathFormattedText(
                                    text = step.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (onSpeakStep != null) {
                                    StepSpeakerButton(
                                        isPlayingThis = isSpeaking,
                                        onSpeak = onSpeakStep,
                                        contentDescription = "Read Step ${step.stepIndex + 1} aloud"
                                    )
                                }
                                StepOverflowMenuButton(
                                    stepIndex = step.stepIndex,
                                    isReadOnly = isReadOnly,
                                    enabled = !isProcessing && !isRegenerating,
                                    onClarify = onClarifyStep,
                                    onDispute = onDisputeStep,
                                    onRegenerate = onRegenerateStep,
                                    onSpeak = onSpeakStep
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ExpandMore,
                                    contentDescription = if (isExpanded) "Collapse step" else "Expand step",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .rotate(chevronRotation)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = isRegenerating,
                            enter = fadeIn(tween(durationMillis = 180)) +
                                expandVertically(expandFrom = Alignment.Top),
                            exit = fadeOut(tween(durationMillis = 140)) +
                                shrinkVertically(shrinkTowards = Alignment.Top)
                        ) {
                            ThinkingStatusRow(
                                label = "Regenerating Step ${step.stepIndex + 1}…",
                                tint = accentBlue
                            )
                        }

                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = fadeIn(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)) +
                                expandVertically(
                                    expandFrom = Alignment.Top,
                                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                                ),
                            exit = fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)) +
                                shrinkVertically(
                                    shrinkTowards = Alignment.Top,
                                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                                )
                        ) {
                            val hasRevealedTurn = turnsForStep.any {
                                it.messageType == DialogueMessageType.HINT.name &&
                                    it.content.contains("Revealed ·")
                            }
                            val isWorkedMode = tutoringMode == TutoringMode.WORKED_SOLUTION
                            val cleanFormula = step.keyFormulaLatex.trim()
                                .removePrefix("$$").removeSuffix("$$")
                                .removePrefix("$").removeSuffix("$")
                                .trim()
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!roleLabel.isNullOrBlank() || !dependencyBadge.isNullOrBlank()) {
                                    StepMetaPillsRow(
                                        roleLabel = roleLabel,
                                        dependencyBadge = dependencyBadge,
                                        accentColor = MaterialTheme.cognivaColors.verified
                                    )
                                }
                                if (isWorkedMode) {
                                    val workedGoal = TutoringFlowSupport.resolveWorkedStepPreview(step)
                                    if (workedGoal.isNotBlank() && !workedGoal.equals(step.title.trim(), ignoreCase = true)) {
                                        MathFormattedText(
                                            text = workedGoal,
                                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!hasRevealedTurn && TutoringFlowSupport.hasWorkedStepContent(step)) {
                                        val parsedWorked = remember(
                                            step.id,
                                            step.fullExplanation,
                                            step.validityRationale,
                                            step.keyFormulaLatex,
                                            step.requiredOutputSummary
                                        ) {
                                            parseRevealedStepContent(
                                                TutoringFlowSupport.formatRevealedStepContent(step),
                                                step.promptQuestion
                                            )
                                        }
                                        RevealedStepBlock(
                                            parsed = parsedWorked,
                                            headerLabel = "WORKED STEP ${step.stepIndex + 1}",
                                            onSpeakStep = onSpeakStep,
                                            isSpeaking = isSpeaking
                                        )
                                    }
                                } else {
                                    MathFormattedText(
                                        text = step.promptQuestion,
                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        elevateStructuralInlineMath = true
                                    )
                                }
                                StepDialogueList(
                                    turns = turnsForStep,
                                    isProcessing = isProcessing,
                                    onRetryAttempt = onRetryAttempt,
                                    isReadOnly = isReadOnly || isCompleted,
                                    stepPrompt = step.promptQuestion,
                                    onSpeakRevealedTurn = onSpeakRevealedTurn,
                                    speakingTurnId = speakingTurnId
                                )
                                if (!isWorkedMode && !hasRevealedTurn && cleanFormula.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        MathFormattedText(
                                            text = "$$$cleanFormula$$",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                                if (!isWorkedMode && !hasRevealedTurn && step.requiredOutputSummary.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Result:",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.cognivaColors.verified,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        MathFormattedText(
                                            text = step.requiredOutputSummary.trim(),
                                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val isPhaseActive = phase == StepCardPhase.ACTIVE
                    val contentAlpha by animateFloatAsState(
                        targetValue = if (isPhaseActive) 1f else 0.46f,
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        label = "step_content_alpha"
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                            .graphicsLayer { alpha = contentAlpha }
                            .animateContentSize(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isWorkedMode = tutoringMode == TutoringMode.WORKED_SOLUTION
                        val isPlanFailed = step.verificationStatus == VerificationStatus.FAILED.name
                        val hasActiveRevealedTurn = isPhaseActive && turnsForStep.any {
                            it.messageType == DialogueMessageType.HINT.name &&
                                it.content.contains("Revealed ·") &&
                                it.verificationStatus != VerificationStatus.FAILED.name
                        }
                        val hasWorkedPreview = isPhaseActive &&
                            isWorkedMode &&
                            !isPlanFailed &&
                            TutoringFlowSupport.hasWorkedStepContent(step)
                        val showActiveOverflowMenu = (hasActiveRevealedTurn || hasWorkedPreview) &&
                            (onClarifyStep != null || onSpeakStep != null || (!isReadOnly && (onDisputeStep != null || onRegenerateStep != null)))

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
                                AnimatedVisibility(
                                    visible = isPhaseActive && step.title.isNotBlank(),
                                    enter = fadeIn(tween(durationMillis = 220)),
                                    exit = fadeOut(tween(durationMillis = 140))
                                ) {
                                    MathFormattedText(
                                        text = "· ${step.title}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            AnimatedContent(
                                targetState = Triple(isPhaseActive && (isProcessing || isRegenerating), showActiveOverflowMenu, step.stepIndex),
                                transitionSpec = {
                                    AcademicMotion.stepStatusContentTransform()
                                },
                                label = "step_status_icon"
                            ) { (showPulse, showMenu, _) ->
                                if (showPulse) {
                                    PulsingDotsIndicator(tint = accentBlue)
                                } else if (showMenu) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        if (onSpeakStep != null) {
                                            StepSpeakerButton(
                                                isPlayingThis = isSpeaking,
                                                onSpeak = onSpeakStep,
                                                contentDescription = "Read Step ${step.stepIndex + 1} aloud"
                                            )
                                        }
                                        StepOverflowMenuButton(
                                            stepIndex = step.stepIndex,
                                            isReadOnly = isReadOnly,
                                            enabled = !isProcessing && !isRegenerating,
                                            onClarify = onClarifyStep,
                                            onDispute = onDisputeStep,
                                            onRegenerate = onRegenerateStep,
                                            onSpeak = onSpeakStep
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreHoriz,
                                        contentDescription = if (isPhaseActive) "Active step" else "Upcoming step",
                                        tint = accentBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = isPhaseActive && isRegenerating,
                            enter = fadeIn(tween(durationMillis = 180)) +
                                expandVertically(expandFrom = Alignment.Top),
                            exit = fadeOut(tween(durationMillis = 140)) +
                                shrinkVertically(shrinkTowards = Alignment.Top)
                        ) {
                            ThinkingStatusRow(
                                label = "Regenerating Step ${step.stepIndex + 1}…",
                                tint = accentBlue
                            )
                        }

                        if (!roleLabel.isNullOrBlank() || !dependencyBadge.isNullOrBlank()) {
                            StepMetaPillsRow(
                                roleLabel = roleLabel,
                                dependencyBadge = dependencyBadge,
                                accentColor = accentBlue
                            )
                        }

                        val hasFailedTurn = turnsForStep.any { it.verificationStatus == VerificationStatus.FAILED.name }

                        if (isWorkedMode) {
                            val stepSummary = TutoringFlowSupport.resolveWorkedStepPreview(step)
                            if (stepSummary.isNotBlank() &&
                                (!stepSummary.equals(step.title.trim(), ignoreCase = true) || !isPhaseActive)
                            ) {
                                MathFormattedText(
                                    text = stepSummary,
                                    style = if (isPhaseActive) {
                                        MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp)
                                    } else {
                                        MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp)
                                    },
                                    color = if (isPhaseActive) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            if (isPhaseActive && !isPlanFailed && !hasActiveRevealedTurn) {
                                if (TutoringFlowSupport.hasWorkedStepContent(step)) {
                                    val parsedWorked = remember(
                                        step.id,
                                        step.fullExplanation,
                                        step.validityRationale,
                                        step.keyFormulaLatex,
                                        step.requiredOutputSummary
                                    ) {
                                        parseRevealedStepContent(
                                            TutoringFlowSupport.formatRevealedStepContent(step),
                                            step.promptQuestion
                                        )
                                    }
                                    RevealedStepBlock(
                                        parsed = parsedWorked,
                                        headerLabel = "WORKED STEP ${step.stepIndex + 1}",
                                        onSpeakStep = onSpeakStep,
                                        isSpeaking = isSpeaking,
                                        modifier = Modifier.testTag("active_worked_step_block_${step.stepIndex}")
                                    )
                                } else {
                                    MathFormattedText(
                                        text = step.promptQuestion,
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        elevateStructuralInlineMath = true
                                    )
                                }
                            }
                        } else {
                            if (isPhaseActive &&
                                !isPlanFailed &&
                                step.objective.isNotBlank() &&
                                !step.objective.trim().equals(step.promptQuestion.trim(), ignoreCase = true)
                            ) {
                                MathFormattedText(
                                    text = step.objective.trim(),
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (!(isPlanFailed && hasFailedTurn)) {
                                MathFormattedText(
                                    text = step.promptQuestion,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    elevateStructuralInlineMath = true
                                )
                            }
                        }

                        if (isPhaseActive && turnsForStep.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            StepDialogueList(
                                turns = turnsForStep,
                                isProcessing = isProcessing,
                                isPlanFailed = isPlanFailed,
                                onRetryAttempt = onRetryAttempt,
                                onRetryPlan = onRetryPlan,
                                isReadOnly = isReadOnly,
                                stepPrompt = step.promptQuestion,
                                onSpeakRevealedTurn = onSpeakRevealedTurn,
                                speakingTurnId = speakingTurnId
                            )
                        } else if (!isReadOnly && isPhaseActive && isPlanFailed) {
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

                        AnimatedVisibility(
                            visible = isPhaseActive && isProcessing && !isGeneratingChoices,
                            enter = fadeIn(tween(durationMillis = 180)) +
                                expandVertically(
                                    expandFrom = Alignment.Top,
                                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                                ),
                            exit = fadeOut(tween(durationMillis = 140)) +
                                shrinkVertically(
                                    shrinkTowards = Alignment.Top,
                                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                                )
                        ) {
                            ThinkingStatusRow(
                                label = if (isPlanFailed) "Retrying step planning…" else "Evaluating your reasoning…",
                                tint = accentBlue
                            )
                        }

                        val choicesVisible = isPhaseActive && stepChoices != null && stepChoices.stepIndex == step.stepIndex
                        var cachedChoices by remember(step.stepIndex) { mutableStateOf<StepChoicesResult?>(null) }
                        if (choicesVisible && stepChoices != null) {
                            cachedChoices = stepChoices
                        }
                        AnimatedVisibility(
                            visible = choicesVisible,
                            enter = fadeIn(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
                                expandVertically(
                                    expandFrom = Alignment.Top,
                                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                                ),
                            exit = fadeOut(animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)) +
                                shrinkVertically(
                                    shrinkTowards = Alignment.Top,
                                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                                )
                        ) {
                            cachedChoices?.let { choices ->
                                StepChoicesSelector(
                                    choices = choices,
                                    enabled = !isProcessing,
                                    onSelect = onSelectChoice,
                                    onDismiss = onDismissChoices
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepMetaPillsRow(
    roleLabel: String?,
    dependencyBadge: String?,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!roleLabel.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accentColor.copy(alpha = 0.12f)
            ) {
                Text(
                    text = roleLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        if (!dependencyBadge.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ) {
                Text(
                    text = dependencyBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
    isReadOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accentColor by animateColorAsState(
        targetValue = if (isCompleted) MaterialTheme.cognivaColors.verified else ScholarCobalt,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "stage6_accent"
    )
    val bgTint by animateColorAsState(
        targetValue = if (isCompleted) {
            MaterialTheme.cognivaColors.verified.copy(alpha = 0.05f)
        } else {
            ScholarCobalt.copy(alpha = 0.035f)
        },
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "stage6_bg"
    )
    val entranceState = remember {
        MutableTransitionState(false).apply { targetState = true }
    }

    AnimatedVisibility(
        visibleState = entranceState,
        enter = fadeIn(tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
            slideInVertically(
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                initialOffsetY = { 28 }
            ) +
            expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
    ) {
        Surface(
            color = bgTint,
            modifier = modifier
                .fillMaxWidth()
                .testTag("stage_6_card")
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .animateContentSize(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AnimatedContent(
                        targetState = isCompleted,
                        transitionSpec = { AcademicMotion.stepStatusContentTransform() },
                        label = "stage6_title"
                    ) { mastered ->
                        Text(
                            text = if (mastered) "Final Verification · Mastered" else "Final Verification",
                            style = MaterialTheme.typography.titleMedium,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (isCompleted) {
                        val badgeScale = remember { Animatable(0.65f) }
                        LaunchedEffect(Unit) {
                            badgeScale.animateTo(1f, AcademicMotion.CompletionPopSpring)
                        }
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Session mastered",
                            tint = MaterialTheme.cognivaColors.verified,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = badgeScale.value
                                    scaleY = badgeScale.value
                                }
                        )
                    } else if (isProcessing) {
                        PulsingDotsIndicator(tint = accentColor)
                    }
                }

                StepDialogueList(
                    turns = turns,
                    isProcessing = isProcessing,
                    onRetryAttempt = onRetryAttempt,
                    isReadOnly = isReadOnly || isCompleted
                )

                AnimatedVisibility(
                    visible = isProcessing,
                    enter = fadeIn(tween(durationMillis = 180)) + expandVertically(expandFrom = Alignment.Top),
                    exit = fadeOut(tween(durationMillis = 140)) + shrinkVertically(shrinkTowards = Alignment.Top)
                ) {
                    ThinkingStatusRow(label = "Reviewing your explanation…", tint = accentColor)
                }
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
    onRetryPlan: () -> Unit = {},
    isReadOnly: Boolean = false,
    stepPrompt: String = "",
    onSpeakRevealedTurn: ((turnId: Long, content: String) -> Unit)? = null,
    speakingTurnId: Long? = null
) {
    val lastStudentContent = turns.lastOrNull {
        it.role == DialogueRole.STUDENT.name
    }?.content

    var knownTurnIds by remember { mutableStateOf(turns.map { it.id }.toSet()) }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
    ) {
        turns.forEachIndexed { index, turn ->
            key(turn.id) {
                val isNewlyAdded = remember(turn.id) { turn.id !in knownTurnIds }
                val cardVisibility = remember(turn.id) {
                    MutableTransitionState(!isNewlyAdded).apply {
                        targetState = true
                    }
                }
                LaunchedEffect(turn.id) {
                    if (turn.id !in knownTurnIds) {
                        knownTurnIds = knownTurnIds + turn.id
                    }
                }

                AnimatedVisibility(
                    visibleState = cardVisibility,
                    enter = fadeIn(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                            initialOffsetY = { 18 }
                        ) +
                        expandVertically(
                            expandFrom = Alignment.Top,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                        )
                ) {
                    val role = DialogueRole.entries.firstOrNull { it.name == turn.role } ?: DialogueRole.TUTOR
                    val msgType = DialogueMessageType.entries.firstOrNull { it.name == turn.messageType }
                        ?: DialogueMessageType.EVALUATION_FEEDBACK
                    val status = VerificationStatus.entries.firstOrNull { it.name == turn.verificationStatus }
                        ?: VerificationStatus.UNAVAILABLE

                    if (role == DialogueRole.STUDENT) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 48.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .widthIn(max = 460.dp)
                                    .animateContentSize(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))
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
                        val isRevealedTurn = msgType == DialogueMessageType.HINT &&
                            turn.content.contains("Revealed ·") &&
                            status != VerificationStatus.FAILED
                        if (isRevealedTurn) {
                            val parsedRevealed = remember(turn.content, stepPrompt) {
                                parseRevealedStepContent(turn.content, stepPrompt)
                            }
                            RevealedStepBlock(
                                parsed = parsedRevealed,
                                modifier = Modifier.animateContentSize(
                                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                                ),
                                onSpeakStep = if (onSpeakRevealedTurn != null) {
                                    { onSpeakRevealedTurn(turn.id, turn.content) }
                                } else null,
                                isSpeaking = speakingTurnId == turn.id
                            )
                        } else {
                            val bgColor = when {
                                status == VerificationStatus.FAILED ->
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                msgType == DialogueMessageType.HINT ->
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.36f)
                                msgType == DialogueMessageType.CLARIFICATION_EXPLANATION ->
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
                                else ->
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                            }
                            val labelColor = when {
                                status == VerificationStatus.FAILED -> MaterialTheme.colorScheme.error
                                msgType == DialogueMessageType.HINT ||
                                    msgType == DialogueMessageType.CLARIFICATION_EXPLANATION ->
                                    MaterialTheme.colorScheme.secondary
                                else -> MaterialTheme.colorScheme.primary
                            }

                            Surface(
                                color = bgColor,
                                shape = RoundedCornerShape(14.dp),
                                border = if (status == VerificationStatus.FAILED) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.42f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        val label = when {
                                            status == VerificationStatus.FAILED -> "AI Connection Notice"
                                            msgType == DialogueMessageType.CLARIFICATION_EXPLANATION -> "Why Did We Do That?"
                                            msgType == DialogueMessageType.HINT -> "Guided Hint"
                                            msgType == DialogueMessageType.INDEPENDENT_VERIFICATION -> "Independent Check"
                                            else -> "Cogniva Tutor"
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = labelColor,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (status == VerificationStatus.FAILED || status == VerificationStatus.UNAVAILABLE) {
                                            VerificationBadge(status = status)
                                        }
                                    }

                                    val displayContent = when (msgType) {
                                        DialogueMessageType.INDEPENDENT_VERIFICATION ->
                                            turn.content
                                                .replace("Stage 6 · Independent Verification:\n", "")
                                                .replace("Stage 6 · Independent Verification:", "")
                                                .trim()
                                        else -> turn.content
                                    }
                                    SmartMathContent(
                                        text = displayContent,
                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                if (!isReadOnly && status == VerificationStatus.FAILED && index == turns.lastIndex) {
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
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("step_choices_panel")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MathFormattedText(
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

            choices.options.forEachIndexed { idx, option ->
                StaggeredCardEntrance(index = idx) {
                    val interactionSource = remember { MutableInteractionSource() }
                    val motion = rememberInteractiveCardMotion(
                        interactionSource = interactionSource,
                        restElevation = 0.dp,
                        hoveredElevation = 2.dp,
                        pressedElevation = 4.dp,
                        pressedScale = 0.98f
                    )
                    Surface(
                        onClick = { if (enabled) onSelect(option.label) },
                        enabled = enabled,
                        interactionSource = interactionSource,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = motion.elevation,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .subtlePressScale(motion.scale)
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
