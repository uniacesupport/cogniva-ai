package com.example.domain.engine

import com.example.data.local.entity.KnowledgeComponentEntity

object TutoringFlowSupport {

    /**
     * When a tutoring step is advancing to the next step (or Final Verification),
     * remove any trailing follow-up question sentence(s) that the AI appended after
     * affirming the student's work. Preserves inline/display LaTeX blocks and leaves
     * the text unchanged if no non-question affirmation precedes the question.
     */
    fun stripTrailingQuestionWhenAdvancing(feedback: String): String {
        val trimmed = feedback.trim()
        if (trimmed.isEmpty() || !trimmed.contains('?')) return trimmed

        // First drop trailing question-only paragraphs (separated by blank lines)
        val paragraphs = trimmed.split(Regex("""\n\s*\n+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val keptParagraphs = paragraphs.toMutableList()
        while (keptParagraphs.size > 1 && endsWithQuestionOutsideMath(keptParagraphs.last())) {
            val sentencesInLast = splitIntoSentencesPreservingMath(keptParagraphs.last())
            val nonQuestionPrefix = sentencesInLast.dropLastWhile { endsWithQuestionOutsideMath(it) }
            if (nonQuestionPrefix.isNotEmpty()) {
                keptParagraphs[keptParagraphs.lastIndex] = nonQuestionPrefix.joinToString(" ").trim()
                break
            } else {
                keptParagraphs.removeAt(keptParagraphs.lastIndex)
            }
        }

        val lastIdx = keptParagraphs.lastIndex
        if (lastIdx >= 0 && endsWithQuestionOutsideMath(keptParagraphs[lastIdx])) {
            val sentences = splitIntoSentencesPreservingMath(keptParagraphs[lastIdx])
            val nonQuestionPrefix = sentences.dropLastWhile { endsWithQuestionOutsideMath(it) }
            if (nonQuestionPrefix.isNotEmpty()) {
                keptParagraphs[lastIdx] = nonQuestionPrefix.joinToString(" ").trim()
            } else if (keptParagraphs.size > 1) {
                keptParagraphs.removeAt(lastIdx)
            } else {
                // Entire feedback was only a question — do not manufacture fake text.
                return trimmed
            }
        }

        val result = keptParagraphs.joinToString("\n\n").trim()
        return result.ifEmpty { trimmed }
    }

    /**
     * Dynamically resolves the session header source badge from real runtime metadata
     * instead of hardcoding "From Notes".
     */
    fun resolveSourceBadgeLabel(
        course: String?,
        knowledgeComponent: KnowledgeComponentEntity?
    ): String? {
        if (knowledgeComponent == null) {
            return if (!course.isNullOrBlank()) "Course Practice" else null
        }

        val sourceRef = knowledgeComponent.sourceReference.trim()
        return when {
            sourceRef.startsWith("Generated Course:", ignoreCase = true) -> "Course Skill"
            sourceRef.startsWith("Distilled from session:", ignoreCase = true) ||
                sourceRef.contains("Synthesized from study session", ignoreCase = true) -> "From Session"
            knowledgeComponent.provenanceType.equals("VERIFIED_TEXTBOOK", ignoreCase = true) -> "Textbook"
            knowledgeComponent.provenanceType.equals("LECTURER_MATERIAL", ignoreCase = true) -> "Course Material"
            knowledgeComponent.provenanceType.equals("STUDENT_UPLOADED", ignoreCase = true) ||
                sourceRef.contains("Note", ignoreCase = true) -> "From Notes"
            else -> "Saved Concept"
        }
    }

    private fun endsWithQuestionOutsideMath(text: String): Boolean {
        val clean = text.trimEnd().trimEnd('"', '\'', ')', ']', '*', '_')
        if (!clean.endsWith('?')) return false
        return !isIndexInsideMath(clean, clean.lastIndex)
    }

    private fun splitIntoSentencesPreservingMath(text: String): List<String> {
        val sentences = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        var inInlineMath = false
        var inDisplayMath = false

        while (i < text.length) {
            val ch = text[i]
            val prev = if (i > 0) text[i - 1] else '\u0000'
            val next = if (i + 1 < text.length) text[i + 1] else '\u0000'

            if (ch == '$' && prev != '\\') {
                if (next == '$' && !inInlineMath) {
                    inDisplayMath = !inDisplayMath
                    current.append("$$")
                    i += 2
                    continue
                } else if (!inDisplayMath) {
                    inInlineMath = !inInlineMath
                    current.append(ch)
                    i += 1
                    continue
                }
            }

            current.append(ch)

            val isBoundaryPunct = !inInlineMath && !inDisplayMath && (ch == '.' || ch == '!' || ch == '?')
            if (isBoundaryPunct) {
                val atEnd = i == text.lastIndex
                val followedByWhitespace = !atEnd && text[i + 1].isWhitespace()
                val looksLikeDecimal = ch == '.' && prev.isDigit() && !atEnd && text[i + 1].isDigit()
                val looksLikeAbbrev = ch == '.' && isCommonAbbreviation(current.toString())

                if ((atEnd || followedByWhitespace) && !looksLikeDecimal && !looksLikeAbbrev) {
                    val segment = current.toString().trim()
                    if (segment.isNotEmpty()) {
                        sentences.add(segment)
                    }
                    current.setLength(0)
                }
            }
            i += 1
        }

        val remainder = current.toString().trim()
        if (remainder.isNotEmpty()) {
            sentences.add(remainder)
        }
        return sentences
    }

    private fun isIndexInsideMath(text: String, targetIndex: Int): Boolean {
        var inInlineMath = false
        var inDisplayMath = false
        var i = 0
        while (i <= targetIndex && i < text.length) {
            val ch = text[i]
            val prev = if (i > 0) text[i - 1] else '\u0000'
            val next = if (i + 1 < text.length) text[i + 1] else '\u0000'
            if (ch == '$' && prev != '\\') {
                if (next == '$' && !inInlineMath) {
                    inDisplayMath = !inDisplayMath
                    i += 2
                    continue
                } else if (!inDisplayMath) {
                    inInlineMath = !inInlineMath
                }
            }
            i += 1
        }
        return inInlineMath || inDisplayMath
    }

    private fun isCommonAbbreviation(buffer: String): Boolean {
        val lastToken = buffer.trimEnd().substringAfterLast(' ').lowercase()
        return lastToken in COMMON_ABBREVIATIONS
    }

    private val COMMON_ABBREVIATIONS = setOf(
        "e.g.", "i.e.", "vs.", "etc.", "eq.", "fig.", "mr.", "mrs.", "dr.", "prof.", "approx."
    )
}
