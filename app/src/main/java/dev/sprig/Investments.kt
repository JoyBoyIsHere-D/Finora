package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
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

private enum class Movement(val label: String) {
    INVEST("Invest"), WITHDRAW("Withdraw")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InvestmentEditor(
    data: Ledger,
    investment: Account,
    entry: Entry?,
    today: LocalDate,
    dismiss: () -> Unit,
    save: SaveChange,
    showActivity: ((String) -> Unit)? = null,
    schedule: RecurringSchedule? = null
) {
    val preferences = LocalPreferences.current
    var repeatOptions by rememberRepeatOptions(schedule, false)
    val scheduling = repeatOptions.frequency != null
    val recurring = entry?.type == EntryType.RECURRING
    val reviewing = recurring && entry?.pending == true && schedule == null
    val entryId = rememberSaveable { entry?.id ?: newId() }
    val created = rememberSaveable { entry?.created ?: System.currentTimeMillis() }
    val currentBalances = remember(data) { data.balances() }
    val beforeTransfer = remember(data, entry) {
        if (entry == null) currentBalances else data.balances(excludingId = entry.id)
    }
    val balance = beforeTransfer[investment.id] ?: 0L
    val focus = LocalFocusManager.current
    var mode by rememberSaveable {
        mutableStateOf(if (entry?.withdrawalPrincipal != null) Movement.WITHDRAW else Movement.INVEST)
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
            type = if (recurring) EntryType.RECURRING else EntryType.REGULAR,
            withdrawalPrincipal = principal
        )
    } else null
    val funded = remember(data, entry, day, cash, principal, mode, bank) {
        draft == null || data.investmentFunded(investment, entry?.id, draft)
    }
    val canDelete = remember(data, entry) { entry != null && data.investmentFunded(investment, entry.id) }
    Sheet(if (schedule == null) investment.name else "Edit schedule · ${investment.name}", dismiss) {
        if (entry == null) {
            LabelAndValue(label = { Text("Invested  ${displayMoney(balance)}", color = Muted) }) {
                if (showActivity != null) {
                    TextButton(onClick = { showActivity(investment.id) }) { Text("View activity") }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (option in Movement.entries) {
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
            !scheduling && principal != null && principal > balance ->
                Text("Original cost cannot exceed ${displayMoney(balance)}.", color = Coral)
            !scheduling && !funded -> Text("This would leave a negative investment balance. Check the date and amount.", color = Coral)
            !scheduling && draft != null -> {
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
        if (entry == null || schedule != null) {
            RepeatFields(day, { day = it.toEpochDay() }, repeatOptions, schedule != null) { repeatOptions = it }
        } else {
            DateButton(LocalDate.ofEpochDay(day)) { day = it.toEpochDay() }
            if (recurring) Text("Changes affect only this occurrence.", color = Muted)
        }
        Actions(
            enabled = draft != null && (scheduling || funded) && accounts.any { it.first == bank } &&
                repeatOptions.valid(day, schedule != null),
            onSave = { save(repeatOptions.change(requireNotNull(draft), schedule)) },
            deletion = entry?.takeIf { !scheduling && canDelete }?.let { saved ->
                val from = data.accountsById.getValue(saved.account).name
                val to = data.accountsById.getValue(requireNotNull(saved.destination)).name
                val date = preferences.dateStyle.format(saved.date)
                val original = saved.withdrawalPrincipal?.let { "\nOriginal cost ${displayMoney(it)}" }.orEmpty()
                val effect = if (reviewing) "Other occurrences will stay unchanged." else "This reverses the transfer."
                Deletion("transfer", "${displayMoney(saved.amount)}$original\n$from → $to\n$date\n\n$effect") {
                    save(LedgerChange.DeleteEntry(saved.id))
                }
            },
            skipOccurrence = reviewing,
            saveLabel = when {
                scheduling -> "Save schedule"
                reviewing -> "Confirm transfer"
                entry != null -> "Save changes"
                withdrawal -> "Record withdrawal"
                else -> "Record investment"
            }
        )
        if (entry != null && !scheduling && !canDelete) {
            Text("Deleting this deposit would leave a negative balance. Adjust the withdrawals first.", color = Muted)
        }
    }
}
