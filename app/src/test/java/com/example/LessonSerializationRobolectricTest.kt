package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.CourseRepository
import com.example.data.repository.parseSkillLessonFromJson
import com.example.data.repository.serializeSkillLessonToJson
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.ai.DynamicLessonSection
import com.example.domain.ai.ExampleGenerationIntent
import com.example.domain.ai.LessonExample
import com.example.domain.ai.LessonExampleType
import com.example.domain.ai.LessonPracticeFormat
import com.example.domain.ai.LessonPracticeQuestion
import com.example.domain.ai.LessonSectionRole
import com.example.domain.ai.WorkedSolutionStep
import com.example.domain.model.Discipline
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LessonSerializationRobolectricTest {

    @Test
    fun `serializeSkillLessonToJson and parseSkillLessonFromJson preserve typed examples and progressive checkpoints`() {
        val original = CourseSkillLesson(
            summaryOverview = "Understand enzyme kinetics",
            coreExplanation = "Catalysts lower activation energy.",
            keyFormulasAndUnits = "",
            applicableConditions = "",
            workedExampleProblem = "Trace Michaelis-Menten curve",
            workedExampleSolution = "Detailed steps",
            commonPitfalls = "",
            quickCheckQuestion = "What is Km?",
            quickCheckChoices = listOf("Substrate affinity metric", "Max velocity"),
            correctChoiceIndex = 0,
            quickCheckExplanation = "Km is the substrate concentration at 1/2 Vmax.",
            sections = listOf(
                DynamicLessonSection("Catalytic Mechanism", LessonSectionRole.PROCESS, "Enzyme binds substrate.")
            ),
            examples = listOf(
                LessonExample(
                    id = "ex_bio_1",
                    exampleType = LessonExampleType.MECHANISM_TRACE,
                    typeLabel = "Enzyme Assay",
                    title = "Competitive Inhibitor Effect",
                    contextOrPrompt = "Add an inhibitor resembling the substrate.",
                    observations = listOf("Apparent Km increases", "Vmax remains unchanged"),
                    steps = listOf(
                        WorkedSolutionStep(1, "Analyze binding", "Inhibitor competes for the active site.", emptyList())
                    ),
                    finalAnswer = null,
                    takeaway = "High substrate concentration outcompetes the inhibitor.",
                    solutionSummary = "Competitive inhibition raises apparent Km.",
                    intentTag = ExampleGenerationIntent.REAL_WORLD_APPLICATION
                )
            ),
            practiceQuestions = listOf(
                LessonPracticeQuestion(
                    id = "cp_1",
                    format = LessonPracticeFormat.PREDICT_OUTCOME,
                    difficultyLabel = "Predict Outcome",
                    prompt = "What happens if [S] >> Ki?",
                    choices = emptyList(),
                    rubricAnswer = "Reaction velocity approaches Vmax.",
                    hint = "Think about active site occupancy probability.",
                    explanation = "Excess substrate outcompetes the competitive inhibitor."
                ),
                LessonPracticeQuestion(
                    id = "cp_2",
                    format = LessonPracticeFormat.NUMERIC_INPUT,
                    difficultyLabel = "Calculate Rate",
                    prompt = "Find V0 at [S] = Km when Vmax = 40 uM/min.",
                    acceptedNumericValue = 20.0,
                    numericToleranceFraction = 0.02,
                    expectedUnit = "uM/min",
                    hint = "Substitute [S] = Km into Michaelis-Menten.",
                    explanation = "V0 = Vmax / 2 = 20 uM/min."
                )
            )
        )

        val json = serializeSkillLessonToJson(original)
        val restored = parseSkillLessonFromJson(json)
        assertNotNull(restored)
        assertEquals(1, restored!!.examples.size)
        assertEquals(LessonExampleType.MECHANISM_TRACE, restored.examples.first().exampleType)
        assertEquals(ExampleGenerationIntent.REAL_WORLD_APPLICATION, restored.examples.first().intentTag)
        assertEquals(listOf("Apparent Km increases", "Vmax remains unchanged"), restored.examples.first().observations)
        assertEquals(2, restored.practiceQuestions.size)
        assertEquals(LessonPracticeFormat.PREDICT_OUTCOME, restored.practiceQuestions[0].format)
        assertEquals(LessonPracticeFormat.NUMERIC_INPUT, restored.practiceQuestions[1].format)
        assertEquals(20.0, restored.practiceQuestions[1].acceptedNumericValue!!, 1e-6)
        assertEquals("uM/min", restored.practiceQuestions[1].expectedUnit)
    }

    @Test
    fun `CourseRepository appendSkillLessonExample appends non-duplicate examples up to cap`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = CourseRepository(context)
        val baseLesson = CourseSkillLesson(
            summaryOverview = "KVL overview",
            coreExplanation = "Sum of voltages around a closed loop is zero.",
            keyFormulasAndUnits = "",
            applicableConditions = "",
            workedExampleProblem = "Single loop with 12V source",
            workedExampleSolution = "Step 1",
            commonPitfalls = "",
            quickCheckQuestion = "What is sum of loop voltages?",
            quickCheckChoices = listOf("0 V", "12 V"),
            correctChoiceIndex = 0,
            quickCheckExplanation = "Conservation of energy.",
            examples = listOf(
                LessonExample(id = "ex_base", title = "Base Loop", contextOrPrompt = "Find I in 12V loop")
            )
        )
        val course = CognivaCourse(
            id = "crs_test_${System.nanoTime()}",
            courseTitle = "Applied Electricity",
            discipline = Discipline.ENGINEERING,
            sourceText = "KVL",
            units = listOf(
                CourseCurriculumUnit(
                    id = "u1",
                    unitNumber = 1,
                    title = "DC Circuits",
                    skills = listOf(
                        CourseCurriculumSkill(
                            id = "sk1",
                            name = "Kirchhoff's Voltage Law",
                            lesson = baseLesson
                        )
                    )
                )
            )
        )
        repo.saveCourse(course)

        val extra = LessonExample(
            id = "ex_simpler",
            title = "Simple 2-Resistor Loop",
            contextOrPrompt = "Find voltage drop across R2",
            intentTag = ExampleGenerationIntent.SIMPLER
        )
        val updated = repo.appendSkillLessonExample(course.id, "sk1", extra, maxExamples = 8)
        assertNotNull(updated)
        val storedExamples = updated!!.units.first().skills.first().lesson!!.resolvedExamples()
        assertEquals(2, storedExamples.size)
        assertTrue(storedExamples.any { it.intentTag == ExampleGenerationIntent.SIMPLER })

        // Duplicate prompt must not create duplicate entries
        val deduped = repo.appendSkillLessonExample(course.id, "sk1", extra.copy(id = "ex_dup"), maxExamples = 8)
        assertEquals(2, deduped!!.units.first().skills.first().lesson!!.resolvedExamples().size)
    }
}
