package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ai.CurriculumCoverageMode
import com.example.domain.ai.CurriculumDepth
import com.example.domain.engine.DocumentAttachmentProcessor
import com.example.domain.model.AttachmentInfo
import com.example.ui.theme.StixTwoMathFontFamily
import com.example.ui.viewmodel.CourseGenerationFlowState

@Composable
fun CreateCourseOverlay(
    state: CourseGenerationFlowState,
    onClose: () -> Unit,
    onSubmitPrompt: (context: Context, prompt: String, attachment: AttachmentInfo?, depth: CurriculumDepth) -> Unit,
    onChangeCourseDepth: (context: Context, newDepth: CurriculumDepth) -> Unit,
    onToggleSkill: (unitIndex: Int, skillIndex: Int) -> Unit,
    onToggleUnit: (unitIndex: Int) -> Unit,
    onRenameUnit: (unitIndex: Int, newTitle: String) -> Unit,
    onRenameCourseTitle: (newTitle: String) -> Unit,
    onMoveUnit: (unitIndex: Int, direction: Int) -> Unit,
    onRefineOutline: (context: Context, instruction: String) -> Unit,
    onFinalizeCourse: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state is CourseGenerationFlowState.Idle || state is CourseGenerationFlowState.CourseDetail) {
        return
    }

    BackHandler {
        onClose()
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (state) {
            is CourseGenerationFlowState.PromptInput -> {
                CoursePromptInputStage(
                    state = state,
                    onClose = onClose,
                    onSubmit = onSubmitPrompt
                )
            }
            is CourseGenerationFlowState.Generating -> {
                CourseGeneratingStage(
                    state = state,
                    onCancel = onClose
                )
            }
            is CourseGenerationFlowState.ReviewOutline -> {
                CourseOutlineReviewStage(
                    state = state,
                    onBack = onClose,
                    onChangeCourseDepth = onChangeCourseDepth,
                    onToggleSkill = onToggleSkill,
                    onToggleUnit = onToggleUnit,
                    onRenameUnit = onRenameUnit,
                    onRenameCourseTitle = onRenameCourseTitle,
                    onMoveUnit = onMoveUnit,
                    onRefineOutline = onRefineOutline,
                    onFinalizeCourse = onFinalizeCourse
                )
            }
            is CourseGenerationFlowState.FiringUpCourse -> {
                FiringUpCourseStage(state = state)
            }
            else -> Unit
        }
    }
}

private fun looksLikeExplicitOutline(input: String): Boolean {
    val lines = input.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size >= 3) return true
    val listItemPattern = Regex("""^(?:[ivxIVX]+\)|\d+[.)]|[-•*])\s+""")
    return lines.count { listItemPattern.containsMatchIn(it) } >= 2
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CoursePromptInputStage(
    state: CourseGenerationFlowState.PromptInput,
    onClose: () -> Unit,
    onSubmit: (context: Context, prompt: String, attachment: AttachmentInfo?, depth: CurriculumDepth) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf(state.initialInput) }
    var selectedAttachment by remember { mutableStateOf(state.attachment) }
    var chosenDepth by remember { mutableStateOf(state.depth) }
    var attachmentError by remember { mutableStateOf<String?>(null) }

    val hasOutlineSource = selectedAttachment != null || looksLikeExplicitOutline(inputText)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = DocumentAttachmentProcessor.inspectAttachment(context, uri)
                if (res.isSuccess) {
                    selectedAttachment = res.getOrNull()
                    attachmentError = null
                } else {
                    attachmentError = res.exceptionOrNull()?.localizedMessage ?: "Could not inspect the selected image."
                }
            }
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = DocumentAttachmentProcessor.inspectAttachment(context, uri)
                if (res.isSuccess) {
                    selectedAttachment = res.getOrNull()
                    attachmentError = null
                } else {
                    attachmentError = res.exceptionOrNull()?.localizedMessage ?: "Could not inspect the selected document."
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Top row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("close_create_course_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close Course Creation"
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Curriculum Generator",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Title & Description
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "What do you want to learn today?",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = StixTwoMathFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Turn any course code, syllabus, topic, document, or lecture notes into a structured bite-sized course with actionable skills.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Main text input
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = "e.g., GET205: Fundamentals of Fluid Mechanics I, Calculus III, or paste your syllabus...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("course_prompt_input_field"),
                    minLines = 4,
                    maxLines = 8,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                // Attachment chip preview if present
                selectedAttachment?.let { att ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (att.isPdf) Icons.Outlined.Description else Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = att.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${(att.sizeBytes / 1024)} KB · ${att.mimeType}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { selectedAttachment = null },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove attachment",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Ingestion Tiles (Document, Link, Image, Camera, Audio, Topic) matching CampusLearn
        Text(
            text = "OR START WITH SOURCE MATERIAL",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 3
        ) {
            IngestionSourceTile(
                icon = Icons.Outlined.Description,
                label = "Document",
                onClick = {
                    documentPickerLauncher.launch(arrayOf("application/pdf", "text/plain", "text/markdown"))
                },
                modifier = Modifier.weight(1f)
            )
            IngestionSourceTile(
                icon = Icons.Outlined.Image,
                label = "Image",
                onClick = {
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f)
            )
            IngestionSourceTile(
                icon = Icons.Outlined.CameraAlt,
                label = "Camera",
                onClick = {
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f)
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 3
        ) {
            IngestionSourceTile(
                icon = Icons.Outlined.Link,
                label = "Syllabus Link",
                onClick = {
                    if (!inputText.contains("http")) {
                        inputText = "Syllabus link: "
                    }
                },
                modifier = Modifier.weight(1f)
            )
            IngestionSourceTile(
                icon = Icons.Outlined.Audiotrack,
                label = "Lecture Audio",
                onClick = {
                    inputText = "Audio transcript / lecture notes on: "
                },
                modifier = Modifier.weight(1f)
            )
            IngestionSourceTile(
                icon = Icons.Outlined.MenuBook,
                label = "Course Code",
                onClick = {
                    inputText = "GET205: Fundamentals of Fluid Mechanics I"
                },
                modifier = Modifier.weight(1f)
            )
        }

        // Adaptive Study Depth selection (controls detail per topic — never truncates outlines)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "STUDY DEPTH",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CurriculumDepth.entries.forEach { depthOption ->
                    StudyDepthChip(
                        label = depthOption.label,
                        hint = depthOption.shortHint,
                        selected = chosenDepth == depthOption,
                        onClick = { chosenDepth = depthOption },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("study_depth_${depthOption.name.lowercase()}")
                    )
                }
            }
            Text(
                text = if (hasOutlineSource) {
                    "Outline detected — every topic will be preserved intact."
                } else {
                    "Units adapt naturally to your topic or syllabus — never capped."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasOutlineSource) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.animateContentSize()
            )
        }

        // Error message if any (attachment inspection or generation error)
        (attachmentError ?: state.errorMessage)?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = false))

        // Submit button
        Button(
            onClick = {
                onSubmit(context, inputText, selectedAttachment, chosenDepth)
            },
            enabled = inputText.isNotBlank() || selectedAttachment != null,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("generate_course_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Generate Course Outline",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun IngestionSourceTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("ingest_tile_${label.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudyDepthChip(
    label: String,
    hint: String?,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        label = "depth_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        label = "depth_chip_border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        label = "depth_chip_fg"
    )
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.55f)
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = contentColor.copy(alpha = if (selected) 0.85f else 0.7f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CourseGeneratingStage(
    state: CourseGenerationFlowState.Generating,
    onCancel: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(90.dp)
                .scale(scale)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = if (state.isRefining) "Refining Course Curriculum..." else "Generating Course Outline...",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = StixTwoMathFontFamily,
                fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "\"${state.promptSnippet}\"",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = if (state.hasAttachment) {
                "Reading your attached outline and preserving every topic at ${state.depth.label} depth using live Gemini AI."
            } else {
                "Preserving all outline topics and building actionable skills at ${state.depth.label} depth using live Gemini AI."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )

        Spacer(modifier = Modifier.height(32.dp))

        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Cancel")
        }
    }
}

@Composable
private fun CourseOutlineReviewStage(
    state: CourseGenerationFlowState.ReviewOutline,
    onBack: () -> Unit,
    onChangeCourseDepth: (context: Context, newDepth: CurriculumDepth) -> Unit,
    onToggleSkill: (unitIndex: Int, skillIndex: Int) -> Unit,
    onToggleUnit: (unitIndex: Int) -> Unit,
    onRenameUnit: (unitIndex: Int, newTitle: String) -> Unit,
    onRenameCourseTitle: (newTitle: String) -> Unit,
    onMoveUnit: (unitIndex: Int, direction: Int) -> Unit,
    onRefineOutline: (context: Context, instruction: String) -> Unit,
    onFinalizeCourse: () -> Unit
) {
    val context = LocalContext.current
    val plan = state.plan
    var refinementText by remember { mutableStateOf("") }
    var editingCourseTitle by remember { mutableStateOf(false) }
    var courseTitleDraft by remember(plan.courseTitle) { mutableStateOf(plan.courseTitle) }
    var editingUnitIndex by remember { mutableStateOf<Int?>(null) }
    var unitTitleDraft by remember { mutableStateOf("") }
    val expandedUnits = remember(plan.units.map { it.id }) {
        mutableStateMapOf<String, Boolean>().apply {
            plan.units.forEach { put(it.id, true) }
        }
    }

    val totalSkillsCount = plan.units.sumOf { it.skills.size }
    val selectedSkillsCount = plan.units.sumOf { u -> u.skills.count { it.isSelected } }
    val selectedUnitsCount = plan.units.count { u -> u.skills.any { it.isSelected } }

    if (editingCourseTitle) {
        AlertDialog(
            onDismissRequest = { editingCourseTitle = false },
            title = { Text("Edit Course Title") },
            text = {
                OutlinedTextField(
                    value = courseTitleDraft,
                    onValueChange = { courseTitleDraft = it },
                    singleLine = true,
                    label = { Text("Course title") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (courseTitleDraft.isNotBlank()) {
                            onRenameCourseTitle(courseTitleDraft)
                        }
                        editingCourseTitle = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingCourseTitle = false }) { Text("Cancel") }
            }
        )
    }

    editingUnitIndex?.let { uIdx ->
        AlertDialog(
            onDismissRequest = { editingUnitIndex = null },
            title = { Text("Edit Topic Title") },
            text = {
                OutlinedTextField(
                    value = unitTitleDraft,
                    onValueChange = { unitTitleDraft = it },
                    singleLine = false,
                    maxLines = 3,
                    label = { Text("Unit ${uIdx + 1} title") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (unitTitleDraft.isNotBlank()) {
                            onRenameUnit(uIdx, unitTitleDraft)
                        }
                        editingUnitIndex = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingUnitIndex = null }) { Text("Cancel") }
            }
        )
    }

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
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("outline_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = plan.courseTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = StixTwoMathFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = {
                                    courseTitleDraft = plan.courseTitle
                                    editingCourseTitle = true
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit course title",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = plan.detectedDiscipline.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "$selectedUnitsCount/${plan.units.size} units · $selectedSkillsCount/$totalSkillsCount skills",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Create course primary action button in top bar
                FilledTonalButton(
                    onClick = onFinalizeCourse,
                    enabled = selectedSkillsCount > 0 && !state.isRefiningInProgress,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("finalize_create_course_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Create",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Linear loading indicator during refinement
        if (state.isRefiningInProgress) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        // Units and skills list
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "COURSE OUTLINE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "Tap topics to edit or trim",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Dynamic Coverage Status Banner
                    Surface(
                        color = if (plan.coverageMode == CurriculumCoverageMode.PRESERVED_OUTLINE) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (plan.coverageMode == CurriculumCoverageMode.PRESERVED_OUTLINE) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Default.AutoAwesome
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (plan.coverageMode == CurriculumCoverageMode.PRESERVED_OUTLINE) {
                                    "Detected ${plan.detectedTopicCount} topics — full outline preserved (${state.currentDepth.label} depth)"
                                } else {
                                    "Auto-scoped into ${plan.units.size} units from your topic (${state.currentDepth.label} depth)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Honest Source / OCR Notes Card (ZeroMock)
                    AnimatedVisibility(visible = plan.sourceNotes.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Source & Handwriting Notes",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                                plan.sourceNotes.forEach { note ->
                                    Text(
                                        text = "• $note",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = plan.units,
                key = { _, unit -> unit.id }
            ) { uIdx, unit ->
                val selectedInUnit = unit.skills.count { it.isSelected }
                val toggleState = when (selectedInUnit) {
                    0 -> ToggleableState.Off
                    unit.skills.size -> ToggleableState.On
                    else -> ToggleableState.Indeterminate
                }
                val isExpanded = expandedUnits[unit.id] ?: true
                val isDimmed = selectedInUnit == 0

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .animateContentSize()
                        .alpha(if (isDimmed) 0.65f else 1f)
                        .testTag("outline_unit_card_$uIdx"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Unit header with tri-state checkbox, edit, reorder, and expand/collapse
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedUnits[unit.id] = !isExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TriStateCheckbox(
                                state = toggleState,
                                onClick = { onToggleUnit(uIdx) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("unit_checkbox_$uIdx")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                MathFormattedText(
                                    text = "Unit ${unit.unitNumber}: ${unit.title}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$selectedInUnit/${unit.skills.size} skills selected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    unitTitleDraft = unit.title
                                    editingUnitIndex = uIdx
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("edit_unit_title_$uIdx")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit unit title",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (isExpanded) "Collapse unit" else "Expand unit",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        if (isExpanded) {
                            // Subtle reorder strip
                            if (plan.units.size > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = { onMoveUnit(uIdx, -1) },
                                        enabled = uIdx > 0 && !state.isRefiningInProgress
                                    ) {
                                        Text("Move Up", style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = { onMoveUnit(uIdx, 1) },
                                        enabled = uIdx < plan.units.lastIndex && !state.isRefiningInProgress
                                    ) {
                                        Text("Move Down", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                            // Skills checkboxes
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                unit.skills.forEachIndexed { sIdx, skill ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleSkill(uIdx, sIdx) }
                                            .testTag("skill_checkbox_${uIdx}_${sIdx}"),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Checkbox(
                                            checked = skill.isSelected,
                                            onCheckedChange = { onToggleSkill(uIdx, sIdx) },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = MaterialTheme.colorScheme.primary
                                            ),
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            MathFormattedText(
                                                text = skill.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = if (skill.isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                            )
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
                                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    MathFormattedText(
                                                        text = normalizedFormula,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontFamily = StixTwoMathFontFamily,
                                                            lineHeight = 18.sp
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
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
        }

        // Sticky Bottom Control Bar: Adaptive Study Depth + Refine Course Input
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Study Depth",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Detail per topic · keeps all units",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CurriculumDepth.entries.forEach { depthOption ->
                        StudyDepthChip(
                            label = depthOption.label,
                            hint = null,
                            selected = state.currentDepth == depthOption,
                            enabled = !state.isRefiningInProgress,
                            onClick = {
                                if (depthOption != state.currentDepth) {
                                    onChangeCourseDepth(context, depthOption)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("review_depth_${depthOption.name.lowercase()}")
                        )
                    }
                }

                // Refine this Course Input Field
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = refinementText,
                        onValueChange = { refinementText = it },
                        placeholder = {
                            Text(
                                text = "Refine (e.g. expand Vector Calculus, merge Unit 1 & 2)...",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("refine_course_input"),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (refinementText.isNotBlank()) {
                                    onRefineOutline(context, refinementText)
                                    refinementText = ""
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    IconButton(
                        onClick = {
                            if (refinementText.isNotBlank()) {
                                onRefineOutline(context, refinementText)
                                refinementText = ""
                            }
                        },
                        enabled = refinementText.isNotBlank() && !state.isRefiningInProgress,
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                color = if (refinementText.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .testTag("refine_course_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Refine course",
                            tint = if (refinementText.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Error message if any
                state.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun FiringUpCourseStage(state: CourseGenerationFlowState.FiringUpCourse) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(100.dp)
                .scale(scale)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(50.dp)
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "Firing up your Course!",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = StixTwoMathFontFamily,
                fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = state.courseTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Synthesizing ${state.totalSkills} skills into atomic Knowledge Components so you can practice, drill, and master every concept.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )
    }
}
