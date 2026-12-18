package com.example

import com.example.domain.ai.CourseOutlinePlan
import com.example.domain.ai.CourseUnitScope
import com.example.domain.ai.CurriculumCoverageMode
import com.example.domain.ai.CurriculumDepth
import com.example.domain.ai.CurriculumSubtopicFormatting
import com.example.domain.model.Discipline
import com.example.domain.model.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseSizeControlTest {

    @Test
    fun curriculumDepthFromIndexClampsAndMapsCleanly() {
        assertEquals(CurriculumDepth.OVERVIEW, CurriculumDepth.fromIndex(-2))
        assertEquals(CurriculumDepth.OVERVIEW, CurriculumDepth.fromIndex(0))
        assertEquals(CurriculumDepth.BALANCED, CurriculumDepth.fromIndex(1))
        assertEquals(CurriculumDepth.DEEP_DIVE, CurriculumDepth.fromIndex(2))
        assertEquals(CurriculumDepth.DEEP_DIVE, CurriculumDepth.fromIndex(99))
    }

    @Test
    fun courseUnitScopeFromIndexClampsAndMapsCleanly() {
        assertEquals(CourseUnitScope.AUTO, CourseUnitScope.fromIndex(-1))
        assertEquals(CourseUnitScope.AUTO, CourseUnitScope.fromIndex(0))
        assertEquals(CourseUnitScope.COMPACT, CourseUnitScope.fromIndex(1))
        assertEquals(CourseUnitScope.STANDARD, CourseUnitScope.fromIndex(2))
        assertEquals(CourseUnitScope.FULL_COURSE, CourseUnitScope.fromIndex(3))
        assertEquals(CourseUnitScope.FULL_COURSE, CourseUnitScope.fromIndex(10))
    }

    @Test
    fun allDepthAndScopeGuidelinesPreserveExplicitOutlines() {
        CurriculumDepth.entries.forEach { depth ->
            assertTrue("Depth label blank for $depth", depth.label.isNotBlank())
            assertTrue("Depth hint blank for $depth", depth.shortHint.contains("unit"))
            assertTrue(
                "Depth guideline must forbid dropping outline topics for $depth",
                depth.promptGuideline.contains("NEVER drop", ignoreCase = true)
            )
        }
        CourseUnitScope.entries.filter { it != CourseUnitScope.AUTO }.forEach { scope ->
            assertTrue("Scope hint missing units for $scope", scope.shortHint.contains("units"))
            assertTrue(
                "Scope guideline must forbid dropping outline topics for $scope",
                scope.promptGuideline.contains("NEVER drop", ignoreCase = true)
            )
        }
    }

    @Test
    fun courseOutlinePlanRetainsChosenDepthAndUnitScope() {
        val plan = CourseOutlinePlan(
            courseTitle = "GET207: Applied Mechanics I",
            detectedDiscipline = Discipline.ENGINEERING,
            totalUnits = 8,
            totalSkills = 28,
            units = emptyList(),
            aiStatus = VerificationStatus.VERIFIED,
            coverageMode = CurriculumCoverageMode.AUTO_SCOPED,
            depth = CurriculumDepth.DEEP_DIVE,
            unitScope = CourseUnitScope.FULL_COURSE
        )
        assertEquals(CurriculumDepth.DEEP_DIVE, plan.depth)
        assertEquals(CourseUnitScope.FULL_COURSE, plan.unitScope)
    }

    @Test
    fun curriculumSubtopicFormattingRejectsBareVerbsAndNormalizesNumberedSubtopics() {
        assertTrue(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("Define"))
        assertTrue(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("Distinguish"))
        assertTrue(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("Compare"))
        assertTrue(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("Classify"))
        assertTrue(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("1.2 Calculate"))
        assertTrue(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("   "))

        assertFalse(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("Definition of force and applied mechanics"))
        assertFalse(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("1.3 Statics and dynamics"))
        assertFalse(CurriculumSubtopicFormatting.isBareVerbOrGenericLabel("1.5 Newton's laws of motion (introduction)"))

        assertEquals(
            "1.1 Definition of force and applied mechanics",
            CurriculumSubtopicFormatting.normalizeSubtopicTitle("Definition of force and applied mechanics", 1, 1)
        )
        assertEquals(
            "1.2 Classification of engineering mechanics",
            CurriculumSubtopicFormatting.normalizeSubtopicTitle("1.9 Classification of engineering mechanics", 1, 2)
        )
        assertEquals(
            "1.7 Types of forces",
            CurriculumSubtopicFormatting.normalizeSubtopicTitle("1.7   Types of forces", 1, 7)
        )
    }
}
