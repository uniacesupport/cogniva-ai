package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.example.ui.theme.StixTwoMathFontFamily

private val LATEX_SYMBOLS = listOf(
    "\\Longrightarrow" to "⟹",
    "\\longrightarrow" to "→",
    "\\Longleftrightarrow" to "⟺",
    "\\longleftrightarrow" to "↔",
    "\\Rightarrow" to "⟹",
    "\\rightarrow" to "→",
    "\\leftrightarrow" to "↔",
    "\\to" to "→",
    "\\theta" to "θ",
    "\\Theta" to "Θ",
    "\\alpha" to "α",
    "\\beta" to "β",
    "\\gamma" to "γ",
    "\\delta" to "δ",
    "\\Delta" to "Δ",
    "\\epsilon" to "ε",
    "\\varepsilon" to "ε",
    "\\sigma" to "σ",
    "\\Sigma" to "Σ",
    "\\omega" to "ω",
    "\\Omega" to "Ω",
    "\\lambda" to "λ",
    "\\mu" to "μ",
    "\\phi" to "φ",
    "\\varphi" to "φ",
    "\\Phi" to "Φ",
    "\\pi" to "π",
    "\\tau" to "τ",
    "\\rho" to "ρ",
    "\\eta" to "η",
    "\\cdot" to "·",
    "\\times" to "×",
    "\\div" to "÷",
    "\\pm" to "±",
    "\\mp" to "∓",
    "\\leq" to "≤",
    "\\le" to "≤",
    "\\geq" to "≥",
    "\\ge" to "≥",
    "\\neq" to "≠",
    "\\ne" to "≠",
    "\\approx" to "≈",
    "\\equiv" to "≡",
    "\\propto" to "∝",
    "\\infty" to "∞",
    "\\sqrt" to "√",
    "\\sum" to "Σ",
    "\\int" to "∫",
    "\\partial" to "∂",
    "\\nabla" to "∇",
    "\\perp" to "⊥",
    "\\parallel" to "∥",
    "\\angle" to "∠",
    "\\degree" to "°",
    "\\circ" to "°",
    "\\sin" to "sin",
    "\\cos" to "cos",
    "\\tan" to "tan",
    "\\sec" to "sec",
    "\\csc" to "csc",
    "\\cot" to "cot",
    "\\log" to "log",
    "\\ln" to "ln",
    "\\exp" to "exp",
    "\\lim" to "lim"
)

private val GREEK_WORDS_TO_SYMBOLS = mapOf(
    "theta" to "θ",
    "alpha" to "α",
    "beta" to "β",
    "gamma" to "γ",
    "delta" to "δ",
    "omega" to "ω",
    "lambda" to "λ",
    "sigma" to "σ",
    "phi" to "φ",
    "tau" to "τ",
    "rho" to "ρ",
    "epsilon" to "ε"
)

private val GREEK_WORD_REGEX = Regex(
    """\b(theta|alpha|beta|gamma|delta|omega|lambda|sigma|phi|tau|rho|epsilon)\b""",
    RegexOption.IGNORE_CASE
)
private val MATH_PI_WORD_REGEX = Regex("""(?<=[\d(\s=+\-*/·×])\bpi\b|\bpi\b(?=[\s)=+\-*/·×^])""")
private val FRAC_REGEX = Regex("""\\[dt]?frac\{([^{}]+)\}\{([^{}]+)\}""")
private val TEXT_MACRO_REGEX = Regex("""\\(?:text|mathrm|mathbf)\{([^{}]+)\}""")
private val VEC_MACRO_REGEX = Regex("""\\(?:vec|overrightarrow)\{([^{}]+)\}""")
private val HAT_MACRO_REGEX = Regex("""\\hat\{\\?(imath|jmath|[a-zA-Z])\}""")
private val BAR_MACRO_REGEX = Regex("""\\(?:bar|overline)\{([^{}]+)\}""")

private val SUBSCRIPT_BASELINE = BaselineShift(-0.16f)
private val SUPERSCRIPT_BASELINE = BaselineShift(0.28f)

/**
 * Formats academic prose and inline mathematical notation (subscripts like F_1, superscripts like x^2 or 120°,
 * inline LaTeX symbols, Greek parameters, and math variable emphasis) into crisp STIX typography with
 * uniform paragraph line spacing.
 */
fun formatAcademicMathText(raw: String): AnnotatedString {
    if (raw.isEmpty()) return AnnotatedString("")

    var normalized = raw
        .replace("\\(", "")
        .replace("\\)", "")
        .replace("\\[", "")
        .replace("\\]", "")
        .replace("$$", "")

    // Strip paired inline $...$ fences while keeping literal currency numbers like $50 untouched
    normalized = stripInlineDollarFences(normalized)

    normalized = TEXT_MACRO_REGEX.replace(normalized) { it.groupValues[1] }
    normalized = VEC_MACRO_REGEX.replace(normalized) { "${it.groupValues[1]}\u20D7" }
    normalized = HAT_MACRO_REGEX.replace(normalized) { m ->
        when (m.groupValues[1]) {
            "imath", "i" -> "î"
            "jmath", "j" -> "ĵ"
            else -> "${m.groupValues[1]}\u0302"
        }
    }
    normalized = BAR_MACRO_REGEX.replace(normalized) { "${it.groupValues[1]}\u0304" }
    normalized = FRAC_REGEX.replace(normalized) { m ->
        "(${m.groupValues[1]})/(${m.groupValues[2]})"
    }
    for ((cmd, sym) in LATEX_SYMBOLS) {
        normalized = normalized.replace(cmd, sym)
    }
    normalized = normalized
        .replace("^\\circ", "°")
        .replace("^o", "°")

    // Normalize common unprefixed Greek variable words (e.g., cos(theta) -> cos(θ))
    normalized = GREEK_WORD_REGEX.replace(normalized) { m ->
        val key = m.groupValues[1].lowercase()
        GREEK_WORDS_TO_SYMBOLS[key] ?: m.value
    }
    normalized = MATH_PI_WORD_REGEX.replace(normalized) { "π" }

    return buildAnnotatedString {
        var i = 0
        val len = normalized.length

        while (i < len) {
            // **bold** emphasis
            if (normalized.startsWith("**", i)) {
                val close = normalized.indexOf("**", i + 2)
                if (close > i + 2 && close - i < 180) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        appendMathRun(normalized.substring(i + 2, close))
                    }
                    i = close + 2
                    continue
                }
            }

            // Variable with subscript/superscript: e.g., F_1, F_{net}, x^2, 10^{-3}
            val nextChar = normalized.getOrNull(i + 1)
            val curr = normalized[i]
            if ((curr.isLetterOrDigit() || curr == ')' || curr == ']') && (nextChar == '_' || nextChar == '^')) {
                val baseStart = i
                var j = i
                while (j < len && (normalized[j].isLetterOrDigit() || normalized[j] == ')' || normalized[j] == ']')) {
                    j++
                }
                val base = normalized.substring(baseStart, j)
                val op = normalized.getOrNull(j)
                if (op == '_' || op == '^') {
                    val isSub = op == '_'
                    val argStart = j + 1
                    val (argText, nextIndex) = readScriptArgument(normalized, argStart)
                    if (argText.isNotEmpty()) {
                        if (base.length <= 2 && base.all { it.isLetter() }) {
                            withStyle(
                                SpanStyle(
                                    fontFamily = StixTwoMathFontFamily,
                                    fontStyle = FontStyle.Italic
                                )
                            ) {
                                append(base)
                            }
                        } else {
                            append(base)
                        }
                        if (!isSub && (argText == "°" || argText == "o")) {
                            append("°")
                        } else {
                            withStyle(
                                SpanStyle(
                                    fontSize = 0.68.em,
                                    baselineShift = if (isSub) SUBSCRIPT_BASELINE else SUPERSCRIPT_BASELINE,
                                    fontFamily = StixTwoMathFontFamily
                                )
                            ) {
                                append(argText)
                            }
                        }
                        i = nextIndex
                        continue
                    }
                }
            }

            // Standalone single-letter math variables in equations or after variable-introducing words
            if (curr.isLetter() && isStandaloneMathVariable(normalized, i)) {
                withStyle(
                    SpanStyle(
                        fontFamily = StixTwoMathFontFamily,
                        fontStyle = FontStyle.Italic
                    )
                ) {
                    append(curr)
                }
                i++
                continue
            }

            append(curr)
            i++
        }
    }
}

private fun stripInlineDollarFences(text: String): String {
    if (!text.contains('$')) return text
    val out = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        if (text[i] == '$' && (i == 0 || text[i - 1] != '\\') && !isCurrencyToken(text, i)) {
            val close = findClosingDollar(text, i + 1)
            if (close > i + 1) {
                out.append(text, i + 1, close)
                i = close + 1
                continue
            }
        }
        out.append(text[i])
        i++
    }
    return out.toString()
}

private fun AnnotatedString.Builder.appendMathRun(text: String) {
    append(formatAcademicMathText(text))
}

private fun readScriptArgument(text: String, startIndex: Int): Pair<String, Int> {
    if (startIndex >= text.length) return "" to startIndex
    return if (text[startIndex] == '{') {
        val close = text.indexOf('}', startIndex + 1)
        if (close > startIndex + 1) {
            text.substring(startIndex + 1, close) to (close + 1)
        } else {
            "" to startIndex
        }
    } else {
        var end = startIndex
        while (end < text.length && (text[end].isLetterOrDigit() || text[end] == '′' || text[end] == '\'')) {
            end++
        }
        if (end == startIndex && text[startIndex] == '°') {
            "°" to (startIndex + 1)
        } else {
            text.substring(startIndex, end) to end
        }
    }
}

private fun isStandaloneMathVariable(text: String, index: Int): Boolean {
    val ch = text[index]
    if (ch !in 'A'..'Z' && ch !in 'a'..'z') return false
    val prev = text.getOrNull(index - 1)
    val next = text.getOrNull(index + 1)
    if (prev != null && prev.isLetterOrDigit()) return false
    if (next != null && next.isLetterOrDigit()) return false

    val mathOps = setOf('=', '+', '-', '−', '×', '÷', '·', '⊥', '∠', '<', '>', '≤', '≥', '≠', '^', '/')
    val leftWindow = text.substring((index - 2).coerceAtLeast(0), index)
    val rightWindow = text.substring((index + 1).coerceAtMost(text.length), (index + 3).coerceAtMost(text.length))
    if (leftWindow.any { it in mathOps } || rightWindow.any { it in mathOps }) return true

    // Unit vectors i, j, k appearing right after closing parenthesis or space in vector expressions
    if ((ch == 'i' || ch == 'j' || ch == 'k') && (prev == ')' || (prev == ' ' && text.getOrNull(index - 2) == ')'))) {
        return true
    }

    // Stylize common named math/physics symbols like F, R, P, Q, x, y, u, θ when not "a" or "I"
    if (ch == 'a' || ch == 'A' || ch == 'I') return false
    val beforePhrase = text.substring((index - 14).coerceAtLeast(0), index).lowercase()
    return beforePhrase.endsWith("force ") ||
        beforePhrase.endsWith("vector ") ||
        beforePhrase.endsWith("let ") ||
        beforePhrase.endsWith("variable ") ||
        beforePhrase.endsWith("magnitude of ") ||
        beforePhrase.endsWith("direction of ")
}

@Composable
fun MathFormattedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onTextLayout: (TextLayoutResult) -> Unit = {}
) {
    // Bounded single-block previews (such as collapsed headers and formula chips) stay strictly native Text
    // so maxLines, TextOverflow.Ellipsis, and onTextLayout remain deterministic.
    if (maxLines != Int.MAX_VALUE) {
        val formatted = remember(text) { formatAcademicMathText(text) }
        Text(
            text = formatted,
            modifier = modifier,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = onTextLayout
        )
        return
    }

    val segments = remember(text) { splitMathSegments(text) }
    val hasDisplayMath = segments.any { it is MathSegment.DisplayMath }

    if (!hasDisplayMath) {
        val formatted = remember(text) { formatAcademicMathText(text) }
        Text(
            text = formatted,
            modifier = modifier,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = onTextLayout
        )
    } else {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            segments.forEach { segment ->
                when (segment) {
                    is MathSegment.Prose -> {
                        val formatted = remember(segment.text) { formatAcademicMathText(segment.text) }
                        Text(
                            text = formatted,
                            style = style,
                            color = color
                        )
                    }
                    is MathSegment.DisplayMath -> {
                        KatexEquationView(
                            latex = segment.latex,
                            style = style,
                            color = color
                        )
                    }
                }
            }
        }
    }
}
