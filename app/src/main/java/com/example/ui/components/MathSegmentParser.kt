package com.example.ui.components

sealed interface MathSegment {
    data class Prose(val text: String) : MathSegment
    data class DisplayMath(val latex: String) : MathSegment
}

private val STRUCTURAL_LATEX_REGEX = Regex(
    """\\(?:[dt]?frac|sqrt|int|iint|iiint|oint|sum|prod|lim|begin|binom|xrightarrow|rightleftharpoons|ce|matrix|pmatrix|bmatrix|cases)\b"""
)

private val DISPLAY_BLOCK_REGEX = Regex(
    """\$\$([\s\S]+?)\$\$|\\\[([\s\S]+?)\\\]"""
)

/**
 * Returns true when [raw] contains structural or display LaTeX that should be routed
 * dynamically to the offline KaTeX renderer.
 */
fun hasDisplayMath(raw: String): Boolean =
    splitMathSegments(raw).any { it is MathSegment.DisplayMath }

/**
 * Splits academic prose and LaTeX content dynamically into:
 * - [MathSegment.Prose] rendered inline by native Compose Text with unified STIX math runs
 * - [MathSegment.DisplayMath] rendered by the bundled offline KaTeX engine for block equations
 */
fun splitMathSegments(raw: String): List<MathSegment> {
    if (raw.isBlank()) return emptyList()

    val rawSegments = mutableListOf<MathSegment>()
    var cursor = 0

    for (match in DISPLAY_BLOCK_REGEX.findAll(raw)) {
        if (match.range.first > cursor) {
            appendLineAwareProse(raw.substring(cursor, match.range.first), rawSegments)
        }
        val latex = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
        if (latex.isNotEmpty()) {
            rawSegments.add(MathSegment.DisplayMath(latex))
        }
        cursor = match.range.last + 1
    }

    if (cursor < raw.length) {
        appendLineAwareProse(raw.substring(cursor), rawSegments)
    }

    // Merge consecutive prose chunks cleanly
    val merged = mutableListOf<MathSegment>()
    for (seg in rawSegments) {
        when (seg) {
            is MathSegment.DisplayMath -> merged.add(seg)
            is MathSegment.Prose -> {
                val cleaned = seg.text.trim('\n')
                if (cleaned.isNotBlank()) {
                    val prev = merged.lastOrNull()
                    if (prev is MathSegment.Prose) {
                        merged[merged.lastIndex] = MathSegment.Prose("${prev.text}\n$cleaned")
                    } else {
                        merged.add(MathSegment.Prose(cleaned))
                    }
                }
            }
        }
    }
    return merged
}

internal fun isCurrencyToken(text: String, dollarIndex: Int): Boolean {
    val next = text.getOrNull(dollarIndex + 1) ?: return true
    if (next.isWhitespace()) return true
    if (!next.isDigit()) return false

    // Read digits/decimals immediately following '$'
    var k = dollarIndex + 1
    while (k < text.length && (text[k].isDigit() || text[k] == '.' || text[k] == ',')) {
        k++
    }
    // If followed directly by whitespace or end of string/sentence punctuation (not ^, _, +, -, =, *, /), it's currency like "$50"
    val afterNum = text.getOrNull(k)
    return afterNum == null || afterNum.isWhitespace() || afterNum in setOf('.', ',', ';', ':', '!', '?')
}

internal fun findClosingDollar(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
        val ch = text[i]
        if (ch == '\n') return -1
        if (ch == '$' && text[i - 1] != '\\') return i
        i++
    }
    return -1
}

private fun appendLineAwareProse(chunk: String, out: MutableList<MathSegment>) {
    if (chunk.isEmpty()) return
    val lines = chunk.split('\n')
    val proseBuf = StringBuilder()

    for (line in lines) {
        val trimmed = line.trim()
        val colonIdx = trimmed.indexOf(':')
        val hasLeadingLabelWithStructuralMath = colonIdx in 1..48 &&
            !trimmed.substring(0, colonIdx).contains('$') &&
            !trimmed.substring(0, colonIdx).contains('\\') &&
            isStandaloneStructuralMathLine(trimmed.substring(colonIdx + 1).trim())

        if (hasLeadingLabelWithStructuralMath) {
            val label = trimmed.substring(0, colonIdx + 1).trim()
            val mathPart = trimmed.substring(colonIdx + 1).trim()
            if (proseBuf.isNotEmpty()) proseBuf.append('\n')
            proseBuf.append(label)
            out.add(MathSegment.Prose(proseBuf.toString()))
            proseBuf.clear()

            val cleanedLatex = stripMathDelimiters(mathPart)
            if (cleanedLatex.isNotEmpty()) {
                out.add(MathSegment.DisplayMath(cleanedLatex))
            }
        } else if (trimmed.isNotEmpty() && isStandaloneStructuralMathLine(trimmed)) {
            if (proseBuf.isNotEmpty()) {
                out.add(MathSegment.Prose(proseBuf.toString()))
                proseBuf.clear()
            }
            val cleanedLatex = stripMathDelimiters(trimmed)
            if (cleanedLatex.isNotEmpty()) {
                out.add(MathSegment.DisplayMath(cleanedLatex))
            }
        } else {
            if (proseBuf.isNotEmpty()) proseBuf.append('\n')
            proseBuf.append(line)
        }
    }
    if (proseBuf.isNotEmpty()) {
        out.add(MathSegment.Prose(proseBuf.toString()))
    }
}

private fun stripMathDelimiters(trimmed: String): String = trimmed
    .removePrefix("$$").removeSuffix("$$")
    .removePrefix("$").removeSuffix("$")
    .removePrefix("\\[").removeSuffix("\\]")
    .removePrefix("\\(").removeSuffix("\\)")
    .trim()

private fun isStandaloneStructuralMathLine(line: String): Boolean {
    if (line.isEmpty() || !STRUCTURAL_LATEX_REGEX.containsMatchIn(line)) return false
    // Prevent lines with inline prose + $...$ (e.g. "Label $x$") from sending literal '$' into KaTeX
    val stripped = stripMathDelimiters(line)
    if (stripped.contains('$')) return false
    if (line.contains('$') && !(line.startsWith("$") && line.endsWith("$"))) return false
    val proseWordCount = stripped
        .replace(Regex("""\\[a-zA-Z]+"""), " ")
        .split(Regex("""\s+"""))
        .count { token -> token.length >= 4 && token.all { it.isLetter() } }
    return proseWordCount <= 2
}
