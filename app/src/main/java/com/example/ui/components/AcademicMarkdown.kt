package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface AcademicMarkdownBlock {
    data class Heading(val level: Int, val text: String) : AcademicMarkdownBlock
    data class Paragraph(val text: String) : AcademicMarkdownBlock
    data class BulletItem(val text: String) : AcademicMarkdownBlock
    data class NumberedItem(val marker: String, val text: String) : AcademicMarkdownBlock
    data class Blockquote(val text: String) : AcademicMarkdownBlock
    data class DisplayMath(val latex: String) : AcademicMarkdownBlock
    data object Divider : AcademicMarkdownBlock
}

private val HEADING_REGEX = Regex("""^\s{0,3}(#{1,4})\s+(.+?)\s*#*\s*$""")
private val BULLET_REGEX = Regex("""^\s*[-*•]\s+(.+)$""")
private val NUMBERED_REGEX = Regex("""^\s*(\d+[.)])\s+(.+)$""")
private val BLOCKQUOTE_REGEX = Regex("""^\s*>\s?(.*)$""")
private val DIVIDER_REGEX = Regex("""^\s*(?:---+|\*\*\*+|___+)\s*$""")

/**
 * Splits academic prose containing Markdown headings (`#`–`####`), bullet/numbered lists,
 * blockquotes, horizontal rules, and display LaTeX (`$$...$$` or `\[...\]`) into structured blocks
 * so raw Markdown tokens such as `###` never leak into rendered text.
 */
fun parseAcademicMarkdownBlocks(raw: String): List<AcademicMarkdownBlock> {
    if (raw.isBlank()) return emptyList()

    val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
    val lines = normalized.split('\n')
    val blocks = mutableListOf<AcademicMarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            val joined = paragraphBuffer.joinToString("\n").trim()
            if (joined.isNotEmpty()) {
                // Split out inline-embedded display math inside paragraph buffers safely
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

        // Multi-line $$ ... $$ display equation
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
                } else {
                    mathBuf.add(mLine)
                    i++
                }
            }
            val latex = mathBuf.joinToString("\n").trim()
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
    return raw.lineSequence().any { line ->
        val trimmed = line.trimStart()
        trimmed.startsWith("#") ||
            trimmed.startsWith("- ") ||
            trimmed.startsWith("* ") ||
            trimmed.startsWith("• ") ||
            trimmed.startsWith(">") ||
            DIVIDER_REGEX.matches(line) ||
            NUMBERED_REGEX.matches(line)
    }
}

/**
 * Renders structured academic Markdown (headings, bullets, numbered lists, blockquotes, dividers)
 * together with native inline LaTeX and KaTeX display equations.
 */
@Composable
fun AcademicMarkdownMathText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified
) {
    val resolvedColor = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
    val blocks = remember(text) { parseAcademicMarkdownBlocks(text) }

    if (blocks.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEachIndexed { index, block ->
            when (block) {
                is AcademicMarkdownBlock.Heading -> {
                    val topSpace = if (index == 0) 0.dp else 10.dp
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = (style.lineHeight.value.takeIf { it > 0 } ?: 24f).plus(4f).sp
                        )
                        2 -> MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = (style.lineHeight.value.takeIf { it > 0 } ?: 22f).plus(2f).sp
                        )
                        else -> MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = ((style.fontSize.value.takeIf { it > 0 } ?: 16f) + 0.5f).sp,
                            lineHeight = ((style.lineHeight.value.takeIf { it > 0 } ?: 24f) - 1f).sp
                        )
                    }
                    MathFormattedText(
                        text = block.text,
                        style = headingStyle,
                        color = if (block.level <= 2) resolvedColor else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = topSpace, bottom = 2.dp)
                    )
                }

                is AcademicMarkdownBlock.Paragraph -> {
                    MathFormattedText(
                        text = block.text,
                        style = style,
                        color = resolvedColor,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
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
                            color = MaterialTheme.colorScheme.primary,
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            style = style.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        MathFormattedText(
                            text = block.text,
                            style = style,
                            color = resolvedColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is AcademicMarkdownBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        MathFormattedText(
                            text = block.text,
                            style = style,
                            color = resolvedColor,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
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
                            .padding(vertical = 4.dp)
                    )
                }

                is AcademicMarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }
    }
}
