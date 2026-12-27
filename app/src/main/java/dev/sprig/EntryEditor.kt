package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.Instant

@Composable
fun EntryEditor(data: Ledger, entry: Entry?, month: YearMonth, dismiss: () -> Unit, save: SaveChange) {
    val preferences = LocalPreferences.current
    var kind by rememberSaveable { mutableStateOf(entry?.kind ?: preferences.defaultKind) }
    var amount by rememberSaveable { mutableStateOf(entry?.amount?.let(::editableAmount).orEmpty()) }
    var note by rememberSaveable { mutableStateOf(entry?.note.orEmpty()) }
    var title by rememberSaveable { mutableStateOf(entry?.title.orEmpty()) }
    var pending by rememberSaveable { mutableStateOf(entry?.pending == true) }
    var day by rememberSaveable {
        val today = LocalDate.now()
        val defaultDate = if (month == YearMonth.from(today)) today else month.atDay(1)
        mutableLongStateOf(entry?.day ?: defaultDate.toEpochDay())
    }
    var source by rememberSaveable {
        mutableStateOf(entry?.account ?: preferences.startingAccount(data))
    }
    var target by rememberSaveable { mutableStateOf(entry?.destination.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(entry?.category.orEmpty()) }
    val transfer = kind == Kind.TRANSFER
    val accounts = data.accounts.map { it.id to it.name }
    val destinations = accounts.filter { it.first != source }
    val receiver = target.takeIf { it.isNotBlank() && it != source } ?: destinations.firstOrNull()?.first
    val value = parseAmount(amount)
    val ready = value != null && value > 0 && if (transfer) receiver != null else category.isNotEmpty()

    Sheet(if (entry == null) "Add transaction" else "Edit transaction", dismiss) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Kind.entries.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == kind, onClick = { kind = option },
                    shape = SegmentedButtonDefaults.itemShape(index, Kind.entries.size),
                    icon = {}
                ) { Text(option.label) }
            }
        }
        AmountField(amount, { amount = it }, autoFocus = entry == null && preferences.focusAmount)
        if (transfer) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Picker("From", source, accounts, Modifier.weight(1f)) { source = it }
                Picker("To", receiver.orEmpty(), destinations, Modifier.weight(1f)) { target = it }
            }
        } else {
            CategoryPicker(category, data.categories) { category = it }
            Picker("Account", source, accounts) { source = it }
        }
        if (transfer && destinations.isEmpty()) Text("Add a second account in Accounts to transfer money.", color = Muted)
        OutlinedTextField(
            value = title, onValueChange = { title = it }, label = { Text("Title (optional)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            value = note, onValueChange = { note = it }, label = { Text("Note (optional)") },
            modifier = Modifier.fillMaxWidth(), maxLines = 4
        )
        if (entry?.pending == true || entry?.type == EntryType.SUBSCRIPTION) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = pending, onCheckedChange = { pending = it })
                Text("Pending payment")
            }
        }
        if (!transfer && entry?.type == EntryType.BALANCE_CORRECTION) {
            Text("This correction only changes the account balance.", color = Muted)
        }
        DateButton(LocalDate.ofEpochDay(day)) { day = it.toEpochDay() }
        Actions(
            enabled = ready,
            onSave = {
                val updated = Entry(
                    id = entry?.id ?: newId(), kind = kind, amount = requireNotNull(value),
                    account = source, destination = if (transfer) receiver else null,
                    category = if (transfer) null else category, note = note.trim(), day = day,
                    created = entry?.created ?: System.currentTimeMillis(),
                    title = title.trim(), pending = pending,
                    type = if (transfer) EntryType.REGULAR else entry?.type ?: EntryType.REGULAR
                )
                save { saveEntries(listOf(updated)) }
            },
            onDelete = entry?.let { { save { deleteEntry(it.id) } } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(
    date: LocalDate?,
    label: String? = null,
    initialDate: LocalDate = date ?: LocalDate.now(),
    change: (LocalDate) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val formatted = date?.let { LocalPreferences.current.dateStyle.format(it) }
    if (label != null) {
        PickerButton(label = label, value = formatted ?: "No end date", enabled = true) { open = true }
    } else {
        TextButton(onClick = { open = true }) {
            Icon(Icons.Rounded.DateRange, null)
            Spacer(Modifier.width(8.dp))
            Text(formatted.orEmpty())
        }
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        val instant = Instant.ofEpochMilli(requireNotNull(state.selectedDateMillis))
                        change(instant.atZone(ZoneOffset.UTC).toLocalDate())
                        open = false
                    }
                ) { Text("OK") }
            },
            dismissButton = { TextButton({ open = false }) { Text("Cancel") } }
        ) { DatePicker(state) }
    }
}
