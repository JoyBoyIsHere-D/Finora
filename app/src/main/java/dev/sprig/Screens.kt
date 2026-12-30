package dev.sprig

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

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
                    BadgeIcon(Badge(Icons.Rounded.DonutLarge, DetailAccent))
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
            val padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ActionPair {
                Button(onClick = { editBudget(null) }, contentPadding = padding) {
                    Text("Add budget", textAlign = TextAlign.Center)
                }
                OutlinedButton(onClick = manageBudgets, contentPadding = padding) {
                    Text("Manage budgets", textAlign = TextAlign.Center)
                }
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
    today: LocalDate,
    manageCards: () -> Unit,
    manageInvestments: () -> Unit,
    manageCategories: () -> Unit,
    open: (Editor, String?) -> Unit
) {
    item {
        Panel {
            Heading("Accounts", "Add account") { open(Editor.ACCOUNT, null) }
            if (data.activeStandardAccounts.isEmpty()) Text("No active accounts", color = Muted)
            data.activeStandardAccounts.forEach { account ->
                DetailRow(
                    Badge(Icons.Rounded.AccountBalanceWallet, DetailAccent),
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
            LabelAndValue(label = {
                Text(if (count == 1) "1 active card" else "$count active cards", color = Muted)
            }) {
                Text("${displayMoney(data.homeBalances(balances).creditOwed)} total outstanding", color = Muted)
            }
            val dateStyle = LocalPreferences.current.dateStyle
            data.activeCards.forEach { card ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val due = dateStyle.format(card.nextDueDate(today))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BadgeIcon(Badge(Icons.Rounded.CreditCard, DetailAccent))
                    LabelAndValue(label = {
                        Column {
                            Text(card.name, fontWeight = FontWeight.Medium)
                            Text("Due $due", color = Muted, fontSize = 13.sp)
                        }
                    }) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(displayMoney(balances.getValue(card.id).amountOwed()), fontWeight = FontWeight.SemiBold)
                            Text("Outstanding", color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
    item {
        InvestmentPanel(data, balances, manageInvestments)
    }
    item {
        Panel {
            Heading("Categories", "Manage categories", manageCategories)
            val count = data.categories.size
            Text(if (count == 1) "1 category" else "$count categories", color = Muted)
        }
    }
}

@Composable
fun ManageCategoriesScreen(data: Ledger, modifier: Modifier, edit: (String) -> Unit) {
    LazyColumn(modifier.background(MaterialTheme.colorScheme.surface)) {
        if (data.categories.isEmpty()) {
            item { Text("No categories", Modifier.padding(18.dp), color = Muted) }
        }
        itemsIndexed(data.categories, key = { _, category -> category.id }) { index, category ->
            if (index > 0) {
                HorizontalDivider(
                    Modifier.padding(start = 72.dp, end = 18.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .clickable(role = Role.Button, onClickLabel = "Edit category") { edit(category.id) }
                    .padding(horizontal = 18.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BadgeIcon(category.badge())
                Box(Modifier.weight(1f)) {
                    LabelAndValue(label = {
                        Text(category.name, fontWeight = FontWeight.Medium)
                    }) {
                        Text(data.categoryUsage(category).label, color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = Muted)
            }
        }
    }
}
