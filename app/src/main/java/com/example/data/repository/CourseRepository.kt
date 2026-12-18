package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.domain.ai.CognivaCourse
import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CourseFlashcard
import com.example.domain.ai.CourseSkillLesson
import com.example.domain.ai.DynamicLessonSection
import com.example.domain.ai.ExampleGenerationIntent
import com.example.domain.ai.LessonSectionRole
import com.example.domain.ai.FlashcardRecallStatus
import com.example.domain.ai.LessonExample
import com.example.domain.ai.LessonExampleType
import com.example.domain.ai.LessonPracticeFormat
import com.example.domain.ai.LessonPracticeQuestion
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

    suspend fun clearLocalCourses() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (coursesFile.exists()) {
                coursesFile.delete()
            }
            _courses.value = emptyList()
        }
    }

    /**
     * Merges remote Firestore courses into the local cache without overwriting newer local
     * updates, unioning dynamically generated examples and monotonic skill mastery.
     */
    suspend fun mergeRemoteCourses(remoteCourses: List<CognivaCourse>): List<CognivaCourse> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (remoteCourses.isEmpty()) return@withLock _courses.value
                val byId = _courses.value.associateBy { it.id }.toMutableMap()
                remoteCourses.forEach { remote ->
                    val local = byId[remote.id]
                    byId[remote.id] = if (local == null) {
                        remote
                    } else {
                        mergeSingleCourse(local = local, remote = remote)
                    }
                }
                val merged = byId.values.sortedByDescending { it.updatedAt }
                writeCoursesToFileLocked(merged)
                _courses.value = merged
                merged
            }
        }

    private fun mergeSingleCourse(local: CognivaCourse, remote: CognivaCourse): CognivaCourse {
        val primary = if (remote.updatedAt > local.updatedAt) remote else local
        val secondary = if (primary === remote) local else remote

        val secUnitsById = secondary.units.associateBy { it.id }
        val mergedUnits = primary.units.map { unit ->
            val secUnit = secUnitsById[unit.id] ?: return@map unit
            val secSkillsById = secUnit.skills.associateBy { it.id }
            val mergedSkills = unit.skills.map { skill ->
                val secSkill = secSkillsById[skill.id] ?: return@map skill
                val mergedLesson = mergeSkillLessons(skill.lesson, secSkill.lesson)
                skill.copy(lesson = mergedLesson)
            }
            val secCardsById = secUnit.flashcards.associateBy { it.id }
            val mergedCards = if (unit.flashcards.isNotEmpty()) {
                unit.flashcards.map { fc ->
                    val other = secCardsById[fc.id]
                    if (other != null &&
                        fc.recallStatus == FlashcardRecallStatus.UNREVIEWED &&
                        other.recallStatus != FlashcardRecallStatus.UNREVIEWED
                    ) {
                        fc.copy(recallStatus = other.recallStatus)
                    } else {
                        fc
                    }
                }
            } else {
                secUnit.flashcards
            }
            unit.copy(skills = mergedSkills, flashcards = mergedCards)
        }
        return primary.copy(
            units = mergedUnits,
            masteredSkillIds = primary.masteredSkillIds + secondary.masteredSkillIds,
            updatedAt = maxOf(local.updatedAt, remote.updatedAt)
        )
    }

    private fun mergeSkillLessons(a: CourseSkillLesson?, b: CourseSkillLesson?): CourseSkillLesson? {
        if (a == null) return b
        if (b == null) return a
        val newer = if (b.generatedAt > a.generatedAt) b else a
        val older = if (newer === b) a else b
        val combinedExamples = linkedMapOf<String, LessonExample>()
        newer.resolvedExamples().forEach { combinedExamples[it.id] = it }
        older.resolvedExamples().forEach { ex ->
            val duplicatePrompt = combinedExamples.values.any {
                it.contextOrPrompt.equals(ex.contextOrPrompt, ignoreCase = true)
            }
            if (!combinedExamples.containsKey(ex.id) && !duplicatePrompt) {
                combinedExamples[ex.id] = ex
            }
        }
        return newer.copy(examples = combinedExamples.values.toList())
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

    suspend fun appendSkillLessonExample(
        courseId: String,
        skillId: String,
        example: LessonExample,
        maxExamples: Int = 8
    ): CognivaCourse? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _courses.value.toMutableList()
            val index = current.indexOfFirst { it.id == courseId }
            if (index < 0) return@withLock null

            val course = current[index]
            var updated = false
            val updatedUnits = course.units.map { unit ->
                val updatedSkills = unit.skills.map { skill ->
                    if (skill.id == skillId && skill.lesson != null) {
                        val existing = skill.lesson.resolvedExamples()
                        if (existing.size >= maxExamples) {
                            return@withLock course
                        }
                        val normalizedNewPrompt = example.contextOrPrompt.trim().lowercase()
                        val alreadyPresent = existing.any {
                            it.id == example.id ||
                                (normalizedNewPrompt.isNotBlank() && it.contextOrPrompt.trim().lowercase() == normalizedNewPrompt)
                        }
                        val nextExamples = if (alreadyPresent) existing else existing + example
                        updated = true
                        skill.copy(lesson = skill.lesson.copy(examples = nextExamples))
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

    private fun serializeCourse(c: CognivaCourse): JSONObject = serializeCourseToJson(c)

    private fun parseCoursesJson(json: String): List<CognivaCourse> {
        val list = mutableListOf<CognivaCourse>()
        val array = JSONArray(json)
        for (i in 0 until array.length()) {
            list.add(parseCourseFromJson(array.getJSONObject(i)))
        }
        return list
    }

    private fun serializeLesson(lesson: CourseSkillLesson): JSONObject =
        serializeSkillLessonToJson(lesson)

    private fun parseLesson(lObj: JSONObject): CourseSkillLesson? =
        parseSkillLessonFromJson(lObj)

    private fun serializeFlashcard(card: CourseFlashcard): JSONObject = serializeFlashcardToJson(card)

    private fun parseFlashcard(fObj: JSONObject): CourseFlashcard? = parseFlashcardFromJson(fObj)
}

internal fun serializeCourseToJson(c: CognivaCourse): JSONObject {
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
                sObj.put("lesson", serializeSkillLessonToJson(lesson))
            }
            skillsArr.put(sObj)
        }
        uObj.put("skills", skillsArr)
        if (u.flashcards.isNotEmpty()) {
            val flashcardsArr = JSONArray()
            for (fc in u.flashcards) {
                flashcardsArr.put(serializeFlashcardToJson(fc))
            }
            uObj.put("flashcards", flashcardsArr)
        }
        unitsArr.put(uObj)
    }
    obj.put("units", unitsArr)
    return obj
}

internal fun parseCourseFromJson(cObj: JSONObject): CognivaCourse {
    val id = cObj.getString("id")
    val courseTitle = cObj.getString("courseTitle")
    val disciplineName = cObj.optString("discipline", Discipline.MATHEMATICS.name)
    val discipline = try {
        Discipline.valueOf(disciplineName)
    } catch (_: Exception) {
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
            val lesson = sObj.optJSONObject("lesson")?.let { parseSkillLessonFromJson(it) }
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
                parseFlashcardFromJson(fcObj)?.let { flashcardsList.add(it) }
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

    return CognivaCourse(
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
}

private fun serializeFlashcardToJson(card: CourseFlashcard): JSONObject {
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

private fun parseFlashcardFromJson(fObj: JSONObject): CourseFlashcard? {
    val front = fObj.optString("frontPrompt", "").trim()
    val back = fObj.optString("backAnswer", "").trim()
    if (front.isBlank() || back.isBlank()) return null

    val statusName = fObj.optString("recallStatus", FlashcardRecallStatus.UNREVIEWED.name)
    val recallStatus = try {
        FlashcardRecallStatus.valueOf(statusName)
    } catch (_: Exception) {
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

internal fun serializeSkillLessonToJson(lesson: CourseSkillLesson): JSONObject {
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
        lObj.put("workedExampleSteps", serializeWorkedStepsToJsonArray(lesson.workedExampleSteps))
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
    if (lesson.examples.isNotEmpty()) {
        val exArr = JSONArray()
        for (ex in lesson.examples) {
            val exObj = JSONObject()
            exObj.put("id", ex.id)
            exObj.put("exampleType", ex.exampleType.name)
            exObj.put("typeLabel", ex.typeLabel)
            exObj.put("title", ex.title)
            exObj.put("contextOrPrompt", ex.contextOrPrompt)
            val obsArr = JSONArray()
            ex.observations.forEach { obsArr.put(it) }
            exObj.put("observations", obsArr)
            exObj.put("steps", serializeWorkedStepsToJsonArray(ex.steps))
            exObj.put("finalAnswer", ex.finalAnswer ?: JSONObject.NULL)
            exObj.put("takeaway", ex.takeaway ?: JSONObject.NULL)
            exObj.put("solutionSummary", ex.solutionSummary)
            exObj.put("intentTag", ex.intentTag?.name ?: JSONObject.NULL)
            exArr.put(exObj)
        }
        lObj.put("examples", exArr)
    }
    if (lesson.practiceQuestions.isNotEmpty()) {
        val pArr = JSONArray()
        for (q in lesson.practiceQuestions) {
            val qObj = JSONObject()
            qObj.put("id", q.id)
            qObj.put("format", q.format.name)
            qObj.put("difficultyLabel", q.difficultyLabel)
            qObj.put("prompt", q.prompt)
            val qcArr = JSONArray()
            q.choices.forEach { qcArr.put(it) }
            qObj.put("choices", qcArr)
            qObj.put("correctChoiceIndex", q.correctChoiceIndex)
            qObj.put("acceptedNumericValue", q.acceptedNumericValue ?: JSONObject.NULL)
            qObj.put("numericToleranceFraction", q.numericToleranceFraction)
            qObj.put("expectedUnit", q.expectedUnit ?: JSONObject.NULL)
            qObj.put("rubricAnswer", q.rubricAnswer)
            qObj.put("hint", q.hint)
            qObj.put("explanation", q.explanation)
            qObj.put("targetedMisconception", q.targetedMisconception ?: JSONObject.NULL)
            pArr.put(qObj)
        }
        lObj.put("practiceQuestions", pArr)
    }
    return lObj
}

private fun serializeWorkedStepsToJsonArray(steps: List<WorkedSolutionStep>): JSONArray {
    val stepsArr = JSONArray()
    for (step in steps) {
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
    return stepsArr
}

private fun parseWorkedStepsFromJsonArray(stepsArr: JSONArray?): List<WorkedSolutionStep> {
    val workedSteps = mutableListOf<WorkedSolutionStep>()
    if (stepsArr == null) return workedSteps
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
    return workedSteps
}

internal fun parseSkillLessonFromJson(lObj: JSONObject): CourseSkillLesson? {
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

    val workedSteps = parseWorkedStepsFromJsonArray(lObj.optJSONArray("workedExampleSteps"))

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

    val parsedExamples = mutableListOf<LessonExample>()
    val exArr = lObj.optJSONArray("examples")
    if (exArr != null) {
        for (idx in 0 until exArr.length()) {
            val exObj = exArr.optJSONObject(idx) ?: continue
            val obsArr = exObj.optJSONArray("observations") ?: JSONArray()
            val obs = (0 until obsArr.length())
                .map { oIdx -> obsArr.optString(oIdx, "").trim() }
                .filter { it.isNotEmpty() }
            val intentRaw = if (exObj.isNull("intentTag")) null else exObj.optString("intentTag", "").trim()
            val intentTag = intentRaw?.let { raw ->
                ExampleGenerationIntent.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            }
            val exFinalAns = if (exObj.isNull("finalAnswer")) null else exObj.optString("finalAnswer", "").trim().takeIf { it.isNotEmpty() }
            val exTakeaway = if (exObj.isNull("takeaway")) null else exObj.optString("takeaway", "").trim().takeIf { it.isNotEmpty() }
            parsedExamples.add(
                LessonExample(
                    id = exObj.optString("id", "ex_${idx + 1}"),
                    exampleType = LessonExampleType.fromRaw(exObj.optString("exampleType", "QUANTITATIVE_WALKTHROUGH")),
                    typeLabel = exObj.optString("typeLabel", ""),
                    title = exObj.optString("title", ""),
                    contextOrPrompt = exObj.optString("contextOrPrompt", ""),
                    observations = obs,
                    steps = parseWorkedStepsFromJsonArray(exObj.optJSONArray("steps")),
                    finalAnswer = exFinalAns,
                    takeaway = exTakeaway,
                    solutionSummary = exObj.optString("solutionSummary", ""),
                    intentTag = intentTag
                )
            )
        }
    }

    val parsedPractice = mutableListOf<LessonPracticeQuestion>()
    val pArr = lObj.optJSONArray("practiceQuestions")
    if (pArr != null) {
        for (idx in 0 until pArr.length()) {
            val qObj = pArr.optJSONObject(idx) ?: continue
            val prompt = qObj.optString("prompt", "").trim()
            if (prompt.isBlank()) continue
            val qcArr = qObj.optJSONArray("choices") ?: JSONArray()
            val qChoices = (0 until qcArr.length())
                .map { cIdx -> qcArr.optString(cIdx, "").trim() }
                .filter { it.isNotEmpty() }
            val acceptedNum = if (!qObj.has("acceptedNumericValue") || qObj.isNull("acceptedNumericValue")) {
                null
            } else {
                qObj.optDouble("acceptedNumericValue").takeIf { !it.isNaN() && !it.isInfinite() }
            }
            val expUnit = if (qObj.isNull("expectedUnit")) null else qObj.optString("expectedUnit", "").trim().takeIf { it.isNotEmpty() }
            val misc = if (qObj.isNull("targetedMisconception")) null else qObj.optString("targetedMisconception", "").trim().takeIf { it.isNotEmpty() }
            parsedPractice.add(
                LessonPracticeQuestion(
                    id = qObj.optString("id", "cp_${idx + 1}"),
                    format = LessonPracticeFormat.fromRaw(qObj.optString("format", "MULTIPLE_CHOICE")),
                    difficultyLabel = qObj.optString("difficultyLabel", ""),
                    prompt = prompt,
                    choices = qChoices,
                    correctChoiceIndex = if (qChoices.isNotEmpty()) qObj.optInt("correctChoiceIndex", 0).coerceIn(0, qChoices.lastIndex) else 0,
                    acceptedNumericValue = acceptedNum,
                    numericToleranceFraction = qObj.optDouble("numericToleranceFraction", 0.03).let { if (it.isNaN() || it <= 0.0) 0.03 else it },
                    expectedUnit = expUnit,
                    rubricAnswer = qObj.optString("rubricAnswer", ""),
                    hint = qObj.optString("hint", ""),
                    explanation = qObj.optString("explanation", ""),
                    targetedMisconception = misc
                )
            )
        }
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
        quickTakeaways = takeaways,
        examples = parsedExamples,
        practiceQuestions = parsedPractice
    )
}
