package com.example.ui.components

import com.example.domain.ai.WorkedSolutionStep

data class ParsedSolutionStep(
    val stepNumber: Int,
    val title: String,
    val blocks: List<SolutionContentBlock>
)

sealed interface SolutionContentBlock {
    data class Explanation(val text: String) : SolutionContentBlock
    data class Equation(val latex: String) : SolutionContentBlock
}

data class ParsedWorkedSolution(
    val intro: String? = null,
    val steps: List<ParsedSolutionStep> = emptyList(),
    val finalAnswerLatex: String? = null,
    val conclusion: String? = null
) {
    val isStructured: Boolean get() = steps.isNotEmpty()
}

object SolutionStepParser {

    // Matches "Step 1:", "**Step 1:**", "Step 2.", "Step 3 -" etc. at start or after whitespace/punctuation
    private val STEP_MARKER_REGEX = Regex(
        """(?:^|(?<=[\s.;:!?)\n]))(?:\*\*\s*)?Step\s+(\d+)\s*(?:[:.\-–—]|(?=\s*\n))\s*(?:\*\*)?""",
        RegexOption.IGNORE_CASE
    )

    private val CONCLUSION_PREFIX_REGEX = Regex(
        """(?:^|\n)\s*((?:Therefore|Thus|Hence|In summary|Final Answer)\s*[,:]?\s+[^\n]+)$""",
        RegexOption.IGNORE_CASE
    )

    private val KNOWN_SLASH_UNITS = setOf(
        "m/s", "km/h", "km/s", "cm/s", "mm/s", "m/h", "ft/s", "ft/min", "mi/h",
        "kg/m", "g/cm", "kg/L", "g/mL", "mg/L", "kg/s", "L/s", "L/min", "mL/s", "mol/kg", "g/mol", "kg/mol",
        "N/m", "kN/m", "N/mm", "N/cm", "lb/in", "lb/ft",
        "J/kg", "kJ/kg", "J/g", "J/mol", "kJ/mol", "J/K", "cal/g", "kcal/mol",
        "W/m", "kW/m", "W/K", "Pa/s", "Pa/m", "kPa/m", "mol/L",
        "rad/s", "deg/s", "rev/min", "V/m", "A/m", "C/m"
    )

    private val TEXT_MODE_SPAN_REGEX = Regex("""\\(?:text|mathrm|operatorname)\{[^{}]*\}""")
    private val PAREN_FRAC_REGEX = Regex("""\(([^()]{1,42})\)\s*/\s*\(([^()]{1,42})\)""")
    private val SIMPLE_VAR_FRAC_REGEX = Regex("""(?<![\\.\dA-Za-z])([A-Za-z]{1,3})\s*/\s*([A-Za-z]{1,3})(?![A-Za-z0-9²³])""")
    private val NUM_FRAC_REGEX = Regex("""(?<![.\dA-Za-z\\])(\d+(?:[.,]\d+)?)\s*/\s*(\d+(?:[.,]\d+)?)(?![.\dA-Za-z])""")

    fun hasMultiStepStructure(raw: String): Boolean {
        if (raw.isBlank()) return false
        val repaired = repairBrokenLatexControlChars(raw)
        return STEP_MARKER_REGEX.findAll(repaired).count() >= 2
    }

    fun fromStructured(
        steps: List<WorkedSolutionStep>,
        finalAnswer: String? = null,
        conclusion: String? = null,
        intro: String? = null
    ): ParsedWorkedSolution {
        val parsedSteps = steps.mapIndexed { idx, s ->
            val blocks = mutableListOf<SolutionContentBlock>()
            if (s.explanation.isNotBlank()) {
                val segs = splitMathSegments(s.explanation)
                if (segs.isEmpty()) {
                    blocks.add(SolutionContentBlock.Explanation(s.explanation.trim()))
                } else {
                    for (seg in segs) {
                        when (seg) {
                            is MathSegment.Prose -> {
                                val t = seg.text.trim()
                                if (t.isNotEmpty()) blocks.add(SolutionContentBlock.Explanation(t))
                            }
                            is MathSegment.DisplayMath -> {
                                val cleanEq = upgradeDisplayEquations(seg.latex)
                                if (cleanEq.isNotEmpty()) blocks.add(SolutionContentBlock.Equation(cleanEq))
                            }
                        }
                    }
                }
            }
            for (rawEq in s.equationsLatex) {
                val clean = upgradeDisplayEquations(stripMathDelimitersLocal(rawEq))
                if (clean.isNotEmpty()) {
                    blocks.add(SolutionContentBlock.Equation(clean))
                }
            }
            ParsedSolutionStep(
                stepNumber = if (s.stepNumber > 0) s.stepNumber else idx + 1,
                title = s.title.trim().ifBlank { "Step ${idx + 1}" },
                blocks = blocks
            )
        }

        val cleanFinal = finalAnswer?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { upgradeDisplayEquations(stripMathDelimitersLocal(it)) }
            ?: inferFinalAnswerFromSteps(parsedSteps)

        return ParsedWorkedSolution(
            intro = intro?.trim()?.takeIf { it.isNotEmpty() },
            steps = parsedSteps,
            finalAnswerLatex = cleanFinal,
            conclusion = conclusion?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    fun parseRaw(raw: String, introOverride: String? = null): ParsedWorkedSolution {
        val source = repairBrokenLatexControlChars(raw).trim()
        if (source.isEmpty()) return ParsedWorkedSolution(intro = introOverride)

        val matches = STEP_MARKER_REGEX.findAll(source).toList()
        if (matches.size < 2) {
            return ParsedWorkedSolution(intro = introOverride)
        }

        val leadingText = source.substring(0, matches.first().range.first).trim()
        val effectiveIntro = introOverride?.trim()?.takeIf { it.isNotEmpty() }
            ?: leadingText.takeIf { it.isNotEmpty() }

        var detectedConclusion: String? = null
        val parsedSteps = mutableListOf<ParsedSolutionStep>()

        for (idx in matches.indices) {
            val match = matches[idx]
            val stepNum = match.groupValues[1].toIntOrNull() ?: (idx + 1)
            val bodyStart = match.range.last + 1
            val bodyEnd = if (idx + 1 < matches.size) matches[idx + 1].range.first else source.length
            var stepBody = source.substring(bodyStart, bodyEnd).trim()

            if (idx == matches.lastIndex) {
                val concMatch = CONCLUSION_PREFIX_REGEX.find(stepBody)
                if (concMatch != null && concMatch.range.first > 0) {
                    detectedConclusion = concMatch.groupValues[1].trim()
                    stepBody = stepBody.substring(0, concMatch.range.first).trim()
                }
            }

            val (title, remainder) = extractStepTitleAndRemainder(stepNum, stepBody)
            val blocks = parseStepBodyIntoBlocks(remainder)
            parsedSteps.add(
                ParsedSolutionStep(
                    stepNumber = stepNum,
                    title = title,
                    blocks = blocks
                )
            )
        }

        val inferredFinal = inferFinalAnswerFromSteps(parsedSteps)
        return ParsedWorkedSolution(
            intro = effectiveIntro,
            steps = parsedSteps,
            finalAnswerLatex = inferredFinal,
            conclusion = detectedConclusion
        )
    }

    private fun extractStepTitleAndRemainder(stepNum: Int, body: String): Pair<String, String> {
        if (body.isBlank()) return "Step $stepNum" to ""
        val clean = body.trim()
        val newlineIdx = clean.indexOf('\n')
        val sentenceEndIdx = findFirstSentenceEndOutsideMath(clean)

        val splitIdx = when {
            newlineIdx in 1..90 && (sentenceEndIdx == -1 || newlineIdx <= sentenceEndIdx) -> newlineIdx
            sentenceEndIdx in 1..95 -> sentenceEndIdx + 1
            else -> -1
        }

        return if (splitIdx != -1) {
            val rawTitle = clean.substring(0, splitIdx)
                .replace("**", "")
                .trim()
                .removeSuffix(":")
                .removeSuffix(".")
                .trim()
            val rest = clean.substring(splitIdx).trim()
            rawTitle.ifBlank { "Step $stepNum" } to rest
        } else if (clean.length <= 72 && !clean.contains("=")) {
            clean.replace("**", "").trim() to ""
        } else {
            "Step $stepNum" to clean
        }
    }

    private fun findFirstSentenceEndOutsideMath(text: String): Int {
        var inDollar = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '$' && (i == 0 || text[i - 1] != '\\')) {
                inDollar = !inDollar
            } else if (!inDollar && ch == '.') {
                val prev = text.getOrNull(i - 1)
                val next = text.getOrNull(i + 1)
                val isDecimal = prev?.isDigit() == true && next?.isDigit() == true
                if (!isDecimal && (next == null || next.isWhitespace())) {
                    return i
                }
            }
            i++
        }
        return -1
    }

    private fun parseStepBodyIntoBlocks(body: String): List<SolutionContentBlock> {
        if (body.isBlank()) return emptyList()
        val blocks = mutableListOf<SolutionContentBlock>()

        for (seg in splitMathSegments(body)) {
            when (seg) {
                is MathSegment.DisplayMath -> {
                    val eq = upgradeDisplayEquations(seg.latex)
                    if (eq.isNotEmpty()) blocks.add(SolutionContentBlock.Equation(eq))
                }
                is MathSegment.Prose -> {
                    promoteColonAndStandaloneEquations(seg.text, blocks)
                }
            }
        }
        return blocks
    }

    /**
     * Breaks dense step prose where calculation chains appear after ':' or as standalone
     * inline `$...$` equations (e.g. `Substituting D = 2.0 m: $V = ... = 12.566 m^3$.`).
     */
    private fun promoteColonAndStandaloneEquations(
        prose: String,
        out: MutableList<SolutionContentBlock>
    ) {
        val text = prose.trim()
        if (text.isEmpty()) return

        val eqRegex = Regex("""\$\$([\s\S]+?)\$\$|\$([^$\n]+?)\$""")
        val allMatches = eqRegex.findAll(text).toList()
        if (allMatches.isEmpty()) {
            out.add(SolutionContentBlock.Explanation(text))
            return
        }

        var cursor = 0
        val proseAcc = StringBuilder()

        fun flushProseAcc() {
            val cleaned = proseAcc.toString().trim()
            if (cleaned.isNotEmpty()) {
                out.add(SolutionContentBlock.Explanation(cleaned))
            }
            proseAcc.clear()
        }

        for (match in allMatches) {
            val before = text.substring(cursor, match.range.first)
            val inner = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
            val isDisplayCandidate = match.groupValues[1].isNotBlank() ||
                shouldPromoteInlineEquation(before, text.substring(match.range.last + 1), inner)

            if (isDisplayCandidate) {
                proseAcc.append(before)
                flushProseAcc()
                out.add(SolutionContentBlock.Equation(upgradeDisplayEquations(inner)))

                // Consume an immediately following sentence period right after the promoted equation
                var nextPos = match.range.last + 1
                val after = text.substring(nextPos)
                if (after.startsWith(".")) {
                    nextPos++
                }
                cursor = nextPos
            } else {
                proseAcc.append(text, cursor, match.range.last + 1)
                cursor = match.range.last + 1
            }
        }

        if (cursor < text.length) {
            proseAcc.append(text.substring(cursor))
        }
        flushProseAcc()
    }

    private fun shouldPromoteInlineEquation(
        before: String,
        after: String,
        latexInner: String
    ): Boolean {
        if (latexInner.isBlank()) return false
        val trimmedBefore = before.trimEnd()
        val trimmedAfter = after.trimStart()
        val precededByColonOrLineStart = trimmedBefore.endsWith(":") ||
            trimmedBefore.isEmpty() ||
            before.endsWith("\n")
        val followedBySentenceBoundary = trimmedAfter.isEmpty() ||
            trimmedAfter.startsWith(".") ||
            trimmedAfter.startsWith("\n")

        val hasEquation = latexInner.contains("=") || latexInner.contains("\\frac") || latexInner.contains("\\int")
        if (precededByColonOrLineStart && hasEquation && followedBySentenceBoundary) {
            return true
        }
        // Multi-equality calculation chain inside prose: e.g. V = pi r^2 h = 12.566 m^3
        if (latexInner.count { it == '=' } >= 2 && followedBySentenceBoundary) {
            return true
        }
        return false
    }

    internal fun upgradeDisplayEquations(latex: String): String {
        var eq = latex.trim()
        if (eq.isEmpty()) return eq

        // Protect \text{...}, \mathrm{...}, and \operatorname{...} (e.g. \text{ kg/m}^3) from slash-to-\frac conversion
        val protectedSpans = mutableListOf<String>()
        eq = TEXT_MODE_SPAN_REGEX.replace(eq) { match ->
            val idx = protectedSpans.size
            protectedSpans.add(match.value)
            "\uE100$idx\uE101"
        }

        // Parenthesized division -> \frac{num}{den}, e.g., (11,310 \text{ kg})/(12.566 \text{ m}^3) -> \frac{...}{...}
        eq = PAREN_FRAC_REGEX.replace(eq) { m ->
            val num = m.groupValues[1].trim()
            val den = m.groupValues[2].trim()
            if (isUnitFraction("$num/$den")) m.value else """\frac{$num}{$den}"""
        }

        // Pure symbolic single-letter/short variable ratios like m/V -> \frac{m}{V}, skipping SI units
        eq = SIMPLE_VAR_FRAC_REGEX.replace(eq) { m ->
            val token = "${m.groupValues[1]}/${m.groupValues[2]}"
            if (isUnitFraction(token) || m.groupValues[1].length > 2 && m.groupValues[2].length > 2) {
                m.value
            } else {
                """\frac{${m.groupValues[1]}}{${m.groupValues[2]}}"""
            }
        }

        // Numeric division in an assignment (like = 900.05/1000 or = 2/0.5)
        eq = NUM_FRAC_REGEX.replace(eq) { m ->
            """\frac{${m.groupValues[1]}}{${m.groupValues[2]}}"""
        }

        // Restore protected text-mode spans
        if (protectedSpans.isNotEmpty()) {
            eq = Regex("""\uE100(\d+)\uE101""").replace(eq) { m ->
                val idx = m.groupValues[1].toIntOrNull()
                if (idx != null && idx in protectedSpans.indices) protectedSpans[idx] else m.value
            }
        }

        return eq
    }

    private fun isUnitFraction(raw: String): Boolean {
        val compact = raw.replace(" ", "")
        return KNOWN_SLASH_UNITS.any { compact.equals(it, ignoreCase = false) || compact.startsWith("$it^") }
    }

    private fun inferFinalAnswerFromSteps(steps: List<ParsedSolutionStep>): String? {
        val lastEq = steps.asReversed()
            .flatMap { it.blocks.asReversed() }
            .filterIsInstance<SolutionContentBlock.Equation>()
            .firstOrNull { it.latex.contains("=") }
            ?.latex
            ?: return null

        val parts = lastEq.split("=").map { it.trim() }.filter { it.isNotEmpty() }
        return if (parts.size >= 2) {
            "${parts.first()} = ${parts.last()}"
        } else {
            lastEq
        }
    }

    private fun stripMathDelimitersLocal(trimmed: String): String = trimmed
        .removePrefix("$$").removeSuffix("$$")
        .removePrefix("$").removeSuffix("$")
        .removePrefix("\\[").removeSuffix("\\]")
        .removePrefix("\\(").removeSuffix("\\)")
        .trim()
}
