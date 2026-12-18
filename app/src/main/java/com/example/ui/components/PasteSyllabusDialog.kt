package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.engine.SyllabusBulletMode
import com.example.domain.engine.SyllabusOutlineParser
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PasteSyllabusDialog(
    hasExistingModules: Boolean,
    existingUnitCount: Int,
    isAiAvailable: Boolean,
    onDismiss: () -> Unit,
    onImportUnits: (units: List<CourseCurriculumUnit>, replaceExisting: Boolean, usedAiFormat: Boolean) -> Unit,
    onFormatWithAi: (suspend (rawText: String) -> Result<List<CourseCurriculumUnit>>)? = null
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var rawText by remember { mutableStateOf("") }
    var bulletMode by remember { mutableStateOf(SyllabusBulletMode.NEST_IN_DESCRIPTION) }
    var replaceExisting by remember { mutableStateOf(!hasExistingModules) }
    var aiOverrideUnits by remember { mutableStateOf<List<CourseCurriculumUnit>?>(null) }
    var isFormattingWithAi by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var showFullPreview by remember { mutableStateOf(true) }

    val startUnitNumber = if (replaceExisting || !hasExistingModules) 1 else existingUnitCount + 1

    val instantParsed = remember(rawText, bulletMode, startUnitNumber) {
        SyllabusOutlineParser.parse(
            rawText = rawText,
            bulletMode = bulletMode,
            startingUnitNumber = startUnitNumber
        )
    }

    val effectiveUnits = aiOverrideUnits ?: instantParsed.units
    val effectiveSubtopicCount = remember(effectiveUnits) { effectiveUnits.sumOf { it.skills.size } }
    val usedAi = aiOverrideUnits != null

    Dialog(
        onDismissRequest = { if (!isFormattingWithAi) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val insets = WindowInsets.navigationBars.union(WindowInsets.ime).union(WindowInsets.statusBars)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .windowInsetsPadding(insets)
                .testTag("paste_syllabus_dialog")
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Paste Syllabus",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Convert units, numbered subtopics, and bullets into a structured draft.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isFormattingWithAi,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("paste_syllabus_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close Paste Syllabus"
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Scrollable body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Quick Paste & Clear actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text.orEmpty()
                                if (pasted.isNotBlank()) {
                                    rawText = pasted
                                    aiOverrideUnits = null
                                    aiError = null
                                }
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("paste_syllabus_clipboard_button")
                        ) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste from Clipboard")
                        }

                        if (rawText.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    rawText = ""
                                    aiOverrideUnits = null
                                    aiError = null
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("paste_syllabus_clear_button")
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }

                    // Multi-line syllabus input
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = {
                            rawText = it
                            aiOverrideUnits = null
                            aiError = null
                        },
                        label = { Text("Course Syllabus Outline") },
                        placeholder = {
                            Text(
                                "1. Forces\n" +
                                    "1.1 Definition of force and applied mechanics\n" +
                                    "1.8 Force systems:\n" +
                                    "• Collinear forces\n" +
                                    "• Coplanar forces\n" +
                                    "2. Moments\n" +
                                    "2.1 Definition of moment of a force"
                            )
                        },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_syllabus_input")
                    )

                    // Bullet handling options
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Nested Bullet Lists",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = bulletMode == SyllabusBulletMode.NEST_IN_DESCRIPTION,
                                onClick = {
                                    bulletMode = SyllabusBulletMode.NEST_IN_DESCRIPTION
                                    aiOverrideUnits = null
                                },
                                label = { Text("Keep inside subtopic notes") },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("paste_bullet_mode_nest")
                            )
                            FilterChip(
                                selected = bulletMode == SyllabusBulletMode.SEPARATE_SUBTOPICS,
                                onClick = {
                                    bulletMode = SyllabusBulletMode.SEPARATE_SUBTOPICS
                                    aiOverrideUnits = null
                                },
                                label = { Text("Split into subtopics") },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("paste_bullet_mode_split")
                            )
                        }
                    }

                    // Replace vs Append mode when draft already has modules
                    if (hasExistingModules) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Import Mode",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = replaceExisting,
                                    onClick = {
                                        replaceExisting = true
                                        aiOverrideUnits = null
                                    },
                                    label = { Text("Replace current draft") },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("paste_import_mode_replace")
                                )
                                FilterChip(
                                    selected = !replaceExisting,
                                    onClick = {
                                        replaceExisting = false
                                        aiOverrideUnits = null
                                    },
                                    label = { Text("Append after Unit $existingUnitCount") },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("paste_import_mode_append")
                                )
                            }
                        }
                    }

                    // Optional AI Cleanup for unstructured/messy text
                    if (rawText.isNotBlank() && onFormatWithAi != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isFormattingWithAi = true
                                        aiError = null
                                        onFormatWithAi(rawText)
                                            .onSuccess { formatted ->
                                                val renumbered = if (!replaceExisting && hasExistingModules) {
                                                    formatted.mapIndexed { idx, unit ->
                                                        val newNum = existingUnitCount + idx + 1
                                                        unit.copy(unitNumber = newNum)
                                                    }
                                                } else {
                                                    formatted
                                                }
                                                aiOverrideUnits = renumbered
                                                showFullPreview = true
                                            }
                                            .onFailure { err ->
                                                aiError = err.localizedMessage
                                                    ?: "Cogniva AI could not format this syllabus right now."
                                            }
                                        isFormattingWithAi = false
                                    }
                                },
                                enabled = isAiAvailable && !isFormattingWithAi,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("paste_syllabus_ai_format_button")
                            ) {
                                if (isFormattingWithAi) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Formatting with Cogniva AI…")
                                } else {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Format Messy Text with AI")
                                }
                            }
                        }
                    }

                    aiError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    // Live parsed preview card
                    AnimatedVisibility(visible = effectiveUnits.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paste_syllabus_preview_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (usedAi || instantParsed.isStructured) {
                                                Icons.Outlined.CheckCircle
                                            } else {
                                                Icons.Outlined.WarningAmber
                                            },
                                            contentDescription = null,
                                            tint = if (usedAi || instantParsed.isStructured) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.tertiary
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = buildString {
                                                append("Detected ${effectiveUnits.size} unit")
                                                if (effectiveUnits.size != 1) append("s")
                                                append(" · $effectiveSubtopicCount subtopic")
                                                if (effectiveSubtopicCount != 1) append("s")
                                                if (!usedAi && instantParsed.nestedBulletCount > 0) {
                                                    append(" · ${instantParsed.nestedBulletCount} bullets")
                                                }
                                                if (usedAi) append(" (AI)")
                                            },
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    TextButton(
                                        onClick = { showFullPreview = !showFullPreview },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text(if (showFullPreview) "Hide" else "Preview")
                                    }
                                }

                                if (!usedAi && instantParsed.warnings.isNotEmpty()) {
                                    instantParsed.warnings.forEach { warn ->
                                        Text(
                                            text = warn,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = showFullPreview) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 260.dp)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        effectiveUnits.forEach { unit ->
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "${unit.unitNumber}. ${unit.title}",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (unit.skills.isEmpty()) {
                                                    Text(
                                                        text = "(No subtopics parsed under this unit yet)",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                } else {
                                                    unit.skills.forEach { skill ->
                                                        Text(
                                                            text = skill.name,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(start = 10.dp)
                                                        )
                                                        if (skill.description.isNotBlank()) {
                                                            Text(
                                                                text = skill.description,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.padding(start = 18.dp)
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer action buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isFormattingWithAi,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onImportUnits(effectiveUnits, replaceExisting || !hasExistingModules, usedAi)
                        },
                        enabled = !isFormattingWithAi && effectiveUnits.isNotEmpty(),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("paste_syllabus_import_button")
                    ) {
                        Text(
                            if (replaceExisting || !hasExistingModules) {
                                "Import into Draft"
                            } else {
                                "Append ${effectiveUnits.size} Unit${if (effectiveUnits.size == 1) "" else "s"}"
                            }
                        )
                    }
                }
            }
        }
    }
}
