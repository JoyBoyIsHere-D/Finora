package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
        if (budgetProgress.isEmpty()) {
            Panel {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BadgeIcon(Badge(Icons.Rounded.DonutLarge, MaterialTheme.colorScheme.primary))
                    Text(
                        if (data.budgets.isEmpty()) "Set your first budget" else "No budgets this month",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        if (data.budgets.isEmpty()) "Set a spending limit for all purchases or selected categories. See how much you have left each day."
                        else "Add a budget for this month or manage budgets from other months.",
                        color = Muted, textAlign = TextAlign.Center
                    )
                    Button(onClick = { editBudget(null) }) { Text("Add budget") }
                    if (data.budgets.isNotEmpty()) {
                        OutlinedButton(onClick = manageBudgets) { Text("Manage budgets") }
                    }
                }
            }
        } else {
            PickerRow { cell ->
                Button(onClick = { editBudget(null) }, modifier = cell) { Text("Add budget") }
                OutlinedButton(onClick = manageBudgets, modifier = cell) { Text("Manage budgets") }
            }
        }
    }
    items(budgetProgress, key = { "budget-${it.budget.id}-${it.period.start}" }) { progress ->
        Panel {
            BudgetLine(progress, data.categoriesById) {
                editBudget(progress.budget.id)
            }
        }
    }
    if (summary.spent > 0 || budgetProgress.isNotEmpty()) item { SpendingPanel(data, summary, showHistory) }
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
