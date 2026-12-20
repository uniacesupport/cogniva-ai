package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AdaptiveQuizEngine
import com.example.domain.model.Discipline
import com.example.domain.model.PracticeQuizQuestion
import com.example.domain.model.QuizEvaluationResult
import com.example.domain.model.QuizMode
import com.example.domain.model.QuizQuestionAnswer
import com.example.domain.model.QuizQuestionFormat
import com.example.ui.theme.cognivaColors
import com.example.ui.viewmodel.PracticeQuizFlowState

@Composable
internal fun PracticeQuizActiveContent(
    state: PracticeQuizFlowState.Active,
    accentColor: Color,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSelectOption: (String) -> Unit,
    onUpdateWrittenAnswer: (String) -> Unit,
    onRevealHint: () -> Unit,
    onSubmitAnswer: () -> Unit,
    onNextQuestion: () -> Unit,
    onJumpToQuestion: (Int) -> Unit,
    onSubmitExam: () -> Unit,
    onRetryGeneration: () -> Unit
) {
    val question = state.currentQuestion
    val isExam = state.config.mode == QuizMode.EXAM
    val isAdaptive = state.config.mode == QuizMode.ADAPTIVE
    val answer = question?.let { state.answers[it.id] }
    val evaluation = question?.let { state.evaluations[it.id] }
    val isSubmitted = !isExam && evaluation != null
    val progressFraction = ((state.currentIndex + 1).toFloat() / state.config.questionCount.coerceAtLeast(1)).coerceIn(0f, 1f)

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("quiz_active_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit Quiz")
                        }

                        Column(
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = state.scope.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Question ${state.currentIndex + 1} of ${state.config.questionCount} · ${state.config.mode.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (isExam) {
                            val isUrgent = state.remainingExamSeconds <= 60
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isUrgent) MaterialTheme.cognivaColors.unavailable.copy(alpha = 0.16f) else accentColor.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Timer,
                                        contentDescription = "Remaining Time",
                                        tint = if (isUrgent) MaterialTheme.cognivaColors.unavailable else accentColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = AdaptiveQuizEngine.formatDurationMmSs(state.remainingExamSeconds),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isUrgent) MaterialTheme.cognivaColors.unavailable else accentColor
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.size(48.dp))
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = accentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            // Main body
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                when {
                    state.isSubmittingExam -> {
                        QuizStatusCard(
                            title = "Grading Your Exam…",
                            subtitle = "Evaluating all answers and updating your mastery records via Cogniva AI.",
                            accentColor = accentColor
                        )
                    }
                    state.isGeneratingNext || (question == null && state.errorMessage == null) -> {
                        QuizStatusCard(
                            title = if (isAdaptive && state.currentIndex > 0) {
                                "Adapting Next Question…"
                            } else {
                                "Generating Question ${state.currentIndex + 1}…"
                            },
                            subtitle = if (isAdaptive) {
                                "Targeting ${state.currentDifficulty.label} level grounded in ${state.scope.title}."
                            } else {
                                "Grounded directly in ${state.scope.title}."
                            },
                            accentColor = accentColor
                        )
                    }
                    question == null && state.errorMessage != null -> {
                        QuizErrorCard(
                            message = state.errorMessage,
                            onRetry = onRetryGeneration
                        )
                    }
                    question != null -> {
                        QuizQuestionScrollBody(
                            state = state,
                            question = question,
                            answer = answer,
                            evaluation = evaluation,
                            isExam = isExam,
                            isAdaptive = isAdaptive,
                            isSubmitted = isSubmitted,
                            accentColor = accentColor,
                            isDark = isDark,
                            onSelectOption = onSelectOption,
                            onUpdateWrittenAnswer = onUpdateWrittenAnswer,
                            onRevealHint = onRevealHint,
                            onJumpToQuestion = onJumpToQuestion,
                            onRetry = onRetryGeneration
                        )
                    }
                }
            }

            // Bottom action bar
            if (question != null && !state.isGeneratingNext && !state.isSubmittingExam) {
                QuizBottomActionBar(
                    state = state,
                    question = question,
                    answer = answer,
                    isExam = isExam,
                    isSubmitted = isSubmitted,
                    accentColor = accentColor,
                    onSubmitAnswer = onSubmitAnswer,
                    onNextQuestion = onNextQuestion,
                    onSubmitExam = onSubmitExam
                )
            }
        }
    }
}

@Composable
private fun QuizQuestionScrollBody(
    state: PracticeQuizFlowState.Active,
    question: PracticeQuizQuestion,
    answer: QuizQuestionAnswer?,
    evaluation: QuizEvaluationResult?,
    isExam: Boolean,
    isAdaptive: Boolean,
    isSubmitted: Boolean,
    accentColor: Color,
    isDark: Boolean,
    onSelectOption: (String) -> Unit,
    onUpdateWrittenAnswer: (String) -> Unit,
    onRevealHint: () -> Unit,
    onJumpToQuestion: (Int) -> Unit,
    onRetry: () -> Unit
) {
    val hintVisible = question.id in state.hintRevealedIds

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 700.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isExam && state.questions.size > 1) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.questions.forEachIndexed { idx, q ->
                        val answered = state.answers[q.id]?.hasResponse == true
                        val active = idx == state.currentIndex
                        Surface(
                            onClick = { onJumpToQuestion(idx) },
                            shape = CircleShape,
                            color = when {
                                active -> accentColor
                                answered -> accentColor.copy(alpha = 0.2f)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Metadata badges
        item {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = if (isDark) 0.22f else 0.12f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = if (isDark) 0.45f else 0.25f))
                ) {
                    Text(
                        text = if (question.format == QuizQuestionFormat.MULTIPLE_CHOICE) "Multiple Choice" else "Written Conceptual",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isDark) MaterialTheme.colorScheme.onPrimaryContainer else accentColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                if (isAdaptive) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isDark) 0.85f else 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (state.lastDifficultyDelta > 0) {
                                Icon(Icons.Rounded.TrendingUp, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.cognivaColors.verified)
                            } else if (state.lastDifficultyDelta < 0) {
                                Icon(Icons.Rounded.TrendingDown, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.cognivaColors.partial)
                            }
                            Text(
                                text = "${question.difficulty.label} · L${question.difficulty.level}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                if (question.conceptName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.75f else 0.65f)
                    ) {
                        Text(
                            text = question.conceptName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Question card with full academic Markdown & KaTeX support
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (question.scenarioSnippet.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.45f else 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.padding(12.dp)) {
                                AcademicMarkdownMathText(
                                    text = question.scenarioSnippet,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    AcademicMarkdownMathText(
                        text = question.prompt,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 24.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Response UI
        if (question.format == QuizQuestionFormat.MULTIPLE_CHOICE) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    question.options.forEachIndexed { idx, opt ->
                        val letter = ('A' + idx).toString()
                        val isSelected = answer?.selectedOptionId == opt.id
                        val borderCol = when {
                            isSubmitted && opt.isCorrect -> MaterialTheme.cognivaColors.verified
                            isSubmitted && isSelected && !opt.isCorrect -> MaterialTheme.cognivaColors.unavailable
                            isSelected -> accentColor
                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        }
                        val bgCol = when {
                            isSubmitted && opt.isCorrect -> if (isDark) MaterialTheme.cognivaColors.verified.copy(alpha = 0.16f) else MaterialTheme.cognivaColors.verifiedContainer.copy(alpha = 0.55f)
                            isSubmitted && isSelected && !opt.isCorrect -> if (isDark) MaterialTheme.cognivaColors.unavailable.copy(alpha = 0.16f) else MaterialTheme.cognivaColors.unavailableContainer.copy(alpha = 0.55f)
                            isSelected -> accentColor.copy(alpha = if (isDark) 0.18f else 0.09f)
                            else -> MaterialTheme.colorScheme.surface
                        }

                        Surface(
                            onClick = { onSelectOption(opt.id) },
                            enabled = !isSubmitted && !state.isEvaluating,
                            shape = RoundedCornerShape(14.dp),
                            color = bgCol,
                            border = BorderStroke(if (isSelected || (isSubmitted && opt.isCorrect)) 1.75.dp else 1.dp, borderCol),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 54.dp)
                                .testTag("quiz_option_$idx")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected || (isSubmitted && opt.isCorrect)) borderCol else MaterialTheme.colorScheme.surfaceVariant
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = letter,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (isSelected || (isSubmitted && opt.isCorrect)) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        AcademicMarkdownMathText(
                                            text = opt.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                if (isSubmitted && (opt.isCorrect || isSelected) && opt.explanation.isNotBlank()) {
                                    AcademicMarkdownMathText(
                                        text = opt.explanation,
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 40.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                val externalText = answer?.writtenAnswer.orEmpty()
                var writtenFieldValue by remember(question.id) {
                    mutableStateOf(
                        TextFieldValue(
                            text = externalText,
                            selection = TextRange(externalText.length)
                        )
                    )
                }
                LaunchedEffect(externalText) {
                    if (writtenFieldValue.text != externalText) {
                        writtenFieldValue = TextFieldValue(
                            text = externalText,
                            selection = TextRange(externalText.length)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = writtenFieldValue,
                        onValueChange = { updated ->
                            writtenFieldValue = updated
                            onUpdateWrittenAnswer(updated.text)
                        },
                        enabled = !isSubmitted && !state.isEvaluating,
                        label = { Text("Your conceptual explanation") },
                        placeholder = { Text("Explain the principle, reasoning, or condition in 1–3 sentences…") },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quiz_written_input")
                    )
                    if (!isSubmitted) {
                        ContextualStemMathToolbar(
                            collapsible = true,
                            initiallyExpanded = false,
                            onInsertSymbol = { symbol ->
                                val nextVal = insertSymbolIntoFieldValue(writtenFieldValue, symbol)
                                writtenFieldValue = nextVal
                                onUpdateWrittenAnswer(nextVal.text)
                            }
                        )
                    }
                }
            }
        }

        // Hint control (hidden in Exam mode)
        if (!isExam && !isSubmitted && question.hint.isNotBlank()) {
            item {
                if (hintVisible) {
                    EditorialAccentCallout(
                        label = "HINT · ASSISTED",
                        icon = Icons.Outlined.Lightbulb,
                        accentColor = MaterialTheme.cognivaColors.partial,
                        containerColor = if (isDark) MaterialTheme.cognivaColors.partial.copy(alpha = 0.14f) else MaterialTheme.cognivaColors.partialContainer.copy(alpha = 0.55f)
                    ) {
                        AcademicMarkdownMathText(
                            text = question.hint,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    TextButton(
                        onClick = onRevealHint,
                        modifier = Modifier.testTag("quiz_reveal_hint_button")
                    ) {
                        Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.cognivaColors.partial)
                        Spacer(Modifier.width(6.dp))
                        Text("Need a hint? (marks attempt as assisted)", color = MaterialTheme.cognivaColors.partial)
                    }
                }
            }
        }

        // Inline evaluation feedback (Practice & Adaptive modes)
        if (isSubmitted && evaluation != null) {
            item {
                AnimatedVisibility(visible = true, enter = fadeIn() + expandVertically()) {
                    val accent = when {
                        evaluation.isCorrect -> MaterialTheme.cognivaColors.verified
                        evaluation.scoreFraction >= 0.4f -> MaterialTheme.cognivaColors.partial
                        else -> MaterialTheme.cognivaColors.unavailable
                    }
                    val container = when {
                        evaluation.isCorrect -> if (isDark) MaterialTheme.cognivaColors.verified.copy(alpha = 0.15f) else MaterialTheme.cognivaColors.verifiedContainer.copy(alpha = 0.55f)
                        evaluation.scoreFraction >= 0.4f -> if (isDark) MaterialTheme.cognivaColors.partial.copy(alpha = 0.15f) else MaterialTheme.cognivaColors.partialContainer.copy(alpha = 0.55f)
                        else -> if (isDark) MaterialTheme.cognivaColors.unavailable.copy(alpha = 0.15f) else MaterialTheme.cognivaColors.unavailableContainer.copy(alpha = 0.55f)
                    }
                    val label = when {
                        evaluation.isCorrect -> "CORRECT · ${(evaluation.scoreFraction * 100).toInt()}%"
                        evaluation.scoreFraction >= 0.4f -> "PARTIALLY CORRECT · ${(evaluation.scoreFraction * 100).toInt()}%"
                        else -> "NEEDS REVIEW"
                    }
                    EditorialAccentCallout(
                        label = label,
                        icon = if (evaluation.isCorrect) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                        accentColor = accent,
                        containerColor = container
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AcademicMarkdownMathText(
                                text = evaluation.feedbackText,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (evaluation.underlyingPrinciple.isNotBlank()) {
                                Text(
                                    text = "Key Principle: ${evaluation.underlyingPrinciple}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Inline error banner
        if (state.errorMessage != null) {
            item {
                val errBg = if (isDark) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f)
                } else {
                    MaterialTheme.cognivaColors.unavailableContainer.copy(alpha = 0.75f)
                }
                val errFg = if (isDark) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.cognivaColors.unavailable
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = errBg,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = errFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = errFg,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRetry) {
                            Text(
                                text = "Retry",
                                color = errFg,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizBottomActionBar(
    state: PracticeQuizFlowState.Active,
    question: PracticeQuizQuestion,
    answer: QuizQuestionAnswer?,
    isExam: Boolean,
    isSubmitted: Boolean,
    accentColor: Color,
    onSubmitAnswer: () -> Unit,
    onNextQuestion: () -> Unit,
    onSubmitExam: () -> Unit
) {
    val isLastQuestion = state.currentIndex + 1 >= state.config.questionCount
    val canSubmit = answer?.hasResponse == true && !state.isEvaluating

    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                isExam && isLastQuestion -> {
                    Button(
                        onClick = onSubmitExam,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quiz_submit_exam_button")
                    ) {
                        Text("Submit Exam (${state.answers.count { it.value.hasResponse }}/${state.config.questionCount})")
                    }
                }
                isExam -> {
                    Button(
                        onClick = onNextQuestion,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quiz_next_button")
                    ) {
                        Text("Next Question")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
                !isSubmitted -> {
                    Button(
                        onClick = onSubmitAnswer,
                        enabled = canSubmit,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quiz_check_answer_button")
                    ) {
                        if (state.isEvaluating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Evaluating…")
                        } else {
                            Text("Check Answer")
                        }
                    }
                }
                else -> {
                    Button(
                        onClick = onNextQuestion,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("quiz_continue_button")
                    ) {
                        Text(if (isLastQuestion) "View Summary" else "Next Question")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PracticeQuizSummaryContent(
    state: PracticeQuizFlowState.Summary,
    accentColor: Color,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onMarkLessonMastered: () -> Unit,
    onRetakeQuiz: () -> Unit,
    onPracticeInTutor: (topic: String, discipline: Discipline) -> Unit
) {
    val summary = state.summary
    val isExam = state.config.mode == QuizMode.EXAM
    val unansweredCount = (summary.totalQuestions - summary.answeredCount).coerceAtLeast(0)
    val scoreColor = when {
        summary.scorePercent >= 80 -> MaterialTheme.cognivaColors.verified
        summary.scorePercent >= 50 -> MaterialTheme.cognivaColors.partial
        else -> MaterialTheme.cognivaColors.unavailable
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f).widthIn(max = 700.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isExam) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.testTag("exam_simulation_report_badge")
                            ) {
                                Text(
                                    text = "TIMED EXAM SIMULATION REPORT",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(scoreColor.copy(alpha = if (isDark) 0.2f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${summary.scorePercent}%",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = scoreColor
                            )
                        }
                        Text(
                            text = when {
                                summary.scorePercent >= 80 -> "Strong Mastery Demonstrated"
                                summary.scorePercent >= 50 -> "Solid Progress — Keep Refining"
                                else -> "Foundations Need Review"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${state.scope.title} · ${state.config.mode.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SummaryStatTile("Correct", "${summary.correctCount}/${summary.totalQuestions}", MaterialTheme.cognivaColors.verified, Modifier.weight(1f))
                        if (isExam) {
                            SummaryStatTile("Unanswered", "$unansweredCount", if (unansweredCount == 0) MaterialTheme.cognivaColors.verified else MaterialTheme.cognivaColors.partial, Modifier.weight(1f))
                            SummaryStatTile(
                                "Time / Limit",
                                "${AdaptiveQuizEngine.formatDurationMmSs(summary.elapsedSeconds)} / ${AdaptiveQuizEngine.formatDurationMmSs(state.config.examTimerSeconds)}",
                                MaterialTheme.colorScheme.onSurface,
                                Modifier.weight(1.3f)
                            )
                        } else {
                            SummaryStatTile("Hints Used", "${summary.hintsUsedCount}", if (summary.hintsUsedCount == 0) accentColor else MaterialTheme.cognivaColors.partial, Modifier.weight(1f))
                            SummaryStatTile("Time", AdaptiveQuizEngine.formatDurationMmSs(summary.elapsedSeconds), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        }
                    }
                }

                if (summary.earnedMasteryUpgrade && !state.masteryMarked) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.cognivaColors.verified.copy(alpha = if (isDark) 0.16f else 0.10f)),
                            border = BorderStroke(1.dp, MaterialTheme.cognivaColors.verified.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.cognivaColors.verified)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Ready to Mark Mastered", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text("You scored ${summary.scorePercent}% independently with zero hints.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(onClick = onMarkLessonMastered, modifier = Modifier.testTag("quiz_mark_mastered_button")) {
                                    Text("Mark")
                                }
                            }
                        }
                    }
                } else if (state.masteryMarked) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.cognivaColors.verified, modifier = Modifier.size(18.dp))
                            Text("Lesson marked as mastered", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.cognivaColors.verified)
                        }
                    }
                }

                if (summary.conceptBreakdowns.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Concept Breakdown", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            summary.conceptBreakdowns.forEach { b ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(b.conceptName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text("${b.accuracyPercent}%", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                    }
                                    LinearProgressIndicator(
                                        progress = { (b.accuracyPercent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                        color = if (b.accuracyPercent >= 80) MaterialTheme.cognivaColors.verified else if (b.accuracyPercent >= 50) MaterialTheme.cognivaColors.partial else MaterialTheme.cognivaColors.unavailable,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        strokeCap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                }

                if (summary.missedMisconceptions.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Misconceptions to Review", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            summary.missedMisconceptions.forEach { m ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.cognivaColors.unavailableContainer.copy(alpha = if (isDark) 0.25f else 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(modifier = Modifier.padding(12.dp)) {
                                        AcademicMarkdownMathText(text = m, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }

                if (isExam && state.questions.isNotEmpty()) {
                    item {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.testTag("exam_question_review_section")
                        ) {
                            Text(
                                text = "Exam Question Breakdown",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            state.questions.forEachIndexed { idx, q ->
                                val ans = state.answers[q.id]
                                val eval = state.evaluations[q.id]
                                val statusLabel = when {
                                    ans?.hasResponse != true -> "Unanswered"
                                    eval == null -> "Not Graded"
                                    eval.isCorrect -> "Correct"
                                    eval.scoreFraction >= 0.4f -> "Partial"
                                    else -> "Incorrect"
                                }
                                val statusColor = when (statusLabel) {
                                    "Correct" -> MaterialTheme.cognivaColors.verified
                                    "Partial" -> MaterialTheme.cognivaColors.partial
                                    "Incorrect" -> MaterialTheme.cognivaColors.unavailable
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Q${idx + 1} · ${q.conceptName}",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = statusColor.copy(alpha = if (isDark) 0.22f else 0.14f)
                                            ) {
                                                Text(
                                                    text = statusLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = statusColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        AcademicMarkdownMathText(
                                            text = q.prompt,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        val detail = eval?.feedbackText?.takeIf { it.isNotBlank() }
                                            ?: q.explanation.takeIf { it.isNotBlank() }
                                        if (detail != null) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Box(modifier = Modifier.padding(10.dp)) {
                                                    AcademicMarkdownMathText(
                                                        text = detail,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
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

            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val weakestTopic = summary.conceptBreakdowns.minByOrNull { it.accuracyPercent }?.conceptName ?: state.scope.title
                    if (summary.scorePercent < 90) {
                        OutlinedButton(
                            onClick = { onPracticeInTutor(weakestTopic, state.scope.discipline) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Practice Weakest Concept in Tutor")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onRetakeQuiz,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("quiz_retake_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retake")
                        }
                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("quiz_done_button")
                        ) {
                            Text("Done")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatTile(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = valueColor)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuizStatusCard(title: String, subtitle: String, accentColor: Color) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 3.dp, color = accentColor)
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QuizErrorCard(message: String, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.cognivaColors.unavailable.copy(alpha = 0.4f)),
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = MaterialTheme.cognivaColors.unavailable, modifier = Modifier.size(36.dp))
                Text("Question Unavailable", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onRetry, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry Generation")
                }
            }
        }
    }
}
