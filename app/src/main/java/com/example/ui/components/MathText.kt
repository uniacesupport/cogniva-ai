package com.example.ui.components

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

private val LATEX_SYMBOLS = listOf(
    "\\Longrightarrow" to "⟹",
    "\\longrightarrow" to "→",
    "\\Rightarrow" to "⟹",
    "\\rightarrow" to "→",
    "\\to" to "→",
    "\\theta" to "θ",
    "\\Theta" to "Θ",
    "\\alpha" to "α",
    "\\beta" to "β",
    "\\gamma" to "γ",
    "\\delta" to "δ",
    "\\Delta" to "Δ",
    "\\sigma" to "σ",
    "\\Sigma" to "Σ",
    "\\omega" to "ω",
    "\\Omega" to "Ω",
    "\\lambda" to "λ",
    "\\mu" to "μ",
    "\\phi" to "φ",
    "\\Phi" to "Φ",
    "\\pi" to "π",
    "\\tau" to "τ",
    "\\rho" to "ρ",
    "\\eta" to "η",
    "\\cdot" to "·",
    "\\times" to "×",
    "\\div" to "÷",
    "\\pm" to "±",
    "\\leq" to "≤",
    "\\le" to "≤",
    "\\geq" to "≥",
    "\\ge" to "≥",
    "\\neq" to "≠",
    "\\ne" to "≠",
    "\\approx" to "≈",
    "\\equiv" to "≡",
    "\\infty" to "∞",
    "\\sqrt" to "√",
    "\\sum" to "Σ",
    "\\int" to "∫",
    "\\partial" to "∂",
    "\\perp" to "⊥",
    "\\angle" to "∠",
    "\\degree" to "°",
    "\\circ" to "°",
    "\\sin" to "sin",
    "\\cos" to "cos",
    "\\tan" to "tan",
    "\\log" to "log",
    "\\ln" to "ln"
)

private val FRAC_REGEX = Regex("""\\frac\{([^{}]+)\}\{([^{}]+)\}""")
private val TEXT_MACRO_REGEX = Regex("""\\text\{([^{}]+)\}""")
private val BOLD_MD_REGEX = Regex("""\*\*(.+?)\*\*""")

/**
 * Formats academic prose and mathematical notation (subscripts like F_1, superscripts like x^2 or 120°,
 * common LaTeX commands, and math variable emphasis) into crisp textbook typography.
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
    normalized = normalized.replace(Regex("""\$([^$\n]+?)\$""")) { match ->
        val inner = match.groupValues[1]
        if (inner.isNotBlank() && !inner.first().isDigit()) inner
        else if (inner.any { it in listOf('=', '^', '_', '\\', '+', '-', '*', '/') }) inner
        else match.value
    }

    normalized = TEXT_MACRO_REGEX.replace(normalized) { it.groupValues[1] }
    normalized = FRAC_REGEX.replace(normalized) { m ->
        "(${m.groupValues[1]})/(${m.groupValues[2]})"
    }
    for ((cmd, sym) in LATEX_SYMBOLS) {
        normalized = normalized.replace(cmd, sym)
    }
    normalized = normalized
        .replace("^\\circ", "°")
        .replace("^o", "°")
        .replace("°", "°")

    return buildAnnotatedString {
        var i = 0
        val len = normalized.length

        while (i < len) {
            // **bold** emphasis
            if (normalized.startsWith("**", i)) {
                val close = normalized.indexOf("**", i + 2)
                if (close > i + 2 && close - i < 160) {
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
            if (curr.isLetterOrDigit() && (nextChar == '_' || nextChar == '^')) {
                val baseStart = i
                var j = i
                while (j < len && normalized[j].isLetterOrDigit()) j++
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
                                    fontFamily = FontFamily.Serif,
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
                                    fontSize = 0.72.em,
                                    baselineShift = if (isSub) BaselineShift.Subscript else BaselineShift.Superscript,
                                    fontFamily = FontFamily.Serif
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
                        fontFamily = FontFamily.Serif,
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
    // Skip English single-letter articles/pronouns unless adjacent to an equation operator
    val prev = text.getOrNull(index - 1)
    val next = text.getOrNull(index + 1)
    if (prev != null && prev.isLetterOrDigit()) return false
    if (next != null && next.isLetterOrDigit()) return false

    val mathOps = setOf('=', '+', '−', '×', '÷', '·', '⊥', '∠', '<', '>', '≤', '≥', '≠')
    val leftWindow = text.substring((index - 2).coerceAtLeast(0), index)
    val rightWindow = text.substring((index + 1).coerceAtMost(text.length), (index + 3).coerceAtMost(text.length))
    if (leftWindow.any { it in mathOps } || rightWindow.any { it in mathOps }) return true

    // Stylize common named math/physics symbols like F, R, P, Q, x, y, u, θ when not "a" or "I"
    if (ch == 'a' || ch == 'A' || ch == 'I') return false
    val beforePhrase = text.substring((index - 12).coerceAtLeast(0), index).lowercase()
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
}
