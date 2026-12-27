package dev.sprig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BudgetTest {
    private fun date(value: String) = LocalDate.parse(value)
    private fun month(value: String) = YearMonth.parse(value)

    private fun budget(
        id: String = "trip",
        start: String = "2026-12-20",
        end: String? = "2027-01-10",
        frequency: BudgetFrequency = BudgetFrequency.ONE_TIME,
        mode: BudgetCategoryMode = BudgetCategoryMode.ALL,
        categories: Set<String> = emptySet()
    ) = Budget(id, "Trip", 10000, date(start).toEpochDay(), end?.let { date(it).toEpochDay() }, frequency, mode, categories)

    @Test fun overlappingBudgetsCountTheFullCrossMonthPeriodWithIndependentFilters() {
        val include = budget("include", mode = BudgetCategoryMode.INCLUDE, categories = setOf("food"))
        val exclude = budget("exclude", mode = BudgetCategoryMode.EXCLUDE, categories = setOf("food"))
        val all = budget()
        val entries = listOf(
            expense("before", "2026-12-19", "food", 1000),
            expense("first", "2026-12-20", "food", 2000),
            expense("second", "2027-01-10", "food", 3000),
            expense("fare", "2027-01-01", "transport", 600),
            expense("pending", "2027-01-02", "food", 1000).copy(pending = true),
            expense("correction", "2027-01-02", "food", 1000).copy(type = EntryType.BALANCE_CORRECTION),
            expense("after", "2027-01-11", "food", 1000)
        )
        val ledger = Ledger.initial().copy(entries = entries, budgets = listOf(include, exclude, all))
        val today = date("2027-01-01")
        val december = ledger.budgetProgress(month("2026-12"), today)
        assertEquals(december, ledger.budgetProgress(month("2027-01"), today))
        assertEquals(listOf(5000L, 600L, 5600L), december.map { it.spent })
        assertEquals(500L, december.first().dailyAllowance)
        assertEquals(emptyList<BudgetProgress>(), ledger.budgetProgress(month("2027-02"), today))
    }

    @Test fun monthlyCyclesKeepTheOriginalAnchorAndStopOnTheChosenDate() {
        val budget = budget(start = "2027-01-31", end = "2027-04-10", frequency = BudgetFrequency.MONTHLY)
        assertEquals(
            listOf(BudgetPeriod(date("2027-01-31"), date("2027-02-27")), BudgetPeriod(date("2027-02-28"), date("2027-03-30"))),
            budget.periodsIn(month("2027-02"))
        )
        assertEquals(listOf(BudgetPeriod(date("2027-03-31"), date("2027-04-10"))), budget.periodsIn(month("2027-04")))
        assertEquals(emptyList<BudgetPeriod>(), budget.periodsIn(month("2027-05")))
    }

    @Test fun weeklyAndYearlyCyclesIncludePeriodsStartingBeforeTheViewedMonth() {
        val weekly = budget(start = "2026-12-29", end = null, frequency = BudgetFrequency.WEEKLY)
        assertEquals(
            listOf("2026-12-29", "2027-01-05", "2027-01-12", "2027-01-19", "2027-01-26").map(::date),
            weekly.periodsIn(month("2027-01")).map { it.start }
        )
        val yearly = budget(start = "2028-02-29", end = null, frequency = BudgetFrequency.YEARLY)
        assertEquals(
            BudgetPeriod(date("2029-02-28"), date("2030-02-27")),
            yearly.periodsIn(month("2029-12")).single()
        )
    }

    @Test fun weeklyTotalsCountEachBoundaryOnceAndIncludeDaysOutsideTheViewedMonth() {
        val weekly = budget(start = "2026-12-29", end = "2027-01-12", frequency = BudgetFrequency.WEEKLY)
        val entries = listOf(
            expense("start", "2026-12-29", "food", 100),
            expense("last", "2027-01-04", "food", 200),
            expense("next", "2027-01-05", "food", 400),
            expense("end", "2027-01-12", "food", 800),
            expense("after", "2027-01-13", "food", 1600)
        )
        val ledger = Ledger.initial().copy(entries = entries, budgets = listOf(weekly))
        val periods = ledger.budgetProgress(month("2027-01"), date("2027-01-02"))
        assertEquals(listOf(300L, 400L, 800L), periods.map { it.spent })
    }

    @Test fun legacyBackupsRestoreOverallAndCategoryMonthlyBudgets() {
        val ledger = decodeLedgerBackup(
            """
            {"version":1,"accounts":[{"id":"cash","name":"Cash","opening":0}],
             "categories":[{"id":"food","name":"Food","symbol":"food"}],
             "entries":[],"budgets":[{"scope":"overall","limit":90000},{"scope":"food","limit":20000}]}
            """.trimIndent()
        )
        assertEquals(LEDGER_VERSION, ledger.version)
        assertEquals(listOf("All spending", "Food"), ledger.budgets.map { it.name })
        assertEquals(listOf(emptySet(), setOf("food")), ledger.budgets.map { it.categoryIds })
        assertEquals(
            listOf(BudgetPeriod(date("2028-02-01"), date("2028-02-29"))),
            ledger.budgets.first().periodsIn(month("2028-02"))
        )
    }

    @Test fun rejectsInvalidDateRangesAndCategorySelections() {
        val ledger = Ledger.initial()
        listOf(
            budget(end = null), budget(end = "2026-12-19"),
            budget(mode = BudgetCategoryMode.INCLUDE), budget(mode = BudgetCategoryMode.EXCLUDE, categories = setOf("missing"))
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { ledger.copy(budgets = listOf(invalid)).validate() }
        }
    }

    private fun expense(id: String, day: String, category: String, amount: Long) =
        Entry(id, Kind.EXPENSE, amount, "cash", null, category, "", date(day).toEpochDay(), 0)
}
