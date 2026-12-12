package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.SessionState
import com.example.domain.model.VerificationStatus
import com.example.ui.theme.StatusPartialAmber
import com.example.ui.theme.StatusPartialContainer
import com.example.ui.theme.StatusUnavailableContainer
import com.example.ui.theme.StatusUnavailableCrimson
import com.example.ui.theme.StatusUnverifiedContainer
import com.example.ui.theme.StatusUnverifiedSlate
import com.example.ui.theme.StatusVerifiedContainer
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.StixTwoMathFontFamily

@Composable
fun VerificationBadge(
    status: VerificationStatus,
    modifier: Modifier = Modifier
) {
    val (containerColor, contentColor, icon) = when (status) {
        VerificationStatus.VERIFIED ->
            Triple(StatusVerifiedContainer, StatusVerifiedGreen, Icons.Rounded.Verified)
        VerificationStatus.PARTIALLY_VERIFIED ->
            Triple(StatusPartialContainer, StatusPartialAmber, Icons.Rounded.WarningAmber)
        VerificationStatus.UNVERIFIED ->
            Triple(StatusUnverifiedContainer, StatusUnverifiedSlate, Icons.Outlined.Info)
        VerificationStatus.PENDING_REVIEW ->
            Triple(StatusPartialContainer, StatusPartialAmber, Icons.Rounded.HourglassTop)
        VerificationStatus.FAILED,
        VerificationStatus.UNAVAILABLE ->
            Triple(StatusUnavailableContainer, StatusUnavailableCrimson, Icons.Rounded.ErrorOutline)
    }

    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = status.label,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun AiCapabilityBanner(
    notice: String,
    status: VerificationStatus,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_capability_banner"),
        color = StatusPartialContainer.copy(alpha = 0.72f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, StatusPartialAmber.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "AI capability notice",
                tint = StatusPartialAmber,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "AI Capability Notice",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFF4A2C00)
                    )
                    VerificationBadge(status = status)
                }
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF4A2C00)
                )
            }
        }
    }
}

@Composable
fun SessionStateRibbon(
    sessionState: SessionState,
    currentStepIndex: Int,
    totalSteps: Int,
    pausedStepIndex: Int?,
    modifier: Modifier = Modifier
) {
    val isClarifying = sessionState == SessionState.CLARIFICATION_REQUESTED
    val isDone = sessionState == SessionState.SESSION_COMPLETED
    val containerColor = when {
        isDone -> StatusVerifiedContainer
        isClarifying -> StatusPartialContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when {
        isDone -> StatusVerifiedGreen
        isClarifying -> StatusPartialAmber
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = containerColor,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = when {
                        isDone -> Icons.Rounded.CheckCircle
                        isClarifying -> Icons.Outlined.PauseCircle
                        else -> Icons.Outlined.Info
                    },
                    contentDescription = sessionState.displayName,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = sessionState.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
            val progressLabel = when {
                pausedStepIndex != null -> "Paused at Step ${pausedStepIndex + 1}/$totalSteps"
                totalSteps > 0 -> "Step ${(currentStepIndex + 1).coerceAtMost(totalSteps)} of $totalSteps"
                else -> "Awaiting Confirmation"
            }
            Text(
                text = progressLabel,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}

@Composable
fun MathSymbolBar(
    onInsertSymbol: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val symbols = listOf("∫", "∑", "∂", "√", "θ", "π", "Δ", "²", "·", "×", "÷", "≤", "≥", "⊥")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        symbols.forEach { symbol ->
            AssistChip(
                onClick = { onInsertSymbol(symbol) },
                label = {
                    Text(
                        text = symbol,
                        fontFamily = StixTwoMathFontFamily,
                        style = MaterialTheme.typography.titleSmall
                    )
                },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("math_symbol_$symbol")
            )
        }
    }
}

@Composable
fun MetricSummaryTile(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.animateContentSize(animationSpec = tween(AcademicMotion.FAST_DURATION_MS)),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
