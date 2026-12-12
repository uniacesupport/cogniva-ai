package com.example

import com.example.data.local.entity.TutoringSessionEntity
import com.example.domain.engine.TutorSessionLifecycleStatus
import com.example.domain.engine.TutoringFlowSupport
import com.example.domain.model.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorSessionHubTest {

    private fun makeSession(
        id: String,
        title: String,
        state: SessionState,
        discipline: String = "Engineering",
        topic: String = "",
        currentStepIndex: Int = 0,
        totalSteps: Int = 3,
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
        course = null,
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
        independentCompleted = state == SessionState.SESSION_COMPLETED,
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
    fun partitionTutorHubSessions_preservesCompletedSessionAsReadOnlyAfterReview() {
        val completed = makeSession(
            id = "done_1",
            title = "Fluid Classification",
            state = SessionState.SESSION_COMPLETED,
            currentStepIndex = 2,
            totalSteps = 3,
            updatedAt = 900L
        )
        val sections = TutoringFlowSupport.partitionTutorHubSessions(listOf(completed))
        assertTrue(sections.inProgress.isEmpty())
        assertEquals(1, sections.recentlyCompleted.size)
        assertEquals(SessionState.SESSION_COMPLETED.name, sections.recentlyCompleted.first().sessionState)
        assertEquals(900L, sections.recentlyCompleted.first().updatedAt)
        assertTrue(sections.recentlyCompleted.first().independentCompleted)
    }

    @Test
    fun buildSessionProgressLabel_formatsInProgressAndCompletedClearly() {
        val inProgress = makeSession(
            id = "p1",
            title = "Fluid Shear Problem",
            state = SessionState.WAITING_FOR_STUDENT,
            topic = "Deformation Under Shear Stress",
            currentStepIndex = 1,
            totalSteps = 3
        )
        assertEquals(
            "Step 2 of 3 · Deformation Under Shear Stress",
            TutoringFlowSupport.buildSessionProgressLabel(inProgress)
        )

        val finalCheck = makeSession(
            id = "p2",
            title = "Final Check",
            state = SessionState.INDEPENDENT_CHECK,
            topic = "Viscosity",
            currentStepIndex = 2,
            totalSteps = 3
        )
        assertEquals(
            "Final Verification · Viscosity",
            TutoringFlowSupport.buildSessionProgressLabel(finalCheck)
        )

        val needsConfirm = makeSession(
            id = "p3",
            title = "Photo Upload",
            state = SessionState.INPUT_VALIDATION,
            totalSteps = 0
        )
        assertEquals(
            "Needs confirmation",
            TutoringFlowSupport.buildSessionProgressLabel(needsConfirm)
        )

        val completed = makeSession(
            id = "c1",
            title = "Fluid Classification",
            state = SessionState.SESSION_COMPLETED,
            currentStepIndex = 2,
            totalSteps = 3
        )
        assertEquals(
            "3/3 steps completed",
            TutoringFlowSupport.buildSessionProgressLabel(completed)
        )
    }
}
