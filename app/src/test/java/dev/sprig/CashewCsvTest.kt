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

    private fun read(vararg rows: String, base: Ledger = ledger) =
        CashewCsv.preview((header + "\r\n" + rows.joinToString("\r\n")).reader(), base)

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
