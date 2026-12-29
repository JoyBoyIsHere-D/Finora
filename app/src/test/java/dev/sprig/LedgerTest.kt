package dev.sprig

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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
        LEDGER_VERSION,
        listOf(Account("bank", "Bank", 100000), Account("cash", "Cash", 0)),
        listOf(Category("food", "Food", "food"), Category("pay", "Salary", "work")),
        listOf(expense, transfer, income),
        listOf(legacyBudget(OVERALL, 500000, null), legacyBudget("food", 10000, "Food"))
    )

    @Test fun spendingSharesDistributeTheRemainderInDisplayOrder() {
        assertEquals(listOf(34, 33, 33), spendingPercentages(listOf(1L, 1L, 1L)))
        assertEquals(listOf(50, 33, 17), spendingPercentages(listOf(3L, 2L, 1L)))
        assertEquals(listOf(100), spendingPercentages(listOf(125L)))
        assertEquals(listOf(0, 0), spendingPercentages(listOf(0L, 0L)))
        assertTrue(spendingPercentages(emptyList()).isEmpty())
    }

    @Test fun largeAndTinySharesStayExactWithoutOverflow() {
        val shares = spendingPercentages(listOf(Long.MAX_VALUE / 2, Long.MAX_VALUE / 2, 1L))
        assertEquals(listOf(50, 50, 0), shares)
        assertEquals(100, spendingPercentages(List(153) { 1L }).sum())
    }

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
        assertEquals(12550L, summary.spent)
        assertEquals(12550L, summary.spending["food"])
    }

    @Test fun archivedBankKeepsTransactionsTheirAccountsAndHistoricalTotals() {
        val bank = ledger.accountsById.getValue("bank").copy(opening = 0)
        val cash = ledger.accountsById.getValue("cash")
        val active = ledger.copy(
            accounts = listOf(bank, cash),
            entries = listOf(expense.copy(account = "bank", amount = 20000), transfer, income)
        )
        val archived = active.copy(accounts = listOf(bank.copy(archived = true), cash))
        active.validate()
        archived.validate()

        assertEquals(AccountRemoval.ARCHIVE, active.accountRemoval("bank", active.balances()))
        assertEquals(active.entries, archived.entries)
        assertEquals("Bank", archived.accountsById.getValue(transfer.account).name)
        assertEquals("bank", archived.archivedAccountFor(transfer)?.id)
        val filter = HistoryFilter().apply { reset(selectedAccount = "bank") }
        filter.reconcile(archived)
        assertTrue(archived.entries.all { filter.matches(it, archived) })
        assertEquals(active.month(month).spent, archived.month(month).spent)
        val today = LocalDate.ofEpochDay(day)
        assertEquals(active.budgetProgress(month, today), archived.budgetProgress(month, today))
        assertEquals(listOf("cash"), archived.activeStandardAccounts.map { it.id })
        assertEquals("cash", Preferences(defaultAccount = "bank").startingAccount(archived))
        assertEquals(archived, decodeLedgerBackup(Json.encodeToString(archived)))
    }

    @Test fun standardAccountRemovalRequiresAZeroBalanceAndNoPendingEntries() {
        fun removal(data: Ledger) = data.accountRemoval("bank", data.balances())
        assertEquals(AccountRemoval.SURPLUS, removal(ledger))
        val bank = Account("bank", "Bank", 0)
        val empty = ledger.copy(accounts = listOf(bank), entries = emptyList())
        assertEquals(AccountRemoval.ARCHIVE, removal(empty))
        val purchase = expense.copy(account = "bank")
        assertEquals(AccountRemoval.DEBT, removal(empty.copy(entries = listOf(purchase))))
        val pending = empty.copy(entries = listOf(purchase.copy(pending = true)))
        assertEquals(AccountRemoval.PENDING, removal(pending))
        assertThrows(IllegalArgumentException::class.java) {
            pending.copy(accounts = listOf(bank.copy(archived = true))).validate()
        }
        val allArchived = empty.copy(accounts = listOf(bank.copy(archived = true)))
        allArchived.validate()
        assertTrue(allArchived.activeStandardAccounts.isEmpty())
        assertEquals("", Preferences(defaultAccount = "bank").startingAccount(allArchived))
    }

    @Test fun firstDayOfNewYearStartsNewBudgetPeriod() {
        val updated = ledger.copy(entries = ledger.entries + expense.copy(id = "d", day = day + 1))
        assertEquals(12550L, updated.month(month).spent)
        assertEquals(12550L, updated.month(month.plusMonths(1)).spent)
        assertEquals(0L, updated.month(month.plusMonths(1)).income)
    }

    @Test fun allowanceIncludesTodayAndNeverSuggestsSpendingOverBudget() {
        val today = LocalDate.of(2026, 12, 26)
        val budgets = ledger.budgetProgress(month, today)
        assertEquals(6L, budgets[0].daysLeft)
        assertEquals(81241L, budgets[0].dailyAllowance)
        assertEquals(0L, budgets[1].dailyAllowance)
        assertEquals(1L, ledger.budgetProgress(month, today.plusDays(5)).first().daysLeft)
        assertEquals(29L, ledger.budgetProgress(YearMonth.of(2028, 2), today).first().daysLeft)
        assertNull(ledger.budgetProgress(month.minusMonths(1), today).first().dailyAllowance)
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

    @Test fun backupsRejectInaccessibleDatesBeforeRestore() {
        fun backup(date: LocalDate) = Json.encodeToString(
            ledger.copy(entries = listOf(expense.copy(day = date.toEpochDay())))
        )
        val first = FIRST_MONTH.atDay(1)
        val last = LAST_MONTH.atEndOfMonth()
        for (date in listOf(first, last)) {
            assertEquals(date, decodeLedgerBackup(backup(date)).entries.single().date)
        }
        for (date in listOf(first.minusDays(1), last.plusDays(1))) {
            assertThrows(TransactionDateIssue::class.java) { decodeLedgerBackup(backup(date)) }
            val existing = ledger.copy(entries = listOf(expense.copy(day = date.toEpochDay())))
            assertThrows(TransactionDateIssue::class.java) { existing.validate() }
            existing.validate(allowLegacyEntryDates = true)
        }
    }

    @Test fun backupRoundTripsIncludingTransferAndOpeningBalances() {
        ledger.validate()
        val json = Json.encodeToString(ledger)
        assertFalse(json.contains("accountsById"))
        assertFalse(json.contains("categoriesById"))
        val restored = decodeLedgerBackup(json)
        assertEquals(ledger, restored)
    }

    @Test fun reportsUseTheCurrentSnapshotForBothSidesOfATransfer() {
        val filter = HistoryFilter()
        filter.account = "cash"
        filter.query = "cash"
        assertTrue(filter.matches(transfer, ledger))
        val renamed = ledger.copy(accounts = ledger.accounts.map {
            if (it.id == "cash") it.copy(name = "Wallet") else it
        })
        assertFalse(filter.matches(transfer, renamed))
        filter.query = "wallet"
        assertTrue(filter.matches(transfer, renamed))
        filter.query = "bank"
        assertTrue(filter.matches(transfer, renamed))
        filter.category = "food"
        assertFalse(filter.matches(transfer, renamed))
    }

    @Test fun historyKeepsValidFiltersAndClearsMissingReferencesAfterRestore() {
        val filter = HistoryFilter().apply {
            account = "cash"
            category = "food"
            kind = Kind.EXPENSE
            query = "Lunch"
        }
        filter.reconcile(ledger)
        assertTrue(filter.matches(expense, ledger))
        assertEquals("cash", filter.account)
        assertEquals("food", filter.category)
        filter.reconcile(Ledger.initial())
        assertEquals("", filter.account)
        assertEquals("", filter.category)
        assertEquals("Lunch", filter.query)
        assertEquals(Kind.EXPENSE, filter.kind)
    }

    @Test fun spendingLinksShowOnlyEntriesBehindTheCategoryTotal() {
        val entries = listOf(
            expense, expense.copy(id = "pending", pending = true),
            expense.copy(id = "adjustment", type = EntryType.BALANCE_CORRECTION),
            income.copy(category = "food"), expense.copy(id = "elsewhere", category = "pay"), transfer
        )
        val filter = HistoryFilter()
        filter.reset(selectedCategory = "food")
        val results = entries.filter { filter.matches(it, ledger) }
        assertEquals(listOf(expense), results)
        assertEquals(Summary(entries).spending["food"], Summary(results).spent)
        assertTrue(filter.active)
        filter.selectKind(Kind.EXPENSE)
        assertEquals(3, entries.count { filter.matches(it, ledger) })
        filter.selectKind(Kind.INCOME)
        assertEquals(listOf(income.id), entries.filter { filter.matches(it, ledger) }.map { it.id })
        filter.reset()
        assertFalse(filter.active)
        assertTrue(entries.all { filter.matches(it, ledger) })
    }

    @Test fun correctionsRemainSearchableWhenTheCategoryIsRenamed() {
        val filter = HistoryFilter().apply { query = "balance correction" }
        assertFalse(filter.matches(expense, ledger))
        assertTrue(filter.matches(expense.copy(type = EntryType.BALANCE_CORRECTION), ledger))
    }

    @Test fun monthRolloverFollowsTodayOnlyFromTheOldCurrentMonth() {
        val december = YearMonth.of(2026, 12).pageIndex()
        val january = YearMonth.of(2027, 1).pageIndex()
        assertEquals(january, pageAfterMonthChange(december, december, january))
        assertEquals(december - 1, pageAfterMonthChange(december - 1, december, january))
        assertEquals(january + 1, pageAfterMonthChange(january + 1, december, january))
        assertEquals(january + 3, pageAfterMonthChange(december, december, january + 3))
    }

    @Test fun cashFlowRulesAgreeAcrossSummaryChartBudgetsAndBalances() {
        val updated = ledger.copy(entries = ledger.entries + listOf(
            income.copy(id = "unpaid", pending = true),
            income.copy(id = "adjustment", type = EntryType.BALANCE_CORRECTION),
            expense.copy(id = "pending", pending = true),
            expense.copy(id = "correction", type = EntryType.BALANCE_CORRECTION)
        ))
        val today = LocalDate.ofEpochDay(day)
        val summary = updated.month(month)
        assertEquals(income.amount, summary.income)
        assertEquals(expense.amount, summary.spent)
        assertEquals(summary.spent, requireNotNull(updated.spendingChart(month, today)).totals.sum())
        assertEquals(summary.spent, updated.budgetProgress(month, today).first().spent)
        assertEquals(100000L + 2 * (income.amount - expense.amount), updated.balances().values.sum())
    }

    @Test fun calendarDefaultsAndPageBoundsAreConsistent() {
        val today = LocalDate.of(2028, 2, 29)
        assertEquals(today, YearMonth.from(today).defaultDate(today))
        assertEquals(month.atDay(1), month.defaultDate(today))
        assertEquals(0, FIRST_MONTH.minusMonths(1).pageIndex())
        assertEquals(LAST_MONTH.pageIndex(), LAST_MONTH.plusMonths(1).pageIndex())
        assertEquals(month, FIRST_MONTH.plusMonths(month.pageIndex().toLong()))
    }

    @Test fun categoryCleanupPreservesUniqueChoicesAndReservesIconsForLaterCategories() {
        val categories = listOf(
            Category("food", "Food", "food"), Category("dining", "Dining", "food"),
            Category("custom", "Custom", "unknown"), Category("cart", "Groceries", "cart")
        ) + List(50) { Category("extra$it", "Extra $it", "other") }
        val fixed = categories.withUniqueSymbols()
        assertEquals("dining", fixed[1].symbol)
        assertEquals("cart", fixed[3].symbol)
        assertEquals(fixed.size, fixed.distinctBy { it.symbol }.size)
        assertEquals(categorySymbols.size, categorySymbols.values.distinctBy { it.emoji }.size)
        assertEquals(fixed, fixed.withUniqueSymbols())
        assertEquals(listOf(fixed.last().symbol), availableSymbols(fixed, fixed.last()))
        assertTrue(availableSymbols(fixed, null).none { key -> fixed.any { it.symbol == key } })
    }

    @Test fun mergingCategoriesPreservesAmountsAndRemapsBudgetFilters() {
        val initial = Ledger.initial()
        val names = listOf("Bills & Fees", "Transit", "Entertainment")
        val aliases = names.map { Category(it, it, "other") }
        val targets = listOf("Bills", "Transport", "Leisure").map { name -> initial.categories.single { it.name == name }.id }
        val data = initial.copy(
            categories = initial.categories + aliases,
            entries = names.map { expense.copy(id = it, account = initial.accounts.first().id, category = it) },
            budgets = listOf(
                legacyBudget("Transit", 30000, "Transit"),
                legacyBudget("Entertainment", 20000, "Entertainment").copy(
                    categoryMode = BudgetCategoryMode.EXCLUDE, categoryIds = setOf("Entertainment", targets.last())
                )
            )
        )
        val merged = data.normalizeCategories(merge = true)
        merged.validate()
        assertEquals(initial.categories, merged.categories)
        assertEquals(targets, merged.entries.map { it.category })
        assertEquals(data.balances(), merged.balances())
        assertEquals(listOf(setOf(targets[1]), setOf(targets[2])), merged.budgets.map { it.categoryIds })
        assertEquals(merged, decodeLedgerBackup(Json.encodeToString(data.copy(version = 4))))
        assertEquals(merged, merged.normalizeCategories(merge = true))
        assertThrows(IllegalArgumentException::class.java) { data.validate() }
    }

    @Test fun categoryChoicesUseHistoryAndRespectExplicitOverrides() {
        val initial = Ledger.initial()
        fun names(kind: Kind) = initial.categoriesFor(kind).map { it.name }
        assertTrue("Food" in names(Kind.EXPENSE))
        assertFalse("Food" in names(Kind.INCOME))
        assertEquals(listOf("Salary", "Other"), names(Kind.INCOME))
        assertFalse("Salary" in names(Kind.EXPENSE))
        assertTrue("Other" in names(Kind.EXPENSE))
        assertTrue(names(Kind.TRANSFER).isEmpty())

        val mixed = ledger.copy(entries = ledger.entries + income.copy(id = "extra", category = "food"))
        val food = mixed.categoriesById.getValue("food")
        assertEquals(CategoryUsage.BOTH, mixed.categoryUsage(food))
        val restricted = mixed.copy(categories = mixed.categories.map {
            if (it.id == food.id) it.copy(usage = CategoryUsage.INCOME) else it
        })
        assertTrue(restricted.categoriesFor(Kind.EXPENSE).isEmpty())
        assertEquals(mixed.month(month).spent, restricted.month(month).spent)
        assertEquals(restricted, decodeLedgerBackup(Json.encodeToString(restricted)))
        assertEquals(mixed, decodeLedgerBackup(Json.encodeToString(mixed.copy(version = 6))))
    }

    @Test fun historicalUseOverridesNameHintsAndIgnoresCorrections() {
        val data = ledger.copy(entries = listOf(
            income.copy(category = "food"),
            expense.copy(type = EntryType.BALANCE_CORRECTION)
        ))
        assertEquals(CategoryUsage.INCOME, data.categoryUsage(data.categoriesById.getValue("food")))
    }

    @Test fun invalidBackupsCannotReplaceValidData() {
        listOf(
            ledger.copy(entries = listOf(transfer.copy(destination = "bank"))),
            ledger.copy(entries = listOf(expense.copy(amount = 0))),
            ledger.copy(entries = listOf(expense, expense)),
            ledger.copy(categories = emptyList()),
            ledger.copy(accounts = ledger.accounts.drop(1)),
            ledger.copy(budgets = listOf(legacyBudget("unknown", 1, "Unknown"))),
            ledger.copy(version = LEDGER_VERSION + 1)
        ).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { invalid.validate() }
        }
    }
}
