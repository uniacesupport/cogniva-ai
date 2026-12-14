package com.example.domain.tts

import com.example.domain.math.MathDelimiterSanitizer

/**
 * Deterministically normalizes mathematical LaTeX, STEM notation, SI units, and Markdown
 * structures into fluent, natural spoken English suitable for Android TextToSpeech.
 *
 * Strict ZeroMock: All conversions use verified rules without simulated or lossy substitutions.
 */
object MathSpeechNormalizer {

    private val GREEK_MAP = mapOf(
        "\\alpha" to "alpha",
        "\\beta" to "beta",
        "\\gamma" to "gamma",
        "\\Gamma" to "gamma",
        "\\delta" to "delta",
        "\\Delta" to "delta",
        "\\varepsilon" to "epsilon",
        "\\epsilon" to "epsilon",
        "\\theta" to "theta",
        "\\Theta" to "theta",
        "\\vartheta" to "theta",
        "\\lambda" to "lambda",
        "\\Lambda" to "lambda",
        "\\mu" to "micro",
        "\\nu" to "nu",
        "\\xi" to "xi",
        "\\pi" to "pi",
        "\\Pi" to "pi",
        "\\rho" to "rho",
        "\\sigma" to "sigma",
        "\\Sigma" to "sigma",
        "\\tau" to "tau",
        "\\phi" to "phi",
        "\\varphi" to "phi",
        "\\Phi" to "phi",
        "\\chi" to "chi",
        "\\psi" to "psi",
        "\\Psi" to "psi",
        "\\omega" to "omega",
        "\\Omega" to "ohms",
        "Ω" to "ohms",
        "ω" to "omega",
        "Δ" to "delta",
        "δ" to "delta",
        "θ" to "theta",
        "λ" to "lambda",
        "μ" to "micro",
        "π" to "pi",
        "ρ" to "rho",
        "σ" to "sigma",
        "τ" to "tau",
        "φ" to "phi",
        "ψ" to "psi"
    )

    private val OPERATOR_MAP = listOf(
        "\\approx" to " approximately equals ",
        "\\approxeq" to " approximately equals ",
        "\\sim" to " is similar to ",
        "\\times" to " times ",
        "\\cdot" to " times ",
        "\\pm" to " plus or minus ",
        "\\mp" to " minus or plus ",
        "\\leq" to " is less than or equal to ",
        "\\le" to " is less than or equal to ",
        "\\geq" to " is greater than or equal to ",
        "\\ge" to " is greater than or equal to ",
        "\\neq" to " is not equal to ",
        "\\ne" to " is not equal to ",
        "\\equiv" to " is equivalent to ",
        "\\to" to " approaches ",
        "\\rightarrow" to " approaches ",
        "\\longrightarrow" to " approaches ",
        "\\Rightarrow" to " implies ",
        "\\Longrightarrow" to " implies that ",
        "\\leftarrow" to " is mapped from ",
        "\\Leftarrow" to " is implied by ",
        "\\leftrightarrow" to " is equivalent to ",
        "\\iff" to " if and only if ",
        "\\forall" to " for all ",
        "\\exists" to " there exists ",
        "\\in" to " in ",
        "\\notin" to " not in ",
        "\\subset" to " is a subset of ",
        "\\subseteq" to " is a subset of or equal to ",
        "\\cup" to " union ",
        "\\cap" to " intersection ",
        "\\infty" to " infinity ",
        "\\partial" to " partial ",
        "\\nabla" to " del ",
        "\\propto" to " is proportional to ",
        "\\perp" to " is perpendicular to ",
        "\\parallel" to " is parallel to ",
        "\\degree" to " degrees ",
        "\\circ" to " degrees "
    )

    /**
     * Converts a lesson section, markdown passage, or problem text into spoken prose.
     */
    fun normalizeForSpeech(rawInput: String): String {
        if (rawInput.isBlank()) return ""

        var text = MathDelimiterSanitizer.normalizeDisplayMathDelimiters(rawInput)

        // 1. Convert Markdown tables into conversational sentences
        text = convertMarkdownTables(text)

        // 2. Normalize display equations ($$...$$ or \[...\])
        text = text.replace(Regex("""\$\$([\s\S]+?)\$\$|\\\[([\s\S]+?)\\\]""")) { match ->
            val eq = (match.groupValues[1].ifBlank { match.groupValues[2] }).trim()
            " " + normalizeLatexMath(eq) + ". "
        }

        // 3. Normalize inline equations ($...$)
        text = text.replace(Regex("""(?<!\\)\$([^$\n]+?)\$""")) { match ->
            val eq = match.groupValues[1].trim()
            " " + normalizeLatexMath(eq) + " "
        }

        // 4. Clean remaining standalone LaTeX macros & Markdown markup
        text = normalizeLatexMath(text, isMathContext = false)

        // 5. Clean Markdown formatting (headers, bold, bullets, links)
        text = cleanMarkdownFormatting(text)

        // 6. Clean common currency & numeric units in general text
        text = normalizeUnitsAndCurrency(text)

        // 7. Normalize typography and clean spacing
        return cleanSpacingAndPunctuation(text)
    }

    /**
     * Converts a single LaTeX equation or math formula into spoken words.
     */
    fun normalizeLatexMath(rawLatex: String, isMathContext: Boolean = true): String {
        if (rawLatex.isBlank()) return ""

        var s = rawLatex

        // Handle limits: \lim_{x \to a} f(x)
        s = s.replace(Regex("""\\lim_\{\s*([A-Za-z0-9_]+)\s*(?:\\to|\\rightarrow|->)\s*([A-Za-z0-9_\-\\+]+)\s*\}""")) { m ->
            val variable = m.groupValues[1]
            val target = m.groupValues[2]
            " the limit as $variable approaches $target of, "
        }

        // Handle integrals: \int_{a}^{b} or \int_a^b or \int
        s = s.replace(Regex("""\\int(?:_\{([^}]+)\}|\_([A-Za-z0-9]))(?:\^\{([^}]+)\}|\^([A-Za-z0-9]))""")) { m ->
            val lower = m.groupValues[1].ifBlank { m.groupValues[2] }
            val upper = m.groupValues[3].ifBlank { m.groupValues[4] }
            " the integral from $lower to $upper of, "
        }
        s = s.replace(Regex("""\\oint|\\int"""), " integral of ")

        // Handle sums: \sum_{i=1}^{n} or \sum
        s = s.replace(Regex("""\\sum(?:_\{([^}]+)\}|\_([A-Za-z0-9]))(?:\^\{([^}]+)\}|\^([A-Za-z0-9]))""")) { m ->
            val lower = m.groupValues[1].ifBlank { m.groupValues[2] }
            val upper = m.groupValues[3].ifBlank { m.groupValues[4] }
            " the sum from $lower to $upper of, "
        }
        s = s.replace(Regex("""\\sum"""), " sum of ")

        // Handle fractions iteratively (including nested fractions)
        s = expandFractions(s)

        // Handle roots: \sqrt[n]{x} or \sqrt{x}
        s = s.replace(Regex("""\\sqrt\[([^\]]+)\]\{([^}]+)\}""")) { m ->
            val n = m.groupValues[1]
            val inner = m.groupValues[2]
            " ${n}-th root of $inner "
        }
        s = expandSquareRoots(s)

        // Handle exponents: x^{exponent} or x^2 or x^-3
        s = expandExponents(s)

        // Strip structural wrapper commands: \text{...}, \mathrm{...}, \mathbf{...}, \mbox{...}
        s = s.replace(Regex("""\\(?:text|mathrm|mathbf|mathit|textsf|textbf|textit|mbox)\s*\{([^}]*)\}""")) { m ->
            " " + m.groupValues[1] + " "
        }

        // Strip LaTeX sizing/spacing commands
        s = s.replace(Regex("""\\(?:left|right|big|Big|bigg|Bigg)"""), "")
        s = s.replace(Regex("""\\[,;!]|\\quad|\\qquad"""), " ")

        // Replace Greek symbols
        for ((macro, spoken) in GREEK_MAP) {
            s = s.replace(Regex("""${Regex.escape(macro)}(?![A-Za-z])"""), " $spoken ")
        }

        // Replace Operators
        for ((macro, spoken) in OPERATOR_MAP) {
            s = s.replace(macro, spoken)
        }

        // Clean common LaTeX delimiters: \cdot, \times, =
        s = s.replace(Regex("""(?<=\d)\s*=\s*(?=\d|[A-Za-z])"""), " equals ")
        s = s.replace(" = ", " equals ")
        s = s.replace(" ≈ ", " approximately equals ")
        s = s.replace(" × ", " times ")
        s = s.replace(" · ", " times ")
        s = s.replace(" ± ", " plus or minus ")
        s = s.replace(" ÷ ", " divided by ")
        if (isMathContext) {
            s = s.replace(Regex("""\s+[-−]\s+"""), " minus ")
            s = s.replace(Regex("""(?<=[A-Za-z0-9)])\s*−\s*(?=[A-Za-z0-9(])"""), " minus ")
            s = s.replace(Regex("""\s+\+\s+"""), " plus ")
        }

        // Common SI units inside or beside equations
        s = normalizeUnitsAndCurrency(s)

        // Clean unmatched braces or stray slashes
        s = s.replace(Regex("""[{}\\]"""), " ")

        return cleanSpacingAndPunctuation(s)
    }

    private fun expandFractions(input: String): String {
        var s = input
        var found = true
        var depthLimit = 8
        while (found && depthLimit > 0) {
            val idx = s.indexOf("\\frac")
            if (idx == -1) {
                found = false
                break
            }
            depthLimit--
            var cursor = idx + 5
            while (cursor < s.length && s[cursor].isWhitespace()) cursor++
            if (cursor < s.length && s[cursor] == '{') {
                val numClose = findMatchingBrace(s, cursor)
                if (numClose > cursor) {
                    val num = s.substring(cursor + 1, numClose).trim()
                    var denOpen = numClose + 1
                    while (denOpen < s.length && s[denOpen].isWhitespace()) denOpen++
                    if (denOpen < s.length && s[denOpen] == '{') {
                        val denClose = findMatchingBrace(s, denOpen)
                        if (denClose > denOpen) {
                            val den = s.substring(denOpen + 1, denClose).trim()
                            val spokenFraction = ", $num over $den, "
                            s = s.substring(0, idx) + spokenFraction + s.substring(denClose + 1)
                            continue
                        }
                    }
                }
            }
            // If malformed, replace just the token \frac
            s = s.substring(0, idx) + " " + s.substring(idx + 5)
        }
        return s
    }

    private fun expandSquareRoots(input: String): String {
        var s = input
        var found = true
        var depthLimit = 8
        while (found && depthLimit > 0) {
            val idx = s.indexOf("\\sqrt")
            if (idx == -1) {
                found = false
                break
            }
            depthLimit--
            var cursor = idx + 5
            while (cursor < s.length && s[cursor].isWhitespace()) cursor++
            if (cursor < s.length && s[cursor] == '{') {
                val close = findMatchingBrace(s, cursor)
                if (close > cursor) {
                    val inner = s.substring(cursor + 1, close).trim()
                    val spokenSqrt = " square root of $inner "
                    s = s.substring(0, idx) + spokenSqrt + s.substring(close + 1)
                    continue
                }
            }
            s = s.substring(0, idx) + " square root " + s.substring(idx + 5)
        }
        return s
    }

    private fun expandExponents(input: String): String {
        var s = input

        // 1. Negative or complex braced exponents: x^{-3}, 10^{-19}, e^{-x}
        s = s.replace(Regex("""(?<=[A-Za-z0-9)\]])\^\{(-?[^}]+)\}""")) { m ->
            val exp = m.groupValues[1].trim()
            when (exp) {
                "2" -> " squared "
                "3" -> " cubed "
                "-1" -> " to the minus 1 "
                "-2" -> " to the minus 2 "
                "-3" -> " to the minus 3 "
                else -> {
                    val spokenExp = exp
                        .replace("-", "minus ")
                        .replace("+", "plus ")
                    if (exp.matches(Regex("""-\d+"""))) {
                        " to the $spokenExp "
                    } else {
                        " to the power of $spokenExp "
                    }
                }
            }
        }

        // 2. Unbraced signed exponents: 10^-3 or x^-1
        s = s.replace(Regex("""(?<=[A-Za-z0-9)\]])\^(-?\d+)""")) { m ->
            val exp = m.groupValues[1]
            when (exp) {
                "2" -> " squared "
                "3" -> " cubed "
                "-1" -> " to the minus 1 "
                "-2" -> " to the minus 2 "
                "-3" -> " to the minus 3 "
                else -> {
                    val spokenExp = exp.replace("-", "minus ")
                    " to the $spokenExp "
                }
            }
        }

        // 3. Single variable exponent: x^n or e^x
        s = s.replace(Regex("""(?<=[A-Za-z0-9)\]])\^([A-Za-z])""")) { m ->
            " to the ${m.groupValues[1]} "
        }

        return s
    }

    private fun normalizeUnitsAndCurrency(input: String): String {
        var s = input

        // Currency: ₦70 or ₦70/kWh (Naira currency symbol from user problem screenshot)
        s = s.replace(Regex("""₦\s*(\d+(?:\.\d+)?)""")) { m ->
            "${m.groupValues[1]} Naira"
        }
        s = s.replace(Regex("""\$\s*(\d+(?:\.\d+)?)""")) { m ->
            "${m.groupValues[1]} dollars"
        }

        // Rate divisions: /kWh, /s, /min, /m^2
        s = s.replace("/kWh", " per kilowatt-hour")
        s = s.replace("/s^2", " per second squared")
        s = s.replace("/s", " per second")
        s = s.replace("/m^3", " per cubic meter")
        s = s.replace("/m^2", " per square meter")
        s = s.replace("/m", " per meter")
        s = s.replace("/kg", " per kilogram")

        // Specific compound & prefixed units (use lookahead for non-ASCII Ω rather than \b)
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*(?:\\text\{\s*)?k(?:\\Omega|Ω)(?![A-Za-z])(?:\s*\})?""")) { m ->
            "${m.groupValues[1]} kilo-ohms"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*(?:\\text\{\s*)?M(?:\\Omega|Ω)(?![A-Za-z])(?:\s*\})?""")) { m ->
            "${m.groupValues[1]} mega-ohms"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*(?:\\text\{\s*)?(?:\\Omega|Ω)(?![A-Za-z])(?:\s*\})?""")) { m ->
            "${m.groupValues[1]} ohms"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*kW\b""")) { m ->
            "${m.groupValues[1]} kilowatts"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*kWh\b""")) { m ->
            "${m.groupValues[1]} kilowatt-hours"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*kV\b""")) { m ->
            "${m.groupValues[1]} kilovolts"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*MV\b""")) { m ->
            "${m.groupValues[1]} megavolts"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*V\b""")) { m ->
            "${m.groupValues[1]} volts"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*A\b""")) { m ->
            "${m.groupValues[1]} amperes"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*mA\b""")) { m ->
            "${m.groupValues[1]} milliamperes"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*m/s\^2\b""")) { m ->
            "${m.groupValues[1]} meters per second squared"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*m/s2\b""")) { m ->
            "${m.groupValues[1]} meters per second squared"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*m/s\b""")) { m ->
            "${m.groupValues[1]} meters per second"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*kg\b""")) { m ->
            "${m.groupValues[1]} kilograms"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*mm\b""")) { m ->
            "${m.groupValues[1]} millimeters"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*cm\b""")) { m ->
            "${m.groupValues[1]} centimeters"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*km\b""")) { m ->
            "${m.groupValues[1]} kilometers"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*kPa\b""")) { m ->
            "${m.groupValues[1]} kilopascals"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*MPa\b""")) { m ->
            "${m.groupValues[1]} megapascals"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*Pa\b""")) { m ->
            "${m.groupValues[1]} pascals"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*Hz\b""")) { m ->
            "${m.groupValues[1]} hertz"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*kHz\b""")) { m ->
            "${m.groupValues[1]} kilohertz"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*MHz\b""")) { m ->
            "${m.groupValues[1]} megahertz"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*m(?![A-Za-z/])""")) { m ->
            "${m.groupValues[1]} meters"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*s(?![A-Za-z])""")) { m ->
            "${m.groupValues[1]} seconds"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*C(?![A-Za-z])""")) { m ->
            "${m.groupValues[1]} coulombs"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*J(?![A-Za-z])""")) { m ->
            "${m.groupValues[1]} joules"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*N(?![A-Za-z])""")) { m ->
            "${m.groupValues[1]} newtons"
        }
        s = s.replace(Regex("""\b(\d+(?:\.\d+)?)\s*W(?![A-Za-z])""")) { m ->
            "${m.groupValues[1]} watts"
        }

        return s
    }

    private fun convertMarkdownTables(markdown: String): String {
        val lines = markdown.lines()
        val result = mutableListOf<String>()
        var inTable = false
        var headers = listOf<String>()

        for (line in lines) {
            val trimmed = line.trim()
            val isTableRow = trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.length > 2
            val isSeparatorRow = isTableRow && (
                com.example.domain.math.MathDelimiterSanitizer.isMarkdownTableSeparator(trimmed) ||
                    trimmed.replace(Regex("""[|\s\-:]"""), "").isEmpty()
                )

            if (isTableRow) {
                val cells = com.example.domain.math.MathDelimiterSanitizer
                    .stripOuterTablePipes(trimmed)
                    .split("|")
                    .map { it.trim() }

                if (!inTable) {
                    inTable = true
                    headers = cells
                    result.add("Table:")
                } else if (isSeparatorRow) {
                    // separator line, skip
                } else {
                    // Data row
                    val rowDescription = cells.mapIndexedNotNull { index, cell ->
                        if (cell.isNotBlank()) {
                            val headerLabel = headers.getOrNull(index)?.takeIf { it.isNotBlank() }
                            val cleanCell = normalizeLatexMath(cell, isMathContext = false)
                            if (headerLabel != null && !cleanCell.equals(headerLabel, ignoreCase = true)) {
                                "$headerLabel: $cleanCell"
                            } else {
                                cleanCell
                            }
                        } else null
                    }.joinToString(", ")
                    if (rowDescription.isNotBlank()) {
                        result.add(rowDescription + ".")
                    }
                }
            } else {
                if (inTable) {
                    inTable = false
                    headers = emptyList()
                }
                result.add(line)
            }
        }
        return result.joinToString("\n")
    }

    private fun cleanMarkdownFormatting(text: String): String {
        var s = text
        // Headers: ### Header -> Header.
        s = s.replace(Regex("""(?m)^#{1,6}\s*(.+)$""")) { m ->
            m.groupValues[1].trim() + "."
        }
        // Bold / Italic markers: **bold**, *italic*, __bold__, _italic_
        s = s.replace(Regex("""\*\*([^*]+)\*\*""")) { it.groupValues[1] }
        s = s.replace(Regex("""\*([^*]+)\*""")) { it.groupValues[1] }
        s = s.replace(Regex("""__([^_]+)__""")) { it.groupValues[1] }
        s = s.replace(Regex("""_([^_]+)_""")) { it.groupValues[1] }

        // Bullet points: - item or * item
        s = s.replace(Regex("""(?m)^\s*[-*•]\s+"""), "")

        // Numbered list prefixes: 1. -> ""
        s = s.replace(Regex("""(?m)^\s*\d+\.\s+"""), "")

        // Horizontal rules: --- or ***
        s = s.replace(Regex("""(?m)^[-*_]{3,}\s*$"""), "")

        // Markdown links: [Title](url) -> Title
        s = s.replace(Regex("""\[([^\]]+)\]\([^)]+\)""")) { it.groupValues[1] }

        return s
    }

    private fun cleanSpacingAndPunctuation(text: String): String {
        return text
            .replace(Regex("""[ \t]+"""), " ")
            .replace(Regex("""\s*,\s*,"""), ",")
            .replace(Regex("""\s*\.\s*\."""), ".")
            .replace(Regex("""\s+([,.:;?!])"""), "$1")
            .replace(Regex("""\n{2,}"""), "\n\n")
            .trim()
            .replace(Regex(""",\s*$"""), "")
            .trim()
    }

    private fun findMatchingBrace(text: String, openIdx: Int): Int {
        var depth = 0
        var i = openIdx
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i++ // Skip escaped char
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
}
