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
    val ledger = if (contents.jsonObject["version"]?.jsonPrimitive?.intOrNull == 1) {
        val old = Json.decodeFromJsonElement(LegacyLedger.serializer(), contents)
        val names = old.categories.associate { it.id to it.name }
        Ledger(
            LEDGER_VERSION, old.accounts, old.categories, old.entries,
            old.budgets.map { legacyBudget(it.scope, it.limit, names[it.scope]) }
        )
    } else {
        Json.decodeFromJsonElement(Ledger.serializer(), contents)
    }
    return ledger.also { it.validate() }
}
