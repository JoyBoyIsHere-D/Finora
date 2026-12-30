package dev.sprig

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class RecurringTest {
    private val date = LocalDate.of(2028, 1, 31)
    private val ledger = Ledger.initial()
    private val bank = ledger.accounts.single()
    private val expense = Entry(
        "draft", Kind.EXPENSE, 12_345, bank.id, null, ledger.categories.first().id,
        "Membership", date.toEpochDay(), 1
    )
    private val monthly = RecurringSchedule.from(expense, RepeatFrequency.MONTHLY, null)

    @Test fun monthEndsAndLeapDaysKeepTheOriginalAnchor() {
        val due = mutableListOf<Entry>()
        val next = monthly.advanceThrough(date.plusMonths(2)) { due.add(it) }!!
        assertEquals(listOf(31, 29, 31), due.map { it.date.dayOfMonth })
        assertEquals(date.plusMonths(3), next.nextDate)
        assertEquals(31, RecurringSchedule.from(next.occurrence(), next.frequency, null, next).anchor)
        val leapDay = date.plusMonths(1)
        val annual = RecurringSchedule.from(expense.copy(day = leapDay.toEpochDay()), RepeatFrequency.YEARLY, null)
        val years = mutableListOf<Int>()
        annual.advanceThrough(leapDay.plusYears(4)) { years.add(it.date.dayOfMonth) }
        assertEquals(listOf(29, 28, 28, 28, 29), years)
        assertEquals(date.plusMonths(3), RepeatFrequency.QUARTERLY.after(date, 31))
        assertEquals(date.plusDays(14), RepeatFrequency.FORTNIGHTLY.after(date, 31))
    }

    @Test fun catchUpOnlyAddsPendingEntriesOnceAndHonorsInclusiveEnd() {
        val due = mutableListOf<Entry>()
        val rule = monthly.copy(frequency = RepeatFrequency.DAILY, endDay = date.plusDays(3).toEpochDay())
        val next = rule.advanceThrough(date.plusDays(2)) { due.add(it) }!!
        assertEquals(next, next.advanceThrough(date.plusDays(2)) { fail("Duplicate occurrence") })
        assertNull(next.advanceThrough(date.plusDays(8)) { due.add(it) })
        assertEquals(4, due.map { it.id }.distinct().size)
        assertTrue(due.all { it.pending && it.type == EntryType.RECURRING })
        assertEquals(rule.occurrence(), due.first())
        assertEquals(date.plusWeeks(1), RepeatFrequency.WEEKLY.after(date, 31))
        assertNull(monthly.copy(nextDay = LAST_MONTH.atEndOfMonth().toEpochDay())
            .advanceThrough(LAST_MONTH.atEndOfMonth()) {})
    }

    @Test fun onlyConfirmedOccurrencesChangeCashReportsAndInvestments() {
        val fund = Account("fund", "SIP", 0, AccountType.MUTUAL_FUNDS)
        val contribution = expense.copy(kind = Kind.TRANSFER, category = null, destination = fund.id)
        val income = expense.copy(kind = Kind.INCOME)
        val items = listOf(expense, income, contribution).map {
            RecurringSchedule.from(it, RepeatFrequency.MONTHLY, null).occurrence()
        }
        val pending = ledger.copy(accounts = ledger.accounts + fund, entries = items)
        pending.validate()
        val month = YearMonth.from(date)
        assertEquals(0L, pending.month(month).spent)
        assertEquals(0L, pending.month(month).income)
        assertEquals(0L, pending.balances()[bank.id])
        assertEquals(0L, pending.balances()[fund.id])
        assertEquals(3, pending.pendingRecurring.size)
        val posted = pending.copy(entries = items.map { it.copy(pending = false) })
        posted.validate()
        assertEquals(expense.amount, posted.month(month).spent)
        assertEquals(expense.amount, posted.month(month).income)
        assertEquals(-expense.amount, posted.balances()[bank.id])
        assertEquals(expense.amount, posted.balances()[fund.id])
        assertEquals(0, posted.pendingRecurring.size)
        val withdrawal = items.last().copy(account = fund.id, destination = bank.id, withdrawalPrincipal = 1)
        pending.copy(entries = listOf(withdrawal)).validate()
        assertThrows(IllegalArgumentException::class.java) {
            pending.copy(entries = listOf(withdrawal.copy(pending = false))).validate()
        }
    }

    @Test fun changingOrStoppingAScheduleDoesNotRewritePriorOccurrences() {
        val due = monthly.occurrence()
        val future = monthly.advanceThrough(date) {}!!
        val replacement = RecurringSchedule.from(
            future.occurrence().copy(amount = 20_000), RepeatFrequency.WEEKLY, null, future
        )
        assertEquals(monthly.id, replacement.id)
        assertEquals(20_000L, replacement.occurrence().amount)
        val stopped = ledger.copy(entries = listOf(due), schedules = listOf(replacement))
            .copy(schedules = emptyList())
        val restored = decodeLedgerBackup(Json.encodeToString(stopped))
        assertEquals(listOf(due), restored.pendingRecurring)
        assertEquals(12_345L, restored.entries.single().amount)
        assertEquals(0L, restored.balances()[bank.id])
    }

    @Test fun schedulesCannotTargetArchivedAccountsOrCardsAsIncome() {
        val card = Account("card", "Visa", 0, AccountType.CREDIT_CARD, 50_000, 10)
        val data = ledger.copy(accounts = ledger.accounts + card)
        val scheduled = monthly.copy(account = card.id)
        val active = data.copy(schedules = listOf(scheduled))
        active.validate()
        assertEquals(AccountRemoval.SCHEDULED, active.accountRemoval(card.id, active.balances()))
        assertThrows(IllegalArgumentException::class.java) {
            active.copy(accounts = ledger.accounts + card.copy(archived = true)).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            active.copy(schedules = listOf(scheduled.copy(kind = Kind.INCOME))).validate()
        }
    }

    @Test fun restoredSchedulesKeepTheirCursorAndBlockRemoval() {
        val generated = mutableListOf<Entry>()
        val next = monthly.advanceThrough(date) { generated.add(it) }!!
        val data = ledger.copy(schedules = listOf(next), entries = generated)
        assertEquals(data, decodeLedgerBackup(Json.encodeToString(data)))
        val skipped = data.copy(entries = emptyList())
        assertEquals(AccountRemoval.SCHEDULED, skipped.accountRemoval(bank.id, skipped.balances()))
        assertEquals(next, skipped.schedules.single().advanceThrough(date) { fail("Skipped item recreated") })
        for (bad in listOf(
            next.copy(account = "missing"), next.copy(amount = 0), next.copy(category = "missing"),
            next.copy(endDay = date.toEpochDay()), next.copy(anchor = 0),
            next.copy(nextDay = LocalDate.of(2101, 1, 31).toEpochDay())
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                decodeLedgerBackup(Json.encodeToString(data.copy(schedules = listOf(bad))))
            }
        }
    }
}
