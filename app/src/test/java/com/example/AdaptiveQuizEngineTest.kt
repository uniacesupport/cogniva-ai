package com.example

import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.ai.DynamicLessonSection
import com.example.domain.ai.LessonSectionRole
import com.example.domain.model.AdaptiveQuizEngine
import com.example.domain.model.ConceptMasterySummary
import com.example.domain.model.Discipline
import com.example.domain.model.PracticeQuizQuestion
import com.example.domain.model.QuizDifficultyLevel
import com.example.domain.model.QuizEvaluationResult
import com.example.domain.model.QuizMasterySnapshot
import com.example.domain.model.QuizMode
import com.example.domain.model.QuizOption
import com.example.domain.model.QuizQuestionAnswer
import com.example.domain.model.QuizQuestionFormat
import com.example.domain.model.QuizQuestionTypePreference
import com.example.domain.model.QuizScopeContext
import com.example.domain.model.QuizScopeType
import com.example.domain.model.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveQuizEngineTest {

    private fun sampleSnapshot(
        rate: Double? = null,
        total: Int = 0,
        independent: Int = 0,
        assisted: Int = 0,
        misconceptions: List<String> = emptyList(),
        mastered: Boolean = false
    ) = QuizMasterySnapshot(
        successRatePercent = rate,
        totalAttempts = total,
        independentAttempts = independent,
        assistedAttempts = assisted,
        loggedMisconceptions = misconceptions,
        isCourseSkillMastered = mastered
    )

    @Test
    fun recommendsModeDynamicallyFromMasteryHistory() {
        assertEquals(QuizMode.PRACTICE, AdaptiveQuizEngine.computeRecommendedMode(sampleSnapshot()))
        assertEquals(
            QuizMode.ADAPTIVE,
            AdaptiveQuizEngine.computeRecommendedMode(sampleSnapshot(rate = 60.0, total = 3, independent = 3))
        )
        assertEquals(
            QuizMode.ADAPTIVE,
            AdaptiveQuizEngine.computeRecommendedMode(sampleSnapshot(misconceptions = listOf("Sign error")))
        )
        assertEquals(
            QuizMode.ADAPTIVE,
            AdaptiveQuizEngine.computeRecommendedMode(sampleSnapshot(mastered = true))
        )
    }

    @Test
    fun formatsStatusLineWithoutFabricatingBaselineScores() {
        assertEquals("No attempts yet · Baseline diagnostic", sampleSnapshot().formatStatusLine())
        assertEquals(
            "Marked mastered · Ready for transfer challenge",
            sampleSnapshot(mastered = true).formatStatusLine()
        )
        assertEquals(
            "2 assisted attempts · Build independent mastery",
            sampleSnapshot(total = 2, assisted = 2).formatStatusLine()
        )
        assertEquals(
            "Mastery: 78% · 4 attempts",
            sampleSnapshot(rate = 77.6, total = 4, independent = 4).formatStatusLine()
        )
    }

    @Test
    fun computesInitialAndNextDifficultyBasedOnIndependentMastery() {
        assertEquals(
            QuizDifficultyLevel.DEVELOPING,
            AdaptiveQuizEngine.computeInitialDifficulty(sampleSnapshot())
        )
        assertEquals(
            QuizDifficultyLevel.FOUNDATIONAL,
            AdaptiveQuizEngine.computeInitialDifficulty(sampleSnapshot(rate = 30.0, total = 3, independent = 3))
        )
        assertEquals(
            QuizDifficultyLevel.DEVELOPING,
            AdaptiveQuizEngine.computeInitialDifficulty(sampleSnapshot(rate = 55.0, total = 3, independent = 3))
        )
        assertEquals(
            QuizDifficultyLevel.PROFICIENT,
            AdaptiveQuizEngine.computeInitialDifficulty(sampleSnapshot(rate = 75.0, total = 3, independent = 3))
        )
        assertEquals(
            QuizDifficultyLevel.TRANSFER,
            AdaptiveQuizEngine.computeInitialDifficulty(sampleSnapshot(rate = 90.0, total = 4, independent = 4))
        )

        val correctEval = QuizEvaluationResult("q1", true, 1f, "Correct")
        val partialEval = QuizEvaluationResult("q1", false, 0.5f, "Partial")
        val wrongEval = QuizEvaluationResult("q1", false, 0f, "Wrong")

        // Correct without hint steps up; with hint holds
        assertEquals(
            QuizDifficultyLevel.PROFICIENT,
            AdaptiveQuizEngine.computeNextDifficulty(QuizDifficultyLevel.DEVELOPING, correctEval, hintUsed = false)
        )
        assertEquals(
            QuizDifficultyLevel.DEVELOPING,
            AdaptiveQuizEngine.computeNextDifficulty(QuizDifficultyLevel.DEVELOPING, correctEval, hintUsed = true)
        )
        // Partial holds; wrong steps down
        assertEquals(
            QuizDifficultyLevel.DEVELOPING,
            AdaptiveQuizEngine.computeNextDifficulty(QuizDifficultyLevel.DEVELOPING, partialEval, hintUsed = false)
        )
        assertEquals(
            QuizDifficultyLevel.FOUNDATIONAL,
            AdaptiveQuizEngine.computeNextDifficulty(QuizDifficultyLevel.DEVELOPING, wrongEval, hintUsed = false)
        )
        // Bounds respected
        assertEquals(
            QuizDifficultyLevel.TRANSFER,
            AdaptiveQuizEngine.computeNextDifficulty(QuizDifficultyLevel.TRANSFER, correctEval, hintUsed = false)
        )
        assertEquals(
            QuizDifficultyLevel.FOUNDATIONAL,
            AdaptiveQuizEngine.computeNextDifficulty(QuizDifficultyLevel.FOUNDATIONAL, wrongEval, hintUsed = false)
        )
    }

    @Test
    fun resolvesQuestionFormatForMcqWrittenAndMixed() {
        assertEquals(
            QuizQuestionFormat.MULTIPLE_CHOICE,
            AdaptiveQuizEngine.resolveQuestionFormat(QuizQuestionTypePreference.MULTIPLE_CHOICE, 2, QuizDifficultyLevel.TRANSFER)
        )
        assertEquals(
            QuizQuestionFormat.WRITTEN,
            AdaptiveQuizEngine.resolveQuestionFormat(QuizQuestionTypePreference.WRITTEN, 0, QuizDifficultyLevel.FOUNDATIONAL)
        )
        assertEquals(
            QuizQuestionFormat.MULTIPLE_CHOICE,
            AdaptiveQuizEngine.resolveQuestionFormat(QuizQuestionTypePreference.MIXED, 0, QuizDifficultyLevel.DEVELOPING)
        )
        assertEquals(
            QuizQuestionFormat.WRITTEN,
            AdaptiveQuizEngine.resolveQuestionFormat(QuizQuestionTypePreference.MIXED, 2, QuizDifficultyLevel.DEVELOPING)
        )
        assertEquals(
            QuizQuestionFormat.WRITTEN,
            AdaptiveQuizEngine.resolveQuestionFormat(QuizQuestionTypePreference.MIXED, 1, QuizDifficultyLevel.TRANSFER)
        )
    }

    @Test
    fun scalesExamTimerDynamicallyWithCountTypeAndDifficulty() {
        val mcqEasy = AdaptiveQuizEngine.computeExamTimerSeconds(3, QuizQuestionTypePreference.MULTIPLE_CHOICE, QuizDifficultyLevel.FOUNDATIONAL)
        val mixedEasy = AdaptiveQuizEngine.computeExamTimerSeconds(3, QuizQuestionTypePreference.MIXED, QuizDifficultyLevel.FOUNDATIONAL)
        val writtenHard = AdaptiveQuizEngine.computeExamTimerSeconds(5, QuizQuestionTypePreference.WRITTEN, QuizDifficultyLevel.TRANSFER)

        assertEquals(135, mcqEasy)
        assertEquals(225, mixedEasy)
        assertEquals(700, writtenHard)
        assertEquals("2:15", AdaptiveQuizEngine.formatDurationMmSs(mcqEasy))
        assertEquals("0:00", AdaptiveQuizEngine.formatDurationMmSs(-5))
    }

    @Test
    fun gradesMultipleChoiceDeterministicallyWithFeedbackAndMisconception() {
        val q = PracticeQuizQuestion(
            id = "q1",
            index = 0,
            format = QuizQuestionFormat.MULTIPLE_CHOICE,
            difficulty = QuizDifficultyLevel.DEVELOPING,
            conceptName = "Ohm's Law",
            targetedMisconception = "Inverting V and I",
            prompt = "Which equation relates V, I, and R?",
            options = listOf(
                QuizOption("A", "V = IR", true, "Voltage is current times resistance."),
                QuizOption("B", "I = VR", false, "That multiplies voltage and resistance instead of dividing.")
            ),
            rubricPrinciple = "Linear resistive relation"
        )

        val right = AdaptiveQuizEngine.gradeMultipleChoice(q, "A")
        assertTrue(right.isCorrect)
        assertEquals(1f, right.scoreFraction)
        assertNull(right.diagnosedMisconception)
        assertEquals(VerificationStatus.VERIFIED, right.verificationStatus)
        assertTrue(right.feedbackText.contains("Voltage is current"))

        val wrong = AdaptiveQuizEngine.gradeMultipleChoice(q, "B")
        assertFalse(wrong.isCorrect)
        assertEquals(0f, wrong.scoreFraction)
        assertEquals("Inverting V and I", wrong.diagnosedMisconception)
        assertTrue(wrong.feedbackText.contains("Correct answer: V = IR."))
    }

    @Test
    fun computesSummaryAndEarnedMasteryUpgradeStrictly() {
        val scope = QuizScopeContext(
            scopeType = QuizScopeType.LESSON,
            title = "Ohm's Law",
            subtitle = "Unit 1",
            discipline = Discipline.ENGINEERING,
            contentDigest = "V = IR",
            masterySnapshot = sampleSnapshot(mastered = false)
        )
        val questions = (0..2).map { i ->
            PracticeQuizQuestion(
                id = "q$i",
                index = i,
                format = QuizQuestionFormat.MULTIPLE_CHOICE,
                difficulty = QuizDifficultyLevel.DEVELOPING,
                conceptName = if (i < 2) "Ohm's Law" else "Power",
                knowledgeComponentId = "kc_${if (i < 2) 1 else 2}",
                targetedMisconception = if (i == 2) "Missing square on I" else null,
                prompt = "Q$i"
            )
        }
        val answers = questions.associate { q ->
            q.id to QuizQuestionAnswer(q.id, selectedOptionId = "A", hintUsed = false, submitted = true)
        }
        val evals = mapOf(
            "q0" to QuizEvaluationResult("q0", true, 1f, "ok", verificationStatus = VerificationStatus.VERIFIED),
            "q1" to QuizEvaluationResult("q1", true, 1f, "ok", verificationStatus = VerificationStatus.VERIFIED),
            "q2" to QuizEvaluationResult("q2", false, 0.5f, "partial", diagnosedMisconception = "Missing square on I", verificationStatus = VerificationStatus.VERIFIED)
        )

        val summary = AdaptiveQuizEngine.computeSummary(scope, questions, answers, evals, elapsedSeconds = 95)
        assertEquals(3, summary.totalQuestions)
        assertEquals(2, summary.correctCount)
        assertEquals(1, summary.partialCount)
        assertEquals(83, summary.scorePercent) // (1 + 1 + 0.5)/3 = 83.3%
        assertTrue(summary.earnedMasteryUpgrade)
        assertEquals(listOf("Missing square on I"), summary.missedMisconceptions)
        assertEquals(2, summary.conceptBreakdowns.size)

        // Using a hint disables automatic mastery upgrade recommendation
        val hintedAnswers = answers + ("q0" to answers["q0"]!!.copy(hintUsed = true))
        val hintedSummary = AdaptiveQuizEngine.computeSummary(scope, questions, hintedAnswers, evals, elapsedSeconds = 95)
        assertFalse(hintedSummary.earnedMasteryUpgrade)
        assertEquals(1, hintedSummary.hintsUsedCount)
    }

    @Test
    fun buildsMasterySnapshotAndContentDigests() {
        val summaries = listOf(
            ConceptMasterySummary(
                knowledgeComponentId = "kc1",
                conceptName = "Charge",
                discipline = "Physics",
                topic = "Electrostatics",
                eligibleIndependentAttempts = 3,
                independentlyCorrect = 2,
                assistedAttempts = 1,
                assistedCorrect = 1,
                clarificationRequests = 0,
                hintsRequested = 1
            ),
            ConceptMasterySummary(
                knowledgeComponentId = "kc2",
                conceptName = "Current",
                discipline = "Physics",
                topic = "Circuits",
                eligibleIndependentAttempts = 1,
                independentlyCorrect = 1,
                assistedAttempts = 0,
                assistedCorrect = 0,
                clarificationRequests = 0,
                hintsRequested = 0
            )
        )
        val snapshot = AdaptiveQuizEngine.buildMasterySnapshot(summaries, listOf("Unit mismatch", "Unit mismatch"))
        assertEquals(75.0, snapshot.successRatePercent!!, 0.01)
        assertEquals(5, snapshot.totalAttempts)
        assertEquals(4, snapshot.independentAttempts)
        assertEquals(1, snapshot.assistedAttempts)
        assertEquals(listOf("Unit mismatch"), snapshot.loggedMisconceptions)

        val lesson = CourseSkillLesson(
            summaryOverview = "Charge, current, voltage, power, and energy.",
            coreExplanation = "Core SI electrical quantities.",
            keyFormulasAndUnits = "q (C), I (A), V (V), P (W)",
            applicableConditions = "Macroscopic circuits",
            workedExampleProblem = "Compute current.",
            workedExampleSolution = "I = q / t",
            commonPitfalls = "Confusing kW and kWh",
            quickCheckQuestion = "What is the SI unit of charge?",
            quickCheckChoices = listOf("Coulomb", "Ampere", "Volt", "Watt"),
            correctChoiceIndex = 0,
            quickCheckExplanation = "Charge is measured in Coulombs.",
            sections = listOf(
                DynamicLessonSection(title = "SI Units", role = LessonSectionRole.REFERENCE, body = "Charge is measured in Coulombs.")
            ),
            quickTakeaways = listOf("I = dq/dt")
        )
        val digest = AdaptiveQuizEngine.buildLessonContentDigest("Quantities", "Core SI quantities", lesson)
        assertTrue(digest.contains("Charge is measured in Coulombs."))
        assertTrue(digest.contains("I = dq/dt"))
        assertTrue(digest.contains("Avoid repeating this existing quick check verbatim"))

        val unit = CourseCurriculumUnit(
            id = "u1",
            unitNumber = 1,
            title = "Foundations",
            skills = listOf(
                CourseCurriculumSkill(
                    id = "s1",
                    name = "Quantities",
                    description = "Basic SI units",
                    formulaSnippet = "P = VI",
                    lesson = lesson
                )
            )
        )
        val unitDigest = AdaptiveQuizEngine.buildUnitContentDigest(unit)
        assertTrue(unitDigest.contains("Unit 1: Foundations"))
        assertTrue(unitDigest.contains("P = VI"))
    }
}
