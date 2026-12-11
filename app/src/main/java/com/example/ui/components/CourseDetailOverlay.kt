package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.defaultMinSize
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.FlashcardRecallStatus
import com.example.domain.model.Discipline
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.StixTwoMathFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseDetailOverlay(
    course: CognivaCourse,
    onBack: () -> Unit,
    onContinueLearning: (CognivaCourse) -> Unit,
    onReadLesson: (unitIndex: Int, skillIndex: Int) -> Unit,
    onOpenUnitFlashcards: (unitIndex: Int) -> Unit,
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
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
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

            // Scrollable Content
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp)
            ) {
                // Course Mastery Summary Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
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
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = "${(progressPct * 100).toInt()}% Mastered",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (progressPct >= 1f) StatusVerifiedGreen else MaterialTheme.colorScheme.primary
                                )
                            }

                            LinearProgressIndicator(
                                progress = { progressPct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )

                            val cachedLessonsCount = course.units.sumOf { unit -> unit.skills.count { it.lesson != null } }
                            Text(
                                text = "$masteredSkillsCount of $totalSkillsCount bite-sized skills mastered across ${course.units.size} units" +
                                    if (cachedLessonsCount > 0) " · $cachedLessonsCount lessons saved offline." else ".",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )

                            Button(
                                onClick = { onContinueLearning(course) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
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

                // Units & Skills
                itemsIndexed(course.units) { uIdx, unit ->
                    val unitSkills = unit.skills
                    val unitMastered = unitSkills.count { it.id in course.masteredSkillIds }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("course_unit_card_$uIdx"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Unit Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MathFormattedText(
                                    text = "Unit ${unit.unitNumber}: ${unit.title}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )

                                Surface(
                                    color = if (unitMastered == unitSkills.size && unitSkills.isNotEmpty()) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = "$unitMastered/${unitSkills.size} Mastered",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            val unitFlashcards = unit.flashcards
                            val masteredFlashcards = unitFlashcards.count { it.recallStatus == FlashcardRecallStatus.MASTERED }
                            FilledTonalButton(
                                onClick = { onOpenUnitFlashcards(uIdx) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("unit_flashcards_button_$uIdx")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Style,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (unitFlashcards.isEmpty()) {
                                        "Module Flashcards · Active Recall"
                                    } else {
                                        "Module Flashcards · $masteredFlashcards/${unitFlashcards.size} Mastered"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                            // Unit Skills
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                unit.skills.forEachIndexed { sIdx, skill ->
                                    val isMastered = skill.id in course.masteredSkillIds
                                    val hasCachedLesson = skill.lesson != null

                                    Card(
                                        onClick = { onReadLesson(uIdx, sIdx) },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isMastered) {
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                                            } else {
                                                MaterialTheme.colorScheme.surface
                                            }
                                        ),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isMastered) StatusVerifiedGreen.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("course_skill_card_${skill.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.Top,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                IconButton(
                                                    onClick = {
                                                        onToggleSkillMastery(course.id, skill.id)
                                                    },
                                                    modifier = Modifier.size(32.dp).testTag("toggle_mastery_${skill.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = if (isMastered) Icons.Default.CheckCircle else Icons.Outlined.CheckCircleOutline,
                                                        contentDescription = if (isMastered) "Marked Mastered" else "Mark as Mastered",
                                                        tint = if (isMastered) StatusVerifiedGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }

                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        MathFormattedText(
                                                            text = skill.name,
                                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        if (hasCachedLesson) {
                                                            Surface(
                                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                                                shape = RoundedCornerShape(6.dp)
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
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
                                                    }
                                                    if (skill.description.isNotBlank()) {
                                                        MathFormattedText(
                                                            text = skill.description,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    skill.formulaSnippet?.let { formula ->
                                                        val normalizedFormula = if (
                                                            formula.contains("\\") &&
                                                            !formula.contains("$") &&
                                                            !formula.contains("\\(") &&
                                                            !formula.contains("\\[")
                                                        ) {
                                                            "\$$formula\$"
                                                        } else {
                                                            formula
                                                        }
                                                        Surface(
                                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                                                            shape = RoundedCornerShape(10.dp),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Column(
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                                            ) {
                                                                Text(
                                                                    text = "Governing Principle",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.primary,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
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
                                            }

                                            // Action Buttons: Read Lesson + Practice + Recall Drill
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Button(
                                                    onClick = { onReadLesson(uIdx, sIdx) },
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.testTag("read_lesson_${skill.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.MenuBook,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = if (hasCachedLesson) "Read Lesson" else "Learn",
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }

                                                FilledTonalButton(
                                                    onClick = {
                                                        onPracticeSkill(skill.name, course.discipline)
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.testTag("practice_skill_${skill.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Psychology,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Practice", style = MaterialTheme.typography.labelSmall)
                                                }

                                                OutlinedButton(
                                                    onClick = {
                                                        onDrillSkill(skill.name, null, course.discipline)
                                                    },
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.testTag("drill_skill_${skill.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Quiz,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Recall Drill", style = MaterialTheme.typography.labelSmall)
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
