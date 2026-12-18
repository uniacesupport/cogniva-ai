package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.ui.theme.StixTwoMathFontFamily

enum class StemSymbolCategory(
    val label: String,
    val symbols: List<String>
) {
    CORE_MATH(
        label = "Math",
        symbols = listOf(
            "√", "∛", "π", "θ", "∞", "≤", "≥", "≠", "≈",
            "±", "×", "÷", "∑", "∫", "∂", "Δ", "α", "β", "⊥"
        )
    ),
    POWERS_TRIG(
        label = "Powers & Trig",
        symbols = listOf(
            "²", "³", "ⁿ", "⁻¹", "()/()", "sin()", "cos()", "tan()", "log()", "()", "[]", "||"
        )
    ),
    PHYSICS_ENG(
        label = "Physics & Eng",
        symbols = listOf(
            "Ω", "μ", "λ", "ω", "→", "°", "∝", "·", "⁻¹"
        )
    )
}

data class StemCursorResult(
    val text: String,
    val cursorOffset: Int
)

/**
 * Pure Kotlin cursor-aware STEM symbol and template insertion helper.
 * Inserts at the current caret or replaces the selected span, placing the cursor
 * inside function parentheses, fraction numerators, or brackets automatically.
 */
object StemTextEditor {

    private val CARET_INSIDE_FIRST_PARENS = setOf("()/()", "sin()", "cos()", "tan()", "log()")
    private val CARET_INSIDE_WRAPPER = setOf("()", "[]", "||")

    fun insertAt(
        text: String,
        selectionStart: Int,
        selectionEnd: Int,
        insertion: String
    ): StemCursorResult {
        val safeStart = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val safeEnd = maxOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val prefix = text.substring(0, safeStart)
        val selected = text.substring(safeStart, safeEnd)
        val suffix = text.substring(safeEnd)

        val nextText: String
        val nextCursor: Int

        when {
            insertion == "()/()" && selected.isNotEmpty() -> {
                nextText = "$prefix($selected)/()$suffix"
                nextCursor = safeStart + selected.length + 4 // inside denominator ()
            }
            insertion in CARET_INSIDE_FIRST_PARENS -> {
                if (selected.isNotEmpty() && insertion.endsWith("()") && insertion != "()/()") {
                    val fnPrefix = insertion.removeSuffix("()")
                    nextText = "$prefix$fnPrefix($selected)$suffix"
                    nextCursor = safeStart + fnPrefix.length + 1 + selected.length + 1
                } else {
                    nextText = "$prefix$insertion$suffix"
                    val openIdx = insertion.indexOf('(')
                    nextCursor = if (openIdx >= 0) safeStart + openIdx + 1 else safeStart + insertion.length
                }
            }
            insertion in CARET_INSIDE_WRAPPER -> {
                val openChar = insertion.first()
                val closeChar = insertion.last()
                if (selected.isNotEmpty()) {
                    nextText = "$prefix$openChar$selected$closeChar$suffix"
                    nextCursor = safeStart + 1 + selected.length + 1
                } else {
                    nextText = "$prefix$insertion$suffix"
                    nextCursor = safeStart + 1
                }
            }
            else -> {
                nextText = "$prefix$insertion$suffix"
                nextCursor = safeStart + insertion.length
            }
        }

        return StemCursorResult(
            text = nextText,
            cursorOffset = nextCursor.coerceIn(0, nextText.length)
        )
    }
}

fun insertSymbolIntoFieldValue(
    current: TextFieldValue,
    symbol: String
): TextFieldValue {
    val res = StemTextEditor.insertAt(
        text = current.text,
        selectionStart = current.selection.start,
        selectionEnd = current.selection.end,
        insertion = symbol
    )
    return current.copy(
        text = res.text,
        selection = TextRange(res.cursorOffset)
    )
}

@Composable
fun ContextualStemMathToolbar(
    onInsertSymbol: (String) -> Unit,
    modifier: Modifier = Modifier,
    collapsible: Boolean = true,
    initiallyExpanded: Boolean = false
) {
    var expanded by rememberSaveable { mutableStateOf(!collapsible || initiallyExpanded) }
    var selectedCategory by rememberSaveable { mutableStateOf(StemSymbolCategory.CORE_MATH) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (collapsible) {
            Surface(
                onClick = { expanded = !expanded },
                shape = RoundedCornerShape(10.dp),
                color = if (expanded) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                },
                border = BorderStroke(
                    1.dp,
                    if (expanded) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("stem_toolbar_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Functions,
                        contentDescription = null,
                        tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (expanded) "Hide STEM Symbols" else "STEM Symbols",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Collapse STEM toolbar" else "Expand STEM toolbar",
                        tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StemSymbolCategory.entries.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = {
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("stem_category_${category.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedCategory.symbols.forEach { symbol ->
                        AssistChip(
                            onClick = { onInsertSymbol(symbol) },
                            label = {
                                Text(
                                    text = symbol,
                                    fontFamily = StixTwoMathFontFamily,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("math_symbol_$symbol")
                        )
                    }
                }
            }
        }
    }
}
