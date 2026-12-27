package dev.sprig

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

private const val MAX_PAISE = 999_999_999_999L
const val OVERALL = "overall"

fun newId(): String = UUID.randomUUID().toString()

internal fun String.ledgerNameKey(): String = lowercase()

enum class Kind(val label: String) {
    EXPENSE("Expense"), INCOME("Income"), TRANSFER("Transfer")
}

enum class EntryType { REGULAR, SUBSCRIPTION, BALANCE_CORRECTION }

@Serializable
@Entity
data class Account(
    @PrimaryKey val id: String,
    val name: String,
    val opening: Long
)

@Serializable
@Entity
data class Category(
    @PrimaryKey val id: String,
    val name: String,
    val symbol: String
)

@Serializable
@Entity
data class Entry(
    @PrimaryKey val id: String,
    val kind: Kind,
    val amount: Long,
    val account: String,
    val destination: String?,
    val category: String?,
    val note: String,
    val day: Long,
    val created: Long,
    @ColumnInfo(defaultValue = "''") val title: String = "",
    @ColumnInfo(defaultValue = "0") val pending: Boolean = false,
    @ColumnInfo(defaultValue = "'REGULAR'") val type: EntryType = EntryType.REGULAR
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
    private val countsTowardCashFlow: Boolean
        get() = !pending && type != EntryType.BALANCE_CORRECTION
    val countsTowardSpending: Boolean get() = kind == Kind.EXPENSE && countsTowardCashFlow
    val countsTowardIncome: Boolean get() = kind == Kind.INCOME && countsTowardCashFlow
    fun involves(id: String) = account == id || destination == id
}

const val LEDGER_VERSION = 2

@Serializable
data class Ledger(
    val version: Int,
    val accounts: List<Account>,
    val categories: List<Category>,
    val entries: List<Entry>,
    val budgets: List<Budget>
) {
    // Derived lookups belong to this snapshot and are excluded from JSON backups.
    val accountsById by lazy { accounts.associateBy { it.id } }
    val categoriesById by lazy { categories.associateBy { it.id } }

    fun validate() {
        require(version == LEDGER_VERSION && accounts.isNotEmpty() && categories.isNotEmpty())
        val accountIds = accountsById.keys
        val categoryIds = categoriesById.keys
        require(accountIds.size == accounts.size && categoryIds.size == categories.size)
        require(OVERALL !in categoryIds && (accountIds + categoryIds).none { it.isBlank() })
        require(accounts.distinctBy { it.name.ledgerNameKey() }.size == accounts.size)
        require(categories.distinctBy { it.name.ledgerNameKey() }.size == categories.size)
        require(accounts.all { it.name.isNotBlank() && it.opening in -MAX_PAISE..MAX_PAISE })
        require(categories.all { it.name.isNotBlank() })
        require(entries.distinctBy { it.id }.size == entries.size)
        entries.forEach {
            require(it.amount in 1..MAX_PAISE && it.account in accountIds)
            require(it.date.year in 1..9999)
            if (it.kind == Kind.TRANSFER) {
                require(it.destination in accountIds && it.destination != it.account && it.category == null)
            } else {
                require(it.destination == null && it.category in categoryIds)
            }
        }
        require(budgets.distinctBy { it.id }.size == budgets.size)
        budgets.forEach { budget ->
            require(budget.id.isNotBlank() && budget.name.isNotBlank() && budget.limit in 1..MAX_PAISE)
            require(budget.start.year in CALENDAR_YEARS)
            val end = budget.end
            require(end != null || budget.frequency != BudgetFrequency.ONE_TIME)
            require(end == null || (end.year in CALENDAR_YEARS && end >= budget.start))
            require(categoryIds.containsAll(budget.categoryIds))
            require(budget.categoryIds.isEmpty() == (budget.categoryMode == BudgetCategoryMode.ALL))
        }
    }

    fun balances(): Map<String, Long> {
        val totals = accounts.associate { it.id to it.opening }.toMutableMap()
        for (entry in entries) {
            if (entry.pending) continue
            val change = if (entry.kind == Kind.INCOME) entry.amount else -entry.amount
            totals[entry.account] = totals.getValue(entry.account) + change
            entry.destination?.let { totals[it] = totals.getValue(it) + entry.amount }
        }
        return totals
    }

    fun month(period: YearMonth): Summary {
        val start = period.atDay(1).toEpochDay()
        val end = period.atEndOfMonth().toEpochDay()
        return Summary(entries.filter { it.day in start..end })
    }

    fun budgetProgress(month: YearMonth, today: LocalDate): List<BudgetProgress> {
        if (budgets.isEmpty()) return emptyList()
        val expenses = entries.filter(Entry::countsTowardSpending)
        return budgets.flatMap { budget ->
            val periods = budget.periodsIn(month)
            if (periods.isEmpty()) return@flatMap emptyList()
            val firstDay = periods.first().start.toEpochDay()
            val lastDay = periods.last().end.toEpochDay()
            val totals = LongArray(periods.size)
            for (entry in expenses) {
                if (entry.day !in firstDay..lastDay || !budget.matchesCategory(entry.category)) continue
                // The periods of a single budget are contiguous and never overlap.
                val index = periods.indexOfFirst { entry.day <= it.end.toEpochDay() }
                totals[index] += entry.amount
            }
            periods.mapIndexed { index, period ->
                BudgetProgress(budget, period, totals[index], today)
            }
        }.sortedWith(compareBy<BudgetProgress> { today !in it.period }.thenBy { it.period.start })
    }

    fun spendingChart(month: YearMonth, today: LocalDate): DailySpending? {
        val currentMonth = YearMonth.from(today)
        if (month > currentMonth) return null

        val endsToday = month == currentMonth
        val start = if (endsToday) today.minusDays(29) else month.atDay(1)
        val firstDay = start.toEpochDay()
        val totals = LongArray(if (endsToday) 30 else month.lengthOfMonth())
        for (entry in entries) {
            val offset = entry.day - firstDay
            if (offset >= 0 && offset < totals.size && entry.countsTowardSpending) {
                totals[offset.toInt()] += entry.amount
            }
        }
        return DailySpending(start, totals.toList(), endsToday)
    }

    companion object {
        fun initial() = Ledger(
            version = LEDGER_VERSION,
            accounts = listOf(Account(newId(), "Cash", 0)),
            categories = listOf(
                "Food" to "food", "Groceries" to "cart", "Transport" to "travel",
                "Shopping" to "bag", "Bills" to "bill", "Health" to "health",
                "Home" to "home", "Leisure" to "fun", "Salary" to "work", "Other" to "other"
            ).map { (name, symbol) -> Category(newId(), name, symbol) },
            entries = emptyList(),
            budgets = emptyList()
        )
    }
}

data class DailySpending(val start: LocalDate, val totals: List<Long>, val endsToday: Boolean)

class Summary(val entries: List<Entry>) {
    val income = entries.sumOf { if (it.countsTowardIncome) it.amount else 0L }
    val spending = entries.asSequence().filter(Entry::countsTowardSpending)
        .groupingBy { requireNotNull(it.category) }
        .fold(0L) { total, entry -> total + entry.amount }
    val spent = spending.values.sum()
}

fun parseAmount(text: String): Long? {
    val value = text.trim()
    if (!value.matches(Regex("-?(?:[0-9]+(?:\\.[0-9]{0,2})?|\\.[0-9]{1,2})"))) return null
    return value.toBigDecimalOrNull()?.movePointRight(2)
        ?.takeIf { it.abs() <= BigDecimal.valueOf(MAX_PAISE) }?.toLong()
}

fun editableAmount(paise: Long): String = BigDecimal.valueOf(paise, 2).stripTrailingZeros().toPlainString()

fun money(paise: Long, indianGrouping: Boolean = false, alwaysShowPaise: Boolean = false): String {
    val (rupees, fraction) = BigDecimal.valueOf(paise, 2).abs().toPlainString().split('.')
    val groupSize = if (indianGrouping) 2 else 3
    val prefix = rupees.dropLast(3).reversed().chunked(groupSize).joinToString(",").reversed()
    return buildString {
        if (paise < 0) append('-')
        append('₹')
        if (prefix.isNotEmpty()) append(prefix).append(',')
        append(rupees.takeLast(3))
        if (alwaysShowPaise || fraction != "00") append('.').append(fraction)
    }
}
