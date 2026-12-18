package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ai.DrillOption
import com.example.domain.ai.DrillQuestion
import com.example.domain.ai.DrillType
import com.example.domain.model.VerificationStatus
import com.example.ui.components.ContextualStemMathToolbar
import com.example.ui.components.MathFormattedText
import com.example.ui.components.SmartMathContent
import com.example.ui.components.VerificationBadge
import com.example.ui.components.insertSymbolIntoFieldValue
import com.example.ui.theme.NightScholarBg
import com.example.ui.theme.cognivaColors
import com.example.ui.viewmodel.DrillFlowState

@Composable
fun ActiveRecallDrillOverlay(
    drillState: DrillFlowState,
    onDismiss: () -> Unit,
    onSelectOption: (String) -> Unit,
    onUpdateExplanation: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    onNextDrill: () -> Unit,
    onLaunchFullSession: (prompt: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (drillState is DrillFlowState.Idle) return

    BackHandler(enabled = true) {
        onDismiss()
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) {
        when (drillState) {
            is DrillFlowState.Loading -> {
                DrillLoadingContent(
                    title = drillState.title,
                    drillType = drillState.drillType,
                    onDismiss = onDismiss
                )
            }
            is DrillFlowState.Active -> {
                DrillActiveContent(
                    state = drillState,
                    onDismiss = onDismiss,
                    onSelectOption = onSelectOption,
                    onUpdateExplanation = onUpdateExplanation,
                    onSubmitAnswer = onSubmitAnswer,
                    onNextDrill = onNextDrill,
                    onLaunchFullSession = onLaunchFullSession
                )
            }
            DrillFlowState.Idle -> Unit
        }
    }
}

@Composable
private fun DrillLoadingContent(
    title: String,
    drillType: DrillType,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("drill_loading_close_button")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Drill")
            }
            Text(
                text = drillType.label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Spacer(modifier = Modifier.size(48.dp))
        }

        Spacer(modifier = Modifier.weight(1f))

        Card(
            modifier = Modifier.widthIn(max = 520.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(40.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Generating Academic Drill",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Cogniva AI is building a targeted diagnostic challenge grounded in your actual study history...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                )
            }
        }

        Spacer(modifier = Modifier.weight(1.5f))
    }
}

@Composable
private fun DrillActiveContent(
    state: DrillFlowState.Active,
    onDismiss: () -> Unit,
    onSelectOption: (String) -> Unit,
    onUpdateExplanation: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    onNextDrill: () -> Unit,
    onLaunchFullSession: (prompt: String) -> Unit
) {
    val question = state.question
    var explanationValue by remember(question.id) {
        mutableStateOf(
            TextFieldValue(
                text = state.studentExplanation,
                selection = TextRange(state.studentExplanation.length)
            )
        )
    }
    LaunchedEffect(state.studentExplanation) {
        if (explanationValue.text != state.studentExplanation) {
            explanationValue = TextFieldValue(
                text = state.studentExplanation,
                selection = TextRange(state.studentExplanation.length)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Drill Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("drill_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Close Drill"
                            )
                        }
                        Column {
                            Text(
                                text = question.drillType.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${question.discipline.label} · ${question.conceptName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (state.drillsCompletedCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = "${state.drillsCompletedCount} Solved",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        VerificationBadge(status = question.verificationStatus)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Failure/Unavailable notice per ZeroMock
        if (!question.success) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.widthIn(max = 520.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Live AI Drill Unavailable",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = question.errorMessage ?: "Dynamic recall drills require live Cogniva AI. Static substitution is disabled under Cogniva's ZeroMock Policy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("drill_error_dismiss_button")
                        ) {
                            Text("Return to Study")
                        }
                    }
                }
            }
            return
        }

        // Drill Body
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Scenario Card
            if (question.scenarioSnippet.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (question.drillType == DrillType.SPOT_THE_ERROR) "Working to Inspect" else "Academic Context",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            MathFormattedText(
                                text = question.scenarioSnippet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Question Prompt
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MathFormattedText(
                            text = question.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        MathFormattedText(
                            text = question.questionPrompt,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Options List
            if (question.options.isNotEmpty()) {
                itemsIndexed(question.options, key = { _, opt -> opt.id }) { index, opt ->
                    val isSelected = state.selectedOptionId == opt.id
                    val isEvaluated = state.evaluationResult != null

                    val containerColor = when {
                        isEvaluated && opt.isCorrect -> MaterialTheme.cognivaColors.verifiedContainer
                        isEvaluated && isSelected && !opt.isCorrect -> MaterialTheme.cognivaColors.unavailableContainer
                        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.surface
                    }

                    val borderColor = when {
                        isEvaluated && opt.isCorrect -> MaterialTheme.cognivaColors.verified
                        isEvaluated && isSelected && !opt.isCorrect -> MaterialTheme.cognivaColors.unavailable
                        isSelected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = containerColor,
                        border = BorderStroke(if (isSelected || (isEvaluated && opt.isCorrect)) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(enabled = !state.isEvaluating && state.evaluationResult == null) {
                                onSelectOption(opt.id)
                            }
                            .testTag("drill_option_$index")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                MathFormattedText(
                                    text = opt.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isEvaluated && opt.explanation.isNotBlank()) {
                                    MathFormattedText(
                                        text = opt.explanation,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (opt.isCorrect) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional written explanation input
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = explanationValue,
                        onValueChange = { updated ->
                            explanationValue = updated
                            if (updated.text != state.studentExplanation) {
                                onUpdateExplanation(updated.text)
                            }
                        },
                        label = { Text("Your reasoning or justification (optional)") },
                        placeholder = { Text("Explain why or cite the governing principle...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drill_explanation_input"),
                        minLines = 2,
                        maxLines = 4,
                        enabled = !state.isEvaluating && state.evaluationResult == null
                    )
                    if (state.evaluationResult == null && !state.isEvaluating) {
                        ContextualStemMathToolbar(
                            collapsible = true,
                            onInsertSymbol = { sym ->
                                val next = insertSymbolIntoFieldValue(explanationValue, sym)
                                explanationValue = next
                                onUpdateExplanation(next.text)
                            }
                        )
                    }
                }
            }

            // Evaluation Result Section
            item(key = "drill_evaluation_card") {
                AnimatedVisibility(
                    visible = state.evaluationResult != null,
                    enter = fadeIn(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
                        expandVertically(
                            expandFrom = Alignment.Top,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                        )
                ) {
                    val result = state.evaluationResult ?: return@AnimatedVisibility
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (result.isCorrect) MaterialTheme.cognivaColors.verifiedContainer.copy(alpha = 0.40f) else MaterialTheme.cognivaColors.unavailableContainer.copy(alpha = 0.50f),
                        border = if (result.isCorrect) null else BorderStroke(1.dp, MaterialTheme.cognivaColors.unavailable.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (result.isCorrect) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (result.isCorrect) MaterialTheme.cognivaColors.verified else MaterialTheme.cognivaColors.unavailable,
                                    modifier = Modifier.size(26.dp)
                                )
                                Text(
                                    text = if (result.isCorrect) "Sound Reasoning · Verified" else "Misconception Diagnosed",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (result.isCorrect) MaterialTheme.cognivaColors.verified else MaterialTheme.cognivaColors.unavailable
                                )
                            }
                            SmartMathContent(
                                text = result.feedbackText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (result.underlyingPrinciple.isNotBlank()) {
                                MathFormattedText(
                                    text = "Principle: ${result.underlyingPrinciple}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Logged in your Mastery records. View live stats in the Progress tab.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Bottom CTA Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.evaluationResult == null) {
                        val hasAnswer = state.selectedOptionId != null || state.studentExplanation.isNotBlank()
                        Button(
                            onClick = onSubmitAnswer,
                            enabled = hasAnswer && !state.isEvaluating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("drill_submit_button")
                        ) {
                            if (state.isEvaluating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Evaluating Reasoning…")
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Submit Diagnostic Check")
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("drill_done_button")
                        ) {
                            Text("Done")
                        }
                        Button(
                            onClick = onNextDrill,
                            modifier = Modifier
                                .weight(1.3f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("drill_next_button")
                        ) {
                            Text("Next Drill")
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
