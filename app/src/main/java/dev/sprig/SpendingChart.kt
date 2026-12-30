package dev.sprig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    val selectedBar = DetailAccent
    val grid = MaterialTheme.colorScheme.outlineVariant
    val peak = days.max().coerceAtLeast(1L)
    val previous = if (day == null) days.lastIndex else day - 1
    val next = if (day == null) 0 else day + 1
    val previousLabel = if (day == null) "Show last day" else "Previous day"
    val nextLabel = if (day == null) "Show first day" else "Next day"

    Panel {
        Heading(if (spending.endsToday) "Last 30 days" else "Daily spending")
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text(value, fontWeight = FontWeight.SemiBold, color = accent, fontSize = 19.sp)
        }
        Canvas(
            Modifier.fillMaxWidth().height(112.dp)
                .semantics {
                    contentDescription = "Daily spending chart"
                    stateDescription = "$label, $value"
                    customActions = buildList {
                        if (previous in days.indices) add(CustomAccessibilityAction(previousLabel) {
                            selected = previous
                            true
                        })
                        if (next in days.indices) add(CustomAccessibilityAction(nextLabel) {
                            selected = next
                            true
                        })
                        if (day != null) add(CustomAccessibilityAction("Show total") {
                            selected = null
                            true
                        })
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
                    index == day -> selectedBar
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
            Text(dates.format(start, short = true), color = Muted, fontSize = 12.sp)
            Text(
                if (spending.endsToday) "Today" else dates.format(start.plusDays(days.lastIndex.toLong()), short = true),
                color = Muted, fontSize = 12.sp
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { selected = previous },
                enabled = previous in days.indices
            ) {
                Icon(Icons.Rounded.ChevronLeft, previousLabel)
            }
            if (day == null) {
                Text("Browse days", Modifier.weight(1f), color = Muted, textAlign = TextAlign.Center)
            } else {
                TextButton(onClick = { selected = null }, modifier = Modifier.weight(1f)) {
                    Text("Show total")
                }
            }
            IconButton(
                onClick = { selected = next },
                enabled = next in days.indices
            ) {
                Icon(Icons.Rounded.ChevronRight, nextLabel)
            }
        }
    }
}
