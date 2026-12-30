package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

typealias SaveChange = (LedgerChange) -> Unit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(title, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
fun Confirm(title: String, message: String, action: String, cancel: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(title) },
        text = { Text(message, Modifier.verticalScroll(rememberScrollState())) },
        dismissButton = { TextButton(cancel) { Text("Cancel") } },
        confirmButton = { TextButton(confirm) { Text(action, color = Coral) } }
    )
}

@Composable
internal fun PickerRow(content: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 280.dp * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content(Modifier.fillMaxWidth()) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { content(Modifier.weight(1f)) }
        }
    }
}

// Keep paired actions equally wide and stack them before either label wraps.
@Composable
internal fun ActionPair(content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { children, constraints ->
        val gap = 10.dp.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gap) / 2
        val stacked = children.any { it.maxIntrinsicWidth(constraints.maxHeight) > half }
        val cellWidth = if (stacked) width else half
        val (first, second) = children.map {
            it.measure(constraints.copy(minWidth = cellWidth, maxWidth = cellWidth))
        }
        val height = if (stacked) first.height + gap + second.height else maxOf(first.height, second.height)
        layout(width, height) {
            first.placeRelative(0, 0)
            if (stacked) second.placeRelative(0, first.height + gap)
            else second.placeRelative(width - cellWidth, 0)
        }
    }
}

@Composable
fun Picker(
    label: String,
    selected: String,
    options: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        PickerButton(
            label = label,
            value = options.find { it.first == selected }?.second ?: "Choose",
            enabled = options.isNotEmpty(),
            onClick = { expanded = true }
        )
        DropdownMenu(expanded, { expanded = false }, modifier = Modifier.heightIn(max = 330.dp)) {
            options.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    expanded = false
                    onSelect(id)
                })
            }
        }
    }
}

@Composable
internal fun PickerButton(
    label: String,
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    badge: Badge? = null,
    onClick: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    OutlinedButton(
        onClick = {
            focusManager.clearFocus()
            onClick()
        },
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        if (badge != null) {
            BadgeIcon(badge, compact = true)
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 12.sp, color = Muted)
            Text(value, fontSize = 15.sp)
        }
        Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateButton(
    date: LocalDate?,
    label: String? = null,
    initialDate: LocalDate = requireNotNull(date),
    compact: Boolean = false,
    change: (LocalDate) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val style = LocalPreferences.current.dateStyle
    val formatted = date?.let {
        if (compact && style == DateStyle.WRITTEN) "${style.format(it, short = true)} ${it.year}"
        else style.format(it)
    }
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
            initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = CALENDAR_YEARS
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

@Composable
fun AmountField(
    text: String,
    update: (String) -> Unit,
    opening: Boolean = false,
    label: String = if (opening) "Opening balance" else "Amount",
    allowNegative: Boolean = opening,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    val parsed = parseAmount(text)
    val invalid = text.isNotEmpty() && (
        parsed == null || (!allowNegative && parsed < 0) || (!opening && parsed == 0L)
    )
    OutlinedTextField(
        value = text, onValueChange = update, singleLine = true, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        prefix = { Text("₹ ") }, isError = invalid,
        keyboardOptions = KeyboardOptions(keyboardType = if (allowNegative) KeyboardType.Text else KeyboardType.Decimal),
        trailingIcon = trailingIcon,
        textStyle = MaterialTheme.typography.headlineSmall,
        supportingText = if (invalid) {
            {
                val message = when {
                    allowNegative -> "Enter a valid balance."
                    opening -> "Enter zero or a positive amount."
                    else -> "Enter a positive amount with up to two decimal places."
                }
                Text(message)
            }
        } else null
    )
}

internal class Deletion(val subject: String, val message: String, val confirm: () -> Unit)

@Composable
internal fun Actions(
    enabled: Boolean,
    onSave: () -> Unit,
    deletion: Deletion? = null,
    skipOccurrence: Boolean = false,
    saveLabel: String = "Save"
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (deletion != null) {
            var confirm by remember { mutableStateOf(false) }
            val action = if (skipOccurrence) "Skip this occurrence" else "Delete ${deletion.subject}"
            if (skipOccurrence) {
                TextButton(onClick = { confirm = true }) { Text("Skip") }
            } else {
                IconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.DeleteOutline, action, tint = Coral) }
            }
            if (confirm) Confirm("$action?", deletion.message, if (skipOccurrence) "Skip" else "Delete", { confirm = false }) {
                confirm = false
                deletion.confirm()
            }
        }
        Button(onClick = onSave, enabled = enabled, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
            Text(saveLabel, fontSize = 16.sp)
        }
    }
}

@Composable
fun CashewPreview(batch: CashewImport, busy: Boolean, cancel: () -> Unit, confirm: () -> Unit) {
    val entries = batch.entries
    AlertDialog(
        onDismissRequest = { if (!busy) cancel() },
        title = { Text("Import from Cashew") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("New transactions   ${entries.size - batch.settled}")
                Text("New accounts   ${batch.accounts.size}")
                Text("New categories   ${batch.categories.size}")
                if (batch.duplicates > 0) Text("Already imported   ${batch.duplicates}")
                if (batch.settled > 0) Text("Newly paid   ${batch.settled}")
                if (entries.any { it.pending }) Text("Pending   ${entries.count { it.pending }}")
                val corrections = entries.count { it.type == EntryType.BALANCE_CORRECTION }
                if (corrections > 0) Text("Balance corrections   $corrections")
                if (batch.conflictingRecords.isNotEmpty()) {
                    val conflicts = batch.conflictingRecords
                    val skipped = if (conflicts.size == 1) {
                        "Skipped CSV record ${conflicts.single()} because it differs from a pending payment."
                    } else {
                        "Skipped ${conflicts.size} conflicting payments (CSV records ${conflicts.joinToString(limit = 6)})."
                    }
                    Text(
                        "$skipped Review pending payments in Activity before marking them paid.",
                        color = Coral
                    )
                } else if (entries.isEmpty()) {
                    Text("Everything in this file is already in ${stringResource(R.string.app_name)}.")
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (entries.isNotEmpty()) Button(onClick = confirm, enabled = !busy) { Text("Import") }
        },
        dismissButton = {
            TextButton(onClick = cancel, enabled = !busy) {
                Text(if (entries.isEmpty()) "Close" else "Cancel")
            }
        }
    )
}
