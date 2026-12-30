package dev.sprig

import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVRecord
import java.io.Reader
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

data class CashewImport(
    val accounts: List<Account>,
    val categories: List<Category>,
    val entries: List<Entry>,
    val duplicates: Int,
    val settled: Int,
    val conflictingRecords: List<Long> = emptyList()
)

class CsvIssue(message: String) : IllegalArgumentException(message)

object CashewCsv {
    private val format = CSVFormat.DEFAULT.builder()
        .setHeader()
        .setSkipHeaderRecord(true)
        .setIgnoreHeaderCase(true)
        .build()

    private val required = setOf(
        "account", "amount", "amount unpaid", "currency", "title", "note",
        "date", "income", "type", "category name"
    )

    fun preview(reader: Reader, ledger: Ledger): CashewImport {
        val input = reader.buffered()
        input.mark(1)
        if (input.read() != 0xFEFF) input.reset()
        val accounts = ledger.accounts.associateByTo(linkedMapOf()) { it.name.ledgerNameKey() }
        val categories = ledger.categories.associateByTo(linkedMapOf()) { it.name.ledgerNameKey() }
        val groups = linkedMapOf<String, MutableList<ImportRow>>()
        val entries = mutableListOf<Entry>()
        val conflicts = mutableListOf<Long>()
        var duplicates = 0
        var settled = 0

        format.parse(input).use { csv ->
            val headers = csv.headerNames.map { it.lowercase() }
            if (!headers.containsAll(required) || headers.distinct().size != headers.size) {
                throw CsvIssue("Choose a Cashew transaction CSV with the original column headers.")
            }
            for (row in csv) {
                if (!row.isConsistent) row.fail("Unexpected column count")
                val record = parse(row)
                val prefix = "cashew-" + record.key(row["date"].trim())
                groups.getOrPut(prefix) { mutableListOf() }
                    .add(ImportRow(record, row.recordNumber, row.getOptional("icon")))
            }
        }
        if (groups.isEmpty()) throw CsvIssue("The CSV has no transactions.")
        val existing = ledger.entries.filter { it.id.startsWith("cashew-") }
            .groupBy { it.id.substringBeforeLast('-') }
        for ((prefix, rows) in groups) {
            val saved = existing[prefix].orEmpty().sortedBy { it.id }
            val paid = ArrayDeque(saved.filterNot { it.pending })
            // Keep local edits pending when another identical bill can safely be posted.
            val original = rows.first().entry
            val pending = ArrayDeque(saved.filter { it.pending }.sortedBy { !it.matchesPayment(original, ledger) })
            // Reserve same-status matches first, even when the export order has changed.
            val unmatched = rows.filter { row ->
                val match = if (row.entry.pending) pending.removeLastOrNull() else paid.removeFirstOrNull()
                match == null
            }
            duplicates += rows.size - unmatched.size
            val used = saved.mapTo(mutableSetOf()) { it.id }
            var sequence = 0
            for (row in unmatched) {
                val record = row.entry
                val previous = (if (record.pending) paid else pending).removeFirstOrNull()
                if (previous != null) {
                    if (record.pending) {
                        // An older export must never reopen an already paid entry.
                        duplicates++
                    } else if (previous.matchesPayment(record, ledger)) {
                        entries.add(previous.copy(pending = false))
                        settled++
                    } else {
                        conflicts.add(row.number)
                    }
                    continue
                }
                val account = accounts.getOrPut(record.account.ledgerNameKey()) {
                    Account(newId(), record.account, 0)
                }
                if (account.archived) {
                    val location = when {
                        account.isCard -> "Manage cards"
                        account.isInvestment -> "Manage investments"
                        else -> "Settings → Archived accounts"
                    }
                    throw CsvIssue("Restore ${account.name} in $location before importing new transactions.")
                }
                if (account.isInvestment) {
                    throw CsvIssue("Rename the CSV account ${account.name} to avoid matching an investment.")
                }
                if (account.isCard && record.kind != Kind.EXPENSE) {
                    throw CsvIssue("Income cannot be imported into a credit card. Rename the CSV account first.")
                }
                val original = requireNotNull(record.category)
                val name = if (original.ledgerNameKey() in categories) original else mergedCategoryName(original)
                val category = categories.getOrPut(name.ledgerNameKey()) {
                    Category(newId(), name, symbol(row.icon))
                }
                while ("$prefix-$sequence" in used) sequence++
                val id = "$prefix-${sequence++}"
                entries.add(
                    record.copy(id = id, account = account.id, category = category.id)
                )
            }
        }
        return CashewImport(
            accounts.values.drop(ledger.accounts.size),
            categories.values.toList().withUniqueSymbols().drop(ledger.categories.size),
            entries, duplicates, settled, conflicts.sorted()
        )
    }

    private data class ImportRow(val entry: Entry, val number: Long, val icon: String)

    // Local edits retain the original import ID. Never post a changed financial transaction.
    private fun Entry.matchesPayment(record: Entry, ledger: Ledger): Boolean =
        amount == record.amount && kind == record.kind && type == record.type && day == record.day &&
            ledger.accountsById[account]?.name?.ledgerNameKey() == record.account.ledgerNameKey()

    // A CSV has no transaction ID. Preserve repeated identical rows with an occurrence index.
    // Exclude payment status so a later export can settle an existing pending bill.
    private fun Entry.key(localTime: String): String {
        val fields = listOf(account, category, localTime, kind, amount, title, note, type)
        val identity = fields.joinToString("") { "${it.toString().length}:$it" }
        return UUID.nameUUIDFromBytes(identity.toByteArray()).toString()
    }

    private fun CSVRecord.getOptional(name: String) = if (isMapped(name)) get(name).trim() else ""
    private fun CSVRecord.fail(reason: String): Nothing = throw CsvIssue("Record $recordNumber. $reason.")

    private fun parse(row: CSVRecord): Entry {
        if (!row["currency"].trim().equals("INR", true)) row.fail("Only INR is supported")
        val account = row["account"].trim().ifEmpty { row.fail("Missing account") }
        val category = row["category name"].trim().ifEmpty { row.fail("Missing category") }
        val subcategory = row.getOptional("subcategory name")
        val categoryName = if (subcategory.isEmpty()) category else "$category / $subcategory"
        val type = when (row["type"].trim().lowercase()) {
            "subscription" -> EntryType.SUBSCRIPTION
            "default" -> if (category.equals("Balance Correction", true)) {
                EntryType.BALANCE_CORRECTION
            } else EntryType.REGULAR
            else -> row.fail("Unsupported Cashew transaction type")
        }
        val paid = row["amount"].trim()
        val unpaid = row["amount unpaid"].trim()
        if (paid.isEmpty() == unpaid.isEmpty()) row.fail("Expected one paid or unpaid amount")
        val amount = parseAmount(paid.ifEmpty { unpaid }) ?: row.fail("Invalid amount")
        val income = row["income"].trim().lowercase().toBooleanStrictOrNull()
            ?: row.fail("Invalid income flag")
        if (amount == 0L || income != (amount > 0)) row.fail("Amount and direction disagree")
        val time = try {
            LocalDateTime.parse(row["date"].trim().replace(' ', 'T'))
        } catch (_: java.time.format.DateTimeParseException) {
            row.fail("Invalid transaction date")
        }
        if (time.year !in CALENDAR_YEARS) row.fail(TRANSACTION_DATE_ERROR)
        return Entry(
            id = "", kind = if (income) Kind.INCOME else Kind.EXPENSE,
            amount = kotlin.math.abs(amount), account = account, destination = null,
            category = categoryName, note = row["note"], day = time.toLocalDate().toEpochDay(),
            created = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            title = row["title"], pending = paid.isEmpty(), type = type
        )
    }

    private fun symbol(icon: String) = when (icon) {
        "cutlery" -> "food"
        "groceries" -> "cart"
        "bills" -> "bill"
        "popcorn" -> "fun"
        "tram" -> "travel"
        "plane" -> "flight"
        "briefcase", "coin" -> "work"
        "multivitamin" -> "health"
        "washing-machine" -> "home"
        "shopping" -> "bag"
        else -> "other"
    }
}
