package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CatalogCourse
import com.example.domain.model.CatalogFaculty
import com.example.domain.model.OnboardingResolver
import com.example.domain.model.OnboardingStartAction
import com.example.ui.components.AcademicMotion
import com.example.ui.components.rememberInteractiveCardMotion
import com.example.ui.components.subtlePressScale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    displayName: String,
    faculties: List<CatalogFaculty>,
    courses: List<CatalogCourse>,
    isCatalogLoading: Boolean,
    catalogError: String?,
    initialSelectedFacultyIds: List<String>,
    initialStartAction: OnboardingStartAction,
    isSaving: Boolean,
    isCustomizingExisting: Boolean = false,
    onSkip: () -> Unit,
    onComplete: (selectedFacultyIds: List<String>, startAction: OnboardingStartAction) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = !isSaving) { onSkip() }

    val activeFaculties = remember(faculties) {
        faculties.filter { !it.isArchived }.sortedBy { it.displayOrder }
    }
    val publishedCountByFaculty = remember(courses) {
        courses
            .filter { it.isPublished && !it.isArchived && !it.publishedVersionId.isNullOrBlank() }
            .groupingBy { it.facultyId }
            .eachCount()
    }

    var selectedFacultyIds by rememberSaveable(initialSelectedFacultyIds) {
        mutableStateOf(initialSelectedFacultyIds.toList())
    }
    var selectedAction by rememberSaveable(initialStartAction) {
        mutableStateOf(initialStartAction)
    }

    val firstName = remember(displayName) {
        OnboardingResolver.firstNameFromDisplayName(displayName)
    }

    val heading = when {
        isCustomizingExisting -> "Your learning focus"
        firstName != null -> "Welcome, $firstName"
        else -> "Welcome to Cogniva"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
        ) {
            // Top bar with subtle Skip action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = if (isCustomizingExisting) "Preferences" else "Quick setup",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                TextButton(
                    onClick = onSkip,
                    enabled = !isSaving,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("onboarding_skip_button")
                ) {
                    Text(if (isCustomizingExisting) "Cancel" else "Skip")
                }
            }

            // Scrollable body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Pick the subjects you're studying so Home starts with the right courses. You can change this anytime.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Section 1: Live catalog subjects
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Subjects of interest",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (selectedFacultyIds.isEmpty()) "Optional" else "${selectedFacultyIds.size} selected",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedFacultyIds.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }

                    when {
                        isCatalogLoading && activeFaculties.isEmpty() -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Loading live subjects from catalog…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        activeFaculties.isEmpty() -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = catalogError?.takeIf { it.isNotBlank() }
                                        ?: "No published subject categories are available yet. You can still continue and explore anytime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        else -> {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                activeFaculties.forEach { faculty ->
                                    val selected = faculty.id in selectedFacultyIds
                                    val count = publishedCountByFaculty[faculty.id] ?: 0
                                    val chipLabel = if (count > 0) "${faculty.name} · $count" else faculty.name
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            selectedFacultyIds = if (selected) {
                                                selectedFacultyIds - faculty.id
                                            } else {
                                                selectedFacultyIds + faculty.id
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        },
                                        leadingIcon = if (selected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else null,
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("onboarding_subject_${faculty.id}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Section 2: Quick start intent
                if (!isCustomizingExisting) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Where would you like to start?",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        StartActionOptionCard(
                            action = OnboardingStartAction.SOLVE_PROBLEM,
                            icon = Icons.Outlined.Psychology,
                            selected = selectedAction == OnboardingStartAction.SOLVE_PROBLEM,
                            onClick = { selectedAction = OnboardingStartAction.SOLVE_PROBLEM }
                        )
                        StartActionOptionCard(
                            action = OnboardingStartAction.BROWSE_COURSES,
                            icon = Icons.Outlined.MenuBook,
                            selected = selectedAction == OnboardingStartAction.BROWSE_COURSES,
                            onClick = { selectedAction = OnboardingStartAction.BROWSE_COURSES }
                        )
                        StartActionOptionCard(
                            action = OnboardingStartAction.CREATE_COURSE,
                            icon = Icons.Outlined.AutoAwesome,
                            selected = selectedAction == OnboardingStartAction.CREATE_COURSE,
                            onClick = { selectedAction = OnboardingStartAction.CREATE_COURSE }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Pinned bottom CTA
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Button(
                    onClick = { onComplete(selectedFacultyIds, selectedAction) },
                    enabled = !isSaving,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("onboarding_continue_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Saving…")
                    } else {
                        Text(
                            text = if (isCustomizingExisting) "Save Interests" else selectedAction.ctaLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StartActionOptionCard(
    action: OnboardingStartAction,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val motion = rememberInteractiveCardMotion(
        interactionSource = interactionSource,
        isSelected = selected,
        restElevation = 0.dp,
        selectedElevation = 1.dp,
        pressedElevation = 3.dp,
        pressedScale = 0.985f
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(AcademicMotion.FAST_DURATION_MS),
        label = "onboarding_action_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(AcademicMotion.FAST_DURATION_MS),
        label = "onboarding_action_border"
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        shadowElevation = motion.elevation,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .subtlePressScale(motion.scale)
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .defaultMinSize(minHeight = 68.dp)
            .testTag("onboarding_action_${action.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = action.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
