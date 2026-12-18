package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.ProblemStepEntity
import com.example.domain.ai.ClarificationResponse
import com.example.domain.ai.StepDisputeResult
import com.example.domain.model.VerificationStatus
import com.example.ui.theme.cognivaColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun StepOverflowMenuButton(
    stepIndex: Int,
    isReadOnly: Boolean,
    enabled: Boolean,
    onClarify: (() -> Unit)?,
    onDispute: (() -> Unit)?,
    onRegenerate: (() -> Unit)?,
    onSpeak: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showClarify = onClarify != null
    val showDispute = !isReadOnly && onDispute != null
    val showRegenerate = !isReadOnly && onRegenerate != null
    val showSpeak = onSpeak != null
    if (!showClarify && !showDispute && !showRegenerate && !showSpeak) return

    var expanded by remember(stepIndex) { mutableStateOf(false) }

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("step_menu_button_$stepIndex")
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "More options for Step ${stepIndex + 1}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (showClarify) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Clarify step",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onClarify?.invoke()
                    },
                    modifier = Modifier.testTag("step_menu_clarify_$stepIndex")
                )
            }
            if (showDispute) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Dispute / double-check",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.FactCheck,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onDispute?.invoke()
                    },
                    modifier = Modifier.testTag("step_menu_dispute_$stepIndex")
                )
            }
            if (showRegenerate) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Regenerate step",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onRegenerate?.invoke()
                    },
                    modifier = Modifier.testTag("step_menu_regenerate_$stepIndex")
                )
            }
            if (showSpeak) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Read step aloud",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onSpeak?.invoke()
                    },
                    modifier = Modifier.testTag("step_menu_speak_$stepIndex")
                )
            }
        }
    }
}

private val QuickClarifyPrompts = listOf(
    "Show simpler intuition",
    "Why is this formula valid?",
    "Check the units"
)

@Composable
fun StepClarifyDialog(
    step: ProblemStepEntity,
    onDismiss: () -> Unit,
    onSubmitClarify: suspend (question: String) -> ClarificationResponse
) {
    val scope = rememberCoroutineScope()
    var question by remember(step.id) { mutableStateOf("") }
    var isLoading by remember(step.id) { mutableStateOf(false) }
    var response by remember(step.id) { mutableStateOf<ClarificationResponse?>(null) }

    fun submit(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty() || isLoading) return
        question = clean
        isLoading = true
        response = null
        scope.launch {
            try {
                response = onSubmitClarify(clean)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                response = ClarificationResponse(
                    explanationText = "Could not clarify this step: ${e.localizedMessage ?: "Unknown error"}",
                    comprehensionQuestion = "",
                    knowledgeComponentId = null,
                    sourceReference = null,
                    verificationStatus = VerificationStatus.FAILED,
                    isSampleGuidance = false
                )
            } finally {
                isLoading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Clarify Step ${step.stepIndex + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (step.title.isNotBlank()) {
                    MathFormattedText(
                        text = step.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Ask a quick read-only question about this step. Your progress and mastery score will not change.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickClarifyPrompts.forEach { preset ->
                        FilterChip(
                            selected = question == preset,
                            onClick = { submit(preset) },
                            enabled = !isLoading,
                            label = {
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    enabled = !isLoading,
                    label = { Text("Your question") },
                    placeholder = { Text("e.g., Why did we divide by 1500 here?") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("step_clarify_input")
                )

                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Explaining Step ${step.stepIndex + 1}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                response?.let { result ->
                    val isVerified = result.verificationStatus == VerificationStatus.VERIFIED
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isVerified) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.cognivaColors.unavailableContainer.copy(alpha = 0.6f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isVerified) {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                            } else {
                                MaterialTheme.cognivaColors.unavailable.copy(alpha = 0.35f)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isVerified) {
                                VerificationBadge(status = result.verificationStatus)
                            }
                            AcademicMarkdownMathText(
                                text = result.explanationText,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                color = if (isVerified) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.cognivaColors.unavailable
                                }
                            )
                            if (isVerified && !result.sourceReference.isNullOrBlank()) {
                                Text(
                                    text = "Source: ${result.sourceReference}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isVerified && result.comprehensionQuestion.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    MathFormattedText(
                                        text = "Quick check: ${result.comprehensionQuestion}",
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { submit(question) },
                enabled = !isLoading && question.isNotBlank(),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("step_clarify_submit")
            ) {
                Text(if (response == null) "Explain" else "Ask Again")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isLoading,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(if (response != null) "Close" else "Cancel")
            }
        }
    )
}

private val QuickDisputeReasons = listOf(
    "Arithmetic looks wrong",
    "Wrong sign or unit",
    "Wrong formula",
    "Missing assumption"
)

@Composable
fun StepDisputeDialog(
    step: ProblemStepEntity,
    onDismiss: () -> Unit,
    onSubmitDispute: suspend (concern: String) -> StepDisputeResult
) {
    val scope = rememberCoroutineScope()
    var concern by remember(step.id) { mutableStateOf("") }
    var isLoading by remember(step.id) { mutableStateOf(false) }
    var result by remember(step.id) { mutableStateOf<StepDisputeResult?>(null) }

    fun submit(note: String) {
        if (isLoading) return
        isLoading = true
        result = null
        scope.launch {
            try {
                result = onSubmitDispute(note.trim())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                result = StepDisputeResult(
                    errorFound = false,
                    verdictTitle = "Verification Failed",
                    explanationText = "Could not audit this step: ${e.localizedMessage ?: "Unknown error"}",
                    verificationStatus = VerificationStatus.FAILED,
                    errorMessage = e.localizedMessage
                )
            } finally {
                isLoading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Dispute / Double-Check Step ${step.stepIndex + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (step.title.isNotBlank()) {
                    MathFormattedText(
                        text = step.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Cogniva will independently re-check the math, formula, signs, and units against the original problem. If an error is verified, this step will be corrected in place.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickDisputeReasons.forEach { reason ->
                        FilterChip(
                            selected = concern == reason,
                            onClick = { concern = if (concern == reason) "" else reason },
                            enabled = !isLoading,
                            label = {
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = concern,
                    onValueChange = { concern = it },
                    enabled = !isLoading,
                    label = { Text("What looks suspicious? (optional)") },
                    placeholder = { Text("e.g., Should the denominator be 1.5 instead of 1500?") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("step_dispute_input")
                )

                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Auditing Step ${step.stepIndex + 1}…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                result?.let { verdict ->
                    val isVerified = verdict.verificationStatus == VerificationStatus.VERIFIED
                    val accentColor = when {
                        isVerified && verdict.errorFound -> MaterialTheme.cognivaColors.verified
                        isVerified -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.cognivaColors.unavailable
                    }
                    val containerColor = when {
                        isVerified && verdict.errorFound -> MaterialTheme.cognivaColors.verified.copy(alpha = 0.09f)
                        isVerified -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                        else -> MaterialTheme.cognivaColors.unavailableContainer.copy(alpha = 0.6f)
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = containerColor,
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isVerified) {
                                    Icon(
                                        imageVector = if (verdict.errorFound) {
                                            Icons.Outlined.CheckCircle
                                        } else {
                                            Icons.Rounded.Verified
                                        },
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (verdict.errorFound) {
                                            "Error Found & Corrected"
                                        } else {
                                            "Step Verified Correct"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = accentColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else {
                                    VerificationBadge(status = verdict.verificationStatus)
                                }
                            }

                            if (verdict.verdictTitle.isNotBlank()) {
                                Text(
                                    text = verdict.verdictTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            AcademicMarkdownMathText(
                                text = if (!isVerified && !verdict.errorMessage.isNullOrBlank()) {
                                    verdict.explanationText.ifBlank { verdict.errorMessage }
                                } else {
                                    verdict.explanationText
                                },
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                color = if (isVerified) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.cognivaColors.unavailable
                                }
                            )

                            if (isVerified && verdict.errorFound) {
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "This step card has been refreshed with the corrected work.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.cognivaColors.verified,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (result == null) {
                Button(
                    onClick = { submit(concern) },
                    enabled = !isLoading,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("step_dispute_submit")
                ) {
                    Text("Run Double-Check")
                }
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("step_dispute_done")
                ) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (result == null) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isLoading,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Cancel")
                }
            } else if (result?.verificationStatus != VerificationStatus.VERIFIED) {
                TextButton(
                    onClick = { submit(concern) },
                    enabled = !isLoading,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Retry")
                }
            }
        }
    )
}
