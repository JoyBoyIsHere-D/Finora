package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun EntryEditor(data: Ledger, entry: Entry?, defaultDate: LocalDate, dismiss: () -> Unit, save: SaveChange) {
    val preferences = LocalPreferences.current
    var kind by rememberSaveable { mutableStateOf(entry?.kind ?: preferences.defaultKind) }
    var amount by rememberSaveable { mutableStateOf(entry?.amount?.let(::editableAmount).orEmpty()) }
    var note by rememberSaveable { mutableStateOf(entry?.note.orEmpty()) }
    var title by rememberSaveable { mutableStateOf(entry?.title.orEmpty()) }
    var pending by rememberSaveable { mutableStateOf(entry?.pending == true) }
    var day by rememberSaveable {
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
                save(LedgerChange.SaveEntry(updated))
            },
            onDelete = entry?.let { { save(LedgerChange.DeleteEntry(it.id)) } }
        )
    }
}
