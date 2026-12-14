package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.math.MathDelimiterSanitizer
import com.example.ui.theme.ScholarCobalt

sealed interface AcademicMarkdownBlock {
    data class Heading(val level: Int, val text: String) : AcademicMarkdownBlock
    data class Paragraph(val text: String) : AcademicMarkdownBlock
    data class BulletItem(val text: String) : AcademicMarkdownBlock
    data class NumberedItem(val marker: String, val text: String) : AcademicMarkdownBlock
    data class Blockquote(val text: String) : AcademicMarkdownBlock
    data class DisplayMath(val latex: String) : AcademicMarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : AcademicMarkdownBlock
    data object Divider : AcademicMarkdownBlock
}

private val HEADING_REGEX = Regex("""^\s{0,3}(#{1,4})\s+(.+?)\s*#*\s*$""")
private val BULLET_REGEX = Regex("""^\s*[-*•]\s+(.+)$""")
private val NUMBERED_REGEX = Regex("""^\s*(\d+[.)])\s+(.+)$""")
private val BLOCKQUOTE_REGEX = Regex("""^\s*>\s?(.*)$""")
private val DIVIDER_REGEX = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")
private val TABLE_SEPARATOR_REGEX = Regex("""^\s*\|?(?:\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?\s*$""")
private val CELL_STRUCTURAL_LATEX_REGEX = Regex(
    """\\(?:[dt]?frac|sqrt|int|iint|iiint|oint|sum|prod|lim|begin|binom|xrightarrow|rightleftharpoons|cases|matrix|pmatrix|bmatrix)(?![A-Za-z])"""
)

/**
 * Splits a Markdown table row into trimmed cells while preserving escaped pipes (`\|`).
 */
internal fun splitMarkdownTableRow(rowLine: String): List<String> {
    val trimmed = rowLine.trim().removePrefix("|").removeSuffix("|")
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    while (i < trimmed.length) {
        val ch = trimmed[i]
        if (ch == '\\' && i + 1 < trimmed.length && trimmed[i + 1] == '|') {
            current.append('|')
            i += 2
            continue
        }
        if (ch == '|') {
            cells.add(current.toString().trim())
            current.setLength(0)
        } else {
            current.append(ch)
        }
        i++
    }
    cells.add(current.toString().trim())
    return cells
}

/**
 * Returns pure LaTeX if a table cell represents a standalone math expression (either wrapped in
 * math delimiters or containing structural LaTeX) so formula columns render uniformly via KaTeX.
 */
internal fun extractFormulaLatex(rawCell: String): String? {
    val trimmed = rawCell.trim()
    if (trimmed.isEmpty()) return null
    val isDelimited = (trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4) ||
        (trimmed.startsWith("$") && trimmed.endsWith("$") && trimmed.length > 2) ||
        (trimmed.startsWith("\\[") && trimmed.endsWith("\\]") && trimmed.length > 4) ||
        (trimmed.startsWith("\\(") && trimmed.endsWith("\\)") && trimmed.length > 4)
    val unwrapped = trimmed
        .removePrefix("$$").removeSuffix("$$")
        .removePrefix("$").removeSuffix("$")
        .removePrefix("\\[").removeSuffix("\\]")
        .removePrefix("\\(").removeSuffix("\\)")
        .trim()
    if (unwrapped.isEmpty() || unwrapped.contains('$')) return null
    if (isDelimited) {
        val looksMath = unwrapped.contains('\\') ||
            unwrapped.any { it in "=+-*/^_<>≤≥≠≈×·√" } ||
            unwrapped.length <= 16
        return unwrapped.takeIf { looksMath }
    }
    return unwrapped.takeIf { CELL_STRUCTURAL_LATEX_REGEX.containsMatchIn(it) }
}

/**
 * Returns pure LaTeX if a table cell represents a standalone math expression with structural
 * LaTeX (fractions, limits, integrals, piecewise cases, etc.) so it can render via compact KaTeX.
 */
internal fun extractStructuralMathForCell(rawCell: String): String? {
    val trimmed = rawCell.trim()
    if (trimmed.isEmpty() || !CELL_STRUCTURAL_LATEX_REGEX.containsMatchIn(trimmed)) return null
    val unwrapped = trimmed
        .removePrefix("$$").removeSuffix("$$")
        .removePrefix("$").removeSuffix("$")
        .removePrefix("\\[").removeSuffix("\\]")
        .removePrefix("\\(").removeSuffix("\\)")
        .trim()
    if (unwrapped.contains('$')) return null
    return unwrapped.takeIf { it.isNotEmpty() }
}

internal fun isMathColumn(rows: List<List<String>>, colIdx: Int): Boolean {
    val nonBlank = rows.mapNotNull { row -> row.getOrNull(colIdx)?.trim()?.takeIf { it.isNotEmpty() } }
    if (nonBlank.isEmpty()) return false
    val mathCount = nonBlank.count { extractFormulaLatex(it) != null }
    return mathCount * 2 >= nonBlank.size || nonBlank.any { extractStructuralMathForCell(it) != null }
}

internal fun shouldStackTableRows(
    headers: List<String>,
    rows: List<List<String>>,
    availableWidthDp: Float
): Boolean {
    if (headers.size >= 3 && availableWidthDp < 520f) return true
    if (headers.size == 2 && availableWidthDp < 330f) return true
    val hasWideFormula = rows.any { row ->
        row.any { cell ->
            val latex = extractFormulaLatex(cell)
            latex != null && latex.length >= 26
        }
    }
    return hasWideFormula && availableWidthDp < 440f
}

internal fun computeTableColumnWeights(
    headers: List<String>,
    rows: List<List<String>>
): List<Float> {
    val colCount = headers.size.coerceAtLeast(1)
    return (0 until colCount).map { colIdx ->
        val headerLen = headers.getOrNull(colIdx)?.length ?: 6
        val maxCellLen = rows.maxOfOrNull { row ->
            val cell = row.getOrNull(colIdx).orEmpty()
            (extractFormulaLatex(cell) ?: cell).length.coerceAtMost(42)
        } ?: 6
        val effective = maxOf(headerLen, maxCellLen).coerceIn(6, 42)
        (effective / 14f).coerceIn(0.75f, 2.2f)
    }
}

/**
 * Deterministically breaks overly dense walls of text (4+ sentences and >290 chars) into calm,
 * breathable 2-sentence paragraphs while preserving inline `$...$` math spans and decimals.
 */
internal fun splitParagraphForReadability(text: String): List<String> {
    val trimmed = text.trim()
    if (trimmed.length <= 290 || trimmed.contains('\n')) return listOf(trimmed)

    val sentences = mutableListOf<String>()
    val buf = StringBuilder()
    var inInlineMath = false
    var inDisplayMath = false
    var i = 0
    while (i < trimmed.length) {
        val ch = trimmed[i]
        val prev = if (i > 0) trimmed[i - 1] else '\u0000'
        val next = if (i + 1 < trimmed.length) trimmed[i + 1] else '\u0000'

        if (ch == '$' && prev != '\\') {
            if (next == '$' && !inInlineMath) {
                inDisplayMath = !inDisplayMath
                buf.append("$$")
                i += 2
                continue
            } else if (!inDisplayMath) {
                inInlineMath = !inInlineMath
            }
        }
        buf.append(ch)
        val isBoundary = !inInlineMath && !inDisplayMath && (ch == '.' || ch == '!' || ch == '?')
        if (isBoundary) {
            val atEnd = i == trimmed.lastIndex
            val spaceAfter = !atEnd && trimmed[i + 1].isWhitespace()
            val isDecimal = ch == '.' && prev.isDigit() && !atEnd && trimmed[i + 1].isDigit()
            if ((atEnd || spaceAfter) && !isDecimal) {
                val sentence = buf.toString().trim()
                if (sentence.isNotEmpty()) sentences.add(sentence)
                buf.setLength(0)
            }
        }
        i++
    }
    val tail = buf.toString().trim()
    if (tail.isNotEmpty()) sentences.add(tail)

    if (sentences.size < 4) return listOf(trimmed)
    return sentences.chunked(2).map { it.joinToString(" ") }
}

/**
 * Splits academic prose containing Markdown headings (`#`–`####`), tables, bullet/numbered lists,
 * blockquotes, horizontal rules, and display LaTeX (`$$...$$` or `\[...\]`) into structured blocks
 * so raw Markdown tokens such as `###` or `|---|` never leak into rendered text.
 */
fun parseAcademicMarkdownBlocks(raw: String): List<AcademicMarkdownBlock> {
    if (raw.isBlank()) return emptyList()

    val normalized = MathDelimiterSanitizer.normalizeDisplayMathDelimiters(
        raw.replace("\r\n", "\n").replace("\r", "\n")
    )
    val lines = normalized.split('\n')
    val blocks = mutableListOf<AcademicMarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            val joined = paragraphBuffer.joinToString("\n").trim()
            if (joined.isNotEmpty()) {
                val mathSplits = splitMathSegments(joined)
                for (segment in mathSplits) {
                    when (segment) {
                        is MathSegment.Prose -> {
                            val prose = segment.text.trim()
                            if (prose.isNotEmpty()) {
                                blocks.add(AcademicMarkdownBlock.Paragraph(prose))
                            }
                        }
                        is MathSegment.DisplayMath -> {
                            val latex = segment.latex.trim()
                            if (latex.isNotEmpty()) {
                                blocks.add(AcademicMarkdownBlock.DisplayMath(latex))
                            }
                        }
                    }
                }
            }
            paragraphBuffer.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        // Markdown table: header line containing '|' followed by separator row (e.g., | --- | --- |)
        if (trimmed.contains('|') &&
            i + 1 < lines.size &&
            TABLE_SEPARATOR_REGEX.matches(lines[i + 1])
        ) {
            flushParagraph()
            val headers = splitMarkdownTableRow(trimmed)
            val rows = mutableListOf<List<String>>()
            i += 2
            while (i < lines.size) {
                val rowTrimmed = lines[i].trim()
                if (rowTrimmed.isEmpty() || !rowTrimmed.contains('|')) break
                val cells = splitMarkdownTableRow(rowTrimmed)
                val normalizedCells = if (cells.size < headers.size) {
                    cells + List(headers.size - cells.size) { "" }
                } else {
                    cells.take(headers.size)
                }
                rows.add(normalizedCells)
                i++
            }
            if (headers.isNotEmpty() && rows.isNotEmpty()) {
                blocks.add(AcademicMarkdownBlock.Table(headers = headers, rows = rows))
            }
            continue
        }

        // Single-line $$...$$ display equation
        if (trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4) {
            flushParagraph()
            val inner = trimmed.removePrefix("$$").removeSuffix("$$").trim()
            if (inner.isNotEmpty()) {
                blocks.add(AcademicMarkdownBlock.DisplayMath(inner))
            }
            i++
            continue
        }

        // Multi-line $$ ... $$ display equation (with structural boundary guard)
        if (trimmed.startsWith("$$")) {
            flushParagraph()
            val mathBuf = mutableListOf<String>()
            val firstRest = trimmed.removePrefix("$$").trim()
            if (firstRest.isNotEmpty()) mathBuf.add(firstRest)
            i++
            while (i < lines.size) {
                val mLine = lines[i].trim()
                if (mLine.endsWith("$$")) {
                    val lastPart = mLine.removeSuffix("$$").trim()
                    if (lastPart.isNotEmpty()) mathBuf.add(lastPart)
                    i++
                    break
                } else if (MathDelimiterSanitizer.isHardMarkdownBoundary(lines, i)) {
                    break
                } else {
                    mathBuf.add(mLine)
                    i++
                }
            }
            val latex = MathDelimiterSanitizer.sanitizeDisplayLatex(mathBuf.joinToString("\n"))
            if (latex.isNotEmpty()) {
                blocks.add(AcademicMarkdownBlock.DisplayMath(latex))
            }
            continue
        }

        // Single-line \[...\] display equation
        if (trimmed.startsWith("\\[") && trimmed.endsWith("\\]") && trimmed.length > 4) {
            flushParagraph()
            val inner = trimmed.removePrefix("\\[").removeSuffix("\\]").trim()
            if (inner.isNotEmpty()) {
                blocks.add(AcademicMarkdownBlock.DisplayMath(inner))
            }
            i++
            continue
        }

        if (DIVIDER_REGEX.matches(line)) {
            flushParagraph()
            blocks.add(AcademicMarkdownBlock.Divider)
            i++
            continue
        }

        HEADING_REGEX.matchEntire(line)?.let { match ->
            flushParagraph()
            val level = match.groupValues[1].length
            val headingText = match.groupValues[2].trim()
            if (headingText.isNotEmpty()) {
                blocks.add(AcademicMarkdownBlock.Heading(level = level, text = headingText))
            }
            i++
            continue
        }

        BLOCKQUOTE_REGEX.matchEntire(line)?.let { match ->
            flushParagraph()
            val quoteLines = mutableListOf(match.groupValues[1].trim())
            i++
            while (i < lines.size) {
                val nextQuote = BLOCKQUOTE_REGEX.matchEntire(lines[i]) ?: break
                quoteLines.add(nextQuote.groupValues[1].trim())
                i++
            }
            val quoteText = quoteLines.filter { it.isNotEmpty() }.joinToString("\n")
            if (quoteText.isNotEmpty()) {
                blocks.add(AcademicMarkdownBlock.Blockquote(quoteText))
            }
            continue
        }

        BULLET_REGEX.matchEntire(line)?.let { match ->
            flushParagraph()
            blocks.add(AcademicMarkdownBlock.BulletItem(match.groupValues[1].trim()))
            i++
            continue
        }

        NUMBERED_REGEX.matchEntire(line)?.let { match ->
            flushParagraph()
            blocks.add(
                AcademicMarkdownBlock.NumberedItem(
                    marker = match.groupValues[1],
                    text = match.groupValues[2].trim()
                )
            )
            i++
            continue
        }

        paragraphBuffer.add(line)
        i++
    }

    flushParagraph()
    return blocks
}

fun hasMarkdownBlockSyntax(raw: String): Boolean {
    if (raw.isBlank()) return false
    val lines = raw.lines()
    return lines.indices.any { idx ->
        val line = lines[idx]
        val trimmed = line.trimStart()
        trimmed.startsWith("#") ||
            trimmed.startsWith("- ") ||
            trimmed.startsWith("* ") ||
            trimmed.startsWith("• ") ||
            trimmed.startsWith(">") ||
            trimmed.contains("$$") ||
            DIVIDER_REGEX.matches(line) ||
            NUMBERED_REGEX.matches(line) ||
            (trimmed.contains('|') && idx + 1 < lines.size && TABLE_SEPARATOR_REGEX.matches(lines[idx + 1]))
    }
}

/**
 * Renders structured academic Markdown (headings, tables, bullets, numbered badge steps,
 * blockquotes, dividers) together with native inline LaTeX and KaTeX display equations
 * using airy, textbook-grade vertical rhythm.
 */
@Composable
fun AcademicMarkdownMathText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    accentColor: Color = Color.Unspecified
) {
    val resolvedColor = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
    val resolvedAccent = if (accentColor == Color.Unspecified) MaterialTheme.colorScheme.primary else accentColor
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val blocks = remember(text) { parseAcademicMarkdownBlocks(text) }

    if (blocks.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is AcademicMarkdownBlock.Heading -> {
                    val topSpace = if (index == 0) 0.dp else 12.dp
                    if (block.level >= 3 && block.text.length <= 42) {
                        // Crisp textbook eyebrow subheading (e.g., "KEY TAKEAWAYS", "ASSUMPTIONS & PREMISES")
                        Text(
                            text = block.text.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.0.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = topSpace, bottom = 0.dp)
                        )
                    } else {
                        val headingStyle = when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = (style.lineHeight.value.takeIf { it > 0 } ?: 24f).plus(4f).sp
                            )
                            else -> MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = (style.lineHeight.value.takeIf { it > 0 } ?: 22f).plus(2f).sp
                            )
                        }
                        MathFormattedText(
                            text = block.text,
                            style = headingStyle,
                            color = resolvedColor,
                            modifier = Modifier.padding(top = topSpace, bottom = 2.dp)
                        )
                    }
                }

                is AcademicMarkdownBlock.Paragraph -> {
                    val paragraphs = remember(block.text) { splitParagraphForReadability(block.text) }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        paragraphs.forEach { chunk ->
                            MathFormattedText(
                                text = chunk,
                                style = style,
                                color = resolvedColor
                            )
                        }
                    }
                }

                is AcademicMarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = style.copy(fontWeight = FontWeight.Bold),
                            color = resolvedAccent,
                            modifier = Modifier.padding(top = 0.dp)
                        )
                        MathFormattedText(
                            text = block.text,
                            style = style,
                            color = resolvedColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is AcademicMarkdownBlock.NumberedItem -> {
                    val cleanDigit = block.marker.trimEnd('.', ')')
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            color = resolvedAccent.copy(alpha = if (isDark) 0.18f else 0.12f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, resolvedAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.size(26.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = cleanDigit,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = resolvedAccent
                                )
                            }
                        }
                        MathFormattedText(
                            text = block.text,
                            style = style,
                            color = resolvedColor,
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 2.dp)
                        )
                    }
                }

                is AcademicMarkdownBlock.Blockquote -> {
                    val quoteBg = if (isDark) {
                        ScholarCobalt.copy(alpha = 0.12f)
                    } else {
                        ScholarCobalt.copy(alpha = 0.08f)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                            .background(quoteBg)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .fillMaxHeight()
                                .background(resolvedAccent)
                        )
                        MathFormattedText(
                            text = block.text,
                            style = style,
                            color = resolvedColor,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }

                is AcademicMarkdownBlock.DisplayMath -> {
                    KatexEquationView(
                        latex = block.latex,
                        style = style,
                        color = resolvedColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    )
                }

                is AcademicMarkdownBlock.Table -> {
                    AcademicMarkdownTableView(
                        table = block,
                        style = style,
                        textColor = resolvedColor,
                        isDark = isDark
                    )
                }

                is AcademicMarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AcademicMarkdownTableView(
    table: AcademicMarkdownBlock.Table,
    style: TextStyle,
    textColor: Color,
    isDark: Boolean
) {
    val headerBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.7f else 0.9f)
    val rowDivider = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.35f else 0.45f)
    val colCount = table.headers.size.coerceAtLeast(1)
    val mathColumns = remember(table.headers, table.rows) {
        (0 until colCount).filter { isMathColumn(table.rows, it) }.toSet()
    }
    val colWeights = remember(table.headers, table.rows) {
        computeTableColumnWeights(table.headers, table.rows)
    }
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val bodyFontSize = ((style.fontSize.value.takeIf { it > 0 } ?: 15f) - 0.5f).sp
    val bodyLineHeight = ((style.lineHeight.value.takeIf { it > 0 } ?: 22f) - 1f).sp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        val stackRows = shouldStackTableRows(table.headers, table.rows, maxWidth.value)

        if (stackRows) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 1.25.dp, color = headerBorder)
                table.rows.forEachIndexed { rowIdx, row ->
                    val primaryCell = row.getOrNull(0).orEmpty()
                    val formulaIndices = (1 until colCount).filter { idx ->
                        idx in mathColumns && extractFormulaLatex(row.getOrNull(idx).orEmpty()) != null
                    }
                    val detailIndices = (1 until colCount).filter { it !in formulaIndices && !row.getOrNull(it).isNullOrBlank() }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val primaryFormula = if (0 in mathColumns) extractFormulaLatex(primaryCell) else null
                        if (primaryFormula != null) {
                            KatexEquationView(
                                latex = primaryFormula,
                                style = style,
                                color = textColor,
                                compact = true,
                                alignStart = true
                            )
                        } else if (primaryCell.isNotBlank()) {
                            MathFormattedText(
                                text = primaryCell,
                                style = style.copy(
                                    fontSize = bodyFontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = bodyLineHeight
                                ),
                                color = textColor
                            )
                        }

                        formulaIndices.forEach { idx ->
                            val latex = extractFormulaLatex(row[idx]) ?: return@forEach
                            KatexEquationView(
                                latex = latex,
                                style = style,
                                color = textColor,
                                compact = true,
                                alignStart = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            )
                        }

                        detailIndices.forEach { idx ->
                            val cellText = row[idx].trim()
                            val label = table.headers.getOrNull(idx)?.trim().orEmpty()
                            val showLabelPrefix = detailIndices.size >= 2 && label.isNotBlank()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (showLabelPrefix) {
                                    Text(
                                        text = "$label:",
                                        style = style.copy(
                                            fontSize = (bodyFontSize.value - 1f).sp,
                                            fontWeight = FontWeight.SemiBold,
                                            lineHeight = (bodyLineHeight.value - 1f).sp
                                        ),
                                        color = mutedColor
                                    )
                                }
                                MathFormattedText(
                                    text = cellText,
                                    style = style.copy(
                                        fontSize = (bodyFontSize.value - 1f).sp,
                                        lineHeight = (bodyLineHeight.value - 1f).sp
                                    ),
                                    color = mutedColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (rowIdx < table.rows.lastIndex) {
                        HorizontalDivider(color = rowDivider)
                    }
                }
                HorizontalDivider(color = headerBorder.copy(alpha = 0.55f))
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header row with exact shared column weights
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    table.headers.forEachIndexed { colIdx, header ->
                        MathFormattedText(
                            text = header,
                            style = style.copy(
                                fontSize = ((style.fontSize.value.takeIf { it > 0 } ?: 15f) - 1f).sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = textColor,
                            modifier = Modifier.weight(colWeights[colIdx])
                        )
                    }
                }
                HorizontalDivider(thickness = 1.25.dp, color = headerBorder)

                // Data rows sharing the exact same column weights as the header
                table.rows.forEachIndexed { rowIdx, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (colIdx in 0 until colCount) {
                            val cell = row.getOrNull(colIdx).orEmpty()
                            val cellFormula = remember(cell, mathColumns) {
                                if (colIdx in mathColumns) extractFormulaLatex(cell)
                                else extractStructuralMathForCell(cell)
                            }
                            Box(
                                modifier = Modifier.weight(colWeights[colIdx]),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (cellFormula != null) {
                                    KatexEquationView(
                                        latex = cellFormula,
                                        style = style,
                                        color = textColor,
                                        compact = true,
                                        alignStart = true
                                    )
                                } else {
                                    MathFormattedText(
                                        text = cell,
                                        style = style.copy(
                                            fontSize = bodyFontSize,
                                            lineHeight = bodyLineHeight
                                        ),
                                        color = if (colIdx == 0) textColor else textColor.copy(alpha = 0.92f)
                                    )
                                }
                            }
                        }
                    }
                    if (rowIdx < table.rows.lastIndex) {
                        HorizontalDivider(color = rowDivider)
                    }
                }
                HorizontalDivider(color = headerBorder.copy(alpha = 0.55f))
            }
        }
    }
}
