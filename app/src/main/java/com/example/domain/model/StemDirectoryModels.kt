package com.example.domain.model

import com.example.domain.ai.CourseCurriculumUnit

data class CatalogFaculty(
    val id: String,
    val name: String,
    val iconKey: String = "engineering",
    val displayOrder: Int = 0,
    val isArchived: Boolean = false
)

data class CatalogDepartment(
    val id: String,
    val facultyId: String,
    val name: String,
    val description: String = "",
    val courseCount: Int = 0,
    val displayOrder: Int = 0,
    val isArchived: Boolean = false
)

data class CatalogCourse(
    val id: String,
    val facultyId: String,
    val departmentId: String = "",
    val title: String,
    val courseCode: String? = null,
    val academicLevel: String = "Undergraduate",
    val description: String = "",
    val creditUnits: Int = 3,
    val prerequisites: List<String> = emptyList(),
    val learningObjectives: List<String> = emptyList(),
    val coreTopics: List<String> = emptyList(),
    val publishedVersionId: String? = null,
    val isPublished: Boolean = false,
    val isArchived: Boolean = false,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

data class CurriculumVersion(
    val id: String,
    val courseId: String,
    val versionNumber: Int = 1,
    val status: String = "draft", // "draft" | "published"
    val modules: List<CourseCurriculumUnit> = emptyList(),
    val generatedBy: String = "gemini", // "gemini" | "admin"
    val createdAt: Long? = null
)

data class CourseEnrollmentRecord(
    val courseId: String,
    val curriculumVersionId: String,
    val enrolledAt: Long? = null
)

data class CourseAnalyticsOverview(
    val courseId: String,
    val totalEnrollments: Int = 0,
    val averageMasteryPercentage: Float = 0f,
    val topMisconceptions: List<String> = emptyList(),
    val updatedAt: Long? = null
)

/**
 * Pure JVM-testable filtering, search, and version-update helper for the STEM Course Directory.
 * Enforces v2 rules: students only see published, non-archived courses with a publishedVersionId.
 */
object CatalogSearchEngine {

    fun filterPublishedCoursesForStudents(
        courses: List<CatalogCourse>,
        departments: List<CatalogDepartment> = emptyList(),
        query: String,
        selectedFacultyId: String? = null,
        selectedDepartmentId: String? = null,
        faculties: List<CatalogFaculty> = emptyList()
    ): List<CatalogCourse> {
        val tokens = query.trim().lowercase().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val deptNamesById = departments.associateBy({ it.id }, { it.name.lowercase() })
        val facultyNamesById = faculties.associateBy({ it.id }, { it.name.lowercase() })

        return courses.filter { course ->
            if (!course.isPublished || course.isArchived || course.publishedVersionId.isNullOrBlank()) {
                return@filter false
            }
            if (selectedFacultyId != null && course.facultyId != selectedFacultyId) {
                return@filter false
            }
            if (selectedDepartmentId != null && course.departmentId != selectedDepartmentId) {
                return@filter false
            }
            if (tokens.isEmpty()) return@filter true

            val haystack = buildString {
                append(course.title.lowercase()).append(' ')
                course.courseCode?.let { append(it.lowercase()).append(' ') }
                append(course.description.lowercase()).append(' ')
                facultyNamesById[course.facultyId]?.let { append(it).append(' ') }
                if (course.departmentId.isNotBlank()) {
                    deptNamesById[course.departmentId]?.let { append(it).append(' ') }
                }
                course.coreTopics.forEach { append(it.lowercase()).append(' ') }
                course.learningObjectives.forEach { append(it.lowercase()).append(' ') }
            }
            tokens.all { token -> haystack.contains(token) }
        }
    }

    fun filterDepartments(
        departments: List<CatalogDepartment>,
        selectedFacultyId: String? = null,
        includeArchived: Boolean = false
    ): List<CatalogDepartment> = departments
        .filter { dept ->
            (includeArchived || !dept.isArchived) &&
                (selectedFacultyId == null || dept.facultyId == selectedFacultyId)
        }
        .sortedBy { it.displayOrder }

    fun hasNewerPublishedVersion(
        catalogCourse: CatalogCourse?,
        enrolledVersionId: String?
    ): Boolean {
        val latest = catalogCourse?.publishedVersionId?.takeIf { it.isNotBlank() } ?: return false
        if (!catalogCourse.isPublished || catalogCourse.isArchived) return false
        val current = enrolledVersionId?.takeIf { it.isNotBlank() } ?: return false
        return latest != current
    }

    fun slugifyId(raw: String, prefix: String): String {
        val cleaned = raw.trim().lowercase()
            .replace(Regex("""[^a-z0-9]+"""), "_")
            .trim('_')
            .take(64)
        return if (cleaned.isNotEmpty()) "${prefix}_$cleaned" else "${prefix}_${System.currentTimeMillis()}"
    }

    fun mapFacultyToDiscipline(facultyId: String, facultyName: String = ""): Discipline {
        val token = "${facultyId.lowercase()} ${facultyName.lowercase()}"
        return when {
            "math" in token || "stat" in token -> Discipline.MATHEMATICS
            "phys" in token -> Discipline.PHYSICS
            "chem" in token -> Discipline.CHEMISTRY
            "comput" in token || "software" in token || "cyber" in token || "data" in token || "ai" in token -> Discipline.COMPUTER_SCIENCE
            "bio" in token -> Discipline.BIOLOGY
            "econ" in token || "manage" in token -> Discipline.ECONOMICS
            "eng" in token -> Discipline.ENGINEERING
            else -> Discipline.ENGINEERING
        }
    }
}
