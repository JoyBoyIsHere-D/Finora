package dev.sprig

internal val investmentTypes = AccountType.entries.filter { it.investmentLabel != null }

internal fun Ledger.investmentTotals(balances: Map<String, Long>): Map<AccountType, Long> =
    activeInvestments.groupingBy { it.accountType }.fold(0L) { sum, account -> sum + balances.getValue(account.id) }

internal fun Ledger.investmentFor(entry: Entry): Account? =
    accountsById[entry.account]?.takeIf { it.isInvestment }
        ?: accountsById[entry.destination]?.takeIf { it.isInvestment }

// Group once per snapshot rather than scanning the full ledger for every holding.
internal fun Ledger.allInvestmentsFunded(): Boolean {
    if (investments.isEmpty()) return true
    val grouped = entries.asSequence().filter { it.kind == Kind.TRANSFER }
        .mapNotNull { entry -> investmentFor(entry)?.let { it.id to entry } }
        .groupBy({ it.first }, { it.second })
    return investments.all { investmentFunded(it, history = grouped[it.id].orEmpty()) }
}

// Only the date is recorded, so transfers on the same day settle together.
internal fun Ledger.investmentFunded(
    investment: Account,
    excludingId: String? = null,
    replacement: Entry? = null,
    history: List<Entry> = entries
): Boolean {
    val changes = sortedMapOf<Long, Long>()
    fun include(entry: Entry) {
        if (!entry.involves(investment.id) || entry.pending) return
        val delta = if (entry.destination == investment.id) entry.amount else -(entry.withdrawalPrincipal ?: entry.amount)
        changes[entry.day] = changes.getOrDefault(entry.day, 0L) + delta
    }
    for (entry in history) if (entry.id != excludingId) include(entry)
    replacement?.let(::include)
    var balance = investment.opening
    return balance >= 0 && changes.values.all {
        balance += it
        balance >= 0
    }
}
