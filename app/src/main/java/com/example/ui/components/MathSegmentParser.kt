package com.example.ui.components

import com.example.domain.math.MathDelimiterSanitizer

sealed interface MathSegment {
    data class Prose(val text: String) : MathSegment
    data class DisplayMath(val latex: String) : MathSegment
}

private val STRUCTURAL_LATEX_REGEX = Regex(
    """\\(?:[dt]?frac|sqrt|int|iint|iiint|oint|sum|prod|lim|begin|binom|xrightarrow|rightleftharpoons|ce|matrix|pmatrix|bmatrix|cases)(?![A-Za-z])"""
)

private val STRONG_ELEVATE_LATEX_REGEX = Regex(
    """\\(?:[dt]?frac|int|iint|iiint|oint|sum|prod|lim|begin|binom|matrix|pmatrix|bmatrix|cases)(?![A-Za-z])"""
)

private val DISPLAY_BLOCK_REGEX = Regex(
    """\$\$([\s\S]+?)\$\$|\\\[([\s\S]+?)\\\]"""
)

private val BROKEN_TAB_LATEX_REGEX = Regex(
    """\t(?=(?:heta|au|anh?|imes|ext(?:rm|bf|sf)?|frac|ilde|riangle|herefore|op|o)(?![a-zA-Z]))"""
)

private val BROKEN_NEWLINE_MATH_TAIL_REGEX = Regex(
    """^(?:u|abla|eq|e|otin|ot|eg|atural|less|gtr|parallel)(?![a-zA-Z])"""
)

/**
 * Recovers LaTeX commands whose leading backslash was decoded as a control character
 * (e.g., `\rho` -> CR+`ho`, `\nu` -> LF+`u`, `\theta` -> TAB+`heta`, `\frac` -> FF+`rac`, `\beta` -> BS+`eta`).
 */
internal fun repairBrokenLatexControlChars(raw: String): String {
    if (raw.isEmpty()) return raw
    val hasControlChar = raw.any { it == '\r' || it == '\n' || it == '\t' || it == '\u000C' || it == '\u0008' }
    if (!hasControlChar) return raw

    // Pass 1: Normalize CRLF, then recover unambiguous control-char LaTeX prefixes (\r, \f, \b, \t)
    var pass1 = raw.replace("\r\n", "\n")
    if (pass1.contains('\r')) {
        pass1 = Regex("""\r(?=[a-zA-Z])""").replace(pass1, """\\r""")
        pass1 = pass1.replace('\r', '\n')
    }
    if (pass1.contains('\u000C')) {
        pass1 = Regex("""\u000C(?=[a-zA-Z])""").replace(pass1, """\\f""")
    }
    if (pass1.contains('\u0008')) {
        pass1 = Regex("""\u0008(?=[a-zA-Z])""").replace(pass1, """\\b""")
    }
    if (pass1.contains('\t')) {
        pass1 = BROKEN_TAB_LATEX_REGEX.replace(pass1, """\\t""")
    }

    if (!pass1.contains('\n')) return pass1

    // Pass 2: Recover '\n' inside unclosed math spans (e.g. "$\nu$" decoded as "$" + LF + "u$")
    val out = StringBuilder(pass1.length + 8)
    var inInlineDollar = false
    var inDisplayBlock = false
    var i = 0
    val len = pass1.length
    while (i < len) {
        val ch = pass1[i]
        if (pass1.startsWith("$$", i)) {
            inDisplayBlock = !inDisplayBlock
            out.append("$$")
            i += 2
            continue
        }
        if (pass1.startsWith("\\[", i) || pass1.startsWith("\\(", i)) {
            inDisplayBlock = true
            out.append(pass1[i]).append(pass1[i + 1])
            i += 2
            continue
        }
        if (pass1.startsWith("\\]", i) || pass1.startsWith("\\)", i)) {
            inDisplayBlock = false
            out.append(pass1[i]).append(pass1[i + 1])
            i += 2
            continue
        }
        if (ch == '$' && (i == 0 || pass1[i - 1] != '\\')) {
            if (!inInlineDollar) {
                val nextCh = pass1.getOrNull(i + 1)
                val isCorruptedDollarNewline = nextCh == '\n' &&
                    BROKEN_NEWLINE_MATH_TAIL_REGEX.containsMatchIn(pass1.substring((i + 2).coerceAtMost(len)))
                if (isCorruptedDollarNewline || !isCurrencyToken(pass1, i)) {
                    inInlineDollar = true
                }
            } else {
                inInlineDollar = false
            }
            out.append(ch)
            i++
            continue
        }
        if (ch == '\n') {
            val tail = pass1.substring((i + 1).coerceAtMost(len))
            val matchesLatexTail = BROKEN_NEWLINE_MATH_TAIL_REGEX.containsMatchIn(tail)
            val hasClosingDollarOnNextLine = inInlineDollar && findClosingDollar(pass1, i + 1) != -1
            if (matchesLatexTail && (hasClosingDollarOnNextLine || inDisplayBlock)) {
                out.append("""\n""")
            } else {
                inInlineDollar = false
                out.append('\n')
            }
            i++
            continue
        }
        out.append(ch)
        i++
    }
    return out.toString()
}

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
fun splitMathSegments(raw: String, elevateInlineStructuralMath: Boolean = false): List<MathSegment> {
    if (raw.isBlank()) return emptyList()
    val source = MathDelimiterSanitizer.normalizeDisplayMathDelimiters(
        repairBrokenLatexControlChars(raw)
    )

    val rawSegments = mutableListOf<MathSegment>()
    var cursor = 0

    for (match in DISPLAY_BLOCK_REGEX.findAll(source)) {
        if (match.range.first > cursor) {
            appendLineAwareProse(source.substring(cursor, match.range.first), rawSegments)
        }
        val latex = MathDelimiterSanitizer.sanitizeDisplayLatex(match.groupValues[1].ifBlank { match.groupValues[2] })
        if (latex.isNotEmpty()) {
            rawSegments.add(MathSegment.DisplayMath(latex))
        }
        cursor = match.range.last + 1
    }

    if (cursor < source.length) {
        appendLineAwareProse(source.substring(cursor), rawSegments)
    }

    val expanded = if (elevateInlineStructuralMath) {
        rawSegments.flatMap { seg ->
            if (seg is MathSegment.Prose) elevateEmbeddedStructuralInlineMath(seg.text) else listOf(seg)
        }
    } else {
        rawSegments
    }

    // Merge consecutive prose chunks cleanly
    val merged = mutableListOf<MathSegment>()
    for (seg in expanded) {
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

private fun elevateEmbeddedStructuralInlineMath(text: String): List<MathSegment> {
    if (!STRONG_ELEVATE_LATEX_REGEX.containsMatchIn(text) && !text.contains("\\sqrt")) {
        return listOf(MathSegment.Prose(text))
    }
    val out = mutableListOf<MathSegment>()
    val buf = StringBuilder()
    var i = 0
    val len = text.length

    while (i < len) {
        val openLen: Int
        val closeToken: String?
        when {
            text.startsWith("\\(", i) -> {
                openLen = 2
                closeToken = "\\)"
            }
            text[i] == '$' && (i == 0 || text[i - 1] != '\\') && !isCurrencyToken(text, i) -> {
                openLen = 1
                closeToken = "$"
            }
            else -> {
                openLen = 0
                closeToken = null
            }
        }

        if (closeToken != null) {
            val closeIdx = if (closeToken == "$") {
                findClosingDollar(text, i + openLen)
            } else {
                text.indexOf(closeToken, i + openLen)
            }
            if (closeIdx > i + openLen) {
                val inner = text.substring(i + openLen, closeIdx).trim()
                val shouldElevate = STRONG_ELEVATE_LATEX_REGEX.containsMatchIn(inner) ||
                    (inner.contains("\\sqrt") && (inner.contains("/") || inner.contains("=")))
                if (shouldElevate) {
                    val afterRaw = text.substring(closeIdx + closeToken.length).trim()
                    val tailIsPurePunctuation = afterRaw.isNotEmpty() && afterRaw.all { it in ".,;:!?)(" }
                    if (!tailIsPurePunctuation) {
                        val lead = buf.toString().trimEnd(' ', '\t')
                        if (lead.isNotBlank()) {
                            out.add(MathSegment.Prose(lead))
                        }
                        buf.setLength(0)
                        out.add(MathSegment.DisplayMath(inner))
                        i = closeIdx + closeToken.length
                        while (i < len && text[i] == ' ') i++
                        continue
                    }
                }
            }
        }
        buf.append(text[i])
        i++
    }

    val tail = buf.toString().trim()
    if (tail.isNotBlank()) {
        out.add(MathSegment.Prose(tail))
    }
    return if (out.isEmpty()) listOf(MathSegment.Prose(text)) else out
}

private val INLINE_MATH_SIGNAL_REGEX = Regex(
    """\\(?:[a-zA-Z]+)|[\^_=×÷·±≈≤≥≠→⇒∈∫∑∂√πθΩμσρτλφ°]"""
)

private val CURRENCY_PROSE_AFTER_NUMBER_REGEX = Regex(
    """^\s+(?:and|or|to|for|each|per|usd|cad|eur|gbp|dollars?|bucks|million|billion|thousand)\b""",
    RegexOption.IGNORE_CASE
)

internal fun isCurrencyToken(text: String, dollarIndex: Int): Boolean {
    val next = text.getOrNull(dollarIndex + 1) ?: return true
    if (next.isWhitespace()) return true
    if (!next.isDigit()) return false

    // Read digits/decimals immediately following '$'
    var k = dollarIndex + 1
    while (k < text.length && (text[k].isDigit() || text[k] == '.' || text[k] == ',')) {
        k++
    }
    // If followed directly by math operators or braces/parens, it's definitely math (e.g., $10^6$, $2(x+1)$)
    val afterNum = text.getOrNull(k)
    if (afterNum == null) return true
    if (afterNum !in setOf(' ', '\t', '.', ',', ';', ':', '!', '?')) {
        return false
    }

    // Check whether a matching closing '$' exists on the same line that forms a valid math expression
    // (e.g., "$680 \times 10^3\Omega$", "$1 \text{ M}\Omega = 10^6\Omega$", "$0.5 \text{ GW}$").
    val closeIdx = findClosingDollar(text, dollarIndex + 1)
    if (closeIdx <= k) return true

    val inner = text.substring(dollarIndex + 1, closeIdx)
    val tailAfterNum = text.substring(k, closeIdx)
    if (CURRENCY_PROSE_AFTER_NUMBER_REGEX.containsMatchIn(tailAfterNum) &&
        !INLINE_MATH_SIGNAL_REGEX.containsMatchIn(tailAfterNum)
    ) {
        return true
    }

    // Genuine inline math starting with a number must contain a math/LaTeX signal inside the span
    // and not look like a stray prose bridge between two currency amounts (e.g., "$50 and $30").
    val hasMathSignal = INLINE_MATH_SIGNAL_REGEX.containsMatchIn(inner)
    if (!hasMathSignal) return true

    val proseWords = tailAfterNum
        .replace(Regex("""\\[a-zA-Z]+(?:\{[^{}]*\})?"""), " ")
        .split(Regex("""\s+"""))
        .count { tok -> tok.length >= 2 && tok.all { it.isLetter() } }
    return proseWords >= 4
}

internal fun findClosingDollar(text: String, start: Int): Int {
    var i = start
    while (i < text.length) {
        val ch = text[i]
        if (ch == '\n') return -1
        if (ch == '$' && (i == 0 || text[i - 1] != '\\')) return i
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

private fun stripMathDelimiters(trimmed: String): String {
    val unwrapped = trimmed
        .removePrefix("$$").removeSuffix("$$")
        .removePrefix("\\[").removeSuffix("\\]")
        .removePrefix("\\(").removeSuffix("\\)")
        .trim()
        .let { s ->
            if (s.startsWith("$") && !s.startsWith("\\$") && s.endsWith("$") && !s.endsWith("\\$") && s.length > 2) {
                s.substring(1, s.length - 1).trim()
            } else {
                s.removePrefix("$").trim()
            }
        }
    return MathDelimiterSanitizer.sanitizeDisplayLatex(unwrapped)
}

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
