package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

internal data class RepeatOptions(
    val frequency: RepeatFrequency? = null,
    val endDay: Long? = null
) : java.io.Serializable {
    fun valid(day: Long, editing: Boolean): Boolean =
        frequency == null || ((endDay == null || endDay >= day) && (!editing || day > LocalDate.now().toEpochDay()))

    fun change(entry: Entry, previous: RecurringSchedule?): LedgerChange =
        if (frequency == null) LedgerChange.SaveEntry(entry)
        else LedgerChange.SaveSchedule(RecurringSchedule.from(entry, frequency, endDay, previous), previous)
}

@Composable
internal fun rememberRepeatOptions(schedule: RecurringSchedule?, startRepeating: Boolean) = rememberSaveable {
    mutableStateOf(RepeatOptions(
        schedule?.frequency ?: RepeatFrequency.MONTHLY.takeIf { startRepeating }, schedule?.endDay
    ))
}

@Composable
internal fun RepeatFields(
    day: Long,
    changeDate: (LocalDate) -> Unit,
    options: RepeatOptions,
    editing: Boolean,
    required: Boolean = editing,
    update: (RepeatOptions) -> Unit
) {
    val date = LocalDate.ofEpochDay(day)
    val frequency = options.frequency
    val end = options.endDay?.let(LocalDate::ofEpochDay)
    val choices = RepeatFrequency.entries.map { it.name to it.label }
    PickerRow { cell ->
        Box(cell) {
            DateButton(date, when {
                editing -> "Next date"
                frequency != null -> "Starts"
                else -> "Date"
            }, compact = true, change = changeDate)
        }
        Picker(
            "Repeat", frequency?.name.orEmpty(),
            if (required) choices else listOf("" to "Never") + choices, cell
        ) { update(options.copy(frequency = RepeatFrequency.entries.find { item -> item.name == it })) }
    }
    if (frequency == null) return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            DateButton(end, "Ends", end ?: date) { update(options.copy(endDay = it.toEpochDay())) }
        }
        if (end != null) TextButton(onClick = { update(options.copy(endDay = null)) }) { Text("Clear") }
    }
    val today = LocalDate.now()
    when {
        end != null && end < date -> Text("End date must be on or after the first date.", color = Coral)
        editing && date <= today -> Text("Choose a future date. Existing occurrences stay unchanged.", color = Coral)
        else -> {
            val due = remember(date, frequency, end, today) {
                generateSequence(date) { frequency.after(it, date.dayOfMonth) }
                    .takeWhile { it <= today && (end == null || it <= end) }.count()
            }
            val message = when {
                editing -> "Changes apply to future dates only."
                due > 1 -> "$due past and current transactions will be added as pending."
                else -> "Each entry stays pending until you confirm it."
            }
            Text(message, color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun RecurringScreen(data: Ledger, modifier: Modifier, open: (Editor, String?) -> Unit, save: SaveChange) {
    var stopping by rememberSaveable { mutableStateOf<String?>(null) }
    val pending = data.pendingRecurring
    val dates = LocalPreferences.current.dateStyle
    LazyColumn(
        modifier, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Heading("Pending review (${pending.size})")
            Text(
                if (pending.isEmpty()) "Nothing due. Transactions appear here on their scheduled dates."
                else "Tap a transaction to confirm or skip it. Pending entries don’t affect balances.",
                color = Muted
            )
        }
        items(pending.sortedBy { it.day }, key = { it.id }) { entry ->
            Panel { EntryRow(entry, data, { open(Editor.ENTRY, it) }) }
        }
        item {
            Heading("Upcoming schedules")
            if (data.schedules.isEmpty()) {
                Text("Choose Repeat when recording a transaction or investment to set up a schedule.", color = Muted)
            }
        }
        items(data.schedules.sortedBy { it.nextDay }, key = { "schedule-${it.id}" }) { rule ->
            Panel {
                LabelAndValue(label = { Heading(rule.heading(data)) }) { Text(displayMoney(rule.amount)) }
                Text("${rule.kind.label} · ${rule.route(data)}", color = Muted)
                if (rule.note.isNotBlank()) Text(rule.note)
                Text("${rule.frequency.label} · Next ${dates.format(rule.nextDate)}")
                rule.endDay?.let { Text("Ends ${dates.format(LocalDate.ofEpochDay(it))}", color = Muted) }
                ActionPair {
                    OutlinedButton({ open(Editor.SCHEDULE, rule.id) }, contentPadding = PaddingValues(10.dp)) {
                        Text("Edit schedule")
                    }
                    TextButton({ stopping = rule.id }) { Text("Stop repeating", color = Coral) }
                }
            }
        }
    }
    data.schedules.find { it.id == stopping }?.let { rule ->
        Confirm(
            "Stop repeating?",
            "${rule.heading(data)} · ${displayMoney(rule.amount)}\n${rule.route(data)}\n" +
                "${rule.frequency.label} · Next ${dates.format(rule.nextDate)}\n\nPosted and pending transactions will stay in Activity.",
            "Stop", { stopping = null }, { stopping = null; save(LedgerChange.StopSchedule(rule.id)) }
        )
    }
}

private fun RecurringSchedule.heading(data: Ledger): String = title.ifBlank {
    data.categoriesById[category]?.name ?: occurrence().investmentAction(data) ?: kind.label
}

private fun RecurringSchedule.route(data: Ledger): String {
    val from = data.accountsById.getValue(account).name
    return destination?.let { "$from → ${data.accountsById.getValue(it).name}" } ?: from
}
