package com.example

import com.example.domain.model.CatalogCourse
import com.example.domain.model.CatalogDepartment
import com.example.domain.model.CatalogSearchEngine
import com.example.domain.model.Discipline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseCatalogLogicTest {

    private val departments = listOf(
        CatalogDepartment(id = "dept_mech", facultyId = "fac_eng", name = "Mechanical Engineering", displayOrder = 2),
        CatalogDepartment(id = "dept_civil", facultyId = "fac_eng", name = "Civil Engineering", displayOrder = 1),
        CatalogDepartment(id = "dept_old", facultyId = "fac_eng", name = "Legacy Dept", displayOrder = 0, isArchived = true),
        CatalogDepartment(id = "dept_cs", facultyId = "fac_comp", name = "Computer Science", displayOrder = 0)
    )

    private val courses = listOf(
        CatalogCourse(
            id = "crs_thermo",
            facultyId = "fac_eng",
            departmentId = "dept_mech",
            title = "Engineering Thermodynamics",
            courseCode = "MECH 201",
            description = "Laws of thermodynamics and entropy analysis",
            coreTopics = listOf("First Law", "Carnot Cycle"),
            publishedVersionId = "v2",
            isPublished = true,
            isArchived = false
        ),
        CatalogCourse(
            id = "crs_fluid_nocode",
            facultyId = "fac_eng",
            departmentId = "dept_civil",
            title = "Fluid Mechanics Foundations",
            courseCode = null,
            description = "Hydrostatics and Bernoulli equation",
            coreTopics = listOf("Viscosity", "Continuity"),
            publishedVersionId = "v1",
            isPublished = true,
            isArchived = false
        ),
        CatalogCourse(
            id = "crs_draft",
            facultyId = "fac_eng",
            departmentId = "dept_mech",
            title = "Draft Heat Transfer",
            publishedVersionId = null,
            isPublished = false,
            isArchived = false
        ),
        CatalogCourse(
            id = "crs_pub_no_ver",
            facultyId = "fac_eng",
            departmentId = "dept_mech",
            title = "Published Without Version",
            publishedVersionId = "",
            isPublished = true,
            isArchived = false
        ),
        CatalogCourse(
            id = "crs_archived",
            facultyId = "fac_comp",
            departmentId = "dept_cs",
            title = "Archived Algorithms",
            publishedVersionId = "v1",
            isPublished = true,
            isArchived = true
        )
    )

    @Test
    fun studentFilterExcludesDraftArchivedAndVersionlessCourses() {
        val result = CatalogSearchEngine.filterPublishedCoursesForStudents(
            courses = courses,
            departments = departments,
            query = ""
        )
        assertEquals(listOf("crs_thermo", "crs_fluid_nocode"), result.map { it.id })
    }

    @Test
    fun multiTokenSearchMatchesTitleCodeDepartmentAndTopics() {
        val byTopicAndDept = CatalogSearchEngine.filterPublishedCoursesForStudents(
            courses = courses,
            departments = departments,
            query = "civil bernoulli"
        )
        assertEquals(listOf("crs_fluid_nocode"), byTopicAndDept.map { it.id })

        val byCode = CatalogSearchEngine.filterPublishedCoursesForStudents(
            courses = courses,
            departments = departments,
            query = "mech 201"
        )
        assertEquals(listOf("crs_thermo"), byCode.map { it.id })
    }

    @Test
    fun filterDepartmentsExcludesArchivedAndSortsByDisplayOrder() {
        val engDepts = CatalogSearchEngine.filterDepartments(
            departments = departments,
            selectedFacultyId = "fac_eng",
            includeArchived = false
        )
        assertEquals(listOf("dept_civil", "dept_mech"), engDepts.map { it.id })
    }

    @Test
    fun hasNewerPublishedVersionDetectsCurriculumUpdatesSafely() {
        val thermo = courses.first { it.id == "crs_thermo" }
        assertTrue(CatalogSearchEngine.hasNewerPublishedVersion(thermo, "v1"))
        assertFalse(CatalogSearchEngine.hasNewerPublishedVersion(thermo, "v2"))
        assertFalse(CatalogSearchEngine.hasNewerPublishedVersion(thermo, null))
        assertFalse(CatalogSearchEngine.hasNewerPublishedVersion(courses.first { it.id == "crs_archived" }, "v0"))
    }

    @Test
    fun slugifyAndDisciplineMappingProduceValidDeterministicValues() {
        assertEquals("fac_applied_physics", CatalogSearchEngine.slugifyId("Applied Physics!", "fac"))
        assertEquals(Discipline.COMPUTER_SCIENCE, CatalogSearchEngine.mapFacultyToDiscipline("fac_ai_ml", "Computing"))
        assertEquals(Discipline.MATHEMATICS, CatalogSearchEngine.mapFacultyToDiscipline("fac_math", "Mathematics"))
        assertEquals(Discipline.PHYSICS, CatalogSearchEngine.mapFacultyToDiscipline("fac_phys", "Physics"))
        assertEquals(Discipline.CHEMISTRY, CatalogSearchEngine.mapFacultyToDiscipline("fac_chem", "Chemistry"))
        assertEquals(Discipline.ENGINEERING, CatalogSearchEngine.mapFacultyToDiscipline("fac_eng", "Engineering"))
    }
}
