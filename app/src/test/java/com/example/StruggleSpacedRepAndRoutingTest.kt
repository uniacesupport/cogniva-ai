package com.example

import com.example.data.local.entity.LearningAttemptEntity
import com.example.domain.ai.AiBudgetConfig
import com.example.domain.ai.AiEngineConfig
import com.example.domain.ai.AiProviderType
import com.example.domain.ai.AiTaskType
import com.example.domain.ai.ProviderModelSelection
import com.example.domain.ai.TaskRoutingRule
import com.example.domain.ai.parseSseUsage
import com.example.domain.engine.ReviewQuality
import com.example.domain.engine.SpacedRepetitionEngine
import com.example.domain.engine.SpacedRepetitionItem
import com.example.domain.model.ErrorCategory
import com.example.domain.model.StruggleEvent
import com.example.domain.model.StruggleProfileEngine
import com.example.domain.model.StruggleSource
import com.example.domain.model.StruggleTrend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StruggleSpacedRepAndRoutingTest {

    @Test
    fun `ErrorCategory classify distinguishes conceptual calculation careless and knowledge gap`() {
        assertEquals(
            ErrorCategory.CONCEPTUAL_MISUNDERSTANDING,
            ErrorCategory.classify(
                misconception = "Confused chain rule direction when differentiating composite function",
                methodCorrect = false
            )
        )
        assertEquals(
            ErrorCategory.CALCULATION_ERROR,
            ErrorCategory.classify(
                misconception = "Arithmetic slip when simplifying fraction denominator",
                methodCorrect = true,
                calculationCorrect = false
            )
        )
        assertEquals(
            ErrorCategory.CARELESS_MISTAKE,
            ErrorCategory.classify(
                misconception = "Forgot unit conversion from mA to A in final answer",
                methodCorrect = true,
                calculationCorrect = true,
                unitCorrect = false
            )
        )
        assertEquals(
            ErrorCategory.KNOWLEDGE_GAP,
            ErrorCategory.classify(
                usedHintOrClarification = true
            )
        )
    }

    @Test
    fun `StruggleProfileEngine aggregates multi-source events and detects repeated struggle vs improvement`() {
        val conceptName = "Ohm's Law & Nodal Analysis"
        val discipline = "Engineering"
        val key = StruggleProfileEngine.canonicalConceptKey(conceptName, discipline)
        val baseTime = 1_700_000_000_000L

        val repeatedEvents = listOf(
            StruggleEvent(
                id = "e1",
                userId = "u1",
                conceptKey = key,
                conceptName = conceptName,
                discipline = discipline,
                topic = "Circuits",
                source = StruggleSource.COURSE_CHECKPOINT,
                isCorrect = false,
                wasIndependent = true,
                errorCategory = ErrorCategory.CONCEPTUAL_MISUNDERSTANDING,
                misconceptionDetail = "Inverted branch current direction at reference node",
                timestamp = baseTime + 1000
            ),
            StruggleEvent(
                id = "e2",
                userId = "u1",
                conceptKey = key,
                conceptName = conceptName,
                discipline = discipline,
                topic = "Circuits",
                source = StruggleSource.PRACTICE_QUIZ,
                isCorrect = false,
                wasIndependent = true,
                errorCategory = ErrorCategory.CONCEPTUAL_MISUNDERSTANDING,
                misconceptionDetail = "Inverted branch current direction at reference node",
                timestamp = baseTime + 2000
            ),
            StruggleEvent(
                id = "e3",
                userId = "u1",
                conceptKey = key,
                conceptName = conceptName,
                discipline = discipline,
                topic = "Circuits",
                source = StruggleSource.SOCRATIC_TUTORING,
                isCorrect = false,
                wasIndependent = false,
                errorCategory = ErrorCategory.KNOWLEDGE_GAP,
                timestamp = baseTime + 3000
            )
        )

        val profiles = StruggleProfileEngine.buildProfiles(
            events = repeatedEvents,
            legacyAttempts = emptyList<LearningAttemptEntity>()
        )
        assertEquals(1, profiles.size)
        val profile = profiles.first()
        assertEquals(StruggleTrend.REPEATED_STRUGGLE, profile.trend)
        assertEquals(ErrorCategory.CONCEPTUAL_MISUNDERSTANDING, profile.dominantErrorCategory)
        assertEquals(3, profile.sourcesObserved.size)
        assertEquals("Inverted branch current direction at reference node", profile.topMisconceptions.first())

        // Now add recent independent successes -> should transition to IMPROVING
        val recoveringEvents = repeatedEvents + listOf(
            StruggleEvent(
                id = "e4",
                userId = "u1",
                conceptKey = key,
                conceptName = conceptName,
                discipline = discipline,
                topic = "Circuits",
                source = StruggleSource.EXAM_MODE,
                isCorrect = true,
                wasIndependent = true,
                errorCategory = ErrorCategory.NONE,
                timestamp = baseTime + 4000
            ),
            StruggleEvent(
                id = "e5",
                userId = "u1",
                conceptKey = key,
                conceptName = conceptName,
                discipline = discipline,
                topic = "Circuits",
                source = StruggleSource.PRACTICE_DRILL,
                isCorrect = true,
                wasIndependent = true,
                errorCategory = ErrorCategory.NONE,
                timestamp = baseTime + 5000
            )
        )
        val updatedProfile = StruggleProfileEngine.buildProfiles(recoveringEvents, emptyList()).first()
        assertEquals(StruggleTrend.IMPROVING, updatedProfile.trend)
        assertTrue(updatedProfile.masteryScore > profile.masteryScore)
    }

    @Test
    fun `SpacedRepetitionEngine compresses interval for repeated struggle compared to neutral concept`() {
        val now = 1_700_000_000_000L
        val baseItem = SpacedRepetitionItem(
            id = "sr1",
            userId = "u1",
            conceptKey = "mathematics__chain_rule",
            conceptName = "Chain Rule",
            discipline = "Mathematics",
            frontPrompt = "Differentiate sin(3x^2)",
            backAnswer = "6x cos(3x^2)",
            repetitions = 2,
            intervalDays = 6,
            easeFactor = 2.5
        )
        val struggleEvents = listOf(
            StruggleEvent(
                id = "s1", userId = "u1", conceptKey = "mathematics__chain_rule", conceptName = "Chain Rule",
                discipline = "Mathematics", topic = "Derivatives", source = StruggleSource.COURSE_CHECKPOINT,
                isCorrect = false, wasIndependent = true, errorCategory = ErrorCategory.CONCEPTUAL_MISUNDERSTANDING,
                timestamp = now - 3000
            ),
            StruggleEvent(
                id = "s2", userId = "u1", conceptKey = "mathematics__chain_rule", conceptName = "Chain Rule",
                discipline = "Mathematics", topic = "Derivatives", source = StruggleSource.PRACTICE_QUIZ,
                isCorrect = false, wasIndependent = true, errorCategory = ErrorCategory.CONCEPTUAL_MISUNDERSTANDING,
                timestamp = now - 2000
            )
        )
        val struggleProfile = StruggleProfileEngine.buildProfiles(struggleEvents, emptyList()).first()
        val struggleScheduled = SpacedRepetitionEngine.scheduleNextReview(
            current = baseItem,
            quality = ReviewQuality.GOOD,
            struggleProfile = struggleProfile,
            nowMillis = now
        )
        val normalScheduled = SpacedRepetitionEngine.scheduleNextReview(
            current = baseItem,
            quality = ReviewQuality.GOOD,
            struggleProfile = null,
            nowMillis = now
        )

        assertTrue(struggleScheduled.intervalDays < normalScheduled.intervalDays)
        assertEquals(3, struggleScheduled.repetitions)

        // Again (lapse) resets repetitions and keeps interval = 0 (4-hr short-term review)
        val lapsed = SpacedRepetitionEngine.scheduleNextReview(
            current = normalScheduled,
            quality = ReviewQuality.AGAIN,
            struggleProfile = struggleProfile,
            nowMillis = now
        )
        assertEquals(0, lapsed.repetitions)
        assertEquals(0, lapsed.intervalDays)
    }

    @Test
    fun `AiEngineConfig resolveCandidateProviders honors task routes vision constraints and config round-trip`() {
        val config = AiEngineConfig(
            activeProvider = AiProviderType.GEMINI,
            providerSelections = mapOf(
                AiProviderType.GEMINI to ProviderModelSelection(
                    primaryModel = "gemini-2.5-flash",
                    fallbackModel = "gemini-2.5-flash-lite",
                    visionModel = "gemini-2.5-flash"
                ),
                AiProviderType.GROQ to ProviderModelSelection(
                    primaryModel = "llama-3.3-70b-versatile",
                    fallbackModel = "llama-3.1-8b-instant",
                    visionModel = ""
                ),
                AiProviderType.MISTRAL to ProviderModelSelection(
                    primaryModel = "mistral-large-latest",
                    fallbackModel = "mistral-small-latest",
                    visionModel = ""
                )
            ),
            allowCrossProviderFallback = true,
            backupProvider = AiProviderType.GROQ,
            taskRoutingEnabled = true,
            taskRoutes = mapOf(
                AiTaskType.FAST_CHAT to TaskRoutingRule(AiProviderType.GROQ, AiProviderType.MISTRAL),
                AiTaskType.LESSON_GENERATION to TaskRoutingRule(AiProviderType.MISTRAL, AiProviderType.GEMINI),
                AiTaskType.VISION_OCR to TaskRoutingRule(AiProviderType.GEMINI, null)
            ),
            budgetConfig = AiBudgetConfig(
                dailyTokenLimit = 250_000L,
                dailyRequestLimit = 120,
                alertThresholdPercent = 85,
                enforceHardCap = true
            )
        )

        val chatOrder = config.resolveCandidateProviders(
            taskType = AiTaskType.FAST_CHAT,
            requiresVision = false,
            isProviderEligible = { true }
        )
        assertEquals(listOf(AiProviderType.GROQ, AiProviderType.MISTRAL, AiProviderType.GEMINI), chatOrder)

        val lessonOrder = config.resolveCandidateProviders(
            taskType = AiTaskType.LESSON_GENERATION,
            requiresVision = false,
            isProviderEligible = { true }
        )
        assertEquals(listOf(AiProviderType.MISTRAL, AiProviderType.GEMINI, AiProviderType.GROQ), lessonOrder)

        // Groq and Mistral lack visionModel here -> only Gemini should be eligible for VISION_OCR
        val visionOrder = config.resolveCandidateProviders(
            taskType = AiTaskType.VISION_OCR,
            requiresVision = true,
            isProviderEligible = { true }
        )
        assertEquals(listOf(AiProviderType.GEMINI), visionOrder)

        // Firestore serialization round-trip preserves task routes and budgets
        val firestoreMap = config.toFirestoreMap("admin_uid")
        val restored = AiEngineConfig.fromFirestoreMap(firestoreMap)
        assertEquals(true, restored.taskRoutingEnabled)
        assertEquals(AiProviderType.GROQ, restored.routeFor(AiTaskType.FAST_CHAT).preferredProvider)
        assertEquals(AiProviderType.MISTRAL, restored.routeFor(AiTaskType.FAST_CHAT).fallbackProvider)
        assertEquals(AiProviderType.MISTRAL, restored.routeFor(AiTaskType.LESSON_GENERATION).preferredProvider)
        assertEquals(250_000L, restored.budgetConfig.dailyTokenLimit)
        assertEquals(120, restored.budgetConfig.dailyRequestLimit)
        assertEquals(85, restored.budgetConfig.alertThresholdPercent)
        assertEquals(true, restored.budgetConfig.enforceHardCap)
    }

    @Test
    fun `parseSseUsage parses standard and x_groq usage objects accurately`() {
        val standard = """{"id":"1","choices":[],"usage":{"prompt_tokens":140,"completion_tokens":60,"total_tokens":200}}"""
        val u1 = parseSseUsage(standard)
        assertNotNull(u1)
        assertEquals(140, u1!!.promptTokens)
        assertEquals(60, u1.completionTokens)
        assertEquals(200, u1.totalTokens)

        val groqChunk = """{"id":"2","x_groq":{"usage":{"prompt_tokens":95,"completion_tokens":45,"total_tokens":140}}}"""
        val u2 = parseSseUsage(groqChunk)
        assertNotNull(u2)
        assertEquals(140, u2!!.totalTokens)

        val noUsage = """{"id":"3","choices":[{"delta":{"content":"hello"}}]}"""
        assertNull(parseSseUsage(noUsage))
    }
}
