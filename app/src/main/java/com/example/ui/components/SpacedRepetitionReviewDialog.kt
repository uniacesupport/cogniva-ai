package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.domain.engine.ReviewQuality
import com.example.domain.engine.SpacedRepetitionEngine
import com.example.domain.engine.SpacedRepetitionItem
import com.example.domain.model.ConceptStruggleProfile
import com.example.domain.model.ErrorCategory

@Composable
fun DailySpacedReviewDialog(
    queue: List<SpacedRepetitionItem>,
    currentIndex: Int,
    showAnswer: Boolean,
    showHint: Boolean,
    struggleProfiles: List<ConceptStruggleProfile>,
    onToggleHint: () -> Unit,
    onRevealAnswer: () -> Unit,
    onGrade: (SpacedRepetitionItem, ReviewQuality) -> Unit,
    onEditCard: (itemId: String, frontPrompt: String, backAnswer: String, hint: String) -> Unit = { _, _, _, _ -> },
    onDismissCard: (itemId: String) -> Unit = {},
    onLaunchTargetedQuiz: ((ConceptStruggleProfile) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val currentItem = queue.getOrNull(currentIndex)
    val matchedProfile = remember(currentItem?.conceptKey, struggleProfiles) {
        currentItem?.let { item -> struggleProfiles.firstOrNull { it.conceptKey == item.conceptKey } }
    }

    var isEditing by remember(currentItem?.id) { mutableStateOf(false) }
    var editFront by remember(currentItem?.id) {
        val text = currentItem?.frontPrompt.orEmpty()
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    var editBack by remember(currentItem?.id) {
        val text = currentItem?.backAnswer.orEmpty()
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    var editHint by remember(currentItem?.id) {
        val text = currentItem?.hint.orEmpty()
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    var activeEditField by remember(currentItem?.id) { mutableStateOf("front") }

    LaunchedEffect(currentItem?.id, currentItem?.updatedAtMillis) {
        if (currentItem != null && !isEditing) {
            editFront = TextFieldValue(currentItem.frontPrompt, TextRange(currentItem.frontPrompt.length))
            editBack = TextFieldValue(currentItem.backAnswer, TextRange(currentItem.backAnswer.length))
            editHint = TextFieldValue(currentItem.hint, TextRange(currentItem.hint.length))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (currentItem != null) {
                        "Daily Review (${currentIndex + 1}/${queue.size})"
                    } else {
                        "Daily Review Complete"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                if (currentItem != null && !isEditing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { isEditing = true },
                            modifier = Modifier.testTag("daily_review_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit review card",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDismissCard(currentItem.id) },
                            modifier = Modifier.testTag("daily_review_dismiss_card_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Dismiss review card",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        text = {
            if (currentItem == null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "You reviewed all ${queue.size} due concept card(s). Intervals have been updated using struggle-weighted SM-2 scheduling.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else if (isEditing) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Customize this review card",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = editFront,
                        onValueChange = { editFront = it },
                        label = { Text("Prompt") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) activeEditField = "front" }
                            .testTag("edit_card_front_input")
                    )
                    OutlinedTextField(
                        value = editBack,
                        onValueChange = { editBack = it },
                        label = { Text("Correct approach / answer") },
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) activeEditField = "back" }
                            .testTag("edit_card_back_input")
                    )
                    OutlinedTextField(
                        value = editHint,
                        onValueChange = { editHint = it },
                        label = { Text("Hint (optional)") },
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) activeEditField = "hint" }
                            .testTag("edit_card_hint_input")
                    )
                    ContextualStemMathToolbar(
                        collapsible = true,
                        initiallyExpanded = false,
                        onInsertSymbol = { sym ->
                            when (activeEditField) {
                                "back" -> editBack = insertSymbolIntoFieldValue(editBack, sym)
                                "hint" -> editHint = insertSymbolIntoFieldValue(editHint, sym)
                                else -> editFront = insertSymbolIntoFieldValue(editFront, sym)
                            }
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { isEditing = false },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onEditCard(
                                    currentItem.id,
                                    editFront.text,
                                    editBack.text,
                                    editHint.text
                                )
                                isEditing = false
                            },
                            enabled = editFront.text.isNotBlank() && editBack.text.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("edit_card_save_button")
                        ) {
                            Text("Save Card")
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${currentItem.discipline} · ${currentItem.conceptName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (currentItem.isAutoGenerated) {
                        val categoryLabel = ErrorCategory.fromNameOrNull(currentItem.errorCategory)?.label
                            ?: "Mistake Focus"
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = "Auto-Mistake Card · $categoryLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (currentItem.editedByStudent) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "Edited",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MathFormattedText(
                            text = currentItem.frontPrompt,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(14.dp)
                        )
                    }

                    if (currentItem.hint.isNotBlank() && !showAnswer) {
                        TextButton(
                            onClick = onToggleHint,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(if (showHint) "Hide Hint" else "Show Hint")
                        }
                        AnimatedVisibility(visible = showHint) {
                            MathFormattedText(
                                text = currentItem.hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (!showAnswer) {
                        Button(
                            onClick = onRevealAnswer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("daily_review_reveal_button")
                        ) {
                            Text("Show Answer")
                        }
                    } else {
                        HorizontalDivider()
                        Text(
                            text = "Correct Approach & Explanation",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary
                        )
                        MathFormattedText(
                            text = currentItem.backAnswer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        currentItem.formulaNote?.takeIf { it.isNotBlank() }?.let { formula ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                MathFormattedText(
                                    text = formula,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (matchedProfile != null && onLaunchTargetedQuiz != null && currentItem.isAutoGenerated) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onLaunchTargetedQuiz(matchedProfile)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("daily_review_launch_quiz_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Quiz,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Practice Targeted Mistake Quiz")
                            }
                        }

                        Text(
                            text = "How well did you recall this?",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val againLabel = SpacedRepetitionEngine.previewNextIntervalLabel(currentItem, ReviewQuality.AGAIN, matchedProfile)
                                val hardLabel = SpacedRepetitionEngine.previewNextIntervalLabel(currentItem, ReviewQuality.HARD, matchedProfile)
                                OutlinedButton(
                                    onClick = { onGrade(currentItem, ReviewQuality.AGAIN) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("daily_review_grade_again")
                                ) {
                                    Text("Missed\n$againLabel", maxLines = 2)
                                }
                                OutlinedButton(
                                    onClick = { onGrade(currentItem, ReviewQuality.HARD) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("daily_review_grade_hard")
                                ) {
                                    Text("Hard\n$hardLabel", maxLines = 2)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val goodLabel = SpacedRepetitionEngine.previewNextIntervalLabel(currentItem, ReviewQuality.GOOD, matchedProfile)
                                val easyLabel = SpacedRepetitionEngine.previewNextIntervalLabel(currentItem, ReviewQuality.EASY, matchedProfile)
                                Button(
                                    onClick = { onGrade(currentItem, ReviewQuality.GOOD) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("daily_review_grade_good")
                                ) {
                                    Text("Good\n$goodLabel", maxLines = 2)
                                }
                                Button(
                                    onClick = { onGrade(currentItem, ReviewQuality.EASY) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("daily_review_grade_easy")
                                ) {
                                    Text("Mastered\n$easyLabel", maxLines = 2)
                                }
                            }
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
                Text(if (currentItem == null) "Done" else "Close")
            }
        }
    )
}
