package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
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
import com.example.ui.theme.EditorialSpacing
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
    "\\nu" to "ν",
    "\\kappa" to "κ",
    "\\psi" to "ψ",
    "\\Psi" to "Ψ",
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
    "\\oint" to "∮",
    "\\iint" to "∬",
    "\\iiint" to "∭",
    "\\sum" to "Σ",
    "\\prod" to "Π",
    "\\int" to "∫",
    "\\partial" to "∂",
    "\\nabla" to "∇",
    "\\perp" to "⊥",
    "\\parallel" to "∥",
    "\\angle" to "∠",
    "\\degree" to "°",
    "\\in" to "∈",
    "\\notin" to "∉",
    "\\subset" to "⊂",
    "\\subseteq" to "⊆",
    "\\forall" to "∀",
    "\\exists" to "∃",
    "\\therefore" to "∴",
    "\\because" to "∵",
    "\\ast" to "∗",
    "\\oplus" to "⊕",
    "\\otimes" to "⊗",
    "\\circ" to "∘",
    "\\sin" to "sin",
    "\\cos" to "cos",
    "\\tan" to "tan",
    "\\sec" to "sec",
    "\\csc" to "csc",
    "\\cot" to "cot",
    "\\arcsin" to "arcsin",
    "\\arccos" to "arccos",
    "\\arctan" to "arctan",
    "\\sinh" to "sinh",
    "\\cosh" to "cosh",
    "\\tanh" to "tanh",
    "\\log" to "log",
    "\\ln" to "ln",
    "\\exp" to "exp",
    "\\lim" to "lim",
    "\\max" to "max",
    "\\min" to "min",
    "\\det" to "det"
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
private val CHEM_SUBSCRIPT_REGEX = Regex("""([A-Za-z\)])(\d+)""")

private const val UPRIGHT_START = '\uE001'
private const val UPRIGHT_END = '\uE002'
private const val BOLD_UPRIGHT_START = '\uE003'
private const val BOLD_UPRIGHT_END = '\uE004'
private const val FRAC_START = '\uE005'
private const val FRAC_MID = '\uE006'
private const val FRAC_END = '\uE007'

private val COMBINING_MARKS = setOf('\u20D7', '\u0302', '\u0304')

private val MATH_FUNCTION_NAMES = setOf(
    "sin", "cos", "tan", "csc", "sec", "cot",
    "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh",
    "log", "ln", "exp", "lim", "max", "min", "sup", "inf",
    "det", "dim", "ker", "gcd", "lcm", "mod", "arg", "deg"
)

private val MULTI_CHAR_UNITS = setOf(
    "kg", "mg", "ug", "cm", "mm", "km", "um", "nm",
    "ms", "us", "ns", "min", "hr", "hrs",
    "Hz", "kHz", "MHz", "GHz", "rad", "deg", "mol", "mmol",
    "kPa", "MPa", "GPa", "Pa", "kJ", "MJ", "kW", "MW", "GW", "TW", "mW", "uW", "μW",
    "mV", "kV", "MV", "mA", "uA", "μA", "mL", "uL", "eV", "keV", "MeV",
    "kΩ", "MΩ", "GΩ", "mΩ", "pF", "nF", "uF", "μF", "mF", "dB", "Wb",
    "atm", "bar", "cal", "kcal", "mph", "fps", "rpm"
)

private val SINGLE_CHAR_UNITS = setOf("m", "s", "g", "N", "J", "W", "V", "A", "K", "C", "L", "h", "F", "Ω")

private val SUBSCRIPT_BASELINE = BaselineShift(-0.18f)
private val SUPERSCRIPT_BASELINE = BaselineShift(0.30f)
private val FRAC_NUM_BASELINE = BaselineShift(0.16f)
private val FRAC_DEN_BASELINE = BaselineShift(-0.10f)
private val ITALIC_MATH_LETTER_SPACING = 0.04.em

private val NUMERIC_UNIT_BIND_REGEX = Regex(
    """(\d(?:[.,]\d+)?(?:\s*[×x·]\s*10(?:\^\{?[+\-−]?\d+\}?|[⁺⁻⁰¹²³⁴⁵⁶⁷⁸⁹]+))?)\s+(?=(?:kV/m|MV/m|mV/m|V/m|m/s²|m/s\^2|m/s|km/h|J/kg|N/m|kPa|MPa|GPa|Pa|kHz|MHz|GHz|Hz|kΩ|MΩ|GΩ|mΩ|Ω|mW|kW|MW|GW|TW|mV|kV|MV|mA|uA|μA|mL|uL|kg|mg|ug|cm|mm|km|um|nm|ms|us|ns|pF|nF|uF|μF|mF|eV|keV|MeV|mol|mmol|rad|deg|dB|Wb|atm|bar|kcal|cal|mph|fps|rpm|m|s|g|N|J|W|V|A|K|C|L|h|F)\b)"""
)

/**
 * Binds numeric values (including scientific notation like `3 × 10^-3`) to their following SI unit
 * with a non-breaking space so units never orphan onto the next line in UI rendering.
 */
internal fun bindNumericUnitsForDisplay(text: String): String {
    if (text.isEmpty() || !text.contains(' ')) return text
    return NUMERIC_UNIT_BIND_REGEX.replace(text) { m -> "${m.groupValues[1]}\u00A0" }
}

private data class InlineRun(
    val text: String,
    val isMath: Boolean,
    val isBold: Boolean
)

private val MATH_TRAILING_SUFFIXES = setOf("s", "es", "st", "nd", "rd", "th")

/**
 * Formats academic prose and inline mathematical notation (subscripts like F_1, superscripts like x^2 or 120°,
 * inline LaTeX runs in unified STIX typography, Greek parameters, chemistry notation, differentials, and
 * upright SI units) with uniform paragraph line spacing.
 */
fun formatAcademicMathText(raw: String): AnnotatedString {
    if (raw.isEmpty()) return AnnotatedString("")

    val repaired = repairBrokenLatexControlChars(raw)
    val runs = splitInlineRuns(repaired)
    return buildAnnotatedString {
        for (idx in runs.indices) {
            val run = runs[idx]
            if (run.text.isEmpty()) continue
            val normalized = normalizeAcademicChunk(run.text, inMathMode = run.isMath)
            val prevIsMath = idx > 0 && runs[idx - 1].isMath
            val bodyText = if (!run.isMath && prevIsMath && normalized.startsWith(' ')) {
                withStyle(
                    SpanStyle(
                        fontStyle = FontStyle.Normal,
                        letterSpacing = 0.14.em,
                        fontWeight = if (run.isBold) FontWeight.SemiBold else FontWeight.Normal
                    )
                ) {
                    append(' ')
                }
                normalized.substring(1)
            } else {
                normalized
            }
            if (bodyText.isEmpty()) continue
            if (run.isBold) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    appendFormattedChunk(bodyText, inMathMode = run.isMath)
                }
            } else {
                appendFormattedChunk(bodyText, inMathMode = run.isMath)
            }
        }
    }
}

private fun needsSpaceAfterMath(raw: String, nextIndex: Int): Boolean {
    var idx = nextIndex
    while (idx < raw.length && raw[idx] == '*') idx++
    val first = raw.getOrNull(idx) ?: return false
    if (!first.isLetter()) return false
    var end = idx
    while (end < raw.length && raw[end].isLetter()) end++
    val word = raw.substring(idx, end)
    return word.length >= 2 && word.lowercase() !in MATH_TRAILING_SUFFIXES
}

private fun splitInlineRuns(raw: String): List<InlineRun> {
    val runs = mutableListOf<InlineRun>()
    val proseBuf = StringBuilder()
    var i = 0
    val len = raw.length
    var inBold = false

    fun flushProse() {
        if (proseBuf.isNotEmpty()) {
            runs.add(InlineRun(proseBuf.toString(), isMath = false, isBold = inBold))
            proseBuf.clear()
        }
    }

    fun maybeAddSpaceBeforeMath(mathInner: String) {
        if (mathInner.startsWith("_") || mathInner.startsWith("^")) return
        if (proseBuf.length >= 2 && proseBuf.last().isLetter() && proseBuf[proseBuf.length - 2].isLetter()) {
            proseBuf.append(' ')
        } else if (proseBuf.isEmpty()) {
            val prevRunText = runs.lastOrNull()?.text
            if (prevRunText != null && prevRunText.length >= 2 &&
                prevRunText.last().isLetter() && prevRunText[prevRunText.length - 2].isLetter()
            ) {
                proseBuf.append(' ')
            }
        }
    }

    while (i < len) {
        // Markdown bold **...** outside math runs
        if (raw.startsWith("**", i)) {
            if (inBold) {
                flushProse()
                inBold = false
                i += 2
                continue
            } else {
                val close = raw.indexOf("**", i + 2)
                val paraBreak = raw.indexOf("\n\n", i + 2)
                if (close > i + 2 && close - i < 240 && (paraBreak == -1 || close < paraBreak)) {
                    flushProse()
                    inBold = true
                    i += 2
                    continue
                }
            }
        }

        // Display/inline LaTeX delimiters: $$, \[, \(, and paired non-currency $...$
        if (raw.startsWith("$$", i)) {
            val close = raw.indexOf("$$", i + 2)
            if (close > i + 2) {
                val inner = raw.substring(i + 2, close)
                maybeAddSpaceBeforeMath(inner)
                flushProse()
                runs.add(InlineRun(inner, isMath = true, isBold = inBold))
                i = close + 2
                if (needsSpaceAfterMath(raw, i)) proseBuf.append(' ')
                continue
            }
        }
        if (raw.startsWith("\\[", i)) {
            val close = raw.indexOf("\\]", i + 2)
            if (close > i + 2) {
                val inner = raw.substring(i + 2, close)
                maybeAddSpaceBeforeMath(inner)
                flushProse()
                runs.add(InlineRun(inner, isMath = true, isBold = inBold))
                i = close + 2
                if (needsSpaceAfterMath(raw, i)) proseBuf.append(' ')
                continue
            }
        }
        if (raw.startsWith("\\(", i)) {
            val close = raw.indexOf("\\)", i + 2)
            if (close > i + 2) {
                val inner = raw.substring(i + 2, close)
                maybeAddSpaceBeforeMath(inner)
                flushProse()
                runs.add(InlineRun(inner, isMath = true, isBold = inBold))
                i = close + 2
                if (needsSpaceAfterMath(raw, i)) proseBuf.append(' ')
                continue
            }
        }
        if (raw.startsWith("\\$", i)) {
            proseBuf.append('$')
            i += 2
            continue
        }
        if (raw[i] == '$' && (i == 0 || raw[i - 1] != '\\') && !isCurrencyToken(raw, i)) {
            val close = findClosingDollar(raw, i + 1)
            if (close > i + 1) {
                val inner = raw.substring(i + 1, close)
                val looksLikeStrayProseBridge =
                    (inner.startsWith(",") || inner.startsWith(".") || inner.startsWith(";") ||
                        inner.startsWith("?") || inner.startsWith("!")) &&
                        !inner.contains('\\') &&
                        inner.split(Regex("""\s+""")).count { tok ->
                            val clean = tok.trim(',', '.', ';', ':', '?', '!', '(', ')')
                            clean.length >= 2 && clean.all { it.isLetter() }
                        } >= 2
                if (!looksLikeStrayProseBridge) {
                    maybeAddSpaceBeforeMath(inner)
                    flushProse()
                    runs.add(InlineRun(inner, isMath = true, isBold = inBold))
                    i = close + 1
                    if (needsSpaceAfterMath(raw, i)) proseBuf.append(' ')
                    continue
                }
            }
        }

        proseBuf.append(raw[i])
        i++
    }
    flushProse()
    return runs
}

private val DYNAMIC_SPACING_CMD_REGEX = Regex(
    """(?<!\\)(?:[ \u00A0]?\\[ \u00A0]|\\(?:thinspace|enspace|medspace|thickspace|enskip|hfill|ignorespaces)(?![A-Za-z]))"""
)
private val NEG_SPACING_CMD_REGEX = Regex(
    """(?<!\\)\\(?:negthinspace|negmedspace|negthickspace)(?![A-Za-z])"""
)
private val HSPACE_KERN_REGEX = Regex(
    """(?<!\\)\\(?:hspace\*?\{[^{}]*\}|hphantom\{[^{}]*\}|phantom\{[^{}]*\}|m?kern\s*[+-]?\d+(?:\.\d+)?\s*(?:em|ex|pt|px|mu|mm|cm))"""
)
private val LATEX_TIE_PROSE_REGEX = Regex("""(?<=[A-Za-z0-9)\]}])~(?=[\\A-Za-z])""")

private fun normalizeAcademicChunk(chunk: String, inMathMode: Boolean = false): String {
    var normalized = chunk

    // Normalize inline \ce{...} chemistry formulas as upright protected spans with subscripts/arrows
    normalized = replaceBraceCommand(normalized, setOf("\\ce"), argCount = 1) { args ->
        val inner = args[0]
            .replace("<=>", "⇌")
            .replace("<->", "⇌")
            .replace("->", "→")
        val withSubscripts = CHEM_SUBSCRIPT_REGEX.replace(inner) { sm ->
            "${sm.groupValues[1]}_{${sm.groupValues[2]}}"
        }
        "$UPRIGHT_START$withSubscripts$UPRIGHT_END"
    }

    // Protect \text, \mathrm, \operatorname, \mathbf as upright spans inside math
    normalized = replaceBraceCommand(
        normalized,
        setOf("\\text", "\\mathrm", "\\textrm", "\\textsf", "\\operatorname"),
        argCount = 1
    ) { args ->
        "$UPRIGHT_START${args[0]}$UPRIGHT_END"
    }
    normalized = replaceBraceCommand(
        normalized,
        setOf("\\mathbf", "\\boldsymbol"),
        argCount = 1
    ) { args ->
        "$BOLD_UPRIGHT_START${args[0]}$BOLD_UPRIGHT_END"
    }

    // Handle degree exponents before replacing standalone \circ (used for function composition f \circ g)
    normalized = normalized
        .replace("^{\\circ}", "°")
        .replace("^\\circ", "°")
        .replace("^o", "°")

    // Delimiter sizing & spacing commands
    normalized = normalized
        .replace("\\left(", "(")
        .replace("\\right)", ")")
        .replace("\\left[", "[")
        .replace("\\right]", "]")
        .replace("\\left|", "|")
        .replace("\\right|", "|")
        .replace("\\left\\{", "{")
        .replace("\\right\\}", "}")
        .replace("\\left.", "")
        .replace("\\right.", "")
        .replace("\\qquad", "   ")
        .replace("\\quad", "  ")
        .replace("\\;", " ")
        .replace("\\:", " ")
        .replace("\\,", " ")
        .replace("\\!", "")
    normalized = HSPACE_KERN_REGEX.replace(normalized, " ")
    normalized = NEG_SPACING_CMD_REGEX.replace(normalized, "")
    normalized = DYNAMIC_SPACING_CMD_REGEX.replace(normalized, " ")
    normalized = if (inMathMode) {
        normalized.replace('~', '\u00A0')
    } else {
        LATEX_TIE_PROSE_REGEX.replace(normalized, "\u00A0")
    }

    // Vector, hat, and bar accents
    normalized = replaceBraceCommand(normalized, setOf("\\vec", "\\overrightarrow"), argCount = 1) { args ->
        "${args[0]}\u20D7"
    }
    normalized = replaceBraceCommand(normalized, setOf("\\hat"), argCount = 1) { args ->
        when (args[0].trim()) {
            "\\imath", "i" -> "î"
            "\\jmath", "j" -> "ĵ"
            else -> "${args[0]}\u0302"
        }
    }
    normalized = replaceBraceCommand(normalized, setOf("\\bar", "\\overline"), argCount = 1) { args ->
        "${args[0]}\u0304"
    }

    // Normalize brace-style function calls like \cos{\theta} -> \cos(\theta) before \sqrt / \frac parsing
    normalized = Regex("""\\(sin|cos|tan|csc|sec|cot|arcsin|arccos|arctan|sinh|cosh|tanh|ln|log|exp)\s*\{([^{}]+)\}""")
        .replace(normalized) { m -> "\\${m.groupValues[1]}(${m.groupValues[2]})" }

    // Brace-balanced \sqrt{...}
    normalized = replaceBraceCommand(normalized, setOf("\\sqrt"), argCount = 1) { args ->
        val inner = replaceLatexSymbols(args[0]).trim()
        val isSimple = inner.none { it.isWhitespace() || it in setOf('+', '-', '=', '<', '>') }
        if (isSimple) "√$inner" else "√($inner)"
    }

    // Brace-balanced \frac / \dfrac / \tfrac
    normalized = replaceBraceCommand(normalized, setOf("\\frac", "\\dfrac", "\\tfrac"), argCount = 2) { args ->
        val num = replaceLatexSymbols(args[0]).trim()
        val den = replaceLatexSymbols(args[1]).trim()
        val compact = num.length <= 5 && den.length <= 5 &&
            num.none { it.isWhitespace() || it in setOf('+', '-', '=', '/', '_', '^', '{', '}', UPRIGHT_START, UPRIGHT_END, FRAC_START, FRAC_MID, FRAC_END) } &&
            den.none { it.isWhitespace() || it in setOf('+', '-', '=', '/', '_', '^', '{', '}', UPRIGHT_START, UPRIGHT_END, FRAC_START, FRAC_MID, FRAC_END) }
        if (compact) {
            "$FRAC_START$num$FRAC_MID$den$FRAC_END"
        } else {
            "${wrapFractionPart(num)}/${wrapFractionPart(den)}"
        }
    }

    normalized = replaceLatexSymbols(normalized)

    // Normalize common unprefixed Greek variable words (e.g., cos(theta) -> cos(θ))
    normalized = GREEK_WORD_REGEX.replace(normalized) { m ->
        val key = m.groupValues[1].lowercase()
        GREEK_WORDS_TO_SYMBOLS[key] ?: m.value
    }
    normalized = MATH_PI_WORD_REGEX.replace(normalized) { "π" }

    return normalized
}

private fun wrapFractionPart(part: String): String {
    val needsParens = part.any { it.isWhitespace() || it in setOf('+', '-', '=', '/', '*', '×', '·') }
    return if (needsParens && !(part.startsWith("(") && part.endsWith(")"))) "($part)" else part
}

private fun replaceLatexSymbols(text: String): String {
    var result = text
    for ((cmd, sym) in LATEX_SYMBOLS) {
        result = result.replace(cmd, sym)
    }
    return result
}

private fun replaceBraceCommand(
    text: String,
    commands: Set<String>,
    argCount: Int,
    transform: (List<String>) -> String
): String {
    if (!text.contains('\\')) return text
    val out = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val matchedCmd = if (text[i] == '\\') {
            commands.firstOrNull { cmd ->
                text.startsWith(cmd, i) &&
                    text.getOrNull(i + cmd.length)?.let { !it.isLetter() } != false
            }
        } else {
            null
        }
        if (matchedCmd != null) {
            var cursor = i + matchedCmd.length
            val args = ArrayList<String>(argCount)
            var valid = true
            for (k in 0 until argCount) {
                while (cursor < text.length && text[cursor] == ' ') cursor++
                if (cursor >= text.length || text[cursor] != '{') {
                    valid = false
                    break
                }
                val closeBrace = findMatchingBrace(text, cursor)
                if (closeBrace == -1) {
                    valid = false
                    break
                }
                args.add(text.substring(cursor + 1, closeBrace))
                cursor = closeBrace + 1
            }
            if (valid) {
                out.append(transform(args))
                i = cursor
                continue
            }
        }
        out.append(text[i])
        i++
    }
    return out.toString()
}

private fun findMatchingBrace(text: String, openIndex: Int): Int {
    var depth = 0
    var i = openIndex
    while (i < text.length) {
        when (text[i]) {
            '\\' -> i++ // skip escaped char
            '{' -> depth++
            '}' -> {
                depth--
                if (depth == 0) return i
            }
        }
        i++
    }
    return -1
}

private fun AnnotatedString.Builder.appendFormattedChunk(
    text: String,
    inMathMode: Boolean,
    forcedUpright: Boolean = false
) {
    if (inMathMode) {
        withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily)) {
            appendFormattedLoop(text, inMathMode = true, forcedUpright = forcedUpright)
        }
    } else {
        appendFormattedLoop(text, inMathMode = false, forcedUpright = forcedUpright)
    }
}

private fun AnnotatedString.Builder.appendFormattedLoop(
    text: String,
    inMathMode: Boolean,
    forcedUpright: Boolean
) {
    var i = 0
    val len = text.length

    while (i < len) {
        val curr = text[i]

        // Protected upright text/chemistry span (\text, \mathrm, \ce)
        if (curr == UPRIGHT_START) {
            val close = text.indexOf(UPRIGHT_END, i + 1)
            if (close > i) {
                withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily, fontStyle = FontStyle.Normal)) {
                    appendFormattedLoop(text.substring(i + 1, close), inMathMode = false, forcedUpright = true)
                }
                i = close + 1
                continue
            }
        }
        if (curr == BOLD_UPRIGHT_START) {
            val close = text.indexOf(BOLD_UPRIGHT_END, i + 1)
            if (close > i) {
                withStyle(
                    SpanStyle(
                        fontFamily = StixTwoMathFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    appendFormattedLoop(text.substring(i + 1, close), inMathMode = false, forcedUpright = true)
                }
                i = close + 1
                continue
            }
        }

        // Compact inline fraction \frac{num}{den}
        if (curr == FRAC_START) {
            val mid = text.indexOf(FRAC_MID, i + 1)
            val end = if (mid > i) text.indexOf(FRAC_END, mid + 1) else -1
            if (mid > i && end > mid) {
                val num = text.substring(i + 1, mid)
                val den = text.substring(mid + 1, end)
                withStyle(SpanStyle(fontSize = 0.88.em, baselineShift = FRAC_NUM_BASELINE, fontFamily = StixTwoMathFontFamily)) {
                    appendFormattedLoop(num, inMathMode = true, forcedUpright = forcedUpright)
                }
                withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily)) {
                    append(" / ")
                }
                withStyle(SpanStyle(fontSize = 0.88.em, baselineShift = FRAC_DEN_BASELINE, fontFamily = StixTwoMathFontFamily)) {
                    appendFormattedLoop(den, inMathMode = true, forcedUpright = forcedUpright)
                }
                i = end + 1
                continue
            }
        }

        // Trailing subscript/superscript after a closed upright block or fraction (e.g., \text{m/s}^2)
        if ((curr == '_' || curr == '^') && i > 0 &&
            text[i - 1] in setOf(UPRIGHT_END, BOLD_UPRIGHT_END, FRAC_END)
        ) {
            val isSub = curr == '_'
            val (argText, nextIndex) = readScriptArgument(text, i + 1)
            if (argText.isNotEmpty()) {
                if (!isSub && (argText == "°" || argText == "o")) {
                    append("°")
                } else {
                    val cleanArg = argText.replace(UPRIGHT_START.toString(), "")
                        .replace(UPRIGHT_END.toString(), "")
                    val argItalic = !forcedUpright &&
                        cleanArg.length == 1 && (cleanArg[0] in 'a'..'z' || cleanArg[0] in 'A'..'Z')
                    withStyle(
                        SpanStyle(
                            fontSize = 0.72.em,
                            baselineShift = if (isSub) SUBSCRIPT_BASELINE else SUPERSCRIPT_BASELINE,
                            fontFamily = StixTwoMathFontFamily,
                            fontStyle = if (argItalic) FontStyle.Italic else FontStyle.Normal
                        )
                    ) {
                        append(cleanArg)
                    }
                }
                i = nextIndex
                continue
            }
        }

        // Subscript / superscript attached to preceding token (e.g., F_1, F_{net}, \vec{F}_1, m/s^2, 10^{-3})
        if ((curr.isLetterOrDigit() || curr == ')' || curr == ']') && i + 1 < len) {
            val baseStart = i
            var j = i
            while (j < len && (text[j].isLetterOrDigit() || text[j] == ')' || text[j] == ']' || text[j] in COMBINING_MARKS)) {
                j++
            }
            val op = text.getOrNull(j)
            if (op == '_' || op == '^') {
                val isSub = op == '_'
                val (argText, nextIndex) = readScriptArgument(text, j + 1)
                if (argText.isNotEmpty()) {
                    val base = text.substring(baseStart, j)
                    val baseLettersOnly = base.filter { it !in COMBINING_MARKS }
                    val isBaseUnit = isUnitToken(text, baseStart, j)
                    val shouldItalicizeBase = !forcedUpright && !isBaseUnit &&
                        baseLettersOnly.isNotEmpty() &&
                        baseLettersOnly.all { it in 'A'..'Z' || it in 'a'..'z' } &&
                        baseLettersOnly !in MATH_FUNCTION_NAMES &&
                        (if (inMathMode) baseLettersOnly.length <= 3 else baseLettersOnly.length <= 2)

                    if (shouldItalicizeBase) {
                        withStyle(
                            SpanStyle(
                                fontFamily = StixTwoMathFontFamily,
                                fontStyle = FontStyle.Italic,
                                letterSpacing = ITALIC_MATH_LETTER_SPACING
                            )
                        ) {
                            append(base)
                        }
                    } else if (baseLettersOnly in MATH_FUNCTION_NAMES || isBaseUnit || forcedUpright || inMathMode) {
                        withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily, fontStyle = FontStyle.Normal)) {
                            append(base)
                        }
                    } else {
                        append(base)
                    }

                    if (!isSub && (argText == "°" || argText == "o")) {
                        append("°")
                    } else {
                        val cleanArg = argText.replace(UPRIGHT_START.toString(), "")
                            .replace(UPRIGHT_END.toString(), "")
                            .let { s -> if (!isSub && s.startsWith("-")) "−" + s.substring(1) else s }
                        val hasUprightMarker = argText.contains(UPRIGHT_START)
                        val argItalic = !forcedUpright && !hasUprightMarker &&
                            cleanArg.length == 1 && (cleanArg[0] in 'a'..'z' || cleanArg[0] in 'A'..'Z')
                        withStyle(
                            SpanStyle(
                                fontSize = 0.72.em,
                                baselineShift = if (isSub) SUBSCRIPT_BASELINE else SUPERSCRIPT_BASELINE,
                                fontFamily = StixTwoMathFontFamily,
                                fontStyle = if (argItalic) FontStyle.Italic else FontStyle.Normal
                            )
                        ) {
                            append(cleanArg)
                        }
                    }
                    i = nextIndex
                    continue
                }
            }
        }

        // Differential ratios such as dy/dx, dy/du, du/dx, d/dx, ∂f/∂x
        if (!forcedUpright && (curr == 'd' || curr == '∂') &&
            (i == 0 || !text[i - 1].isLetterOrDigit()) &&
            i + 4 <= len
        ) {
            val c1 = text[i + 1]
            val c2 = text[i + 2]
            val c3 = text[i + 3]
            val c4 = text.getOrNull(i + 4)
            if (c1 == '/' && (c2 == 'd' || c2 == '∂') && c3.isLetter() &&
                (c4 == null || !c4.isLetterOrDigit())
            ) {
                withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily, fontStyle = FontStyle.Normal)) {
                    append(curr)
                    append('/')
                    append(c2)
                }
                withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily, fontStyle = FontStyle.Italic)) {
                    append(c3)
                }
                i += 4
                continue
            } else if (i + 5 <= len && c1.isLetter() && c2 == '/' && (c3 == 'd' || c3 == '∂') && c4 != null && c4.isLetter()) {
                val afterSecondVar = text.getOrNull(i + 5)
                if (afterSecondVar == null || !afterSecondVar.isLetterOrDigit()) {
                    withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily, fontStyle = FontStyle.Normal)) {
                        append(curr)
                    }
                    withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily, fontStyle = FontStyle.Italic)) {
                        append(c1)
                    }
                    withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily, fontStyle = FontStyle.Normal)) {
                        append('/')
                        append(c3)
                    }
                    withStyle(SpanStyle(fontFamily = StixTwoMathFontFamily, fontStyle = FontStyle.Italic)) {
                        append(c4)
                    }
                    i += 5
                    continue
                }
            }
        }

        // Inside explicit $...$ / \(...\) math mode: unify STIX typography across variables, functions, and units
        if (inMathMode && !forcedUpright && (curr in 'A'..'Z' || curr in 'a'..'z')) {
            var wordEnd = i
            while (wordEnd < len && (text[wordEnd] in 'A'..'Z' || text[wordEnd] in 'a'..'z' || text[wordEnd] in COMBINING_MARKS)) {
                wordEnd++
            }
            val token = text.substring(i, wordEnd)
            val bareToken = token.filter { it !in COMBINING_MARKS }
            val keepUpright = bareToken in MATH_FUNCTION_NAMES ||
                isUnitToken(text, i, wordEnd) ||
                bareToken.length >= 4

            withStyle(
                SpanStyle(
                    fontFamily = StixTwoMathFontFamily,
                    fontStyle = if (keepUpright) FontStyle.Normal else FontStyle.Italic,
                    letterSpacing = if (keepUpright) TextStyle.Default.letterSpacing else ITALIC_MATH_LETTER_SPACING
                )
            ) {
                append(token)
            }
            i = wordEnd
            continue
        }

        // Prose mode: implicit two-letter product right after digit, e.g. 2PQ (not SI units like 8 kg)
        if (!inMathMode && !forcedUpright && curr in 'A'..'Z' &&
            i > 0 && text[i - 1].isDigit() &&
            i + 1 < len && text[i + 1] in 'A'..'Z' &&
            (i + 2 >= len || !text[i + 2].isLetterOrDigit()) &&
            !isUnitToken(text, i, i + 2)
        ) {
            withStyle(
                SpanStyle(
                    fontFamily = StixTwoMathFontFamily,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = ITALIC_MATH_LETTER_SPACING
                )
            ) {
                append(curr)
                append(text[i + 1])
            }
            i += 2
            continue
        }

        // Prose mode: standalone single-letter math variable (excluding SI units like 9.8 m/s² or 8 kg)
        if (!inMathMode && !forcedUpright && curr.isLetter() && isStandaloneMathVariable(text, i)) {
            withStyle(
                SpanStyle(
                    fontFamily = StixTwoMathFontFamily,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = ITALIC_MATH_LETTER_SPACING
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

private fun isUnitToken(text: String, start: Int, end: Int): Boolean {
    if (start >= end) return false
    val rawToken = text.substring(start, end)
    val token = rawToken.filter { it !in COMBINING_MARKS }
    val isMulti = token in MULTI_CHAR_UNITS
    val isSingle = token in SINGLE_CHAR_UNITS
    if (!isMulti && !isSingle) return false

    val prevChar = text.getOrNull(start - 1)
    var prevNonSpaceIdx = start - 1
    while (prevNonSpaceIdx >= 0 && text[prevNonSpaceIdx].isWhitespace()) {
        prevNonSpaceIdx--
    }
    val prevNonSpace = text.getOrNull(prevNonSpaceIdx)

    // Case 1: Denominator unit after '/', e.g. m/s, m/s², km/h, J/kg, N/m
    if (prevChar == '/' && start >= 2) {
        var k = start - 2
        while (k >= 0 && text[k] in setOf('²', '³', '¹')) k--
        var numEnd = k + 1
        var numStart = k
        while (numStart >= 0 && (text[numStart] in 'A'..'Z' || text[numStart] in 'a'..'z')) {
            numStart--
        }
        numStart++
        if (numStart < numEnd) {
            val prevUnit = text.substring(numStart, numEnd)
            if (prevUnit in MULTI_CHAR_UNITS || prevUnit in SINGLE_CHAR_UNITS) {
                return true
            }
        }
    }

    // Case 2: Numerator unit immediately before '/<unit>', e.g. m/s, m/s², J/kg
    val afterToken = text.getOrNull(end)
    if (afterToken == '/' && end + 1 < text.length) {
        var denEnd = end + 1
        while (denEnd < text.length && (text[denEnd] in 'A'..'Z' || text[denEnd] in 'a'..'z')) {
            denEnd++
        }
        if (denEnd > end + 1) {
            val nextUnit = text.substring(end + 1, denEnd)
            if (nextUnit in MULTI_CHAR_UNITS || nextUnit in SINGLE_CHAR_UNITS) {
                return true
            }
        }
    }

    // Case 3: Multi-char SI unit following a digit (with or without space), e.g. 8 kg, 8kg, 10 cm, 50 Hz
    if (isMulti && prevNonSpace != null && prevNonSpace.isDigit()) {
        return true
    }

    // Case 4: Single-char SI unit following digit + whitespace, e.g. 8 m, 50 N, 12 s
    if (isSingle && prevChar != null && prevChar.isWhitespace() &&
        prevNonSpace != null && prevNonSpace.isDigit()
    ) {
        return true
    }

    return false
}

private fun readScriptArgument(text: String, startIndex: Int): Pair<String, Int> {
    if (startIndex >= text.length) return "" to startIndex
    return if (text[startIndex] == '{') {
        val close = findMatchingBrace(text, startIndex)
        if (close > startIndex + 1) {
            text.substring(startIndex + 1, close) to (close + 1)
        } else {
            "" to startIndex
        }
    } else {
        var end = startIndex
        if (text[startIndex] in setOf('-', '+', '−') &&
            startIndex + 1 < text.length && text[startIndex + 1].isLetterOrDigit()
        ) {
            end++
        }
        if (end < text.length && text[end].isDigit()) {
            while (end < text.length && text[end].isDigit()) {
                end++
            }
        } else {
            while (end < text.length && (text[end].isLetterOrDigit() || text[end] == '′' || text[end] == '\'' || text[end] in COMBINING_MARKS)) {
                end++
            }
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
    if (isUnitToken(text, index, index + 1)) return false

    val mathOps = setOf('=', '+', '-', '−', '×', '÷', '·', '⊥', '∠', '<', '>', '≤', '≥', '≠', '^', '/', '∘', '⇒', '→')
    val leftWindow = text.substring((index - 2).coerceAtLeast(0), index)
    val rightWindow = text.substring((index + 1).coerceAtMost(text.length), (index + 3).coerceAtMost(text.length))
    if (leftWindow.any { it in mathOps } || rightWindow.any { it in mathOps }) return true

    // Function calls and primed functions: f(x), f'(x), g'(x), T(n)
    val functionLetters = setOf('f', 'g', 'h', 'p', 'q', 'u', 'v', 'y', 'F', 'G', 'H', 'P', 'Q', 'R', 'T', 'V')
    if (ch in functionLetters && (next == '\'' || next == '′' || next == '(')) {
        return true
    }

    // Argument inside a mathematical function call: f(y), g(x), T(n)
    if (prev == '(' && next == ')' && ch !in setOf('a', 'A', 'i', 'I', 'o', 'O')) {
        val beforeParen = text.getOrNull(index - 2)
        if (beforeParen != null && (beforeParen.isLetter() || beforeParen == '\'' || beforeParen == '′')) {
            return true
        }
    }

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
    elevateStructuralInlineMath: Boolean = false,
    onTextLayout: (TextLayoutResult) -> Unit = {}
) {
    val displaySource = remember(text) { bindNumericUnitsForDisplay(text) }

    // Bounded single-block previews (such as collapsed headers and formula chips) stay strictly native Text
    // so maxLines, TextOverflow.Ellipsis, and onTextLayout remain deterministic.
    if (maxLines != Int.MAX_VALUE) {
        val formatted = remember(displaySource) { formatAcademicMathText(displaySource) }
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

    val segments = remember(displaySource, elevateStructuralInlineMath) {
        splitMathSegments(displaySource, elevateInlineStructuralMath = elevateStructuralInlineMath)
    }
    val hasDisplayMath = segments.any { it is MathSegment.DisplayMath }

    if (!hasDisplayMath) {
        val formatted = remember(displaySource) { formatAcademicMathText(displaySource) }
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
            verticalArrangement = Arrangement.spacedBy(EditorialSpacing.ListItemGap)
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
                        EditorialDisplayMathBand(
                            latex = segment.latex,
                            style = style,
                            color = color,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
