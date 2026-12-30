package dev.sprig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val CORRECTION_LABEL = "Balance correction"

@Composable
fun EntryRow(entry: Entry, data: Ledger, edit: (String) -> Unit, showDate: Boolean = true) {
    val category = data.categoriesById[entry.category]
    val description = category?.name ?: entry.investmentAction(data) ?: "Transfer"
    val account = data.accountsById.getValue(entry.account).name
    val route = entry.destination?.let { "$account → ${data.accountsById.getValue(it).name}" } ?: account
    val label = entry.title.ifBlank { entry.note }
    val correction = entry.type == EntryType.BALANCE_CORRECTION
    val title = label.ifBlank { description }
    val details = listOfNotNull(
        "Pending".takeIf { entry.pending },
        "Recurring".takeIf { entry.type == EntryType.RECURRING },
        "Subscription".takeIf { entry.type == EntryType.SUBSCRIPTION },
        LocalPreferences.current.dateStyle.format(entry.date, short = true).takeIf { showDate },
        description.takeIf { label.isNotBlank() && !(correction && it.equals(CORRECTION_LABEL, true)) },
        route,
        entry.realizedReturn?.takeUnless { entry.pending }?.let { investmentResult(it) }
    ).joinToString(" · ")
    DetailRow(
        category?.badge() ?: Badge(Icons.Rounded.SwapHoriz, Muted),
        title, details, { edit(entry.id) },
        status = CORRECTION_LABEL.takeIf { correction && !title.equals(it, true) }
    ) {
        val (prefix, color) = when (entry.kind) {
            Kind.INCOME -> "+" to Positive
            Kind.EXPENSE -> "−" to Negative
            Kind.TRANSFER -> "" to Muted
        }
        Text(prefix + displayMoney(entry.amount), color = color, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun EmptyMonth(add: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Eco, null, tint = Positive, modifier = Modifier.size(36.dp))
        Text("No activity this month", color = Muted, modifier = Modifier.padding(vertical = 10.dp))
        OutlinedButton(onClick = add) { Text("Add transaction") }
    }
}

class HistoryFilter {
    var query by mutableStateOf("")
    var account by mutableStateOf("")
    var category by mutableStateOf("")
    var kind by mutableStateOf<Kind?>(null)
    var spendingOnly by mutableStateOf(false)
        private set
    val active: Boolean
        get() = query.isNotEmpty() || account.isNotEmpty() || category.isNotEmpty() || kind != null || spendingOnly

    companion object {
        val Saver = mapSaver(
            save = { filter: HistoryFilter ->
                mapOf(
                    "query" to filter.query, "account" to filter.account,
                    "category" to filter.category, "kind" to filter.kind?.name,
                    "spendingOnly" to filter.spendingOnly
                )
            },
            restore = { fields ->
                HistoryFilter().apply {
                    query = fields["query"] as String
                    account = fields["account"] as String
                    category = fields["category"] as String
                    kind = Kind.entries.find { it.name == fields["kind"] }
                    spendingOnly = fields["spendingOnly"] == true
                }
            }
        )
    }

    fun reconcile(data: Ledger) {
        if (account !in data.accountsById) account = ""
        if (category.isNotEmpty() && category !in data.categoriesById) {
            category = ""
            spendingOnly = false
        }
    }

    fun reset(selectedCategory: String? = null, selectedAccount: String? = null) {
        query = ""
        account = selectedAccount.orEmpty()
        category = selectedCategory.orEmpty()
        spendingOnly = category.isNotEmpty()
        kind = if (spendingOnly) Kind.EXPENSE else null
    }

    fun selectKind(value: Kind?) {
        spendingOnly = false
        kind = value
    }

    fun matches(entry: Entry, data: Ledger): Boolean {
        if (account.isNotEmpty() && !entry.involves(account)) return false
        if (category.isNotEmpty() && entry.category != category) return false
        if (kind != null && entry.kind != kind) return false
        if (spendingOnly && !entry.countsTowardSpending) return false

        val term = query.trim()
        fun String?.matchesTerm() = this?.contains(term, ignoreCase = true) == true
        return term.isEmpty() || entry.note.matchesTerm() || entry.title.matchesTerm() ||
            (entry.type == EntryType.BALANCE_CORRECTION && CORRECTION_LABEL.matchesTerm()) ||
            (entry.type == EntryType.RECURRING && "Recurring".matchesTerm()) ||
            (entry.pending && "Pending".matchesTerm()) ||
            entry.investmentAction(data).matchesTerm() || entry.kind.label.matchesTerm() ||
            data.categoriesById[entry.category]?.name.matchesTerm() ||
            data.accountsById[entry.account]?.name.matchesTerm() ||
            data.accountsById[entry.destination]?.name.matchesTerm()
    }
}

fun LazyListScope.history(data: Ledger, summary: Summary, filter: HistoryFilter, edit: (String) -> Unit) {
    val results = summary.entries.filter { filter.matches(it, data) }
    val totals = if (results.size == summary.entries.size) summary else Summary(results)
    item { Filters(data, filter, totals) }
    for ((date, entries) in results.groupBy { it.date }.toSortedMap(compareByDescending { it })) {
        item(key = "activity-day-$date") {
            Text(
                LocalPreferences.current.dateStyle.format(date),
                modifier = Modifier.padding(top = 10.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                color = Muted
            )
        }
        items(entries, key = { "activity-entry-${it.id}" }) { entry ->
            EntryRow(entry, data, edit, showDate = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(data: Ledger, filter: HistoryFilter, totals: Summary) = with(filter) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search transactions") }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
            }
        )
        PickerRow { cell ->
            Picker("Account", account, listOf("" to "All accounts") + data.accounts.map { it.id to it.name }, cell) { account = it }
            CategoryPicker(category, data.categories, cell, extraOption = "" to "All categories") {
                category = it
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = kind == null, onClick = { selectKind(null) }, label = { Text("All types") })
            Kind.entries.forEach { type ->
                FilterChip(selected = kind == type, onClick = { selectKind(type) }, label = { Text(type.label) })
            }
            if (spendingOnly) {
                InputChip(
                    selected = true,
                    onClick = { selectKind(Kind.EXPENSE) },
                    label = { Text("Posted spending only") },
                    trailingIcon = { Icon(Icons.Rounded.Close, "Show all expenses", Modifier.size(16.dp)) }
                )
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "In ${displayMoney(totals.income)}   ·   Out ${displayMoney(totals.spent)}",
                Modifier.align(Alignment.CenterVertically), color = Muted, fontSize = 14.sp
            )
            if (active) TextButton(onClick = { reset() }) { Text("Reset filters") }
        }
        if (totals.entries.isEmpty()) {
            Text(
                if (active) "No matches this month. Try another month or reset the filters."
                else "No activity this month. Tap + to add a transaction.",
                color = Muted
            )
        }
    }
}

@Composable
fun BudgetLine(progress: BudgetProgress, categoriesById: Map<String, Category>, edit: () -> Unit) {
    val (budget, period, spent, today) = progress
    val remaining = progress.remaining
    val tone = if (remaining < 0) Coral else Positive
    val dates = LocalPreferences.current.dateStyle
    val category = categoriesById[budget.categoryIds.singleOrNull()]
    val categoryLabel = when (budget.categoryMode) {
        BudgetCategoryMode.ALL -> "All categories"
        BudgetCategoryMode.INCLUDE -> category?.name ?: "${budget.categoryIds.size} included categories"
        BudgetCategoryMode.EXCLUDE -> category?.let { "Excludes ${it.name}" } ?: "${budget.categoryIds.size} excluded categories"
    }
    val paymentLabel = budget.paymentMethod.takeUnless { it == BudgetPaymentMethod.ALL }?.label
    val status = when {
        today < period.start -> "Upcoming"
        today > period.end -> "Ended"
        else -> null
    }
    val typography = MaterialTheme.typography
    val sameYear = period.start.year == period.end.year
    val startDate = dates.format(period.start, short = sameYear)
    val endDate = dates.format(period.end, short = sameYear)
    val dateRange = if (period.start == period.end) startDate else "$startDate – $endDate"
    val fraction = (spent.toFloat() / budget.limit).coerceIn(0f, 1f)
    Column(
        Modifier.fillMaxWidth().clickable(onClick = edit).padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val badge = category?.takeIf { budget.categoryMode == BudgetCategoryMode.INCLUDE }?.badge()
                ?: Badge(Icons.Rounded.AccountBalanceWallet, DetailAccent)
            BadgeIcon(badge)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(budget.name, style = typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(status, dateRange, budget.frequency.label).joinToString(" · "),
                    style = typography.bodySmall, color = Muted
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = Muted, modifier = Modifier.size(18.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (remaining >= 0) "${displayMoney(remaining)} left" else "${displayMoney(-remaining)} over",
                style = typography.titleLarge, fontWeight = FontWeight.SemiBold,
                color = if (remaining < 0) tone else MaterialTheme.colorScheme.onSurface
            )
            Text(
                listOfNotNull(
                    "${displayMoney(spent)} of ${displayMoney(budget.limit)} spent",
                    categoryLabel.takeUnless { paymentLabel != null && budget.categoryMode == BudgetCategoryMode.ALL },
                    paymentLabel
                ).joinToString(" · "),
                style = typography.bodySmall, color = Muted
            )
        }
        Box(
            Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) }
        ) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(CircleShape).background(tone))
        }
        progress.dailyAllowance?.let { allowance ->
            val amount = displayMoney(allowance)
            Text(
                when {
                    today < period.start -> "$amount / day once the period starts"
                    progress.daysLeft == 1L -> "$amount available today"
                    else -> "$amount / day · ${progress.daysLeft} days left"
                },
                color = Muted, style = typography.labelSmall
            )
        }
    }
}

@Composable
fun SpendingPanel(data: Ledger, summary: Summary, showHistory: (String) -> Unit) {
    Panel {
        Heading("Spending by category")
        if (summary.spent == 0L) {
            Text("No posted expenses this month. Purchases appear here once they’re paid.", color = Muted)
            return@Panel
        }
        val slices = remember(data, summary) {
            summary.spending.map { (id, sum) -> data.categoriesById.getValue(id) to sum }
                .sortedByDescending { it.second }
        }
        val shares = remember(slices) { spendingPercentages(slices.map { it.second }) }
        val total = displayMoney(summary.spent)
        val outside = total.length * LocalDensity.current.fontScale > 12
        Box(Modifier.align(Alignment.CenterHorizontally).padding(12.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(152.dp)) {
                var start = -90f
                slices.forEach { (category, amount) ->
                    val sweep = 360f * amount / summary.spent
                    drawArc(category.badge().color, start, sweep, false, style = Stroke(16.dp.toPx(), cap = StrokeCap.Butt))
                    start += sweep
                }
            }
            if (outside) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(slices.size.toString(), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text(if (slices.size == 1) "Category" else "Categories", color = Muted, fontSize = 12.sp)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Spent", color = Muted, fontSize = 13.sp)
                    Text(total, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
        if (outside) LabelAndValue(label = { Text("Spent", color = Muted) }) {
            Text(total, fontWeight = FontWeight.Bold)
        }
        slices.forEachIndexed { index, (category, amount) ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { showHistory(category.id) }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BadgeIcon(category.badge())
                LabelAndValue(label = { Text(category.name) }) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(displayMoney(amount), fontWeight = FontWeight.Medium)
                        Text("${shares[index]}%", color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
