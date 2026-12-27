package dev.sprig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SpendingChart(spending: DailySpending) {
    val days = spending.totals
    val start = spending.start
    val dates = LocalPreferences.current.dateStyle
    var selected by remember(start, days.size) { mutableStateOf<Int?>(null) }
    val day = selected
    val label = if (day == null) "Total spent" else dates.format(start.plusDays(day.toLong()))
    val value = displayMoney(if (day == null) days.sum() else days[day])
    val accent = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val peak = days.max().coerceAtLeast(1L)

    Panel {
        Heading(if (spending.endsToday) "Last 30 days" else "Daily spending")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = Muted, fontSize = 14.sp)
            Text(value, fontWeight = FontWeight.SemiBold, color = accent, fontSize = 19.sp)
        }
        Canvas(
            Modifier.fillMaxWidth().height(112.dp)
                .semantics {
                    contentDescription = if (spending.endsToday) {
                        "Daily spending over the last 30 days. Tap a bar for details."
                    } else {
                        "Daily spending for the selected month. Tap a bar for details."
                    }
                }
                .pointerInput(start, days.size) {
                    detectTapGestures { point ->
                        val index = (point.x / size.width * days.size).toInt().coerceIn(days.indices)
                        selected = index.takeUnless { it == selected }
                    }
                }
        ) {
            val step = size.width / days.size
            val barWidth = step * .67f
            for (i in 0..3) {
                val y = size.height * i / 3
                drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            days.forEachIndexed { index, amount ->
                val height = (size.height * amount / peak).coerceAtLeast(3.dp.toPx())
                val tint = when {
                    index == day -> accent
                    amount == 0L -> grid
                    day != null -> accent.copy(alpha = .35f)
                    else -> accent.copy(alpha = .82f)
                }
                drawRoundRect(
                    tint, Offset(index * step + (step - barWidth) / 2, size.height - height),
                    Size(barWidth, height), CornerRadius(barWidth / 2)
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (index in listOf(0, days.size / 3, days.size * 2 / 3, days.lastIndex)) {
                Text(
                    if (spending.endsToday && index == days.lastIndex) "Today"
                    else dates.format(start.plusDays(index.toLong()), short = true),
                    color = Muted, fontSize = 12.sp
                )
            }
        }
    }
}
