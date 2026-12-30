package dev.sprig

internal val investmentTypes = AccountType.entries.filter { it.investmentLabel != null }

internal fun Ledger.investmentAccount(type: AccountType, newAccountId: String): Account {
    investments.find { it.accountType == type }?.let { return it }
    val label = requireNotNull(type.investmentLabel)
    val names = accounts.mapTo(mutableSetOf()) { it.name.ledgerNameKey() }
    val name = generateSequence(1) { it + 1 }
        .map { if (it == 1) label else "$label (investment $it)" }
        .first { it.ledgerNameKey() !in names }
    return Account(newAccountId, name, 0L, type)
}

internal fun Ledger.investmentFor(entry: Entry): Account? =
    accountsById[entry.account]?.takeIf { it.isInvestment }
        ?: accountsById[entry.destination]?.takeIf { it.isInvestment }

// Only the date is recorded, so transfers on the same day settle together.
internal fun Ledger.investmentFunded(
    investment: Account,
    excludingId: String? = null,
    replacement: Entry? = null
): Boolean {
    val changes = sortedMapOf<Long, Long>()
    fun include(entry: Entry) {
        if (!entry.involves(investment.id) || entry.pending) return
        val delta = if (entry.destination == investment.id) entry.amount else -(entry.withdrawalPrincipal ?: entry.amount)
        changes[entry.day] = changes.getOrDefault(entry.day, 0L) + delta
    }
    for (entry in entries) if (entry.id != excludingId) include(entry)
    replacement?.let(::include)
    var balance = investment.opening
    return balance >= 0 && changes.values.all {
        balance += it
        balance >= 0
    }
}
