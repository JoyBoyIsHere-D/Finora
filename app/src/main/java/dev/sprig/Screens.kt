package dev.sprig

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight

fun LazyListScope.home(
    data: Ledger,
    summary: Summary,
    total: Long,
    preferences: Preferences,
    spending: DailySpending?,
    addEntry: () -> Unit,
    editEntry: (String) -> Unit,
    editBudget: (String?) -> Unit,
    showHistory: (String?) -> Unit
) {
    val overall = data.budgets.find { it.scope == OVERALL }
    item { BalanceCard(total, summary) }
    if (preferences.showBudget) item {
        Panel {
            if (overall != null) {
                BudgetLine("Monthly budget", overall, summary) { editBudget(OVERALL) }
            } else {
                Heading("Monthly budget", "Set budget") { editBudget(OVERALL) }
            }
        }
    }
    item {
        Panel {
            Heading("Recent activity", "See all") { showHistory(null) }
            if (summary.entries.isEmpty()) {
                EmptyMonth { addEntry() }
            }
            summary.entries.take(preferences.recentCount).forEach { EntryRow(it, data, editEntry) }
        }
    }
    if (spending != null) item { SpendingChart(spending) }
    if (preferences.showBreakdown && summary.spent > 0) item { SpendingPanel(data, summary, showHistory) }
}

fun LazyListScope.budgets(
    data: Ledger,
    summary: Summary,
    editBudget: (String?) -> Unit,
    showHistory: (String?) -> Unit
) {
    item {
        Panel {
            Heading("Monthly limits", "Add limit") { editBudget(null) }
            if (data.budgets.isEmpty()) Text("Set a spending limit for all expenses or a category.", color = Muted)
        }
    }
    items(data.budgets.sortedBy { it.scope != OVERALL }, key = { "budget-${it.scope}" }) { limit ->
        val category = data.categories.find { it.id == limit.scope }
        Panel {
            BudgetLine(category?.name ?: "All spending", limit, summary, category?.badge()) {
                editBudget(limit.scope)
            }
        }
    }
    item { SpendingPanel(data, summary, showHistory) }
}

fun LazyListScope.accounts(
    data: Ledger,
    balances: Map<String, Long>,
    open: (Editor, String?) -> Unit
) {
    item {
        Panel {
            Heading("All accounts", "Add account") { open(Editor.ACCOUNT, null) }
            data.accounts.forEach { account ->
                DetailRow(
                    Badge(Icons.Rounded.AccountBalanceWallet, MaterialTheme.colorScheme.primary),
                    account.name, "Opening " + displayMoney(account.opening),
                    { open(Editor.ACCOUNT, account.id) }
                ) { Text(displayMoney(balances.getValue(account.id)), fontWeight = FontWeight.SemiBold) }
            }
        }
    }
    item {
        Panel {
            Heading("Categories", "Add category") { open(Editor.CATEGORY, null) }
            data.categories.forEach { category ->
                DetailRow(category.badge(), category.name, null, { open(Editor.CATEGORY, category.id) }) {
                    Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
                }
            }
        }
    }
}
