package com.example.domain.model

enum class OnboardingStartAction(
    val title: String,
    val subtitle: String,
    val ctaLabel: String
) {
    SOLVE_PROBLEM(
        title = "Solve or scan a problem",
        subtitle = "Go to Home and start a guided Socratic session by typing or snapping a photo.",
        ctaLabel = "Go to Home"
    ),
    BROWSE_COURSES(
        title = "Explore published courses",
        subtitle = "Open the Course Directory filtered to your selected subjects.",
        ctaLabel = "Explore Courses"
    ),
    CREATE_COURSE(
        title = "Create a course from syllabus",
        subtitle = "Turn your syllabus, notes, or topic into structured units and lessons.",
        ctaLabel = "Create a Course"
    );

    companion object {
        fun fromRaw(raw: String?): OnboardingStartAction =
            entries.firstOrNull { it.name == raw } ?: SOLVE_PROBLEM
    }
}

object OnboardingResolver {
    /**
     * Shows onboarding strictly for genuinely new users or accounts explicitly marked incomplete.
     * Legacy existing accounts without the onboardingCompleted field go straight to Home.
     */
    fun shouldShowOnboarding(
        isNewlyCreated: Boolean,
        remoteOnboardingCompleted: Boolean?,
        localOnboardingCompleted: Boolean
    ): Boolean {
        if (remoteOnboardingCompleted == true || localOnboardingCompleted) return false
        return isNewlyCreated || remoteOnboardingCompleted == false
    }

    /**
     * Resolves live published courses for the Home strip.
     * Returns only matching categories when the user selected preferences that have published courses;
     * falls back to other live published courses otherwise. Never fabricates courses.
     */
    fun resolveSuggestedCourses(
        allCourses: List<CatalogCourse>,
        preferredFacultyIds: List<String>,
        faculties: List<CatalogFaculty>,
        maxCount: Int = 8
    ): SuggestedCoursesResult {
        val published = CatalogSearchEngine.filterPublishedCoursesForStudents(
            courses = allCourses,
            query = "",
            selectedFacultyId = null,
            faculties = faculties
        )
        if (published.isEmpty()) {
            return SuggestedCoursesResult(courses = emptyList(), matchedPreferences = false)
        }
        val prefSet = preferredFacultyIds.filter { it.isNotBlank() }.toSet()
        if (prefSet.isNotEmpty()) {
            val matched = published.filter { it.facultyId in prefSet }
            if (matched.isNotEmpty()) {
                return SuggestedCoursesResult(
                    courses = matched.take(maxCount),
                    matchedPreferences = true
                )
            }
        }
        return SuggestedCoursesResult(
            courses = published.take(maxCount),
            matchedPreferences = false
        )
    }

    fun firstNameFromDisplayName(displayName: String): String? {
        val trimmed = displayName.trim()
        if (trimmed.isBlank() || trimmed.equals("Cogniva Scholar", ignoreCase = true)) return null
        return trimmed.substringBefore(' ').takeIf { it.isNotBlank() }
    }
}

data class SuggestedCoursesResult(
    val courses: List<CatalogCourse>,
    val matchedPreferences: Boolean
)
