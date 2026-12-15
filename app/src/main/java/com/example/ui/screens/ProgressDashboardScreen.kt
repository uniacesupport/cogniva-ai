package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.LearningAttemptEntity
import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.model.AdaptiveRecommendation
import com.example.domain.model.ConceptMasterySummary
import com.example.domain.model.SessionState
import com.example.domain.model.VerificationStatus
import com.example.ui.components.MathFormattedText
import com.example.ui.components.MetricSummaryTile
import com.example.ui.components.ProfileAvatarButton
import com.example.ui.components.StaggeredCardEntrance
import com.example.ui.components.VerificationBadge
import java.util.Locale

@Composable
fun ProgressDashboardScreen(
    sessions: List<TutoringSessionEntity>,
    attempts: List<LearningAttemptEntity>,
    conceptMastery: List<ConceptMasterySummary>,
    recommendations: List<AdaptiveRecommendation>,
    auditLogs: List<AuditLogEntity>,
    aiStatus: VerificationStatus,
    userDisplayName: String,
    userPhotoUrl: String?,
    onOpenProfile: () -> Unit,
    onLaunchRecommendedPrompt: (String) -> Unit,
    onStartMistakeDrill: (misconception: String?) -> Unit = {},
    onStartConceptDrill: (kcId: String) -> Unit = {},
    onStartAdaptiveQuiz: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val completedSessions = sessions.count { it.sessionState == SessionState.SESSION_COMPLETED.name }
    val independentSessions = sessions.count {
        it.sessionState == SessionState.SESSION_COMPLETED.name && it.independentCompleted
    }
    val eligibleIndependent = attempts.filter { it.isEligibleIndependent }
    val independentCorrect = eligibleIndependent.count { it.isCorrect }
    val assistedAttempts = attempts.filter { !it.isEligibleIndependent }
    val assistedCorrect = assistedAttempts.count { it.isCorrect }

    val independentRateText = if (eligibleIndependent.isNotEmpty()) {
        val pct = (independentCorrect.toDouble() / eligibleIndependent.size) * 100.0
        String.format(Locale.US, "%.0f%%", pct)
    } else {
        "N/A"
    }

    val assistedRateText = if (assistedAttempts.isNotEmpty()) {
        val pct = (assistedCorrect.toDouble() / assistedAttempts.size) * 100.0
        String.format(Locale.US, "%.0f%%", pct)
    } else {
        "N/A"
    }

    val loggedMistakes = remember(attempts) {
        attempts.filter { !it.isCorrect && !it.misconceptionTag.isNullOrBlank() }
            .mapNotNull { it.misconceptionTag }
            .distinct()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Evidence-Based Mastery",
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.weight(1f)
                        )
                        ProfileAvatarButton(
                            displayName = userDisplayName,
                            photoUrl = userPhotoUrl,
                            onDarkSurface = false,
                            onClick = onOpenProfile
                        )
                    }
                    Text(
                        text = "Every metric below is computed strictly from logged attempts. Assisted hints are never counted as independent mastery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2x2 Transparent Metric Grid
            item {
                StaggeredCardEntrance(index = 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricSummaryTile(
                                label = "Independent Rate",
                                value = independentRateText,
                                subtitle = "$independentCorrect / ${eligibleIndependent.size} eligible attempts",
                                modifier = Modifier.weight(1f)
                            )
                            MetricSummaryTile(
                                label = "Assisted Rate",
                                value = assistedRateText,
                                subtitle = "$assistedCorrect / ${assistedAttempts.size} hinted attempts",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricSummaryTile(
                                label = "Sessions Started",
                                value = "${sessions.size}",
                                subtitle = "$completedSessions completed",
                                modifier = Modifier.weight(1f)
                            )
                            MetricSummaryTile(
                                label = "Independent Solves",
                                value = "$independentSessions",
                                subtitle = "Zero hints used",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Active Recall & Mistake Drills Section
            item {
                StaggeredCardEntrance(index = 1) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Active Recall & Mistake Drills",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (loggedMistakes.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = "${loggedMistakes.size} Mistake Pattern${if (loggedMistakes.size > 1) "s" else ""}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Test your grasp in rapid 2-minute diagnostic bursts. Pinpoint subtle misconceptions or verify boundary conditions without starting a full session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (loggedMistakes.isNotEmpty()) {
                            Text(
                                text = "Your Logged Mistake Patterns:",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (misconception in loggedMistakes.take(4)) {
                                    FilterChip(
                                        selected = false,
                                        onClick = { onStartMistakeDrill(misconception) },
                                        label = {
                                            MathFormattedText(
                                                text = "🎯 ${misconception.take(36)}${if (misconception.length > 36) "…" else ""}",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onStartAdaptiveQuiz,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("launch_adaptive_quiz_button")
                            ) {
                                Text("Adaptive Quiz", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onStartMistakeDrill(null) },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("launch_mistake_drill_button")
                            ) {
                                Text("Spot the Error", maxLines = 1)
                            }
                        }
                    }
                }
                }
            }

            // Adaptive Recommendations
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Adaptive Next Activities",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            if (recommendations.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No learning evidence logged yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Complete steps in the Study and Tutor tabs. Cogniva AI will recommend revisions, prerequisite reviews, or transfer problems based strictly on your actual performance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(recommendations) { rec ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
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
                                Text(
                                    text = rec.priorityLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (rec.verificationStatus == VerificationStatus.FAILED ||
                                    rec.verificationStatus == VerificationStatus.UNAVAILABLE
                                ) {
                                    VerificationBadge(status = rec.verificationStatus)
                                }
                            }
                            MathFormattedText(
                                text = rec.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            MathFormattedText(
                                text = rec.rationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { onLaunchRecommendedPrompt(rec.recommendedPrompt) },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("launch_recommendation_button")
                            ) {
                                Text("Start Guided Practice")
                            }
                        }
                    }
                }
            }

            // Concept Mastery Breakdown
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Analytics, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Concept Mastery Breakdown",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            if (conceptMastery.isEmpty()) {
                item {
                    Text(
                        text = "Attempt guided problem steps to record per-concept mastery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(conceptMastery, key = { it.knowledgeComponentId }) { summary ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MathFormattedText(
                                text = summary.conceptName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            MathFormattedText(
                                text = "${summary.discipline} · ${summary.topic}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val progress = ((summary.independentSuccessRate ?: 0.0) / 100.0).toFloat()
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                            )
                            Text(
                                text = "Independent: ${summary.independentlyCorrect}/${summary.eligibleIndependentAttempts}  ·  " +
                                    "Assisted: ${summary.assistedCorrect}/${summary.assistedAttempts}  ·  " +
                                    "Hints: ${summary.hintsRequested}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { onStartConceptDrill(summary.knowledgeComponentId) },
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("drill_concept_${summary.knowledgeComponentId}")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Quick Recall Drill")
                            }
                        }
                    }
                }
            }

            // ZeroMock & Verification Audit Trail
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "ZeroMock Verification Audit",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    VerificationBadge(status = aiStatus)
                }
            }

            items(auditLogs.take(12), key = { it.id }) { log ->
                val status = VerificationStatus.entries.firstOrNull { it.name == log.verificationStatus }
                    ?: VerificationStatus.UNVERIFIED
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${log.category} · ${log.eventName}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f)
                            )
                            VerificationBadge(status = status)
                        }
                        MathFormattedText(
                            text = log.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
