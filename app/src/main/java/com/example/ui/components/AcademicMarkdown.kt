package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.example.domain.math.MathDelimiterSanitizer
import com.example.ui.theme.EditorialSpacing
import com.example.ui.theme.ScholarCobalt
import com.example.ui.theme.StixTwoMathFontFamily
import com.example.ui.theme.scaledRelativeTo
import com.example.ui.theme.withEditorialLineHeight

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
private val CELL_STRUCTURAL_LATEX_REGEX = Regex(
    """\\(?:[dt]?frac|sqrt|int|iint|iiint|oint|sum|prod|lim|begin|binom|xrightarrow|rightleftharpoons|cases|matrix|pmatrix|bmatrix)(?![A-Za-z])"""
)

/**
 * Splits a Markdown table row into trimmed cells while preserving escaped pipes (`\|`)
 * and stripping accidental repeated outer pipes (`||`, `| |`).
 */
internal fun splitMarkdownTableRow(rowLine: String): List<String> {
    val trimmed = MathDelimiterSanitizer.stripOuterTablePipes(rowLine)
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

data class TableColumnMetrics(
    val colIndex: Int,
    val header: String,
    val maxContentLength: Int,
    val isMath: Boolean,
    val minWidthDp: Float,
    val contentWeight: Float
)

internal fun computeDynamicColumnMetrics(
    headers: List<String>,
    rows: List<List<String>>
): List<TableColumnMetrics> {
    val colCount = headers.size.coerceAtLeast(1)
    return (0 until colCount).map { colIdx ->
        val header = headers.getOrNull(colIdx).orEmpty()
        val isMath = isMathColumn(rows, colIdx)
        val headerLen = header.trim().length
        val maxCellLen = rows.maxOfOrNull { row ->
            val cell = row.getOrNull(colIdx).orEmpty().trim()
            val latex = extractFormulaLatex(cell) ?: extractStructuralMathForCell(cell)
            (latex ?: cell.removePrefix("$").removeSuffix("$")).length
        } ?: 0
        val effectiveLen = maxOf(headerLen, maxCellLen)
        // Continuous, dynamic minimum width derived from character metrics and cell padding
        val minWidth = maxOf(48f, (effectiveLen * 5.5f) + 16f).coerceIn(48f, 220f)
        val weight = (effectiveLen.toFloat() / 12f).coerceIn(0.75f, 2.8f)
        TableColumnMetrics(
            colIndex = colIdx,
            header = header,
            maxContentLength = effectiveLen,
            isMath = isMath,
            minWidthDp = minWidth,
            contentWeight = weight
        )
    }
}

internal fun computeDynamicTableWidth(metrics: List<TableColumnMetrics>): Float {
    if (metrics.isEmpty()) return 0f
    val colsWidth = metrics.sumOf { it.minWidthDp.toDouble() }.toFloat()
    val spacingWidth = (metrics.size - 1) * 12f
    val paddingWidth = 28f // 14dp start + 14dp end
    return colsWidth + spacingWidth + paddingWidth
}

internal fun computeTableColumnWeights(
    headers: List<String>,
    rows: List<List<String>>
): List<Float> {
    return computeDynamicColumnMetrics(headers, rows).map { it.contentWeight }
}

internal fun shouldStackTableRows(
    headers: List<String>,
    rows: List<List<String>>,
    availableWidthDp: Float
): Boolean {
    if (headers.isEmpty() || rows.isEmpty() || headers.size <= 1) return false
    val metrics = computeDynamicColumnMetrics(headers, rows)
    val totalRequiredWidth = computeDynamicTableWidth(metrics)
    if (totalRequiredWidth <= availableWidthDp) return false

    // Only stack into cards if the table exceeds available width AND contains long prose / narrative
    // text or wide multi-term mathematical derivations where vertical cards are more readable than a wide grid.
    // Concise tables (such as electrical quantities, SI units, symbols, or periodic properties)
    // always preserve their authentic 2D table grid structure with horizontal scrolling.
    val hasLongDescriptiveContent = rows.any { row ->
        row.any { cell ->
            val clean = cell.removePrefix("$").removeSuffix("$").trim()
            clean.length >= 26 || (clean.length >= 20 && clean.contains(' '))
        }
    }
    return hasLongDescriptiveContent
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
            MathDelimiterSanitizer.isMarkdownTableSeparator(lines[i + 1])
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
            (trimmed.contains('|') && idx + 1 < lines.size && MathDelimiterSanitizer.isMarkdownTableSeparator(lines[idx + 1]))
    }
}

private enum class AcademicStatementKind {
    PROOF,
    THEOREM
}

private data class ParsedAcademicStatement(
    val kind: AcademicStatementKind,
    val label: String,
    val body: String,
    val hasQedTombstone: Boolean
)

private val FORMAL_STATEMENT_PARAGRAPH_REGEX = Regex(
    """^\s*(?:\*\*)?(Theorem|Lemma|Proposition|Corollary|Axiom|Definition|Proof|Derivation)((?:\s+[A-Za-z0-9.()]+){0,3}(?:\s*\([^)]+\))?)\s*(?:\*\*)?\s*([.:])\s*(?:\*\*)?\s*([\s\S]+)$""",
    RegexOption.IGNORE_CASE
)
private val PROOF_HEADING_REGEX = Regex("""^(?:Proof|Derivation)\b""", RegexOption.IGNORE_CASE)
private val TRAILING_QED_REGEX = Regex("""(?:\s*(?:Q\.E\.D\.?|∎|□|\\square|\\blacksquare))\s*$""", RegexOption.IGNORE_CASE)

private fun parseFormalAcademicStatement(text: String): ParsedAcademicStatement? {
    val match = FORMAL_STATEMENT_PARAGRAPH_REGEX.matchEntire(text.trim()) ?: return null
    val keyword = match.groupValues[1].trim()
    val qualifier = match.groupValues[2].trim()
    val rawBody = match.groupValues[4].trim()
    if (rawBody.isEmpty()) return null

    val isProof = keyword.equals("Proof", ignoreCase = true) ||
        keyword.equals("Derivation", ignoreCase = true)
    val label = buildString {
        append(keyword.replaceFirstChar { it.uppercase() })
        if (qualifier.isNotEmpty()) {
            append(' ')
            append(qualifier)
        }
    }
    val hasQed = isProof && TRAILING_QED_REGEX.containsMatchIn(rawBody)
    val cleanedBody = if (hasQed) {
        TRAILING_QED_REGEX.replace(rawBody, "").trim()
    } else {
        rawBody
    }
    return ParsedAcademicStatement(
        kind = if (isProof) AcademicStatementKind.PROOF else AcademicStatementKind.THEOREM,
        label = label,
        body = cleanedBody,
        hasQedTombstone = hasQed
    )
}

private fun editorialBlockSpacing(
    prev: AcademicMarkdownBlock?,
    current: AcademicMarkdownBlock
): Dp {
    if (prev == null) return 0.dp
    return when {
        current is AcademicMarkdownBlock.Heading -> EditorialSpacing.PreHeadingGap
        prev is AcademicMarkdownBlock.Heading -> EditorialSpacing.HeadingToBodyGap
        current is AcademicMarkdownBlock.DisplayMath || prev is AcademicMarkdownBlock.DisplayMath ->
            EditorialSpacing.DisplayMathVertical
        (prev is AcademicMarkdownBlock.BulletItem && current is AcademicMarkdownBlock.BulletItem) ||
            (prev is AcademicMarkdownBlock.NumberedItem && current is AcademicMarkdownBlock.NumberedItem) ->
            EditorialSpacing.ListItemGap
        else -> EditorialSpacing.ParagraphGap
    }
}

private sealed interface MarkdownRenderNode {
    data class Single(val block: AcademicMarkdownBlock) : MarkdownRenderNode
    data class ProofSection(
        val heading: AcademicMarkdownBlock.Heading,
        val bodyBlocks: List<AcademicMarkdownBlock>,
        val endsWithQed: Boolean
    ) : MarkdownRenderNode
}

private fun buildMarkdownRenderNodes(blocks: List<AcademicMarkdownBlock>): List<MarkdownRenderNode> {
    val nodes = mutableListOf<MarkdownRenderNode>()
    var i = 0
    while (i < blocks.size) {
        val block = blocks[i]
        if (block is AcademicMarkdownBlock.Heading && PROOF_HEADING_REGEX.containsMatchIn(block.text.trim())) {
            val proofBody = mutableListOf<AcademicMarkdownBlock>()
            var j = i + 1
            while (j < blocks.size) {
                val candidate = blocks[j]
                if (candidate is AcademicMarkdownBlock.Heading || candidate is AcademicMarkdownBlock.Divider) break
                proofBody.add(candidate)
                j++
            }
            if (proofBody.isNotEmpty()) {
                var endsWithQed = false
                val cleanedBody = proofBody.mapIndexed { idx, b ->
                    if (idx == proofBody.lastIndex && b is AcademicMarkdownBlock.Paragraph &&
                        TRAILING_QED_REGEX.containsMatchIn(b.text)
                    ) {
                        endsWithQed = true
                        val stripped = TRAILING_QED_REGEX.replace(b.text, "").trim()
                        if (stripped.isNotEmpty()) b.copy(text = stripped) else null
                    } else {
                        b
                    }
                }.filterNotNull()
                nodes.add(
                    MarkdownRenderNode.ProofSection(
                        heading = block,
                        bodyBlocks = cleanedBody,
                        endsWithQed = endsWithQed || proofBody.any { it is AcademicMarkdownBlock.DisplayMath }
                    )
                )
                i = j
                continue
            }
        }
        nodes.add(MarkdownRenderNode.Single(block))
        i++
    }
    return nodes
}

/**
 * Renders structured academic Markdown (headings, proofs, theorems, tables, bullets,
 * numbered steps, blockquotes, dividers) together with native inline LaTeX and KaTeX
 * display equations using textbook-grade Gestalt vertical rhythm.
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
    val renderNodes = remember(blocks) { buildMarkdownRenderNodes(blocks) }

    if (renderNodes.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        var prevBlock: AcademicMarkdownBlock? = null
        renderNodes.forEachIndexed { idx, node ->
            when (node) {
                is MarkdownRenderNode.Single -> {
                    val topGap = editorialBlockSpacing(prevBlock, node.block)
                    if (topGap > 0.dp) {
                        Spacer(modifier = Modifier.height(topGap))
                    }
                    RenderAcademicMarkdownBlock(
                        block = node.block,
                        hasPrevious = idx > 0,
                        style = style,
                        resolvedColor = resolvedColor,
                        resolvedAccent = resolvedAccent,
                        isDark = isDark
                    )
                    prevBlock = node.block
                }

                is MarkdownRenderNode.ProofSection -> {
                    val topGap = if (prevBlock != null) EditorialSpacing.ProofBlockVertical else 0.dp
                    if (topGap > 0.dp) {
                        Spacer(modifier = Modifier.height(topGap))
                    }
                    RenderProofSectionBlock(
                        section = node,
                        style = style,
                        resolvedColor = resolvedColor,
                        resolvedAccent = resolvedAccent,
                        isDark = isDark
                    )
                    prevBlock = node.bodyBlocks.lastOrNull() ?: node.heading
                }
            }
        }
    }
}

@Composable
private fun RenderProofSectionBlock(
    section: MarkdownRenderNode.ProofSection,
    style: TextStyle,
    resolvedColor: Color,
    resolvedAccent: Color,
    isDark: Boolean
) {
    val railColor = resolvedAccent.copy(alpha = if (isDark) 0.52f else 0.42f)
    val proofBodyStyle = style.withEditorialLineHeight(1.62f)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(EditorialSpacing.HeadingToBodyGap)
    ) {
        MathFormattedText(
            text = section.heading.text,
            style = proofBodyStyle.copy(
                fontFamily = StixTwoMathFontFamily,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.SemiBold
            ),
            color = resolvedAccent
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(1.dp))
                    .background(railColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, top = 2.dp, bottom = 2.dp)
            ) {
                var prev: AcademicMarkdownBlock? = null
                section.bodyBlocks.forEach { block ->
                    val gap = editorialBlockSpacing(prev, block)
                    if (gap > 0.dp) {
                        Spacer(modifier = Modifier.height(gap))
                    }
                    RenderAcademicMarkdownBlock(
                        block = block,
                        hasPrevious = prev != null,
                        style = proofBodyStyle,
                        resolvedColor = resolvedColor,
                        resolvedAccent = resolvedAccent,
                        isDark = isDark
                    )
                    prev = block
                }
                if (section.endsWithQed) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        Text(
                            text = "∎",
                            style = proofBodyStyle.copy(fontFamily = StixTwoMathFontFamily),
                            color = resolvedAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderAcademicMarkdownBlock(
    block: AcademicMarkdownBlock,
    hasPrevious: Boolean,
    style: TextStyle,
    resolvedColor: Color,
    resolvedAccent: Color,
    isDark: Boolean
) {
    when (block) {
        is AcademicMarkdownBlock.Heading -> {
            val hasMathSyntax = block.text.contains('$') ||
                block.text.contains('\\') ||
                block.text.contains('_') ||
                block.text.contains('^')
            if (block.level >= 3 && block.text.length <= 42 && !hasMathSyntax) {
                Text(
                    text = block.text.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = EditorialSpacing.EyebrowTracking
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val headingStyle = when (block.level) {
                    1 -> MaterialTheme.typography.titleLarge.scaledRelativeTo(
                        referenceBodyStyle = style,
                        lineHeightRatio = 1.35f
                    ).copy(fontWeight = FontWeight.Bold)
                    else -> MaterialTheme.typography.titleMedium.scaledRelativeTo(
                        referenceBodyStyle = style,
                        lineHeightRatio = 1.38f
                    ).copy(fontWeight = FontWeight.Bold)
                }
                MathFormattedText(
                    text = block.text,
                    style = headingStyle,
                    color = resolvedColor
                )
            }
        }

        is AcademicMarkdownBlock.Paragraph -> {
            val statement = remember(block.text) { parseFormalAcademicStatement(block.text) }
            if (statement != null) {
                when (statement.kind) {
                    AcademicStatementKind.PROOF -> {
                        val railColor = resolvedAccent.copy(alpha = if (isDark) 0.52f else 0.42f)
                        val proofStyle = style.withEditorialLineHeight(1.62f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(railColor)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${statement.label}.",
                                    style = proofStyle.copy(
                                        fontFamily = StixTwoMathFontFamily,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = resolvedAccent
                                )
                                val paragraphs = remember(statement.body) { splitParagraphForReadability(statement.body) }
                                Column(verticalArrangement = Arrangement.spacedBy(EditorialSpacing.ParagraphGap)) {
                                    paragraphs.forEach { chunk ->
                                        MathFormattedText(
                                            text = chunk,
                                            style = proofStyle,
                                            color = resolvedColor
                                        )
                                    }
                                }
                                if (statement.hasQedTombstone) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Text(
                                            text = "∎",
                                            style = proofStyle.copy(fontFamily = StixTwoMathFontFamily),
                                            color = resolvedAccent
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AcademicStatementKind.THEOREM -> {
                        val bg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.28f else 0.36f)
                        val theoremStyle = style.withEditorialLineHeight(1.58f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp))
                                .background(bg)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .background(resolvedAccent)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(
                                        horizontal = EditorialSpacing.CalloutPaddingH,
                                        vertical = EditorialSpacing.CalloutPaddingV
                                    ),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = statement.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = EditorialSpacing.EyebrowTracking
                                    ),
                                    color = resolvedAccent
                                )
                                val paragraphs = remember(statement.body) { splitParagraphForReadability(statement.body) }
                                Column(verticalArrangement = Arrangement.spacedBy(EditorialSpacing.ParagraphGap)) {
                                    paragraphs.forEach { chunk ->
                                        MathFormattedText(
                                            text = chunk,
                                            style = theoremStyle,
                                            color = resolvedColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val paragraphs = remember(block.text) { splitParagraphForReadability(block.text) }
                Column(verticalArrangement = Arrangement.spacedBy(EditorialSpacing.ParagraphGap)) {
                    paragraphs.forEach { chunk ->
                        MathFormattedText(
                            text = chunk,
                            style = style,
                            color = resolvedColor
                        )
                    }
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
                    color = resolvedAccent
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
                    .padding(top = if (hasPrevious) 2.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    color = resolvedAccent.copy(alpha = if (isDark) 0.18f else 0.12f),
                    shape = CircleShape,
                    modifier = Modifier.size(EditorialSpacing.StepBadgeSize)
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
                        .padding(
                            horizontal = EditorialSpacing.CalloutPaddingH,
                            vertical = EditorialSpacing.CalloutPaddingV
                        )
                )
            }
        }

        is AcademicMarkdownBlock.DisplayMath -> {
            EditorialDisplayMathBand(
                latex = block.latex,
                style = style,
                color = resolvedColor,
                modifier = Modifier.fillMaxWidth()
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
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(vertical = 8.dp)
            )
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
    val metrics = remember(table.headers, table.rows) {
        computeDynamicColumnMetrics(table.headers, table.rows)
    }
    val colWeights = remember(metrics) {
        metrics.map { it.contentWeight }
    }
    val totalRequiredWidth = remember(metrics) {
        computeDynamicTableWidth(metrics)
    }
    val bodyFontSize = ((style.fontSize.value.takeIf { it > 0 } ?: 15f) - 0.5f).sp
    val bodyLineHeight = ((style.lineHeight.value.takeIf { it > 0 } ?: 22f) - 1f).sp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        val stackRows = shouldStackTableRows(table.headers, table.rows, maxWidth.value)

        if (stackRows) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                table.rows.forEach { row ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.32f else 0.40f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val primaryCell = row.getOrNull(0).orEmpty()
                            val primaryHeader = table.headers.getOrNull(0)?.trim().orEmpty()
                            if (primaryCell.isNotBlank()) {
                                if (primaryHeader.isNotBlank() && primaryHeader.length <= 22) {
                                    Text(
                                        text = primaryHeader.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val primaryFormula = if (0 in mathColumns) extractFormulaLatex(primaryCell) else null
                                if (primaryFormula != null) {
                                    KatexEquationView(
                                        latex = primaryFormula,
                                        style = style,
                                        color = textColor,
                                        compact = true,
                                        alignStart = true
                                    )
                                } else {
                                    MathFormattedText(
                                        text = primaryCell,
                                        style = style.copy(
                                            fontSize = ((style.fontSize.value.takeIf { it > 0 } ?: 15f) + 1f).sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = bodyLineHeight
                                        ),
                                        color = textColor
                                    )
                                }
                            }

                            for (colIdx in 1 until colCount) {
                                val cell = row.getOrNull(colIdx).orEmpty().trim()
                                if (cell.isBlank()) continue
                                val header = table.headers.getOrNull(colIdx)?.trim().orEmpty()
                                val cellFormula = if (colIdx in mathColumns) extractFormulaLatex(cell) else extractStructuralMathForCell(cell)

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (header.isNotBlank()) {
                                        Text(
                                            text = header.uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.6.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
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
                                            color = textColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val needsHorizontalScroll = totalRequiredWidth > maxWidth.value
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.22f else 0.24f),
                modifier = Modifier.fillMaxWidth()
            ) {
                val scrollModifier = if (needsHorizontalScroll) {
                    Modifier.horizontalScroll(rememberScrollState())
                } else {
                    Modifier.fillMaxWidth()
                }
                Column(
                    modifier = scrollModifier.then(
                        if (needsHorizontalScroll) Modifier.widthIn(min = totalRequiredWidth.dp) else Modifier
                    )
                ) {
                    // Header row with distinct styling
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.55f else 0.75f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        table.headers.forEachIndexed { colIdx, header ->
                            val colModifier = if (needsHorizontalScroll) {
                                Modifier.width(metrics[colIdx].minWidthDp.dp)
                            } else {
                                Modifier.weight(colWeights[colIdx])
                            }
                            Box(
                                modifier = colModifier,
                                contentAlignment = Alignment.CenterStart
                            ) {
                                MathFormattedText(
                                    text = header,
                                    style = style.copy(
                                        fontSize = ((style.fontSize.value.takeIf { it > 0 } ?: 15f) - 1f).sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.3.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = headerBorder)

                    // Data rows with optional alternating row background
                    table.rows.forEachIndexed { rowIdx, row ->
                        val rowBg = if (rowIdx % 2 == 1) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.18f else 0.28f)
                        } else {
                            Color.Transparent
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (colIdx in 0 until colCount) {
                                val cell = row.getOrNull(colIdx).orEmpty()
                                val cellFormula = remember(cell, mathColumns) {
                                    if (colIdx in mathColumns) extractFormulaLatex(cell)
                                    else extractStructuralMathForCell(cell)
                                }
                                val colModifier = if (needsHorizontalScroll) {
                                    Modifier.width(metrics[colIdx].minWidthDp.dp)
                                } else {
                                    Modifier.weight(colWeights[colIdx])
                                }
                                Box(
                                    modifier = colModifier,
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
                            HorizontalDivider(thickness = 0.5.dp, color = rowDivider)
                        }
                    }
                }
            }
        }
    }
}
