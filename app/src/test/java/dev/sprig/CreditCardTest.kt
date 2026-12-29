package dev.sprig

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CreditCardTest {
    private val bank = Account("bank", "Bank", 100_000)
    private val card = Account("a", "First", -500, AccountType.CREDIT_CARD, 10_000, 31)
    private val second = card.copy(id = "b", name = "Second", opening = 0)
    private val today = LocalDate.of(2024, 2, 29)
    private val month = YearMonth.from(today)
    private val purchase = Entry("buy", Kind.EXPENSE, 1_201, "a", null, "food", "", today.toEpochDay(), 1)
    private val payment = Entry("pay", Kind.TRANSFER, 700, "bank", "a", null, "", today.toEpochDay(), 2)
    private val budget = legacyBudget(OVERALL, 5_000, null).copy(startDay = today.toEpochDay())
    private val ledger = Ledger(
        LEDGER_VERSION, listOf(bank, card, second), listOf(Category("food", "Food", "food")),
        listOf(purchase, payment), listOf(budget, budget.copy(id = "cash", includeCreditCardExpenses = false))
    )

    @Test fun homeSeparatesCreditDebtWhileSpendingIncludesEveryPaymentMethod() {
        val data = ledger.copy(
            accounts = ledger.accounts + Account("cash", "Cash", 5_000),
            entries = ledger.entries + listOf(
                purchase.copy(id = "cashBuy", account = "cash", amount = 100),
                purchase.copy(id = "bankBuy", account = "bank", amount = 200),
                purchase.copy(id = "secondBuy", account = "b", amount = 300),
                purchase.copy(id = "pending", pending = true)
            )
        )
        assertEquals(HomeBalances(104_000, 1_301), data.homeBalances(data.balances()))
        assertEquals(1_801L, data.month(month).spent)
        val paid = data.copy(entries = data.entries + payment.copy(id = "settle", amount = 1_100))
        assertEquals(HomeBalances(102_900, 300), paid.homeBalances(paid.balances()))
        assertEquals(1_801L, paid.month(month).spent)
    }

    @Test fun negativeFlagOnlyConsidersCombinedCashAndBank() {
        fun negative(cash: Long): Boolean {
            val updated = ledger.copy(accounts = ledger.accounts + Account("cash", "Cash", cash))
            return updated.homeBalances(updated.balances()).isNegative
        }
        assertEquals(false, negative(-99_299))
        assertEquals(false, negative(-99_300))
        assertEquals(true, negative(-99_301))
        assertEquals(true, HomeBalances(-1, 0).isNegative)
    }

    @Test fun settlementBlocksOverpaymentButShortFundsOnlyWarn() {
        val full = CardPayment(cardBalance = -500L, sourceBalance = 100L, amount = 500L)
        assertEquals(true, full.insufficientFunds)
        assertEquals(true, full.canSettle)
        assertEquals(false, full.needsConfirmation)
        assertEquals(true, full.copy(amount = 100L).canSettle)
        assertEquals(false, full.copy(amount = 0L).canSettle)
        assertEquals(false, full.copy(amount = -1L).canSettle)
        val extra = full.copy(amount = 501L)
        assertEquals(false, extra.canSettle)
        assertEquals(true, extra.needsConfirmation)
        assertEquals(1L, extra.creditAfterPayment)
        assertEquals(551L, extra.copy(cardBalance = 50L).creditAfterPayment)
    }

    @Test fun paymentEditsUseDebtAndFundsBeforeTheOriginalPayment() {
        val before = ledger.balances(excludingId = payment.id)
        val edit = CardPayment(before.getValue(card.id), before.getValue(bank.id), 1_701L)
        assertEquals(1_701L, edit.outstanding)
        assertEquals(100_000L, edit.sourceBalance)
        assertEquals(false, edit.needsConfirmation)
        val surplus = edit.copy(amount = 1_801L)
        assertEquals(true, surplus.needsConfirmation)
        val updated = ledger.copy(entries = listOf(purchase, payment.copy(amount = surplus.amount)))
        assertEquals(surplus.creditAfterPayment, updated.balances()[card.id])
        assertEquals(ledger.month(month).spent, updated.month(month).spent)
        assertEquals(0L, updated.homeBalances(updated.balances()).creditOwed)
        assertEquals(before, updated.copy(entries = listOf(purchase)).balances())
    }

    @Test fun paymentsReduceDebtWithoutDoubleCountingPurchases() {
        ledger.validate()
        assertEquals(mapOf("bank" to 99_300L, "a" to -1_001L, "b" to 0L), ledger.balances())
        assertEquals(8_999L, card.availableCredit(ledger.balances().getValue("a")))
        assertEquals(1_201L, ledger.month(month).spent)
        assertEquals(0L, ledger.month(month).income)
        val paid = ledger.copy(entries = listOf(purchase, payment.copy(amount = 1_701)))
        assertEquals(0L, paid.balances()["a"])
        assertEquals(0L, paid.homeBalances(paid.balances()).creditOwed)
        assertEquals(1_201L, paid.month(month).spent)
    }

    @Test fun editingMovingAndRemovingPurchasesRestoresCredit() {
        val moved = ledger.copy(entries = listOf(purchase.copy(account = "b", amount = 10_001)))
        moved.validate()
        assertEquals(-500L, moved.balances()["a"])
        assertEquals(-1L, second.availableCredit(moved.balances().getValue("b")))
        assertEquals(100_000L, moved.balances()["bank"])
        assertEquals(moved.copy(entries = emptyList()).balances(), moved.balances(excludingId = purchase.id))
        assertEquals(bank.id, Preferences().startingAccount(moved))
    }

    @Test fun budgetsIndependentlyFilterPostedCardPurchasesAcrossFrequencies() {
        val entries = ledger.entries + listOf(
            purchase.copy(id = "cash", account = bank.id, amount = 200),
            purchase.copy(id = "pending", pending = true),
            purchase.copy(id = "other", account = second.id, amount = 300),
            purchase.copy(id = "before", day = today.toEpochDay() - 1)
        )
        for (frequency in BudgetFrequency.entries) {
            val cardOnly = budget.copy(id = "cards", includeStandardExpenses = false)
            val budgets = (ledger.budgets + cardOnly).map {
                it.copy(frequency = frequency, endDay = today.toEpochDay(),
                    categoryMode = BudgetCategoryMode.INCLUDE, categoryIds = setOf("food"))
            }
            val data = ledger.copy(entries = entries, budgets = budgets)
            data.validate()
            val results = data.budgetProgress(month, today).associateBy { it.budget.id }
            assertEquals(1_701L, results.getValue(OVERALL).spent)
            assertEquals(200L, results.getValue("cash").spent)
            assertEquals(1_501L, results.getValue("cards").spent)
            assertEquals(3_499L, results.getValue("cards").dailyAllowance)
            assertEquals(4_800L, results.getValue("cash").dailyAllowance)
            assertEquals(2_902L, data.month(month).spent)
        }
    }

    @Test fun cardOnlyBudgetsRespectCategoriesAndPostedPurchaseDates() {
        val only = budget.copy(includeStandardExpenses = false,
            categoryMode = BudgetCategoryMode.EXCLUDE, categoryIds = setOf("food"))
        val data = ledger.copy(
            categories = ledger.categories + Category("fuel", "Fuel", "fuel"),
            entries = ledger.entries + listOf(
                purchase.copy(id = "fuel", category = "fuel", amount = 2_000),
                purchase.copy(id = "cash", category = "fuel", account = bank.id),
                purchase.copy(id = "adjust", category = "fuel", type = EntryType.BALANCE_CORRECTION),
                purchase.copy(id = "next", category = "fuel", day = today.plusMonths(1).toEpochDay())
            ),
            budgets = listOf(only)
        )
        data.validate()
        assertEquals(2_000L, data.budgetProgress(month, today).single().spent)
        assertEquals(4_402L, data.month(month).spent)
        assertEquals(data, decodeLedgerBackup(Json.encodeToString(data)))
        assertEquals(BudgetPaymentMethod.CARDS, only.paymentMethod)
    }

    @Test fun olderBudgetsKeepTheirPaymentMethods() {
        val restored = decodeLedgerBackup(Json.encodeToString(ledger.copy(version = 5)))
        assertEquals(listOf(BudgetPaymentMethod.ALL, BudgetPaymentMethod.ACCOUNTS),
            restored.budgets.map { it.paymentMethod })
        val invalid = budget.copy(includeStandardExpenses = false, includeCreditCardExpenses = false)
        assertThrows(IllegalArgumentException::class.java) { ledger.copy(budgets = listOf(invalid)).validate() }
    }

    @Test fun dueDatesClampAndReturnToConfiguredDay() {
        assertEquals(today, card.nextDueDate(today))
        assertEquals(LocalDate.of(2024, 3, 31), card.nextDueDate(today.plusDays(1)))
        assertEquals(LocalDate.of(2025, 2, 28), card.nextDueDate(LocalDate.of(2025, 2, 1)))
        assertEquals(LocalDate.of(2025, 1, 15), card.copy(paymentDueDay = 15).nextDueDate(LocalDate.of(2024, 12, 16)))
    }

    @Test fun backupsPreserveCardsAndUpgradeOldDefaults() {
        assertEquals(ledger, decodeLedgerBackup(Json.encodeToString(ledger)))
        val old = ledger.copy(version = 2, accounts = listOf(bank), entries = emptyList(), budgets = listOf(budget))
        assertEquals(old.copy(version = LEDGER_VERSION), decodeLedgerBackup(Json.encodeToString(old)))
    }

    @Test fun removalChecksPendingTransactionsSurplusDebtAndHistory() {
        fun removal(data: Ledger) = data.cardRemoval(card.id, data.balances())
        assertEquals(CardRemoval.DELETE, ledger.cardRemoval(second.id, ledger.balances()))
        assertEquals(CardRemoval.DEBT, removal(ledger))
        assertEquals(CardRemoval.DEBT, removal(ledger.copy(entries = emptyList())))
        assertEquals(CardRemoval.SURPLUS, removal(ledger.copy(entries = listOf(payment))))
        val settled = ledger.copy(entries = listOf(payment.copy(amount = 500)))
        assertEquals(CardRemoval.ARCHIVE, removal(settled))
        assertEquals(CardRemoval.PENDING, removal(settled.copy(entries = settled.entries + purchase.copy(pending = true))))
        assertThrows(IllegalArgumentException::class.java) { ledger.cardRemoval(bank.id, ledger.balances()) }
    }

    @Test fun archivedCardsKeepHistoryButStayOutOfActiveCards() {
        val paid = ledger.copy(entries = listOf(purchase, payment.copy(amount = 1_701)))
        val archived = card.copy(archived = true)
        val data = paid.copy(accounts = listOf(bank, archived, second))
        data.validate()
        assertEquals(listOf(second), data.activeCards)
        assertEquals(listOf(archived), data.archivedCards)
        assertEquals(archived, data.archivedCardFor(purchase))
        assertEquals(archived, data.archivedCardFor(payment))
        assertEquals(paid.month(month).spent, data.month(month).spent)
        assertEquals(paid.budgetProgress(month, today), data.budgetProgress(month, today))
        assertEquals(paid.homeBalances(paid.balances()), data.homeBalances(data.balances()))
        assertEquals(data, decodeLedgerBackup(Json.encodeToString(data)))
        assertEquals(paid, decodeLedgerBackup(Json.encodeToString(paid.copy(version = 3))))
    }

    @Test fun cannotArchiveStandardAccountsOrCardsWithUnresolvedBalancesOrPendingActivity() {
        val archived = ledger.copy(accounts = listOf(bank, card.copy(archived = true)))
        assertThrows(IllegalArgumentException::class.java) { archived.validate() }
        assertThrows(IllegalArgumentException::class.java) {
            archived.copy(entries = listOf(payment.copy(amount = 500), purchase.copy(pending = true))).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            ledger.copy(accounts = listOf(bank.copy(archived = true), card)).validate()
        }
    }

    @Test fun invalidCardsAndUnsupportedSourcesAreRejected() {
        listOf(card.copy(paymentDueDay = 32), card.copy(creditLimit = 0), card.copy(opening = 1)).forEach {
            assertThrows(IllegalArgumentException::class.java) { ledger.copy(accounts = listOf(bank, it)).validate() }
        }
        listOf(purchase.copy(kind = Kind.INCOME), payment.copy(account = "a", destination = "bank")).forEach {
            assertThrows(IllegalArgumentException::class.java) { ledger.copy(entries = listOf(it)).validate() }
        }
    }
}
