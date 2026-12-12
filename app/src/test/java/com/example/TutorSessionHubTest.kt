package com.example

import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.engine.TutorSessionLifecycleStatus
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorSessionHubTest {

    private fun makeSession(
        id: String,
        title: String,
        state: SessionState,
        discipline: String = "Engineering",
        course: String? = null,
        topic: String = "",
        currentStepIndex: Int = 0,
        totalSteps: Int = 3,
        independentCompleted: Boolean = state == SessionState.SESSION_COMPLETED,
        updatedAt: Long = 1000L
    ) = TutoringSessionEntity(
        id = id,
        title = title,
        rawInputText = title,
        confirmedProblemText = title,
        givenSummary = "",
        requiredSummary = "",
        missingInfoNotes = "",
        attachmentUri = null,
        attachmentFileName = null,
        attachmentMimeType = null,
        attachmentPageCount = 0,
        discipline = discipline,
        university = null,
        faculty = null,
        course = course,
        topic = topic,
        subtopic = "",
        activeKnowledgeComponentId = null,
        sessionState = state.name,
        pausedFromState = null,
        pausedStepIndex = null,
        currentStepIndex = currentStepIndex,
        totalSteps = totalSteps,
        extractionStatus = "VERIFIED",
        aiCapabilityStatus = "VERIFIED",
        independentCompleted = independentCompleted,
        hintsUsedCount = 0,
        clarificationCount = 0,
        createdAt = 500L,
        updatedAt = updatedAt
    )

    @Test
    fun classifySessionLifecycle_separatesCompletedFromAllInProgressStates() {
        assertEquals(
            TutorSessionLifecycleStatus.COMPLETED,
            TutoringFlowSupport.classifySessionLifecycle(SessionState.SESSION_COMPLETED.name)
        )

        val nonCompletedStates = SessionState.entries.filter { it != SessionState.SESSION_COMPLETED }
        assertTrue(nonCompletedStates.isNotEmpty())
        for (state in nonCompletedStates) {
            assertEquals(
                "Expected $state to be IN_PROGRESS",
                TutorSessionLifecycleStatus.IN_PROGRESS,
                TutoringFlowSupport.classifySessionLifecycle(state.name)
            )
        }
    }

    @Test
    fun partitionTutorHubSessions_supportsMultipleInProgressAndSortsNewestFirst() {
        val sessions = listOf(
            makeSession("c1", "Old Completed", SessionState.SESSION_COMPLETED, updatedAt = 100L),
            makeSession("p1", "Fluid Shear", SessionState.WAITING_FOR_STUDENT, currentStepIndex = 1, updatedAt = 300L),
            makeSession("p2", "Beam Bending", SessionState.HINT_PROVIDED, currentStepIndex = 0, updatedAt = 500L),
            makeSession("c2", "Fluid Classification", SessionState.SESSION_COMPLETED, updatedAt = 400L),
            makeSession("p3", "Thermodynamics Check", SessionState.INDEPENDENT_CHECK, currentStepIndex = 2, updatedAt = 200L)
        )

        val sections = TutoringFlowSupport.partitionTutorHubSessions(sessions)

        assertEquals(listOf("p2", "p1", "p3"), sections.inProgress.map { it.id })
        assertEquals(listOf("c2", "c1"), sections.recentlyCompleted.map { it.id })
        assertEquals(sessions.size, sections.inProgress.size + sections.recentlyCompleted.size)
    }

    @Test
    fun findMatchingInProgressSession_reusesUnfinishedAndIgnoresCompleted() {
        val prompt = "Guide me through understanding and applying: Distinguish between fluids and solids (Fundamentals of Fluid Mechanics)"
        val sessions = listOf(
            makeSession(
                id = "done_1",
                title = prompt,
                state = SessionState.SESSION_COMPLETED,
                course = "Fundamentals of Fluid Mechanics",
                updatedAt = 900L
            ),
            makeSession(
                id = "active_old",
                title = prompt,
                state = SessionState.WAITING_FOR_STUDENT,
                course = "Fundamentals of Fluid Mechanics",
                updatedAt = 200L
            ),
            makeSession(
                id = "active_new",
                title = "  $prompt  ",
                state = SessionState.INDEPENDENT_CHECK,
                course = "fundamentals of fluid mechanics",
                updatedAt = 500L
            )
        )

        val match = TutoringFlowSupport.findMatchingInProgressSession(
            sessions = sessions,
            problemText = prompt,
            course = "Fundamentals of Fluid Mechanics"
        )
        assertNotNull(match)
        assertEquals("active_new", match?.id)

        val completedOnlyMatch = TutoringFlowSupport.findMatchingInProgressSession(
            sessions = listOf(sessions.first()),
            problemText = prompt,
            course = "Fundamentals of Fluid Mechanics"
        )
        assertNull(completedOnlyMatch)
    }

    @Test
    fun computeSessionProgressFraction_distinguishesLastStepVerificationAndCompleted() {
        val step1 = makeSession("s1", "P", SessionState.WAITING_FOR_STUDENT, currentStepIndex = 0, totalSteps = 3)
        val step2 = makeSession("s2", "P", SessionState.WAITING_FOR_STUDENT, currentStepIndex = 1, totalSteps = 3)
        val step3 = makeSession("s3", "P", SessionState.WAITING_FOR_STUDENT, currentStepIndex = 2, totalSteps = 3)
        val finalCheck = makeSession("s4", "P", SessionState.INDEPENDENT_CHECK, currentStepIndex = 2, totalSteps = 3)
        val done = makeSession("s5", "P", SessionState.SESSION_COMPLETED, currentStepIndex = 2, totalSteps = 3)

        assertEquals(0.0f, TutoringFlowSupport.computeSessionProgressFraction(step1), 0.001f)
        assertEquals(0.25f, TutoringFlowSupport.computeSessionProgressFraction(step2), 0.001f)
        assertEquals(0.50f, TutoringFlowSupport.computeSessionProgressFraction(step3), 0.001f)
        assertEquals(0.75f, TutoringFlowSupport.computeSessionProgressFraction(finalCheck), 0.001f)
        assertEquals(1.0f, TutoringFlowSupport.computeSessionProgressFraction(done), 0.001f)
    }

    @Test
    fun buildSessionProgressLabel_avoidsRepeatingCourseAndDistinguishesVerification() {
        val lastStep = makeSession(
            id = "p1",
            title = "Distinguishing Between Fluids and Solids",
            state = SessionState.WAITING_FOR_STUDENT,
            course = "Fundamentals of Fluid Mechanics",
            topic = "Fundamentals of Fluid Mechanics",
            currentStepIndex = 2,
            totalSteps = 3
        )
        assertEquals(
            "Step 3 of 3 · Verification next",
            TutoringFlowSupport.buildSessionProgressLabel(lastStep)
        )

        val finalCheck = makeSession(
            id = "p2",
            title = "Distinguishing Between Fluids and Solids",
            state = SessionState.INDEPENDENT_CHECK,
            course = "Fundamentals of Fluid Mechanics",
            topic = "Fundamentals of Fluid Mechanics",
            currentStepIndex = 2,
            totalSteps = 3
        )
        assertEquals(
            "3/3 steps done · Verification pending",
            TutoringFlowSupport.buildSessionProgressLabel(finalCheck)
        )

        val verified = makeSession(
            id = "c1",
            title = "Fluid Classification",
            state = SessionState.SESSION_COMPLETED,
            currentStepIndex = 2,
            totalSteps = 3,
            independentCompleted = true
        )
        assertEquals(
            "3/3 steps · Verified",
            TutoringFlowSupport.buildSessionProgressLabel(verified)
        )

        val assistedComplete = makeSession(
            id = "c2",
            title = "Fluid Classification",
            state = SessionState.SESSION_COMPLETED,
            currentStepIndex = 2,
            totalSteps = 3,
            independentCompleted = false
        )
        assertEquals(
            "3/3 steps completed",
            TutoringFlowSupport.buildSessionProgressLabel(assistedComplete)
        )
    }
}
