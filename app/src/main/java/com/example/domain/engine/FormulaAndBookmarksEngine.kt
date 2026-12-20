package com.example.domain.engine

import com.example.data.local.entity.KnowledgeComponentEntity
import com.example.domain.ai.CognivaCourse
import com.example.domain.model.Discipline

/**
 * Pure deterministic collector for the student's live Formula Sheet and Bookmarked Lessons.
 * ZeroMock: only extracts real formulas present in enrolled courses or verified knowledge
 * components, and resolves persisted bookmark keys against live enrolled courses.
 */
data class FormulaSheetEntry(
    val id: String,
    val title: String,
    val formula: String,
    val discipline: String,
    val sourceLabel: String,
    val courseId: String? = null,
    val unitIndex: Int? = null,
    val skillIndex: Int? = null
)

data class BookmarkedLessonEntry(
    val key: String,
    val courseId: String,
    val unitId: String,
    val skillId: String,
    val unitIndex: Int,
    val skillIndex: Int,
    val courseTitle: String,
    val unitTitle: String,
    val skillTitle: String,
    val discipline: Discipline,
    val hasGeneratedLesson: Boolean,
    val isMastered: Boolean
)

object FormulaAndBookmarksEngine {

    const val KEY_DELIMITER = "::"

    fun buildLessonKey(courseId: String, unitId: String, skillId: String): String =
        "$courseId$KEY_DELIMITER$unitId$KEY_DELIMITER$skillId"

    private fun isMeaningfulFormula(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val trimmed = raw.trim()
        if (trimmed.equals("N/A", ignoreCase = true)) return false
        if (trimmed.equals("None", ignoreCase = true)) return false
        if (trimmed.equals("null", ignoreCase = true)) return false
        if (trimmed.equals("-", ignoreCase = true)) return false
        if (trimmed.length < 2) return false
        return true
    }

    private fun normalizeFormulaSignature(raw: String): String =
        raw.lowercase()
            .replace(Regex("""\s+"""), "")
            .replace("$", "")
            .trim()

    fun buildFormulaEntries(
        courses: List<CognivaCourse>,
        knowledgeComponents: List<KnowledgeComponentEntity>
    ): List<FormulaSheetEntry> {
        val entries = mutableListOf<FormulaSheetEntry>()
        val seenSignatures = mutableSetOf<String>()

        courses.forEach { course ->
            course.units.forEachIndexed { uIdx, unit ->
                unit.skills.forEachIndexed { sIdx, skill ->
                    val snippet = skill.formulaSnippet?.trim()
                    if (isMeaningfulFormula(snippet) && snippet != null) {
                        val sig = "${course.discipline.label.lowercase()}|${normalizeFormulaSignature(snippet)}"
                        if (seenSignatures.add(sig)) {
                            entries.add(
                                FormulaSheetEntry(
                                    id = "course_${course.id}_${skill.id}_snippet",
                                    title = skill.name.ifBlank { unit.title },
                                    formula = snippet,
                                    discipline = course.discipline.label,
                                    sourceLabel = course.courseTitle,
                                    courseId = course.id,
                                    unitIndex = uIdx,
                                    skillIndex = sIdx
                                )
                            )
                        }
                    }

                    val lessonFormulas = skill.lesson?.keyFormulasAndUnits?.trim()
                    if (isMeaningfulFormula(lessonFormulas) && lessonFormulas != null) {
                        val sig = "${course.discipline.label.lowercase()}|${normalizeFormulaSignature(lessonFormulas)}"
                        if (seenSignatures.add(sig)) {
                            entries.add(
                                FormulaSheetEntry(
                                    id = "course_${course.id}_${skill.id}_lesson",
                                    title = skill.name.ifBlank { unit.title },
                                    formula = lessonFormulas,
                                    discipline = course.discipline.label,
                                    sourceLabel = "${course.courseTitle} · Lesson Notes",
                                    courseId = course.id,
                                    unitIndex = uIdx,
                                    skillIndex = sIdx
                                )
                            )
                        }
                    }
                }
            }
        }

        knowledgeComponents.forEach { kc ->
            val rawFormula = kc.formula.trim()
            if (isMeaningfulFormula(rawFormula)) {
                val disc = kc.discipline.ifBlank { "General" }
                val sig = "${disc.lowercase()}|${normalizeFormulaSignature(rawFormula)}"
                if (seenSignatures.add(sig)) {
                    entries.add(
                        FormulaSheetEntry(
                            id = "kc_${kc.id}",
                            title = kc.conceptName.ifBlank { "Key Formula" },
                            formula = rawFormula,
                            discipline = disc,
                            sourceLabel = "Knowledge Base"
                        )
                    )
                }
            }
        }

        return entries
    }

    fun resolveBookmarkedLessons(
        courses: List<CognivaCourse>,
        bookmarkedKeys: Set<String>
    ): List<BookmarkedLessonEntry> {
        if (bookmarkedKeys.isEmpty() || courses.isEmpty()) return emptyList()
        val resolved = mutableListOf<BookmarkedLessonEntry>()

        courses.forEach { course ->
            course.units.forEachIndexed { uIdx, unit ->
                unit.skills.forEachIndexed { sIdx, skill ->
                    val key = buildLessonKey(course.id, unit.id, skill.id)
                    if (key in bookmarkedKeys) {
                        resolved.add(
                            BookmarkedLessonEntry(
                                key = key,
                                courseId = course.id,
                                unitId = unit.id,
                                skillId = skill.id,
                                unitIndex = uIdx,
                                skillIndex = sIdx,
                                courseTitle = course.courseTitle,
                                unitTitle = unit.title,
                                skillTitle = skill.name,
                                discipline = course.discipline,
                                hasGeneratedLesson = skill.lesson != null,
                                isMastered = skill.id in course.masteredSkillIds
                            )
                        )
                    }
                }
            }
        }

        return resolved.sortedWith(compareBy({ it.courseTitle.lowercase() }, { it.unitIndex }, { it.skillIndex }))
    }
}
