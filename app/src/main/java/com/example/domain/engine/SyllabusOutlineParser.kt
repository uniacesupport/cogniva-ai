package com.example.domain.engine

import com.example.domain.ai.CourseCurriculumSkill
import com.example.domain.ai.CourseCurriculumUnit
import com.example.domain.ai.CurriculumSubtopicFormatting
import java.util.UUID

enum class SyllabusBulletMode {
    NEST_IN_DESCRIPTION,
    SEPARATE_SUBTOPICS
}

data class ParsedSyllabusResult(
    val units: List<CourseCurriculumUnit>,
    val totalSubtopics: Int,
    val nestedBulletCount: Int,
    val isStructured: Boolean,
    val warnings: List<String> = emptyList()
)

/**
 * Pure, deterministic on-device parser that converts pasted syllabus outlines (from ChatGPT,
 * PDFs, Word docs, or plain notes) into structured [CourseCurriculumUnit] and numbered
 * [CourseCurriculumSkill] entries with zero AI latency and zero fabricated content.
 */
object SyllabusOutlineParser {

    private val INLINE_SUBTOPIC_BOUNDARY = Regex("""(?<=[^\s\d.])(?=\d{1,2}\.\d{1,2}\s+[A-Za-z])""")
    private val MARKDOWN_HEADER_PREFIX = Regex("""^#{1,6}\s+""")
    private val BOLD_OR_ITALIC_WRAPPERS = Regex("""(\*\*|__)""")

    // Unit headers: "1. Forces", "Unit 1: Forces", "Module 2 - Moments", "Chapter 3: Friction", "I. Forces"
    private val EXPLICIT_UNIT_REGEX = Regex(
        """^(?:unit|module|chapter|section|topic|week|part)\s+(\d+|[ivxlcdm]+)\s*[:.\-–—)]*\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val NUMBERED_UNIT_REGEX = Regex("""^(\d{1,2})\s*[.):\-–—]\s+([A-Za-z].*)$""")
    private val ROMAN_UNIT_REGEX = Regex("""^([IVXLCDM]{1,5})\s*[.)\-–—]\s+([A-Za-z].*)$""")

    // Subtopics: "1.1 Definition...", "1.10 Resultant...", "1.1.2 Sub-item..."
    private val SUBTOPIC_REGEX = Regex("""^(\d{1,2})\.(\d{1,2})(?:\.\d{1,2})?\s*[.):\-–—]?\s*(.+)$""")

    // Bullets: "• Collinear forces", "- Parallel forces", "* Coplanar", "▪ Non-concurrent", "a) Option"
    private val BULLET_REGEX = Regex("""^(?:[•●▪◦‣▸▹\-*–—]|[a-zA-Z]\))\s+(.+)$""")

    private class MutableSubtopic(
        var title: String,
        val bullets: MutableList<String> = mutableListOf()
    )

    private class MutableUnit(
        var sourceNumber: Int?,
        var title: String,
        val subtopics: MutableList<MutableSubtopic> = mutableListOf()
    )

    fun parse(
        rawText: String,
        bulletMode: SyllabusBulletMode = SyllabusBulletMode.NEST_IN_DESCRIPTION,
        startingUnitNumber: Int = 1
    ): ParsedSyllabusResult {
        val cleanedInput = rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace('\u00A0', ' ')
            .trim()
        if (cleanedInput.isBlank()) {
            return ParsedSyllabusResult(
                units = emptyList(),
                totalSubtopics = 0,
                nestedBulletCount = 0,
                isStructured = false
            )
        }

        // Split lines and also recover jammed inline subtopics like "...mechanics1.2 Classification..."
        val normalizedLines = cleanedInput
            .lineSequence()
            .flatMap { rawLine ->
                val expanded = INLINE_SUBTOPIC_BOUNDARY.replace(rawLine, "\n")
                expanded.lineSequence()
            }
            .map { cleanLineFormatting(it) }
            .toList()

        val draftUnits = mutableListOf<MutableUnit>()
        var currentUnit: MutableUnit? = null
        var lastLineWasBlank = true
        var lastLineWasBullet = false
        var detectedStructuredMarkers = false
        var nestedBulletCount = 0

        fun ensureCurrentUnit(): MutableUnit {
            currentUnit?.let { return it }
            val created = MutableUnit(sourceNumber = null, title = "General Topics")
            draftUnits.add(created)
            currentUnit = created
            return created
        }

        for (line in normalizedLines) {
            if (line.isBlank()) {
                lastLineWasBlank = true
                lastLineWasBullet = false
                continue
            }

            // 1. Subtopic match MUST run before numbered unit match ("1.1 ..." vs "1. ...")
            val subtopicMatch = SUBTOPIC_REGEX.matchEntire(line)
            if (subtopicMatch != null) {
                detectedStructuredMarkers = true
                val subUnitNum = subtopicMatch.groupValues[1].toIntOrNull()
                val rawTitle = subtopicMatch.groupValues[3].trim()
                val targetUnit = ensureCurrentUnit()
                // If user pasted "2.1 ..." without a "2. ..." unit header, split into a new unit cleanly
                if (subUnitNum != null && targetUnit.sourceNumber != null &&
                    targetUnit.sourceNumber != subUnitNum &&
                    draftUnits.none { it.sourceNumber == subUnitNum }
                ) {
                    val autoUnit = MutableUnit(sourceNumber = subUnitNum, title = "Unit $subUnitNum")
                    draftUnits.add(autoUnit)
                    currentUnit = autoUnit
                }
                val active = currentUnit ?: targetUnit
                if (active.sourceNumber == null && subUnitNum != null) {
                    active.sourceNumber = subUnitNum
                }
                active.subtopics.add(MutableSubtopic(title = stripTrailingColon(rawTitle)))
                lastLineWasBlank = false
                lastLineWasBullet = false
                continue
            }

            // 2. Explicit unit keyword match ("Unit 1: Forces", "Module 2 - Moments", etc.)
            val explicitUnitMatch = EXPLICIT_UNIT_REGEX.matchEntire(line)
            if (explicitUnitMatch != null) {
                detectedStructuredMarkers = true
                val num = explicitUnitMatch.groupValues[1].toIntOrNull()
                val title = stripTrailingColon(explicitUnitMatch.groupValues[2].trim())
                if (title.isNotBlank()) {
                    val u = MutableUnit(sourceNumber = num, title = title)
                    draftUnits.add(u)
                    currentUnit = u
                    lastLineWasBlank = false
                    lastLineWasBullet = false
                    continue
                }
            }

            // 3. Numbered unit match ("1. Forces", "2. Moments")
            val numberedUnitMatch = NUMBERED_UNIT_REGEX.matchEntire(line)
            if (numberedUnitMatch != null) {
                detectedStructuredMarkers = true
                val num = numberedUnitMatch.groupValues[1].toIntOrNull()
                val title = stripTrailingColon(numberedUnitMatch.groupValues[2].trim())
                val u = MutableUnit(sourceNumber = num, title = title)
                draftUnits.add(u)
                currentUnit = u
                lastLineWasBlank = false
                lastLineWasBullet = false
                continue
            }

            // 4. Roman numeral unit match ("I. Forces", "II. Moments")
            val romanUnitMatch = ROMAN_UNIT_REGEX.matchEntire(line)
            if (romanUnitMatch != null) {
                detectedStructuredMarkers = true
                val title = stripTrailingColon(romanUnitMatch.groupValues[2].trim())
                val u = MutableUnit(sourceNumber = null, title = title)
                draftUnits.add(u)
                currentUnit = u
                lastLineWasBlank = false
                lastLineWasBullet = false
                continue
            }

            // 5. Bullet item ("• Collinear forces", "- Parallel forces", etc.)
            val bulletMatch = BULLET_REGEX.matchEntire(line)
            if (bulletMatch != null) {
                detectedStructuredMarkers = true
                val bulletText = bulletMatch.groupValues[1].trim()
                if (bulletText.isNotBlank()) {
                    val active = ensureCurrentUnit()
                    val lastSub = active.subtopics.lastOrNull()
                    if (bulletMode == SyllabusBulletMode.NEST_IN_DESCRIPTION && lastSub != null) {
                        lastSub.bullets.add(bulletText)
                        nestedBulletCount++
                    } else {
                        active.subtopics.add(MutableSubtopic(title = stripTrailingColon(bulletText)))
                    }
                }
                lastLineWasBlank = false
                lastLineWasBullet = true
                continue
            }

            // 6. Wrapped continuation line (e.g. "components" after "1.9 Resolution of forces into horizontal and vertical")
            val active = currentUnit
            if (!lastLineWasBlank && active != null && active.subtopics.isNotEmpty() && !looksLikeHeading(line)) {
                val lastSub = active.subtopics.last()
                if (lastLineWasBullet && lastSub.bullets.isNotEmpty()) {
                    val lastIdx = lastSub.bullets.lastIndex
                    lastSub.bullets[lastIdx] = "${lastSub.bullets[lastIdx]} $line".trim()
                } else {
                    lastSub.title = stripTrailingColon("${lastSub.title} $line".trim())
                }
                lastLineWasBlank = false
                continue
            }

            // 7. Standalone line (could be a plain unit heading or unstructured topic list)
            val fallbackUnit = ensureCurrentUnit()
            fallbackUnit.subtopics.add(MutableSubtopic(title = stripTrailingColon(line)))
            lastLineWasBlank = false
            lastLineWasBullet = false
        }

        val warnings = mutableListOf<String>()
        val finalUnits = mutableListOf<CourseCurriculumUnit>()
        var totalSubtopics = 0

        draftUnits.forEachIndexed { idx, draft ->
            val unitNum = startingUnitNumber + idx
            val unitId = "unit_${unitNum}_${UUID.randomUUID().toString().take(8)}"
            val cleanTitle = draft.title.trim().ifBlank { "Unit $unitNum" }
            val skills = draft.subtopics
                .filter { it.title.isNotBlank() }
                .mapIndexed { sIdx, sub ->
                    val subNum = sIdx + 1
                    val formattedTitle = CurriculumSubtopicFormatting.normalizeSubtopicTitle(
                        rawName = sub.title,
                        unitNumber = unitNum,
                        subtopicIndex = subNum
                    )
                    val desc = if (sub.bullets.isNotEmpty()) {
                        "Includes: ${sub.bullets.joinToString(", ")}"
                    } else {
                        ""
                    }
                    totalSubtopics++
                    CourseCurriculumSkill(
                        id = "skill_${unitNum}_${subNum}_${UUID.randomUUID().toString().take(8)}",
                        name = formattedTitle,
                        description = desc,
                        isSelected = true
                    )
                }

            if (skills.isEmpty()) {
                warnings.add("Unit $unitNum (\"$cleanTitle\") had no subtopics yet — you can add them after importing.")
            }

            finalUnits.add(
                CourseCurriculumUnit(
                    id = unitId,
                    unitNumber = unitNum,
                    title = cleanTitle,
                    skills = skills
                )
            )
        }

        if (!detectedStructuredMarkers && totalSubtopics > 0) {
            warnings.add("No unit/subtopic numbering detected. You can still import these lines or tap Format with Cogniva AI.")
        }

        return ParsedSyllabusResult(
            units = finalUnits,
            totalSubtopics = totalSubtopics,
            nestedBulletCount = nestedBulletCount,
            isStructured = detectedStructuredMarkers,
            warnings = warnings
        )
    }

    private fun cleanLineFormatting(raw: String): String {
        var line = raw.trim()
        line = MARKDOWN_HEADER_PREFIX.replace(line, "")
        line = BOLD_OR_ITALIC_WRAPPERS.replace(line, "")
        return line.replace(Regex("""\s{2,}"""), " ").trim()
    }

    private fun stripTrailingColon(raw: String): String =
        raw.trim().trimEnd(':').trim()

    private fun looksLikeHeading(line: String): Boolean {
        if (line.length > 60) return false
        return line.endsWith(":") && line.split(' ').size <= 6
    }
}
