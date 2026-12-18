package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AdaptiveQuizEngine
import com.example.domain.model.Discipline
import com.example.domain.model.QuizMode
import com.example.domain.model.QuizQuestionTypePreference
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.ScholarCobaltDark
import com.example.ui.theme.cognivaColors
import com.example.ui.viewmodel.PracticeQuizFlowState

@Composable
fun PracticeQuizOverlay(
    state: PracticeQuizFlowState,
    onDismiss: () -> Unit,
    onSelectMode: (QuizMode) -> Unit,
    onSelectQuestionCount: (Int) -> Unit,
    onSelectQuestionType: (QuizQuestionTypePreference) -> Unit,
    onStartQuiz: () -> Unit,
    onSelectOption: (String) -> Unit,
    onUpdateWrittenAnswer: (String) -> Unit,
    onRevealHint: () -> Unit,
    onSubmitAnswer: () -> Unit,
    onNextQuestion: () -> Unit,
    onJumpToQuestion: (Int) -> Unit,
    onSubmitExam: () -> Unit,
    onRetryGeneration: () -> Unit,
    onMarkLessonMastered: () -> Unit,
    onRetakeQuiz: () -> Unit,
    onPracticeInTutor: (topic: String, discipline: Discipline) -> Unit,
    modifier: Modifier = Modifier
) {
    if (state is PracticeQuizFlowState.Idle) return

    BackHandler(enabled = true) {
        onDismiss()
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentColor = if (isDark) ScholarCobaltDark else ScholarCobalt

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state::class,
            transitionSpec = {
                fadeIn(tween(200)) togetherWith fadeOut(tween(150))
            },
            label = "practice_quiz_phase"
        ) { _ ->
            when (state) {
                is PracticeQuizFlowState.Setup -> {
                    PracticeQuizSetupView(
                        state = state,
                        accentColor = accentColor,
                        isDark = isDark,
                        onDismiss = onDismiss,
                        onSelectMode = onSelectMode,
                        onSelectQuestionCount = onSelectQuestionCount,
                        onSelectQuestionType = onSelectQuestionType,
                        onStartQuiz = onStartQuiz
                    )
                }
                is PracticeQuizFlowState.Active -> {
                    PracticeQuizActiveContent(
                        state = state,
                        accentColor = accentColor,
                        isDark = isDark,
                        onDismiss = onDismiss,
                        onSelectOption = onSelectOption,
                        onUpdateWrittenAnswer = onUpdateWrittenAnswer,
                        onRevealHint = onRevealHint,
                        onSubmitAnswer = onSubmitAnswer,
                        onNextQuestion = onNextQuestion,
                        onJumpToQuestion = onJumpToQuestion,
                        onSubmitExam = onSubmitExam,
                        onRetryGeneration = onRetryGeneration
                    )
                }
                is PracticeQuizFlowState.Summary -> {
                    PracticeQuizSummaryContent(
                        state = state,
                        accentColor = accentColor,
                        isDark = isDark,
                        onDismiss = onDismiss,
                        onMarkLessonMastered = onMarkLessonMastered,
                        onRetakeQuiz = onRetakeQuiz,
                        onPracticeInTutor = onPracticeInTutor
                    )
                }
                PracticeQuizFlowState.Idle -> Unit
            }
        }
    }
}

@Composable
private fun PracticeQuizSetupView(
    state: PracticeQuizFlowState.Setup,
    accentColor: Color,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSelectMode: (QuizMode) -> Unit,
    onSelectQuestionCount: (Int) -> Unit,
    onSelectQuestionType: (QuizQuestionTypePreference) -> Unit,
    onStartQuiz: () -> Unit
) {
    val scope = state.scope
    val config = state.config
    val backdropColor = if (isDark) Color.Black.copy(alpha = 0.65f) else Color.Black.copy(alpha = 0.42f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropColor)
            .clickable(enabled = false, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .testTag("practice_quiz_setup_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Header strip (Scope icon + title + scope label + close button)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.35f else 0.45f))
                        .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = if (isDark) 0.22f else 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Psychology,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Practice Quiz",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${scope.subtitle} · ${scope.title}".uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("practice_quiz_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Practice Quiz",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Configure Your Quiz",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accentColor.copy(alpha = if (isDark) 0.16f else 0.10f)
                        ) {
                            Text(
                                text = scope.masterySnapshot.formatStatusLine(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Quiz Mode selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetupSectionLabel(
                            icon = Icons.Outlined.Psychology,
                            text = "Quiz Mode",
                            tint = accentColor
                        )
                        QuizMode.entries.forEach { mode ->
                            val isSelected = config.mode == mode
                            val isRecommended = state.recommendedMode == mode
                            val subtitle = if (mode == QuizMode.EXAM) {
                                "Timed (${AdaptiveQuizEngine.formatDurationMmSs(config.examTimerSeconds)}), no hints, submit at the end."
                            } else {
                                mode.description
                            }
                            QuizModeCard(
                                title = mode.label,
                                description = subtitle,
                                selected = isSelected,
                                recommended = isRecommended,
                                accentColor = accentColor,
                                isDark = isDark,
                                onClick = { onSelectMode(mode) },
                                modifier = Modifier.testTag("quiz_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    // Number of Questions selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetupSectionLabel(
                            icon = Icons.Outlined.Tune,
                            text = "Number of Questions",
                            tint = accentColor
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdaptiveQuizEngine.SUPPORTED_QUESTION_COUNTS.forEach { count ->
                                val selected = config.questionCount == count
                                SegmentedChoicePill(
                                    label = "$count",
                                    selected = selected,
                                    onClick = { onSelectQuestionCount(count) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quiz_count_$count")
                                )
                            }
                        }
                    }

                    // Question Type selector (Multiple Choice | Written | Mixed)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SetupSectionLabel(
                            icon = Icons.Outlined.Tune,
                            text = "Question Type",
                            tint = accentColor
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuizQuestionTypePreference.entries.forEach { type ->
                                val selected = config.questionType == type
                                SegmentedChoicePill(
                                    label = when (type) {
                                        QuizQuestionTypePreference.MULTIPLE_CHOICE -> "MCQ"
                                        QuizQuestionTypePreference.WRITTEN -> "Written"
                                        QuizQuestionTypePreference.MIXED -> "Mixed"
                                    },
                                    selected = selected,
                                    onClick = { onSelectQuestionType(type) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quiz_type_${type.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Primary CTA
                    Button(
                        onClick = onStartQuiz,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("start_practice_quiz_button")
                    ) {
                        Text(
                            text = "Start Quiz",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.width(8.dp))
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

@Composable
private fun SetupSectionLabel(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun QuizModeCard(
    title: String,
    description: String,
    selected: Boolean,
    recommended: Boolean,
    accentColor: Color,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) {
        accentColor.copy(alpha = if (isDark) 0.18f else 0.08f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.25f else 0.28f)
    }
    val borderColor = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.75.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (recommended) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.cognivaColors.verified.copy(alpha = if (isDark) 0.2f else 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.cognivaColors.verified,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "Recommended",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.cognivaColors.verified
                            )
                        }
                    }
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SegmentedChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
