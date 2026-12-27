package dev.sprig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun Ledger.accountName(id: String?) = accounts.first { it.id == id }.name

@Composable
fun EntryRow(entry: Entry, data: Ledger, edit: (String) -> Unit, showDate: Boolean = true) {
    val category = data.categories.find { it.id == entry.category }
    val description = category?.name ?: "Transfer"
    val account = data.accountName(entry.account)
    val route = if (entry.destination == null) account else "$account → ${data.accountName(entry.destination)}"
    val label = entry.title.ifBlank { entry.note }
    val details = listOfNotNull(
        "Pending".takeIf { entry.pending },
        "Subscription".takeIf { entry.type == EntryType.SUBSCRIPTION },
        LocalPreferences.current.dateStyle.format(entry.date, short = true).takeIf { showDate },
        description.takeIf { label.isNotBlank() },
        route
    ).joinToString(" · ")
    DetailRow(
        category?.badge() ?: Badge(Icons.Rounded.SwapHoriz, Muted),
        label.ifBlank { description }, details, { edit(entry.id) }
    ) {
        val (prefix, color) = when (entry.kind) {
            Kind.INCOME -> "+" to Positive
            Kind.EXPENSE -> "−" to MaterialTheme.colorScheme.onSurface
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

    fun reset(selectedCategory: String? = null, selectedAccount: String? = null) {
        query = ""
        account = selectedAccount.orEmpty()
        category = selectedCategory.orEmpty()
        kind = null
    }

    fun matches(entry: Entry, categoryName: String?, accountName: String?, destinationName: String?): Boolean {
        val term = query.trim()
        return (account.isEmpty() || entry.involves(account)) &&
            (category.isEmpty() || entry.category == category) &&
            (kind == null || entry.kind == kind) &&
            (entry.note.contains(term, true) || entry.title.contains(term, true) ||
                entry.kind.label.contains(term, true) || categoryName?.contains(term, true) == true ||
                accountName?.contains(term, true) == true || destinationName?.contains(term, true) == true)
    }
}

fun LazyListScope.history(data: Ledger, summary: Summary, filter: HistoryFilter, edit: (String) -> Unit) {
    val categories = data.categories.associateBy { it.id }
    val accounts = data.accounts.associateBy { it.id }
    val results = summary.entries.filter { entry ->
        filter.matches(
            entry, categories[entry.category]?.name, accounts[entry.account]?.name, accounts[entry.destination]?.name
        )
    }
    item { Filters(data, filter, Summary(results)) }
    for ((date, entries) in results.groupBy { it.date }.toSortedMap(compareByDescending { it })) {
        item(key = "activity-day-$date") {
            Text(
                LocalPreferences.current.dateStyle.format(date),
                modifier = Modifier.padding(horizontal = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                color = Muted
            )
        }
        items(entries, key = { "activity-entry-${it.id}" }) { entry ->
            Panel { EntryRow(entry, data, edit, showDate = false) }
        }
    }
}

@Composable
private fun Filters(data: Ledger, filter: HistoryFilter, totals: Summary) = with(filter) {
    Panel {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search transactions") }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Picker("Account", account, listOf("" to "All accounts") + data.accounts.map { it.id to it.name }, Modifier.weight(1f)) { account = it }
            CategoryPicker(category, data.categories, Modifier.weight(1f), extraOption = "" to "All categories") {
                category = it
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = kind == null, onClick = { kind = null }, label = { Text("All types") })
            Kind.entries.forEach { type ->
                FilterChip(selected = kind == type, onClick = { kind = type }, label = { Text(type.label) })
            }
        }
        Text("In ${displayMoney(totals.income)}   ·   Out ${displayMoney(totals.spent)}", color = Muted, fontSize = 14.sp)
        if (totals.entries.isEmpty()) Text("No matching transactions this month.", color = Muted)
    }
}

@Composable
fun BudgetLine(name: String, budget: Budget, summary: Summary, badge: Badge? = null, edit: () -> Unit) {
    val spent = summary.spentFor(budget.scope)
    val remaining = budget.limit - spent
    val tone = if (remaining < 0) Coral else Positive
    Column(
        Modifier.fillMaxWidth().clickable(onClick = edit).padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            badge?.let { BadgeIcon(it, compact = true) }
            Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(if (remaining >= 0) "${displayMoney(remaining)} left" else "${displayMoney(-remaining)} over", color = tone, fontSize = 14.sp)
        }
        LinearProgressIndicator(
            progress = { (spent.toFloat() / budget.limit).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(9.dp), color = tone, trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Text("${displayMoney(spent)} of ${displayMoney(budget.limit)}", color = Muted, fontSize = 13.sp)
        summary.dailyAllowance(budget)?.let { allowance ->
            val amount = displayMoney(allowance)
            Text(
                if (summary.daysLeft == 1) "You can spend $amount today"
                else "You can spend $amount a day for the remaining ${summary.daysLeft} days",
                color = tone, fontWeight = FontWeight.Medium, fontSize = 14.sp
            )
        }
    }
}

@Composable
fun SpendingPanel(data: Ledger, summary: Summary, showHistory: (String) -> Unit) {
    Panel {
        Heading("Spending by category")
        if (summary.spent == 0L) {
            Text("Your breakdown will appear after your first expense.", color = Muted)
            return@Panel
        }
        val slices = summary.spending.map { (id, sum) ->
            data.categories.first { it.id == id } to sum
        }.sortedByDescending { it.second }
        Box(Modifier.align(Alignment.CenterHorizontally).padding(12.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(152.dp)) {
                var start = -90f
                slices.forEach { (category, amount) ->
                    val sweep = 360f * amount / summary.spent
                    drawArc(category.badge().color, start, sweep, false, style = Stroke(16.dp.toPx(), cap = StrokeCap.Butt))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Spent", color = Muted, fontSize = 13.sp)
                Text(displayMoney(summary.spent), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
        for ((category, amount) in slices) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { showHistory(category.id) }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BadgeIcon(category.badge())
                Text(category.name, Modifier.weight(1f))
                Text("${(amount.toDouble() * 100 / summary.spent).toInt()}%", color = Muted, fontSize = 13.sp)
                Text(displayMoney(amount), fontWeight = FontWeight.Medium)
            }
        }
    }
}
