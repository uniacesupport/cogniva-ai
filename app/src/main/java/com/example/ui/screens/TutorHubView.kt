package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.SessionState
import com.example.ui.components.StaggeredCardEntrance
import com.example.ui.theme.NightScholarBg
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.ScholarCobaltDark
import com.example.ui.theme.cognivaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TutorHubView(
    sessions: List<TutoringSessionEntity>,
    onStartNewProblem: () -> Unit,
    onResumeSession: (sessionId: String) -> Unit,
    onReviewSession: (sessionId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hubSections = remember(sessions) {
        TutoringFlowSupport.partitionTutorHubSessions(sessions)
    }
    val duplicateInProgressTitles = remember(hubSections.inProgress) {
        hubSections.inProgress
            .groupingBy { (it.title.ifBlank { it.rawInputText }).trim().lowercase(Locale.ROOT) }
            .eachCount()
            .filterValues { it > 1 }
            .keys
    }
    val duplicateCompletedTitles = remember(hubSections.recentlyCompleted) {
        hubSections.recentlyCompleted
            .groupingBy { (it.title.ifBlank { it.rawInputText }).trim().lowercase(Locale.ROOT) }
            .eachCount()
            .filterValues { it > 1 }
            .keys
    }

    val accentBlue = if (MaterialTheme.colorScheme.background == NightScholarBg) {
        ScholarCobaltDark
    } else {
        ScholarCobalt
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("tutor_hub_screen"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "tutor_hub_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Tutor",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Guided step-by-step workspace",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "tutor_hub_hero") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = accentBlue.copy(alpha = 0.08f)
                    ),
                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.2f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Psychology,
                                contentDescription = null,
                                tint = accentBlue,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = "What would you like to learn?",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Start a new problem and learn through guided, step-by-step reasoning.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onStartNewProblem,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("tutor_hub_start_new_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Start New Problem")
                        }
                    }
                }
            }

            if (hubSections.inProgress.isNotEmpty()) {
                item(key = "section_continue_learning") {
                    TutorHubSectionHeader(
                        title = "Continue Learning",
                        count = hubSections.inProgress.size,
                        accentColor = accentBlue
                    )
                }

                itemsIndexed(
                    items = hubSections.inProgress,
                    key = { _, session -> "in_progress_${session.id}" }
                ) { index, session ->
                    val titleKey = (session.title.ifBlank { session.rawInputText }).trim().lowercase(Locale.ROOT)
                    StaggeredCardEntrance(index = index) {
                        TutorHubSessionCard(
                            session = session,
                            isCompleted = false,
                            accentColor = accentBlue,
                            actionLabel = "Resume Session",
                            showTimestamp = titleKey in duplicateInProgressTitles,
                            onClick = { onResumeSession(session.id) },
                            testTag = "tutor_hub_resume_${session.id}"
                        )
                    }
                }
            }

            if (hubSections.recentlyCompleted.isNotEmpty()) {
                item(key = "section_recently_completed") {
                    Spacer(modifier = Modifier.height(4.dp))
                    TutorHubSectionHeader(
                        title = "Recently Completed",
                        count = hubSections.recentlyCompleted.size,
                        accentColor = MaterialTheme.cognivaColors.verified
                    )
                }

                itemsIndexed(
                    items = hubSections.recentlyCompleted,
                    key = { _, session -> "completed_${session.id}" }
                ) { index, session ->
                    val titleKey = (session.title.ifBlank { session.rawInputText }).trim().lowercase(Locale.ROOT)
                    StaggeredCardEntrance(index = index) {
                        TutorHubSessionCard(
                            session = session,
                            isCompleted = true,
                            accentColor = MaterialTheme.cognivaColors.verified,
                            actionLabel = "Review Session",
                            showTimestamp = titleKey in duplicateCompletedTitles,
                            onClick = { onReviewSession(session.id) },
                            testTag = "tutor_hub_review_${session.id}"
                        )
                    }
                }
            }

            if (hubSections.inProgress.isEmpty() && hubSections.recentlyCompleted.isEmpty()) {
                item(key = "tutor_hub_empty_hint") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Your in-progress and completed tutoring sessions will appear here so you can resume or review anytime.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "tutor_hub_bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun TutorHubSectionHeader(
    title: String,
    count: Int,
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Surface(
            color = accentColor.copy(alpha = 0.12f),
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun TutorHubSessionCard(
    session: TutoringSessionEntity,
    isCompleted: Boolean,
    accentColor: Color,
    actionLabel: String,
    showTimestamp: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val contextLabel = session.course?.takeIf { it.isNotBlank() } ?: session.discipline
    val progressLabel = remember(session) {
        TutoringFlowSupport.buildSessionProgressLabel(session)
    }
    val progressFraction = remember(session.sessionState, session.currentStepIndex, session.totalSteps) {
        TutoringFlowSupport.computeSessionProgressFraction(session)
    }
    val isFinalVerification = !isCompleted && session.sessionState == SessionState.INDEPENDENT_CHECK.name
    val pillLabel = when {
        isCompleted -> "Completed"
        isFinalVerification -> "Final Verification"
        else -> "In Progress"
    }
    val pillColor = if (isFinalVerification) {
        MaterialTheme.colorScheme.tertiary
    } else {
        accentColor
    }
    val updatedLabel = remember(session.updatedAt, showTimestamp) {
        if (!showTimestamp) null
        else SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(Date(session.updatedAt))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = contextLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = pillColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isCompleted) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = pillColor,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = pillColor
                        )
                    }
                }
            }

            Text(
                text = session.title.ifBlank { session.confirmedProblemText.ifBlank { session.rawInputText } },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = progressLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (updatedLabel != null) {
                Text(
                    text = "Updated $updatedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isCompleted && session.totalSteps > 0) {
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = pillColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
