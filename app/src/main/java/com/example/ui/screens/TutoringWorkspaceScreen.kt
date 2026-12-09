package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.DialogueTurnEntity
import com.example.data.local.entity.ProblemStepEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.model.DialogueMessageType
import com.example.domain.model.DialogueRole
import com.example.domain.model.Discipline
import com.example.domain.model.ResponseClassification
import com.example.domain.model.SessionState
import com.example.domain.model.VerificationStatus
import com.example.ui.components.MathSymbolBar
import com.example.ui.components.SessionStateRibbon
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.StatusPartialAmber
import com.example.ui.theme.StatusPartialContainer
import com.example.ui.theme.StatusVerifiedContainer
import com.example.ui.theme.StatusVerifiedGreen

@Composable
fun TutoringWorkspaceScreen(
    session: TutoringSessionEntity?,
    steps: List<ProblemStepEntity>,
    dialogue: List<DialogueTurnEntity>,
    onConfirmProblem: (sessionId: String, text: String, discipline: Discipline) -> Unit,
    onSubmitResponse: (sessionId: String, text: String) -> Unit,
    onRequestWhyClarification: (sessionId: String, customQuestion: String) -> Unit,
    onRequestHint: (sessionId: String) -> Unit,
    onNavigateToStudy: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (session == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 520.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "No Active Tutoring Session",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Submit a problem in the Study tab or resume a previous session to begin step-by-step Socratic reasoning.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onNavigateToStudy,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Go to Study Input")
                    }
                }
            }
        }
        return
    }

    val state = SessionState.entries.firstOrNull { it.name == session.sessionState }
        ?: SessionState.WAITING_FOR_STUDENT
    val currentStep = steps.getOrNull(session.currentStepIndex)
    val listState = rememberLazyListState()

    var studentInput by rememberSaveable(session.id) { mutableStateOf("") }
    var showWhyDialog by remember { mutableStateOf(false) }
    var customWhyQuestion by remember { mutableStateOf("") }

    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val hasActiveStepCard = currentStep != null &&
        state != SessionState.SESSION_COMPLETED &&
        state != SessionState.INPUT_VALIDATION
    val totalListItems = dialogue.size + if (hasActiveStepCard) 1 else 0

    LaunchedEffect(totalListItems, dialogue.lastOrNull()?.id, isImeVisible) {
        if (totalListItems > 0) {
            if (isImeVisible) {
                delay(120)
            }
            listState.animateScrollToItem(totalListItems - 1)
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()
            if (lastVisible != null && lastVisible.index == totalListItems - 1) {
                val overflow = (lastVisible.offset + lastVisible.size) - listState.layoutInfo.viewportEndOffset
                if (overflow > 0) {
                    listState.animateScrollBy(overflow.toFloat())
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
                    Text(
                        text = "Cogniva will pause Step ${session.currentStepIndex + 1} (${currentStep?.operationSummary ?: "current step"}), retrieve the underlying Knowledge Component, check your understanding, and return right here.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = customWhyQuestion,
                        onValueChange = { customWhyQuestion = it },
                        label = { Text("What would you like clarified?") },
                        placeholder = { Text("e.g., Why did we differentiate both sides?") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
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
            // Top Session Header & State Machine Ribbon
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = 16.dp,
                        vertical = if (compactImeLayout) 6.dp else 10.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (compactImeLayout) 4.dp else 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (!compactImeLayout) {
                                Text(
                                    text = buildString {
                                        append(session.discipline)
                                        append(" · ")
                                        append(session.topic)
                                        if (!session.course.isNullOrBlank()) {
                                            append(" · ${session.course}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        VerificationBadge(
                            status = VerificationStatus.entries.firstOrNull {
                                it.name == session.aiCapabilityStatus
                            } ?: VerificationStatus.UNAVAILABLE
                        )
                    }

                    SessionStateRibbon(
                        sessionState = state,
                        currentStepIndex = session.currentStepIndex,
                        totalSteps = session.totalSteps,
                        pausedStepIndex = session.pausedStepIndex
                    )

                    if (!compactImeLayout && state != SessionState.INPUT_VALIDATION && state != SessionState.SESSION_COMPLETED && currentStep != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showWhyDialog = true },
                                enabled = state != SessionState.CLARIFICATION_REQUESTED,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("why_did_we_do_that_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Outlined.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.why_did_we_do_that), maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = { onRequestHint(session.id) },
                                enabled = state != SessionState.CLARIFICATION_REQUESTED &&
                                    state != SessionState.INDEPENDENT_CHECK &&
                                    currentStep.hintsUsedForStep < 5,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("request_hint_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (currentStep.hintsUsedForStep == 0) {
                                        "Need a Hint"
                                    } else {
                                        "Hint (${currentStep.hintsUsedForStep}/5)"
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Problem Confirmation Stage (INPUT_VALIDATION) or Dialogue Stream
            if (state == SessionState.INPUT_VALIDATION) {
                ProblemConfirmationPane(
                    session = session,
                    onConfirm = { text, disc -> onConfirmProblem(session.id, text, disc) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentStep != null && state != SessionState.SESSION_COMPLETED) {
                        item(key = "active_step_card") {
                            CurrentStepBanner(
                                step = currentStep,
                                isClarifying = state == SessionState.CLARIFICATION_REQUESTED
                            )
                        }
                    }

                    items(dialogue, key = { it.id }) { turn ->
                        DialogueBubbleCard(turn = turn)
                    }
                }

                // Bottom Reasoning Composer
                if (state != SessionState.SESSION_COMPLETED) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MathSymbolBar(onInsertSymbol = { sym -> studentInput += sym })
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = studentInput,
                                    onValueChange = { studentInput = it },
                                    label = {
                                        Text(
                                            when (state) {
                                                SessionState.CLARIFICATION_REQUESTED -> "Answer the comprehension check..."
                                                SessionState.INDEPENDENT_CHECK -> "Explain the method in your own words..."
                                                else -> "Share your reasoning for this step..."
                                            }
                                        )
                                    },
                                    maxLines = 4,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("student_reasoning_input")
                                )
                                Button(
                                    onClick = {
                                        val payload = studentInput
                                        studentInput = ""
                                        onSubmitResponse(session.id, payload)
                                    },
                                    enabled = studentInput.isNotBlank(),
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
                                        .testTag("submit_reasoning_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = stringResource(R.string.send_reasoning)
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

@Composable
private fun ProblemConfirmationPane(
    session: TutoringSessionEntity,
    onConfirm: (String, Discipline) -> Unit,
    modifier: Modifier = Modifier
) {
    var draftText by rememberSaveable(session.id) {
        mutableStateOf(session.rawInputText)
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
                        VerificationBadge(status = extractionStatus)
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

                    MathSymbolBar(onInsertSymbol = { sym -> draftText += sym })

                    Button(
                        onClick = { onConfirm(draftText, selectedDiscipline) },
                        enabled = draftText.isNotBlank(),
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
private fun CurrentStepBanner(
    step: ProblemStepEntity,
    isClarifying: Boolean
) {
    Surface(
        color = if (isClarifying) StatusPartialContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            1.dp,
            if (isClarifying) StatusPartialAmber.copy(alpha = 0.4f) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (isClarifying) "PAUSED AT: ${step.title}" else "ACTIVE STEP: ${step.title}",
                style = MaterialTheme.typography.labelMedium,
                color = if (isClarifying) StatusPartialAmber else MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = step.operationSummary,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun DialogueBubbleCard(turn: DialogueTurnEntity) {
    val role = DialogueRole.entries.firstOrNull { it.name == turn.role } ?: DialogueRole.TUTOR
    val msgType = DialogueMessageType.entries.firstOrNull { it.name == turn.messageType }
        ?: DialogueMessageType.SOCRATIC_PROMPT
    val status = VerificationStatus.entries.firstOrNull { it.name == turn.verificationStatus }
        ?: VerificationStatus.UNAVAILABLE

    val alignment = when (role) {
        DialogueRole.STUDENT -> Alignment.End
        DialogueRole.TUTOR, DialogueRole.SYSTEM_NOTICE -> Alignment.Start
    }

    val containerColor = when {
        role == DialogueRole.STUDENT -> MaterialTheme.colorScheme.primary
        msgType == DialogueMessageType.CLARIFICATION_EXPLANATION -> StatusVerifiedContainer.copy(alpha = 0.72f)
        msgType == DialogueMessageType.HINT -> StatusPartialContainer.copy(alpha = 0.78f)
        role == DialogueRole.SYSTEM_NOTICE -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }

    val textColor = when (role) {
        DialogueRole.STUDENT -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            color = containerColor,
            shape = RoundedCornerShape(16.dp),
            border = if (role == DialogueRole.STUDENT) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = if (role == DialogueRole.TUTOR) 1.dp else 0.dp,
            modifier = Modifier.widthIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val header = when {
                        role == DialogueRole.STUDENT -> "Your Reasoning"
                        msgType == DialogueMessageType.CLARIFICATION_EXPLANATION -> "Why Did We Do That?"
                        msgType == DialogueMessageType.HINT -> "Progressive Hint"
                        msgType == DialogueMessageType.INDEPENDENT_VERIFICATION -> "Independent Verification"
                        role == DialogueRole.SYSTEM_NOTICE -> "System Capability Notice"
                        else -> "Cogniva Socratic Tutor"
                    }
                    Text(
                        text = header,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (role == DialogueRole.STUDENT) textColor.copy(alpha = 0.9f) else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )

                    if (role != DialogueRole.STUDENT) {
                        VerificationBadge(status = status)
                    }
                }

                if (!turn.classification.isNullOrBlank()) {
                    val cls = ResponseClassification.entries.firstOrNull { it.name == turn.classification }
                    if (cls != null) {
                        Text(
                            text = "Assessment: ${cls.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cls == ResponseClassification.CORRECT) StatusVerifiedGreen else StatusPartialAmber
                        )
                    }
                }

                Text(
                    text = turn.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor
                )

                if (turn.isSampleGuidance) {
                    Text(
                        text = "Illustrative local Socratic guidance",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
