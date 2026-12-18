package com.example

import com.example.domain.ai.AiEngineConfig
import com.example.domain.ai.AiGatewaySchemas
import com.example.domain.ai.AiProviderType
import com.example.domain.ai.CognivaBrandSanitizer
import com.example.domain.ai.ProviderModelSelection
import com.example.domain.ai.extractRawJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderMultiEngineTest {

    @Test
    fun `AiEngineConfig serializes to Firestore map and deserializes faithfully`() {
        val original = AiEngineConfig(
            activeProvider = AiProviderType.GROQ,
            providerSelections = mapOf(
                AiProviderType.GEMINI to ProviderModelSelection(
                    primaryModel = "gemini-4-hydrogen",
                    fallbackModel = "gemini-3.5-flash-lite",
                    visionModel = "gemini-4-hydrogen"
                ),
                AiProviderType.GROQ to ProviderModelSelection(
                    primaryModel = "llama-3.3-70b-versatile",
                    fallbackModel = "llama-3.1-8b-instant",
                    visionModel = "meta-llama/llama-4-scout-17b-16e-instruct"
                ),
                AiProviderType.MISTRAL to ProviderModelSelection(
                    primaryModel = "mistral-large-latest",
                    fallbackModel = "mistral-small-latest",
                    visionModel = "pixtral-large-latest"
                )
            ),
            allowCrossProviderFallback = true,
            backupProvider = AiProviderType.MISTRAL
        )

        val map = original.toFirestoreMap(updatedByUid = "admin_123")
        val restored = AiEngineConfig.fromFirestoreMap(map)

        assertEquals(AiProviderType.GROQ, restored.activeProvider)
        assertEquals("llama-3.3-70b-versatile", restored.activeSelection().primaryModel)
        assertEquals("meta-llama/llama-4-scout-17b-16e-instruct", restored.activeSelection().visionModel)
        assertEquals("mistral-large-latest", restored.selectionFor(AiProviderType.MISTRAL).primaryModel)
        assertTrue(restored.allowCrossProviderFallback)
        assertEquals(AiProviderType.MISTRAL, restored.backupProvider)
        assertEquals("admin_123", restored.updatedBy)
    }

    @Test
    fun `default AiEngineConfig disables failover and allows saving Groq and Mistral models while Gemini is active`() {
        val defaults = AiEngineConfig()
        assertFalse(defaults.allowCrossProviderFallback)
        assertNull(defaults.backupProvider)

        val configured = defaults
            .withSelection(
                AiProviderType.GROQ,
                ProviderModelSelection(primaryModel = "llama-3.3-70b-versatile")
            )
            .withSelection(
                AiProviderType.MISTRAL,
                ProviderModelSelection(primaryModel = "mistral-large-latest")
            )

        // Even before Groq/Mistral keys are present, storing their model IDs with Gemini active must pass
        val validationError = configured.validateForSave(
            isProviderCredentialReady = { it == AiProviderType.GEMINI },
            secretEnvName = { "${it.shortLabel.uppercase()}_API_KEY" }
        )
        assertNull(validationError)

        // Round-trip through Firestore map keeps both providers' models
        val restored = AiEngineConfig.fromFirestoreMap(configured.toFirestoreMap("admin_1"))
        assertEquals("llama-3.3-70b-versatile", restored.selectionFor(AiProviderType.GROQ).primaryModel)
        assertEquals("mistral-large-latest", restored.selectionFor(AiProviderType.MISTRAL).primaryModel)
        assertTrue(configured.hasSameSettingsAs(restored))
    }

    @Test
    fun `validateForSave rejects unconfigured active provider and incomplete failover configuration`() {
        val missingGroqKey = AiEngineConfig(activeProvider = AiProviderType.GROQ)
            .withSelection(AiProviderType.GROQ, ProviderModelSelection(primaryModel = "llama-3.3-70b-versatile"))
        val keyErr = missingGroqKey.validateForSave(
            isProviderCredentialReady = { it == AiProviderType.GEMINI },
            secretEnvName = { if (it == AiProviderType.GROQ) "GROQ_API_KEY" else null }
        )
        assertNotNull(keyErr)
        assertTrue(keyErr!!.contains("GROQ_API_KEY"))

        val failoverNoBackup = AiEngineConfig(allowCrossProviderFallback = true, backupProvider = null)
        val noBackupErr = failoverNoBackup.validateForSave(isProviderCredentialReady = { true })
        assertNotNull(noBackupErr)
        assertTrue(noBackupErr!!.contains("Backup Provider"))

        val failoverBlankBackupModel = AiEngineConfig(
            allowCrossProviderFallback = true,
            backupProvider = AiProviderType.MISTRAL
        )
        val blankBackupErr = failoverBlankBackupModel.validateForSave(isProviderCredentialReady = { true })
        assertNotNull(blankBackupErr)
        assertTrue(blankBackupErr!!.contains("Mistral"))
    }

    @Test
    fun `fromFirestoreMap defaults allowCrossProviderFallback to false when backupProvider missing`() {
        val legacy = AiEngineConfig.fromFirestoreMap(mapOf("activeProvider" to "gemini"))
        assertFalse(legacy.allowCrossProviderFallback)
        assertNull(legacy.backupProvider)
    }

    @Test
    fun `extractRawJsonObject strips reasoning tags and markdown code fences`() {
        val wrapped = """
            <think>Let me double check the schema fields.</think>
            ```json
            {"classification": "CORRECT", "shouldAdvanceStep": true}
            ```
        """.trimIndent()

        val extracted = extractRawJsonObject(wrapped)
        assertEquals("""{"classification": "CORRECT", "shouldAdvanceStep": true}""", extracted)

        val contract = AiGatewaySchemas.evaluationSchema.toPromptJsonContract()
        assertTrue(contract.contains("\"classification\""))
        assertTrue(contract.contains("\"shouldAdvanceStep\""))
        assertNotNull(AiGatewaySchemas.evaluationSchema.toFirebaseSchema())
    }

    @Test
    fun `CognivaBrandSanitizer strips vendor names and raw SKUs from student-facing errors`() {
        val raw = "Groq Cloud HTTP 429 on llama-3.3-70b-versatile; Gemini AI Logic App Check and MISTRAL_API_KEY missing in AI Studio Secrets."
        val sanitized = CognivaBrandSanitizer.sanitizeErrorOrStatus(raw)

        assertFalse(sanitized.contains("Groq", ignoreCase = true))
        assertFalse(sanitized.contains("Gemini", ignoreCase = true))
        assertFalse(sanitized.contains("Mistral", ignoreCase = true))
        assertFalse(sanitized.contains("llama-3.3-70b-versatile", ignoreCase = true))
        assertFalse(sanitized.contains("App Check", ignoreCase = true))
        assertFalse(sanitized.contains("MISTRAL_API_KEY", ignoreCase = true))
        assertTrue(sanitized.contains("Cogniva AI"))
    }
}
