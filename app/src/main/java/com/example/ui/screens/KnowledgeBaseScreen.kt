package com.example.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.foundation.shape.CircleShape
import com.example.R
import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.domain.ai.CognivaCourse
import com.example.domain.model.Discipline
import com.example.ui.components.MathFormattedText
import com.example.ui.components.ProfileAvatarButton
import com.example.ui.components.SmartMathContent
import com.example.ui.components.hasDisplayMath
import com.example.ui.components.rememberInteractiveCardMotion
import com.example.ui.components.subtlePressScale
import com.example.ui.theme.OxfordNavy
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.StatusPartialAmber
import com.example.ui.theme.StatusPartialContainer
import com.example.ui.theme.StatusVerifiedContainer
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.StixTwoMathFontFamily

@Composable
fun KnowledgeBaseScreen(
    knowledgeComponents: List<KnowledgeComponentEntity>,
    courses: List<CognivaCourse> = emptyList(),
    aiAvailable: Boolean,
    isExtracting: Boolean,
    isGeneratingSimilar: Boolean = false,
    userDisplayName: String,
    userPhotoUrl: String?,
    defaultUniversity: String,
    defaultFaculty: String,
    onOpenProfile: () -> Unit,
    onOpenDirectoryClick: () -> Unit = {},
    onCreateCourseClick: () -> Unit = {},
    onOpenCourseClick: (CognivaCourse) -> Unit = {},
    onAddCustomEntry: (
        university: String?,
        faculty: String?,
        course: String,
        discipline: Discipline,
        topic: String,
        conceptName: String,
        definition: String,
        formula: String,
        applicableConditions: String,
        sourceReference: String
    ) -> Unit,
    onExtractFromNotes: (
        context: Context,
        noteText: String,
        imageUriString: String?,
        discipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String,
        sourceReference: String,
        onComplete: (Boolean) -> Unit
    ) -> Unit,
    onDeleteConcept: (String) -> Unit,
    onPracticeConcept: (KnowledgeComponentEntity) -> Unit,
    onTryTransferConcept: (KnowledgeComponentEntity, onComplete: () -> Unit) -> Unit = { _, onComplete -> onComplete() },
    onStartConceptDrill: (KnowledgeComponentEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedDiscipline by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedSourceFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var inspectedKc by remember { mutableStateOf<KnowledgeComponentEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(knowledgeComponents, searchQuery, selectedDiscipline, selectedSourceFilter) {
        knowledgeComponents.filter { kc ->
            val matchesDisc = selectedDiscipline == null || kc.discipline == selectedDiscipline
            val matchesSource = selectedSourceFilter == null || kc.provenanceType == selectedSourceFilter
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                kc.conceptName.contains(q, ignoreCase = true) ||
                kc.topic.contains(q, ignoreCase = true) ||
                kc.course.contains(q, ignoreCase = true) ||
                kc.keywords.contains(q, ignoreCase = true) ||
                kc.definition.contains(q, ignoreCase = true)
            matchesDisc && matchesSource && matchesQuery
        }
    }

    if (inspectedKc != null) {
        KnowledgeDetailDialog(
            kc = inspectedKc!!,
            aiAvailable = aiAvailable,
            isGeneratingSimilar = isGeneratingSimilar,
            onDismiss = { if (!isGeneratingSimilar) inspectedKc = null },
            onDelete = {
                val id = inspectedKc!!.id
                inspectedKc = null
                onDeleteConcept(id)
            },
            onPractice = {
                val target = inspectedKc!!
                inspectedKc = null
                onPracticeConcept(target)
            },
            onTryTransfer = {
                val target = inspectedKc!!
                onTryTransferConcept(target) {
                    inspectedKc = null
                }
            },
            onStartDrill = {
                val target = inspectedKc!!
                inspectedKc = null
                onStartConceptDrill(target)
            }
        )
    }

    if (showAddDialog) {
        AddKnowledgeDialog(
            aiAvailable = aiAvailable,
            isExtracting = isExtracting,
            defaultUniversity = defaultUniversity,
            defaultFaculty = defaultFaculty,
            onDismiss = { if (!isExtracting) showAddDialog = false },
            onSaveManual = { uni, fac, course, disc, topic, name, def, form, cond, src ->
                onAddCustomEntry(uni, fac, course, disc, topic, name, def, form, cond, src)
                showAddDialog = false
            },
            onExtractAi = { ctx, text, imgUri, disc, uni, fac, course, src ->
                onExtractFromNotes(ctx, text, imgUri, disc, uni, fac, course, src) { ok ->
                    if (ok) showAddDialog = false
                }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_knowledge_atlas_1796727805185),
                            contentDescription = "Personal Knowledge Base illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(OxfordNavy.copy(alpha = 0.50f), OxfordNavy.copy(alpha = 0.92f))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "PERSONAL KNOWLEDGE BASE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFF0B254)
                                )
                                ProfileAvatarButton(
                                    displayName = userDisplayName,
                                    photoUrl = userPhotoUrl,
                                    onDarkSurface = true,
                                    onClick = onOpenProfile
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Your Study Concepts & Notes",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Text(
                                text = "Automatically distilled from completed sessions and extracted from your lecture notes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (courses.isNotEmpty()) "MY COURSES · ${courses.size}" else "MY COURSES",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.sp
                        )
                        if (courses.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable(onClick = onOpenDirectoryClick)
                                        .testTag("open_directory_text_button")
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.MenuBook,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = "Directory",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable(onClick = onCreateCourseClick)
                                        .testTag("create_course_text_button")
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Text(
                                                text = "New",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (courses.isEmpty()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("empty_courses_card"),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.School,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Start a Course",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Turn a syllabus or course code into structured units & skills, or explore the directory.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = onCreateCourseClick,
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("create_course_text_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Create Course",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = onOpenDirectoryClick,
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("open_directory_text_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.MenuBook,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Directory",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(
                                modifier = Modifier
                                    .width(140.dp)
                                    .height(130.dp)
                                    .clickable(onClick = onCreateCourseClick)
                                    .testTag("create_course_carousel_tile"),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "+ New Course",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }

                            courses.forEach { course ->
                                val totalSkills = course.totalSkills
                                val masteredSkills = course.masteredSkillsCount
                                val pct = (course.progressFraction * 100).toInt()
                                val courseInteraction = remember { MutableInteractionSource() }
                                val courseMotion = rememberInteractiveCardMotion(
                                    interactionSource = courseInteraction,
                                    restElevation = 1.dp,
                                    hoveredElevation = 4.dp,
                                    pressedElevation = 6.dp,
                                    pressedScale = 0.975f
                                )

                                Card(
                                    onClick = { onOpenCourseClick(course) },
                                    interactionSource = courseInteraction,
                                    modifier = Modifier
                                        .width(220.dp)
                                        .height(130.dp)
                                        .subtlePressScale(courseMotion.scale)
                                        .testTag("course_card_${course.id}"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = courseMotion.elevation),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = course.discipline.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = course.courseTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${course.units.size}u · ${totalSkills}s",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = "$pct% Mastered",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (pct == 100) StatusVerifiedGreen else MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            LinearProgressIndicator(
                                                progress = { course.progressFraction },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp),
                                                color = if (pct == 100) StatusVerifiedGreen else MaterialTheme.colorScheme.primary,
                                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (knowledgeComponents.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        label = { Text("Search your concepts, formulas, or courses") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .testTag("knowledge_search_input")
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedSourceFilter == "LEARNED_IN_SESSION",
                            onClick = {
                                selectedSourceFilter = if (selectedSourceFilter == "LEARNED_IN_SESSION") {
                                    null
                                } else {
                                    "LEARNED_IN_SESSION"
                                }
                            },
                            label = { Text("From Sessions") },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                        FilterChip(
                            selected = selectedSourceFilter == "EXTRACTED_FROM_NOTE",
                            onClick = {
                                selectedSourceFilter = if (selectedSourceFilter == "EXTRACTED_FROM_NOTE") {
                                    null
                                } else {
                                    "EXTRACTED_FROM_NOTE"
                                }
                            },
                            label = { Text("From Notes") },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                        FilterChip(
                            selected = selectedSourceFilter == "COURSE_CURRICULUM",
                            onClick = {
                                selectedSourceFilter = if (selectedSourceFilter == "COURSE_CURRICULUM") {
                                    null
                                } else {
                                    "COURSE_CURRICULUM"
                                }
                            },
                            label = { Text("From Courses") },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        )
                        val disciplines = knowledgeComponents.map { it.discipline }.distinct()
                        disciplines.forEach { disc ->
                            FilterChip(
                                selected = selectedDiscipline == disc,
                                onClick = {
                                    selectedDiscipline = if (selectedDiscipline == disc) null else disc
                                },
                                label = { Text(disc) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            }

            if (knowledgeComponents.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "No concepts saved yet",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Finish a guided tutoring session to save the core concept automatically, or tap Add Concept to extract structured study notes from your lecture photos or text.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { showAddDialog = true },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("empty_add_knowledge_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Concept or Extract Note")
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = "No matching concepts found for your current search or filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { kc ->
                    val kcInteraction = remember { MutableInteractionSource() }
                    val kcMotion = rememberInteractiveCardMotion(
                        interactionSource = kcInteraction,
                        restElevation = 0.dp,
                        hoveredElevation = 3.dp,
                        pressedElevation = 6.dp,
                        pressedScale = 0.985f
                    )
                    Card(
                        onClick = { inspectedKc = kc },
                        interactionSource = kcInteraction,
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = kcMotion.elevation),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .subtlePressScale(kcMotion.scale)
                            .padding(horizontal = 16.dp)
                            .testTag("kc_card_${kc.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${kc.discipline} · ${kc.course}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                KnowledgeSourceBadge(provenanceType = kc.provenanceType)
                            }

                            MathFormattedText(
                                text = kc.conceptName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            MathFormattedText(
                                text = "${kc.topic} → ${kc.subtopic}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (kc.formula.isNotBlank() && kc.formula != "N/A") {
                                val formulaHasDisplayMath = remember(kc.formula) { hasDisplayMath(kc.formula) }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateContentSize(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                                ) {
                                    MathFormattedText(
                                        text = kc.formula,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = StixTwoMathFontFamily,
                                            lineHeight = 20.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = if (formulaHasDisplayMath) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Source: ${kc.sourceReference}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_knowledge_fab")
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Add course concept")
        }
    }
}

private data class SourceBadgeStyle(
    val label: String,
    val containerColor: androidx.compose.ui.graphics.Color,
    val contentColor: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
private fun KnowledgeSourceBadge(provenanceType: String) {
    val badge = when (provenanceType) {
        "LEARNED_IN_SESSION" -> SourceBadgeStyle(
            label = "Learned in Session",
            containerColor = StatusVerifiedContainer,
            contentColor = StatusVerifiedGreen,
            icon = Icons.Outlined.Psychology
        )
        "EXTRACTED_FROM_NOTE" -> SourceBadgeStyle(
            label = "From Note",
            containerColor = ScholarCobalt.copy(alpha = 0.14f),
            contentColor = ScholarCobalt,
            icon = Icons.Outlined.Description
        )
        "COURSE_CURRICULUM" -> SourceBadgeStyle(
            label = "Course Skill",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = Icons.Outlined.School
        )
        else -> SourceBadgeStyle(
            label = "Custom Entry",
            containerColor = StatusPartialContainer,
            contentColor = StatusPartialAmber,
            icon = Icons.Outlined.EditNote
        )
    }
    Surface(
        color = badge.containerColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = badge.icon,
                contentDescription = null,
                tint = badge.contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = badge.label,
                style = MaterialTheme.typography.labelSmall,
                color = badge.contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun KnowledgeDetailDialog(
    kc: KnowledgeComponentEntity,
    aiAvailable: Boolean,
    isGeneratingSimilar: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onPractice: () -> Unit,
    onTryTransfer: () -> Unit,
    onStartDrill: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KnowledgeSourceBadge(provenanceType = kc.provenanceType)
                    TextButton(
                        onClick = onDelete,
                        enabled = !isGeneratingSimilar,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete concept", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
                MathFormattedText(
                    text = kc.conceptName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = listOfNotNull(
                        kc.university,
                        kc.faculty,
                        kc.course,
                        kc.topic
                    ).joinToString(" → "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailSection("Definition", kc.definition)
                DetailSection("Formula & Notation", "${kc.formula}\n\n${kc.symbolDefinitions}", mathTypography = true)
                DetailSection("Applicable Conditions", kc.applicableConditions)
                DetailSection("Conceptual Explanation", kc.conceptualExplanation)
                DetailSection("Step-by-Step Method", kc.problemSolvingTechniques)
                DetailSection("Worked Example", kc.workedExample)
                DetailSection("Common Misconceptions", kc.commonMisconceptions)
                DetailSection("Source", kc.sourceReference)

                if (aiAvailable) {
                    Button(
                        onClick = onStartDrill,
                        enabled = !isGeneratingSimilar,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("kb_recall_drill_button")
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Active Recall Drill")
                    }

                    OutlinedButton(
                        onClick = onTryTransfer,
                        enabled = !isGeneratingSimilar,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("kb_try_transfer_button")
                    ) {
                        if (isGeneratingSimilar) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Generating problem & step plan…")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generate Fresh Similar Problem")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onPractice,
                enabled = !isGeneratingSimilar,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Practice Worked Example")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isGeneratingSimilar) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun DetailSection(title: String, body: String, mathTypography: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        SmartMathContent(
            text = body,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (mathTypography) StixTwoMathFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
                lineHeight = 19.sp
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        HorizontalDivider(modifier = Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun AddKnowledgeDialog(
    aiAvailable: Boolean,
    isExtracting: Boolean,
    defaultUniversity: String,
    defaultFaculty: String,
    onDismiss: () -> Unit,
    onSaveManual: (
        university: String?,
        faculty: String?,
        course: String,
        discipline: Discipline,
        topic: String,
        conceptName: String,
        definition: String,
        formula: String,
        applicableConditions: String,
        sourceReference: String
    ) -> Unit,
    onExtractAi: (
        context: Context,
        noteText: String,
        imageUriString: String?,
        discipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String,
        sourceReference: String
    ) -> Unit
) {
    val context = LocalContext.current
    var useAiExtract by rememberSaveable { mutableStateOf(aiAvailable) }

    var university by remember { mutableStateOf(defaultUniversity) }
    var faculty by remember { mutableStateOf(defaultFaculty) }
    var course by remember { mutableStateOf("") }
    var discipline by remember { mutableStateOf(Discipline.MATHEMATICS) }
    var source by remember { mutableStateOf("") }

    // AI note extraction inputs
    var noteText by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

    // Manual fields
    var topic by remember { mutableStateOf("") }
    var conceptName by remember { mutableStateOf("") }
    var definition by remember { mutableStateOf("") }
    var formula by remember { mutableStateOf("") }
    var conditions by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedImageUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Study Concept") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (aiAvailable) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = useAiExtract,
                            onClick = { if (!isExtracting) useAiExtract = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            enabled = !isExtracting
                        ) {
                            Text("Extract Note")
                        }
                        SegmentedButton(
                            selected = !useAiExtract,
                            onClick = { if (!isExtracting) useAiExtract = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            enabled = !isExtracting
                        ) {
                            Text("Manual")
                        }
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Discipline.entries.forEach { d ->
                        FilterChip(
                            selected = discipline == d,
                            onClick = { discipline = d },
                            label = { Text(d.label) }
                        )
                    }
                }

                if (useAiExtract && aiAvailable) {
                    Text(
                        text = "Paste lecture notes or attach a photo of your textbook/notebook. Cogniva will extract a structured concept card automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Lecture notes or theorem text") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isExtracting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (selectedImageUri != null) "Change Note Photo" else "Attach Lecture Note Photo")
                    }
                    if (selectedImageUri != null) {
                        AsyncImage(
                            model = selectedImageUri,
                            contentDescription = "Attached lecture note photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    OutlinedTextField(value = course, onValueChange = { course = it }, label = { Text("Course (optional)") })
                    OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("Source label (e.g., Week 4 Lecture)") })
                } else {
                    OutlinedTextField(value = conceptName, onValueChange = { conceptName = it }, label = { Text("Concept Name*") })
                    OutlinedTextField(value = definition, onValueChange = { definition = it }, label = { Text("Definition*") }, minLines = 2)
                    OutlinedTextField(value = formula, onValueChange = { formula = it }, label = { Text("Formula / Principle") })
                    OutlinedTextField(value = conditions, onValueChange = { conditions = it }, label = { Text("Applicable Conditions") })
                    OutlinedTextField(value = course, onValueChange = { course = it }, label = { Text("Course (e.g., MATH 201)") })
                    OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("Topic") })
                    OutlinedTextField(value = university, onValueChange = { university = it }, label = { Text("University (optional)") })
                    OutlinedTextField(value = faculty, onValueChange = { faculty = it }, label = { Text("Faculty (optional)") })
                    OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("Lecture / Textbook Reference") })
                }
            }
        },
        confirmButton = {
            if (useAiExtract && aiAvailable) {
                Button(
                    onClick = {
                        onExtractAi(
                            context,
                            noteText,
                            selectedImageUri?.toString(),
                            discipline,
                            university,
                            faculty,
                            course,
                            source
                        )
                    },
                    enabled = !isExtracting && (noteText.isNotBlank() || selectedImageUri != null),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    if (isExtracting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Extracting…")
                    } else {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Extract Concept")
                    }
                }
            } else {
                Button(
                    onClick = {
                        onSaveManual(university, faculty, course, discipline, topic, conceptName, definition, formula, conditions, source)
                    },
                    enabled = conceptName.isNotBlank() && definition.isNotBlank(),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Save Entry")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isExtracting) {
                Text("Cancel")
            }
        }
    )
}
