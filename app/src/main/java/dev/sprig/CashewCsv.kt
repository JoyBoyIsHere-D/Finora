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
    val settled: Int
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
        val existing = ledger.entries.associateBy { it.id }
        val occurrences = mutableMapOf<String, Int>()
        val entries = mutableListOf<Entry>()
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
                val key = record.key(row["date"].trim())
                val sequence = occurrences.getOrDefault(key, 0)
                occurrences[key] = sequence + 1
                val id = "cashew-$key-$sequence"
                val previous = existing[id]
                if (previous != null) {
                    if (previous.pending && !record.pending) {
                        entries.add(previous.copy(pending = false))
                        settled++
                    } else {
                        duplicates++
                    }
                    continue
                }
                val account = accounts.getOrPut(record.account.ledgerNameKey()) {
                    Account(newId(), record.account, 0)
                }
                if (account.archived) {
                    throw CsvIssue("Restore ${account.name} in Manage cards before importing new transactions.")
                }
                if (account.isCard && record.kind != Kind.EXPENSE) {
                    throw CsvIssue("Income cannot be imported into a credit card. Rename the CSV account first.")
                }
                val original = requireNotNull(record.category)
                val name = if (original.ledgerNameKey() in categories) original else mergedCategoryName(original)
                val category = categories.getOrPut(name.ledgerNameKey()) {
                    Category(newId(), name, symbol(row.getOptional("icon")))
                }
                entries.add(
                    record.copy(id = id, account = account.id, category = category.id)
                )
            }
        }
        if (entries.isEmpty() && duplicates == 0) throw CsvIssue("The CSV has no transactions.")
        return CashewImport(
            accounts.values.drop(ledger.accounts.size),
            categories.values.toList().withUniqueSymbols().drop(ledger.categories.size),
            entries, duplicates, settled
        )
    }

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
