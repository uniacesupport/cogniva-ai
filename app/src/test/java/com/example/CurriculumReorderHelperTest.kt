package com.example

import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.engine.CurriculumReorderHelper
import org.junit.Assert.assertEquals
import org.junit.Test

class CurriculumReorderHelperTest {

    private fun sampleUnits(): List<CourseCurriculumUnit> = listOf(
        CourseCurriculumUnit(
            id = "u1",
            unitNumber = 1,
            title = "Forces",
            skills = listOf(
                CourseCurriculumSkill("s1", "1.1 Definition of force", "Notes A"),
                CourseCurriculumSkill("s2", "1.2 Types of forces", "Notes B")
            )
        ),
        CourseCurriculumUnit(
            id = "u2",
            unitNumber = 2,
            title = "Moments",
            skills = listOf(
                CourseCurriculumSkill("s3", "2.1 Moment of a force", "Notes C"),
                CourseCurriculumSkill("s4", "2.2 Couples", "")
            )
        )
    )

    @Test
    fun movingUnitDownUpdatesUnitNumbersAndSubtopicPrefixes() {
        val moved = CurriculumReorderHelper.moveUnit(sampleUnits(), fromIndex = 0, delta = 1)
        assertEquals("Moments", moved[0].title)
        assertEquals(1, moved[0].unitNumber)
        assertEquals("1.1 Moment of a force", moved[0].skills[0].name)
        assertEquals("1.2 Couples", moved[0].skills[1].name)

        assertEquals("Forces", moved[1].title)
        assertEquals(2, moved[1].unitNumber)
        assertEquals("2.1 Definition of force", moved[1].skills[0].name)
        assertEquals("2.2 Types of forces", moved[1].skills[1].name)
        assertEquals("Notes A", moved[1].skills[0].description)
    }

    @Test
    fun movingSkillWithinUnitRenumbersPrefixesAndPreservesNotes() {
        val moved = CurriculumReorderHelper.moveSkill(sampleUnits(), unitIndex = 0, skillIndex = 1, delta = -1)
        assertEquals("1.1 Types of forces", moved[0].skills[0].name)
        assertEquals("Notes B", moved[0].skills[0].description)
        assertEquals("1.2 Definition of force", moved[0].skills[1].name)
        assertEquals("Notes A", moved[0].skills[1].description)
    }

    @Test
    fun removingFirstUnitRenumbersRemainingUnitsAndPrefixes() {
        val updated = CurriculumReorderHelper.removeUnit(sampleUnits(), unitIndex = 0)
        assertEquals(1, updated.size)
        assertEquals(1, updated[0].unitNumber)
        assertEquals("1.1 Moment of a force", updated[0].skills[0].name)
        assertEquals("1.2 Couples", updated[0].skills[1].name)
    }
}
