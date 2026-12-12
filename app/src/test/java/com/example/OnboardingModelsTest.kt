package com.example

import com.example.domain.model.CatalogCourse
import com.example.domain.model.CatalogFaculty
import com.example.domain.model.OnboardingResolver
import com.example.domain.model.OnboardingStartAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingModelsTest {

    @Test
    fun shouldShowOnboarding_onlyForNewOrExplicitlyIncompleteAccounts() {
        assertTrue(
            OnboardingResolver.shouldShowOnboarding(
                isNewlyCreated = true,
                remoteOnboardingCompleted = false,
                localOnboardingCompleted = false
            )
        )
        assertTrue(
            OnboardingResolver.shouldShowOnboarding(
                isNewlyCreated = false,
                remoteOnboardingCompleted = false,
                localOnboardingCompleted = false
            )
        )
        // Legacy existing account without the field goes straight to Home
        assertFalse(
            OnboardingResolver.shouldShowOnboarding(
                isNewlyCreated = false,
                remoteOnboardingCompleted = null,
                localOnboardingCompleted = false
            )
        )
        // Completed remotely or locally never re-shows
        assertFalse(
            OnboardingResolver.shouldShowOnboarding(
                isNewlyCreated = false,
                remoteOnboardingCompleted = true,
                localOnboardingCompleted = false
            )
        )
        assertFalse(
            OnboardingResolver.shouldShowOnboarding(
                isNewlyCreated = true,
                remoteOnboardingCompleted = false,
                localOnboardingCompleted = true
            )
        )
    }

    @Test
    fun resolveSuggestedCourses_prioritizesSelectedCategoriesAndHidesUnpublished() {
        val faculties = listOf(
            CatalogFaculty(id = "fac_eng", name = "Engineering", iconKey = "engineering", displayOrder = 0),
            CatalogFaculty(id = "fac_math", name = "Mathematics", iconKey = "math", displayOrder = 1)
        )
        val courses = listOf(
            CatalogCourse(
                id = "c1",
                facultyId = "fac_eng",
                title = "Fluid Mechanics",
                academicLevel = "200L",
                publishedVersionId = "v1",
                isPublished = true,
                isArchived = false
            ),
            CatalogCourse(
                id = "c2",
                facultyId = "fac_math",
                title = "Linear Algebra",
                academicLevel = "200L",
                publishedVersionId = "v1",
                isPublished = true,
                isArchived = false
            ),
            CatalogCourse(
                id = "c3",
                facultyId = "fac_eng",
                title = "Draft Thermodynamics",
                academicLevel = "200L",
                publishedVersionId = null,
                isPublished = false,
                isArchived = false
            )
        )

        val matched = OnboardingResolver.resolveSuggestedCourses(courses, listOf("fac_eng"), faculties)
        assertTrue(matched.matchedPreferences)
        assertEquals(listOf("c1"), matched.courses.map { it.id })

        val noPrefMatch = OnboardingResolver.resolveSuggestedCourses(courses, listOf("fac_bio"), faculties)
        assertFalse(noPrefMatch.matchedPreferences)
        assertEquals(listOf("c1", "c2"), noPrefMatch.courses.map { it.id })

        val nonePublished = OnboardingResolver.resolveSuggestedCourses(courses.filter { !it.isPublished }, emptyList(), faculties)
        assertTrue(nonePublished.courses.isEmpty())
    }

    @Test
    fun firstNameAndStartAction_parseSafely() {
        assertEquals("Olalekan", OnboardingResolver.firstNameFromDisplayName("Olalekan Ade"))
        assertNull(OnboardingResolver.firstNameFromDisplayName("Cogniva Scholar"))
        assertNull(OnboardingResolver.firstNameFromDisplayName("   "))
        assertEquals(OnboardingStartAction.BROWSE_COURSES, OnboardingStartAction.fromRaw("BROWSE_COURSES"))
        assertEquals(OnboardingStartAction.SOLVE_PROBLEM, OnboardingStartAction.fromRaw("UNKNOWN"))
    }
}
