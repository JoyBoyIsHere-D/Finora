package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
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
fun AccountEditor(
    data: Ledger,
    account: Account?,
    card: Boolean,
    dismiss: () -> Unit,
    save: SaveChange,
    showActivity: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(account?.name.orEmpty()) }
    val initial = account?.opening ?: 0L
    var opening by rememberSaveable { mutableStateOf(editableAmount(if (card) -initial else initial)) }
    var limit by rememberSaveable { mutableStateOf(account?.creditLimit?.let(::editableAmount).orEmpty()) }
    var day by rememberSaveable { mutableStateOf(account?.paymentDueDay?.toString().orEmpty()) }
    var confirmRemoval by rememberSaveable { mutableStateOf(false) }
    val creditLimit = parseAmount(limit)
    val dueDay = day.toIntOrNull()
    val validDay = dueDay != null && dueDay in 1..31
    val noun = if (card) "credit card" else "account"
    val nameKey = name.trim().ledgerNameKey()
    val duplicate = data.accounts.any { it.id != account?.id && it.name.ledgerNameKey() == nameKey }
    val value = parseAmount(opening)
    Sheet(if (account == null) "Add $noun" else "Edit $noun", dismiss) {
        NameField(name, duplicate) { name = it }
        if (card) {
            AmountField(limit, { limit = it }, label = "Credit limit")
            OutlinedTextField(
                value = day, onValueChange = { day = it },
                label = { Text("Monthly payment due day (1–31)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = day.isNotEmpty() && !validDay,
                supportingText = { Text("Shorter months use their last day.") }
            )
            AmountField(opening, { opening = it }, opening = true, label = "Opening outstanding")
            if (value != null && value < 0) Text("Enter zero or a positive amount.", color = Coral)
        } else {
            AmountField(opening, { opening = it }, opening = true)
        }
        Actions(
            enabled = name.isNotBlank() && !duplicate && value != null &&
                (!card || (value >= 0 && validDay && creditLimit != null && creditLimit > 0)),
            onSave = {
                val updated = Account(
                    account?.id ?: newId(), name.trim(), if (card) -requireNotNull(value) else requireNotNull(value),
                    if (card) AccountType.CREDIT_CARD else AccountType.STANDARD, creditLimit, dueDay
                )
                save(LedgerChange.SaveAccount(updated))
            }
        )
        if (account != null) {
            TextButton(onClick = { showActivity(account.id) }, modifier = Modifier.fillMaxWidth()) {
                Text("View account activity")
            }
            if (!account.isCard && !account.archived) {
                TextButton(onClick = { confirmRemoval = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Remove account", color = Coral)
                }
            }
        }
    }
    if (confirmRemoval && account != null) {
        val balances = remember(data) { data.balances() }
        val balance = displayMoney(balances.getValue(account.id))
        val removal = data.accountRemoval(account.id, balances)
        if (removal == AccountRemoval.ARCHIVE) {
            Confirm(
                "Remove ${account.name}?",
                "Balance $balance\n\nYour transactions will stay in Activity with this account’s name. " +
                    "You can restore the account in Settings → Archived accounts.",
                "Archive",
                { confirmRemoval = false },
                {
                    confirmRemoval = false
                    save(LedgerChange.ArchiveAccount(account.id))
                }
            )
        } else {
            val message = if (removal == AccountRemoval.SCHEDULED) {
                "Stop recurring transactions for this account before removing it."
            } else if (removal == AccountRemoval.PENDING) {
                "Resolve pending transactions before removing this account."
            } else {
                "Current balance $balance. Bring the balance to zero before removing this account."
            }
            AlertDialog(
                onDismissRequest = { confirmRemoval = false },
                title = { Text("Cannot remove ${account.name}") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = { confirmRemoval = false }) { Text("OK") } }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryEditor(data: Ledger, category: Category?, dismiss: () -> Unit, save: SaveChange) {
    var name by rememberSaveable { mutableStateOf(category?.name.orEmpty()) }
    val options = remember(data.categories, category) { availableSymbols(data.categories, category) }
    var symbol by rememberSaveable { mutableStateOf(category?.symbol ?: options.first()) }
    var usage by rememberSaveable {
        mutableStateOf(category?.let(data::categoryUsage) ?: CategoryUsage.EXPENSE)
    }
    val nameKey = name.trim().ledgerNameKey()
    val duplicate = data.categories.any { it.id != category?.id && it.name.ledgerNameKey() == nameKey }
    Sheet(if (category == null) "Add category" else "Edit category", dismiss) {
        NameField(name, duplicate) { name = it }
        Picker("Show for", usage.name, CategoryUsage.entries.map { it.name to it.label }) {
            usage = CategoryUsage.valueOf(it)
        }
        Text("Available icons", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            options.forEach { key ->
                val badge = categoryBadge(key)
                CategoryChoiceIcon(
                    badge, selected = symbol == key,
                    modifier = Modifier.clip(CircleShape)
                        .selectable(symbol == key, role = Role.RadioButton) { symbol = key }
                        .semantics { contentDescription = requireNotNull(badge.emoji) }
                )
            }
        }
        Actions(
            enabled = name.isNotBlank() && !duplicate && symbol in options,
            onSave = {
                val updated = Category(category?.id ?: newId(), name.trim(), symbol, usage)
                save(LedgerChange.SaveCategory(updated))
            }
        )
    }
}
