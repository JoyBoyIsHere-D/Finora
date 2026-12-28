package dev.sprig

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class BudgetFrequency(val label: String) {
    ONE_TIME("One time"), WEEKLY("Weekly"), MONTHLY("Monthly"), YEARLY("Yearly")
}

enum class BudgetCategoryMode(val label: String) {
    ALL("All categories"), INCLUDE("Include selected"), EXCLUDE("Exclude selected")
}

enum class BudgetPaymentMethod(val label: String, val accounts: Boolean, val cards: Boolean) {
    ALL("All payment methods", true, true),
    ACCOUNTS("Cash and bank only", true, false),
    CARDS("Credit cards only", false, true)
}

class BudgetCategoryConverter {
    @TypeConverter fun encode(ids: Set<String>): String = Json.encodeToString(ids)
    @TypeConverter fun decode(value: String): Set<String> = Json.decodeFromString(value)
}

@Serializable
@Entity
@TypeConverters(BudgetCategoryConverter::class)
data class Budget(
    @PrimaryKey val id: String,
    val name: String,
    val limit: Long,
    val startDay: Long,
    val endDay: Long?,
    val frequency: BudgetFrequency,
    val categoryMode: BudgetCategoryMode,
    val categoryIds: Set<String>,
    @ColumnInfo(defaultValue = "1") val includeCreditCardExpenses: Boolean = true,
    @ColumnInfo(defaultValue = "1") val includeStandardExpenses: Boolean = true
) {
    val start: LocalDate get() = LocalDate.ofEpochDay(startDay)
    val end: LocalDate? get() = endDay?.let(LocalDate::ofEpochDay)

    val paymentMethod: BudgetPaymentMethod
        get() = BudgetPaymentMethod.entries.single {
            it.accounts == includeStandardExpenses && it.cards == includeCreditCardExpenses
        }

    fun matchesCategory(id: String?): Boolean = when (categoryMode) {
        BudgetCategoryMode.ALL -> true
        BudgetCategoryMode.INCLUDE -> id in categoryIds
        BudgetCategoryMode.EXCLUDE -> id !in categoryIds
    }

    fun periodsIn(month: YearMonth): List<BudgetPeriod> {
        val start = start
        val end = end
        val first = maxOf(month.atDay(1), start)
        val last = minOf(month.atEndOfMonth(), end ?: LocalDate.MAX)
        if (first > last) return emptyList()

        if (frequency == BudgetFrequency.ONE_TIME) return listOf(BudgetPeriod(start, requireNotNull(end)))

        val estimate = when (frequency) {
            BudgetFrequency.WEEKLY -> ChronoUnit.WEEKS.between(start, first)
            BudgetFrequency.MONTHLY -> ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(first))
            BudgetFrequency.YEARLY -> (first.year - start.year).toLong()
            BudgetFrequency.ONE_TIME -> error("One-time budgets have no cycle")
        }
        val index = if (cycleStart(estimate) > first) estimate - 1 else estimate
        return generateSequence(index) { it + 1 }
            .takeWhile { cycleStart(it) <= last }
            .map { cycle ->
                BudgetPeriod(cycleStart(cycle), minOf(cycleStart(cycle + 1).minusDays(1), end ?: LocalDate.MAX))
            }
            .toList()
    }

    private fun cycleStart(index: Long): LocalDate = when (frequency) {
        BudgetFrequency.WEEKLY -> start.plusWeeks(index)
        BudgetFrequency.MONTHLY -> start.plusMonths(index)
        BudgetFrequency.YEARLY -> start.plusYears(index)
        BudgetFrequency.ONE_TIME -> start
    }
}

data class BudgetPeriod(val start: LocalDate, val end: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date in start..end
}

data class BudgetProgress(val budget: Budget, val period: BudgetPeriod, val spent: Long, val today: LocalDate) {
    val remaining: Long get() = budget.limit - spent
    val daysLeft: Long get() = (ChronoUnit.DAYS.between(maxOf(today, period.start), period.end) + 1).coerceAtLeast(0)
    val dailyAllowance: Long? get() = if (daysLeft == 0L) null else remaining.coerceAtLeast(0) / daysLeft
}

internal fun legacyBudget(scope: String, limit: Long, categoryName: String?): Budget {
    val overall = scope == OVERALL
    return Budget(
        id = scope,
        name = if (overall) "All spending" else requireNotNull(categoryName),
        limit = limit,
        startDay = FIRST_MONTH.atDay(1).toEpochDay(),
        endDay = null,
        frequency = BudgetFrequency.MONTHLY,
        categoryMode = if (overall) BudgetCategoryMode.ALL else BudgetCategoryMode.INCLUDE,
        categoryIds = if (overall) emptySet() else setOf(scope)
    )
}
