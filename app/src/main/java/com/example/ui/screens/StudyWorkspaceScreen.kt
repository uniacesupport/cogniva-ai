package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import android.os.Build
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Switch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.TutoringSessionEntity
import com.example.data.preferences.RevisionFrequency
import com.example.domain.ai.CognivaCourse
import com.example.domain.engine.DailyFocusSummary
import com.example.domain.engine.DailyStudyGoalState
import com.example.domain.engine.ReviewQuality
import com.example.domain.engine.SpacedRepetitionItem
import com.example.domain.reminders.StudyReminderScheduler
import com.example.domain.model.AttachmentInfo
import com.example.domain.model.CatalogCourse
import com.example.domain.model.CatalogFaculty
import com.example.domain.model.ConceptStruggleProfile
import com.example.domain.model.Discipline
import com.example.domain.model.OnboardingResolver
import com.example.domain.model.SessionState
import com.example.domain.model.VerificationStatus
import com.example.ui.components.AcademicMotion
import com.example.ui.components.AiCapabilityBanner
import com.example.ui.components.ContextualStemMathToolbar
import com.example.ui.components.DailySpacedReviewDialog
import com.example.ui.components.DailyStudyGoalRingCard
import com.example.ui.components.MathFormattedText
import com.example.ui.components.ProfileAvatarButton
import com.example.ui.components.StaggeredCardEntrance
import com.example.ui.components.VerificationBadge
import com.example.ui.components.insertSymbolIntoFieldValue
import com.example.ui.components.rememberInteractiveCardMotion
import com.example.ui.components.subtlePressScale
import com.example.ui.theme.OxfordNavy
import com.example.ui.theme.cognivaColors
import java.io.File

private data class SamplePromptOption(
    val label: String,
    val discipline: Discipline,
    val prompt: String
)

private val ILLUSTRATIVE_SAMPLE_PROMPTS = listOf(
    SamplePromptOption(
        label = "Vector Forces (Statics)",
        discipline = Discipline.PHYSICS,
        prompt = "Two forces act at an angle. The larger force is 20 N, and their resultant is perpendicular to the smaller force. Find the smaller force if the angle between them is 120 degrees."
    ),
    SamplePromptOption(
        label = "Chain Rule (Calculus)",
        discipline = Discipline.MATHEMATICS,
        prompt = "Differentiate y = (3x^2 + 1)^5 with respect to x and explain why each factor appears."
    ),
    SamplePromptOption(
        label = "Kirchhoff Loop (Circuits)",
        discipline = Discipline.ENGINEERING,
        prompt = "A 20 V DC source is connected in series with a 4 ohm resistor and a 6 ohm resistor. Apply Kirchhoff's Voltage Law to find the loop current."
    ),
    SamplePromptOption(
        label = "Ideal Gas & Stoichiometry",
        discipline = Discipline.CHEMISTRY,
        prompt = "If 3.0 moles of H2 react with 2.0 moles of O2 to form H2O at 25 degrees Celsius, identify the limiting reagent and explain why Kelvin is required for gas volume."
    ),
    SamplePromptOption(
        label = "Master Theorem (CS)",
        discipline = Discipline.COMPUTER_SCIENCE,
        prompt = "Solve the recurrence T(n) = 2T(n/2) + n for Merge Sort using the Master Theorem."
    )
)

@Composable
fun StudyWorkspaceScreen(
    sessions: List<TutoringSessionEntity>,
    pendingAttachment: AttachmentInfo?,
    pendingPdfPreview: Bitmap?,
    aiStatus: VerificationStatus,
    aiNotice: String,
    isProcessing: Boolean,
    userDisplayName: String,
    userPhotoUrl: String?,
    defaultUniversity: String,
    defaultFaculty: String,
    onOpenProfile: () -> Unit,
    onAttachUri: (Context, Uri) -> Unit,
    onPhotoCapturedForEdit: (Context, Uri) -> Unit,
    onClearAttachment: () -> Unit,
    onStartSession: (
        problemText: String,
        discipline: Discipline?,
        university: String?,
        faculty: String?,
        course: String?,
        studentAttemptText: String?,
        isCheckMyWork: Boolean
    ) -> Unit,
    onResumeSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onCreateCourseClick: () -> Unit = {},
    catalogCourses: List<CatalogCourse> = emptyList(),
    catalogFaculties: List<CatalogFaculty> = emptyList(),
    enrolledCourses: List<CognivaCourse> = emptyList(),
    preferredFacultyIds: List<String> = emptyList(),
    onOpenDirectoryWithFaculty: (String?) -> Unit = {},
    onOpenEnrolledCourse: (CognivaCourse) -> Unit = {},
    onCustomizeInterests: () -> Unit = {},
    dailyFocusSummary: DailyFocusSummary = DailyFocusSummary(
        dueCount = 0,
        activeCardCount = 0,
        autoMistakeCardCount = 0,
        reviewedTodayCount = 0,
        dailyGoal = 5,
        retentionPercent = null,
        estimatedMinutes = 0,
        topWeakProfiles = emptyList()
    ),
    dailyStudyGoalState: DailyStudyGoalState = DailyStudyGoalState(),
    dueReviewItems: List<SpacedRepetitionItem> = emptyList(),
    struggleProfiles: List<ConceptStruggleProfile> = emptyList(),
    revisionFrequency: RevisionFrequency = RevisionFrequency.DAILY,
    onSetDailyReviewGoal: (Int) -> Unit = {},
    onSetRevisionFrequency: (RevisionFrequency) -> Unit = {},
    onGradeSpacedRepetition: (itemId: String, quality: ReviewQuality) -> Unit = { _, _ -> },
    onEditSpacedRepetition: (itemId: String, front: String, back: String, hint: String) -> Unit = { _, _, _, _ -> },
    onDismissSpacedRepetition: (itemId: String) -> Unit = {},
    onQuickRevisionQuiz: () -> Unit = {},
    onTargetedMistakeQuiz: (ConceptStruggleProfile) -> Unit = {},
    reminderEnabled: Boolean = false,
    reminderHour: Int = 19,
    reminderMinute: Int = 0,
    onUpdateStudyReminder: (enabled: Boolean, hour: Int, minute: Int) -> Unit = { _, _, _ -> },
    formulaCount: Int = 0,
    bookmarkCount: Int = 0,
    onOpenFormulaSheet: (initialTab: Int) -> Unit = {},
    onStartTimedExam: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var problemFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var attemptFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var isCheckMyWork by rememberSaveable { mutableStateOf(false) }
    var activeInputTarget by rememberSaveable { mutableStateOf("problem") }
    var selectedDiscipline by rememberSaveable { mutableStateOf<Discipline?>(null) }
    var showAcademicContext by rememberSaveable { mutableStateOf(false) }
    var university by rememberSaveable { mutableStateOf(defaultUniversity) }
    var faculty by rememberSaveable { mutableStateOf(defaultFaculty) }
    var course by rememberSaveable { mutableStateOf("") }
    var showCameraRationale by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var isDailyReviewOpen by remember { mutableStateOf(false) }
    var activeReviewQueue by remember { mutableStateOf<List<SpacedRepetitionItem>>(emptyList()) }
    var reviewIndex by remember { mutableIntStateOf(0) }
    var showReviewAnswer by remember { mutableStateOf(false) }
    var showReviewHint by remember { mutableStateOf(false) }
    var isRevisionPrefsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(defaultUniversity, defaultFaculty) {
        if (university.isBlank() && defaultUniversity.isNotBlank()) {
            university = defaultUniversity
        }
        if (faculty.isBlank() && defaultFaculty.isNotBlank()) {
            faculty = defaultFaculty
        }
    }

    val suggestedResult = remember(catalogCourses, preferredFacultyIds, catalogFaculties) {
        OnboardingResolver.resolveSuggestedCourses(
            allCourses = catalogCourses,
            preferredFacultyIds = preferredFacultyIds,
            faculties = catalogFaculties,
            maxCount = 8
        )
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { onPhotoCapturedForEdit(context, it) }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { onAttachUri(context, it) }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            pendingCameraUri?.let { onPhotoCapturedForEdit(context, it) }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempImageUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            showCameraRationale = true
        }
    }

    if (showCameraRationale) {
        AlertDialog(
            onDismissRequest = { showCameraRationale = false },
            title = { Text("Camera Permission") },
            text = { Text(stringResource(R.string.camera_permission_rationale)) },
            confirmButton = {
                TextButton(onClick = { showCameraRationale = false }) {
                    Text("Understood")
                }
            }
        )
    }

    if (isDailyReviewOpen) {
        DailySpacedReviewDialog(
            queue = activeReviewQueue,
            currentIndex = reviewIndex,
            showAnswer = showReviewAnswer,
            showHint = showReviewHint,
            struggleProfiles = struggleProfiles,
            onToggleHint = { showReviewHint = !showReviewHint },
            onRevealAnswer = { showReviewAnswer = true },
            onGrade = { item, quality ->
                onGradeSpacedRepetition(item.id, quality)
                showReviewAnswer = false
                showReviewHint = false
                reviewIndex += 1
            },
            onEditCard = { itemId, front, back, hint ->
                onEditSpacedRepetition(itemId, front, back, hint)
                activeReviewQueue = activeReviewQueue.map { item ->
                    if (item.id == itemId) {
                        item.copy(frontPrompt = front.trim(), backAnswer = back.trim(), hint = hint.trim(), editedByStudent = true)
                    } else item
                }
            },
            onDismissCard = { itemId ->
                onDismissSpacedRepetition(itemId)
                activeReviewQueue = activeReviewQueue.filterNot { it.id == itemId }
                if (reviewIndex >= activeReviewQueue.size && activeReviewQueue.isNotEmpty()) {
                    reviewIndex = activeReviewQueue.size - 1
                }
                showReviewAnswer = false
                showReviewHint = false
            },
            onLaunchTargetedQuiz = onTargetedMistakeQuiz,
            onDismiss = {
                isDailyReviewOpen = false
                showReviewAnswer = false
                showReviewHint = false
            }
        )
    }

    if (isRevisionPrefsOpen) {
        RevisionPreferencesDialog(
            currentGoal = dailyFocusSummary.dailyGoal,
            currentFrequency = revisionFrequency,
            reminderEnabled = reminderEnabled,
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            onSelectGoal = onSetDailyReviewGoal,
            onSelectFrequency = onSetRevisionFrequency,
            onUpdateReminder = onUpdateStudyReminder,
            onDismiss = { isRevisionPrefsOpen = false }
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
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Full-bleed Edge-to-Edge Hero Header
            item {
                Card(
                    shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_socratic_scholar_1796727804762),
                            contentDescription = "Cogniva AI Socratic study desk illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            OxfordNavy.copy(alpha = 0.50f),
                                            OxfordNavy.copy(alpha = 0.92f)
                                        )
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
                                    text = "COGNIVA AI",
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
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Think Step by Step, Master Deeply",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Guided Socratic reasoning, contextual \"Why did we do that?\" explanations, and verified academic concepts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }

            // Lightweight Daily Study Goal & Streak Ring (real logged activity timestamps)
            item {
                DailyStudyGoalRingCard(
                    goalState = dailyStudyGoalState,
                    onSelectDailyGoal = onSetDailyReviewGoal,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // Daily Focus Command Center (Adaptive Review + Mistake Revision)
            item {
                DailyFocusCommandCenterCard(
                    summary = dailyFocusSummary,
                    dueCount = dueReviewItems.size,
                    revisionFrequency = revisionFrequency,
                    onStartReview = {
                        activeReviewQueue = dueReviewItems
                        reviewIndex = 0
                        showReviewAnswer = false
                        showReviewHint = false
                        isDailyReviewOpen = true
                    },
                    onQuickRevisionQuiz = onQuickRevisionQuiz,
                    onSelectWeakTopic = onTargetedMistakeQuiz,
                    onOpenPreferences = { isRevisionPrefsOpen = true },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // Formula Sheet, Bookmarks & Timed Exam quick toolkit
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenFormulaSheet(0) }
                            .testTag("study_open_formula_sheet_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Functions,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Formulas",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                            Text(
                                text = if (formulaCount > 0) "$formulaCount saved" else "Auto-collected",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenFormulaSheet(1) }
                            .testTag("study_open_bookmarks_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Bookmarks",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                            Text(
                                text = if (bookmarkCount > 0) "$bookmarkCount saved" else "Save lessons",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onStartTimedExam)
                            .testTag("study_open_timed_exam_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.cognivaColors.partial,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Exam Mode",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                            Text(
                                text = "Timed sim",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable(onClick = onCreateCourseClick)
                        .testTag("study_create_course_banner"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = "Create a Bite-Sized Course",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Decompose any syllabus or topic into units & skills",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Only show AI capability warning when live AI is unavailable or failing
            if (aiStatus != VerificationStatus.VERIFIED) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        AiCapabilityBanner(notice = aiNotice, status = aiStatus)
                    }
                }
            }

            // Multimodal Problem Input Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Submit an Academic Problem",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Type a question, attach a textbook/handwritten photo, or upload PDF lecture notes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Learning Mode Toggle: Guide from Start vs Check My Work
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SegmentedButton(
                                selected = !isCheckMyWork,
                                onClick = { isCheckMyWork = false },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("mode_guide_button")
                            ) {
                                Text("Guide from Start", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            SegmentedButton(
                                selected = isCheckMyWork,
                                onClick = { isCheckMyWork = true },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("mode_check_work_button")
                            ) {
                                Text("Check My Work", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        // Discipline Selector
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Discipline.entries.forEach { discipline ->
                                FilterChip(
                                    selected = selectedDiscipline == discipline,
                                    onClick = {
                                        selectedDiscipline = if (selectedDiscipline == discipline) null else discipline
                                    },
                                    label = { Text(discipline.label) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                )
                            }
                        }

                        // Equation / Text Input
                        OutlinedTextField(
                            value = problemFieldValue,
                            onValueChange = { problemFieldValue = it },
                            label = { Text("Problem statement or equation") },
                            placeholder = { Text("e.g., Differentiate y = (3x² + 1)⁵ or describe your question...") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { if (it.isFocused) activeInputTarget = "problem" }
                                .testTag("problem_text_input")
                        )

                        AnimatedVisibility(visible = isCheckMyWork) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = attemptFieldValue,
                                    onValueChange = { attemptFieldValue = it },
                                    label = { Text("Your attempt / working so far") },
                                    placeholder = { Text("e.g., Let u = 3x² + 1, y' = 5(3x² + 1)⁴...") },
                                    minLines = 2,
                                    maxLines = 5,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { if (it.isFocused) activeInputTarget = "attempt" }
                                        .testTag("student_attempt_input")
                                )
                                Text(
                                    text = "Cogniva will validate your sound steps automatically and start coaching right at the first slip or next step.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        ContextualStemMathToolbar(
                            collapsible = true,
                            initiallyExpanded = false,
                            onInsertSymbol = { sym ->
                                if (isCheckMyWork && activeInputTarget == "attempt") {
                                    attemptFieldValue = insertSymbolIntoFieldValue(attemptFieldValue, sym)
                                } else {
                                    problemFieldValue = insertSymbolIntoFieldValue(problemFieldValue, sym)
                                }
                            }
                        )

                        // Multimodal Attachment Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("pick_photo_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Pick photo", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Photo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    val hasCam = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasCam) {
                                        val uri = createTempImageUri(context)
                                        pendingCameraUri = uri
                                        cameraLauncher.launch(uri)
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("capture_camera_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Outlined.CameraAlt, contentDescription = "Capture camera photo", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Camera", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = {
                                    pdfPickerLauncher.launch(arrayOf("application/pdf", "text/plain"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("pick_pdf_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Outlined.Description, contentDescription = "Attach PDF", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        // Real Attachment Preview
                        if (pendingAttachment != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pendingAttachment.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val kb = (pendingAttachment.sizeBytes / 1024L).coerceAtLeast(1)
                                            Text(
                                                text = if (pendingAttachment.isPdf) {
                                                    "PDF · ${pendingAttachment.pageCount} page(s) · ${kb} KB"
                                                } else {
                                                    "${pendingAttachment.mimeType} · ${kb} KB"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = onClearAttachment) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Remove attachment")
                                        }
                                    }

                                    if (pendingAttachment.isPdf && pendingPdfPreview != null) {
                                        Image(
                                            bitmap = pendingPdfPreview.asImageBitmap(),
                                            contentDescription = "PDF page 1 preview",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(160.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else if (!pendingAttachment.isPdf) {
                                        AsyncImage(
                                            model = Uri.parse(pendingAttachment.uriString),
                                            contentDescription = "Attached problem image",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(160.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    if (aiStatus == VerificationStatus.UNAVAILABLE || aiStatus == VerificationStatus.FAILED) {
                                        VerificationBadge(status = aiStatus)
                                    }
                                    Text(
                                        text = if (aiStatus == VerificationStatus.UNAVAILABLE) {
                                            stringResource(R.string.ocr_unavailable_notice)
                                        } else {
                                            stringResource(R.string.ocr_ready_notice)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Optional Course Context
                        TextButton(
                            onClick = { showAcademicContext = !showAcademicContext },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Outlined.School, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Optional Course Context")
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showAcademicContext) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null
                            )
                        }

                        AnimatedVisibility(visible = showAcademicContext) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = course,
                                    onValueChange = { course = it },
                                    label = { Text("Course Code / Name (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val submittedAttempt = attemptFieldValue.text.trim().takeIf { isCheckMyWork && it.isNotEmpty() }
                                onStartSession(
                                    problemFieldValue.text,
                                    selectedDiscipline,
                                    "",
                                    "",
                                    course,
                                    submittedAttempt,
                                    isCheckMyWork
                                )
                                problemFieldValue = TextFieldValue("")
                                attemptFieldValue = TextFieldValue("")
                            },
                            enabled = !isProcessing &&
                                (problemFieldValue.text.isNotBlank() || pendingAttachment != null) &&
                                (!isCheckMyWork || attemptFieldValue.text.isNotBlank() || pendingAttachment != null),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .testTag("start_tutoring_button")
                        ) {
                            if (isProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isCheckMyWork) Icons.Outlined.FactCheck else Icons.Rounded.AutoAwesome,
                                    contentDescription = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isCheckMyWork) "Check My Work" else stringResource(R.string.submit_problem)
                                )
                            }
                        }
                    }
                }
            }

            // Explicitly Labeled Illustrative Sample Prompts
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Illustrative University Problem Starters",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ILLUSTRATIVE_SAMPLE_PROMPTS.forEach { sample ->
                            AssistChip(
                                onClick = {
                                    problemFieldValue = TextFieldValue(
                                        text = sample.prompt,
                                        selection = TextRange(sample.prompt.length)
                                    )
                                    selectedDiscipline = sample.discipline
                                },
                                label = { Text(sample.label) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }
                }
            }

            if (suggestedResult.courses.isNotEmpty()) {
                item {
                    val facultyNamesById = remember(catalogFaculties) {
                        catalogFaculties.associateBy({ it.id }, { it.name })
                    }
                    val enrolledByCatalogId = remember(enrolledCourses) {
                        enrolledCourses
                            .mapNotNull { enrolled -> enrolled.catalogCourseId?.let { id -> id to enrolled } }
                            .toMap()
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (suggestedResult.matchedPreferences) "Suggested for You" else "Published Courses",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                TextButton(
                                    onClick = onCustomizeInterests,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("home_customize_interests_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Focus")
                                }
                                TextButton(
                                    onClick = {
                                        onOpenDirectoryWithFaculty(
                                            if (suggestedResult.matchedPreferences) preferredFacultyIds.firstOrNull() else null
                                        )
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("home_browse_directory_button")
                                ) {
                                    Text("See all")
                                }
                            }
                        }

                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(
                                items = suggestedResult.courses,
                                key = { _, course -> course.id },
                                contentType = { _, _ -> "suggested_course_card" }
                            ) { index, course ->
                                val enrolled = enrolledByCatalogId[course.id]
                                val categoryName = facultyNamesById[course.facultyId].orEmpty()
                                StaggeredCardEntrance(
                                    index = index,
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = null,
                                        placementSpec = AcademicMotion.DirectoryPlacementSpec,
                                        fadeOutSpec = AcademicMotion.DirectoryFadeOutSpec
                                    )
                                ) {
                                    SuggestedCourseCard(
                                        course = course,
                                        categoryName = categoryName,
                                        isEnrolled = enrolled != null,
                                        onClick = {
                                            if (enrolled != null) {
                                                onOpenEnrolledCourse(enrolled)
                                            } else {
                                                onOpenDirectoryWithFaculty(course.facultyId)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Resumable Tutoring Sessions
            item {
                Text(
                    text = "Resumable Study Sessions (${sessions.size})",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (sessions.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No tutoring sessions yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Submit a problem above to begin a persistent Socratic dialogue. You can leave and resume at the exact step anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(sessions, key = { it.id }) { session ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .animateItem()
                    ) {
                        SessionHistoryCard(
                            session = session,
                            onResume = { onResumeSession(session.id) },
                            onDelete = { onDeleteSession(session.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(
    session: TutoringSessionEntity,
    onResume: () -> Unit,
    onDelete: () -> Unit
) {
    val state = SessionState.entries.firstOrNull { it.name == session.sessionState }
        ?: SessionState.WAITING_FOR_STUDENT
    val status = VerificationStatus.entries.firstOrNull { it.name == session.aiCapabilityStatus }
        ?: VerificationStatus.UNAVAILABLE

    val interactionSource = remember { MutableInteractionSource() }
    val cardMotion = rememberInteractiveCardMotion(
        interactionSource = interactionSource,
        restElevation = 1.dp,
        hoveredElevation = 3.dp,
        pressedElevation = 6.dp,
        pressedScale = 0.985f
    )
    Card(
        onClick = onResume,
        interactionSource = interactionSource,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = cardMotion.elevation),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .subtlePressScale(cardMotion.scale)
            .testTag("session_card_${session.id}")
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
                Column(modifier = Modifier.weight(1f)) {
                    MathFormattedText(
                        text = session.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${session.discipline} · ${session.topic}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete session"
                    )
                }
            }

            MathFormattedText(
                text = session.confirmedProblemText.ifBlank { session.rawInputText }.ifBlank { "Attachment awaiting confirmation" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (status == VerificationStatus.FAILED || status == VerificationStatus.UNAVAILABLE) {
                        VerificationBadge(status = status)
                    }
                    Text(
                        text = state.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (state == SessionState.SESSION_COMPLETED) "Review" else "Resume",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestedCourseCard(
    course: CatalogCourse,
    categoryName: String,
    isEnrolled: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val cardMotion = rememberInteractiveCardMotion(
        interactionSource = interactionSource,
        restElevation = 1.dp,
        hoveredElevation = 3.dp,
        pressedElevation = 5.dp,
        pressedScale = 0.985f
    )
    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = cardMotion.elevation),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(248.dp)
            .subtlePressScale(cardMotion.scale)
            .testTag("suggested_course_${course.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (categoryName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = categoryName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (isEnrolled) {
                    Text(
                        text = "Enrolled",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (!course.courseCode.isNullOrBlank()) {
                    Text(
                        text = course.courseCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = course.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = listOfNotNull(
                    course.academicLevel.takeIf { it.isNotBlank() },
                    "${course.creditUnits} units".takeIf { course.creditUnits > 0 }
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DailyFocusCommandCenterCard(
    summary: DailyFocusSummary,
    dueCount: Int,
    revisionFrequency: RevisionFrequency,
    onStartReview: () -> Unit,
    onQuickRevisionQuiz: () -> Unit,
    onSelectWeakTopic: (ConceptStruggleProfile) -> Unit,
    onOpenPreferences: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasWeakTopics = summary.topWeakProfiles.isNotEmpty()
    val hasDueCards = dueCount > 0
    val goalProgress = (summary.reviewedTodayCount.toFloat() / summary.dailyGoal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(
            1.dp,
            if (hasDueCards || hasWeakTopics) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_focus_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EventRepeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Daily Focus",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${revisionFrequency.label} cadence · Goal ${summary.reviewedTodayCount}/${summary.dailyGoal} today",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val semantic = MaterialTheme.cognivaColors
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (hasDueCards) semantic.partialContainer else semantic.verifiedContainer
                    ) {
                        Text(
                            text = when {
                                hasDueCards -> "$dueCount due · ~${summary.estimatedMinutes} min"
                                summary.activeCardCount > 0 -> "All Caught Up"
                                else -> "Ready"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (hasDueCards) semantic.partial else semantic.verified,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenPreferences,
                        modifier = Modifier.testTag("daily_focus_prefs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Revision preferences",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (summary.activeCardCount > 0 || summary.reviewedTodayCount > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { goalProgress },
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = buildString {
                                append("${summary.activeCardCount} active card${if (summary.activeCardCount == 1) "" else "s"}")
                                if (summary.autoMistakeCardCount > 0) {
                                    append(" · ${summary.autoMistakeCardCount} from mistakes")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        summary.retentionPercent?.let { ret ->
                            Text(
                                text = "Retention $ret%",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "As you work through lessons, quizzes, and tutoring, Cogniva builds your personalized review queue and mistake cards automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (hasWeakTopics) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Weak Topics Needing Attention",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        summary.topWeakProfiles.forEach { profile ->
                            AssistChip(
                                onClick = { onSelectWeakTopic(profile) },
                                label = {
                                    Text(
                                        text = "${profile.conceptName} · ${profile.errorCount} err",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("daily_focus_weak_${profile.conceptKey}")
                            )
                        }
                    }
                }
            }

            if (hasDueCards || hasWeakTopics) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasDueCards) {
                        Button(
                            onClick = onStartReview,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("daily_focus_start_review_button")
                        ) {
                            Icon(Icons.Outlined.EventRepeat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Start Review ($dueCount)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (hasWeakTopics) {
                        if (hasDueCards) {
                            OutlinedButton(
                                onClick = onQuickRevisionQuiz,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("daily_focus_quick_quiz_button")
                            ) {
                                Icon(Icons.Outlined.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mistake Quiz", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            Button(
                                onClick = onQuickRevisionQuiz,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("daily_focus_quick_quiz_button")
                            ) {
                                Icon(Icons.Outlined.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Quick Revision Quiz", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            } else if (summary.activeCardCount > 0) {
                val semantic = MaterialTheme.cognivaColors
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = semantic.verified,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "No cards due right now — great consistency.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.verified
                    )
                }
            }
        }
    }
}

@Composable
private fun RevisionPreferencesDialog(
    currentGoal: Int,
    currentFrequency: RevisionFrequency,
    reminderEnabled: Boolean,
    reminderHour: Int,
    reminderMinute: Int,
    onSelectGoal: (Int) -> Unit,
    onSelectFrequency: (RevisionFrequency) -> Unit,
    onUpdateReminder: (enabled: Boolean, hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showNotifPermissionNote by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showNotifPermissionNote = false
            onUpdateReminder(true, reminderHour, reminderMinute)
            StudyReminderScheduler.scheduleDailyReminder(context, reminderHour, reminderMinute)
        } else {
            showNotifPermissionNote = true
            onUpdateReminder(false, reminderHour, reminderMinute)
            StudyReminderScheduler.cancelReminder(context)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Revision Preferences", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Daily Card Review Goal",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 5, 10, 15, 20).forEach { goal ->
                        FilterChip(
                            selected = currentGoal == goal,
                            onClick = { onSelectGoal(goal) },
                            label = { Text("$goal / day") },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("rev_goal_$goal")
                        )
                    }
                }
                Text(
                    text = "Revision Cadence",
                    style = MaterialTheme.typography.labelLarge
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RevisionFrequency.entries.forEach { freq ->
                        val selected = currentFrequency == freq
                        Surface(
                            onClick = { onSelectFrequency(freq) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("rev_freq_${freq.name.lowercase()}")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = freq.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = freq.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Daily Study Reminder Notification Settings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Daily Study Reminder",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = if (reminderEnabled) {
                                    "Scheduled for ${StudyReminderScheduler.formatTimeLabel(reminderHour, reminderMinute)}"
                                } else {
                                    "Off"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { enable ->
                            if (enable) {
                                val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                if (needsPermission) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    showNotifPermissionNote = false
                                    onUpdateReminder(true, reminderHour, reminderMinute)
                                    StudyReminderScheduler.scheduleDailyReminder(context, reminderHour, reminderMinute)
                                }
                            } else {
                                showNotifPermissionNote = false
                                onUpdateReminder(false, reminderHour, reminderMinute)
                                StudyReminderScheduler.cancelReminder(context)
                            }
                        },
                        modifier = Modifier.testTag("daily_reminder_switch")
                    )
                }

                if (showNotifPermissionNote) {
                    Text(
                        text = "Notifications are blocked. Allow notification permission in system settings to receive daily study reminders.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (reminderEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudyReminderScheduler.PRESET_TIMES.forEach { (hour, label) ->
                            FilterChip(
                                selected = reminderHour == hour && reminderMinute == 0,
                                onClick = {
                                    onUpdateReminder(true, hour, 0)
                                    StudyReminderScheduler.scheduleDailyReminder(context, hour, 0)
                                },
                                label = { Text(label) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("reminder_time_$hour")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Done")
            }
        }
    )
}

private fun createTempImageUri(context: Context): Uri {
    val dir = File(context.cacheDir, "captured_problems").apply { mkdirs() }
    val file = File(dir, "problem_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
