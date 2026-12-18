package com.example.domain.engine

import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CurriculumSubtopicFormatting

/**
 * Pure, deterministic curriculum reordering and renumbering helper used by Admin Studio.
 * Keeps unit numbers and numbered subtopic prefixes (e.g. `1.1`, `1.2`, `2.1`) synchronized
 * whenever an admin moves or deletes units/subtopics without altering unnumbered custom notes.
 */
object CurriculumReorderHelper {

    private val LEADING_SKILL_NUMBER = Regex("""^\d+\.\d+\.?\s*""")

    fun renumberUnitsAndSubtopics(units: List<CourseCurriculumUnit>): List<CourseCurriculumUnit> {
        return units.mapIndexed { uIdx, unit ->
            val newUnitNumber = uIdx + 1
            val updatedSkills = unit.skills.mapIndexed { sIdx, skill ->
                val raw = skill.name.trim()
                val updatedName = if (LEADING_SKILL_NUMBER.containsMatchIn(raw)) {
                    CurriculumSubtopicFormatting.normalizeSubtopicTitle(raw, newUnitNumber, sIdx + 1)
                } else {
                    skill.name
                }
                skill.copy(name = updatedName)
            }
            unit.copy(unitNumber = newUnitNumber, skills = updatedSkills)
        }
    }

    fun moveUnit(
        units: List<CourseCurriculumUnit>,
        fromIndex: Int,
        delta: Int
    ): List<CourseCurriculumUnit> {
        val targetIndex = fromIndex + delta
        if (fromIndex !in units.indices || targetIndex !in units.indices || delta == 0) {
            return units
        }
        val mutable = units.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(targetIndex, moved)
        return renumberUnitsAndSubtopics(mutable)
    }

    fun removeUnit(
        units: List<CourseCurriculumUnit>,
        unitIndex: Int
    ): List<CourseCurriculumUnit> {
        if (unitIndex !in units.indices) return units
        return renumberUnitsAndSubtopics(units.filterIndexed { idx, _ -> idx != unitIndex })
    }

    fun moveSkill(
        units: List<CourseCurriculumUnit>,
        unitIndex: Int,
        skillIndex: Int,
        delta: Int
    ): List<CourseCurriculumUnit> {
        if (unitIndex !in units.indices || delta == 0) return units
        val unit = units[unitIndex]
        val targetSkillIndex = skillIndex + delta
        if (skillIndex !in unit.skills.indices || targetSkillIndex !in unit.skills.indices) {
            return units
        }
        val mutableSkills = unit.skills.toMutableList()
        val moved = mutableSkills.removeAt(skillIndex)
        mutableSkills.add(targetSkillIndex, moved)

        val renumberedSkills = mutableSkills.mapIndexed { sIdx, skill ->
            val raw = skill.name.trim()
            val updatedName = if (LEADING_SKILL_NUMBER.containsMatchIn(raw)) {
                CurriculumSubtopicFormatting.normalizeSubtopicTitle(raw, unit.unitNumber, sIdx + 1)
            } else {
                skill.name
            }
            skill.copy(name = updatedName)
        }
        return units.mapIndexed { idx, u ->
            if (idx == unitIndex) u.copy(skills = renumberedSkills) else u
        }
    }
}
