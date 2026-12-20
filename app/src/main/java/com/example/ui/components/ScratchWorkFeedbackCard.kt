package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ai.ScratchWorkCheckResult
import com.example.domain.ai.ScratchWorkVerdict
import com.example.ui.theme.cognivaColors

/**
 * Displays live Vision-AI feedback for a student's uploaded handwritten scratch-work photo.
 * Uses semantic theme tokens for high contrast in both light and dark modes.
 */
@Composable
fun ScratchWorkFeedbackCard(
    isChecking: Boolean,
    result: ScratchWorkCheckResult?,
    onDismiss: () -> Unit,
    photoUriString: String? = null,
    modifier: Modifier = Modifier
) {
    if (!isChecking && result == null) return
    val semantic = MaterialTheme.cognivaColors

    if (isChecking) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("scratch_work_loading_card")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!photoUriString.isNullOrBlank()) {
                    AsyncImage(
                        model = photoUriString,
                        contentDescription = "Captured scratch-work photo preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("scratch_work_loading_preview")
                    )
                }
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Reading your handwritten work and checking for the first mistake…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        return
    }

    val safeResult = result ?: return
    val (container, accent, icon) = when {
        !safeResult.success -> Triple(
            semantic.unavailableContainer,
            semantic.unavailable,
            Icons.Outlined.ErrorOutline
        )
        safeResult.verdict == ScratchWorkVerdict.CORRECT -> Triple(
            semantic.verifiedContainer,
            semantic.verified,
            Icons.Rounded.CheckCircle
        )
        safeResult.verdict == ScratchWorkVerdict.PARTIAL -> Triple(
            semantic.partialContainer,
            semantic.partial,
            Icons.Outlined.HelpOutline
        )
        safeResult.verdict == ScratchWorkVerdict.ERROR_FOUND -> Triple(
            semantic.unavailableContainer,
            semantic.unavailable,
            Icons.Outlined.ErrorOutline
        )
        else -> Triple(
            semantic.unverifiedContainer,
            semantic.unverified,
            Icons.Outlined.HelpOutline
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("scratch_work_feedback_card")
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (safeResult.success) {
                        "Scratch Work · ${safeResult.verdict.label}"
                    } else {
                        "Scratch Work Check Unavailable"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("scratch_work_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss scratch-work feedback",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!photoUriString.isNullOrBlank()) {
                    AsyncImage(
                        model = photoUriString,
                        contentDescription = "Submitted scratch-work photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("scratch_work_photo_preview")
                    )
                }
                if (!safeResult.success) {
                    Text(
                        text = safeResult.errorMessage ?: "Could not analyze the uploaded photo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent
                    )
                } else {
                    if (safeResult.transcribedWork.isNotBlank()) {
                        MathFormattedText(
                            text = "Read: ${safeResult.transcribedWork}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (safeResult.firstErrorStep.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                        ) {
                            MathFormattedText(
                                text = "Check line: ${safeResult.firstErrorStep}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                    if (safeResult.diagnosis.isNotBlank()) {
                        MathFormattedText(
                            text = safeResult.diagnosis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (safeResult.hintToFix.isNotBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = semantic.partial,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            MathFormattedText(
                                text = safeResult.hintToFix,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
