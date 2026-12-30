package dev.sprig

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class InvestmentTest {
    private val bank = Account("b", "Bank", 500_000)
    private val fund = Account("f", "Mutual funds", 10_000, AccountType.MUTUAL_FUNDS)
    private val stock = Account("s", "Stocks", 0, AccountType.STOCKS)
    private val etf = Account("e", "ETFs", 0, AccountType.ETFS)
    private val date = LocalDate.of(2026, 8, 5)
    private val deposit = Entry("in", Kind.TRANSFER, 100_001, "b", "s", null, "Units", date.toEpochDay(), 1)
    private val sale = Entry(
        "out", Kind.TRANSFER, 60_000, "s", "b", null, "", deposit.day + 1, 2, withdrawalPrincipal = 50_001
    )
    private val ledger = Ledger(
        LEDGER_VERSION, listOf(bank, fund, stock, etf), listOf(Category("c", "Food", "food")),
        listOf(sale, deposit), listOf(legacyBudget(OVERALL, 100_000, null))
    )

    @Test fun investmentsOnlyAffectCashOnceAndStayOutOfBudgets() {
        ledger.validate()
        val balances = ledger.balances()
        assertEquals(mapOf("b" to 459_999L, "s" to 50_000L, "f" to 10_000L, "e" to 0L), balances)
        assertEquals(459_999L, ledger.homeBalances(balances).cashAndBank)
        assertEquals(9_999L, sale.realizedReturn)
        val month = YearMonth.from(date)
        assertEquals(0L, ledger.month(month).income)
        assertEquals(0L, ledger.month(month).spent)
        assertEquals(ledger.copy(entries = emptyList()).budgetProgress(month, date), ledger.budgetProgress(month, date))
        assertEquals(listOf(bank), ledger.activeStandardAccounts)
        assertEquals(bank.id, Preferences(defaultAccount = stock.id).startingAccount(ledger))
    }

    @Test fun editingToAFullSaleAtALossAndDeletingReverseTheCorrectAmounts() {
        val loss = sale.copy(amount = 80_000, withdrawalPrincipal = deposit.amount)
        val updated = ledger.copy(entries = listOf(deposit, loss))
        updated.validate()
        assertEquals(-20_001L, loss.realizedReturn)
        assertEquals(0L, updated.balances()[stock.id])
        assertEquals(479_999L, updated.balances()[bank.id])
        val removed = updated.copy(entries = listOf(deposit))
        assertEquals(removed.balances(), updated.balances(excludingId = loss.id))
        assertEquals(399_999L, removed.balances()[bank.id])
        assertEquals(deposit.amount, removed.balances()[stock.id])
        assertEquals(bank.opening, removed.balances(excludingId = deposit.id)[bank.id])
    }

    @Test fun noEditCanLeaveAnUnfundedWithdrawalEvenTemporarilyAcrossDays() {
        assertFalse(ledger.investmentFunded(stock, deposit.id))
        assertFalse(ledger.investmentFunded(stock, deposit.id, deposit.copy(amount = 50_000)))
        assertFalse(ledger.investmentFunded(stock, sale.id, sale.copy(day = deposit.day - 1)))
        assertTrue(ledger.investmentFunded(stock, sale.id, sale.copy(day = deposit.day)))
        assertThrows(IllegalArgumentException::class.java) {
            ledger.copy(entries = listOf(sale, deposit.copy(day = sale.day + 1))).validate()
        }
    }

    @Test fun malformedTransfersAndDuplicateNamesAreRejectedOnRestore() {
        val invalid = listOf(
            deposit.copy(pending = true), deposit.copy(withdrawalPrincipal = 5),
            sale.copy(withdrawalPrincipal = null), sale.copy(withdrawalPrincipal = 0),
            sale.copy(destination = etf.id), sale.copy(withdrawalPrincipal = 100_002),
            deposit.copy(kind = Kind.EXPENSE, account = fund.id, destination = null, category = "c")
        )
        for (entry in invalid) {
            val data = ledger.copy(entries = ledger.entries.filterNot { it.id == entry.id } + entry)
            assertThrows(IllegalArgumentException::class.java) { decodeLedgerBackup(Json.encodeToString(data)) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            ledger.copy(accounts = ledger.accounts + stock.copy(id = "x", name = "stocks")).validate()
        }
    }

    @Test fun backupsAndActivityPreserveRoutesAndPrincipal() {
        assertEquals(ledger, decodeLedgerBackup(Json.encodeToString(ledger)))
        val old = ledger.copy(accounts = listOf(bank), entries = emptyList())
        assertEquals(old, decodeLedgerBackup(Json.encodeToString(old.copy(version = 7))))
        val filter = HistoryFilter()
        filter.reset(selectedAccount = stock.id)
        assertTrue(filter.matches(sale, ledger))
        assertTrue(filter.matches(deposit, ledger))
        filter.query = "withdrawal"
        assertTrue(filter.matches(sale, ledger))
        assertFalse(filter.matches(deposit, ledger))
    }

    @Test fun namedInvestmentsOfTheSameTypeKeepSeparateActivityAndRollUpByCategory() {
        val other = stock.copy(id = "x", name = "Acme", opening = 12_500)
        val data = ledger.copy(accounts = ledger.accounts + other)
        data.validate()
        val totals = data.investmentTotals(data.balances())
        assertEquals(62_500L, totals[AccountType.STOCKS])
        assertEquals(10_000L, totals[AccountType.MUTUAL_FUNDS])
        assertEquals(72_500L, totals.values.sum())
        val renamed = data.copy(accounts = data.accounts.map { if (it == stock) it.copy(name = "Growth") else it })
        assertEquals("Growth", renamed.investmentFor(sale)?.name)
        assertEquals(renamed, decodeLedgerBackup(Json.encodeToString(renamed)))
        assertEquals(ledger, decodeLedgerBackup(Json.encodeToString(ledger.copy(version = 8))))
        assertEquals(AccountRemoval.SURPLUS, data.accountRemoval(other.id, data.balances()))
        assertEquals(AccountRemoval.DELETE, data.accountRemoval(etf.id, data.balances()))
    }
}
