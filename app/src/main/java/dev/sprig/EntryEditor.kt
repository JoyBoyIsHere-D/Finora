package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryEditor(
    data: Ledger,
    entry: Entry?,
    defaultDate: LocalDate,
    dismiss: () -> Unit,
    save: SaveChange,
    paymentCard: String? = null,
    schedule: RecurringSchedule? = null,
    startRepeating: Boolean = false
) {
    val archived = entry?.let(data::archivedAccountFor)
    if (archived != null) {
        val location = when {
            archived.isCard -> "Manage cards"
            archived.isInvestment -> "Manage investments"
            else -> "Settings → Archived accounts"
        }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(if (archived.isCard) "Archived card" else "Archived account") },
            text = { Text("Restore ${archived.name} in $location before changing this transaction.") },
            confirmButton = { TextButton(onClick = dismiss) { Text("OK") } }
        )
        return
    }
    if (entry != null) {
        val investment = data.investmentFor(entry)
        if (investment != null) {
            InvestmentEditor(data, investment, entry, defaultDate, dismiss, save, schedule = schedule)
            return
        }
    }
    val preferences = LocalPreferences.current
    val balances = remember(data, entry) { data.balances(excludingId = entry?.id) }
    val initialAmount = entry?.amount ?: paymentCard?.let { -balances.getValue(it) }
    var kind by rememberSaveable {
        mutableStateOf(if (paymentCard != null) Kind.TRANSFER else entry?.kind ?: preferences.defaultKind)
    }
    var amount by rememberSaveable { mutableStateOf(initialAmount?.let(::editableAmount).orEmpty()) }
    var note by rememberSaveable { mutableStateOf(entry?.note.orEmpty()) }
    var title by rememberSaveable { mutableStateOf(entry?.title.orEmpty()) }
    val recurring = entry?.type == EntryType.RECURRING
    val reviewing = recurring && entry?.pending == true && schedule == null
    var repeatOptions by rememberRepeatOptions(schedule, startRepeating)
    val scheduling = repeatOptions.frequency != null
    var pending by rememberSaveable { mutableStateOf(entry?.pending == true && !recurring) }
    var day by rememberSaveable {
        mutableLongStateOf(entry?.day ?: defaultDate.toEpochDay())
    }
    val initialAccount = data.accountsById[entry?.account]
    var bank by rememberSaveable {
        mutableStateOf(initialAccount?.takeUnless { it.isCard }?.id ?: preferences.startingAccount(data))
    }
    var credit by rememberSaveable {
        mutableStateOf(initialAccount?.isCard ?: (bank.isEmpty() && data.activeCards.isNotEmpty()))
    }
    var card by rememberSaveable {
        mutableStateOf(initialAccount?.takeIf { it.isCard }?.id ?: data.activeCards.firstOrNull()?.id.orEmpty())
    }
    val source = if (kind == Kind.EXPENSE && credit) card else bank
    var target by rememberSaveable { mutableStateOf(paymentCard ?: entry?.destination.orEmpty()) }
    var expenseCategory by rememberSaveable {
        mutableStateOf(entry?.takeIf { it.kind == Kind.EXPENSE }?.category.orEmpty())
    }
    var incomeCategory by rememberSaveable {
        mutableStateOf(entry?.takeIf { it.kind == Kind.INCOME }?.category.orEmpty())
    }
    val category = if (kind == Kind.INCOME) incomeCategory else expenseCategory
    val categories = remember(data, kind) { data.categoriesFor(kind) }
    val originalCategory = entry?.takeIf { it.kind == kind && it.category == category }
        ?.let { data.categoriesById[it.category] }
    val transfer = kind == Kind.TRANSFER
    val accounts = data.activeStandardAccounts.map { it.id to it.name }
    val cards = data.activeCards.map { it.id to it.name }
    val destinations = accounts.filter { it.first != source } + cards.map { it.first to "Card · ${it.second}" }
    val receiver = target.takeIf { id -> destinations.any { it.first == id } } ?: destinations.firstOrNull()?.first
    val value = parseAmount(amount)
    val receivingCard = data.accountsById[receiver]?.takeIf { transfer && it.isCard }
    val sourceBalance = balances[source]
    val payment = receivingCard?.let {
        CardPayment(balances.getValue(it.id), sourceBalance ?: return@let null, value ?: 0L)
    }
    var confirmSurplus by rememberSaveable { mutableStateOf(false) }
    val ready = repeatOptions.valid(day, schedule != null) && sourceBalance != null && value != null && value > 0 && when {
        paymentCard != null -> receiver == paymentCard && payment?.canSettle == true
        transfer -> receiver != null
        else -> originalCategory != null || categories.any { it.id == category }
    }

    fun saveEntry() {
        val updated = Entry(
            id = entry?.id ?: newId(), kind = kind, amount = requireNotNull(value),
            account = source, destination = if (transfer) receiver else null,
            category = if (transfer) null else category, note = note.trim(), day = day,
            created = entry?.created ?: System.currentTimeMillis(),
            title = title.trim(), pending = pending,
            type = when {
                recurring -> EntryType.RECURRING
                transfer -> EntryType.REGULAR
                else -> entry?.type ?: EntryType.REGULAR
            }
        )
        save(repeatOptions.change(updated, schedule))
    }

    val heading = when {
        schedule != null -> "Edit schedule"
        reviewing -> "Review transaction"
        startRepeating && scheduling -> "Add schedule"
        paymentCard != null -> "Settle bill"
        entry == null -> "Add transaction"
        else -> "Edit transaction"
    }
    Sheet(heading, dismiss) {
        if (paymentCard == null) BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 288.dp * LocalDensity.current.fontScale) {
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kind.entries.forEach { option ->
                        FilterChip(kind == option, { kind = option }, label = { Text(option.label) })
                    }
                }
            } else {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Kind.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = option == kind, onClick = { kind = option },
                            shape = SegmentedButtonDefaults.itemShape(index, Kind.entries.size),
                            icon = {}
                        ) { Text(option.label) }
                    }
                }
            }
        }
        if (paymentCard != null && payment != null) {
            Text("${receivingCard.name} · Outstanding ${displayMoney(payment.outstanding)}")
        }
        TransactionAmount(amount, openInitially = entry == null && preferences.focusAmount) { amount = it }
        if (transfer) {
            PickerRow { cell ->
                val label = if (paymentCard == null) "From" else "Pay from"
                Picker(label, source, accounts, cell) { bank = it }
                if (paymentCard == null) {
                    Picker("To", receiver.orEmpty(), destinations, cell) { target = it }
                }
            }
            if (payment != null) {
                if (paymentCard == null) {
                    Text("${receivingCard.name} · Outstanding ${displayMoney(payment.outstanding)}", color = Muted)
                }
                Text("Account balance  ${displayMoney(payment.sourceBalance)}", color = Muted)
                if (!pending && !scheduling && value != null && payment.insufficientFunds) {
                    Text("This payment will leave the account below zero.", color = Coral)
                }
                if (!pending && !scheduling && payment.needsConfirmation) {
                    Text("Payment exceeds outstanding balance.", color = Coral)
                }
            }
        } else {
            CategoryPicker(category, categories, current = originalCategory) {
                if (kind == Kind.INCOME) incomeCategory = it else expenseCategory = it
            }
            if (categories.isEmpty()) {
                Text("Set a category to ${kind.label} or Both in Accounts → Categories.", color = Muted)
            }
            if (kind == Kind.EXPENSE && cards.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!credit, { credit = false }, label = { Text("Account") })
                    FilterChip(credit, { credit = true }, label = { Text("Credit card") })
                }
            }
            if (kind == Kind.EXPENSE && credit) {
                Picker("Credit card", card, cards) { card = it }
                val available = data.accountsById.getValue(card).availableCredit(balances.getValue(card))
                if (available < 0) Text("Over limit by ${displayMoney(-available)}", color = Coral)
                else Text("Available credit  ${displayMoney(available)}", color = Muted)
                if (!pending && !scheduling && value != null && value > available) {
                    Text("This purchase exceeds the credit limit.", color = Coral)
                }
            } else {
                Picker("Account", bank, accounts) { bank = it }
            }
        }
        if (sourceBalance == null) {
            Text("Add or restore an account in Accounts to continue.", color = Muted)
        } else if (transfer && destinations.isEmpty()) {
            Text("Add a second account in Accounts to transfer money.", color = Muted)
        }
        OutlinedTextField(
            value = title, onValueChange = { title = it }, label = { Text("Title (optional)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            value = note, onValueChange = { note = it }, label = { Text("Note (optional)") },
            modifier = Modifier.fillMaxWidth(), maxLines = 4
        )
        if (!recurring && (entry?.pending == true || entry?.type == EntryType.SUBSCRIPTION)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = pending, onCheckedChange = { pending = it })
                Text("Pending payment")
            }
        }
        if (!transfer && entry?.type == EntryType.BALANCE_CORRECTION) {
            Text("This correction only changes the account balance.", color = Muted)
        }
        if (paymentCard == null && (entry == null || schedule != null)) {
            RepeatFields(
                day, { day = it.toEpochDay() }, repeatOptions, editing = schedule != null,
                required = schedule != null || startRepeating
            ) { repeatOptions = it }
        } else {
            DateButton(LocalDate.ofEpochDay(day)) { day = it.toEpochDay() }
            if (recurring) Text("Changes affect only this occurrence.", color = Muted)
        }
        Actions(
            enabled = ready,
            onSave = {
                if (!pending && !scheduling && payment?.needsConfirmation == true) confirmSurplus = true
                else saveEntry()
            },
            deletion = entry?.takeIf { !scheduling }?.let { saved ->
                val name = saved.title.ifBlank { data.categoriesById[saved.category]?.name ?: saved.kind.label }
                val from = data.accountsById.getValue(saved.account).name
                val route = saved.destination?.let { "$from → ${data.accountsById.getValue(it).name}" } ?: from
                val date = preferences.dateStyle.format(saved.date)
                val effect = if (reviewing) "Other occurrences will stay unchanged." else "This cannot be undone."
                Deletion("transaction", "$name · ${displayMoney(saved.amount)}\n$route\n$date\n\n$effect") {
                    save(LedgerChange.DeleteEntry(saved.id))
                }
            },
            skipOccurrence = reviewing,
            saveLabel = when {
                paymentCard != null -> "Record payment"
                reviewing -> "Confirm transaction"
                scheduling -> "Save schedule"
                else -> "Save"
            }
        )
        if (confirmSurplus && ready && paymentCard == null && payment?.needsConfirmation == true) {
            Confirm(
                title = "Pay more than you owe?",
                message = "This payment will leave a credit balance of ${displayMoney(payment.creditAfterPayment)} " +
                    "on ${receivingCard.name}.",
                action = "Save payment",
                cancel = { confirmSurplus = false },
                confirm = {
                    confirmSurplus = false
                    saveEntry()
                }
            )
        }
    }
}
