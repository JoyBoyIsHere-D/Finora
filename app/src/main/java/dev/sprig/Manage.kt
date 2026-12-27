package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
fun AccountEditor(data: Ledger, account: Account?, dismiss: () -> Unit, save: SaveChange, showActivity: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(account?.name.orEmpty()) }
    var opening by rememberSaveable { mutableStateOf(editableAmount(account?.opening ?: 0)) }
    val nameKey = name.trim().ledgerNameKey()
    val duplicate = data.accounts.any { it.id != account?.id && it.name.ledgerNameKey() == nameKey }
    val value = parseAmount(opening)
    Sheet(if (account == null) "Add account" else "Edit account", dismiss) {
        NameField(name, duplicate) { name = it }
        AmountField(opening, { opening = it }, opening = true)
        Actions(
            enabled = name.isNotBlank() && !duplicate && value != null,
            onSave = {
                val updated = Account(account?.id ?: newId(), name.trim(), requireNotNull(value))
                save(LedgerChange.SaveAccount(updated))
            }
        )
        if (account != null) {
            TextButton(onClick = { showActivity(account.id) }, modifier = Modifier.fillMaxWidth()) {
                Text("View account activity")
            }
        }
    }
}

@Composable
fun CategoryEditor(data: Ledger, category: Category?, dismiss: () -> Unit, save: SaveChange) {
    var name by rememberSaveable { mutableStateOf(category?.name.orEmpty()) }
    var symbol by rememberSaveable { mutableStateOf(category?.symbol ?: "other") }
    val nameKey = name.trim().ledgerNameKey()
    val duplicate = data.categories.any { it.id != category?.id && it.name.ledgerNameKey() == nameKey }
    Sheet(if (category == null) "Add category" else "Edit category", dismiss) {
        NameField(name, duplicate) { name = it }
        Text("Category emoji", style = MaterialTheme.typography.titleSmall)
        symbols.entries.chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { (key, badge) ->
                    FilledTonalIconToggleButton(
                        checked = symbol == key, onCheckedChange = { symbol = key },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .semantics { contentDescription = requireNotNull(badge.emoji) }
                    ) { BadgeIcon(badge, compact = true) }
                }
            }
        }
        Actions(
            enabled = name.isNotBlank() && !duplicate,
            onSave = {
                val updated = Category(category?.id ?: newId(), name.trim(), symbol)
                save(LedgerChange.SaveCategory(updated))
            }
        )
    }
}
