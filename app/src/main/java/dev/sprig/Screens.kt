package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

fun LazyListScope.home(
    data: Ledger,
    summary: Summary,
    balances: HomeBalances,
    preferences: Preferences,
    spending: DailySpending?,
    budgetProgress: List<BudgetProgress>,
    addEntry: () -> Unit,
    editEntry: (String) -> Unit,
    editBudget: (String?) -> Unit,
    showBudgets: () -> Unit,
    showHistory: (String?) -> Unit
) {
    item { BalanceCard(balances, summary) }
    if (preferences.showBudget) item {
        Panel {
            if (budgetProgress.isNotEmpty()) {
                Heading("Budgets", "See all", showBudgets)
                budgetProgress.take(2).forEachIndexed { index, progress ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    BudgetLine(progress, data.categoriesById) { editBudget(progress.budget.id) }
                }
            } else {
                Heading("Budgets", "Add budget") { editBudget(null) }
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
    budgetProgress: List<BudgetProgress>,
    editBudget: (String?) -> Unit,
    manageBudgets: () -> Unit,
    showHistory: (String?) -> Unit
) {
    item {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { editBudget(null) }, modifier = Modifier.weight(1f)) { Text("Add budget") }
            if (data.budgets.isNotEmpty()) {
                OutlinedButton(onClick = manageBudgets, modifier = Modifier.weight(1f)) { Text("Manage budgets") }
            }
        }
    }
    if (budgetProgress.isEmpty()) item {
        Panel { Text("No budgets for this month.", color = Muted, style = MaterialTheme.typography.bodyMedium) }
    }
    items(budgetProgress, key = { "budget-${it.budget.id}-${it.period.start}" }) { progress ->
        Panel {
            BudgetLine(progress, data.categoriesById) {
                editBudget(progress.budget.id)
            }
        }
    }
    item { SpendingPanel(data, summary, showHistory) }
}

fun LazyListScope.accounts(
    data: Ledger,
    balances: Map<String, Long>,
    manageCards: () -> Unit,
    open: (Editor, String?) -> Unit
) {
    item {
        Panel {
            Heading("Accounts", "Add account") { open(Editor.ACCOUNT, null) }
            data.standardAccounts.forEach { account ->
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
            Heading("Credit cards", "Manage cards", manageCards)
            val count = data.activeCards.size
            Text(if (count == 1) "1 active card" else "$count active cards", color = Muted)
            Text(
                "${displayMoney(data.homeBalances(balances).creditOwed)} outstanding",
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    item {
        Panel {
            Heading("Categories", "Add category") { open(Editor.CATEGORY, null) }
            data.categories.forEach { category ->
                DetailRow(category.badge(), category.name, data.categoryUsage(category).label, { open(Editor.CATEGORY, category.id) }) {
                    Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
                }
            }
        }
    }
}
