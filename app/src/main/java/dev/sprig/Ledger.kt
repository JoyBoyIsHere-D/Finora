package dev.sprig

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

internal const val MAX_PAISE = 999_999_999_999L
const val OVERALL = "overall"

fun newId(): String = UUID.randomUUID().toString()

internal fun String.ledgerNameKey(): String = lowercase()

enum class Kind(val label: String) {
    EXPENSE("Expense"), INCOME("Income"), TRANSFER("Transfer")
}

enum class EntryType { REGULAR, SUBSCRIPTION, BALANCE_CORRECTION, RECURRING }

enum class AccountType(val investmentLabel: String? = null) {
    STANDARD, CREDIT_CARD, MUTUAL_FUNDS("Mutual funds"), STOCKS("Stocks"), ETFS("ETFs")
}

@Serializable
@Entity
data class Account(
    @PrimaryKey val id: String,
    val name: String,
    val opening: Long,
    @ColumnInfo(defaultValue = "'STANDARD'") val accountType: AccountType = AccountType.STANDARD,
    val creditLimit: Long? = null,
    val paymentDueDay: Int? = null,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false
) {
    val isCard: Boolean get() = accountType == AccountType.CREDIT_CARD
    val isStandard: Boolean get() = accountType == AccountType.STANDARD
    val isInvestment: Boolean get() = accountType.investmentLabel != null

    fun nextDueDate(today: LocalDate): LocalDate {
        val day = requireNotNull(paymentDueDay)
        fun due(month: YearMonth) = month.atDay(minOf(day, month.lengthOfMonth()))
        val month = YearMonth.from(today)
        return due(month).takeUnless { it < today } ?: due(month.plusMonths(1))
    }

    fun availableCredit(balance: Long): Long = requireNotNull(creditLimit) + balance
}

@Serializable
@Entity
data class Category(
    @PrimaryKey val id: String,
    val name: String,
    val symbol: String,
    val usage: CategoryUsage? = null
)

enum class CategoryUsage(val label: String) {
    EXPENSE("Expense"), INCOME("Income"), BOTH("Both");

    fun accepts(kind: Kind): Boolean = when (kind) {
        Kind.EXPENSE -> this != INCOME
        Kind.INCOME -> this != EXPENSE
        Kind.TRANSFER -> false
    }
}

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
    @ColumnInfo(defaultValue = "'REGULAR'") val type: EntryType = EntryType.REGULAR,
    // On withdrawal, amount is cash received and this is the original cost removed.
    val withdrawalPrincipal: Long? = null
) {
    val realizedReturn: Long? get() = withdrawalPrincipal?.let { amount - it }
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
    private val countsTowardCashFlow: Boolean
        get() = !pending && type != EntryType.BALANCE_CORRECTION
    val countsTowardSpending: Boolean get() = kind == Kind.EXPENSE && countsTowardCashFlow
    val countsTowardIncome: Boolean get() = kind == Kind.INCOME && countsTowardCashFlow
    fun involves(id: String) = account == id || destination == id
}

enum class AccountRemoval { DELETE, ARCHIVE, DEBT, SURPLUS, PENDING, SCHEDULED }

const val LEDGER_VERSION = 9

@Serializable
data class Ledger(
    val version: Int,
    val accounts: List<Account>,
    val categories: List<Category>,
    val entries: List<Entry>,
    val budgets: List<Budget>,
    val schedules: List<RecurringSchedule> = emptyList()
) {
    // Derived lookups belong to this snapshot and are excluded from JSON backups.
    val accountsById by lazy { accounts.associateBy { it.id } }
    val activeStandardAccounts by lazy { accounts.filter { it.isStandard && !it.archived } }
    val archivedStandardAccounts by lazy { accounts.filter { it.isStandard && it.archived } }
    val investments by lazy { accounts.filter { it.isInvestment } }
    val activeInvestments by lazy { investments.filterNot { it.archived } }
    val pendingRecurring by lazy { entries.filter { it.pending && it.type == EntryType.RECURRING } }
    val activeCards by lazy { accounts.filter { it.isCard && !it.archived } }
    val archivedCards by lazy { accounts.filter { it.isCard && it.archived } }
    val categoriesById by lazy { categories.associateBy { it.id } }

    // Legacy and imported categories have no explicit usage. Scan history once per snapshot.
    private val inferredUsage by lazy {
        val usage = mutableMapOf<String, CategoryUsage>()
        for (entry in entries) {
            val id = entry.category ?: continue
            if (entry.type == EntryType.BALANCE_CORRECTION) continue
            val kind = when (entry.kind) {
                Kind.INCOME -> CategoryUsage.INCOME
                Kind.EXPENSE -> CategoryUsage.EXPENSE
                Kind.TRANSFER -> continue
            }
            val previous = usage[id]
            usage[id] = if (previous == null || previous == kind) kind else CategoryUsage.BOTH
        }
        usage
    }

    fun categoryUsage(category: Category): CategoryUsage {
        category.usage?.let { return it }
        val name = category.name.substringBefore(" / ").trim().ledgerNameKey()
        if (name == "other") return CategoryUsage.BOTH
        inferredUsage[category.id]?.let { return it }
        return when (name) {
            "salary", "income", "wages", "bonus", "dividends", "interest income",
            "freelance", "paycheck", "pension", "refund", "refunds" -> CategoryUsage.INCOME
            "work", "gifts", "miscellaneous", "balance correction" -> CategoryUsage.BOTH
            else -> CategoryUsage.EXPENSE
        }
    }

    fun categoriesFor(kind: Kind): List<Category> = categories.filter { categoryUsage(it).accepts(kind) }

    fun accountRemoval(id: String, balances: Map<String, Long>): AccountRemoval {
        val account = accountsById.getValue(id)
        val balance = balances.getValue(id)
        return when {
            entries.any { it.pending && it.involves(id) } -> AccountRemoval.PENDING
            schedules.any { it.account == id || it.destination == id } -> AccountRemoval.SCHEDULED
            balance < 0 -> AccountRemoval.DEBT
            balance > 0 -> AccountRemoval.SURPLUS
            (account.isCard || account.isInvestment) && entries.none { it.involves(id) } -> AccountRemoval.DELETE
            else -> AccountRemoval.ARCHIVE
        }
    }

    fun archivedAccountFor(entry: Entry): Account? =
        accountsById[entry.account]?.takeIf { it.archived }
            ?: accountsById[entry.destination]?.takeIf { it.archived }

    fun validate(allowLegacyEntryDates: Boolean = false) {
        require(version == LEDGER_VERSION && accounts.isNotEmpty() && categories.isNotEmpty())
        val accountIds = accountsById.keys
        val categoryIds = categoriesById.keys
        require(accountIds.size == accounts.size && categoryIds.size == categories.size)
        require(OVERALL !in categoryIds && (accountIds + categoryIds).none { it.isBlank() })
        require(accounts.distinctBy { it.name.ledgerNameKey() }.size == accounts.size)
        require(categories.distinctBy { it.name.ledgerNameKey() }.size == categories.size)
        require(accounts.all { it.name.isNotBlank() && it.opening in -MAX_PAISE..MAX_PAISE })
        require(accounts.any { it.isStandard })
        require(allInvestmentsFunded())
        require(accounts.filterNot { it.isCard }.all { it.creditLimit == null && it.paymentDueDay == null })
        require((activeCards + archivedCards).all {
            it.opening <= 0 && (it.creditLimit ?: 0L) in 1..MAX_PAISE && (it.paymentDueDay ?: 0) in 1..31
        })
        require(categories.all { it.name.isNotBlank() && isCategorySymbol(it.symbol) })
        require(categories.distinctBy { it.symbol }.size == categories.size)
        require(entries.distinctBy { it.id }.size == entries.size)
        require(schedules.distinctBy { it.id }.size == schedules.size)
        schedules.forEach { it.validate() }
        (entries.asSequence() + schedules.asSequence().map { it.occurrence() }).forEach {
            require(it.amount in 1..MAX_PAISE && it.account in accountIds)
            val year = it.date.year
            if (year !in CALENDAR_YEARS && !(allowLegacyEntryDates && year in 1..9999)) {
                throw TransactionDateIssue()
            }
            val source = accountsById.getValue(it.account)
            val target = accountsById[it.destination]
            require(!source.isCard || it.kind == Kind.EXPENSE)
            if (source.isInvestment || target?.isInvestment == true) {
                require(it.kind == Kind.TRANSFER)
                require(it.type == EntryType.RECURRING || (!it.pending && it.type == EntryType.REGULAR))
                require(if (source.isInvestment) target?.isStandard == true else source.isStandard)
            }
            if (source.isInvestment) require(it.withdrawalPrincipal != null && it.withdrawalPrincipal in 1..MAX_PAISE)
            else require(it.withdrawalPrincipal == null)
            if (it.kind == Kind.TRANSFER) {
                require(it.destination in accountIds && it.destination != it.account && it.category == null)
            } else {
                require(it.destination == null && it.category in categoryIds)
            }
        }
        val archived = accounts.filter { it.archived }
        if (archived.isNotEmpty()) {
            val totals = balances()
            require(archived.all { totals.getValue(it.id) == 0L })
            require(schedules.none { archivedAccountFor(it.occurrence()) != null })
            require(entries.none { it.pending && archivedAccountFor(it) != null })
        }
        require(budgets.distinctBy { it.id }.size == budgets.size)
        budgets.forEach { budget ->
            require(budget.id.isNotBlank() && budget.name.isNotBlank() && budget.limit in 1..MAX_PAISE)
            require(budget.includeStandardExpenses || budget.includeCreditCardExpenses)
            require(budget.start.year in CALENDAR_YEARS)
            val end = budget.end
            require(end != null || budget.frequency != BudgetFrequency.ONE_TIME)
            require(end == null || (end.year in CALENDAR_YEARS && end >= budget.start))
            require(categoryIds.containsAll(budget.categoryIds))
            require(budget.categoryIds.isEmpty() == (budget.categoryMode == BudgetCategoryMode.ALL))
        }
    }

    fun balances(excludingId: String? = null): Map<String, Long> {
        val totals = accounts.associate { it.id to it.opening }.toMutableMap()
        for (entry in entries) {
            if (entry.pending || entry.id == excludingId) continue
            val change = if (entry.kind == Kind.INCOME) entry.amount else -(entry.withdrawalPrincipal ?: entry.amount)
            totals[entry.account] = totals.getValue(entry.account) + change
            entry.destination?.let { totals[it] = totals.getValue(it) + entry.amount }
        }
        return totals
    }

    fun homeBalances(balances: Map<String, Long>) = HomeBalances(
        cashAndBank = activeStandardAccounts.sumOf { balances.getValue(it.id) },
        // A surplus on one card cannot settle debt on another.
        creditOwed = activeCards.sumOf { balances.getValue(it.id).amountOwed() }
    )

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
            val method = budget.paymentMethod
            val totals = LongArray(periods.size)
            for (entry in expenses) {
                if (entry.day !in firstDay..lastDay || !budget.matchesCategory(entry.category)) continue
                if (method != BudgetPaymentMethod.ALL) {
                    val onCard = accountsById.getValue(entry.account).isCard
                    if (onCard != method.cards) continue
                }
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

// Largest remainder rounding keeps the legend at 100% without changing the recorded amounts.
internal fun spendingPercentages(amounts: List<Long>): List<Int> {
    require(amounts.all { it >= 0L })
    val total = amounts.sumOf { it.toBigInteger() }
    if (total.signum() == 0) return List(amounts.size) { 0 }
    val shares = amounts.map { (it.toBigInteger() * 100.toBigInteger()).divideAndRemainder(total) }
    val percentages = shares.map { it[0].toInt() }.toMutableList()
    val remaining = 100 - percentages.sum()
    for (index in shares.indices.sortedByDescending { shares[it][1] }.take(remaining)) {
        percentages[index]++
    }
    return percentages
}

data class HomeBalances(val cashAndBank: Long, val creditOwed: Long) {
    val isNegative: Boolean get() = cashAndBank < 0
}

internal fun Long.amountOwed(): Long = -coerceAtMost(0L)

// Use balances before the edited transfer so the original payment is counted only once.
internal data class CardPayment(
    val cardBalance: Long,
    val sourceBalance: Long,
    val amount: Long
) {
    val outstanding: Long get() = cardBalance.amountOwed()
    val creditAfterPayment: Long get() = (cardBalance + amount).coerceAtLeast(0L)
    val insufficientFunds: Boolean get() = amount > sourceBalance
    val canSettle: Boolean get() = amount in 1..outstanding
    val needsConfirmation: Boolean get() = amount > 0 && amount > outstanding
}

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
