package dev.sprig

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerTest {
    private val month = YearMonth.of(2026, 12)
    private val day = LocalDate.of(2026, 12, 31).toEpochDay()
    private val expense = Entry("a", Kind.EXPENSE, 12550, "cash", null, "food", "Lunch", day, 1)
    private val transfer = Entry("b", Kind.TRANSFER, 30000, "bank", "cash", null, "", day, 2)
    private val income = Entry("c", Kind.INCOME, 50000, "bank", null, "pay", "", day, 3)
    private val ledger = Ledger(
        1,
        listOf(Account("bank", "Bank", 100000), Account("cash", "Cash", 0)),
        listOf(Category("food", "Food", "food"), Category("pay", "Salary", "work")),
        listOf(expense, transfer, income),
        listOf(Budget(OVERALL, 500000), Budget("food", 10000))
    )

    @Test fun amountsUseExactPaise() {
        assertEquals(12550L, parseAmount("125.50"))
        assertEquals(1L, parseAmount(".01"))
        assertEquals(-42L, parseAmount("-0.42"))
        assertEquals("₹125.50", money(12550))
        listOf("", ".", "2.009", "1E5", "99999999999999999", "1,00").forEach {
            assertNull(parseAmount(it))
        }
    }

    @Test fun displayPreferencesKeepSignsAndFractionalPaiseValues() {
        assertEquals("₹12,345,678.90", money(1234567890))
        assertEquals("-₹1,23,45,678.90", money(-1234567890, indianGrouping = true))
        assertEquals("₹0.00", money(0, alwaysShowPaise = true))
        assertEquals("₹0.01", money(1, indianGrouping = true))
        assertEquals("₹1,000", money(100000, indianGrouping = true))
    }

    @Test fun defaultAccountFallsBackIfTheRestoredLedgerUsesDifferentIds() {
        val preferences = Preferences(defaultAccount = "bank")
        assertEquals("bank", preferences.startingAccount(ledger))
        assertEquals("cash", preferences.copy(defaultAccount = "old").startingAccount(ledger))
        assertEquals("bank", Preferences().startingAccount(ledger.copy(entries = emptyList())))
    }

    @Test fun transfersMoveFundsOnceAndNeverConsumeBudget() {
        ledger.validate()
        val summary = ledger.month(month)
        assertEquals(mapOf("bank" to 120000L, "cash" to 17450L), ledger.balances())
        assertEquals(50000L, summary.income)
        assertEquals(12550L, summary.spentFor(OVERALL))
        assertEquals(12550L, summary.spentFor("food"))
    }

    @Test fun firstDayOfNewYearStartsNewBudgetPeriod() {
        val updated = ledger.copy(entries = ledger.entries + expense.copy(id = "d", day = day + 1))
        assertEquals(12550L, updated.month(month).spent)
        assertEquals(12550L, updated.month(month.plusMonths(1)).spent)
        assertEquals(0L, updated.month(month.plusMonths(1)).income)
    }

    @Test fun allowanceIncludesTodayAndNeverSuggestsSpendingOverBudget() {
        val today = LocalDate.of(2026, 12, 26)
        val summary = ledger.month(month, today)
        assertEquals(6, summary.daysLeft)
        assertEquals(81241L, summary.dailyAllowance(Budget(OVERALL, 500000)))
        assertEquals(0L, summary.dailyAllowance(Budget("food", 10000)))
        assertEquals(1, ledger.month(month, today.plusDays(5)).daysLeft)
        assertEquals(29, ledger.month(YearMonth.of(2028, 2), today).daysLeft)
        assertNull(ledger.month(month.minusMonths(1), today).dailyAllowance(Budget(OVERALL, 1000)))
    }

    @Test fun rollingChartCrossesYearBoundaryAndCountsOnlyPostedExpenses() {
        val records = listOf(
            expense, transfer, income, expense.copy(day = day - 1), expense.copy(day = day + 30),
            expense.copy(pending = true), expense.copy(type = EntryType.BALANCE_CORRECTION),
            expense.copy(day = day + 29), expense.copy(day = day + 29)
        )
        val today = LocalDate.ofEpochDay(day + 29)
        val chart = requireNotNull(ledger.copy(entries = records).spendingChart(YearMonth.from(today), today))
        assertEquals(LocalDate.ofEpochDay(day), chart.start)
        assertEquals(true, chart.endsToday)
        val days = chart.totals
        assertEquals(30, days.size)
        assertEquals(12550L, days.first())
        assertEquals(25100L, days.last())
        assertEquals(37650L, days.sum())
    }

    @Test fun pastChartUsesTheEntireSelectedCalendarMonth() {
        val february = YearMonth.of(2028, 2)
        val first = february.atDay(1).toEpochDay()
        val last = february.atEndOfMonth().toEpochDay()
        val records = listOf(
            expense.copy(day = first - 1),
            expense.copy(day = first),
            expense.copy(day = last),
            expense.copy(day = last, pending = true),
            expense.copy(day = last + 1)
        )
        val chart = requireNotNull(
            ledger.copy(entries = records).spendingChart(february, LocalDate.of(2028, 3, 1))
        )
        assertEquals(february.atDay(1), chart.start)
        assertEquals(false, chart.endsToday)
        assertEquals(29, chart.totals.size)
        assertEquals(12550L, chart.totals.first())
        assertEquals(12550L, chart.totals.last())
        assertEquals(25100L, chart.totals.sum())
    }

    @Test fun futureChartIsAbsentEvenWhenTransactionsExist() {
        val today = LocalDate.ofEpochDay(day)
        val updated = ledger.copy(entries = listOf(expense.copy(day = day + 1)))
        assertNull(updated.spendingChart(month.plusMonths(1), today))
    }

    @Test fun backupRoundTripsIncludingTransferAndOpeningBalances() {
        val restored = Json.decodeFromString<Ledger>(Json.encodeToString(ledger))
        restored.validate()
        assertEquals(ledger, restored)
    }

    @Test fun invalidBackupsCannotReplaceValidData() {
        listOf(
            ledger.copy(entries = listOf(transfer.copy(destination = "bank"))),
            ledger.copy(entries = listOf(expense.copy(amount = 0))),
            ledger.copy(entries = listOf(expense, expense)),
            ledger.copy(categories = emptyList()),
            ledger.copy(accounts = ledger.accounts.drop(1)),
            ledger.copy(budgets = listOf(Budget("unknown", 1))),
            ledger.copy(version = 2)
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { invalid.validate() }
        }
    }
}
