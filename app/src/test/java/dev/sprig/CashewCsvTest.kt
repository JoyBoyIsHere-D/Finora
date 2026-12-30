package dev.sprig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CashewCsvTest {
    private val header = "\uFEFFaccount,amount,amount unpaid,currency,title,note,date,income,type,category name,subcategory name,icon"
    private val purchase = "Cash,-12.50,,INR,\"Tea, cake\",\"Line 1\nLine 2\",2025-01-01 08:04:00.000,false,default,Food,,cutlery"
    private val pending = "Card,,-10.0,INR,Service,,2025-01-31 20:00:00.000,false,subscription,Bills,,bills"
    private val correction = "Card,100.0,,INR,,,2025-01-01 00:00:00.000,true,default,Balance Correction,,charts"
    private val ledger = Ledger.initial()
    private val paid = pending.replace(",,-10.0,", ",-10.0,,")

    private fun imported(vararg rows: String): Ledger {
        val batch = read(*rows)
        return ledger.copy(
            accounts = ledger.accounts + batch.accounts,
            categories = ledger.categories + batch.categories,
            entries = batch.entries
        ).also { it.validate() }
    }

    private fun read(vararg rows: String, base: Ledger = ledger) =
        CashewCsv.preview((header + "\r\n" + rows.joinToString("\r\n")).reader(), base)

    @Test fun investmentAccountsCannotReceiveImportedExpenses() {
        val investment = Account("s", "Stocks", 0, AccountType.STOCKS)
        val data = ledger.copy(accounts = ledger.accounts + investment)
        assertThrows(CsvIssue::class.java) { read(purchase.replaceFirst("Cash", "Stocks"), base = data) }
    }

    @Test fun archivedCardsRejectNewImportsButAllowDuplicateDetection() {
        val card = Account("card", "Card", 0, AccountType.CREDIT_CARD, 10_000, 15)
        val active = ledger.copy(accounts = ledger.accounts + card)
        val row = purchase.replaceFirst("Cash", "Card")
        val entries = read(row, base = active).entries
        val archived = active.copy(accounts = ledger.accounts + card.copy(archived = true, opening = 0))
        assertThrows(CsvIssue::class.java) { read(row, base = archived) }
        val paid = Entry("paid", Kind.TRANSFER, 1250, ledger.accounts.first().id, card.id, null, "", entries.single().day, 1)
        val saved = archived.copy(entries = entries + paid)
        saved.validate()
        assertEquals(1, read(row, base = saved).duplicates)
    }

    @Test fun archivedBankRejectsNewImportsWithoutRecreatingTheAccount() {
        val bank = Account("bank", "Bank", 0, archived = true)
        val saved = ledger.copy(accounts = ledger.accounts + bank)
        val row = purchase.replaceFirst("Cash", "Bank")
        val failure = assertThrows(CsvIssue::class.java) { read(row, base = saved) }
        assertTrue(failure.message.orEmpty().contains("Archived accounts"))
    }

    @Test fun quotedCsvAndBomRetainDatesTitlesAndNotes() {
        val batch = read(purchase)
        val entry = batch.entries.single()
        assertEquals("Tea, cake", entry.title)
        assertEquals("Line 1\nLine 2", entry.note)
        assertEquals(LocalDate.of(2025, 1, 1), entry.date)
        assertEquals(1250L, entry.amount)
        assertTrue(batch.accounts.isEmpty() && batch.categories.isEmpty())
    }

    @Test fun repeatedPurchasesSurviveButReimportIsIdempotent() {
        val first = read(purchase, purchase)
        val saved = ledger.copy(entries = first.entries)
        saved.validate()
        assertEquals(2, saved.entries.size)
        val second = read(purchase, purchase, base = saved)
        assertTrue(second.entries.isEmpty())
        assertEquals(2, second.duplicates)
    }

    @Test fun reorderingMixedDuplicatesDoesNotPostPendingSpending() {
        val saved = imported(pending, paid)
        val reordered = read(paid, pending, base = saved)
        assertEquals(2, reordered.duplicates)
        assertTrue(reordered.entries.isEmpty())
        assertEquals(0, reordered.settled)
        assertEquals(1, read(paid, base = saved).duplicates)
        val settled = read(paid, paid, base = saved)
        assertEquals(1, settled.settled)
        assertEquals(saved.entries.first().copy(pending = false), settled.entries.single())
    }

    @Test fun olderExportsDoNotReopenPaymentsOrLoseNewPendingRows() {
        val saved = imported(paid)
        assertTrue(read(pending, base = saved).entries.isEmpty())
        val next = read(pending, paid, base = saved)
        assertEquals(1, next.duplicates)
        assertTrue(next.entries.single().pending)
        assertTrue(next.entries.single().id.endsWith("-1"))
    }

    @Test fun deletedOccurrenceDoesNotDuplicateASurvivingPayment() {
        val saved = imported(paid, paid)
        val remaining = saved.copy(entries = saved.entries.drop(1))
        assertTrue(read(paid, base = remaining).entries.isEmpty())
        assertEquals(saved.entries.first(), read(paid, paid, base = remaining).entries.single())
    }

    @Test fun aMatchingPendingPaymentIsSettledBeforeALocallyEditedOne() {
        val saved = imported(pending, pending)
        for (index in saved.entries.indices) {
            val edited = saved.entries[index].copy(amount = 2000L)
            val unchanged = saved.entries[1 - index]
            val local = saved.copy(entries = listOf(edited, unchanged))
            for (rows in listOf(arrayOf(paid), arrayOf(paid, pending), arrayOf(pending, paid))) {
                val result = read(*rows, base = local)
                assertEquals(unchanged.copy(pending = false), result.entries.single())
                assertTrue(result.conflictingRecords.isEmpty())
                assertEquals(1, result.settled)
            }
            val bothPaid = read(paid, paid, base = local)
            assertEquals(unchanged.copy(pending = false), bothPaid.entries.single())
            assertEquals(listOf(2L), bothPaid.conflictingRecords)
        }
    }

    @Test fun changedPaymentsStayPendingWhileOtherRowsImport() {
        val saved = imported(pending)
        val entry = saved.entries.single()
        for (edited in listOf(
            entry.copy(amount = 2000),
            entry.copy(account = saved.accounts.first().id),
            entry.copy(day = entry.day + 1),
            entry.copy(kind = Kind.INCOME),
            entry.copy(type = EntryType.REGULAR)
        )) {
            val local = saved.copy(entries = listOf(edited))
            val result = read(purchase, paid, base = local)
            assertEquals(listOf(2L), result.conflictingRecords)
            assertEquals(0, result.settled)
            assertEquals(1250L, result.entries.single().amount)
            assertTrue(read(paid, base = local).entries.isEmpty())
        }
        val annotated = entry.copy(note = "Local note")
        val result = read(paid, base = saved.copy(entries = listOf(annotated)))
        assertEquals(annotated.copy(pending = false), result.entries.single())
    }

    @Test fun csvDatesMustBeReachableInActivity() {
        for (date in listOf("1899-12-31", "2101-01-01")) {
            val error = assertThrows(CsvIssue::class.java) {
                read(purchase, purchase.replace("2025-01-01", date))
            }
            assertTrue(error.message.orEmpty().contains("Record 2"))
        }
        for (date in listOf("1900-01-01", "2100-12-31")) {
            assertEquals(LocalDate.parse(date), read(purchase.replace("2025-01-01", date)).entries.single().date)
        }
    }

    @Test fun pendingBillsAndCorrectionsAffectTheRightTotals() {
        val batch = read(purchase, pending, correction)
        val saved = ledger.copy(
            accounts = ledger.accounts + batch.accounts,
            categories = ledger.categories + batch.categories,
            entries = batch.entries
        )
        saved.validate()
        assertEquals(8750L, saved.balances().values.sum())
        assertEquals(0L, Summary(batch.entries).income)
        assertEquals(1250L, Summary(batch.entries).spent)
        val paid = read(pending.replace(",,-10.0,", ",-10.0,,"), base = saved)
        assertEquals(1, paid.settled)
        assertEquals(saved.entries.single { it.pending }.copy(pending = false), paid.entries.single())
    }

    @Test fun oldCategoryNamesMapToExistingCategoriesWithoutChangingImportIdentity() {
        val row = purchase.replace("Food", "Transit")
        val batch = read(row)
        assertTrue(batch.categories.isEmpty())
        assertEquals(ledger.categories.single { it.name == "Transport" }.id, batch.entries.single().category)
        assertEquals(1, read(row, base = ledger.copy(entries = batch.entries)).duplicates)
    }

    @Test fun invalidRowsAbortTheEntirePreview() {
        for (invalid in listOf(
            purchase.replace("INR", "USD"),
            purchase.replace("-12.50", "12.50"),
            purchase.replace("2025-01-01", "2025-02-30"),
            purchase.replace("default", "transfer"),
            purchase.dropLast(9)
        )) {
            assertThrows(CsvIssue::class.java) { read(purchase, invalid) }
        }
    }
}
