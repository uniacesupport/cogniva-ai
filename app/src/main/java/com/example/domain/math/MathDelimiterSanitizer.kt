package com.example.domain.math

/**
 * Pure-Kotlin sanitizer that repairs malformed display-math delimiters produced by LLMs
 * (e.g., `$$p(t) = v(t)i(t)$|`, unclosed `$$` before a Markdown table/heading, stray trailing `|`,
 * or triple-dollar endings) so neither KaTeX nor TTS ever swallows downstream prose/tables.
 */
object MathDelimiterSanitizer {

    private val TABLE_SEPARATOR_REGEX = Regex(
        """^\s*(?:\|\s*)*(?:\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?(?:\s*\|)*\s*$"""
    )
    private val HEADING_REGEX = Regex("""^\s{0,3}#{1,6}\s+\S""")
    private val DIVIDER_REGEX = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")
    private val BEGIN_ENV_REGEX = Regex("""\\begin\{([^}]+)\}""")
    private val END_ENV_REGEX = Regex("""\\end\{([^}]+)\}""")
    private val GLUED_TABLE_AFTER_DISPLAY_MATH_REGEX = Regex(
        """^(\$\$(?!\s*$)(.+?)\${'$'}{1,3})\s*(\|.*)$"""
    )

    /**
     * Normalizes malformed `$$...$$` boundaries line-by-line before Markdown, math-segment,
     * revealed-step, or TTS parsing runs.
     */
    fun normalizeDisplayMathDelimiters(raw: String): String {
        if (raw.isEmpty() || (!raw.contains("$$") && !raw.contains("\\["))) return raw

        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val lines = normalized.split('\n')
        val out = ArrayList<String>(lines.size + 4)

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            // Case 1: Line starts with $$
            if (trimmed.startsWith("$$")) {
                // 1a: Well-formed single-line $$...$$ (with optional stray trailing '|' or extra '$')
                val singleLineRepaired = tryRepairSingleLineDoubleDollar(trimmed)
                if (singleLineRepaired != null) {
                    val (eqLine, trailingTablePart) = singleLineRepaired
                    out.add(eqLine)
                    if (!trailingTablePart.isNullOrBlank()) {
                        out.add("")
                        out.add(trailingTablePart)
                    } else if (nextNonBlankIsTable(lines, i + 1) && i + 1 < lines.size && lines[i + 1].isNotBlank()) {
                        out.add("")
                    }
                    i++
                    continue
                }

                // 1b: Multi-line $$ block with strict structural safety boundaries
                val mathLines = mutableListOf<String>()
                var envDepth = 0
                val firstRest = trimmed.removePrefix("$$").trim()
                if (firstRest.isNotEmpty()) {
                    mathLines.add(firstRest)
                    envDepth += countEnvDelta(firstRest)
                }

                // If the opening line has no \begin{...} and immediately precedes a blank line,
                // table, heading, or divider, close it right here if it looks self-contained.
                val nextLine = lines.getOrNull(i + 1)
                if (firstRest.isNotEmpty() && envDepth <= 0 && (nextLine == null || isImmediateStopAfterSingleLine(nextLine, lines, i + 1))) {
                    val cleaned = stripTrailingMalformedClose(firstRest)
                    if (cleaned.isNotEmpty()) {
                        out.add("$$" + cleaned + "$$")
                        if (nextLine != null && nextLine.isNotBlank() && isTableStart(lines, i + 1)) {
                            out.add("")
                        }
                    }
                    i++
                    continue
                }

                var j = i + 1
                var foundExplicitClose = false
                while (j < lines.size) {
                    val cur = lines[j]
                    val curTrimmed = cur.trim()

                    // Explicit closing $$ on this line (allowing stray trailing | or extra $)
                    if (curTrimmed == "$$" || curTrimmed == "$$|" || (curTrimmed.endsWith("$$") && !curTrimmed.startsWith("$$")) || curTrimmed.endsWith("$$|")) {
                        val lastBody = curTrimmed
                            .removeSuffix("|")
                            .trimEnd()
                            .let { if (it.endsWith("$$")) it.dropLast(2).trimEnd() else it }
                        if (lastBody.isNotEmpty()) {
                            mathLines.add(lastBody)
                            envDepth += countEnvDelta(lastBody)
                        }
                        foundExplicitClose = true
                        j++
                        break
                    }

                    // Safety boundary: never swallow Markdown tables, headings, or dividers
                    if (envDepth <= 0 && isHardMarkdownBoundary(lines, j)) {
                        break
                    }

                    // Blank line outside an open LaTeX environment: stop unless a closing $$ appears
                    // before the next hard Markdown boundary.
                    if (envDepth <= 0 && curTrimmed.isEmpty() && !hasClosingDoubleDollarBeforeBoundary(lines, j + 1)) {
                        break
                    }

                    mathLines.add(cur)
                    envDepth += countEnvDelta(cur)
                    j++
                }

                if (foundExplicitClose) {
                    out.add("$$")
                    out.addAll(mathLines)
                    out.add("$$")
                    if (j < lines.size && lines[j].isNotBlank() && isTableStart(lines, j)) {
                        out.add("")
                    }
                    i = j
                } else {
                    // Unclosed $$ hit a boundary or EOF — close it cleanly without swallowing prose/tables
                    val repairedLines = mathLines.toMutableList()
                    while (repairedLines.isNotEmpty() && repairedLines.last().isBlank()) {
                        repairedLines.removeAt(repairedLines.lastIndex)
                    }
                    if (repairedLines.isNotEmpty()) {
                        val lastIdx = repairedLines.lastIndex
                        repairedLines[lastIdx] = stripTrailingMalformedClose(repairedLines[lastIdx])
                        if (repairedLines[lastIdx].isBlank()) {
                            repairedLines.removeAt(lastIdx)
                        }
                    }
                    if (repairedLines.size == 1) {
                        out.add("$$" + repairedLines[0].trim() + "$$")
                    } else if (repairedLines.isNotEmpty()) {
                        out.add("$$")
                        out.addAll(repairedLines)
                        out.add("$$")
                    }
                    if (j < lines.size && lines[j].isNotBlank() && isTableStart(lines, j)) {
                        out.add("")
                    }
                    i = j
                }
                continue
            }

            out.add(line)
            i++
        }

        return out.joinToString("\n")
    }

    /**
     * Cleans a single standalone display-math equation string before sending it to KaTeX.
     * Preserves valid escaped currency (`\$`) and matched absolute-value bars (`|x|`).
     */
    fun sanitizeDisplayLatex(rawLatex: String): String {
        var s = rawLatex.trim()
        if (s.isEmpty()) return s

        // Drop accidental Markdown table tail if a malformed string reached this helper directly
        val tableIdx = findEmbeddedMarkdownTableStart(s)
        if (tableIdx >= 0) {
            s = s.substring(0, tableIdx).trim()
        }

        // Strip outer math delimiters if leaked
        if (s.startsWith("$$") && s.endsWith("$$") && s.length > 4) {
            s = s.substring(2, s.length - 2).trim()
        } else if (s.startsWith("\\[") && s.endsWith("\\]") && s.length > 4) {
            s = s.substring(2, s.length - 2).trim()
        } else if (s.startsWith("$$")) {
            s = s.removePrefix("$$").trim()
        }

        // Strip trailing stray '$|' or '$$|' or unescaped trailing '$'
        s = stripTrailingMalformedClose(s)
        return s.trim()
    }

    fun isMarkdownTableSeparator(line: String): Boolean =
        TABLE_SEPARATOR_REGEX.matches(line)

    /**
     * Strips one or more accidental leading/trailing unescaped Markdown table pipes (`|`, `||`, `| |`)
     * while preserving escaped pipes (`\|`).
     */
    fun stripOuterTablePipes(rowLine: String): String {
        var s = rowLine.trim()
        while (s.startsWith("|")) {
            s = s.substring(1).trimStart()
        }
        while (s.endsWith("|") && !isEscapedCharAt(s, s.lastIndex)) {
            s = s.substring(0, s.lastIndex).trimEnd()
        }
        return s
    }

    private fun isEscapedCharAt(text: String, index: Int): Boolean {
        var backslashes = 0
        var k = index - 1
        while (k >= 0 && text[k] == '\\') {
            backslashes++
            k--
        }
        return backslashes % 2 == 1
    }

    fun isHardMarkdownBoundary(lines: List<String>, index: Int): Boolean {
        if (index !in lines.indices) return true
        val trimmed = lines[index].trim()
        if (trimmed.isEmpty()) return false
        return HEADING_REGEX.matches(trimmed) ||
            DIVIDER_REGEX.matches(trimmed) ||
            TABLE_SEPARATOR_REGEX.matches(trimmed) ||
            isTableStart(lines, index)
    }

    private fun isTableStart(lines: List<String>, index: Int): Boolean {
        if (index !in lines.indices) return false
        val trimmed = lines[index].trim()
        if (TABLE_SEPARATOR_REGEX.matches(trimmed)) return true
        return trimmed.contains('|') &&
            index + 1 < lines.size &&
            TABLE_SEPARATOR_REGEX.matches(lines[index + 1])
    }

    private fun nextNonBlankIsTable(lines: List<String>, startIndex: Int): Boolean {
        var k = startIndex
        while (k < lines.size && lines[k].isBlank()) k++
        return k < lines.size && isTableStart(lines, k)
    }

    private fun isImmediateStopAfterSingleLine(nextLine: String, lines: List<String>, nextIndex: Int): Boolean {
        val trimmed = nextLine.trim()
        if (trimmed.isEmpty()) {
            return !hasClosingDoubleDollarBeforeBoundary(lines, nextIndex + 1)
        }
        return isHardMarkdownBoundary(lines, nextIndex)
    }

    private fun hasClosingDoubleDollarBeforeBoundary(lines: List<String>, startIndex: Int): Boolean {
        var k = startIndex
        var seenLines = 0
        while (k < lines.size && seenLines < 24) {
            val trimmed = lines[k].trim()
            if (trimmed.isEmpty()) {
                k++
                continue
            }
            if (trimmed == "$$" || trimmed == "$$|" || trimmed.endsWith("$$") || trimmed.endsWith("$$|")) {
                return true
            }
            if (isHardMarkdownBoundary(lines, k)) {
                return false
            }
            k++
            seenLines++
        }
        return false
    }

    private fun tryRepairSingleLineDoubleDollar(trimmed: String): Pair<String, String?>? {
        if (!trimmed.startsWith("$$") || trimmed == "$$") return null

        // Well-formed $$...$$ (allowing extra '$' like $$$ or trailing stray '|')
        val cleanEndNoPipe = trimmed.trimEnd()
        if (cleanEndNoPipe.endsWith("$$") && cleanEndNoPipe.length > 4) {
            val inner = cleanEndNoPipe.drop(2).dropLast(2).trimEnd('$').trim()
            return if (inner.isNotEmpty()) ("$$" + inner + "$$") to null else null
        }
        if (cleanEndNoPipe.endsWith("$$|") && cleanEndNoPipe.length > 5) {
            val inner = cleanEndNoPipe.drop(2).dropLast(3).trimEnd('$').trim()
            return if (inner.isNotEmpty()) ("$$" + inner + "$$") to null else null
        }

        // Glued equation + Markdown table on the exact same line: $$eq$| Col | Col |
        GLUED_TABLE_AFTER_DISPLAY_MATH_REGEX.matchEntire(cleanEndNoPipe)?.let { match ->
            val rawInner = match.groupValues[2].trim()
            val tail = match.groupValues[3].trim()
            // Verify tail is either a stray solitary '|' or actual pipe-separated table cells
            val innerClean = stripTrailingMalformedClose(rawInner)
            if (innerClean.isNotEmpty() && !hasUnbalancedUnescapedDollar(innerClean)) {
                return if (tail == "|") {
                    ("$$" + innerClean + "$$") to null
                } else if (tail.count { it == '|' } >= 2) {
                    ("$$" + innerClean + "$$") to tail
                } else {
                    null
                }
            }
        }

        // Classic typo: $$p(t) = v(t)i(t)$ (opened with $$, closed with single $)
        if (cleanEndNoPipe.endsWith("$") && !cleanEndNoPipe.endsWith("\\$") && cleanEndNoPipe.length > 3) {
            val inner = cleanEndNoPipe.drop(2).dropLast(1).trim()
            if (inner.isNotEmpty() && !hasUnbalancedUnescapedDollar(inner)) {
                return ("$$" + inner + "$$") to null
            }
        }

        return null
    }

    private fun stripTrailingMalformedClose(input: String): String {
        var s = input.trim()
        var changed = true
        while (changed && s.isNotEmpty()) {
            changed = false
            // Strip trailing '$|' or '$$|'
            if (s.endsWith("$|") && (s.length < 3 || s[s.length - 3] != '\\')) {
                s = s.dropLast(2).trimEnd()
                changed = true
                continue
            }
            // Strip trailing unescaped '$'
            if (s.endsWith("$") && (s.length < 2 || s[s.length - 2] != '\\')) {
                s = s.dropLast(1).trimEnd()
                changed = true
                continue
            }
            // Strip trailing unmatched single '|' (never touch \left|, \right|, \vert, or matched |x|)
            if (s.endsWith("|") &&
                !s.endsWith("\\|") &&
                !s.endsWith("\\right|") &&
                !s.endsWith("\\left|") &&
                hasOddUnescapedPipes(s)
            ) {
                s = s.dropLast(1).trimEnd()
                changed = true
            }
        }
        return s
    }

    private fun hasUnbalancedUnescapedDollar(text: String): Boolean {
        var count = 0
        for (idx in text.indices) {
            if (text[idx] == '$' && (idx == 0 || text[idx - 1] != '\\')) {
                count++
            }
        }
        return count % 2 != 0
    }

    private fun hasOddUnescapedPipes(text: String): Boolean {
        var count = 0
        for (idx in text.indices) {
            if (text[idx] == '|' && (idx == 0 || text[idx - 1] != '\\')) {
                count++
            }
        }
        return count % 2 != 0
    }

    private fun countEnvDelta(line: String): Int =
        BEGIN_ENV_REGEX.findAll(line).count() - END_ENV_REGEX.findAll(line).count()

    private fun findEmbeddedMarkdownTableStart(text: String): Int {
        if (!text.contains('\n') || !text.contains('|')) return -1
        val lines = text.split('\n')
        var offset = 0
        for (idx in lines.indices) {
            if (isTableStart(lines, idx)) {
                return offset
            }
            offset += lines[idx].length + 1
        }
        return -1
    }
}
