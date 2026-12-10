package com.example.ui.components

sealed interface MathSegment {
    data class Prose(val text: String) : MathSegment
    data class DisplayMath(val latex: String) : MathSegment
}

private val STRUCTURAL_LATEX_REGEX = Regex(
    """\\(?:[dt]?frac|sqrt|int|iint|iiint|oint|sum|prod|lim|begin|binom|vec|overrightarrow|hat|bar|overline|underline|dot|ddot|xrightarrow|rightleftharpoons|ce|matrix|pmatrix|bmatrix|cases)\b"""
)

private val DISPLAY_BLOCK_REGEX = Regex(
    """\$\$([\s\S]+?)\$\$|\\\[([\s\S]+?)\\\]"""
)

/**
 * Splits academic prose and LaTeX content dynamically into:
 * - [MathSegment.Prose] rendered by native Compose Text with calibrated STIX typography
 * - [MathSegment.DisplayMath] rendered by the bundled offline KaTeX engine
 */
fun splitMathSegments(raw: String): List<MathSegment> {
    if (raw.isBlank()) return emptyList()

    val rawSegments = mutableListOf<MathSegment>()
    var cursor = 0

    for (match in DISPLAY_BLOCK_REGEX.findAll(raw)) {
        if (match.range.first > cursor) {
            appendProseOrStructuralInline(raw.substring(cursor, match.range.first), rawSegments)
        }
        val latex = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
        if (latex.isNotEmpty()) {
            rawSegments.add(MathSegment.DisplayMath(latex))
        }
        cursor = match.range.last + 1
    }

    if (cursor < raw.length) {
        appendProseOrStructuralInline(raw.substring(cursor), rawSegments)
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

private fun appendProseOrStructuralInline(chunk: String, out: MutableList<MathSegment>) {
    if (chunk.isEmpty()) return

    var cursor = 0
    var i = 0
    val len = chunk.length

    while (i < len) {
        // Check \( ... \)
        if (chunk.startsWith("\\(", i)) {
            val close = chunk.indexOf("\\)", i + 2)
            if (close > i + 2) {
                val inner = chunk.substring(i + 2, close).trim()
                if (STRUCTURAL_LATEX_REGEX.containsMatchIn(inner)) {
                    if (i > cursor) {
                        appendLineAwareProse(chunk.substring(cursor, i), out)
                    }
                    out.add(MathSegment.DisplayMath(inner))
                    cursor = close + 2
                }
                i = close + 2
                continue
            }
        }

        // Check unescaped $ ... $ while ignoring currency tokens like $50 or $12.99
        if (chunk[i] == '$' && (i == 0 || chunk[i - 1] != '\\')) {
            if (isCurrencyToken(chunk, i)) {
                i++
                continue
            }
            val close = findClosingDollar(chunk, i + 1)
            if (close > i + 1) {
                val inner = chunk.substring(i + 1, close).trim()
                if (STRUCTURAL_LATEX_REGEX.containsMatchIn(inner)) {
                    if (i > cursor) {
                        appendLineAwareProse(chunk.substring(cursor, i), out)
                    }
                    out.add(MathSegment.DisplayMath(inner))
                    cursor = close + 1
                }
                i = close + 1
                continue
            }
        }
        i++
    }

    if (cursor < chunk.length) {
        appendLineAwareProse(chunk.substring(cursor), out)
    }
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
        if (trimmed.isNotEmpty() && isStandaloneStructuralMathLine(trimmed)) {
            if (proseBuf.isNotEmpty()) {
                out.add(MathSegment.Prose(proseBuf.toString()))
                proseBuf.clear()
            }
            val cleanedLatex = trimmed
                .removePrefix("$$").removeSuffix("$$")
                .removePrefix("$").removeSuffix("$")
                .removePrefix("\\[").removeSuffix("\\]")
                .removePrefix("\\(").removeSuffix("\\)")
                .trim()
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

private fun isStandaloneStructuralMathLine(line: String): Boolean {
    if (!STRUCTURAL_LATEX_REGEX.containsMatchIn(line)) return false
    val proseWordCount = line
        .replace(Regex("""\\[a-zA-Z]+"""), " ")
        .split(Regex("""\s+"""))
        .count { token -> token.length >= 4 && token.all { it.isLetter() } }
    return proseWordCount <= 2
}
