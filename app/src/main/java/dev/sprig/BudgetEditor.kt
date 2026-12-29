package dev.sprig

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun BudgetManager(budgets: List<Budget>, dismiss: () -> Unit, edit: (String) -> Unit) {
    val dates = LocalPreferences.current.dateStyle
    Sheet("Manage budgets", dismiss) {
        budgets.sortedBy { it.name.lowercase() }.forEach { budget ->
            ListItem(
                headlineContent = {
                    Column {
                        Text(budget.name)
                        Text(displayMoney(budget.limit), color = MaterialTheme.colorScheme.primary)
                    }
                },
                supportingContent = {
                    val range = listOfNotNull(dates.format(budget.start), budget.end?.let { dates.format(it) })
                    Text("${budget.frequency.label} · ${range.joinToString(" – ")}\n${budget.paymentMethod.label}")
                },
                modifier = Modifier.clickable { edit(budget.id) }
            )
        }
    }
}

@Composable
fun BudgetEditor(
    data: Ledger,
    existing: Budget?,
    month: YearMonth,
    today: LocalDate,
    dismiss: () -> Unit,
    save: SaveChange
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(existing?.limit?.let(::editableAmount).orEmpty()) }
    var frequency by rememberSaveable { mutableStateOf(existing?.frequency ?: BudgetFrequency.ONE_TIME) }
    var categoryMode by rememberSaveable { mutableStateOf(existing?.categoryMode ?: BudgetCategoryMode.ALL) }
    var categoryIds by rememberSaveable(stateSaver = listSaver<List<String>, String>(
        save = { it }, restore = { it }
    )) { mutableStateOf(existing?.categoryIds.orEmpty().toList()) }
    var paymentMethod by rememberSaveable {
        mutableStateOf(existing?.paymentMethod ?: BudgetPaymentMethod.ALL)
    }
    val defaultStart = month.defaultDate(today)
    var startDay by rememberSaveable { mutableLongStateOf(existing?.startDay ?: defaultStart.toEpochDay()) }
    var oneTimeEnd by rememberSaveable {
        mutableLongStateOf(
            existing?.takeIf { it.frequency == BudgetFrequency.ONE_TIME }?.endDay ?: month.atEndOfMonth().toEpochDay()
        )
    }
    var repeatEnd by rememberSaveable {
        mutableStateOf(existing?.takeUnless { it.frequency == BudgetFrequency.ONE_TIME }?.endDay)
    }
    var showCategories by rememberSaveable { mutableStateOf(false) }
    val repeating = frequency != BudgetFrequency.ONE_TIME
    val endDay = if (repeating) repeatEnd else oneTimeEnd
    val start = LocalDate.ofEpochDay(startDay)
    val end = endDay?.let(LocalDate::ofEpochDay)
    val validDates = endDay == null || endDay >= startDay
    val limit = parseAmount(amount)

    Sheet(if (existing == null) "Add budget" else "Edit budget", dismiss) {
        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Budget name") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        AmountField(amount, { amount = it }, label = "Spending limit")
        Picker("Repeat", frequency.name, BudgetFrequency.entries.map { it.name to it.label }) {
            frequency = BudgetFrequency.valueOf(it)
        }
        if (repeating) Text("The limit resets each cycle, based on the start date.", color = Muted)
        DateButton(start, "Start date") { date ->
            startDay = date.toEpochDay()
            if (existing == null && oneTimeEnd < startDay) {
                oneTimeEnd = YearMonth.from(date).atEndOfMonth().toEpochDay()
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                DateButton(end, if (repeating) "Repeat until (optional)" else "End date", end ?: start) { date ->
                    if (repeating) repeatEnd = date.toEpochDay() else oneTimeEnd = date.toEpochDay()
                }
            }
            if (repeating && end != null) {
                TextButton(onClick = { repeatEnd = null }) { Text("Clear") }
            }
        }
        if (!validDates) Text("Choose an end date on or after the start date.", color = Coral)
        Picker("Categories", categoryMode.name, BudgetCategoryMode.entries.map { it.name to it.label }) {
            categoryMode = BudgetCategoryMode.valueOf(it)
        }
        val needsCategories = categoryMode != BudgetCategoryMode.ALL
        if (needsCategories) {
            PickerButton(
                label = "Selected categories",
                value = "${categoryIds.size} selected",
                enabled = true,
                onClick = { showCategories = true }
            )
            val selectedNames = data.categories.filter { it.id in categoryIds }.joinToString { it.name }
            if (selectedNames.isNotEmpty()) Text(selectedNames, color = Muted)
        }
        Picker("Payment method", paymentMethod.name, BudgetPaymentMethod.entries.map { it.name to it.label }) {
            paymentMethod = BudgetPaymentMethod.valueOf(it)
        }
        if (paymentMethod == BudgetPaymentMethod.CARDS) {
            Text("Counts purchases on all credit cards. Bill repayments are excluded.", color = Muted)
        }
        Actions(
            enabled = name.isNotBlank() && limit != null && limit > 0 && validDates &&
                (!needsCategories || categoryIds.isNotEmpty()),
            onSave = {
                val budget = Budget(
                    existing?.id ?: newId(), name.trim(), requireNotNull(limit), startDay, endDay,
                    frequency, categoryMode, if (needsCategories) categoryIds.toSet() else emptySet(),
                    includeCreditCardExpenses = paymentMethod.cards,
                    includeStandardExpenses = paymentMethod.accounts
                )
                save(LedgerChange.SaveBudget(budget))
            },
            deletion = existing?.let { budget ->
                val scope = if (budget.frequency == BudgetFrequency.ONE_TIME) "this budget" else "all cycles of this budget"
                Deletion(
                    "budget",
                    "${budget.name} · ${displayMoney(budget.limit)}\n\nThis permanently removes $scope. Transactions will stay in Activity."
                ) { save(LedgerChange.DeleteBudget(budget.id)) }
            }
        )
    }
    if (showCategories) {
        BudgetCategories(data.categories, categoryIds, { showCategories = false }) { id ->
            categoryIds = if (id in categoryIds) categoryIds - id else categoryIds + id
        }
    }
}

@Composable
private fun BudgetCategories(categories: List<Category>, selected: List<String>, dismiss: () -> Unit, toggle: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = categories.filter { it.name.contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Choose categories") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text("Search categories") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (results.isEmpty()) Text("No matching categories", color = Muted)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                    items(results, key = { it.id }) { category ->
                        val checked = category.id in selected
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(checked, role = Role.Checkbox, onValueChange = { toggle(category.id) }),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BadgeIcon(category.badge(), compact = true)
                            Text(category.name, Modifier.weight(1f))
                            Checkbox(checked = checked, onCheckedChange = null)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text("Done") } }
    )
}
