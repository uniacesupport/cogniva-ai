package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.FlashcardRecallStatus
import com.example.domain.model.Discipline
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.cognivaColors
import com.example.ui.theme.StixTwoMathFontFamily

@Composable
fun CourseDetailOverlay(
    course: CognivaCourse,
    onBack: () -> Unit,
    onContinueLearning: (CognivaCourse) -> Unit,
    onReadLesson: (unitIndex: Int, skillIndex: Int) -> Unit,
    onOpenUnitFlashcards: (unitIndex: Int) -> Unit,
    onOpenUnitPracticeQuiz: (unitIndex: Int) -> Unit = {},
    onToggleSkillMastery: (courseId: String, skillId: String) -> Unit,
    onPracticeSkill: (skillTitle: String, discipline: Discipline) -> Unit,
    onDrillSkill: (skillTitle: String, kcId: String?, discipline: Discipline) -> Unit,
    onViewKnowledgeComponent: (kcId: String) -> Unit,
    onDeleteCourse: (courseId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onBack()
    }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    val collapsedUnits = remember(course.id) { mutableStateMapOf<String, Boolean>() }

    val totalSkillsCount = course.totalSkills
    val masteredSkillsCount = course.masteredSkillsCount
    val progressPct = course.progressFraction

    Surface(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top App Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("course_detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                        Column {
                            Text(
                                text = course.courseTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = StixTwoMathFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = course.discipline.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                                Text(
                                    text = "${course.units.size} units · $totalSkillsCount skills",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { showDeleteConfirmDialog = true },
                        modifier = Modifier.testTag("delete_course_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete Course",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Open Editorial Syllabus Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 700.dp),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
                ) {
                    // Course Mastery Summary (open tinted header block with no harsh border)
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "COURSE MASTERY",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        letterSpacing = 0.9.sp
                                    )
                                    Text(
                                        text = "${(progressPct * 100).toInt()}% Mastered",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (progressPct >= 1f) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.primary
                                    )
                                }

                                LinearProgressIndicator(
                                    progress = { progressPct },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = if (progressPct >= 1f) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    strokeCap = StrokeCap.Round
                                )

                                val cachedLessonsCount = course.units.sumOf { unit -> unit.skills.count { it.lesson != null } }
                                Text(
                                    text = "$masteredSkillsCount of $totalSkillsCount skills mastered across ${course.units.size} units" +
                                        if (cachedLessonsCount > 0) " · $cachedLessonsCount saved offline." else ".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )

                                Button(
                                    onClick = { onContinueLearning(course) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("continue_learning_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MenuBook,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (masteredSkillsCount == 0 && cachedLessonsCount == 0) {
                                            "Start Reading Lesson 1"
                                        } else {
                                            "Continue Reading & Learning"
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Open Borderless Units & Flat Syllabus Skill Rows
                    itemsIndexed(course.units, key = { _, unit -> unit.id }) { uIdx, unit ->
                        val unitSkills = unit.skills
                        val unitMastered = unitSkills.count { it.id in course.masteredSkillIds }
                        val unitComplete = unitSkills.isNotEmpty() && unitMastered == unitSkills.size
                        val unitProgress = if (unitSkills.isEmpty()) 0f else unitMastered.toFloat() / unitSkills.size.toFloat()
                        val isCollapsed = collapsedUnits[unit.id] == true
                        val unitFlashcards = unit.flashcards
                        val masteredFlashcards = unitFlashcards.count { it.recallStatus == FlashcardRecallStatus.MASTERED }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp)
                                .testTag("course_unit_card_$uIdx")
                        ) {
                            // Unit Header Row (collapsible, borderless)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { collapsedUnits[unit.id] = !isCollapsed }
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    MathFormattedText(
                                        text = "Unit ${unit.unitNumber}: ${unit.title}",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "$unitMastered/${unitSkills.size} mastered",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (unitComplete) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        LinearProgressIndicator(
                                            progress = { unitProgress },
                                            modifier = Modifier
                                                .width(64.dp)
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(999.dp)),
                                            color = if (unitComplete) MaterialTheme.cognivaColors.verified else ScholarCobalt,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                            strokeCap = StrokeCap.Round
                                        )
                                    }
                                }

                                Icon(
                                    imageVector = if (isCollapsed) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                                    contentDescription = if (isCollapsed) "Expand unit" else "Collapse unit",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Compact Unit Review Pills: Flashcards + Practice Quiz
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = { onOpenUnitFlashcards(uIdx) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 36.dp)
                                        .testTag("unit_flashcards_button_$uIdx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Style,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (unitFlashcards.isEmpty()) {
                                                "Flashcards"
                                            } else {
                                                "Flashcards · $masteredFlashcards/${unitFlashcards.size}"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { onOpenUnitPracticeQuiz(uIdx) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 36.dp)
                                        .testTag("unit_practice_quiz_button_$uIdx")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Quiz,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Practice Quiz",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = !isCollapsed,
                                enter = fadeIn(tween(180)) + expandVertically(tween(240, easing = FastOutSlowInEasing)),
                                exit = fadeOut(tween(140)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )

                                    unitSkills.forEachIndexed { sIdx, skill ->
                                        val isMastered = skill.id in course.masteredSkillIds
                                        SyllabusSkillRow(
                                            skill = skill,
                                            isMastered = isMastered,
                                            onReadLesson = { onReadLesson(uIdx, sIdx) },
                                            onToggleMastery = { onToggleSkillMastery(course.id, skill.id) },
                                            onPractice = { onPracticeSkill(skill.name, course.discipline) },
                                            onDrill = { onDrillSkill(skill.name, null, course.discipline) }
                                        )
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                alpha = if (sIdx == unitSkills.lastIndex) 0.55f else 0.35f
                                            ),
                                            modifier = Modifier.padding(
                                                start = if (sIdx == unitSkills.lastIndex) 0.dp else 56.dp,
                                                end = if (sIdx == unitSkills.lastIndex) 0.dp else 16.dp
                                            )
                                        )
                                    }
                                }
                            }

                            if (isCollapsed) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = {
                Text(text = "Delete Course?")
            },
            text = {
                Text(text = "Are you sure you want to remove \"${course.courseTitle}\"? The atomic Knowledge Components will remain in your Knowledge Base.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteCourse(course.id)
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SyllabusSkillRow(
    skill: CourseCurriculumSkill,
    isMastered: Boolean,
    onReadLesson: () -> Unit,
    onToggleMastery: () -> Unit,
    onPractice: () -> Unit,
    onDrill: () -> Unit
) {
    val hasCachedLesson = skill.lesson != null
    val cleanFormula = skill.formulaSnippet
        ?.trim()
        ?.takeIf { it.isNotEmpty() && !it.equals("N/A", ignoreCase = true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onReadLesson)
            .padding(top = 12.dp)
            .testTag("course_skill_card_${skill.id}")
    ) {
        // Primary Content Row: Mastery toggle + Title + Read-time badge + Description + Inline Formula
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.Top
        ) {
            IconButton(
                onClick = onToggleMastery,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("toggle_mastery_${skill.id}")
            ) {
                Icon(
                    imageVector = if (isMastered) Icons.Default.CheckCircle else Icons.Outlined.CheckCircleOutline,
                    contentDescription = if (isMastered) "Marked Mastered" else "Mark as Mastered",
                    tint = if (isMastered) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MathFormattedText(
                        text = skill.name,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 21.sp
                        ),
                        color = if (isMastered) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (hasCachedLesson) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OfflinePin,
                                contentDescription = "Saved offline",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "${skill.lesson?.estimatedReadMinutes ?: 4}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                if (skill.description.isNotBlank()) {
                    MathFormattedText(
                        text = skill.description,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Compact inline formula preview with subtle left accent (only when skill actually has a formula)
                if (cleanFormula != null) {
                    val normalizedFormula = if (
                        cleanFormula.contains("\\") &&
                        !cleanFormula.contains("$") &&
                        !cleanFormula.contains("\\(") &&
                        !cleanFormula.contains("\\[")
                    ) {
                        "\$$cleanFormula\$"
                    } else {
                        cleanFormula
                    }
                    Row(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(ScholarCobalt.copy(alpha = 0.55f))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        MathFormattedText(
                            text = normalizedFormula,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = StixTwoMathFontFamily,
                                lineHeight = 20.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Single Unified Action Strip: Read Lesson | Practice | Recall Drill (never wraps)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkillInlineAction(
                label = if (hasCachedLesson) "Read Lesson" else "Learn",
                icon = Icons.Outlined.MenuBook,
                tint = ScholarCobalt,
                isPrimary = true,
                onClick = onReadLesson,
                modifier = Modifier
                    .weight(1.12f)
                    .testTag("read_lesson_${skill.id}")
            )
            ActionVerticalSeparator()
            SkillInlineAction(
                label = "Practice",
                icon = Icons.Outlined.Psychology,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                isPrimary = false,
                onClick = onPractice,
                modifier = Modifier
                    .weight(0.88f)
                    .testTag("practice_skill_${skill.id}")
            )
            ActionVerticalSeparator()
            SkillInlineAction(
                label = "Recall Drill",
                icon = Icons.Outlined.Quiz,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                isPrimary = false,
                onClick = onDrill,
                modifier = Modifier
                    .weight(1.0f)
                    .testTag("drill_skill_${skill.id}")
            )
        }
    }
}

@Composable
private fun ActionVerticalSeparator() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(16.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    )
}

@Composable
private fun SkillInlineAction(
    label: String,
    icon: ImageVector,
    tint: Color,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.Medium
            ),
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
