package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.ai.ClarificationResponse
import com.example.domain.ai.RegeneratedStepResult
import com.example.domain.ai.ScratchWorkCheckResult
import com.example.domain.ai.StepChoicesResult
import com.example.domain.ai.StepDisputeResult
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.DialogueMessageType
import com.example.domain.model.DialogueRole
import com.example.domain.model.Discipline
import com.example.domain.model.SessionState
import com.example.domain.model.TutoringMode
import com.example.domain.model.VerificationStatus
import com.example.ui.components.AcademicMotion
import com.example.ui.components.ContextualStemMathToolbar
import com.example.ui.components.MathFormattedText
import com.example.ui.components.MathSymbolBar
import com.example.ui.components.RoadmapStepItem
import com.example.ui.components.ScratchWorkFeedbackCard
import com.example.ui.components.insertSymbolIntoFieldValue
import com.example.ui.components.SessionStateRibbon
import com.example.ui.components.Stage6VerificationCard
import com.example.ui.components.StaggeredCardEntrance
import com.example.ui.components.StepClarifyDialog
import com.example.ui.components.StepDisputeDialog
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.cognivaColors
import com.example.ui.viewmodel.PendingTutorSessionState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.speech.TutoringSpeechController
import com.example.domain.speech.mergeDictatedText
import com.example.domain.tts.CognivaTtsManager
import com.example.domain.tts.TtsPlaybackState
import com.example.domain.tts.TtsTrackItem
import com.example.ui.components.TtsMiniPlayerBar
import com.example.ui.components.parseRevealedStepContent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TutoringWorkspaceScreen(
    session: TutoringSessionEntity?,
    steps: List<ProblemStepEntity>,
    dialogue: List<DialogueTurnEntity>,
    isProcessing: Boolean,
    stepChoices: StepChoicesResult?,
    isGeneratingChoices: Boolean,
    isGeneratingSimilar: Boolean = false,
    pendingLaunch: PendingTutorSessionState? = null,
    sourceBadgeLabel: String? = null,
    onCancelPendingLaunch: () -> Unit = {},
    onConfirmProblem: (sessionId: String, text: String, discipline: Discipline) -> Unit,
    onSubmitResponse: (sessionId: String, text: String) -> Unit,
    onRetryResponse: (sessionId: String, text: String) -> Unit = onSubmitResponse,
    onRetryPlan: (sessionId: String) -> Unit = {},
    onToggleStepChoices: (sessionId: String) -> Unit,
    onSelectChoice: (sessionId: String, choiceLabel: String) -> Unit,
    onDismissChoices: () -> Unit,
    onRevealStep: (sessionId: String) -> Unit,
    onRevealNextWorkedStep: (sessionId: String) -> Unit = {},
    onSetTutoringMode: (sessionId: String, mode: TutoringMode) -> Unit = { _, _ -> },
    onRequestWhyClarification: (sessionId: String, customQuestion: String) -> Unit,
    onRequestHint: (sessionId: String) -> Unit,
    onClarifySpecificStep: (suspend (sessionId: String, stepIndex: Int, question: String) -> ClarificationResponse)? = null,
    onDisputeStep: (suspend (sessionId: String, stepIndex: Int, concern: String) -> StepDisputeResult)? = null,
    onRegenerateStep: (suspend (sessionId: String, stepIndex: Int) -> RegeneratedStepResult)? = null,
    onTrySimilarProblem: (sessionId: String, increaseChallenge: Boolean) -> Unit = { _, _ -> },
    onNavigateToStudy: () -> Unit,
    onNavigateToProgress: () -> Unit,
    sessions: List<TutoringSessionEntity> = emptyList(),
    onCloseSession: () -> Unit = onNavigateToStudy,
    onOpenSession: (sessionId: String) -> Unit = {},
    onNewProblem: () -> Unit = onNavigateToStudy,
    onViewMastery: () -> Unit = onNavigateToProgress,
    isCheckingScratchWork: Boolean = false,
    scratchWorkResult: ScratchWorkCheckResult? = null,
    scratchWorkPhotoUri: String? = null,
    onCheckScratchWorkPhoto: (sessionId: String, imageUriString: String) -> Unit = { _, _ -> },
    onDismissScratchWorkResult: () -> Unit = {},
    ttsManager: CognivaTtsManager? = null,
    modifier: Modifier = Modifier
) {
    val activeLaunchState = pendingLaunch
    if (activeLaunchState != null) {
        BackHandler(enabled = true) {
            onCancelPendingLaunch()
        }
        PendingTutorLaunchView(
            pendingLaunch = activeLaunchState,
            onCancel = onCancelPendingLaunch,
            modifier = modifier
        )
        return
    }

    if (session == null) {
        TutorHubView(
            sessions = sessions,
            onStartNewProblem = onNavigateToStudy,
            onResumeSession = onOpenSession,
            onReviewSession = onOpenSession,
            modifier = modifier
        )
        return
    }

    BackHandler(enabled = true) {
        onCloseSession()
    }

    val state = SessionState.entries.firstOrNull { it.name == session.sessionState }
        ?: SessionState.WAITING_FOR_STUDENT
    val currentStep = steps.getOrNull(session.currentStepIndex)
    val listState = rememberLazyListState()

    val context = LocalContext.current
    var studentInput by rememberSaveable(session.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var showMathSymbols by rememberSaveable(session.id) { mutableStateOf(false) }
    var autoSpeakReplies by rememberSaveable(session.id) { mutableStateOf(false) }
    var lastAutoSpokenTurnId by remember(session.id) {
        mutableStateOf(dialogue.maxOfOrNull { it.id } ?: 0L)
    }
    var micNotice by remember(session.id) { mutableStateOf<String?>(null) }
    var problemExpanded by rememberSaveable(session.id) { mutableStateOf(false) }
    var hasTruncatedProblem by remember(session.id) { mutableStateOf(false) }
    var showWhyDialog by remember { mutableStateOf(false) }
    var customWhyQuestion by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val ttsState by (ttsManager?.state ?: remember { MutableStateFlow(TtsPlaybackState()) }).collectAsStateWithLifecycle()
    val speechController = remember(context, session.id) {
        TutoringSpeechController(context) { transcript ->
            val merged = mergeDictatedText(studentInput.text, transcript)
            studentInput = TextFieldValue(merged, TextRange(merged.length))
            micNotice = null
        }
    }
    val speechState by speechController.state.collectAsStateWithLifecycle()
    val micPermissionRationale = stringResource(R.string.tutor_mic_rationale)
    val micUnavailableText = stringResource(R.string.tutor_mic_unavailable)
    val recordAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micNotice = null
            if (ttsState.isPlaying) {
                ttsManager?.pause()
            }
            speechController.startListening()
        } else {
            micNotice = micPermissionRationale
        }
    }
    var showScratchWorkSourceDialog by remember(session.id) { mutableStateOf(false) }
    var showScratchCameraRationale by remember(session.id) { mutableStateOf(false) }
    var pendingScratchCameraUri by remember(session.id) { mutableStateOf<Uri?>(null) }
    val scratchWorkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onCheckScratchWorkPhoto(session.id, uri.toString())
        }
    }
    val scratchWorkCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            pendingScratchCameraUri?.let { uri ->
                onCheckScratchWorkPhoto(session.id, uri.toString())
            }
        }
    }
    val scratchWorkCameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val dir = File(context.cacheDir, "captured_problems").apply { mkdirs() }
            val file = File(dir, "scratch_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingScratchCameraUri = uri
            scratchWorkCameraLauncher.launch(uri)
        } else {
            showScratchCameraRationale = true
        }
    }
    if (showScratchWorkSourceDialog) {
        AlertDialog(
            onDismissRequest = { showScratchWorkSourceDialog = false },
            title = { Text("Check Handwritten Work") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Snap a clear photo of your notebook or choose one from your gallery to check this step.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showScratchWorkSourceDialog = false
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val dir = File(context.cacheDir, "captured_problems").apply { mkdirs() }
                                val file = File(dir, "scratch_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                pendingScratchCameraUri = uri
                                scratchWorkCameraLauncher.launch(uri)
                            } else {
                                scratchWorkCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("scratch_work_camera_option")
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Take Photo")
                    }
                    OutlinedButton(
                        onClick = {
                            showScratchWorkSourceDialog = false
                            scratchWorkPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("scratch_work_gallery_option")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Choose from Gallery")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showScratchWorkSourceDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
    if (showScratchCameraRationale) {
        AlertDialog(
            onDismissRequest = { showScratchCameraRationale = false },
            title = { Text("Camera Permission") },
            text = { Text(stringResource(R.string.camera_permission_rationale)) },
            confirmButton = {
                TextButton(
                    onClick = { showScratchCameraRationale = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Understood")
                }
            }
        )
    }
    DisposableEffect(speechController) {
        onDispose { speechController.release() }
    }
    var clarifyTargetStep by remember(session.id) { mutableStateOf<ProblemStepEntity?>(null) }
    var disputeTargetStep by remember(session.id) { mutableStateOf<ProblemStepEntity?>(null) }
    var regeneratingStepIndex by remember(session.id) { mutableStateOf<Int?>(null) }
    var stepActionError by remember(session.id) { mutableStateOf<String?>(null) }
    val isReadOnlySession = state == SessionState.SESSION_COMPLETED
    val expandedCompletedSteps = remember(session.id) { mutableStateMapOf<Int, Boolean>() }
    var pendingRevealStepIndex by remember(session.id) { mutableStateOf<Int?>(null) }
    var initializedCompletedTracking by remember(session.id) { mutableStateOf(false) }
    var knownCompletedSteps by remember(session.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var pendingCompletedStepFocus by remember(session.id) { mutableStateOf<Int?>(null) }

    val stepTurnsMap = remember(dialogue) {
        dialogue
            .filter {
                it.role != DialogueRole.SYSTEM_NOTICE.name &&
                    it.messageType != DialogueMessageType.PROBLEM_SUBMISSION.name &&
                    it.messageType != DialogueMessageType.INDEPENDENT_VERIFICATION.name &&
                    it.stepIndex != null
            }
            .groupBy { it.stepIndex!! }
    }

    val revealedStepIndices = remember(stepTurnsMap) {
        stepTurnsMap.filterValues { turns ->
            turns.any {
                it.messageType == DialogueMessageType.HINT.name &&
                    it.content.contains("Revealed ·")
            }
        }.keys
    }

    val stage6Turns = remember(dialogue) {
        dialogue.filter {
            it.messageType == DialogueMessageType.INDEPENDENT_VERIFICATION.name ||
                (it.stepIndex == null &&
                    it.role != DialogueRole.SYSTEM_NOTICE.name &&
                    it.messageType != DialogueMessageType.PROBLEM_SUBMISSION.name)
        }
    }

    val errorNotices = remember(dialogue) {
        dialogue.filter {
            it.role == DialogueRole.SYSTEM_NOTICE.name &&
                (it.verificationStatus == VerificationStatus.FAILED.name ||
                    it.verificationStatus == VerificationStatus.UNAVAILABLE.name)
        }.takeLast(1)
    }

    val showStage6Card = state == SessionState.INDEPENDENT_CHECK ||
        state == SessionState.SESSION_COMPLETED ||
        stage6Turns.isNotEmpty()

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            pendingRevealStepIndex = null
            pendingCompletedStepFocus = null
        }
    }

    LaunchedEffect(steps, state) {
        if (steps.isEmpty()) return@LaunchedEffect
        val currentCompleted = steps.filter { it.completed }.map { it.stepIndex }.toSet()
        if (state == SessionState.INDEPENDENT_CHECK || state == SessionState.SESSION_COMPLETED) {
            pendingCompletedStepFocus = null
        }
        if (!initializedCompletedTracking) {
            knownCompletedSteps = currentCompleted
            initializedCompletedTracking = true
        } else {
            val newlyCompleted = currentCompleted - knownCompletedSteps
            if (newlyCompleted.isNotEmpty()) {
                newlyCompleted.forEach { idx ->
                    // Keep completed steps open in the continuous feed so the full reasoning trail stays readable.
                    expandedCompletedSteps[idx] = true
                }
                pendingCompletedStepFocus = null
            }
            knownCompletedSteps = currentCompleted
        }
    }

    val revealedFocusReady = pendingRevealStepIndex != null &&
        revealedStepIndices.contains(pendingRevealStepIndex)
    val completedFocusReady = pendingCompletedStepFocus != null &&
        steps.any { it.stepIndex == pendingCompletedStepFocus && it.completed }

    // Focus either the freshly revealed step, the just-completed step (to keep Tutor response visible), or the active step / Stage 6
    val noticeCount = errorNotices.size
    val targetStepLazyIndex = when {
        revealedFocusReady && steps.isNotEmpty() ->
            noticeCount + pendingRevealStepIndex!!.coerceIn(0, steps.lastIndex)
        completedFocusReady && steps.isNotEmpty() ->
            noticeCount + pendingCompletedStepFocus!!.coerceIn(0, steps.lastIndex)
        showStage6Card -> noticeCount + steps.size
        steps.isNotEmpty() -> noticeCount + session.currentStepIndex.coerceIn(0, steps.lastIndex)
        else -> 0
    }

    LaunchedEffect(
        session.currentStepIndex,
        dialogue.size,
        dialogue.lastOrNull()?.id,
        stepChoices?.stepIndex,
        isProcessing,
        isImeVisible,
        revealedFocusReady,
        pendingRevealStepIndex,
        completedFocusReady,
        pendingCompletedStepFocus
    ) {
        val totalItems = noticeCount + steps.size + if (showStage6Card) 1 else 0
        if (totalItems > 0 && state != SessionState.INPUT_VALIDATION) {
            if (isImeVisible || revealedFocusReady || completedFocusReady) {
                delay(120)
            }
            val safeIdx = targetStepLazyIndex.coerceIn(0, totalItems - 1)
            listState.animateScrollToItem(safeIdx)
            if (!revealedFocusReady) {
                val targetVisible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == safeIdx }
                if (targetVisible != null) {
                    val overflow = (targetVisible.offset + targetVisible.size) - listState.layoutInfo.viewportEndOffset
                    if (overflow > 0) {
                        listState.animateScrollBy(overflow.toFloat())
                    }
                }
            }
        }
    }

    if (showWhyDialog) {
        AlertDialog(
            onDismissRequest = { showWhyDialog = false },
            title = { Text("Why did we do that?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MathFormattedText(
                        text = "Cogniva will pause Step ${session.currentStepIndex + 1} (${currentStep?.operationSummary ?: "current step"}), retrieve the underlying Knowledge Component, check your understanding, and return right here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = customWhyQuestion,
                        onValueChange = { customWhyQuestion = it },
                        label = { Text("What would you like clarified?") },
                        placeholder = { Text("e.g., Why did we resolve perpendicular components?") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRevealStepIndex = null
                        pendingCompletedStepFocus = null
                        onRequestWhyClarification(session.id, customWhyQuestion)
                        customWhyQuestion = ""
                        showWhyDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Explain This Step")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWhyDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    clarifyTargetStep?.let { targetStep ->
        val clarifyHandler = onClarifySpecificStep
        if (clarifyHandler != null) {
            StepClarifyDialog(
                step = targetStep,
                onDismiss = { clarifyTargetStep = null },
                onSubmitClarify = { q -> clarifyHandler(session.id, targetStep.stepIndex, q) }
            )
        }
    }

    if (!isReadOnlySession) {
        disputeTargetStep?.let { targetStep ->
            val disputeHandler = onDisputeStep
            if (disputeHandler != null) {
                StepDisputeDialog(
                    step = targetStep,
                    onDismiss = { disputeTargetStep = null },
                    onSubmitDispute = { concern -> disputeHandler(session.id, targetStep.stepIndex, concern) }
                )
            }
        }
    }

    stepActionError?.let { errorText ->
        AlertDialog(
            onDismissRequest = { stepActionError = null },
            title = { Text("Step Action Unavailable") },
            text = { Text(errorText) },
            confirmButton = {
                Button(
                    onClick = { stepActionError = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("OK")
                }
            }
        )
    }

    fun speakStep(step: ProblemStepEntity) {
        val manager = ttsManager ?: return
        if (ttsState.isPlaying && ttsState.currentTrack?.id == "tutor_step_${step.stepIndex}") {
            manager.pause()
            return
        }
        val stepTurns = stepTurnsMap[step.stepIndex].orEmpty()
        val revealedTurn = stepTurns.lastOrNull {
            it.messageType == DialogueMessageType.HINT.name && it.content.contains("Revealed ·")
        }
        val contentToSpeak = if (revealedTurn != null) {
            val parsed = parseRevealedStepContent(revealedTurn.content, step.promptQuestion)
            buildString {
                append("Step ${step.stepIndex + 1}. ")
                if (step.title.isNotBlank()) append(step.title + ". ")
                if (parsed.goal.isNotBlank()) append("Goal: " + parsed.goal + ". ")
                if (parsed.explanation.isNotBlank()) append(parsed.explanation + ". ")
                if (parsed.equationsLatex.isNotEmpty()) {
                    parsed.equationsLatex.forEach { eq ->
                        append(eq + ". ")
                    }
                }
                if (parsed.whyValid.isNotBlank()) append("Why this works: " + parsed.whyValid + ". ")
                if (parsed.result.isNotBlank()) append("Result: " + parsed.result + ". ")
            }
        } else {
            buildString {
                append("Step ${step.stepIndex + 1}. ")
                if (step.title.isNotBlank()) append(step.title + ". ")
                append(step.promptQuestion + ". ")
                if (step.keyFormulaLatex.isNotBlank()) append("Key formula: " + step.keyFormulaLatex + ". ")
                if (step.requiredOutputSummary.isNotBlank()) append("Result: " + step.requiredOutputSummary + ". ")
            }
        }
        manager.playSingle(
            TtsTrackItem(
                id = "tutor_step_${step.stepIndex}",
                title = "Step ${step.stepIndex + 1}: ${step.title.ifBlank { "Reasoning" }}",
                subtitle = session.discipline,
                rawContent = contentToSpeak
            )
        )
    }

    fun speakRevealedTurn(turnId: Long, content: String, stepIndex: Int) {
        val manager = ttsManager ?: return
        if (ttsState.isPlaying && ttsState.currentTrack?.id == "turn_$turnId") {
            manager.pause()
            return
        }
        val parsed = parseRevealedStepContent(content)
        val contentToSpeak = buildString {
            append("Step ${stepIndex + 1}. ")
            if (parsed.goal.isNotBlank()) append("Goal: " + parsed.goal + ". ")
            if (parsed.explanation.isNotBlank()) append(parsed.explanation + ". ")
            if (parsed.equationsLatex.isNotEmpty()) {
                parsed.equationsLatex.forEach { eq ->
                    append(eq + ". ")
                }
            }
            if (parsed.whyValid.isNotBlank()) append("Why this works: " + parsed.whyValid + ". ")
            if (parsed.result.isNotBlank()) append("Result: " + parsed.result + ". ")
        }
        manager.playSingle(
            TtsTrackItem(
                id = "turn_$turnId",
                title = "Step ${stepIndex + 1} Walkthrough",
                subtitle = "Revealed Step",
                rawContent = contentToSpeak
            )
        )
    }

    LaunchedEffect(dialogue.lastOrNull()?.id, autoSpeakReplies) {
        val newest = dialogue.lastOrNull() ?: return@LaunchedEffect
        if (newest.id <= lastAutoSpokenTurnId) return@LaunchedEffect
        val isTutorExplanation = newest.role == DialogueRole.TUTOR.name &&
            newest.messageType != DialogueMessageType.PROBLEM_SUBMISSION.name &&
            newest.content.isNotBlank()
        lastAutoSpokenTurnId = newest.id
        if (autoSpeakReplies && isTutorExplanation && ttsManager != null) {
            if (newest.content.contains("Revealed ·")) {
                speakRevealedTurn(newest.id, newest.content, newest.stepIndex ?: session.currentStepIndex)
            } else {
                ttsManager.playSingle(
                    TtsTrackItem(
                        id = "turn_${newest.id}",
                        title = newest.stepIndex?.let { "Step ${it + 1} Tutor Explanation" } ?: "Tutor Explanation",
                        subtitle = session.discipline,
                        rawContent = newest.content
                    )
                )
            }
        }
    }

    val semantic = MaterialTheme.cognivaColors
    val accentBlue = semantic.accentCobalt

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val compactImeLayout = isImeVisible && maxHeight < 340.dp
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            // Full-Screen Top Bar + Problem Header ("X" close, problem statement, step progress)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(
                            top = 4.dp,
                            bottom = if (compactImeLayout) 8.dp else 12.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onCloseSession,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("close_tutor_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close tutoring session",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = when {
                                compactImeLayout && steps.isNotEmpty() ->
                                    "Step ${(session.currentStepIndex + 1).coerceAtMost(steps.size)} of ${steps.size}"
                                state == SessionState.SESSION_COMPLETED ->
                                    "Review · ${session.discipline}"
                                state == SessionState.INPUT_VALIDATION ->
                                    "Confirm Problem · ${session.discipline}"
                                else ->
                                    "Your Problem · ${session.discipline}"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        val headerAiStatus = VerificationStatus.entries.firstOrNull {
                            it.name == session.aiCapabilityStatus
                        } ?: VerificationStatus.UNAVAILABLE
                        if (headerAiStatus == VerificationStatus.FAILED || headerAiStatus == VerificationStatus.UNAVAILABLE) {
                            VerificationBadge(status = headerAiStatus)
                        } else if (!sourceBadgeLabel.isNullOrBlank()) {
                            val badgeColor = if (
                                sourceBadgeLabel.startsWith("Course", ignoreCase = true)
                            ) {
                                accentBlue
                            } else {
                                semantic.verified
                            }
                            Surface(
                                color = badgeColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = sourceBadgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (!compactImeLayout && state != SessionState.INPUT_VALIDATION) {
                        val problemDisplay = session.confirmedProblemText.ifBlank { session.rawInputText }
                        if (problemDisplay.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .animateContentSize(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing))
                                    .clickable(enabled = hasTruncatedProblem || problemExpanded) {
                                        problemExpanded = !problemExpanded
                                    },
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                MathFormattedText(
                                    text = problemDisplay,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = when {
                                        problemExpanded -> Int.MAX_VALUE
                                        isImeVisible -> 2
                                        else -> 3
                                    },
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { layoutResult ->
                                        if (!problemExpanded) {
                                            hasTruncatedProblem = layoutResult.hasVisualOverflow
                                        }
                                    }
                                )
                                if (hasTruncatedProblem || problemExpanded) {
                                    Text(
                                        text = if (problemExpanded) "Show less" else "Show full problem",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = accentBlue
                                    )
                                }
                            }
                        }
                    }

                    if (steps.isNotEmpty() && state != SessionState.INPUT_VALIDATION) {
                        val completedCount = steps.count { it.completed }
                        val stepStatusLabel = when (state) {
                            SessionState.SESSION_COMPLETED -> "Completed $completedCount/${steps.size}"
                            SessionState.INDEPENDENT_CHECK -> "Final Check"
                            else -> "Step ${(session.currentStepIndex + 1).coerceAtMost(steps.size)}/${steps.size}"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                steps.forEach { step ->
                                    val isCurrent = !step.completed &&
                                        step.stepIndex == session.currentStepIndex &&
                                        state != SessionState.SESSION_COMPLETED &&
                                        state != SessionState.INDEPENDENT_CHECK
                                    val segmentColor by animateColorAsState(
                                        targetValue = when {
                                            step.completed -> semantic.verified
                                            isCurrent -> accentBlue
                                            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                        },
                                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                                        label = "progress_segment_color_${step.stepIndex}"
                                    )
                                    val segmentWeight by animateFloatAsState(
                                        targetValue = if (isCurrent) 1.6f else 1f,
                                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                                        label = "progress_segment_weight_${step.stepIndex}"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(segmentWeight.coerceAtLeast(0.1f))
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(segmentColor)
                                    )
                                }
                            }
                            AnimatedContent(
                                targetState = stepStatusLabel,
                                transitionSpec = { AcademicMotion.stepStatusContentTransform() },
                                label = "step_status_label"
                            ) { label ->
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val activeTutoringMode = TutoringMode.fromStored(session.tutoringMode)
                    val canSwitchMode = !compactImeLayout &&
                        TutoringFlowSupport.canSwitchTutoringMode(session) &&
                        state != SessionState.INDEPENDENT_CHECK &&
                        steps.isNotEmpty() &&
                        currentStep?.verificationStatus != VerificationStatus.FAILED.name
                    if (canSwitchMode) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TutoringMode.entries.forEach { mode ->
                                    val selected = activeTutoringMode == mode
                                    val bgColor by animateColorAsState(
                                        targetValue = if (selected) accentBlue else Color.Transparent,
                                        animationSpec = tween(durationMillis = 200),
                                        label = "mode_chip_bg_${mode.name}"
                                    )
                                    val contentColor = if (selected) {
                                        Color.White
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Surface(
                                        onClick = { onSetTutoringMode(session.id, mode) },
                                        enabled = !isProcessing,
                                        color = bgColor,
                                        shape = RoundedCornerShape(9.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag(
                                                if (mode == TutoringMode.GUIDED_SOCRATIC) {
                                                    "mode_socratic_chip"
                                                } else {
                                                    "mode_worked_chip"
                                                }
                                            )
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = contentColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = state == SessionState.CLARIFICATION_REQUESTED ||
                            state == SessionState.SESSION_COMPLETED,
                        enter = fadeIn(tween(durationMillis = 220)) +
                            expandVertically(
                                expandFrom = Alignment.Top,
                                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                            ),
                        exit = fadeOut(tween(durationMillis = 150)) +
                            shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
                            )
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            SessionStateRibbon(
                                sessionState = state,
                                currentStepIndex = session.currentStepIndex,
                                totalSteps = session.totalSteps,
                                pausedStepIndex = session.pausedStepIndex
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            AnimatedContent(
                targetState = state == SessionState.INPUT_VALIDATION,
                transitionSpec = { AcademicMotion.stepDecompositionTransform() },
                label = "confirmation_to_decomposition",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { isValidating ->
                if (isValidating) {
                    ProblemConfirmationPane(
                        session = session,
                        onConfirm = { text, disc -> onConfirmProblem(session.id, text, disc) },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        itemsIndexed(errorNotices, key = { _, turn -> "notice_${turn.id}" }) { _, notice ->
                            Surface(
                                color = semantic.unavailableContainer.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .animateItem(),
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, semantic.unavailable.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = notice.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.unavailable,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        itemsIndexed(steps, key = { _, step -> step.id }) { index, step ->
                            val isCompleted = step.completed
                            val isActive = !isCompleted &&
                                step.stepIndex == session.currentStepIndex &&
                                state != SessionState.SESSION_COMPLETED &&
                                state != SessionState.INDEPENDENT_CHECK
                            val isExpanded = expandedCompletedSteps[step.stepIndex] ?: true

                            Column(modifier = Modifier.animateItem()) {
                                StaggeredCardEntrance(index = index) {
                                    val activeStepTutoringMode = TutoringMode.fromStored(session.tutoringMode)
                                    RoadmapStepItem(
                                        step = step,
                                        isActive = isActive,
                                        isCompleted = isCompleted,
                                        isExpanded = isExpanded,
                                        onToggleExpand = {
                                            val nextExpanded = !isExpanded
                                            expandedCompletedSteps[step.stepIndex] = nextExpanded
                                            if (!nextExpanded && pendingCompletedStepFocus == step.stepIndex) {
                                                pendingCompletedStepFocus = null
                                            }
                                        },
                                        turnsForStep = stepTurnsMap[step.stepIndex].orEmpty(),
                                        stepChoices = stepChoices,
                                        isProcessing = isProcessing,
                                        isGeneratingChoices = isGeneratingChoices,
                                        onSelectChoice = { label ->
                                            pendingRevealStepIndex = null
                                            pendingCompletedStepFocus = null
                                            onSelectChoice(session.id, label)
                                        },
                                        onDismissChoices = onDismissChoices,
                                        onRetryAttempt = { text ->
                                            pendingRevealStepIndex = null
                                            pendingCompletedStepFocus = null
                                            onRetryResponse(session.id, text)
                                        },
                                        onRetryPlan = {
                                            pendingRevealStepIndex = null
                                            pendingCompletedStepFocus = null
                                            onRetryPlan(session.id)
                                        },
                                        tutoringMode = activeStepTutoringMode,
                                        isReadOnly = isReadOnlySession,
                                        isRegenerating = regeneratingStepIndex == step.stepIndex,
                                        isSpeaking = ttsState.isPlaying && (ttsState.activeHighlightId == "tutor_step_${step.stepIndex}" || ttsState.currentTrack?.id == "tutor_step_${step.stepIndex}"),
                                        onSpeakStep = if (ttsManager != null) {
                                            { speakStep(step) }
                                        } else null,
                                        onSpeakRevealedTurn = if (ttsManager != null) {
                                            { turnId, content -> speakRevealedTurn(turnId, content, step.stepIndex) }
                                        } else null,
                                        speakingTurnId = if (ttsState.isPlaying) ttsState.activeHighlightId?.removePrefix("turn_")?.toLongOrNull() else null,
                                        onClarifyStep = if (onClarifySpecificStep != null) {
                                            { clarifyTargetStep = step }
                                        } else {
                                            null
                                        },
                                        onDisputeStep = if (!isReadOnlySession && onDisputeStep != null) {
                                            { disputeTargetStep = step }
                                        } else {
                                            null
                                        },
                                        onRegenerateStep = if (!isReadOnlySession && onRegenerateStep != null) {
                                            {
                                                if (regeneratingStepIndex == null) {
                                                    regeneratingStepIndex = step.stepIndex
                                                    coroutineScope.launch {
                                                        try {
                                                            val res = onRegenerateStep(session.id, step.stepIndex)
                                                            if (!res.success || res.verificationStatus != VerificationStatus.VERIFIED) {
                                                                stepActionError = res.errorMessage
                                                                    ?: "Could not regenerate Step ${step.stepIndex + 1}. Please verify connectivity and try again."
                                                            }
                                                        } catch (e: CancellationException) {
                                                            throw e
                                                        } catch (e: Exception) {
                                                            stepActionError = "Could not regenerate Step ${step.stepIndex + 1}: ${e.localizedMessage ?: "Unknown error"}"
                                                        } finally {
                                                            regeneratingStepIndex = null
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        dependencyBadge = TutoringFlowSupport.buildStepDependencyBadge(step, steps)
                                    )
                                }

                                if (index < steps.lastIndex || showStage6Card) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    )
                                }
                            }
                        }

                        if (showStage6Card) {
                            item(key = "stage_6_card") {
                                Box(modifier = Modifier.animateItem()) {
                                    Stage6VerificationCard(
                                        turns = stage6Turns,
                                        isCompleted = state == SessionState.SESSION_COMPLETED,
                                        isProcessing = isProcessing && state == SessionState.INDEPENDENT_CHECK,
                                        onRetryAttempt = { text ->
                                            pendingRevealStepIndex = null
                                            pendingCompletedStepFocus = null
                                            onRetryResponse(session.id, text)
                                        }
                                    )
                                }
                            }
                        }
                    }

                // Voice Narration Mini Player (in Tutor Workspace)
                if (ttsManager != null) {
                    TtsMiniPlayerBar(
                        state = ttsState,
                        manager = ttsManager
                    )
                }

                // Bottom Action Pills + Sleek Pill Input Bar
                if (state != SessionState.SESSION_COMPLETED) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            )

                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val isPlanFailed = currentStep?.verificationStatus == VerificationStatus.FAILED.name
                                val canUseStepActions = currentStep != null &&
                                    !isPlanFailed &&
                                    state != SessionState.CLARIFICATION_REQUESTED &&
                                    state != SessionState.INDEPENDENT_CHECK
                                val choicesOpenForStep = stepChoices != null &&
                                    stepChoices.stepIndex == session.currentStepIndex

                                // Horizontal Action Pill Strip
                                val activeTutoringMode = TutoringMode.fromStored(session.tutoringMode)
                                if (currentStep != null && !isPlanFailed && state != SessionState.INDEPENDENT_CHECK) {
                                    if (activeTutoringMode == TutoringMode.WORKED_SOLUTION && canUseStepActions) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Button(
                                                    onClick = {
                                                        pendingCompletedStepFocus = null
                                                        pendingRevealStepIndex = session.currentStepIndex
                                                        onRevealNextWorkedStep(session.id)
                                                    },
                                                    enabled = !isProcessing && !isGeneratingChoices,
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("next_worked_step_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.FastForward,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "Show Next Step (${session.currentStepIndex + 1}/${steps.size})",
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        pendingCompletedStepFocus = null
                                                        showWhyDialog = true
                                                    },
                                                    enabled = !isProcessing,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("why_did_we_do_that_button")
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.HelpOutline,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Why?", maxLines = 1)
                                                }
                                            }
                                            Text(
                                                text = "Assisted · excluded from independent mastery",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            )
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (canUseStepActions) {
                                                OutlinedButton(
                                                    onClick = {
                                                        pendingRevealStepIndex = null
                                                        pendingCompletedStepFocus = null
                                                        onToggleStepChoices(session.id)
                                                    },
                                                    enabled = !isProcessing && !isGeneratingChoices,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("give_choices_button")
                                                ) {
                                                    if (isGeneratingChoices) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = if (choicesOpenForStep) {
                                                                Icons.Rounded.CheckBox
                                                            } else {
                                                                Icons.Outlined.CheckBoxOutlineBlank
                                                            },
                                                            contentDescription = null,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = if (choicesOpenForStep) "Hide Choices" else "Give Me Choices",
                                                        maxLines = 1
                                                    )
                                                }

                                                OutlinedButton(
                                                    onClick = {
                                                        pendingCompletedStepFocus = null
                                                        pendingRevealStepIndex = session.currentStepIndex
                                                        onRevealStep(session.id)
                                                    },
                                                    enabled = !isProcessing && !isGeneratingChoices,
                                                    shape = RoundedCornerShape(12.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("reveal_step_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.FastForward,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Reveal Step ${session.currentStepIndex + 1}", maxLines = 1)
                                                }
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    pendingRevealStepIndex = null
                                                    pendingCompletedStepFocus = null
                                                    onRequestHint(session.id)
                                                },
                                                enabled = !isProcessing && canUseStepActions && currentStep.hintsUsedForStep < 5,
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp),
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("request_hint_button")
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Lightbulb,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (currentStep.hintsUsedForStep == 0) {
                                                        "Hint"
                                                    } else {
                                                        "Hint (${currentStep.hintsUsedForStep}/5)"
                                                    },
                                                    maxLines = 1
                                                )
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    pendingCompletedStepFocus = null
                                                    showWhyDialog = true
                                                },
                                                enabled = !isProcessing && state != SessionState.CLARIFICATION_REQUESTED,
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp),
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("why_did_we_do_that_button")
                                            ) {
                                                Icon(
                                                    Icons.Outlined.HelpOutline,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("Why?", maxLines = 1)
                                            }

                                            OutlinedButton(
                                                onClick = { showScratchWorkSourceDialog = true },
                                                enabled = !isProcessing && !isCheckingScratchWork && state != SessionState.CLARIFICATION_REQUESTED,
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp),
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("check_scratch_work_photo_button")
                                            ) {
                                                Icon(
                                                    Icons.Rounded.PhotoCamera,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (isCheckingScratchWork) "Checking…" else "Check Photo",
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                AnimatedVisibility(visible = isCheckingScratchWork || scratchWorkResult != null) {
                                    ScratchWorkFeedbackCard(
                                        isChecking = isCheckingScratchWork,
                                        result = scratchWorkResult,
                                        photoUriString = scratchWorkPhotoUri,
                                        onDismiss = onDismissScratchWorkResult
                                    )
                                }

                                AnimatedVisibility(visible = showMathSymbols) {
                                    ContextualStemMathToolbar(
                                        collapsible = false,
                                        initiallyExpanded = true,
                                        onInsertSymbol = { sym ->
                                            studentInput = insertSymbolIntoFieldValue(studentInput, sym)
                                        }
                                    )
                                }

                                val activeVoiceNotice = speechState.errorText ?: micNotice
                                AnimatedVisibility(
                                    visible = speechState.isListening || !activeVoiceNotice.isNullOrBlank(),
                                    enter = fadeIn(tween(AcademicMotion.ENTER_DURATION_MS)) + expandVertically(),
                                    exit = fadeOut(tween(AcademicMotion.EXIT_DURATION_MS)) + shrinkVertically()
                                ) {
                                    val pulseScale by animateFloatAsState(
                                        targetValue = if (speechState.isListening) 1f + (speechState.level * 0.35f) else 1f,
                                        animationSpec = tween(durationMillis = 120),
                                        label = "mic_level_pulse"
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (speechState.isListening) {
                                            accentBlue.copy(alpha = 0.1f)
                                        } else {
                                            semantic.unavailableContainer
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (speechState.isListening) accentBlue.copy(alpha = 0.35f)
                                            else semantic.unavailable.copy(alpha = 0.35f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (speechState.isListening) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .graphicsLayer {
                                                            scaleX = pulseScale
                                                            scaleY = pulseScale
                                                        }
                                                        .clip(CircleShape)
                                                        .background(accentBlue)
                                                )
                                                Text(
                                                    text = speechState.partialText.ifBlank { "Listening… speak your answer" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(
                                                    onClick = { speechController.cancelListening() },
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("cancel_voice_input_button")
                                                ) {
                                                    Text("Cancel")
                                                }
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.ErrorOutline,
                                                    contentDescription = null,
                                                    tint = semantic.unavailable,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = activeVoiceNotice.orEmpty(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = semantic.unavailable,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = {
                                                        speechController.clearError()
                                                        micNotice = null
                                                    },
                                                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Dismiss voice notice",
                                                        tint = semantic.unavailable,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Sleek Pill Composer ("Answer or ask a question")
                                Surface(
                                    shape = RoundedCornerShape(28.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (speechState.isListening) accentBlue else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { showMathSymbols = !showMathSymbols },
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                .testTag("toggle_math_symbols_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Functions,
                                                contentDescription = "Toggle math symbol bar",
                                                tint = if (showMathSymbols) accentBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        TextField(
                                            value = studentInput,
                                            onValueChange = { studentInput = it },
                                            placeholder = {
                                                Text(
                                                    text = when {
                                                        speechState.isListening -> "Listening…"
                                                        state == SessionState.CLARIFICATION_REQUESTED -> "Answer the comprehension check…"
                                                        state == SessionState.INDEPENDENT_CHECK -> "Explain why the method worked…"
                                                        else -> "Answer or ask a question"
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            maxLines = 4,
                                            colors = TextFieldDefaults.colors(
                                                focusedContainerColor = Color.Transparent,
                                                unfocusedContainerColor = Color.Transparent,
                                                disabledContainerColor = Color.Transparent,
                                                focusedIndicatorColor = Color.Transparent,
                                                unfocusedIndicatorColor = Color.Transparent,
                                                disabledIndicatorColor = Color.Transparent
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("student_reasoning_input")
                                        )

                                        if (ttsManager != null) {
                                            IconButton(
                                                onClick = {
                                                    autoSpeakReplies = !autoSpeakReplies
                                                    if (!autoSpeakReplies && ttsState.isPlaying) {
                                                        ttsManager.pause()
                                                    }
                                                },
                                                modifier = Modifier
                                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                    .testTag("toggle_auto_speak_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (autoSpeakReplies) {
                                                        Icons.AutoMirrored.Rounded.VolumeUp
                                                    } else {
                                                        Icons.AutoMirrored.Rounded.VolumeOff
                                                    },
                                                    contentDescription = stringResource(
                                                        if (autoSpeakReplies) R.string.tutor_auto_speak_on
                                                        else R.string.tutor_auto_speak_off
                                                    ),
                                                    tint = if (autoSpeakReplies) accentBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        IconButton(
                                            onClick = {
                                                if (speechState.isListening) {
                                                    speechController.stopListening()
                                                } else {
                                                    speechController.clearError()
                                                    micNotice = null
                                                    if (!speechController.refreshAvailability()) {
                                                        micNotice = micUnavailableText
                                                    } else {
                                                        val granted = ContextCompat.checkSelfPermission(
                                                            context,
                                                            Manifest.permission.RECORD_AUDIO
                                                        ) == PackageManager.PERMISSION_GRANTED
                                                        if (granted) {
                                                            if (ttsState.isPlaying) {
                                                                ttsManager?.pause()
                                                            }
                                                            speechController.startListening()
                                                        } else {
                                                            recordAudioLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                        }
                                                    }
                                                }
                                            },
                                            enabled = !isProcessing,
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (speechState.isListening) accentBlue.copy(alpha = 0.14f)
                                                    else Color.Transparent
                                                )
                                                .testTag("voice_input_mic_button")
                                        ) {
                                            Icon(
                                                imageVector = if (speechState.isListening) {
                                                    Icons.Rounded.Stop
                                                } else {
                                                    Icons.Rounded.Mic
                                                },
                                                contentDescription = stringResource(
                                                    if (speechState.isListening) R.string.tutor_mic_stop
                                                    else R.string.tutor_mic_start
                                                ),
                                                tint = if (speechState.isListening) accentBlue else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                if (speechState.isListening) {
                                                    speechController.stopListening()
                                                }
                                                pendingRevealStepIndex = null
                                                pendingCompletedStepFocus = null
                                                val payload = studentInput.text
                                                studentInput = TextFieldValue("")
                                                onSubmitResponse(session.id, payload)
                                            },
                                            enabled = !isProcessing && studentInput.text.isNotBlank(),
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                                .clip(CircleShape)
                                                .testTag("submit_reasoning_button")
                                        ) {
                                            if (isProcessing) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.dp,
                                                    color = accentBlue
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                                    contentDescription = stringResource(R.string.send_reasoning),
                                                    tint = if (studentInput.text.isNotBlank()) {
                                                        accentBlue
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Session completed quick action bar in full-screen Tutor mode
                    var increaseChallenge by rememberSaveable(session.id) { mutableStateOf(false) }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            onTrySimilarProblem(session.id, increaseChallenge)
                                        },
                                        enabled = !isProcessing && !isGeneratingSimilar,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("try_similar_button")
                                    ) {
                                        if (isGeneratingSimilar) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("Generating Practice…", maxLines = 1)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (increaseChallenge) "Try Exam Twist" else "Try Similar Problem",
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    FilterChip(
                                        selected = increaseChallenge,
                                        onClick = { increaseChallenge = !increaseChallenge },
                                        enabled = !isGeneratingSimilar,
                                        label = { Text("Exam Twist", maxLines = 1) },
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("exam_twist_chip")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onViewMastery,
                                        enabled = !isGeneratingSimilar,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("view_mastery_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Analytics,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("View Mastery", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onNewProblem,
                                        enabled = !isGeneratingSimilar,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("new_problem_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("New Problem", maxLines = 1)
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

@Composable
private fun ProblemConfirmationPane(
    session: TutoringSessionEntity,
    onConfirm: (String, Discipline) -> Unit,
    modifier: Modifier = Modifier
) {
    var draftText by rememberSaveable(session.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(session.rawInputText, TextRange(session.rawInputText.length)))
    }
    var selectedDiscipline by rememberSaveable(session.id) {
        mutableStateOf(
            Discipline.entries.firstOrNull { it.label == session.discipline } ?: Discipline.MATHEMATICS
        )
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val extractionStatus = VerificationStatus.entries.firstOrNull {
                        it.name == session.extractionStatus
                    } ?: VerificationStatus.UNAVAILABLE

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Confirm Problem Before Tutoring",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        if (extractionStatus == VerificationStatus.FAILED || extractionStatus == VerificationStatus.UNAVAILABLE) {
                            VerificationBadge(status = extractionStatus)
                        }
                    }

                    Text(
                        text = when {
                            extractionStatus == VerificationStatus.UNAVAILABLE ->
                                stringResource(R.string.ocr_unavailable_notice)
                            extractionStatus == VerificationStatus.FAILED ->
                                session.missingInfoNotes.ifBlank { "Vision OCR could not read this file reliably. Please upload a clearer photo or transcribe the exact problem below." }
                            session.rawInputText.isNotBlank() ->
                                "${stringResource(R.string.ocr_confirmation_prompt)}\nNotes: ${session.missingInfoNotes}"
                            else ->
                                stringResource(R.string.ocr_confirmation_prompt)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!session.attachmentUri.isNullOrBlank() && session.attachmentMimeType?.startsWith("image/") == true) {
                        AsyncImage(
                            model = Uri.parse(session.attachmentUri),
                            contentDescription = "Attached problem photo for confirmation",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else if (!session.attachmentFileName.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Attached Document: ${session.attachmentFileName} (${session.attachmentPageCount} page(s))",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Discipline.entries.forEach { d ->
                            FilterChip(
                                selected = selectedDiscipline == d,
                                onClick = { selectedDiscipline = d },
                                label = { Text(d.label) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        label = { Text("Verified problem statement") },
                        placeholder = { Text("Transcribe the exact question, equations, and units...") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_problem_input")
                    )

                    MathSymbolBar(onInsertSymbol = { sym -> draftText = insertSymbolIntoFieldValue(draftText, sym) })

                    Button(
                        onClick = { onConfirm(draftText.text, selectedDiscipline) },
                        enabled = draftText.text.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp)
                            .testTag("confirm_problem_button")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.confirm_problem))
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingTutorLaunchView(
    pendingLaunch: PendingTutorSessionState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = MaterialTheme.cognivaColors
    val accentBlue = semantic.accentCobalt
    val hasError = !pendingLaunch.errorMessage.isNullOrBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .testTag("cancel_pending_tutor_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Go back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = if (hasError) "Practice Unavailable" else "Practice Session",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = hasError,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                },
                label = "pending_tutor_launch_state"
            ) { isError ->
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (isError) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(semantic.unavailableContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = semantic.unavailable,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Text(
                            text = "Couldn't start practice",
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = pendingLaunch.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = pendingLaunch.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onCancel,
                            modifier = Modifier
                                .defaultMinSize(minWidth = 160.dp, minHeight = 48.dp)
                                .testTag("pending_tutor_back_button")
                        ) {
                            Text("Go Back")
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(accentBlue.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(34.dp),
                                color = accentBlue,
                                strokeWidth = 3.dp
                            )
                        }
                        Text(
                            text = "Preparing your practice session…",
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = pendingLaunch.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                pendingLaunch.subtitle?.let { subtitle ->
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Building your step-by-step Socratic plan",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("pending_tutor_cancel_text_button")
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    }
}

