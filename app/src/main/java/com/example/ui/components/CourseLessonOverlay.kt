package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.model.Discipline
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.StatusPartialAmber
import com.example.ui.theme.StatusPartialContainer
import com.example.ui.theme.StatusUnavailableCrimson
import com.example.ui.theme.StatusVerifiedContainer
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.StixTwoMathFontFamily
import com.example.ui.viewmodel.CourseGenerationFlowState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseLessonOverlay(
    state: CourseGenerationFlowState.LessonReader,
    onBack: () -> Unit,
    onNavigateSkill: (delta: Int) -> Unit,
    onRetryLesson: () -> Unit,
    onRegenerateLesson: () -> Unit,
    onToggleMastery: (courseId: String, skillId: String) -> Unit,
    onPracticeSkill: (skillTitle: String, discipline: Discipline) -> Unit,
    onDrillSkill: (skillTitle: String, discipline: Discipline) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onBack()
    }

    val course = state.course
    val unit = state.currentUnit
    val skill = state.currentSkill ?: return

    val flattened = remember(course) {
        buildList {
            course.units.forEachIndexed { uIdx, u ->
                u.skills.forEachIndexed { sIdx, _ ->
                    add(uIdx to sIdx)
                }
            }
        }
    }
    val flatIdx = flattened.indexOf(state.unitIndex to state.skillIndex)
    val hasPrev = flatIdx > 0
    val hasNext = flatIdx in 0 until flattened.lastIndex
    val isMastered = skill.id in course.masteredSkillIds

    val listState = rememberLazyListState()
    var isSolutionRevealed by remember(skill.id) { mutableStateOf(false) }
    var selectedChoiceIndex by remember(skill.id) { mutableStateOf<Int?>(null) }
    var isCheckSubmitted by remember(skill.id) { mutableStateOf(false) }

    LaunchedEffect(skill.id) {
        listState.scrollToItem(0)
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Editorial Lesson Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("lesson_reader_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to course"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = unit?.let { "Unit ${it.unitNumber}: ${it.title}" } ?: course.courseTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Lesson ${(flatIdx + 1).coerceAtLeast(1)} of ${flattened.size.coerceAtLeast(1)} · ${course.courseTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (skill.lesson != null && !state.isLoadingLesson) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "${skill.lesson.estimatedReadMinutes} min",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            IconButton(
                                onClick = onRegenerateLesson,
                                modifier = Modifier.testTag("regenerate_lesson_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Regenerate lesson"
                                )
                            }
                        }
                    }

                    val lessonPosProgress = if (flattened.isNotEmpty()) {
                        (flatIdx + 1).toFloat() / flattened.size.toFloat()
                    } else 0f
                    LinearProgressIndicator(
                        progress = { lessonPosProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            // Main Scrollable Reading Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Lesson Title + Mastery Toggle
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.MenuBook,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = course.discipline.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onToggleMastery(course.id, skill.id) },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isMastered) StatusVerifiedGreen else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .testTag("lesson_toggle_mastery_button")
                                ) {
                                    Icon(
                                        imageVector = if (isMastered) Icons.Default.CheckCircle else Icons.Outlined.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = if (isMastered) StatusVerifiedGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isMastered) "Mastered" else "Mark Mastered",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isMastered) StatusVerifiedGreen else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            MathFormattedText(
                                text = skill.name,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 30.sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    // Body states: Loading / Error / Loaded Lesson
                    when {
                        state.isLoadingLesson -> {
                            item {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "Preparing comprehensive textbook lesson…",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (skill.description.isNotBlank()) {
                                            MathFormattedText(
                                                text = skill.description,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "Building conceptual intuition, variable & SI unit breakdowns, a full step-by-step worked example, common traps, and a quick check. Once ready, it stays cached offline for instant review.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        state.errorMessage != null && skill.lesson == null -> {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                                    ),
                                    border = BorderStroke(1.dp, StatusUnavailableCrimson.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ErrorOutline,
                                                contentDescription = null,
                                                tint = StatusUnavailableCrimson
                                            )
                                            Text(
                                                text = "Couldn't load live lesson",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = StatusUnavailableCrimson
                                            )
                                        }
                                        Text(
                                            text = state.errorMessage,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = onRetryLesson,
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("retry_lesson_button")
                                            ) {
                                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Retry Lesson")
                                            }
                                            OutlinedButton(
                                                onClick = { onPracticeSkill(skill.name, course.discipline) },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Text("Open Guided Practice")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        skill.lesson != null -> {
                            val lesson: CourseSkillLesson = skill.lesson

                            // 1. Overview Callout
                            item {
                                Surface(
                                    color = ScholarCobalt.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, ScholarCobalt.copy(alpha = 0.22f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Lightbulb,
                                                contentDescription = null,
                                                tint = ScholarCobalt,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "BIG PICTURE",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = ScholarCobalt,
                                                letterSpacing = 0.8.sp
                                            )
                                        }
                                        MathFormattedText(
                                            text = lesson.summaryOverview,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                lineHeight = 22.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            // 2. Core Conceptual Explanation
                            item {
                                LessonSectionCard(
                                    title = "Concept & Intuition",
                                    icon = Icons.Outlined.School,
                                    accentColor = MaterialTheme.colorScheme.primary
                                ) {
                                    SmartMathContent(
                                        text = lesson.coreExplanation,
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            // 3. Key Equations, Symbols & SI Units
                            if (lesson.keyFormulasAndUnits.isNotBlank()) {
                                item {
                                    LessonSectionCard(
                                        title = "Formulas, Symbols & Units",
                                        icon = Icons.Outlined.Functions,
                                        accentColor = ScholarCobalt,
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    ) {
                                        SmartMathContent(
                                            text = lesson.keyFormulasAndUnits,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = StixTwoMathFontFamily,
                                                lineHeight = 23.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            // 4. Conditions & Assumptions
                            if (lesson.applicableConditions.isNotBlank()) {
                                item {
                                    LessonSectionCard(
                                        title = "When It Applies & Key Assumptions",
                                        icon = Icons.Outlined.Rule,
                                        accentColor = MaterialTheme.colorScheme.secondary
                                    ) {
                                        SmartMathContent(
                                            text = lesson.applicableConditions,
                                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            // 5. Interactive Worked Example (Reveal-Solution Pattern)
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateContentSize(animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "WORKED EXAMPLE",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            letterSpacing = 0.8.sp
                                        )
                                        MathFormattedText(
                                            text = lesson.workedExampleProblem,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                lineHeight = 23.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        FilledTonalButton(
                                            onClick = { isSolutionRevealed = !isSolutionRevealed },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("toggle_worked_solution_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isSolutionRevealed) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                if (isSolutionRevealed) "Hide Step-by-Step Solution"
                                                else "Try Yourself First · Reveal Solution"
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = isSolutionRevealed,
                                            enter = fadeIn(tween(220)) + expandVertically(tween(260, easing = FastOutSlowInEasing)),
                                            exit = fadeOut(tween(180)) + shrinkVertically(tween(220, easing = FastOutSlowInEasing))
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                Text(
                                                    text = "Step-by-Step Solution",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = StatusVerifiedGreen
                                                )
                                                val parsedSolution = remember(skill.id, lesson) {
                                                    if (lesson.workedExampleSteps.isNotEmpty()) {
                                                        SolutionStepParser.fromStructured(
                                                            steps = lesson.workedExampleSteps,
                                                            finalAnswer = lesson.workedExampleFinalAnswer,
                                                            conclusion = lesson.workedExampleConclusion
                                                        )
                                                    } else {
                                                        SolutionStepParser.parseRaw(lesson.workedExampleSolution)
                                                    }
                                                }
                                                if (parsedSolution.isStructured) {
                                                    StructuredSolutionView(
                                                        solution = parsedSolution,
                                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        enableProgressiveReveal = true,
                                                        resetKey = skill.id,
                                                        onPracticeExample = { onPracticeSkill(skill.name, course.discipline) }
                                                    )
                                                } else {
                                                    MathFormattedText(
                                                        text = lesson.workedExampleSolution,
                                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 6. Common Pitfalls & Exam Traps
                            if (lesson.commonPitfalls.isNotBlank()) {
                                item {
                                    Surface(
                                        color = StatusPartialContainer.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, StatusPartialAmber.copy(alpha = 0.45f)),
                                        modifier = Modifier.fillMaxWidth()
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
                                                    imageVector = Icons.Rounded.WarningAmber,
                                                    contentDescription = null,
                                                    tint = StatusPartialAmber,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "COMMON MISTAKES & EXAM TRAPS",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = StatusPartialAmber,
                                                    letterSpacing = 0.8.sp
                                                )
                                            }
                                            SmartMathContent(
                                                text = lesson.commonPitfalls,
                                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // 7. Interactive Quick Understanding Check
                            if (lesson.quickCheckQuestion.isNotBlank() && lesson.quickCheckChoices.isNotEmpty()) {
                                item {
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Quiz,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "QUICK UNDERSTANDING CHECK",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    letterSpacing = 0.8.sp
                                                )
                                            }

                                            MathFormattedText(
                                                text = lesson.quickCheckQuestion,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    lineHeight = 22.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )

                                            lesson.quickCheckChoices.forEachIndexed { idx, choice ->
                                                val isSelected = selectedChoiceIndex == idx
                                                val isCorrectChoice = idx == lesson.correctChoiceIndex
                                                val borderCol = when {
                                                    isCheckSubmitted && isCorrectChoice -> StatusVerifiedGreen
                                                    isCheckSubmitted && isSelected && !isCorrectChoice -> StatusUnavailableCrimson
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    else -> MaterialTheme.colorScheme.outlineVariant
                                                }
                                                val bgCol = when {
                                                    isCheckSubmitted && isCorrectChoice -> StatusVerifiedContainer.copy(alpha = 0.55f)
                                                    isCheckSubmitted && isSelected && !isCorrectChoice -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                                    isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                                    else -> MaterialTheme.colorScheme.surface
                                                }
                                                Surface(
                                                    color = bgCol,
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(if (isSelected || (isCheckSubmitted && isCorrectChoice)) 1.5.dp else 1.dp, borderCol),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .clickable(enabled = !isCheckSubmitted) {
                                                            selectedChoiceIndex = idx
                                                        }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Surface(
                                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                                            shape = RoundedCornerShape(999.dp),
                                                            modifier = Modifier.size(24.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Text(
                                                                    text = ('A' + idx).toString(),
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            }
                                                        }
                                                        MathFormattedText(
                                                            text = choice,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            }

                                            if (!isCheckSubmitted) {
                                                Button(
                                                    onClick = { isCheckSubmitted = true },
                                                    enabled = selectedChoiceIndex != null,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("submit_lesson_quick_check")
                                                ) {
                                                    Text("Check Answer")
                                                }
                                            } else {
                                                val gotItRight = selectedChoiceIndex == lesson.correctChoiceIndex
                                                Surface(
                                                    color = if (gotItRight) StatusVerifiedContainer.copy(alpha = 0.7f) else StatusPartialContainer.copy(alpha = 0.6f),
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = if (gotItRight) "Spot on!" else "Not quite — review the key reasoning:",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (gotItRight) StatusVerifiedGreen else StatusPartialAmber
                                                        )
                                                        if (lesson.quickCheckExplanation.isNotBlank()) {
                                                            MathFormattedText(
                                                                text = lesson.quickCheckExplanation,
                                                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                                                color = MaterialTheme.colorScheme.onSurface
                                                            )
                                                        }
                                                        if (gotItRight && !isMastered) {
                                                            FilledTonalButton(
                                                                onClick = { onToggleMastery(course.id, skill.id) },
                                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                                            ) {
                                                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                                Spacer(Modifier.width(6.dp))
                                                                Text("Mark Skill as Mastered")
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // 8. Next Step Bridge: Read -> Practice -> Drill
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Ready to apply what you just read?",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Button(
                                                onClick = { onPracticeSkill(skill.name, course.discipline) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("lesson_practice_skill_button")
                                            ) {
                                                Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Practice", maxLines = 1)
                                            }
                                            OutlinedButton(
                                                onClick = { onDrillSkill(skill.name, course.discipline) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("lesson_drill_skill_button")
                                            ) {
                                                Icon(Icons.Outlined.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Recall Drill", maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Prev / Next Skill Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onNavigateSkill(-1) },
                        enabled = hasPrev,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("lesson_prev_skill_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Previous")
                    }

                    Button(
                        onClick = { onNavigateSkill(1) },
                        enabled = hasNext,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("lesson_next_skill_button")
                    ) {
                        Text("Next Lesson")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LessonSectionCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
            content()
        }
    }
}
