package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.model.Discipline
import com.example.domain.model.VerificationStatus
import com.example.ui.components.MathFormattedText
import com.example.ui.components.MathSymbolBar
import com.example.ui.components.PhotoProblemEditor
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.ScholarCobaltDark
import com.example.ui.theme.cognivaColors
import com.example.ui.viewmodel.PhotoCaptureFlowState

@Composable
fun ProblemCaptureOverlay(
    flowState: PhotoCaptureFlowState,
    isStartingSession: Boolean,
    onCancel: () -> Unit,
    onCropConfirmed: (croppedUri: Uri, sourceUri: Uri, displayName: String) -> Unit,
    onReCrop: () -> Unit,
    onRetryAnalysis: () -> Unit,
    onSwitchToManual: () -> Unit,
    onConfirmProblem: (
        confirmedText: String,
        discipline: Discipline,
        croppedUri: Uri,
        displayName: String,
        extractionStatus: VerificationStatus,
        studentAttemptText: String?,
        isCheckMyWork: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    when (flowState) {
        PhotoCaptureFlowState.Idle -> Unit

        is PhotoCaptureFlowState.EditingPhoto -> {
            PhotoProblemEditor(
                sourceUri = flowState.sourceUri,
                displayName = flowState.displayName,
                onCancel = onCancel,
                onCropConfirmed = { croppedUri ->
                    onCropConfirmed(croppedUri, flowState.sourceUri, flowState.displayName)
                },
                modifier = modifier
            )
        }

        is PhotoCaptureFlowState.Analyzing -> {
            AnalyzingProblemBackdrop(
                croppedUri = flowState.croppedUri,
                onCancel = onCancel,
                modifier = modifier
            )
        }

        is PhotoCaptureFlowState.ReviewingOcr -> {
            DoesThisLookRightScreen(
                state = flowState,
                isStartingSession = isStartingSession,
                onCancel = onCancel,
                onReCrop = onReCrop,
                onConfirm = { text, discipline, attemptText, checkWork ->
                    onConfirmProblem(
                        text,
                        discipline,
                        flowState.croppedUri,
                        flowState.displayName,
                        flowState.extractionStatus,
                        attemptText,
                        checkWork
                    )
                },
                modifier = modifier
            )
        }

        is PhotoCaptureFlowState.Error -> {
            CaptureErrorScreen(
                croppedUri = flowState.croppedUri,
                errorMessage = flowState.message,
                onCancel = onCancel,
                onReCrop = onReCrop,
                onRetry = onRetryAnalysis,
                onTypeManually = onSwitchToManual,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun AnalyzingProblemBackdrop(
    croppedUri: Uri,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) { onCancel() }

    Box(modifier = modifier.fillMaxSize()) {
        val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(26.dp)
        } else {
            Modifier
        }
        AsyncImage(
            model = croppedUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(blurMod)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.74f))
        )

        IconButton(
            onClick = onCancel,
            modifier = Modifier
                .statusBarsPadding()
                .padding(16.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .align(Alignment.TopStart)
                .testTag("analyzing_cancel_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancel problem analysis",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                strokeWidth = 3.dp
            )
            Text(
                text = "Analyzing your problem",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DoesThisLookRightScreen(
    state: PhotoCaptureFlowState.ReviewingOcr,
    isStartingSession: Boolean,
    onCancel: () -> Unit,
    onReCrop: () -> Unit,
    onConfirm: (String, Discipline, String?, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = !isStartingSession) { onCancel() }

    var draftText by rememberSaveable(state.croppedUri.toString(), state.extractedText) {
        mutableStateOf(state.extractedText)
    }
    var draftAttempt by rememberSaveable(state.croppedUri.toString(), state.detectedAttemptText) {
        mutableStateOf(state.detectedAttemptText)
    }
    var isCheckMyWork by rememberSaveable(state.croppedUri.toString(), state.detectedAttemptText) {
        mutableStateOf(state.detectedAttemptText.isNotBlank())
    }
    var activeInputTarget by rememberSaveable(state.croppedUri.toString()) {
        mutableStateOf("problem")
    }
    var selectedDiscipline by rememberSaveable(state.croppedUri.toString()) {
        mutableStateOf(state.detectedDiscipline)
    }
    var isEditing by rememberSaveable(state.croppedUri.toString()) {
        mutableStateOf(state.extractedText.isBlank())
    }
    var showFullThumbnail by rememberSaveable(state.croppedUri.toString()) {
        mutableStateOf(false)
    }

    val accentBlue = if (MaterialTheme.colorScheme.background == com.example.ui.theme.NightScholarBg) {
        ScholarCobaltDark
    } else {
        ScholarCobalt
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                IconButton(
                    onClick = onCancel,
                    enabled = !isStartingSession,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("confirm_ocr_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close problem confirmation",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = "Does this look right?",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )

                // Scrollable middle confirmation card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Compact thumbnail + Re-crop + Discipline row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.clickable { showFullThumbnail = !showFullThumbnail }
                                ) {
                                    AsyncImage(
                                        model = state.croppedUri,
                                        contentDescription = "Cropped problem photo thumbnail",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Text(
                                        text = selectedDiscipline.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                TextButton(
                                    onClick = onReCrop,
                                    enabled = !isStartingSession,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Crop,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Re-crop")
                                }
                            }

                            if (showFullThumbnail) {
                                AsyncImage(
                                    model = state.croppedUri,
                                    contentDescription = "Expanded cropped problem image",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }

                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = !isCheckMyWork,
                                    onClick = { isCheckMyWork = false },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    enabled = !isStartingSession,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("ocr_mode_guide_button")
                                ) {
                                    Text("Guide from Start", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                SegmentedButton(
                                    selected = isCheckMyWork,
                                    onClick = { isCheckMyWork = true },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    enabled = !isStartingSession,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("ocr_mode_check_work_button")
                                ) {
                                    Text("Check My Work", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            if (isEditing) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                    label = { Text("Problem statement") },
                                    placeholder = { Text("Type or refine equations, numbers, and units...") },
                                    minLines = 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { if (it.isFocused) activeInputTarget = "problem" }
                                        .testTag("confirm_ocr_text_input")
                                )

                                AnimatedVisibility(visible = isCheckMyWork) {
                                    OutlinedTextField(
                                        value = draftAttempt,
                                        onValueChange = { draftAttempt = it },
                                        label = { Text("Your attempt / working") },
                                        placeholder = { Text("Review or type your solution steps so far...") },
                                        minLines = 3,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { if (it.isFocused) activeInputTarget = "attempt" }
                                            .testTag("confirm_ocr_attempt_input")
                                    )
                                }

                                MathSymbolBar(
                                    onInsertSymbol = { sym ->
                                        if (isCheckMyWork && activeInputTarget == "attempt") {
                                            draftAttempt += sym
                                        } else {
                                            draftText += sym
                                        }
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { isEditing = false },
                                        enabled = draftText.isNotBlank(),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Done Editing")
                                    }
                                }
                            } else {
                                MathFormattedText(
                                    text = draftText,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                AnimatedVisibility(visible = isCheckMyWork) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "Your Working to Check",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = accentBlue,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (draftAttempt.isNotBlank()) {
                                                MathFormattedText(
                                                    text = draftAttempt,
                                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            } else {
                                                Text(
                                                    text = "If your handwritten working wasn't separated automatically, tap Edit below to review or add your steps.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                if (state.extractionStatus != VerificationStatus.VERIFIED &&
                                    state.ambiguityNote.isNotBlank() &&
                                    !state.ambiguityNote.equals("none", ignoreCase = true)
                                ) {
                                    MathFormattedText(
                                        text = "Note: ${state.ambiguityNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { isEditing = true },
                                        enabled = !isStartingSession,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("edit_extracted_problem_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = null,
                                            tint = accentBlue,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Edit",
                                            color = accentBlue,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom full-width Confirm pill button
                Button(
                    onClick = {
                        onConfirm(
                            draftText,
                            selectedDiscipline,
                            draftAttempt.trim().takeIf { isCheckMyWork && it.isNotEmpty() },
                            isCheckMyWork
                        )
                    },
                    enabled = draftText.isNotBlank() && !isStartingSession,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentBlue,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .testTag("confirm_ocr_problem_button")
                ) {
                    if (isStartingSession) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (isCheckMyWork) "Checking Your Work…" else "Preparing Guided Steps…",
                            style = MaterialTheme.typography.titleMedium
                        )
                    } else {
                        Text(
                            text = if (isCheckMyWork) "Check My Work" else "Confirm",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptureErrorScreen(
    croppedUri: Uri,
    errorMessage: String,
    onCancel: () -> Unit,
    onReCrop: () -> Unit,
    onRetry: () -> Unit,
    onTypeManually: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) { onCancel() }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.cognivaColors.unavailable
                            )
                            Text(
                                text = "Could not analyze image",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }

                    AsyncImage(
                        model = croppedUri,
                        contentDescription = "Cropped image preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )

                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onReCrop,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Re-crop")
                        }
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }

                    TextButton(
                        onClick = onTypeManually,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Type Problem Manually Instead")
                    }
                }
            }
        }
    }
}
