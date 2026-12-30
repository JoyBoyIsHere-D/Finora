package dev.sprig

data class CategorySymbol(val emoji: String, val tint: Long)

val categorySymbols = mapOf(
    "food" to CategorySymbol("🍽️", 0xFFE47D53),
    "cart" to CategorySymbol("🛒", 0xFF479D73),
    "travel" to CategorySymbol("🚗", 0xFF558BCD),
    "bag" to CategorySymbol("🛍️", 0xFFAB78C6),
    "bill" to CategorySymbol("🧾", 0xFFD49F33),
    "health" to CategorySymbol("❤️", 0xFFDC6684),
    "home" to CategorySymbol("🏠", 0xFF4DADA8),
    "fun" to CategorySymbol("🎮", 0xFF7C7AD1),
    "work" to CategorySymbol("💼", 0xFF309E7C),
    "other" to CategorySymbol("🏷️", 0xFF81958B),
    "flight" to CategorySymbol("✈️", 0xFF4E93AC),
    "book" to CategorySymbol("📚", 0xFFA37C54),
    "fees" to CategorySymbol("💳", 0xFF6576B5),
    "dining" to CategorySymbol("🍜", 0xFFE26046),
    "office" to CategorySymbol("🏢", 0xFF477789),
    "income" to CategorySymbol("💰", 0xFF68A034),
    "transit" to CategorySymbol("🚆", 0xFF2778B8),
    "beauty" to CategorySymbol("💄", 0xFFC5538C),
    "correction" to CategorySymbol("⚖️", 0xFF867DAD),
    "cinema" to CategorySymbol("🎬", 0xFF8B5EA0),
    "medicine" to CategorySymbol("💊", 0xFFCB4853),
    "laundry" to CategorySymbol("👕", 0xFF43A4CC),
    "fuel" to CategorySymbol("⛽", 0xFFBE6432),
    "coffee" to CategorySymbol("☕", 0xFFA17861),
    "fitness" to CategorySymbol("🏋️", 0xFF577D86),
    "gifts" to CategorySymbol("🎁", 0xFFD65081),
    "pets" to CategorySymbol("🐾", 0xFF946B43),
    "phone" to CategorySymbol("📱", 0xFF4F799D),
    "power" to CategorySymbol("⚡", 0xFFD89D18),
    "water" to CategorySymbol("💧", 0xFF4895D6),
    "savings" to CategorySymbol("🏦", 0xFF448B64),
    "investment" to CategorySymbol("📈", 0xFF269A95),
    "repairs" to CategorySymbol("🔧", 0xFF687D91),
    "music" to CategorySymbol("🎵", 0xFF946AC6),
    "bike" to CategorySymbol("🚲", 0xFF65A478),
    "hotel" to CategorySymbol("🏨", 0xFFB47D58),
    "insurance" to CategorySymbol("🛡️", 0xFF486BB4),
    "fruit" to CategorySymbol("🍎", 0xFFD65747)
)

private val mergedNames = mapOf(
    "bills & fees" to "Bills",
    "transit" to "Transport",
    "entertainment" to "Leisure"
)

fun mergedCategoryName(name: String): String = mergedNames[name.ledgerNameKey()] ?: name

fun Ledger.normalizeCategories(merge: Boolean): Ledger {
    val names = categories.associateBy { it.name.ledgerNameKey() }
    val redirects = if (merge) categories.mapNotNull { category ->
        val target = mergedNames[category.name.ledgerNameKey()] ?: return@mapNotNull null
        names[target.ledgerNameKey()]?.let { category.id to it.id }
    }.toMap() else emptyMap()
    val remaining = categories.filterNot { it.id in redirects }.withUniqueSymbols()
    if (redirects.isEmpty()) return copy(categories = remaining)
    return copy(
        categories = remaining,
        entries = entries.map { entry ->
            redirects[entry.category]?.let { entry.copy(category = it) } ?: entry
        },
        schedules = schedules.map { rule ->
            redirects[rule.category]?.let { rule.copy(category = it) } ?: rule
        },
        budgets = budgets.map { budget ->
            budget.copy(categoryIds = budget.categoryIds.mapTo(mutableSetOf()) { redirects[it] ?: it })
        }
    )
}

private val nameHints = mapOf(
    "bills & fees" to "fees", "work" to "office", "balance correction" to "correction",
    "entertainment" to "cinema", "travel" to "flight", "education" to "book",
    "gym" to "fitness", "movies" to "cinema", "electricity" to "power",
    "transport" to "travel", "groceries" to "cart", "shopping" to "bag",
    "bills" to "bill", "salary" to "work", "leisure" to "fun"
)

// Numbered badges keep large imports usable after the emoji palette is exhausted.
private fun numberedSymbols() = generateSequence(1) { it + 1 }.map { "#$it" }

fun isCategorySymbol(key: String): Boolean =
    key in categorySymbols || (key.startsWith("#") && key.drop(1).toIntOrNull()?.let { it > 0 && key == "#$it" } == true)

fun availableSymbols(categories: List<Category>, current: Category?): List<String> {
    val used = categories.filterNot { it.id == current?.id }.mapTo(mutableSetOf()) { it.symbol }
    val options = categorySymbols.keys.filterNot { it in used }
    if (current != null && current.symbol !in categorySymbols) return options + current.symbol
    return options.ifEmpty { listOf(numberedSymbols().first { it !in used }) }
}

fun List<Category>.withUniqueSymbols(): List<Category> {
    // Reserve every first choice before assigning replacements, including icons later in the list.
    val used = mutableSetOf<String>()
    val replace = filter { !isCategorySymbol(it.symbol) || !used.add(it.symbol) }
    if (replace.isEmpty()) return this
    val replacements = mutableMapOf<String, String>()
    for (category in replace) {
        val name = category.name.trim().ledgerNameKey()
        val hint = nameHints[name] ?: name
        if (hint in categorySymbols && used.add(hint)) replacements[category.id] = hint
    }
    val unused = (categorySymbols.keys.asSequence() + numberedSymbols()).filterNot { it in used }.iterator()
    for (category in replace) replacements.getOrPut(category.id) { unused.next() }
    return map { category -> replacements[category.id]?.let { category.copy(symbol = it) } ?: category }
}
