package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
private fun NameField(name: String, duplicate: Boolean, update: (String) -> Unit) {
    OutlinedTextField(
        value = name, onValueChange = update, modifier = Modifier.fillMaxWidth(),
        label = { Text("Name") }, singleLine = true, isError = duplicate,
        supportingText = if (duplicate) { { Text("This name is already in use.") } } else null
    )
}

@Composable
fun AccountEditor(data: Ledger, account: Account?, dismiss: () -> Unit, save: SaveChange) {
    var name by rememberSaveable { mutableStateOf(account?.name.orEmpty()) }
    var opening by rememberSaveable { mutableStateOf(editableAmount(account?.opening ?: 0)) }
    val duplicate = data.accounts.any { it.id != account?.id && it.name.equals(name.trim(), true) }
    val value = parseAmount(opening)
    Sheet(if (account == null) "Add account" else "Edit account", dismiss) {
        NameField(name, duplicate) { name = it }
        AmountField(opening, { opening = it }, opening = true)
        Actions(
            enabled = name.isNotBlank() && !duplicate && value != null,
            onSave = {
                val updated = Account(account?.id ?: newId(), name.trim(), requireNotNull(value))
                save { saveAccounts(listOf(updated)) }
            }
        )
    }
}

@Composable
fun CategoryEditor(data: Ledger, category: Category?, dismiss: () -> Unit, save: SaveChange) {
    var name by rememberSaveable { mutableStateOf(category?.name.orEmpty()) }
    var symbol by rememberSaveable { mutableStateOf(category?.symbol ?: "other") }
    val duplicate = data.categories.any { it.id != category?.id && it.name.equals(name.trim(), true) }
    Sheet(if (category == null) "Add category" else "Edit category", dismiss) {
        NameField(name, duplicate) { name = it }
        symbols.entries.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { (key, badge) ->
                    FilledTonalIconToggleButton(
                        checked = symbol == key, onCheckedChange = { symbol = key },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Icon(badge.icon, key) }
                }
            }
        }
        Actions(
            enabled = name.isNotBlank() && !duplicate,
            onSave = {
                val updated = Category(category?.id ?: newId(), name.trim(), symbol)
                save { saveCategories(listOf(updated)) }
            }
        )
    }
}

@Composable
fun BudgetEditor(data: Ledger, selected: String?, dismiss: () -> Unit, save: SaveChange) {
    val existing = data.budgets.find { it.scope == selected }
    val scopes = listOf(OVERALL to "All spending") + data.categories.map { it.id to it.name }
    val available = scopes.filter { (id, _) -> data.budgets.none { it.scope == id } }
    var scope by rememberSaveable { mutableStateOf(selected ?: available.firstOrNull()?.first.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(existing?.limit?.let(::editableAmount).orEmpty()) }
    val limit = parseAmount(amount)
    Sheet(if (existing == null) "Set monthly budget" else "Edit monthly budget", dismiss) {
        when {
            existing != null -> Text(scopes.first { it.first == scope }.second)
            available.isEmpty() -> Text("Every category has a limit. Tap a budget to edit it.")
            else -> Picker("Apply to", scope, available) { scope = it }
        }
        if (scope.isNotEmpty()) {
            AmountField(amount, { amount = it })
            Text("This limit applies to every calendar month, including past months.", color = Muted)
            Actions(
                enabled = limit != null && limit > 0,
                onSave = { save { saveBudgets(listOf(Budget(scope, requireNotNull(limit)))) } },
                onDelete = existing?.let { { save { deleteBudget(it.scope) } } }
            )
        }
    }
}
