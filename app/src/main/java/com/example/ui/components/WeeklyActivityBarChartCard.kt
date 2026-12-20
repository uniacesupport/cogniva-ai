package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.engine.DailyStudyGoalState
import com.example.ui.theme.cognivaColors

/**
 * Displays a 7-day vertical bar chart built strictly from real logged activity timestamps,
 * including a dashed daily goal target line and real current/best streak counters.
 */
@Composable
fun WeeklyActivityBarChartCard(
    goalState: DailyStudyGoalState,
    modifier: Modifier = Modifier
) {
    val semantic = MaterialTheme.cognivaColors
    val points = goalState.dailyActivityLast7
    val maxVal = maxOf(goalState.dailyGoal, points.maxOfOrNull { it.count } ?: 1, 1)
    val barFillColor = MaterialTheme.colorScheme.primary
    val metColor = semantic.verified
    val emptyBarColor = MaterialTheme.colorScheme.surfaceVariant
    val goalLineColor = semantic.partial.copy(alpha = 0.7f)
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "weekly_chart_reveal"
    )

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("weekly_activity_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Weekly Activity",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${goalState.totalLast7Days} logged activities · Goal ${goalState.dailyGoal}/day",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (goalState.currentStreakDays > 0) semantic.partialContainer else semantic.unverifiedContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = if (goalState.currentStreakDays > 0) semantic.partial else semantic.unverified,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${goalState.currentStreakDays}d streak",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (goalState.currentStreakDays > 0) semantic.partial else semantic.unverified
                        )
                    }
                }
            }

            if (points.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(116.dp)
                ) {
                    val chartHeight = size.height
                    val goalY = chartHeight - ((goalState.dailyGoal.toFloat() / maxVal.toFloat()) * chartHeight)
                        .coerceIn(2f, chartHeight - 2f)

                    drawLine(
                        color = goalLineColor,
                        start = Offset(0f, goalY),
                        end = Offset(size.width, goalY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )

                    val slotWidth = size.width / points.size
                    val barWidth = (slotWidth * 0.48f).coerceAtMost(34.dp.toPx())
                    val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                    points.forEachIndexed { idx, point ->
                        val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                        drawRoundRect(
                            color = emptyBarColor,
                            topLeft = Offset(left, 0f),
                            size = Size(barWidth, chartHeight),
                            cornerRadius = corner
                        )
                        if (point.count > 0) {
                            val ratio = (point.count.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
                            val barH = chartHeight * ratio * animProgress
                            drawRoundRect(
                                color = if (point.goalMet) metColor else barFillColor,
                                topLeft = Offset(left, chartHeight - barH),
                                size = Size(barWidth, barH),
                                cornerRadius = corner
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    points.forEach { point ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "${point.count}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (point.isToday) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    point.goalMet -> semantic.verified
                                    point.isToday -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = point.dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (point.isToday) FontWeight.Bold else FontWeight.Normal,
                                color = if (point.isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Best streak: ${goalState.longestStreakDays} day${if (goalState.longestStreakDays == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Dashed line = daily goal",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.partial
                    )
                }
            }
        }
    }
}
