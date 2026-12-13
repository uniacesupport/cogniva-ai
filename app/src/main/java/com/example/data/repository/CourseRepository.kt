package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CourseFlashcard
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.ai.DynamicLessonSection
import com.example.domain.ai.LessonSectionRole
import com.example.domain.ai.FlashcardRecallStatus
import com.example.domain.ai.WorkedSolutionStep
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

    suspend fun setSkillMastered(
        courseId: String,
        skillId: String,
        isMastered: Boolean = true
    ): CognivaCourse? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _courses.value.toMutableList()
            val index = current.indexOfFirst { it.id == courseId }
            if (index < 0) return@withLock null

            val course = current[index]
            val mastered = course.masteredSkillIds.toMutableSet()
            val changed = if (isMastered) mastered.add(skillId) else mastered.remove(skillId)
            if (!changed) return@withLock course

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

    suspend fun saveSkillLesson(
        courseId: String,
        skillId: String,
        lesson: CourseSkillLesson
    ): CognivaCourse? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _courses.value.toMutableList()
            val index = current.indexOfFirst { it.id == courseId }
            if (index < 0) return@withLock null

            val course = current[index]
            var updated = false
            val updatedUnits = course.units.map { unit ->
                val updatedSkills = unit.skills.map { skill ->
                    if (skill.id == skillId) {
                        updated = true
                        skill.copy(lesson = lesson)
                    } else {
                        skill
                    }
                }
                unit.copy(skills = updatedSkills)
            }
            if (!updated) return@withLock null

            val updatedCourse = course.copy(
                units = updatedUnits,
                updatedAt = System.currentTimeMillis()
            )
            current[index] = updatedCourse
            writeCoursesToFileLocked(current)
            _courses.value = current
            updatedCourse
        }
    }

    suspend fun saveUnitFlashcards(
        courseId: String,
        unitId: String,
        flashcards: List<CourseFlashcard>
    ): CognivaCourse? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _courses.value.toMutableList()
            val index = current.indexOfFirst { it.id == courseId }
            if (index < 0) return@withLock null

            val course = current[index]
            var updated = false
            val updatedUnits = course.units.map { unit ->
                if (unit.id == unitId) {
                    updated = true
                    unit.copy(flashcards = flashcards)
                } else {
                    unit
                }
            }
            if (!updated) return@withLock null

            val updatedCourse = course.copy(
                units = updatedUnits,
                updatedAt = System.currentTimeMillis()
            )
            current[index] = updatedCourse
            writeCoursesToFileLocked(current)
            _courses.value = current
            updatedCourse
        }
    }

    suspend fun updateFlashcardStatus(
        courseId: String,
        unitId: String,
        cardId: String,
        status: FlashcardRecallStatus
    ): CognivaCourse? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _courses.value.toMutableList()
            val index = current.indexOfFirst { it.id == courseId }
            if (index < 0) return@withLock null

            val course = current[index]
            var updated = false
            val updatedUnits = course.units.map { unit ->
                if (unit.id == unitId) {
                    val updatedCards = unit.flashcards.map { card ->
                        if (card.id == cardId) {
                            updated = true
                            card.copy(recallStatus = status)
                        } else {
                            card
                        }
                    }
                    unit.copy(flashcards = updatedCards)
                } else {
                    unit
                }
            }
            if (!updated) return@withLock null

            val updatedCourse = course.copy(
                units = updatedUnits,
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
        obj.put("catalogCourseId", c.catalogCourseId ?: JSONObject.NULL)
        obj.put("enrolledCurriculumVersionId", c.enrolledCurriculumVersionId ?: JSONObject.NULL)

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
                s.lesson?.let { lesson ->
                    sObj.put("lesson", serializeLesson(lesson))
                }
                skillsArr.put(sObj)
            }
            uObj.put("skills", skillsArr)
            if (u.flashcards.isNotEmpty()) {
                val flashcardsArr = JSONArray()
                for (fc in u.flashcards) {
                    flashcardsArr.put(serializeFlashcard(fc))
                }
                uObj.put("flashcards", flashcardsArr)
            }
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
            val catalogCourseId = if (cObj.isNull("catalogCourseId")) {
                null
            } else {
                cObj.optString("catalogCourseId", "").trim().takeIf { it.isNotEmpty() }
            }
            val enrolledCurriculumVersionId = if (cObj.isNull("enrolledCurriculumVersionId")) {
                null
            } else {
                cObj.optString("enrolledCurriculumVersionId", "").trim().takeIf { it.isNotEmpty() }
            }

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
                    val lesson = sObj.optJSONObject("lesson")?.let { parseLesson(it) }
                    skillsList.add(
                        CourseCurriculumSkill(
                            id = sId,
                            name = sName,
                            description = description,
                            formulaSnippet = formula,
                            isSelected = isSelected,
                            lesson = lesson
                        )
                    )
                }
                val flashcardsList = mutableListOf<CourseFlashcard>()
                val flashcardsArr = uObj.optJSONArray("flashcards")
                if (flashcardsArr != null) {
                    for (fIdx in 0 until flashcardsArr.length()) {
                        val fcObj = flashcardsArr.optJSONObject(fIdx) ?: continue
                        parseFlashcard(fcObj)?.let { flashcardsList.add(it) }
                    }
                }
                unitsList.add(
                    CourseCurriculumUnit(
                        id = uId,
                        unitNumber = unitNumber,
                        title = uTitle,
                        skills = skillsList,
                        flashcards = flashcardsList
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
                    updatedAt = updatedAt,
                    catalogCourseId = catalogCourseId,
                    enrolledCurriculumVersionId = enrolledCurriculumVersionId
                )
            )
        }
        return list
    }

    private fun serializeLesson(lesson: CourseSkillLesson): JSONObject {
        val lObj = JSONObject()
        lObj.put("summaryOverview", lesson.summaryOverview)
        lObj.put("coreExplanation", lesson.coreExplanation)
        lObj.put("keyFormulasAndUnits", lesson.keyFormulasAndUnits)
        lObj.put("applicableConditions", lesson.applicableConditions)
        lObj.put("workedExampleProblem", lesson.workedExampleProblem)
        lObj.put("workedExampleSolution", lesson.workedExampleSolution)
        lObj.put("commonPitfalls", lesson.commonPitfalls)
        lObj.put("quickCheckQuestion", lesson.quickCheckQuestion)
        val choicesArr = JSONArray()
        for (c in lesson.quickCheckChoices) {
            choicesArr.put(c)
        }
        lObj.put("quickCheckChoices", choicesArr)
        lObj.put("correctChoiceIndex", lesson.correctChoiceIndex)
        lObj.put("quickCheckExplanation", lesson.quickCheckExplanation)
        lObj.put("estimatedReadMinutes", lesson.estimatedReadMinutes)
        lObj.put("generatedAt", lesson.generatedAt)
        if (lesson.workedExampleSteps.isNotEmpty()) {
            val stepsArr = JSONArray()
            for (step in lesson.workedExampleSteps) {
                val sObj = JSONObject()
                sObj.put("stepNumber", step.stepNumber)
                sObj.put("title", step.title)
                sObj.put("explanation", step.explanation)
                val eqArr = JSONArray()
                for (eq in step.equationsLatex) {
                    eqArr.put(eq)
                }
                sObj.put("equationsLatex", eqArr)
                stepsArr.put(sObj)
            }
            lObj.put("workedExampleSteps", stepsArr)
        }
        lObj.put("workedExampleFinalAnswer", lesson.workedExampleFinalAnswer ?: JSONObject.NULL)
        lObj.put("workedExampleConclusion", lesson.workedExampleConclusion ?: JSONObject.NULL)
        lObj.put("whyItMatters", lesson.whyItMatters)
        lObj.put("exampleLabel", lesson.exampleLabel)
        val prereqArr = JSONArray()
        lesson.prerequisites.forEach { prereqArr.put(it) }
        lObj.put("prerequisites", prereqArr)
        val takeawaysArr = JSONArray()
        lesson.quickTakeaways.forEach { takeawaysArr.put(it) }
        lObj.put("quickTakeaways", takeawaysArr)
        if (lesson.sections.isNotEmpty()) {
            val secArr = JSONArray()
            for (sec in lesson.sections) {
                val secObj = JSONObject()
                secObj.put("title", sec.title)
                secObj.put("role", sec.role.name)
                secObj.put("body", sec.body)
                secArr.put(secObj)
            }
            lObj.put("sections", secArr)
        }
        return lObj
    }

    private fun parseLesson(lObj: JSONObject): CourseSkillLesson? {
        val parsedSections = mutableListOf<DynamicLessonSection>()
        val secArr = lObj.optJSONArray("sections")
        if (secArr != null) {
            for (idx in 0 until secArr.length()) {
                val secObj = secArr.optJSONObject(idx) ?: continue
                val secTitle = secObj.optString("title", "").trim()
                val secBody = secObj.optString("body", "").trim()
                if (secTitle.isNotEmpty() && secBody.isNotEmpty()) {
                    parsedSections.add(
                        DynamicLessonSection(
                            title = secTitle,
                            role = LessonSectionRole.fromRaw(secObj.optString("role", "CONCEPT")),
                            body = secBody
                        )
                    )
                }
            }
        }

        val core = lObj.optString("coreExplanation", "")
        if (core.isBlank() && parsedSections.isEmpty()) return null

        val choicesArr = lObj.optJSONArray("quickCheckChoices") ?: JSONArray()
        val choices = (0 until choicesArr.length())
            .map { idx -> choicesArr.optString(idx, "").trim() }
            .filter { it.isNotEmpty() }

        val prereqArr = lObj.optJSONArray("prerequisites") ?: JSONArray()
        val prereqs = (0 until prereqArr.length())
            .map { idx -> prereqArr.optString(idx, "").trim() }
            .filter { it.isNotEmpty() }

        val takeawaysArr = lObj.optJSONArray("quickTakeaways") ?: JSONArray()
        val takeaways = (0 until takeawaysArr.length())
            .map { idx -> takeawaysArr.optString(idx, "").trim() }
            .filter { it.isNotEmpty() }

        val workedSteps = mutableListOf<WorkedSolutionStep>()
        val stepsArr = lObj.optJSONArray("workedExampleSteps")
        if (stepsArr != null) {
            for (idx in 0 until stepsArr.length()) {
                val sObj = stepsArr.optJSONObject(idx) ?: continue
                val eqArr = sObj.optJSONArray("equationsLatex") ?: JSONArray()
                val eqList = (0 until eqArr.length())
                    .map { eIdx -> eqArr.optString(eIdx, "").trim() }
                    .filter { it.isNotEmpty() }
                workedSteps.add(
                    WorkedSolutionStep(
                        stepNumber = sObj.optInt("stepNumber", idx + 1),
                        title = sObj.optString("title", "Step ${idx + 1}"),
                        explanation = sObj.optString("explanation", ""),
                        equationsLatex = eqList
                    )
                )
            }
        }

        val finalAns = if (lObj.isNull("workedExampleFinalAnswer")) {
            null
        } else {
            lObj.optString("workedExampleFinalAnswer", "").trim().takeIf { it.isNotEmpty() }
        }
        val conclusion = if (lObj.isNull("workedExampleConclusion")) {
            null
        } else {
            lObj.optString("workedExampleConclusion", "").trim().takeIf { it.isNotEmpty() }
        }

        return CourseSkillLesson(
            summaryOverview = lObj.optString("summaryOverview", ""),
            coreExplanation = core,
            keyFormulasAndUnits = lObj.optString("keyFormulasAndUnits", ""),
            applicableConditions = lObj.optString("applicableConditions", ""),
            workedExampleProblem = lObj.optString("workedExampleProblem", ""),
            workedExampleSolution = lObj.optString("workedExampleSolution", ""),
            commonPitfalls = lObj.optString("commonPitfalls", ""),
            quickCheckQuestion = lObj.optString("quickCheckQuestion", ""),
            quickCheckChoices = choices,
            correctChoiceIndex = if (choices.isNotEmpty()) lObj.optInt("correctChoiceIndex", 0).coerceIn(0, choices.lastIndex) else 0,
            quickCheckExplanation = lObj.optString("quickCheckExplanation", ""),
            estimatedReadMinutes = lObj.optInt("estimatedReadMinutes", 4).coerceAtLeast(1),
            generatedAt = lObj.optLong("generatedAt", System.currentTimeMillis()),
            workedExampleSteps = workedSteps,
            workedExampleFinalAnswer = finalAns,
            workedExampleConclusion = conclusion,
            whyItMatters = lObj.optString("whyItMatters", ""),
            prerequisites = prereqs,
            sections = parsedSections,
            exampleLabel = lObj.optString("exampleLabel", ""),
            quickTakeaways = takeaways
        )
    }

    private fun serializeFlashcard(card: CourseFlashcard): JSONObject {
        val fObj = JSONObject()
        fObj.put("id", card.id)
        fObj.put("skillName", card.skillName)
        fObj.put("cardType", card.cardType)
        fObj.put("frontPrompt", card.frontPrompt)
        fObj.put("hint", card.hint)
        fObj.put("backAnswer", card.backAnswer)
        fObj.put("formulaNote", card.formulaNote ?: JSONObject.NULL)
        fObj.put("recallStatus", card.recallStatus.name)
        return fObj
    }

    private fun parseFlashcard(fObj: JSONObject): CourseFlashcard? {
        val front = fObj.optString("frontPrompt", "").trim()
        val back = fObj.optString("backAnswer", "").trim()
        if (front.isBlank() || back.isBlank()) return null

        val statusName = fObj.optString("recallStatus", FlashcardRecallStatus.UNREVIEWED.name)
        val recallStatus = try {
            FlashcardRecallStatus.valueOf(statusName)
        } catch (e: Exception) {
            FlashcardRecallStatus.UNREVIEWED
        }

        val formulaNote = if (fObj.isNull("formulaNote")) {
            null
        } else {
            fObj.optString("formulaNote", "").trim().takeIf { it.isNotEmpty() }
        }

        return CourseFlashcard(
            id = fObj.optString("id", "fc_${front.hashCode()}"),
            skillName = fObj.optString("skillName", ""),
            cardType = fObj.optString("cardType", "Concept Recall"),
            frontPrompt = front,
            hint = fObj.optString("hint", ""),
            backAnswer = back,
            formulaNote = formulaNote,
            recallStatus = recallStatus
        )
    }
}
