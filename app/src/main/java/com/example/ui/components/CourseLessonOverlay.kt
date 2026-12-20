package com.example.ui.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.tts.CognivaTtsManager
import com.example.domain.tts.TtsPlaybackState
import com.example.domain.tts.TtsTrackItem
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.ai.DynamicLessonSection
import com.example.domain.ai.ExampleGenerationIntent
import com.example.domain.ai.LessonChatMessage
import com.example.domain.ai.LessonPracticeQuestion
import com.example.domain.ai.LessonSectionRole
import com.example.domain.engine.LessonAdaptiveSupport
import com.example.domain.engine.LessonCheckpointAttemptState
import com.example.domain.model.Discipline
import com.example.ui.theme.EditorialSpacing
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.cognivaColors
import com.example.ui.theme.StixTwoMathFontFamily
import com.example.ui.theme.scaledRelativeTo
import com.example.ui.theme.withEditorialLineHeight
import com.example.ui.viewmodel.CourseGenerationFlowState
import kotlinx.coroutines.launch

private const val READER_PREFS_NAME = "cogniva_reader_prefs"
private const val KEY_FONT_SCALE = "lesson_font_scale"

private val STOP_WORDS = setOf(
    "of", "and", "or", "the", "a", "an", "in", "on", "at", "to", "for", "with", "by", "from", "its", "their", "that", "as", "vs", "vs."
)

internal fun compactJumpLabel(rawTitle: String): String {
    val cleaned = rawTitle
        .replace(Regex("""^[0-9]+[.)]\s*"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()
    if (cleaned.length <= 24) return cleaned
    val words = cleaned.split(" ").filter { it.isNotBlank() }
    val selected = mutableListOf<String>()
    var currentLen = 0
    for (word in words) {
        val nextLen = if (selected.isEmpty()) word.length else currentLen + 1 + word.length
        if (selected.isNotEmpty() && nextLen > 24) break
        selected.add(word)
        currentLen = nextLen
    }
    while (selected.size > 1 && selected.last().lowercase() in STOP_WORDS) {
        selected.removeAt(selected.lastIndex)
    }
    return selected.joinToString(" ").trim().ifBlank { cleaned.take(22) + "…" }
}

internal fun sectionEyebrow(role: LessonSectionRole, discipline: Discipline): String {
    val isQuant = discipline in setOf(
        Discipline.MATHEMATICS,
        Discipline.PHYSICS,
        Discipline.CHEMISTRY,
        Discipline.ENGINEERING,
        Discipline.COMPUTER_SCIENCE
    )
    return when (role) {
        LessonSectionRole.CONCEPT -> if (isQuant) "CORE THEORETICAL FOUNDATION" else "CORE CONCEPT & FRAMING"
        LessonSectionRole.REFERENCE -> if (isQuant) "COMPUTATIONAL TOOLKIT" else "KEY REFERENCE"
        LessonSectionRole.CONDITIONS -> if (isQuant) "ASSUMPTIONS & VALIDITY" else "CONTEXT & SCOPE"
        LessonSectionRole.COMPARISON -> "COMPARATIVE OVERVIEW"
        LessonSectionRole.PROCESS -> if (isQuant) "METHODOLOGICAL DERIVATION" else "MECHANISM & PROCESS"
        LessonSectionRole.TRAPS -> if (isQuant) "COMMON TRAPS & PITFALLS" else "COMMON MISCONCEPTIONS"
        LessonSectionRole.TAKEAWAYS -> "KEY TAKEAWAYS"
    }
}

private fun containsLatexNotation(text: String): Boolean =
    text.contains("$") || text.contains("\\(") || text.contains("\\[")

private fun iconForSectionRole(role: LessonSectionRole, discipline: Discipline): ImageVector = when (role) {
    LessonSectionRole.CONCEPT -> Icons.Outlined.School
    LessonSectionRole.REFERENCE -> when (discipline) {
        Discipline.MATHEMATICS, Discipline.PHYSICS, Discipline.CHEMISTRY,
        Discipline.ENGINEERING, Discipline.COMPUTER_SCIENCE -> Icons.Outlined.Functions
        Discipline.BIOLOGY, Discipline.ECONOMICS, Discipline.HUMANITIES -> Icons.Outlined.MenuBook
    }
    LessonSectionRole.CONDITIONS -> Icons.Outlined.Rule
    LessonSectionRole.COMPARISON -> Icons.Outlined.CompareArrows
    LessonSectionRole.PROCESS -> Icons.Outlined.Timeline
    LessonSectionRole.TRAPS -> Icons.Rounded.WarningAmber
    LessonSectionRole.TAKEAWAYS -> Icons.Outlined.Lightbulb
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseLessonOverlay(
    state: CourseGenerationFlowState.LessonReader,
    lessonChatMessages: List<LessonChatMessage> = emptyList(),
    isLessonChatStreaming: Boolean = false,
    lessonChatError: String? = null,
    checkpointStates: Map<String, LessonCheckpointAttemptState> = emptyMap(),
    activeExampleIntent: ExampleGenerationIntent? = null,
    exampleGenerationError: String? = null,
    recentMisconceptions: List<String> = emptyList(),
    onGenerateExample: (ExampleGenerationIntent) -> Unit = {},
    onClearExampleError: () -> Unit = {},
    onSelectCheckpointChoice: (questionId: String, choiceIndex: Int) -> Unit = { _, _ -> },
    onUpdateCheckpointText: (questionId: String, text: String) -> Unit = { _, _ -> },
    onToggleCheckpointHint: (questionId: String) -> Unit = {},
    onSubmitCheckpointAnswer: (LessonPracticeQuestion) -> Unit = {},
    onResetCheckpointAttempt: (questionId: String) -> Unit = {},
    onSendLessonChat: (String) -> Unit = {},
    onStopLessonChat: () -> Unit = {},
    onClearLessonChat: () -> Unit = {},
    onRetryLessonChat: () -> Unit = {},
    onBack: () -> Unit,
    onNavigateSkill: (delta: Int) -> Unit,
    onRetryLesson: () -> Unit,
    onRegenerateLesson: () -> Unit,
    onToggleMastery: (courseId: String, skillId: String) -> Unit,
    onSetMastery: (courseId: String, skillId: String, isMastered: Boolean) -> Unit = { courseId, skillId, _ ->
        onToggleMastery(courseId, skillId)
    },
    onPracticeSkill: (skillTitle: String, discipline: Discipline) -> Unit,
    onDrillSkill: (skillTitle: String, discipline: Discipline) -> Unit,
    onOpenPracticeQuiz: () -> Unit = {},
    isBookmarked: Boolean = false,
    onToggleBookmark: () -> Unit = {},
    ttsManager: CognivaTtsManager? = null,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences(READER_PREFS_NAME, Context.MODE_PRIVATE) }
    var fontScale by remember { mutableFloatStateOf(prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.9f, 1.25f)) }
    var showTextSizeMenu by remember { mutableStateOf(false) }
    var showTutorSheet by remember { mutableStateOf(false) }
    val ttsState by (ttsManager?.state ?: remember { MutableStateFlow(TtsPlaybackState()) }).collectAsStateWithLifecycle()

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
    var lastFlatIdx by remember { androidx.compose.runtime.mutableIntStateOf(flatIdx) }
    val isForwardLesson = flatIdx >= lastFlatIdx
    androidx.compose.runtime.SideEffect {
        if (flatIdx >= 0) lastFlatIdx = flatIdx
    }
    val hasPrev = flatIdx > 0
    val hasNext = flatIdx in 0 until flattened.lastIndex
    val isMastered = skill.id in course.masteredSkillIds

    val listState = rememberLazyListState()

    LaunchedEffect(skill.id) {
        listState.scrollToItem(0)
        showTutorSheet = false
    }

    // Smooth live reading progress inside the current lesson
    val rawReadProgress by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val total = layoutInfo.totalItemsCount
            if (total <= 1) 0f
            else {
                val visibleLast = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                if (visibleLast >= total - 1 && !listState.canScrollForward) 1f
                else {
                    val fraction = (listState.firstVisibleItemIndex.toFloat() / (total - 1).coerceAtLeast(1))
                    fraction.coerceIn(0f, 1f)
                }
            }
        }
    }
    val animatedReadProgress by animateFloatAsState(
        targetValue = rawReadProgress,
        animationSpec = tween(durationMillis = 180),
        label = "lesson_read_progress"
    )

    // Compute dynamic section list, examples, checkpoints, and exact LazyColumn jump indices
    val resolvedSections = remember(skill.id, skill.lesson) {
        skill.lesson?.resolvedSections().orEmpty()
    }
    val resolvedExamples = remember(skill.id, skill.lesson) {
        skill.lesson?.resolvedExamples().orEmpty()
    }
    val resolvedPracticeQuestions = remember(skill.id, skill.lesson) {
        skill.lesson?.resolvedPracticeQuestions().orEmpty()
    }
    val whyItMattersText = remember(skill.id, skill.lesson) {
        val l = skill.lesson ?: return@remember ""
        l.whyItMatters.ifBlank { l.summaryOverview }
    }
    val hasTakeawaysSection = remember(resolvedSections) {
        resolvedSections.any { it.role == LessonSectionRole.TAKEAWAYS }
    }
    val showSeparateTakeaways = remember(skill.id, skill.lesson, hasTakeawaysSection) {
        val l = skill.lesson ?: return@remember false
        l.quickTakeaways.isNotEmpty() && !hasTakeawaysSection
    }

    val failedCheckpointsCount = resolvedPracticeQuestions.count { q -> checkpointStates[q.id]?.evaluation?.isCorrect == false }
    val hintsUsedCount = resolvedPracticeQuestions.count { q -> checkpointStates[q.id]?.usedHint == true }
    val independentPassedCount = resolvedPracticeQuestions.count { q ->
        val st = checkpointStates[q.id]
        st?.evaluation?.isCorrect == true && !st.usedHint
    }
    val suggestedExampleIntent = remember(
        recentMisconceptions,
        failedCheckpointsCount,
        hintsUsedCount,
        independentPassedCount,
        resolvedPracticeQuestions.size,
        resolvedExamples
    ) {
        LessonAdaptiveSupport.suggestedExampleIntent(
            misconceptions = recentMisconceptions,
            failedCheckpointsCount = failedCheckpointsCount,
            hintsUsedCount = hintsUsedCount,
            independentPassedCount = independentPassedCount,
            totalCheckpointsCount = resolvedPracticeQuestions.size,
            existingExamples = resolvedExamples
        )
    }

    val jumpTargets = remember(
        skill.id,
        resolvedSections,
        whyItMattersText,
        skill.lesson?.prerequisites,
        resolvedExamples.size,
        showSeparateTakeaways,
        resolvedPracticeQuestions.size
    ) {
        val lesson = skill.lesson ?: return@remember emptyList<Pair<String, Int>>()
        buildList {
            // Item 0: Title, Item 1: Quick-jump chips row
            var cursor = 2
            if (whyItMattersText.isNotBlank()) cursor++
            if (lesson.prerequisites.isNotEmpty()) cursor++
            resolvedSections.forEach { sec ->
                add(compactJumpLabel(sec.title) to cursor)
                cursor++
            }
            add((if (resolvedExamples.size > 1) "Examples (${resolvedExamples.size})" else "Examples") to cursor)
            cursor++
            if (showSeparateTakeaways) {
                add("Takeaways" to cursor)
                cursor++
            }
            if (resolvedPracticeQuestions.isNotEmpty()) {
                add((if (resolvedPracticeQuestions.size > 1) "Checkpoints" else "Check") to cursor)
            }
        }
    }

    val saveFontScale: (Float) -> Unit = { value ->
        val clamped = value.coerceIn(0.9f, 1.25f)
        fontScale = clamped
        prefs.edit().putFloat(KEY_FONT_SCALE, clamped).apply()
    }

    val bodyLargeStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = (16f * fontScale).sp,
        lineHeight = (26.5f * fontScale).sp
    )
    val bodyMediumStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = (14.5f * fontScale).sp,
        lineHeight = (23.5f * fontScale).sp
    )

    Box(modifier = modifier.fillMaxSize()) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Minimal Borderless Editorial Header
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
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
                            MathFormattedText(
                                text = unit?.let { "Unit ${it.unitNumber}: ${it.title}" } ?: course.courseTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val readTimeSuffix = skill.lesson?.let { " · ${it.estimatedReadMinutes} min" }.orEmpty()
                            Text(
                                text = "Lesson ${(flatIdx + 1).coerceAtLeast(1)} of ${flattened.size.coerceAtLeast(1)}$readTimeSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (skill.lesson != null && !state.isLoadingLesson) {
                            if (ttsManager != null) {
                                IconButton(
                                    onClick = {
                                        val curLesson = skill.lesson ?: return@IconButton
                                        if (ttsState.isPlaying) {
                                            ttsManager.pause()
                                        } else if (ttsState.isPaused && ttsState.currentTrack != null) {
                                            ttsManager.resume()
                                        } else {
                                            val playlist = buildLessonTtsPlaylist(skill.name, curLesson, resolvedSections)
                                            ttsManager.playPlaylist(playlist)
                                        }
                                    },
                                    modifier = Modifier.testTag("lesson_header_tts_button")
                                ) {
                                    if (ttsState.isPlaying) {
                                        AnimatedWaveformIndicator(
                                            isPlaying = true,
                                            tint = ScholarCobalt,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.VolumeUp,
                                            contentDescription = "Listen to lesson",
                                            tint = if (ttsState.isPaused) ScholarCobalt else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = onToggleBookmark,
                                modifier = Modifier.testTag("lesson_bookmark_button")
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = if (isBookmarked) "Remove lesson bookmark" else "Bookmark lesson",
                                    tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showTutorSheet = true },
                                modifier = Modifier.testTag("lesson_header_ask_tutor_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = "Ask about this lesson",
                                    tint = ScholarCobalt
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showTextSizeMenu = true },
                                    modifier = Modifier.testTag("lesson_text_size_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FormatSize,
                                        contentDescription = "Adjust reading text size"
                                    )
                                }
                                DropdownMenu(
                                    expanded = showTextSizeMenu,
                                    onDismissRequest = { showTextSizeMenu = false }
                                ) {
                                    listOf(
                                        0.9f to "Compact",
                                        1.0f to "Default",
                                        1.12f to "Comfortable",
                                        1.25f to "Large"
                                    ).forEach { (scale, label) ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (fontScale == scale) "✓ $label" else label,
                                                    fontWeight = if (fontScale == scale) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                saveFontScale(scale)
                                                showTextSizeMenu = false
                                            }
                                        )
                                    }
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

                    // Live Reading Scroll Progress Bar
                    LinearProgressIndicator(
                        progress = {
                            if (skill.lesson != null && !state.isLoadingLesson) animatedReadProgress
                            else if (flattened.isNotEmpty()) (flatIdx + 1).toFloat() / flattened.size.toFloat()
                            else 0f
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = ScholarCobalt,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                    )
                }
            }

            // Main Open Editorial Reading Body with subtle directional page-turn transition
            AnimatedContent(
                targetState = skill.id,
                transitionSpec = { AcademicMotion.lessonSlideTransform(forward = isForwardLesson) },
                label = "lesson_page_transition",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { _ ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 700.dp),
                    contentPadding = PaddingValues(
                        horizontal = EditorialSpacing.ReaderHorizontalPadding,
                        vertical = EditorialSpacing.ReaderVerticalPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(EditorialSpacing.SectionGap)
                ) {
                    // Item 0: Lesson Title + Mastery Toggle
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.MenuBook,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = course.discipline.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { onToggleMastery(course.id, skill.id) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isMastered) {
                                        MaterialTheme.cognivaColors.verified.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("lesson_toggle_mastery_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isMastered) Icons.Default.CheckCircle else Icons.Outlined.CheckCircleOutline,
                                            contentDescription = null,
                                            tint = if (isMastered) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isMastered) "Mastered" else "Mark Mastered",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isMastered) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isMastered) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            MathFormattedText(
                                text = skill.name,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = StixTwoMathFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (24.5f * fontScale).sp,
                                    lineHeight = (32f * fontScale).sp,
                                    letterSpacing = (-0.2).sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    // Body states: Loading / Error / Loaded Editorial Lesson
                    when {
                        state.isLoadingLesson -> {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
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
                                                text = "Preparing textbook lesson…",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (skill.description.isNotBlank()) {
                                            MathFormattedText(
                                                text = skill.description,
                                                style = bodyMediumStyle,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "Tailoring lesson sections, applied examples, and a quick check for ${course.discipline.label}. Once ready, it stays cached offline.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        state.errorMessage != null && skill.lesson == null -> {
                            item {
                                EditorialAccentCallout(
                                    label = "COULDN'T LOAD LIVE LESSON",
                                    icon = Icons.Rounded.ErrorOutline,
                                    accentColor = MaterialTheme.cognivaColors.unavailable,
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                ) {
                                    Text(
                                        text = state.errorMessage,
                                        style = bodyMediumStyle,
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

                        skill.lesson != null -> {
                            val lesson: CourseSkillLesson = skill.lesson

                            // Item 1: Dynamic Section Quick-Jump Chips (borderless soft pills)
                            if (jumpTargets.isNotEmpty()) {
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        jumpTargets.forEach { (label, itemIdx) ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                                shape = RoundedCornerShape(999.dp),
                                                onClick = {
                                                    scope.launch {
                                                        listState.animateScrollToItem(itemIdx)
                                                    }
                                                },
                                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Why It Matters Callout (Theme-safe high contrast)
                            if (whyItMattersText.isNotBlank()) {
                                item {
                                    val accent = MaterialTheme.colorScheme.primary
                                    val bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    EditorialAccentCallout(
                                        label = "WHY IT MATTERS",
                                        icon = Icons.Outlined.Lightbulb,
                                        accentColor = accent,
                                        containerColor = bg
                                    ) {
                                        MathFormattedText(
                                            text = whyItMattersText,
                                            style = bodyMediumStyle.withEditorialLineHeight(1.6f).copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            // Prerequisites strip (only shown when AI returned real prerequisites)
                            if (lesson.prerequisites.isNotEmpty()) {
                                item {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Needs first:",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.align(Alignment.CenterVertically).padding(end = 2.dp)
                                        )
                                        lesson.prerequisites.forEach { prereq ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                MathFormattedText(
                                                    text = prereq,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Dynamically Ordered, Discipline-Adaptive Editorial Lesson Sections
                            resolvedSections.forEachIndexed { idx, section ->
                                val isSectionSpeaking = ttsState.activeHighlightId == "sec_${section.title}" && ttsState.isPlaying
                                item(key = "section_${skill.id}_${idx}_${section.title}") {
                                    StaggeredCardEntrance(index = idx) {
                                        DynamicSectionBlock(
                                            section = section,
                                            discipline = course.discipline,
                                            bodyLargeStyle = bodyLargeStyle,
                                            bodyMediumStyle = bodyMediumStyle,
                                            showTopDivider = idx > 0,
                                            isSpeaking = isSectionSpeaking,
                                            onSpeak = if (ttsManager != null) {
                                                {
                                                    ttsManager.playSingle(
                                                        TtsTrackItem(
                                                            id = "sec_${section.title}",
                                                            title = section.title,
                                                            subtitle = "Section ${idx + 1} of ${resolvedSections.size}",
                                                            rawContent = section.body
                                                        )
                                                    )
                                                }
                                            } else null
                                        )
                                    }
                                }
                            }

                            // Dynamic Typed Learning Examples (0..N) + Adaptive Difficulty Generator
                            item(key = "examples_block_${skill.id}") {
                                LessonExamplesBlock(
                                    skillId = skill.id,
                                    skillName = skill.name,
                                    discipline = course.discipline,
                                    examples = resolvedExamples,
                                    activeIntent = activeExampleIntent,
                                    suggestedIntent = suggestedExampleIntent,
                                    exampleError = exampleGenerationError,
                                    bodyMediumStyle = bodyMediumStyle,
                                    ttsManager = ttsManager,
                                    ttsState = ttsState,
                                    onGenerateExample = onGenerateExample,
                                    onClearError = onClearExampleError,
                                    onAskTutorAboutExample = { ex ->
                                        showTutorSheet = true
                                        if (!isLessonChatStreaming) {
                                            val label = ex.title.ifBlank { ex.typeLabel.ifBlank { "this example" } }
                                            onSendLessonChat(
                                                "Help me think through \"$label\" in this lesson using Socratic guidance before giving away the full answer."
                                            )
                                        }
                                    },
                                    onPracticeSimilar = { onPracticeSkill(skill.name, course.discipline) }
                                )
                            }

                            // Crisp Quick Takeaways Callout (only when not already included as a TAKEAWAYS section)
                            if (showSeparateTakeaways) {
                                item {
                                    val accent = MaterialTheme.colorScheme.primary
                                    val bg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    EditorialAccentCallout(
                                        label = "KEY TAKEAWAYS",
                                        icon = Icons.Outlined.Lightbulb,
                                        accentColor = accent,
                                        containerColor = bg
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            lesson.quickTakeaways.forEach { bullet ->
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    Text(
                                                        text = "•",
                                                        style = bodyMediumStyle.copy(fontWeight = FontWeight.Bold),
                                                        color = accent
                                                    )
                                                    MathFormattedText(
                                                        text = bullet,
                                                        style = bodyMediumStyle.withEditorialLineHeight(1.56f),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Progressive In-Lesson Checkpoints (MCQ, Numeric Input, Short Answer, Predict Outcome, Scenario)
                            if (resolvedPracticeQuestions.isNotEmpty()) {
                                item(key = "checkpoints_block_${skill.id}") {
                                    LessonPracticeCheckpointsBlock(
                                        courseId = course.id,
                                        skillId = skill.id,
                                        isMastered = isMastered,
                                        questions = resolvedPracticeQuestions,
                                        checkpointStates = checkpointStates,
                                        bodyMediumStyle = bodyMediumStyle,
                                        onSelectChoice = onSelectCheckpointChoice,
                                        onUpdateText = onUpdateCheckpointText,
                                        onToggleHint = onToggleCheckpointHint,
                                        onSubmitAnswer = onSubmitCheckpointAnswer,
                                        onResetAttempt = onResetCheckpointAttempt,
                                        onSetMastery = onSetMastery,
                                        onAskTutorAboutCheckpoint = { cp ->
                                            showTutorSheet = true
                                            if (!isLessonChatStreaming) {
                                                onSendLessonChat(
                                                    "I'm stuck on this checkpoint question: \"${cp.prompt.take(180)}\". Can you guide me Socratic-style without giving away the answer?"
                                                )
                                            }
                                        },
                                        onOpenPracticeQuiz = onOpenPracticeQuiz
                                    )
                                }
                            }

                            // Next Step Bridge: Ask Tutor (chat sheet) · Practice (solver) · Recall Drill
                            item {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    Text(
                                        text = "Questions or ready to apply this?",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    FilledTonalButton(
                                        onClick = { showTutorSheet = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("lesson_ask_tutor_button")
                                    ) {
                                        Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (lessonChatMessages.isNotEmpty()) {
                                                "Continue Lesson Chat (${lessonChatMessages.count { it.role == "user" }})"
                                            } else {
                                                "Ask About This Lesson"
                                            }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = { onPracticeSkill(skill.name, course.discipline) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("lesson_practice_skill_button")
                                        ) {
                                            Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Practice", maxLines = 1)
                                        }
                                        FilledTonalButton(
                                            onClick = onOpenPracticeQuiz,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("lesson_practice_quiz_button")
                                        ) {
                                            Icon(Icons.Outlined.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Practice Quiz", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            // Voice Narration Mini Player (floats smoothly above the bottom bar)
            if (ttsManager != null) {
                TtsMiniPlayerBar(
                    state = ttsState,
                    manager = ttsManager
                )
            }

            // Borderless Bottom Prev / Next Skill Bar
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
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
                            shape = RoundedCornerShape(12.dp),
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

        AnimatedVisibility(
            visible = showTutorSheet && skill.lesson != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(240)) { it / 3 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it / 3 },
            modifier = Modifier.fillMaxSize()
        ) {
            skill.lesson?.let { lesson ->
                val firstExLabel = resolvedExamples.firstOrNull()?.let { it.typeLabel.ifBlank { it.title } }.orEmpty()
                LessonTutorSheet(
                    skillName = skill.name,
                    courseTitle = course.courseTitle,
                    sectionTitles = resolvedSections.map { it.title },
                    exampleLabel = firstExLabel,
                    hasTakeaways = lesson.quickTakeaways.isNotEmpty() || hasTakeawaysSection,
                    messages = lessonChatMessages,
                    isStreaming = isLessonChatStreaming,
                    errorMessage = lessonChatError,
                    onSendMessage = onSendLessonChat,
                    onStopStreaming = onStopLessonChat,
                    onClearChat = onClearLessonChat,
                    onRetryLast = onRetryLessonChat,
                    onDismiss = { showTutorSheet = false }
                )
            }
        }
    }
}

@Composable
private fun DynamicSectionBlock(
    section: DynamicLessonSection,
    discipline: Discipline,
    bodyLargeStyle: androidx.compose.ui.text.TextStyle,
    bodyMediumStyle: androidx.compose.ui.text.TextStyle,
    showTopDivider: Boolean,
    isSpeaking: Boolean = false,
    onSpeak: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val icon = iconForSectionRole(section.role, discipline)
    val eyebrow = sectionEyebrow(section.role, discipline)

    val violetAccent = MaterialTheme.colorScheme.primary
    val cyanAccent = MaterialTheme.colorScheme.secondary
    val cobaltAccent = MaterialTheme.colorScheme.primary
    val trapAccent = MaterialTheme.cognivaColors.partial

    when (section.role) {
        LessonSectionRole.TRAPS -> {
            EditorialAccentCallout(
                label = section.title.uppercase(),
                icon = icon,
                accentColor = trapAccent,
                containerColor = MaterialTheme.cognivaColors.partialContainer.copy(alpha = if (isDark) 0.42f else 0.65f),
                isSpeaking = isSpeaking,
                onSpeak = onSpeak
            ) {
                AcademicMarkdownMathText(
                    text = section.body,
                    style = bodyMediumStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    accentColor = trapAccent
                )
            }
        }
        LessonSectionRole.TAKEAWAYS -> {
            EditorialAccentCallout(
                label = section.title.uppercase(),
                icon = icon,
                accentColor = cobaltAccent,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.38f else 0.45f),
                isSpeaking = isSpeaking,
                onSpeak = onSpeak
            ) {
                AcademicMarkdownMathText(
                    text = section.body,
                    style = bodyMediumStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    accentColor = cobaltAccent
                )
            }
        }
        LessonSectionRole.REFERENCE -> {
            OpenLessonSection(
                eyebrow = eyebrow,
                title = section.title,
                bodyReferenceStyle = bodyMediumStyle,
                accentColor = cyanAccent,
                showTopDivider = showTopDivider,
                isSpeaking = isSpeaking,
                onSpeak = onSpeak
            ) {
                AcademicMarkdownMathText(
                    text = section.body,
                    style = bodyMediumStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    accentColor = cyanAccent
                )
            }
        }
        LessonSectionRole.CONDITIONS -> {
            OpenLessonSection(
                eyebrow = eyebrow,
                title = section.title,
                bodyReferenceStyle = bodyMediumStyle,
                accentColor = violetAccent,
                showTopDivider = showTopDivider,
                isSpeaking = isSpeaking,
                onSpeak = onSpeak
            ) {
                AcademicMarkdownMathText(
                    text = section.body,
                    style = bodyMediumStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    accentColor = violetAccent
                )
            }
        }
        LessonSectionRole.COMPARISON -> {
            OpenLessonSection(
                eyebrow = eyebrow,
                title = section.title,
                bodyReferenceStyle = bodyMediumStyle,
                accentColor = cyanAccent,
                showTopDivider = showTopDivider,
                isSpeaking = isSpeaking,
                onSpeak = onSpeak
            ) {
                AcademicMarkdownMathText(
                    text = section.body,
                    style = bodyMediumStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    accentColor = cyanAccent
                )
            }
        }
        LessonSectionRole.PROCESS -> {
            OpenLessonSection(
                eyebrow = eyebrow,
                title = section.title,
                bodyReferenceStyle = bodyMediumStyle,
                accentColor = violetAccent,
                showTopDivider = showTopDivider,
                isSpeaking = isSpeaking,
                onSpeak = onSpeak
            ) {
                AcademicMarkdownMathText(
                    text = section.body,
                    style = bodyMediumStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    accentColor = violetAccent
                )
            }
        }
        LessonSectionRole.CONCEPT -> {
            OpenLessonSection(
                eyebrow = eyebrow,
                title = section.title,
                bodyReferenceStyle = bodyMediumStyle,
                accentColor = violetAccent,
                showTopDivider = showTopDivider,
                isSpeaking = isSpeaking,
                onSpeak = onSpeak
            ) {
                AcademicMarkdownMathText(
                    text = section.body,
                    style = bodyLargeStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    accentColor = violetAccent
                )
            }
        }
    }
}

/**
 * Open, borderless textbook section using an uppercase role eyebrow, bold headline,
 * and generous vertical breathing room matching published university courseware.
 */
@Composable
private fun OpenLessonSection(
    eyebrow: String,
    title: String,
    bodyReferenceStyle: androidx.compose.ui.text.TextStyle,
    accentColor: Color,
    showTopDivider: Boolean,
    isSpeaking: Boolean = false,
    onSpeak: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(EditorialSpacing.SectionInnerGap)
    ) {
        if (showTopDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = EditorialSpacing.EyebrowTracking
                    ),
                    color = accentColor
                )
                MathFormattedText(
                    text = title,
                    style = MaterialTheme.typography.titleLarge
                        .scaledRelativeTo(bodyReferenceStyle, lineHeightRatio = 1.35f)
                        .copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (onSpeak != null) {
                StepSpeakerButton(
                    isPlayingThis = isSpeaking,
                    onSpeak = onSpeak,
                    contentDescription = "Read $title aloud"
                )
            }
        }
        content()
    }
}

/**
 * Soft, borderless editorial callout distinguished by a clean left accent stripe and subtle tint.
 */
@Composable
internal fun EditorialAccentCallout(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    isSpeaking: Boolean = false,
    onSpeak: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
            .background(if (isSpeaking) containerColor.copy(alpha = 0.95f) else containerColor)
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .fillMaxHeight()
                .background(accentColor)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    horizontal = EditorialSpacing.CalloutPaddingH,
                    vertical = EditorialSpacing.CalloutPaddingV
                ),
            verticalArrangement = Arrangement.spacedBy(EditorialSpacing.CalloutInnerGap)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        letterSpacing = EditorialSpacing.SubtleEyebrowTracking
                    )
                }
                if (onSpeak != null) {
                    StepSpeakerButton(
                        isPlayingThis = isSpeaking,
                        onSpeak = onSpeak,
                        contentDescription = "Read $label aloud"
                    )
                }
            }
            content()
        }
    }
}

internal fun buildLessonTtsPlaylist(
    skillName: String,
    lesson: CourseSkillLesson,
    resolvedSections: List<DynamicLessonSection>
): List<TtsTrackItem> {
    val list = mutableListOf<TtsTrackItem>()
    val intro = lesson.whyItMatters.ifBlank { lesson.summaryOverview }
    if (intro.isNotBlank()) {
        list.add(
            TtsTrackItem(
                id = "lesson_intro",
                title = "Overview · $skillName",
                subtitle = "Lesson Introduction",
                rawContent = intro
            )
        )
    }
    resolvedSections.forEachIndexed { idx, sec ->
        list.add(
            TtsTrackItem(
                id = "sec_${sec.title}",
                title = sec.title,
                subtitle = "Section ${idx + 1} of ${resolvedSections.size}",
                rawContent = sec.body
            )
        )
    }
    lesson.resolvedExamples().forEachIndexed { idx, ex ->
        val exTitle = ex.title.ifBlank { ex.typeLabel.ifBlank { "Example ${idx + 1}" } }
        if (ex.steps.isNotEmpty()) {
            ex.steps.forEach { step ->
                val stepBody = (step.equationsLatex.joinToString("\n") + "\n" + step.explanation).trim()
                list.add(
                    TtsTrackItem(
                        id = "sol_step_${ex.id}_${step.stepNumber}",
                        title = "Step ${step.stepNumber}: ${step.title.ifBlank { "Solution" }}",
                        subtitle = exTitle,
                        rawContent = stepBody
                    )
                )
            }
        } else if (ex.solutionSummary.isNotBlank() || ex.contextOrPrompt.isNotBlank()) {
            list.add(
                TtsTrackItem(
                    id = "lesson_example_${ex.id}",
                    title = exTitle,
                    subtitle = ex.typeLabel.ifBlank { "Learning Example" },
                    rawContent = (ex.contextOrPrompt + "\n\n" + ex.solutionSummary).trim()
                )
            )
        }
    }
    if (lesson.quickTakeaways.isNotEmpty()) {
        list.add(
            TtsTrackItem(
                id = "lesson_takeaways",
                title = "Key Takeaways",
                subtitle = "Core Summary",
                rawContent = lesson.quickTakeaways.joinToString(". ")
            )
        )
    }
    val firstCp = lesson.resolvedPracticeQuestions().firstOrNull()
    if (firstCp != null && firstCp.prompt.isNotBlank()) {
        list.add(
            TtsTrackItem(
                id = "lesson_quickcheck",
                title = "Checkpoint Question",
                subtitle = firstCp.difficultyLabel.ifBlank { "Comprehension" },
                rawContent = firstCp.prompt
            )
        )
    }
    return list
}
