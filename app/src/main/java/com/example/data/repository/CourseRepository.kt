package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.model.Discipline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val TAG = "CourseRepository"
private const val COURSES_FILE_NAME = "cogniva_courses.json"

/**
 * Thread-safe persistent repository for user-generated bite-sized courses.
 * Stores course definitions, unit breakdowns, and skill mastery statuses in a local JSON document
 * inside context.filesDir, ensuring strict ZeroMock persistence without altering Room schema version.
 */
class CourseRepository(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val mutex = Mutex()
    private val coursesFile: File by lazy {
        File(context.filesDir, COURSES_FILE_NAME)
    }

    private val _courses = MutableStateFlow<List<CognivaCourse>>(emptyList())
    val courses: StateFlow<List<CognivaCourse>> = _courses.asStateFlow()

    init {
        scope.launch {
            loadInitialCourses()
        }
    }

    private suspend fun loadInitialCourses() = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                if (!coursesFile.exists()) {
                    _courses.value = emptyList()
                    return@withLock
                }
                val content = coursesFile.readText()
                if (content.isBlank()) {
                    _courses.value = emptyList()
                    return@withLock
                }
                val loaded = parseCoursesJson(content)
                _courses.value = loaded
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load courses from ${coursesFile.absolutePath}", e)
                _courses.value = emptyList()
            }
        }
    }

    suspend fun getAllCourses(): List<CognivaCourse> = mutex.withLock {
        _courses.value
    }

    suspend fun getCourseById(courseId: String): CognivaCourse? = mutex.withLock {
        _courses.value.firstOrNull { it.id == courseId }
    }

    suspend fun saveCourse(course: CognivaCourse) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _courses.value.toMutableList()
            val existingIndex = current.indexOfFirst { it.id == course.id }
            if (existingIndex >= 0) {
                current[existingIndex] = course.copy(updatedAt = System.currentTimeMillis())
            } else {
                current.add(0, course)
            }
            writeCoursesToFileLocked(current)
            _courses.value = current
        }
    }

    suspend fun deleteCourse(courseId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _courses.value.toMutableList()
            val removed = current.removeAll { it.id == courseId }
            if (removed) {
                writeCoursesToFileLocked(current)
                _courses.value = current
            }
        }
    }

    suspend fun toggleSkillMastered(courseId: String, skillId: String): CognivaCourse? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _courses.value.toMutableList()
            val index = current.indexOfFirst { it.id == courseId }
            if (index < 0) return@withLock null

            val course = current[index]
            val mastered = course.masteredSkillIds.toMutableSet()
            if (mastered.contains(skillId)) {
                mastered.remove(skillId)
            } else {
                mastered.add(skillId)
            }
            val updatedCourse = course.copy(
                masteredSkillIds = mastered,
                updatedAt = System.currentTimeMillis()
            )
            current[index] = updatedCourse
            writeCoursesToFileLocked(current)
            _courses.value = current
            updatedCourse
        }
    }

    private fun writeCoursesToFileLocked(courses: List<CognivaCourse>) {
        try {
            val array = JSONArray()
            for (c in courses) {
                array.put(serializeCourse(c))
            }
            coursesFile.writeText(array.toString(2))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write courses to file", e)
        }
    }

    private fun serializeCourse(c: CognivaCourse): JSONObject {
        val obj = JSONObject()
        obj.put("id", c.id)
        obj.put("courseTitle", c.courseTitle)
        obj.put("discipline", c.discipline.name)
        obj.put("sourceText", c.sourceText)
        obj.put("createdAt", c.createdAt)
        obj.put("updatedAt", c.updatedAt)

        val masteredArr = JSONArray()
        for (m in c.masteredSkillIds) {
            masteredArr.put(m)
        }
        obj.put("masteredSkillIds", masteredArr)

        val unitsArr = JSONArray()
        for (u in c.units) {
            val uObj = JSONObject()
            uObj.put("id", u.id)
            uObj.put("unitNumber", u.unitNumber)
            uObj.put("title", u.title)
            val skillsArr = JSONArray()
            for (s in u.skills) {
                val sObj = JSONObject()
                sObj.put("id", s.id)
                sObj.put("name", s.name)
                sObj.put("description", s.description)
                sObj.put("formulaSnippet", s.formulaSnippet ?: JSONObject.NULL)
                sObj.put("isSelected", s.isSelected)
                skillsArr.put(sObj)
            }
            uObj.put("skills", skillsArr)
            unitsArr.put(uObj)
        }
        obj.put("units", unitsArr)
        return obj
    }

    private fun parseCoursesJson(json: String): List<CognivaCourse> {
        val list = mutableListOf<CognivaCourse>()
        val array = JSONArray(json)
        for (i in 0 until array.length()) {
            val cObj = array.getJSONObject(i)
            val id = cObj.getString("id")
            val courseTitle = cObj.getString("courseTitle")
            val disciplineName = cObj.optString("discipline", Discipline.MATHEMATICS.name)
            val discipline = try {
                Discipline.valueOf(disciplineName)
            } catch (e: Exception) {
                Discipline.MATHEMATICS
            }
            val sourceText = cObj.optString("sourceText", "")
            val createdAt = cObj.optLong("createdAt", System.currentTimeMillis())
            val updatedAt = cObj.optLong("updatedAt", createdAt)

            val masteredSet = mutableSetOf<String>()
            val masteredArr = cObj.optJSONArray("masteredSkillIds") ?: JSONArray()
            for (m in 0 until masteredArr.length()) {
                masteredSet.add(masteredArr.getString(m))
            }

            val unitsList = mutableListOf<CourseCurriculumUnit>()
            val unitsArr = cObj.optJSONArray("units") ?: JSONArray()
            for (j in 0 until unitsArr.length()) {
                val uObj = unitsArr.getJSONObject(j)
                val uId = uObj.optString("id", "unit_${j + 1}")
                val unitNumber = uObj.optInt("unitNumber", j + 1)
                val uTitle = uObj.optString("title", "Unit $unitNumber")
                val skillsList = mutableListOf<CourseCurriculumSkill>()
                val skillsArr = uObj.optJSONArray("skills") ?: JSONArray()
                for (k in 0 until skillsArr.length()) {
                    val sObj = skillsArr.getJSONObject(k)
                    val sId = sObj.optString("id", "skill_${unitNumber}_$k")
                    val sName = sObj.optString("name", "Skill ${k + 1}")
                    val description = sObj.optString("description", "")
                    val formula = if (sObj.isNull("formulaSnippet")) null else sObj.optString("formulaSnippet", null)
                    val isSelected = sObj.optBoolean("isSelected", true)
                    skillsList.add(
                        CourseCurriculumSkill(
                            id = sId,
                            name = sName,
                            description = description,
                            formulaSnippet = formula,
                            isSelected = isSelected
                        )
                    )
                }
                unitsList.add(
                    CourseCurriculumUnit(
                        id = uId,
                        unitNumber = unitNumber,
                        title = uTitle,
                        skills = skillsList
                    )
                )
            }

            list.add(
                CognivaCourse(
                    id = id,
                    courseTitle = courseTitle,
                    discipline = discipline,
                    sourceText = sourceText,
                    units = unitsList,
                    masteredSkillIds = masteredSet,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            )
        }
        return list
    }
}
