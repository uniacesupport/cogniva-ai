package com.example.domain.ai

import com.google.firebase.Timestamp

enum class AiProviderType(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val analyticsTag: String
) {
    GEMINI(
        id = "gemini",
        displayName = "Gemini (Firebase AI Logic)",
        shortLabel = "Gemini",
        analyticsTag = "gemini"
    ),
    GROQ(
        id = "groq",
        displayName = "Groq Cloud",
        shortLabel = "Groq",
        analyticsTag = "groq"
    ),
    MISTRAL(
        id = "mistral",
        displayName = "Mistral AI",
        shortLabel = "Mistral",
        analyticsTag = "mistral"
    );

    companion object {
        fun fromId(raw: String?): AiProviderType {
            val cleaned = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == cleaned } ?: GEMINI
        }
    }
}

enum class AiModelRole(val label: String, val helperText: String) {
    PRIMARY(
        label = "Primary Reasoning Model",
        helperText = "Handles tutoring, lesson generation, quizzes, and chat."
    ),
    FALLBACK(
        label = "Fast Fallback Model",
        helperText = "Used automatically if the primary model times out or hits rate limits."
    ),
    VISION(
        label = "Vision / OCR Model",
        helperText = "Used when scanning problem sheets, equations, or handwritten notes."
    )
}

data class ScannedAiModel(
    val id: String,
    val provider: AiProviderType,
    val displayName: String = id,
    val ownedBy: String? = null,
    val contextWindow: Int? = null,
    val supportsChat: Boolean = true,
    val supportsVision: Boolean = false,
    val supportsJsonObject: Boolean = true,
    val isAudioOrNonChat: Boolean = false,
    val deprecationNote: String? = null,
    val isLiveScanned: Boolean = true
)

enum class AiTaskType(
    val id: String,
    val label: String,
    val description: String,
    val defaultPreferredProvider: AiProviderType
) {
    FAST_CHAT(
        id = "fast_chat",
        label = "Fast Conversational Tutor",
        description = "Interactive lesson chat, quick clarifications, and follow-up dialogue.",
        defaultPreferredProvider = AiProviderType.GROQ
    ),
    SOCRATIC_TUTORING(
        id = "socratic_tutoring",
        label = "Socratic Tutoring & Drills",
        description = "Hint choices, active recall drills, and in-lesson checkpoints.",
        defaultPreferredProvider = AiProviderType.GROQ
    ),
    LESSON_GENERATION(
        id = "lesson_generation",
        label = "Course & Lesson Generation",
        description = "Curriculum authoring, structured lessons, examples, and flashcard decks.",
        defaultPreferredProvider = AiProviderType.MISTRAL
    ),
    MATH_REASONING(
        id = "math_reasoning",
        label = "Mathematical Reasoning & Quizzes",
        description = "Problem decomposition, work checking, step disputes, and adaptive exams.",
        defaultPreferredProvider = AiProviderType.GEMINI
    ),
    VISION_OCR(
        id = "vision_ocr",
        label = "Vision & Diagram Understanding",
        description = "Photo equation OCR, handwritten attempt transcription, and note scans.",
        defaultPreferredProvider = AiProviderType.GEMINI
    );

    companion object {
        fun fromId(raw: String?): AiTaskType? {
            val cleaned = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == cleaned }
        }
    }
}

data class TaskRoutingRule(
    val preferredProvider: AiProviderType,
    val fallbackProvider: AiProviderType? = null
)

data class AiBudgetConfig(
    val dailyTokenLimit: Long = 0L, // 0 = unlimited tracking without blocking
    val dailyRequestLimit: Int = 0, // 0 = unlimited tracking without blocking
    val alertThresholdPercent: Int = 80,
    val enforceHardCap: Boolean = false
)

data class AiTokenUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = (promptTokens + completionTokens).coerceAtLeast(0)
)

data class DailyAiUsageSummary(
    val dateKey: String = "",
    val totalRequests: Long = 0L,
    val totalPromptTokens: Long = 0L,
    val totalCompletionTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val tokensByProvider: Map<String, Long> = emptyMap(),
    val requestsByProvider: Map<String, Long> = emptyMap(),
    val tokensByTask: Map<String, Long> = emptyMap(),
    val updatedAtMillis: Long? = null
)

data class AiQuotaCheckResult(
    val allowed: Boolean = true,
    val isNearAlertThreshold: Boolean = false,
    val usageFraction: Float = 0f,
    val reason: String? = null
)

data class ProviderModelSelection(
    val primaryModel: String = "",
    val fallbackModel: String = "",
    val visionModel: String = ""
) {
    fun isReadyForChat(): Boolean = primaryModel.isNotBlank()
}

data class AiEngineConfig(
    val activeProvider: AiProviderType = AiProviderType.GEMINI,
    val providerSelections: Map<AiProviderType, ProviderModelSelection> = defaultProviderSelections(),
    val allowCrossProviderFallback: Boolean = false,
    val backupProvider: AiProviderType? = null,
    val taskRoutingEnabled: Boolean = true,
    val taskRoutes: Map<AiTaskType, TaskRoutingRule> = defaultTaskRoutes(),
    val budgetConfig: AiBudgetConfig = AiBudgetConfig(),
    val updatedBy: String? = null,
    val updatedAtMillis: Long? = null
) {
    fun selectionFor(provider: AiProviderType): ProviderModelSelection =
        providerSelections[provider] ?: defaultProviderSelections()[provider] ?: ProviderModelSelection()

    fun withSelection(provider: AiProviderType, selection: ProviderModelSelection): AiEngineConfig =
        copy(providerSelections = providerSelections + (provider to selection))

    fun withTaskRoute(taskType: AiTaskType, rule: TaskRoutingRule): AiEngineConfig =
        copy(taskRoutes = taskRoutes + (taskType to rule))

    fun routeFor(taskType: AiTaskType): TaskRoutingRule =
        taskRoutes[taskType] ?: defaultTaskRoutes()[taskType]
            ?: TaskRoutingRule(preferredProvider = activeProvider, fallbackProvider = backupProvider)

    fun activeSelection(): ProviderModelSelection = selectionFor(activeProvider)

    /**
     * Compares all persisted configuration fields while ignoring server metadata timestamps/UIDs.
     */
    fun hasSameSettingsAs(other: AiEngineConfig): Boolean =
        activeProvider == other.activeProvider &&
            AiProviderType.entries.all { provider ->
                val a = selectionFor(provider)
                val b = other.selectionFor(provider)
                a.primaryModel.trim() == b.primaryModel.trim() &&
                    a.fallbackModel.trim() == b.fallbackModel.trim() &&
                    a.visionModel.trim() == b.visionModel.trim()
            } &&
            allowCrossProviderFallback == other.allowCrossProviderFallback &&
            backupProvider == other.backupProvider &&
            taskRoutingEnabled == other.taskRoutingEnabled &&
            AiTaskType.entries.all { task -> routeFor(task) == other.routeFor(task) } &&
            budgetConfig == other.budgetConfig

    /**
     * Validates configuration integrity before persisting to Firestore. Returns an error message
     * when invalid or `null` when valid to save.
     */
    fun validateForSave(
        isProviderCredentialReady: (AiProviderType) -> Boolean,
        secretEnvName: (AiProviderType) -> String? = { null }
    ): String? {
        val activeSel = activeSelection()
        if (activeSel.primaryModel.isBlank()) {
            return "Select or enter a Primary Reasoning Model for ${activeProvider.displayName} before saving."
        }
        if (activeProvider != AiProviderType.GEMINI && !isProviderCredentialReady(activeProvider)) {
            val envName = secretEnvName(activeProvider) ?: "${activeProvider.shortLabel.uppercase()}_API_KEY"
            return "$envName must be configured in Secrets before activating ${activeProvider.displayName}."
        }
        if (allowCrossProviderFallback) {
            val backup = backupProvider
            if (backup == null || backup == activeProvider) {
                return "Choose a distinct Backup Provider when cross-provider failover is enabled, or turn failover off."
            }
            if (selectionFor(backup).primaryModel.isBlank()) {
                return "Assign a Primary Model for backup provider ${backup.shortLabel} before enabling failover."
            }
        }
        return null
    }

    /**
     * Resolves an ordered, deduplicated list of candidate providers for a given [taskType].
     * Strictly uses live credential + configured model eligibility so unconfigured providers
     * are never blindly invoked, while enabling smart multi-provider task routing + failover.
     */
    fun resolveCandidateProviders(
        taskType: AiTaskType,
        requiresVision: Boolean,
        isProviderEligible: (AiProviderType) -> Boolean
    ): List<AiProviderType> {
        val rawOrder = mutableListOf<AiProviderType>()
        if (requiresVision) {
            // Prioritize Vision-configured route/provider first, with Gemini reliable vision anchor.
            val visionRoute = taskRoutes[AiTaskType.VISION_OCR]
            if (taskRoutingEnabled && visionRoute != null) {
                rawOrder += visionRoute.preferredProvider
                visionRoute.fallbackProvider?.let { rawOrder += it }
            }
            if (selectionFor(activeProvider).visionModel.isNotBlank()) {
                rawOrder += activeProvider
            }
            rawOrder += AiProviderType.GEMINI
        } else if (taskRoutingEnabled) {
            val rule = routeFor(taskType)
            rawOrder += rule.preferredProvider
            rule.fallbackProvider?.let { rawOrder += it }
            rawOrder += activeProvider
            backupProvider?.let { rawOrder += it }
        } else {
            rawOrder += activeProvider
            if (allowCrossProviderFallback) {
                backupProvider?.let { rawOrder += it }
            }
        }

        if (allowCrossProviderFallback) {
            AiProviderType.entries.forEach { rawOrder += it }
        }

        val orderedDistinct = rawOrder.distinct()
        val eligible = orderedDistinct.filter { provider ->
            if (!isProviderEligible(provider)) return@filter false
            val sel = selectionFor(provider)
            if (requiresVision) {
                (sel.visionModel.isNotBlank() || sel.primaryModel.isNotBlank()) &&
                    (provider == AiProviderType.GEMINI || sel.visionModel.isNotBlank())
            } else {
                sel.primaryModel.isNotBlank()
            }
        }
        return if (eligible.isNotEmpty()) {
            eligible
        } else {
            listOf(activeProvider)
        }
    }

    fun toFirestoreMap(updatedByUid: String): Map<String, Any?> {
        val geminiSel = selectionFor(AiProviderType.GEMINI)
        val groqSel = selectionFor(AiProviderType.GROQ)
        val mistralSel = selectionFor(AiProviderType.MISTRAL)
        val routesJson = AiTaskType.entries.joinToString(
            prefix = "{",
            postfix = "}",
            separator = ","
        ) { task ->
            val rule = routeFor(task)
            val fbEntry = if (rule.fallbackProvider != null && rule.fallbackProvider != rule.preferredProvider) {
                ""","fallback":"${rule.fallbackProvider.id}""""
            } else {
                ""
            }
            """"${task.id}":{"preferred":"${rule.preferredProvider.id}"$fbEntry}"""
        }

        return buildMap {
            put("activeProvider", activeProvider.id)
            put("geminiPrimaryModel", geminiSel.primaryModel.trim().ifBlank { DEFAULT_GEMINI_PRIMARY_MODEL }.take(120))
            put("geminiFallbackModel", geminiSel.fallbackModel.trim().take(120))
            put("geminiVisionModel", geminiSel.visionModel.trim().take(120))
            put("groqPrimaryModel", groqSel.primaryModel.trim().take(120))
            put("groqFallbackModel", groqSel.fallbackModel.trim().take(120))
            put("groqVisionModel", groqSel.visionModel.trim().take(120))
            put("mistralPrimaryModel", mistralSel.primaryModel.trim().take(120))
            put("mistralFallbackModel", mistralSel.fallbackModel.trim().take(120))
            put("mistralVisionModel", mistralSel.visionModel.trim().take(120))
            put("allowCrossProviderFallback", allowCrossProviderFallback)
            backupProvider?.takeIf { it != activeProvider }?.let {
                put("backupProvider", it.id)
            }
            put("taskRoutingEnabled", taskRoutingEnabled)
            put("taskRoutesJson", routesJson)
            put("dailyTokenLimit", budgetConfig.dailyTokenLimit.coerceAtLeast(0L))
            put("dailyRequestLimit", budgetConfig.dailyRequestLimit.coerceIn(0, 100_000))
            put("alertThresholdPercent", budgetConfig.alertThresholdPercent.coerceIn(10, 100))
            put("enforceHardBudgetCap", budgetConfig.enforceHardCap)
            put("updatedBy", updatedByUid.take(128))
        }
    }

    companion object {
        const val DEFAULT_GEMINI_PRIMARY_MODEL = "gemini-4-hydrogen"
        const val DEFAULT_GEMINI_FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_GEMINI_VISION_MODEL = "gemini-4-hydrogen"

        fun defaultProviderSelections(): Map<AiProviderType, ProviderModelSelection> = mapOf(
            AiProviderType.GEMINI to ProviderModelSelection(
                primaryModel = DEFAULT_GEMINI_PRIMARY_MODEL,
                fallbackModel = DEFAULT_GEMINI_FALLBACK_MODEL,
                visionModel = DEFAULT_GEMINI_VISION_MODEL
            ),
            AiProviderType.GROQ to ProviderModelSelection(),
            AiProviderType.MISTRAL to ProviderModelSelection()
        )

        fun defaultTaskRoutes(): Map<AiTaskType, TaskRoutingRule> = mapOf(
            AiTaskType.FAST_CHAT to TaskRoutingRule(AiProviderType.GROQ, AiProviderType.GEMINI),
            AiTaskType.SOCRATIC_TUTORING to TaskRoutingRule(AiProviderType.GROQ, AiProviderType.GEMINI),
            AiTaskType.LESSON_GENERATION to TaskRoutingRule(AiProviderType.MISTRAL, AiProviderType.GEMINI),
            AiTaskType.MATH_REASONING to TaskRoutingRule(AiProviderType.GEMINI, AiProviderType.GROQ),
            AiTaskType.VISION_OCR to TaskRoutingRule(AiProviderType.GEMINI, null)
        )

        fun fromFirestoreMap(data: Map<String, Any?>?): AiEngineConfig {
            if (data == null) return AiEngineConfig()
            val active = AiProviderType.fromId(data["activeProvider"] as? String)
            val geminiSel = ProviderModelSelection(
                primaryModel = (data["geminiPrimaryModel"] as? String)?.trim().orEmpty()
                    .ifBlank { DEFAULT_GEMINI_PRIMARY_MODEL },
                fallbackModel = (data["geminiFallbackModel"] as? String)?.trim().orEmpty()
                    .ifBlank { DEFAULT_GEMINI_FALLBACK_MODEL },
                visionModel = (data["geminiVisionModel"] as? String)?.trim().orEmpty()
                    .ifBlank { DEFAULT_GEMINI_VISION_MODEL }
            )
            val groqSel = ProviderModelSelection(
                primaryModel = (data["groqPrimaryModel"] as? String)?.trim().orEmpty(),
                fallbackModel = (data["groqFallbackModel"] as? String)?.trim().orEmpty(),
                visionModel = (data["groqVisionModel"] as? String)?.trim().orEmpty()
            )
            val mistralSel = ProviderModelSelection(
                primaryModel = (data["mistralPrimaryModel"] as? String)?.trim().orEmpty(),
                fallbackModel = (data["mistralFallbackModel"] as? String)?.trim().orEmpty(),
                visionModel = (data["mistralVisionModel"] as? String)?.trim().orEmpty()
            )
            val rawBackup = (data["backupProvider"] as? String)?.trim()?.takeIf { it.isNotBlank() }
            val backup = rawBackup?.let { AiProviderType.fromId(it) }?.takeIf { it != active }
            val allowCross = data["allowCrossProviderFallback"] as? Boolean ?: (backup != null)
            val taskRoutingEnabled = data["taskRoutingEnabled"] as? Boolean ?: true

            val parsedRoutes = defaultTaskRoutes().toMutableMap()
            val rawRoutesJson = data["taskRoutesJson"] as? String
            if (!rawRoutesJson.isNullOrBlank()) {
                val entryRegex = Regex(""""([a-z_]+)"\s*:\s*\{([^}]*)\}""")
                val prefRegex = Regex(""""preferred"\s*:\s*"([a-z]+)""")
                val fbRegex = Regex(""""fallback"\s*:\s*"([a-z]+)""")
                entryRegex.findAll(rawRoutesJson).forEach { match ->
                    val task = AiTaskType.fromId(match.groupValues[1]) ?: return@forEach
                    val body = match.groupValues[2]
                    val prefRaw = prefRegex.find(body)?.groupValues?.getOrNull(1)
                    if (!prefRaw.isNullOrBlank()) {
                        val pref = AiProviderType.fromId(prefRaw)
                        val fbRaw = fbRegex.find(body)?.groupValues?.getOrNull(1)
                        val fb = fbRaw?.let { AiProviderType.fromId(it) }?.takeIf { it != pref }
                        parsedRoutes[task] = TaskRoutingRule(pref, fb)
                    }
                }
            }

            val budgetConfig = AiBudgetConfig(
                dailyTokenLimit = (data["dailyTokenLimit"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L,
                dailyRequestLimit = (data["dailyRequestLimit"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
                alertThresholdPercent = (data["alertThresholdPercent"] as? Number)?.toInt()?.coerceIn(10, 100) ?: 80,
                enforceHardCap = data["enforceHardBudgetCap"] as? Boolean ?: false
            )

            val updatedBy = (data["updatedBy"] as? String)?.trim()?.takeIf { it.isNotBlank() }
            val updatedAtMs = when (val ts = data["updatedAt"]) {
                is Timestamp -> ts.toDate().time
                is Number -> ts.toLong()
                else -> null
            }
            return AiEngineConfig(
                activeProvider = active,
                providerSelections = mapOf(
                    AiProviderType.GEMINI to geminiSel,
                    AiProviderType.GROQ to groqSel,
                    AiProviderType.MISTRAL to mistralSel
                ),
                allowCrossProviderFallback = allowCross,
                backupProvider = backup,
                taskRoutingEnabled = taskRoutingEnabled,
                taskRoutes = parsedRoutes,
                budgetConfig = budgetConfig,
                updatedBy = updatedBy,
                updatedAtMillis = updatedAtMs
            )
        }
    }
}

data class ProviderScanState(
    val isScanning: Boolean = false,
    val models: List<ScannedAiModel> = emptyList(),
    val lastScannedAtMillis: Long? = null,
    val errorMessage: String? = null,
    val capabilityNote: String? = null
)

data class ConnectionTestResult(
    val provider: AiProviderType,
    val modelId: String,
    val success: Boolean,
    val latencyMs: Long,
    val detail: String
)

/**
 * Ensures students never see upstream AI vendor brands or raw model identifiers
 * (Gemini, Groq, Mistral, Firebase AI Logic, model SKUs) in any user-facing status,
 * banner, prompt notice, or error message. Admin Studio retains raw provider telemetry.
 */
object CognivaBrandSanitizer {
    private val BRAND_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("\\bLive\\s+Gemini\\s+AI\\s+Logic\\b", RegexOption.IGNORE_CASE) to "Live Cogniva AI",
        Regex("\\bGemini\\s+AI\\s+Logic\\b", RegexOption.IGNORE_CASE) to "Cogniva AI",
        Regex("\\bGemini\\s+Vision\\s+OCR\\b", RegexOption.IGNORE_CASE) to "Cogniva AI Vision OCR",
        Regex("\\bGemini\\s+Vision\\b", RegexOption.IGNORE_CASE) to "Cogniva AI Vision",
        Regex("\\bLive\\s+Gemini\\b", RegexOption.IGNORE_CASE) to "Live Cogniva AI",
        Regex("\\bGemini\\s+AI\\b", RegexOption.IGNORE_CASE) to "Cogniva AI",
        Regex("\\bFirebase\\s+AI\\s+Logic\\b", RegexOption.IGNORE_CASE) to "Cogniva AI",
        Regex("\\bGroq\\s+Cloud\\b", RegexOption.IGNORE_CASE) to "Cogniva AI",
        Regex("\\bMistral\\s+AI\\b", RegexOption.IGNORE_CASE) to "Cogniva AI",
        Regex("\\bGemini\\b", RegexOption.IGNORE_CASE) to "Cogniva AI",
        Regex("\\bGroq\\b", RegexOption.IGNORE_CASE) to "Cogniva AI",
        Regex("\\bMistral\\b", RegexOption.IGNORE_CASE) to "Cogniva AI",
        Regex("\\bApp\\s+Check\\b", RegexOption.IGNORE_CASE) to "security verification",
        Regex("\\b(gemini|llama|mixtral|mistral|pixtral|qwen|deepseek)[-/][a-zA-Z0-9._-]+\\b", RegexOption.IGNORE_CASE) to "Cogniva AI engine"
    )

    fun sanitizeErrorOrStatus(
        rawMessage: String?,
        fallback: String = "Cogniva AI could not complete this request right now. Please try again."
    ): String {
        val trimmed = rawMessage?.trim().orEmpty()
        if (trimmed.isBlank()) return fallback
        var sanitized = trimmed
        for ((pattern, replacement) in BRAND_REPLACEMENTS) {
            sanitized = pattern.replace(sanitized, replacement)
        }
        // Hide API key environment symbol names from student-facing UI
        sanitized = sanitized
            .replace("GROQ_API_KEY", "Cogniva AI configuration", ignoreCase = true)
            .replace("MISTRAL_API_KEY", "Cogniva AI configuration", ignoreCase = true)
            .replace("AI Studio Secrets", "Cogniva AI settings", ignoreCase = true)
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return sanitized.ifBlank { fallback }
    }
}
