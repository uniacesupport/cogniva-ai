package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ai.AiEngineConfig
import com.example.domain.ai.AiModelRole
import com.example.domain.ai.AiProviderCredentials
import com.example.domain.ai.AiProviderType
import com.example.domain.ai.AiTaskType
import com.example.domain.ai.ConnectionTestResult
import com.example.domain.ai.DailyAiUsageSummary
import com.example.domain.ai.ProviderModelSelection
import com.example.domain.ai.ProviderScanState
import com.example.domain.ai.ScannedAiModel
import com.example.domain.ai.TaskRoutingRule
import com.example.ui.theme.cognivaColors
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AdminAiEngineTab(
    liveConfig: AiEngineConfig,
    providerScanStates: Map<AiProviderType, ProviderScanState>,
    connectionTestStates: Map<AiProviderType, ConnectionTestResult>,
    isSaving: Boolean,
    saveStatusMessage: String?,
    onScanProviderModels: (AiProviderType) -> Unit,
    onTestModelConnection: (AiProviderType, String) -> Unit,
    onSaveAiEngineConfig: (AiEngineConfig) -> Unit,
    dailyAiUsage: DailyAiUsageSummary = DailyAiUsageSummary(),
    saveStatusIsError: Boolean = false,
    syncError: String? = null,
    isConfigLoaded: Boolean = true,
    onDirtyChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var draftConfig by remember { mutableStateOf(liveConfig) }
    var inspectedProvider by remember { mutableStateOf(liveConfig.activeProvider) }
    var assignTargetRole by remember { mutableStateOf(AiModelRole.PRIMARY) }
    var showAllScannedModels by remember { mutableStateOf(false) }
    var hasAppliedInitialLoad by remember { mutableStateOf(isConfigLoaded) }

    var tokenLimitText by remember {
        mutableStateOf(liveConfig.budgetConfig.dailyTokenLimit.toString())
    }
    var requestLimitText by remember {
        mutableStateOf(liveConfig.budgetConfig.dailyRequestLimit.toString())
    }
    var alertPctText by remember {
        mutableStateOf(liveConfig.budgetConfig.alertThresholdPercent.toString())
    }

    val isDirty = remember(draftConfig, liveConfig) {
        !draftConfig.hasSameSettingsAs(liveConfig)
    }

    LaunchedEffect(isDirty) {
        onDirtyChange(isDirty)
    }

    DisposableEffect(Unit) {
        onDispose { onDirtyChange(false) }
    }

    // Sync from server only when no local unsaved edits exist (or on initial Firestore load completion)
    LaunchedEffect(liveConfig, isConfigLoaded) {
        val shouldApplyInitial = isConfigLoaded && !hasAppliedInitialLoad
        if (shouldApplyInitial || !isDirty) {
            draftConfig = liveConfig
            tokenLimitText = liveConfig.budgetConfig.dailyTokenLimit.toString()
            requestLimitText = liveConfig.budgetConfig.dailyRequestLimit.toString()
            alertPctText = liveConfig.budgetConfig.alertThresholdPercent.toString()
            if (shouldApplyInitial) {
                inspectedProvider = liveConfig.activeProvider
                hasAppliedInitialLoad = true
            }
        }
    }

    val validationError = remember(draftConfig) {
        draftConfig.validateForSave(
            isProviderCredentialReady = AiProviderCredentials::isConfigured,
            secretEnvName = AiProviderCredentials::secretEnvName
        )
    }
    val isSwitchingActiveProvider = draftConfig.activeProvider != liveConfig.activeProvider
    val saveButtonLabel = when {
        isSwitchingActiveProvider -> "Save & Activate ${draftConfig.activeProvider.shortLabel}"
        isDirty -> "Save AI Configuration"
        else -> "Saved"
    }

    val inspectedSelection = draftConfig.selectionFor(inspectedProvider)
    val inspectedLiveSelection = liveConfig.selectionFor(inspectedProvider)
    val isInspectedDirty = inspectedSelection.primaryModel.trim() != inspectedLiveSelection.primaryModel.trim() ||
        inspectedSelection.fallbackModel.trim() != inspectedLiveSelection.fallbackModel.trim() ||
        inspectedSelection.visionModel.trim() != inspectedLiveSelection.visionModel.trim()
    val inspectedScanState = providerScanStates[inspectedProvider] ?: ProviderScanState()
    val inspectedTestResult = connectionTestStates[inspectedProvider]
    val isCredentialReady = AiProviderCredentials.isConfigured(inspectedProvider)

    val scannedChatModels = remember(inspectedScanState.models, showAllScannedModels) {
        if (showAllScannedModels) {
            inspectedScanState.models
        } else {
            inspectedScanState.models.filter { !it.isAudioOrNonChat && it.supportsChat }
        }
    }
    val scannedVisionModels = remember(inspectedScanState.models) {
        inspectedScanState.models.filter { !it.isAudioOrNonChat && it.supportsVision }
    }

    fun updateInspectedSelection(transform: (ProviderModelSelection) -> ProviderModelSelection) {
        val current = draftConfig.selectionFor(inspectedProvider)
        draftConfig = draftConfig.withSelection(inspectedProvider, transform(current))
    }

    fun resetDraft() {
        draftConfig = liveConfig
        inspectedProvider = liveConfig.activeProvider
        tokenLimitText = liveConfig.budgetConfig.dailyTokenLimit.toString()
        requestLimitText = liveConfig.budgetConfig.dailyRequestLimit.toString()
        alertPctText = liveConfig.budgetConfig.alertThresholdPercent.toString()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("admin_ai_engine_tab")
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!isConfigLoaded) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_ai_config_loading_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Loading saved AI engine configuration from database…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            syncError?.takeIf { it.isNotBlank() }?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_ai_config_sync_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Could not load saved AI config from database: $err",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        // White-label guarantee banner
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "White-Labeled Student Identity",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Students always see \"Cogniva AI\" across lessons, Socratic tutoring, quizzes, and status notices. Provider brands and model SKUs below are visible only to administrators.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Live production summary + active provider switch
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Hub,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Active Student AI Provider",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.cognivaColors.verifiedContainer
                        ) {
                            Text(
                                text = "Live: ${liveConfig.activeProvider.shortLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.cognivaColors.verified,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Select which provider serves all Cogniva AI tutoring, curriculum, lesson, and quiz requests in real time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiProviderType.entries.forEach { provider ->
                            val selected = draftConfig.activeProvider == provider
                            val providerConfigured = AiProviderCredentials.isConfigured(provider)
                            val primarySet = draftConfig.selectionFor(provider).primaryModel.isNotBlank()
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    draftConfig = draftConfig.copy(
                                        activeProvider = provider,
                                        backupProvider = draftConfig.backupProvider?.takeIf { it != provider }
                                    )
                                    inspectedProvider = provider
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (providerConfigured && primarySet) {
                                            Icons.Outlined.CheckCircle
                                        } else {
                                            Icons.Outlined.WarningAmber
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = provider.displayName,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("admin_active_provider_${provider.id}")
                            )
                        }
                    }

                    liveConfig.updatedAtMillis?.let { ts ->
                        val formatted = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                            .format(Date(ts))
                        Text(
                            text = "Last saved live config: $formatted · Primary: ${liveConfig.activeSelection().primaryModel.ifBlank { "Unset" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Provider inspector & dynamic model scanner
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Inspect & Scan Provider Models",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiProviderType.entries.forEach { provider ->
                            val provDraft = draftConfig.selectionFor(provider)
                            val provLive = liveConfig.selectionFor(provider)
                            val provDirty = provDraft.primaryModel.trim() != provLive.primaryModel.trim() ||
                                provDraft.fallbackModel.trim() != provLive.fallbackModel.trim() ||
                                provDraft.visionModel.trim() != provLive.visionModel.trim()
                            val statusTag = when {
                                provDirty -> "Unsaved"
                                provDraft.primaryModel.isNotBlank() -> "Saved"
                                else -> "Not set"
                            }
                            FilterChip(
                                selected = inspectedProvider == provider,
                                onClick = { inspectedProvider = provider },
                                label = { Text("${provider.shortLabel} · $statusTag") },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("admin_inspect_provider_${provider.id}")
                            )
                        }
                    }

                    // Credential readiness indicator
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCredentialReady) MaterialTheme.cognivaColors.verifiedContainer else MaterialTheme.cognivaColors.partialContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isCredentialReady) Icons.Outlined.Key else Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = if (isCredentialReady) MaterialTheme.cognivaColors.verified else MaterialTheme.cognivaColors.partial,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (inspectedProvider == AiProviderType.GEMINI) {
                                    "Firebase AI Logic (App Check attestation) is enabled in this build."
                                } else if (isCredentialReady) {
                                    "${AiProviderCredentials.secretEnvName(inspectedProvider)} detected in BuildConfig Secrets. Ready for live /v1/models scan."
                                } else {
                                    "${AiProviderCredentials.secretEnvName(inspectedProvider)} is missing. Add it to AI Studio Secrets before scanning or activating ${inspectedProvider.displayName}."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCredentialReady) MaterialTheme.cognivaColors.verified else MaterialTheme.cognivaColors.partial,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Scan Available Models button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onScanProviderModels(inspectedProvider) },
                            enabled = !inspectedScanState.isScanning && (isCredentialReady || inspectedProvider == AiProviderType.GEMINI),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("admin_scan_models_button")
                        ) {
                            if (inspectedScanState.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Scanning ${inspectedProvider.shortLabel}…")
                            } else {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Scan Available Models")
                            }
                        }
                    }

                    // Scan status or error
                    inspectedScanState.errorMessage?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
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

                    inspectedScanState.capabilityNote?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Discovered models quick-assign palette
                    AnimatedVisibility(visible = inspectedScanState.models.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Discovered Models (tap to assign)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                if (inspectedScanState.models.any { it.isAudioOrNonChat }) {
                                    TextButton(
                                        onClick = { showAllScannedModels = !showAllScannedModels },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text(if (showAllScannedModels) "Chat Only" else "Show All (${inspectedScanState.models.size})")
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Tap assigns to:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                AiModelRole.entries.forEach { role ->
                                    FilterChip(
                                        selected = assignTargetRole == role,
                                        onClick = { assignTargetRole = role },
                                        label = {
                                            Text(
                                                text = when (role) {
                                                    AiModelRole.PRIMARY -> "Primary"
                                                    AiModelRole.FALLBACK -> "Fallback"
                                                    AiModelRole.VISION -> "Vision"
                                                },
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                scannedChatModels.forEach { model ->
                                    val isAssignedToTarget = when (assignTargetRole) {
                                        AiModelRole.PRIMARY -> inspectedSelection.primaryModel == model.id
                                        AiModelRole.FALLBACK -> inspectedSelection.fallbackModel == model.id
                                        AiModelRole.VISION -> inspectedSelection.visionModel == model.id
                                    }
                                    ScannedModelChip(
                                        model = model,
                                        selected = isAssignedToTarget,
                                        onClick = {
                                            updateInspectedSelection { sel ->
                                                when (assignTargetRole) {
                                                    AiModelRole.PRIMARY -> sel.copy(primaryModel = model.id)
                                                    AiModelRole.FALLBACK -> sel.copy(fallbackModel = model.id)
                                                    AiModelRole.VISION -> sel.copy(visionModel = model.id)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    // Explicit Role Slot Selectors (Dropdown + custom entry + Test button)
                    ModelRoleSlotField(
                        role = AiModelRole.PRIMARY,
                        value = inspectedSelection.primaryModel,
                        scannedOptions = scannedChatModels,
                        onValueChange = { newVal -> updateInspectedSelection { it.copy(primaryModel = newVal) } },
                        onTestClick = { onTestModelConnection(inspectedProvider, inspectedSelection.primaryModel) },
                        canTest = inspectedSelection.primaryModel.isNotBlank() &&
                            (isCredentialReady || inspectedProvider == AiProviderType.GEMINI),
                        testTagPrefix = "admin_slot_primary"
                    )

                    ModelRoleSlotField(
                        role = AiModelRole.FALLBACK,
                        value = inspectedSelection.fallbackModel,
                        scannedOptions = scannedChatModels,
                        onValueChange = { newVal -> updateInspectedSelection { it.copy(fallbackModel = newVal) } },
                        onTestClick = { onTestModelConnection(inspectedProvider, inspectedSelection.fallbackModel) },
                        canTest = inspectedSelection.fallbackModel.isNotBlank() &&
                            (isCredentialReady || inspectedProvider == AiProviderType.GEMINI),
                        testTagPrefix = "admin_slot_fallback"
                    )

                    ModelRoleSlotField(
                        role = AiModelRole.VISION,
                        value = inspectedSelection.visionModel,
                        scannedOptions = if (scannedVisionModels.isNotEmpty()) scannedVisionModels else scannedChatModels,
                        onValueChange = { newVal -> updateInspectedSelection { it.copy(visionModel = newVal) } },
                        onTestClick = { onTestModelConnection(inspectedProvider, inspectedSelection.visionModel) },
                        canTest = inspectedSelection.visionModel.isNotBlank() &&
                            (isCredentialReady || inspectedProvider == AiProviderType.GEMINI),
                        testTagPrefix = "admin_slot_vision"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isInspectedDirty -> "Unsaved ${inspectedProvider.shortLabel} model changes"
                                inspectedSelection.primaryModel.isNotBlank() -> "${inspectedProvider.shortLabel} models saved"
                                else -> "No primary model saved for ${inspectedProvider.shortLabel} yet"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isInspectedDirty) MaterialTheme.cognivaColors.partial else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { onSaveAiEngineConfig(draftConfig) },
                            enabled = !isSaving && isDirty,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("admin_inline_save_models_button")
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isDirty) "Save Now" else "Saved")
                        }
                    }

                    // Live connection test result card
                    inspectedTestResult?.takeIf { it.provider == inspectedProvider }?.let { testRes ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (testRes.success) MaterialTheme.cognivaColors.verifiedContainer else MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_connection_test_result")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (testRes.success) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (testRes.success) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (testRes.success) {
                                            "Connected · ${testRes.latencyMs} ms"
                                        } else {
                                            "Connection Failed"
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (testRes.success) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = testRes.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (testRes.success) MaterialTheme.cognivaColors.verified else MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cross-provider failover configuration
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cross-Provider Failover",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Automatically route to a backup provider if the active provider returns transient HTTP 429/5xx or times out.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = draftConfig.allowCrossProviderFallback,
                            onCheckedChange = { enabled ->
                                val fallbackCandidate = if (enabled) {
                                    draftConfig.backupProvider?.takeIf { it != draftConfig.activeProvider }
                                        ?: AiProviderType.entries.firstOrNull { candidate ->
                                            candidate != draftConfig.activeProvider &&
                                                AiProviderCredentials.isConfigured(candidate) &&
                                                draftConfig.selectionFor(candidate).primaryModel.isNotBlank()
                                        }
                                        ?: AiProviderType.entries.firstOrNull { it != draftConfig.activeProvider }
                                } else {
                                    null
                                }
                                draftConfig = draftConfig.copy(
                                    allowCrossProviderFallback = enabled,
                                    backupProvider = fallbackCandidate
                                )
                            },
                            modifier = Modifier.testTag("admin_failover_switch")
                        )
                    }

                    AnimatedVisibility(visible = draftConfig.allowCrossProviderFallback) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Backup Provider",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AiProviderType.entries
                                    .filter { it != draftConfig.activeProvider }
                                    .forEach { backup ->
                                        val isReady = AiProviderCredentials.isConfigured(backup) &&
                                            draftConfig.selectionFor(backup).primaryModel.isNotBlank()
                                        FilterChip(
                                            selected = draftConfig.backupProvider == backup,
                                            onClick = { draftConfig = draftConfig.copy(backupProvider = backup) },
                                            label = {
                                                Text(
                                                    text = if (isReady) backup.displayName else "${backup.shortLabel} (Configure first)"
                                                )
                                            },
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("admin_backup_provider_${backup.id}")
                                        )
                                    }
                            }
                        }
                    }
                }
            }
        }

        // Task-Based Provider Routing Matrix
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_task_routing_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Route,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Task-Based Provider Routing",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Route each pedagogical task to the optimal provider with live failover.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = draftConfig.taskRoutingEnabled,
                            onCheckedChange = { enabled ->
                                draftConfig = draftConfig.copy(taskRoutingEnabled = enabled)
                            },
                            modifier = Modifier.testTag("admin_task_routing_switch")
                        )
                    }

                    AnimatedVisibility(visible = draftConfig.taskRoutingEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AiTaskType.entries.forEach { task ->
                                val currentRule = draftConfig.routeFor(task)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = task.label,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = task.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        Text(
                                            text = "Preferred Provider",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            AiProviderType.entries.forEach { provider ->
                                                val configured = AiProviderCredentials.isConfigured(provider) &&
                                                    draftConfig.selectionFor(provider).primaryModel.isNotBlank()
                                                FilterChip(
                                                    selected = currentRule.preferredProvider == provider,
                                                    onClick = {
                                                        val cleanFallback = currentRule.fallbackProvider
                                                            ?.takeIf { it != provider }
                                                        draftConfig = draftConfig.withTaskRoute(
                                                            task,
                                                            TaskRoutingRule(
                                                                preferredProvider = provider,
                                                                fallbackProvider = cleanFallback
                                                            )
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = if (configured) provider.shortLabel else "${provider.shortLabel} (!)",
                                                            fontWeight = if (currentRule.preferredProvider == provider) {
                                                                FontWeight.Bold
                                                            } else {
                                                                FontWeight.Medium
                                                            }
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("admin_route_${task.id}_pref_${provider.id}")
                                                )
                                            }
                                        }

                                        Text(
                                            text = "Optional Task Fallback",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilterChip(
                                                selected = currentRule.fallbackProvider == null,
                                                onClick = {
                                                    draftConfig = draftConfig.withTaskRoute(
                                                        task,
                                                        currentRule.copy(fallbackProvider = null)
                                                    )
                                                },
                                                label = { Text("None") },
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("admin_route_${task.id}_fb_none")
                                            )
                                            AiProviderType.entries
                                                .filter { it != currentRule.preferredProvider }
                                                .forEach { fbProvider ->
                                                    FilterChip(
                                                        selected = currentRule.fallbackProvider == fbProvider,
                                                        onClick = {
                                                            draftConfig = draftConfig.withTaskRoute(
                                                                task,
                                                                currentRule.copy(fallbackProvider = fbProvider)
                                                            )
                                                        },
                                                        label = { Text(fbProvider.shortLabel) },
                                                        modifier = Modifier
                                                            .defaultMinSize(minHeight = 48.dp)
                                                            .testTag("admin_route_${task.id}_fb_${fbProvider.id}")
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

        // Daily Budget & Live Token Telemetry
        item {
            val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }
            val tokenLimit = draftConfig.budgetConfig.dailyTokenLimit
            val reqLimit = draftConfig.budgetConfig.dailyRequestLimit
            val tokenProgress = if (tokenLimit > 0L) {
                (dailyAiUsage.totalTokens.toFloat() / tokenLimit.toFloat()).coerceIn(0f, 1f)
            } else null
            val reqProgress = if (reqLimit > 0) {
                (dailyAiUsage.totalRequests.toFloat() / reqLimit.toFloat()).coerceIn(0f, 1f)
            } else null

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_budget_telemetry_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Analytics,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Daily Budget & Live Token Telemetry",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = dailyAiUsage.dateKey.ifBlank { "Today (UTC)" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Measured real counters
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Today's Measured Tokens",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = nf.format(dailyAiUsage.totalTokens),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "${nf.format(dailyAiUsage.totalPromptTokens)} in · ${nf.format(dailyAiUsage.totalCompletionTokens)} out",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Today's Requests",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = nf.format(dailyAiUsage.totalRequests),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    if (reqLimit > 0) {
                                        Text(
                                            text = "Cap: ${nf.format(reqLimit)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            if (tokenProgress != null) {
                                Text(
                                    text = "Token Budget Utilization: ${(tokenProgress * 100).toInt()}% of ${nf.format(tokenLimit)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LinearProgressIndicator(
                                    progress = { tokenProgress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else if (reqProgress != null) {
                                Text(
                                    text = "Request Budget Utilization: ${(reqProgress * 100).toInt()}% of ${nf.format(reqLimit)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LinearProgressIndicator(
                                    progress = { reqProgress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            if (dailyAiUsage.tokensByProvider.isNotEmpty()) {
                                val provSummary = dailyAiUsage.tokensByProvider.entries.joinToString(" · ") { (k, v) ->
                                    val reqs = dailyAiUsage.requestsByProvider[k] ?: 0L
                                    "${AiProviderType.fromId(k).shortLabel}: ${nf.format(v)} tok ($reqs req)"
                                }
                                Text(
                                    text = "By provider: $provSummary",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (dailyAiUsage.tokensByTask.isNotEmpty()) {
                                val taskSummary = dailyAiUsage.tokensByTask.entries.joinToString(" · ") { (k, v) ->
                                    val label = AiTaskType.fromId(k)?.label ?: k
                                    "$label: ${nf.format(v)}"
                                }
                                Text(
                                    text = "By task: $taskSummary",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = tokenLimitText,
                            onValueChange = { raw ->
                                val clean = raw.filter { it.isDigit() }.take(9)
                                tokenLimitText = clean
                                val parsed = clean.toLongOrNull() ?: 0L
                                draftConfig = draftConfig.copy(
                                    budgetConfig = draftConfig.budgetConfig.copy(dailyTokenLimit = parsed)
                                )
                            },
                            label = { Text("Daily Token Limit (0=off)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_daily_token_limit_input")
                        )

                        OutlinedTextField(
                            value = requestLimitText,
                            onValueChange = { raw ->
                                val clean = raw.filter { it.isDigit() }.take(6)
                                requestLimitText = clean
                                val parsed = (clean.toIntOrNull() ?: 0).coerceIn(0, 100_000)
                                draftConfig = draftConfig.copy(
                                    budgetConfig = draftConfig.budgetConfig.copy(dailyRequestLimit = parsed)
                                )
                            },
                            label = { Text("Daily Request Limit") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_daily_request_limit_input")
                        )
                    }

                    OutlinedTextField(
                        value = alertPctText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }.take(3)
                            alertPctText = clean
                            val parsed = (clean.toIntOrNull() ?: 80).coerceIn(10, 100)
                            draftConfig = draftConfig.copy(
                                budgetConfig = draftConfig.budgetConfig.copy(alertThresholdPercent = parsed)
                            )
                        },
                        label = { Text("Budget Alert Threshold % (10–100)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_alert_threshold_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enforce Hard Budget Cap",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "When enabled, block new live AI requests once daily limits are reached instead of warning only.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = draftConfig.budgetConfig.enforceHardCap,
                            onCheckedChange = { enforce ->
                                draftConfig = draftConfig.copy(
                                    budgetConfig = draftConfig.budgetConfig.copy(enforceHardCap = enforce)
                                )
                            },
                            modifier = Modifier.testTag("admin_hard_budget_cap_switch")
                        )
                    }
                }
            }
        }

            item {
                Spacer(Modifier.height(12.dp))
            }
        }

        // Sticky persistent Save / Discard bar anchored outside the scrolling list
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, if (isDirty) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_sticky_save_bar")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                saveStatusMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (saveStatusIsError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.cognivaColors.verifiedContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_save_status_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (saveStatusIsError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = if (saveStatusIsError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.cognivaColors.verified,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (saveStatusIsError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.cognivaColors.verified,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (isDirty && validationError != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.cognivaColors.partialContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_validation_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.cognivaColors.partial,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = validationError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.cognivaColors.partial,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isDirty) {
                        OutlinedButton(
                            onClick = { resetDraft() },
                            enabled = !isSaving,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("admin_reset_ai_config_button")
                        ) {
                            Text("Reset")
                        }
                    } else {
                        val lastSavedText = liveConfig.updatedAtMillis?.let { ts ->
                            val formatted = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ts))
                            "Synced $formatted"
                        } ?: "No custom config saved yet"
                        Text(
                            text = lastSavedText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { onSaveAiEngineConfig(draftConfig) },
                        enabled = !isSaving && isDirty,
                        modifier = Modifier
                            .then(if (isDirty) Modifier.weight(1f) else Modifier)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("admin_save_ai_config_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Saving…")
                        } else {
                            Icon(
                                imageVector = if (isDirty) Icons.Outlined.Save else Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(saveButtonLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannedModelChip(
    model: ScannedAiModel,
    selected: Boolean,
    onClick: () -> Unit
) {
    val ctxLabel = model.contextWindow?.let { ctx ->
        if (ctx >= 1000) "${ctx / 1000}k" else "$ctx"
    }
    val metaSuffix = buildList {
        if (model.supportsVision) add("Vision")
        if (ctxLabel != null) add(ctxLabel)
        if (model.deprecationNote != null) add("Deprecated")
    }.joinToString(" · ")

    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = if (model.supportsVision) {
            {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = "Vision capable",
                    modifier = Modifier.size(15.dp)
                )
            }
        } else null,
        label = {
            Column {
                Text(
                    text = model.id,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (metaSuffix.isNotBlank()) {
                    Text(
                        text = metaSuffix,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        },
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelRoleSlotField(
    role: AiModelRole,
    value: String,
    scannedOptions: List<ScannedAiModel>,
    onValueChange: (String) -> Unit,
    onTestClick: () -> Unit,
    canTest: Boolean,
    testTagPrefix: String
) {
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = role.label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
        )
        Text(
            text = role.helperText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExposedDropdownMenuBox(
                expanded = expanded && scannedOptions.isNotEmpty(),
                onExpandedChange = { if (scannedOptions.isNotEmpty()) expanded = !expanded },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    placeholder = {
                        Text(
                            text = if (role == AiModelRole.PRIMARY) "Enter or scan model ID" else "Optional — enter or scan model ID",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    trailingIcon = {
                        if (scannedOptions.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowDropDown,
                                contentDescription = "Pick from scanned models"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryEditable)
                        .testTag("${testTagPrefix}_input")
                )

                if (scannedOptions.isNotEmpty()) {
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        scannedOptions.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = option.id,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val desc = buildList {
                                            if (option.displayName != option.id) add(option.displayName)
                                            if (option.supportsVision) add("Vision")
                                            option.contextWindow?.let { add("${it / 1000}k ctx") }
                                        }.joinToString(" · ")
                                        if (desc.isNotBlank()) {
                                            Text(
                                                text = desc,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    onValueChange(option.id)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onTestClick,
                enabled = canTest,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("${testTagPrefix}_test_button")
            ) {
                Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Test")
            }
        }
    }
}
