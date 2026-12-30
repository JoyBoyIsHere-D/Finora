package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun ManagementHeader(title: String, addLabel: String, back: () -> Unit, add: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Text(title, Modifier.weight(1f), fontSize = 23.sp, fontWeight = FontWeight.Bold)
        TextButton(onClick = add) { Text(addLabel) }
    }
}

@Composable
fun ManageCardsScreen(
    data: Ledger,
    balances: Map<String, Long>,
    today: LocalDate,
    modifier: Modifier,
    open: (Editor, String?) -> Unit,
    history: (String) -> Unit,
    save: SaveChange
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (data.activeCards.isEmpty()) {
            item {
                Panel {
                    Text("No active cards", style = MaterialTheme.typography.titleMedium)
                    Text("Add a credit card to track purchases and bill payments.", color = Muted)
                }
            }
        }
        items(data.activeCards, key = { it.id }) { card ->
            val balance = balances.getValue(card.id)
            val available = card.availableCredit(balance)
            val due = LocalPreferences.current.dateStyle.format(card.nextDueDate(today))
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CreditCard, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(card.name, style = MaterialTheme.typography.titleMedium)
                        Text("Due · $due", color = Muted, fontSize = 14.sp)
                    }
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Rounded.MoreVert, "Options for ${card.name}")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Edit card") }, onClick = {
                                menu = false
                                open(Editor.CARD, card.id)
                            })
                            DropdownMenuItem(text = { Text("View transactions") }, onClick = {
                                menu = false
                                history(card.id)
                            })
                            DropdownMenuItem(text = { Text("Remove card", color = Coral) }, onClick = {
                                menu = false
                                removing = card.id
                            })
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (balance > 0) CardAmount("Credit balance", balance)
                else CardAmount("Outstanding", balance.amountOwed())
                CardAmount("Credit limit", requireNotNull(card.creditLimit))
                if (available < 0) CardAmount("Over limit by", -available)
                else CardAmount("Available", available)
                if (balance < 0) {
                    Button(
                        onClick = { open(Editor.PAY_CARD, card.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Settle bill") }
                } else if (balance == 0L) {
                    Text("Settled", color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.End))
                }
            }
        }
        if (data.archivedCards.isNotEmpty()) {
            item {
                Panel {
                    Heading("Archived cards (${data.archivedCards.size})", if (expanded) "Hide" else "Show") {
                        expanded = !expanded
                    }
                }
            }
            if (expanded) {
                items(data.archivedCards, key = { it.id }) { card ->
                    Panel {
                        Heading(card.name, "Restore") { save(LedgerChange.RestoreAccount(card.id)) }
                        TextButton(onClick = { history(card.id) }) { Text("View transactions") }
                    }
                }
            }
        }
    }
    data.accountsById[removing]?.let { card ->
        val reason = remember(data, card.id) { data.accountRemoval(card.id, balances) }
        val dismiss = { removing = null }
        when (reason) {
            AccountRemoval.DELETE -> Confirm(
                "Delete ${card.name}?", "This unused card will be permanently deleted.", "Delete",
                dismiss, { dismiss(); save(LedgerChange.DeleteUnusedAccount(card.id)) }
            )
            AccountRemoval.ARCHIVE -> Confirm(
                "Archive ${card.name}?", "Your transactions will stay in Activity. You can restore this card later.",
                "Archive", dismiss, { dismiss(); save(LedgerChange.ArchiveAccount(card.id)) }
            )
            else -> {
                val message = when (reason) {
                    AccountRemoval.PENDING -> "Resolve pending transactions before removing this card."
                    AccountRemoval.SCHEDULED -> "Stop recurring transactions for this card before removing it."
                    AccountRemoval.DEBT -> "Settle the outstanding balance before removing this card."
                    else -> "Reconcile the credit balance before removing this card."
                }
                AlertDialog(
                    onDismissRequest = dismiss,
                    title = { Text("Cannot remove ${card.name}") },
                    text = { Text(message) },
                    confirmButton = { TextButton(onClick = dismiss) { Text("OK") } }
                )
            }
        }
    }
}

@Composable
private fun CardAmount(label: String, amount: Long) {
    LabelAndValue(label = { Text(label, color = Muted) }) {
        Text(displayMoney(amount), fontWeight = FontWeight.SemiBold)
    }
}
