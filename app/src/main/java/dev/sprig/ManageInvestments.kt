package dev.sprig

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun InvestmentPanel(data: Ledger, balances: Map<String, Long>, manage: () -> Unit) {
    val totals = data.investmentTotals(balances)
    Panel {
        Heading("Investments", "Manage investments", manage)
        LabelAndValue(label = { Text("Total invested", color = Muted) }) {
            Text(displayMoney(totals.values.sum()), fontWeight = FontWeight.Bold)
        }
        if (totals.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        for (type in investmentTypes) {
            val total = totals[type] ?: continue
            LabelAndValue(label = { Text(requireNotNull(type.investmentLabel), color = Muted) }) {
                Text(displayMoney(total), fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun ManageInvestmentsScreen(
    data: Ledger,
    balances: Map<String, Long>,
    modifier: Modifier,
    open: (Editor, String?) -> Unit,
    history: (String) -> Unit,
    save: SaveChange
) {
    val archived = data.investments.filter { it.archived }
    val totals = data.investmentTotals(balances)
    var expanded by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Panel {
                if (totals.isEmpty()) {
                    Heading("No active investments")
                    Text("Add a mutual fund, stock or ETF. You can enter an opening balance for holdings you already own.", color = Muted)
                    Button(onClick = { open(Editor.INVESTMENT, null) }) { Text("Add investment") }
                } else {
                    LabelAndValue(label = { Heading("Total invested") }) {
                        Text(displayMoney(totals.values.sum()), style = MaterialTheme.typography.titleLarge)
                    }
                    Text("Tap a holding to invest or withdraw.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        for (type in investmentTypes) {
            val total = totals[type] ?: continue
            item(key = type.name) {
                Panel {
                    LabelAndValue(label = { Heading(requireNotNull(type.investmentLabel)) }) {
                        Text(displayMoney(total), fontWeight = FontWeight.SemiBold)
                    }
                    for (investment in data.activeInvestments.filter { it.accountType == type }) {
                        key(investment.id) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(
                                    Modifier.weight(1f).clickable(onClickLabel = "Invest or withdraw") {
                                        open(Editor.INVESTMENT_TRANSFER, investment.id)
                                    }.heightIn(min = 54.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val icon = when (type) {
                                        AccountType.MUTUAL_FUNDS -> Icons.Rounded.PieChart
                                        AccountType.STOCKS -> Icons.AutoMirrored.Rounded.ShowChart
                                        else -> Icons.Rounded.Layers
                                    }
                                    BadgeIcon(Badge(icon, MaterialTheme.colorScheme.primary))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(investment.name, fontWeight = FontWeight.Medium)
                                        Text(displayMoney(balances.getValue(investment.id)), color = Muted)
                                    }
                                }
                                Box {
                                    var menu by remember { mutableStateOf(false) }
                                    IconButton(onClick = { menu = true }) {
                                        Icon(Icons.Rounded.MoreVert, "Options for ${investment.name}")
                                    }
                                    DropdownMenu(menu, { menu = false }) {
                                        DropdownMenuItem({ Text("Edit investment") }, {
                                            menu = false
                                            open(Editor.INVESTMENT, investment.id)
                                        })
                                        DropdownMenuItem({ Text("View activity") }, {
                                            menu = false
                                            history(investment.id)
                                        })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (archived.isNotEmpty()) item {
            Panel {
                Heading("Archived (${archived.size})", if (expanded) "Hide" else "Show") { expanded = !expanded }
                if (expanded) for (item in archived) {
                    Heading(item.name, "Restore") { save(LedgerChange.RestoreAccount(item.id)) }
                    TextButton(onClick = { history(item.id) }) { Text("View activity") }
                }
            }
        }
    }
}

@Composable
internal fun InvestmentDetails(data: Ledger, investment: Account?, dismiss: () -> Unit, save: SaveChange) {
    var name by rememberSaveable { mutableStateOf(investment?.name.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(investment?.accountType ?: AccountType.MUTUAL_FUNDS) }
    var opening by rememberSaveable {
        mutableStateOf(investment?.opening?.takeIf { it > 0 }?.let(::editableAmount).orEmpty())
    }
    val id = rememberSaveable { investment?.id ?: newId() }
    val duplicate = data.accounts.any { it.id != id && it.name.ledgerNameKey() == name.trim().ledgerNameKey() }
    val amount = if (opening.isBlank()) 0L else parseAmount(opening)
    val updated = amount?.let { Account(id, name.trim(), it, type) }
    val valid = updated != null && data.investmentFunded(updated)
    val removal = remember(data, investment) { investment?.let { data.accountRemoval(id, data.balances()) } }
    Sheet(if (investment == null) "Add investment" else "Edit investment", dismiss) {
        OutlinedTextField(
            name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Investment name") },
            isError = duplicate, supportingText = if (duplicate) { { Text("This name is already in use.") } } else null
        )
        Picker("Category", type.name, investmentTypes.map { it.name to requireNotNull(it.investmentLabel) }) {
            type = AccountType.valueOf(it)
        }
        AmountField(opening, { opening = it }, opening = true, label = "Opening balance (optional)", allowNegative = false)
        Text("Enter the original cost of existing holdings. This leaves cash and bank balances unchanged.", color = Muted)
        if (amount != null && amount >= 0 && !valid) Text("This would leave a withdrawal uncovered.", color = Coral)
        Actions(
            enabled = name.isNotBlank() && !duplicate && valid,
            onSave = { save(LedgerChange.SaveAccount(requireNotNull(updated))) },
            deletion = investment?.takeIf { removal == AccountRemoval.DELETE }?.let {
                Deletion("investment", "${it.name} · ${displayMoney(it.opening)}\nThis unused investment will be deleted.") {
                    save(LedgerChange.DeleteUnusedAccount(id))
                }
            }
        )
        if (investment != null) when (removal) {
            AccountRemoval.ARCHIVE -> {
                var confirm by rememberSaveable { mutableStateOf(false) }
                TextButton(onClick = { confirm = true }) { Text("Archive investment") }
                if (confirm) Confirm(
                    "Archive ${investment.name}?", "Activity will be kept. Restore the investment to edit it.",
                    "Archive", { confirm = false }, { confirm = false; save(LedgerChange.ArchiveAccount(id)) }
                )
            }
            AccountRemoval.SCHEDULED -> Text("Stop its recurring transactions before removing this investment.", color = Muted)
            AccountRemoval.PENDING -> Text("Resolve pending transactions before removal.", color = Muted)
            AccountRemoval.SURPLUS -> Text("Bring the invested balance to zero before removal.", color = Muted)
            else -> Unit
        }
    }
}
