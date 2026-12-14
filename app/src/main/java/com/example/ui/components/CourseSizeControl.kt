package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ai.CourseUnitScope
import com.example.domain.ai.CurriculumDepth
import kotlin.math.roundToInt

/**
 * Shared Course Size & Scope control used identically in Student course creation/review
 * and Admin Studio draft curriculum generation.
 *
 * - Uses a snapped 3-stop discrete slider (`Overview` · `Balanced` · `Deep Dive`) with
 *   directly tappable stop labels and honest skill-density hints.
 * - Exposes optional `Unit Scope` (`Auto` · `Compact` · `Standard` · `Full Course`) only
 *   when auto-scoping an open-ended topic without an uploaded/pasted outline.
 * - Supports `requireApplyConfirmation = true` on existing outlines/drafts so dragging
 *   never fires wasted Gemini calls mid-drag or silently discards manual edits.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseSizeControlCard(
    selectedDepth: CurriculumDepth,
    onDepthSelected: (CurriculumDepth) -> Unit,
    selectedUnitScope: CourseUnitScope,
    onUnitScopeSelected: (CourseUnitScope) -> Unit,
    showUnitScope: Boolean,
    preservedUnitCount: Int? = null,
    enabled: Boolean = true,
    requireApplyConfirmation: Boolean = false,
    hasPendingChange: Boolean = false,
    onApply: (() -> Unit)? = null,
    onReset: (() -> Unit)? = null,
    title: String = "Course Size",
    testTagPrefix: String = "course_size",
    modifier: Modifier = Modifier
) {
    val sliderTarget = selectedDepth.stopIndex.toFloat()
    val animatedSliderPos by animateFloatAsState(
        targetValue = sliderTarget,
        animationSpec = tween(durationMillis = AcademicMotion.FAST_DURATION_MS, easing = FastOutSlowInEasing),
        label = "${testTagPrefix}_slider_pos"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header row: label + dynamic live density badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            AnimatedContent(
                targetState = "${selectedDepth.label} · ${selectedDepth.shortHint}",
                transitionSpec = { AcademicMotion.stepStatusContentTransform() },
                label = "${testTagPrefix}_density_label"
            ) { summary ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Snapped 3-stop discrete slider
        Slider(
            value = animatedSliderPos,
            onValueChange = { raw ->
                val snapped = CurriculumDepth.fromIndex(raw.roundToInt())
                if (snapped != selectedDepth) {
                    onDepthSelected(snapped)
                }
            },
            valueRange = 0f..CurriculumDepth.entries.lastIndex.toFloat(),
            steps = (CurriculumDepth.entries.size - 2).coerceAtLeast(0),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
                inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .semantics {
                    contentDescription = "$title slider set to ${selectedDepth.label}, ${selectedDepth.shortHint}"
                }
                .testTag("${testTagPrefix}_slider")
        )

        // Directly tappable labeled stops under the slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CurriculumDepth.entries.forEach { depthOption ->
                val isSelected = selectedDepth == depthOption
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = AcademicMotion.FAST_DURATION_MS),
                    label = "${testTagPrefix}_stop_color_${depthOption.name}"
                )
                val align = when (depthOption.stopIndex) {
                    0 -> TextAlign.Start
                    CurriculumDepth.entries.lastIndex -> TextAlign.End
                    else -> TextAlign.Center
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(enabled = enabled) {
                            if (depthOption != selectedDepth) {
                                onDepthSelected(depthOption)
                            }
                        }
                        .testTag("${testTagPrefix}_stop_${depthOption.name.lowercase()}"),
                    horizontalAlignment = when (depthOption.stopIndex) {
                        0 -> Alignment.Start
                        CurriculumDepth.entries.lastIndex -> Alignment.End
                        else -> Alignment.CenterHorizontally
                    }
                ) {
                    Text(
                        text = depthOption.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = labelColor,
                        textAlign = align,
                        maxLines = 1
                    )
                    Text(
                        text = depthOption.shortHint,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isSelected) 0.9f else 0.65f)
                        ),
                        textAlign = align,
                        maxLines = 1
                    )
                }
            }
        }

        // Unit Scope selector (only for open-ended / auto-scoped generation) OR outline-preservation badge
        if (showUnitScope) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Unit Scope",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CourseUnitScope.entries.forEach { scopeOption ->
                        val isSelected = selectedUnitScope == scopeOption
                        val bgColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            animationSpec = tween(durationMillis = AcademicMotion.FAST_DURATION_MS),
                            label = "${testTagPrefix}_scope_bg_${scopeOption.name}"
                        )
                        val borderColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            },
                            animationSpec = tween(durationMillis = AcademicMotion.FAST_DURATION_MS),
                            label = "${testTagPrefix}_scope_border_${scopeOption.name}"
                        )
                        Surface(
                            color = bgColor,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(if (isSelected) 1.25.dp else 1.dp, borderColor),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable(enabled = enabled) {
                                    if (scopeOption != selectedUnitScope) {
                                        onUnitScopeSelected(scopeOption)
                                    }
                                }
                                .testTag("${testTagPrefix}_scope_${scopeOption.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = scopeOption.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = scopeOption.shortHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Text(
                text = if (preservedUnitCount != null && preservedUnitCount > 0) {
                    "All $preservedUnitCount units preserved — adjusts skill detail per unit only."
                } else {
                    "Outline detected — adjusts skill detail without dropping topics."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Explicit Apply / Reset confirmation bar on existing outlines or drafts
        AnimatedVisibility(
            visible = requireApplyConfirmation && hasPendingChange && onApply != null,
            enter = fadeIn(tween(180)) + expandVertically(tween(200, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(140)) + shrinkVertically(tween(160, easing = FastOutSlowInEasing))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onReset != null) {
                    TextButton(
                        onClick = onReset,
                        enabled = enabled,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("${testTagPrefix}_reset_button")
                    ) {
                        Text("Reset")
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Button(
                    onClick = { onApply?.invoke() },
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("${testTagPrefix}_apply_button")
                ) {
                    Text(
                        text = "Apply ${selectedDepth.label}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
