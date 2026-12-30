package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.abs

internal fun Entry.investmentAction(data: Ledger): String? = when {
    withdrawalPrincipal != null -> "Investment withdrawal"
    data.accountsById[destination]?.isInvestment == true -> "Investment deposit"
    else -> null
}

@Composable
internal fun investmentResult(result: Long): String = when {
    result > 0 -> "Gain ${displayMoney(result)}"
    result < 0 -> "Loss ${displayMoney(abs(result))}"
    else -> "No gain or loss"
}

@Composable
internal fun InvestmentPanel(data: Ledger, balances: Map<String, Long>, open: (AccountType) -> Unit) {
    Panel {
        Heading("Investments")
        LabelAndValue(label = { Text("Total invested", color = Muted) }) {
            Text(displayMoney(data.investments.sumOf { balances.getValue(it.id) }), fontWeight = FontWeight.Bold)
        }
        for (type in investmentTypes) {
            val account = data.investments.find { it.accountType == type }
            val icon = when (type) {
                AccountType.MUTUAL_FUNDS -> Icons.Rounded.PieChart
                AccountType.STOCKS -> Icons.AutoMirrored.Rounded.ShowChart
                else -> Icons.Rounded.Layers
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            DetailRow(
                Badge(icon, MaterialTheme.colorScheme.primary),
                requireNotNull(type.investmentLabel), null, { open(type) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(displayMoney(balances[account?.id] ?: 0L), fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
                }
            }
        }
    }
}

private enum class Movement(val label: String) {
    INVEST("Invest"), WITHDRAW("Withdraw"), OPENING("Opening balance")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InvestmentEditor(
    data: Ledger,
    type: AccountType,
    entry: Entry?,
    today: LocalDate,
    dismiss: () -> Unit,
    save: SaveChange,
    showActivity: ((String) -> Unit)? = null
) {
    val preferences = LocalPreferences.current
    val accountId = rememberSaveable { newId() }
    val investment = remember(data, type) { data.investmentAccount(type, accountId) }
    val entryId = rememberSaveable { entry?.id ?: newId() }
    val created = rememberSaveable { entry?.created ?: System.currentTimeMillis() }
    val existing = investment.id in data.accountsById
    val currentBalances = remember(data) { data.balances() }
    val beforeTransfer = remember(data, entry) {
        if (entry == null) currentBalances else data.balances(excludingId = entry.id)
    }
    val balance = beforeTransfer[investment.id] ?: 0L
    val focus = LocalFocusManager.current
    var mode by rememberSaveable {
        mutableStateOf(if (entry?.withdrawalPrincipal != null) Movement.WITHDRAW else Movement.INVEST)
    }
    var opening by rememberSaveable {
        mutableStateOf(investment.opening.takeIf { it > 0 }?.let(::editableAmount).orEmpty())
    }
    var bank by rememberSaveable {
        mutableStateOf(
            when {
                entry == null -> preferences.startingAccount(data)
                entry.withdrawalPrincipal != null -> requireNotNull(entry.destination)
                else -> entry.account
            }
        )
    }
    var invested by rememberSaveable {
        mutableStateOf(entry?.takeIf { it.withdrawalPrincipal == null }?.amount?.let(::editableAmount).orEmpty())
    }
    var received by rememberSaveable {
        mutableStateOf(entry?.takeIf { it.withdrawalPrincipal != null }?.amount?.let(::editableAmount).orEmpty())
    }
    var openKeypad by rememberSaveable { mutableStateOf(entry == null && preferences.focusAmount) }
    var cost by rememberSaveable { mutableStateOf(entry?.withdrawalPrincipal?.let(::editableAmount).orEmpty()) }
    var day by rememberSaveable { mutableLongStateOf(entry?.day ?: today.toEpochDay()) }
    var note by rememberSaveable { mutableStateOf(entry?.note.orEmpty()) }
    val withdrawal = mode == Movement.WITHDRAW
    val amount = if (withdrawal) received else invested
    val cash = parseAmount(amount)?.takeIf { it > 0 }
    val principal = if (withdrawal) parseAmount(cost)?.takeIf { it > 0 } else null
    val draft = if (cash != null && (!withdrawal || principal != null) && bank.isNotEmpty()) {
        Entry(
            id = entryId, kind = Kind.TRANSFER, amount = cash,
            account = if (withdrawal) investment.id else bank,
            destination = if (withdrawal) bank else investment.id,
            category = null, note = note.trim(), day = day,
            created = created, title = entry?.title.orEmpty(),
            withdrawalPrincipal = principal
        )
    } else null
    val funded = remember(data, entry, day, cash, principal, mode, bank) {
        draft == null || data.investmentFunded(investment, entry?.id, draft)
    }
    val canDelete = remember(data, entry) { entry != null && data.investmentFunded(investment, entry.id) }
    Sheet(requireNotNull(type.investmentLabel), dismiss) {
        if (entry == null) {
            LabelAndValue(label = { Text("Invested  ${displayMoney(balance)}", color = Muted) }) {
                if (existing && showActivity != null) {
                    TextButton(onClick = { showActivity(investment.id) }) { Text("View activity") }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (option in Movement.entries) {
                if (entry != null && option == Movement.OPENING) continue
                FilterChip(
                    selected = mode == option,
                    onClick = {
                        focus.clearFocus()
                        openKeypad = false
                        mode = option
                    },
                    enabled = option != Movement.WITHDRAW || balance > 0,
                    label = { Text(option.label) }
                )
            }
        }
        if (mode == Movement.OPENING) {
            Text("Enter what you paid for holdings you already had. Your cash and bank balances stay unchanged.")
            AmountField(opening, { opening = it }, opening = true, allowNegative = false)
            val updated = parseAmount(opening)?.let { investment.copy(opening = it) }
            val valid = updated != null && updated.opening >= 0 && data.investmentFunded(updated)
            if (updated != null && updated.opening >= 0 && !valid) {
                Text("This balance would leave an earlier withdrawal uncovered.", color = Coral)
            }
            Actions(
                enabled = valid && updated != investment,
                onSave = { save(LedgerChange.SaveAccount(requireNotNull(updated))) },
                saveLabel = "Save opening balance"
            )
        } else {
            val accounts = data.activeStandardAccounts.map {
                it.id to "${it.name} · ${displayMoney(currentBalances.getValue(it.id))}"
            }
            Picker(if (withdrawal) "Receive in" else "Invest from", bank, accounts) { bank = it }
            if (accounts.isEmpty()) Text("Add or restore an account first.", color = Muted)
            if (withdrawal) {
                AmountField(cost, { cost = it }, label = "Original cost of units sold") {
                    if (balance in 1..MAX_PAISE) {
                        TextButton(onClick = {
                            focus.clearFocus()
                            cost = editableAmount(balance)
                        }) { Text("All") }
                    }
                }
            }
            key(mode) {
                TransactionAmount(
                    amount, openInitially = openKeypad,
                    label = if (withdrawal) "Amount received" else "Amount invested"
                ) { if (withdrawal) received = it else invested = it }
            }
            when {
                principal != null && principal > balance ->
                    Text("Original cost cannot exceed ${displayMoney(balance)}.", color = Coral)
                !funded -> Text("This would leave a negative investment balance. Check the date and amount.", color = Coral)
                draft != null -> {
                    val after = beforeTransfer.getValue(bank) + if (withdrawal) draft.amount else -draft.amount
                    val result = draft.realizedReturn
                    LabelAndValue(label = {
                        Text("Balance after  ${displayMoney(after)}", color = if (after < 0) Coral else Muted)
                    }) {
                        if (result != null) {
                            Text(investmentResult(result), color = if (result < 0) Coral else Positive)
                        }
                    }
                    if (!withdrawal && after < 0) Text("Insufficient account balance.", color = Coral)
                }
            }
            OutlinedTextField(
                note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Note (optional)") }, maxLines = 4
            )
            DateButton(LocalDate.ofEpochDay(day)) { day = it.toEpochDay() }
            Actions(
                enabled = draft != null && funded && accounts.any { it.first == bank },
                onSave = { save(LedgerChange.SaveEntry(requireNotNull(draft), investment.takeUnless { existing })) },
                deletion = entry?.takeIf { canDelete }?.let { saved ->
                    val from = data.accountsById.getValue(saved.account).name
                    val to = data.accountsById.getValue(requireNotNull(saved.destination)).name
                    val date = preferences.dateStyle.format(saved.date)
                    val original = saved.withdrawalPrincipal?.let { "\nOriginal cost ${displayMoney(it)}" }.orEmpty()
                    Deletion("transfer", "${displayMoney(saved.amount)}$original\n$from → $to\n$date\n\nThis reverses the transfer.") {
                        save(LedgerChange.DeleteEntry(saved.id))
                    }
                },
                saveLabel = when {
                    entry != null -> "Save changes"
                    withdrawal -> "Record withdrawal"
                    else -> "Record investment"
                }
            )
            if (entry != null && !canDelete) {
                Text("Deleting this deposit would leave a negative balance. Adjust the withdrawals first.", color = Muted)
            }
        }
    }
}
