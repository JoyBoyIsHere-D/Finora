package dev.sprig

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
private data class LegacyBudget(val scope: String, val limit: Long)

@Serializable
private data class LegacyLedger(
    val version: Int,
    val accounts: List<Account>,
    val categories: List<Category>,
    val entries: List<Entry>,
    val budgets: List<LegacyBudget>
)

fun decodeLedgerBackup(text: String): Ledger {
    val contents = Json.parseToJsonElement(text)
    val version = contents.jsonObject["version"]?.jsonPrimitive?.intOrNull
    val ledger = if (version == 1) {
        val old = Json.decodeFromJsonElement(LegacyLedger.serializer(), contents)
        val names = old.categories.associate { it.id to it.name }
        Ledger(
            LEDGER_VERSION, old.accounts, old.categories, old.entries,
            old.budgets.map { legacyBudget(it.scope, it.limit, names[it.scope]) }
        )
    } else {
        val decoded = Json.decodeFromJsonElement(Ledger.serializer(), contents)
        if (decoded.version in 2..8) decoded.copy(version = LEDGER_VERSION) else decoded
    }
    if (version in 1..7) require(ledger.investments.isEmpty())
    if (version in 1..8) require(ledger.schedules.isEmpty() && ledger.entries.none { it.type == EntryType.RECURRING })
    require(ledger.categoriesById.size == ledger.categories.size)
    return ledger.normalizeCategories(merge = version in 1..4).also { it.validate() }
}
