package com.example.domain.ai

import com.example.BuildConfig

/**
 * Resolves live provider API credentials injected at build time from AI Studio Secrets via
 * `.env` / BuildConfig without ever falling back to mock credentials or placeholder tokens.
 */
object AiProviderCredentials {

    private val PLACEHOLDER_PREFIXES = listOf("YOUR_", "REPLACE_", "PLACEHOLDER", "CHANGEME", "TODO")

    fun resolveApiKey(provider: AiProviderType): String? = when (provider) {
        AiProviderType.GEMINI -> null // Handled natively by Firebase AI Logic + App Check
        AiProviderType.GROQ -> sanitizeKey(safeBuildConfigField { BuildConfig.GROQ_API_KEY })
        AiProviderType.MISTRAL -> sanitizeKey(safeBuildConfigField { BuildConfig.MISTRAL_API_KEY })
    }

    fun isConfigured(provider: AiProviderType): Boolean = when (provider) {
        AiProviderType.GEMINI -> true
        AiProviderType.GROQ, AiProviderType.MISTRAL -> resolveApiKey(provider) != null
    }

    fun statusSummary(provider: AiProviderType): String = when (provider) {
        AiProviderType.GEMINI -> "Firebase AI Logic + App Check active"
        AiProviderType.GROQ -> if (isConfigured(provider)) {
            "GROQ_API_KEY configured"
        } else {
            "GROQ_API_KEY missing in Secrets"
        }
        AiProviderType.MISTRAL -> if (isConfigured(provider)) {
            "MISTRAL_API_KEY configured"
        } else {
            "MISTRAL_API_KEY missing in Secrets"
        }
    }

    fun secretEnvName(provider: AiProviderType): String? = when (provider) {
        AiProviderType.GEMINI -> null
        AiProviderType.GROQ -> "GROQ_API_KEY"
        AiProviderType.MISTRAL -> "MISTRAL_API_KEY"
    }

    private fun safeBuildConfigField(getter: () -> String?): String? = try {
        getter()
    } catch (_: Throwable) {
        null
    }

    internal fun sanitizeKey(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (trimmed.equals("null", ignoreCase = true)) return null
        val upper = trimmed.uppercase()
        if (PLACEHOLDER_PREFIXES.any { upper.startsWith(it) }) return null
        return trimmed
    }
}
