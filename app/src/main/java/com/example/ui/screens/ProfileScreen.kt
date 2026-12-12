package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.preferences.AppThemeMode
import com.example.domain.model.VerificationStatus
import com.example.ui.components.AcademicMotion
import com.example.ui.components.VerificationBadge
import com.example.ui.components.rememberInteractiveCardMotion
import com.example.ui.components.subtlePressScale
import com.example.ui.viewmodel.UserProfileState
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private enum class ProfileSheetDestination {
    NONE, ACCOUNT, ACADEMIC, STUDY_SUMMARY, AI_STATUS
}

@Composable
fun ProfileScreen(
    profileState: UserProfileState,
    email: String?,
    photoUrl: String?,
    themeMode: AppThemeMode,
    aiStatus: VerificationStatus,
    aiNotice: String,
    totalSessions: Int,
    independentSolves: Int,
    savedConceptsCount: Int,
    independentAccuracyPct: Double?,
    onBack: () -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSaveAcademicProfile: (displayName: String, university: String, faculty: String, onDone: (Boolean) -> Unit) -> Unit,
    onRefreshCloudSync: () -> Unit,
    onClearTemporaryCache: () -> Unit,
    onNavigateToProgress: () -> Unit,
    onOpenAdminStudio: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) { onBack() }

    var activeSheet by remember { mutableStateOf(ProfileSheetDestination.NONE) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("Sign Out") },
            text = {
                Text("Sign out of your Google account on this device? Your cloud-synced sessions and Knowledge Base remain safely stored in your account.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("confirm_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    when (activeSheet) {
        ProfileSheetDestination.ACCOUNT -> {
            AccountDetailDialog(
                profileState = profileState,
                email = email,
                onDismiss = { activeSheet = ProfileSheetDestination.NONE },
                onRefreshCloudSync = onRefreshCloudSync,
                onClearTemporaryCache = onClearTemporaryCache,
                onSignOutClick = {
                    activeSheet = ProfileSheetDestination.NONE
                    showSignOutConfirm = true
                }
            )
        }
        ProfileSheetDestination.ACADEMIC -> {
            EditAcademicProfileDialog(
                initialName = profileState.displayName,
                initialUniversity = profileState.university,
                initialFaculty = profileState.faculty,
                isSaving = profileState.isSyncing,
                onDismiss = { if (!profileState.isSyncing) activeSheet = ProfileSheetDestination.NONE },
                onSave = { name, uni, fac ->
                    onSaveAcademicProfile(name, uni, fac) { ok ->
                        if (ok) activeSheet = ProfileSheetDestination.NONE
                    }
                }
            )
        }
        ProfileSheetDestination.STUDY_SUMMARY -> {
            StudySummaryDialog(
                totalSessions = totalSessions,
                independentSolves = independentSolves,
                savedConceptsCount = savedConceptsCount,
                independentAccuracyPct = independentAccuracyPct,
                onDismiss = { activeSheet = ProfileSheetDestination.NONE },
                onViewFullProgress = {
                    activeSheet = ProfileSheetDestination.NONE
                    onNavigateToProgress()
                }
            )
        }
        ProfileSheetDestination.AI_STATUS -> {
            AiStatusDialog(
                aiStatus = aiStatus,
                aiNotice = aiNotice,
                profileState = profileState,
                onDismiss = { activeSheet = ProfileSheetDestination.NONE }
            )
        }
        ProfileSheetDestination.NONE -> Unit
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Clean Profile Header Bar + Divider matching screenshot structure
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("profile_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Profile",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Identity Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val initial = profileState.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
                        Surface(
                            modifier = Modifier.size(52.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (!photoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = photoUrl,
                                        contentDescription = "Profile picture",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = profileState.displayName.ifBlank { "Cogniva Scholar" },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!email.isNullOrBlank()) {
                                Text(
                                    text = email,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val academicLine = listOf(profileState.university, profileState.faculty)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            if (academicLine.isNotBlank()) {
                                Text(
                                    text = academicLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Theme Chooser Card ("Choose a theme: Auto · Light · Dark")
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Choose a theme:",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThemeOptionPill(
                                label = "Auto",
                                icon = Icons.Outlined.Contrast,
                                selected = themeMode == AppThemeMode.AUTO,
                                onClick = { onSelectTheme(AppThemeMode.AUTO) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_option_auto")
                            )
                            ThemeOptionPill(
                                label = "Light",
                                icon = Icons.Outlined.LightMode,
                                selected = themeMode == AppThemeMode.LIGHT,
                                onClick = { onSelectTheme(AppThemeMode.LIGHT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_option_light")
                            )
                            ThemeOptionPill(
                                label = "Dark",
                                icon = Icons.Outlined.DarkMode,
                                selected = themeMode == AppThemeMode.DARK,
                                onClick = { onSelectTheme(AppThemeMode.DARK) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_option_dark")
                            )
                        }
                    }
                }
            }

            // Clean Action Navigation Rows
            item {
                ProfileNavigationCard(
                    icon = Icons.Outlined.Person,
                    title = "Account",
                    subtitle = if (profileState.isSyncing) "Syncing with Google Cloud…" else "Cloud sync & account settings",
                    onClick = { activeSheet = ProfileSheetDestination.ACCOUNT },
                    testTag = "profile_account_row"
                )
            }

            item {
                val academicSubtitle = listOf(profileState.university, profileState.faculty)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { "Set default university & faculty for new sessions" }
                ProfileNavigationCard(
                    icon = Icons.Outlined.School,
                    title = "Academic Profile",
                    subtitle = academicSubtitle,
                    onClick = { activeSheet = ProfileSheetDestination.ACADEMIC },
                    testTag = "profile_academic_row"
                )
            }

            item {
                val accuracySummary = independentAccuracyPct?.let {
                    String.format(Locale.US, "%.0f%% independent accuracy", it)
                } ?: "View study activity & mastery"
                ProfileNavigationCard(
                    icon = Icons.Outlined.BarChart,
                    title = "Study Summary",
                    subtitle = "$totalSessions sessions · $savedConceptsCount concepts · $accuracySummary",
                    onClick = { activeSheet = ProfileSheetDestination.STUDY_SUMMARY },
                    testTag = "profile_summary_row"
                )
            }

            item {
                ProfileNavigationCard(
                    icon = Icons.Outlined.VerifiedUser,
                    title = "AI & Sync Status",
                    subtitle = if (aiStatus == VerificationStatus.VERIFIED) {
                        "Live Gemini AI & Cloud Sync active"
                    } else {
                        "Status: ${aiStatus.label}"
                    },
                    onClick = { activeSheet = ProfileSheetDestination.AI_STATUS },
                    testTag = "profile_ai_status_row"
                )
            }

            if (profileState.isAdmin) {
                item {
                    ProfileNavigationCard(
                        icon = Icons.Outlined.AdminPanelSettings,
                        title = "Admin Studio",
                        subtitle = "Manage global STEM catalog & published curricula",
                        onClick = onOpenAdminStudio,
                        testTag = "profile_admin_studio_row",
                        accentTint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Dedicated Sign Out Row
            item {
                val signOutInteraction = remember { MutableInteractionSource() }
                val signOutMotion = rememberInteractiveCardMotion(
                    interactionSource = signOutInteraction,
                    restElevation = 0.dp,
                    pressedElevation = 4.dp,
                    pressedScale = 0.985f
                )
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = signOutMotion.elevation,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .subtlePressScale(signOutMotion.scale)
                        .clip(MaterialTheme.shapes.large)
                        .clickable(
                            interactionSource = signOutInteraction,
                            indication = androidx.compose.material3.ripple(),
                            onClick = { showSignOutConfirm = true }
                        )
                        .defaultMinSize(minHeight = 58.dp)
                        .testTag("profile_sign_out_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Sign Out",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val motion = rememberInteractiveCardMotion(
        interactionSource = interactionSource,
        isSelected = selected,
        restElevation = 0.dp,
        selectedElevation = 2.dp,
        pressedElevation = 4.dp,
        pressedScale = 0.965f
    )
    val container by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        animationSpec = tween(AcademicMotion.FAST_DURATION_MS),
        label = "theme_pill_container"
    )
    val content by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(AcademicMotion.FAST_DURATION_MS),
        label = "theme_pill_content"
    )
    val border = if (selected) {
        null
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container,
        shadowElevation = motion.elevation,
        border = border,
        modifier = modifier
            .subtlePressScale(motion.scale)
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = content,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ProfileNavigationCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    accentTint: Color? = null
) {
    val resolvedTint = accentTint ?: MaterialTheme.colorScheme.onSurface
    val borderColor = accentTint?.copy(alpha = 0.4f) ?: MaterialTheme.colorScheme.outlineVariant
    val interactionSource = remember { MutableInteractionSource() }
    val motion = rememberInteractiveCardMotion(
        interactionSource = interactionSource,
        restElevation = 0.dp,
        hoveredElevation = 2.dp,
        pressedElevation = 5.dp,
        pressedScale = 0.985f
    )
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = motion.elevation,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .subtlePressScale(motion.scale)
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .defaultMinSize(minHeight = 62.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = resolvedTint,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                        color = resolvedTint
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AccountDetailDialog(
    profileState: UserProfileState,
    email: String?,
    onDismiss: () -> Unit,
    onRefreshCloudSync: () -> Unit,
    onClearTemporaryCache: () -> Unit,
    onSignOutClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Account & Cloud") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Signed in with Google",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = profileState.displayName.ifBlank { "Cogniva Scholar" },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (!email.isNullOrBlank()) {
                        Text(
                            text = email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                profileState.lastSyncedAt?.let { ts ->
                    val formatted = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(ts))
                    Text(
                        text = "Last synced: $formatted",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!profileState.syncError.isNullOrBlank()) {
                    Text(
                        text = "Sync notice: ${profileState.syncError}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedButton(
                    onClick = onRefreshCloudSync,
                    enabled = !profileState.isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    if (profileState.isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Syncing…")
                    } else {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Refresh Cloud Sync")
                    }
                }

                OutlinedButton(
                    onClick = onClearTemporaryCache,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clear Temporary Photo Cache")
                }

                OutlinedButton(
                    onClick = onSignOutClick,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun EditAcademicProfileDialog(
    initialName: String,
    initialUniversity: String,
    initialFaculty: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (displayName: String, university: String, faculty: String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var university by remember(initialUniversity) { mutableStateOf(initialUniversity) }
    var faculty by remember(initialFaculty) { mutableStateOf(initialFaculty) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Academic Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Saved to your account and automatically pre-filled when submitting new problems or extracting study notes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = university,
                    onValueChange = { university = it },
                    label = { Text("University / Institution (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = faculty,
                    onValueChange = { faculty = it },
                    label = { Text("Faculty / Department (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, university, faculty) },
                enabled = !isSaving && name.isNotBlank(),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Saving…")
                } else {
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun StudySummaryDialog(
    totalSessions: Int,
    independentSolves: Int,
    savedConceptsCount: Int,
    independentAccuracyPct: Double?,
    onDismiss: () -> Unit,
    onViewFullProgress: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Live Study Summary") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryRow("Study Sessions Started", "$totalSessions")
                SummaryRow("Independent Solves (No Hints)", "$independentSolves")
                SummaryRow("Saved Knowledge Base Concepts", "$savedConceptsCount")
                SummaryRow(
                    "Independent Step Accuracy",
                    independentAccuracyPct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "N/A"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onViewFullProgress,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("Open Progress Tab")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun AiStatusDialog(
    aiStatus: VerificationStatus,
    aiNotice: String,
    profileState: UserProfileState,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI & Sync Status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gemini AI & Vision OCR", style = MaterialTheme.typography.titleSmall)
                    VerificationBadge(status = aiStatus)
                }
                Text(
                    text = aiNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cloud Profile Sync", style = MaterialTheme.typography.titleSmall)
                    val syncStatus = when {
                        profileState.syncError != null -> VerificationStatus.FAILED
                        profileState.lastSyncedAt != null -> VerificationStatus.VERIFIED
                        else -> VerificationStatus.UNAVAILABLE
                    }
                    VerificationBadge(status = syncStatus)
                }
                Text(
                    text = profileState.syncError ?: "Firestore user profile & study records are synchronized cleanly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
