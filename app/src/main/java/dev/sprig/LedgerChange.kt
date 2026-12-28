package dev.sprig

sealed interface LedgerChange {
    data class SaveAccount(val account: Account) : LedgerChange
    data class ArchiveCard(val id: String) : LedgerChange
    data class RestoreCard(val id: String) : LedgerChange
    data class DeleteCard(val id: String) : LedgerChange
    data class SaveCategory(val category: Category) : LedgerChange
    data class SaveEntry(val entry: Entry) : LedgerChange
    data class DeleteEntry(val id: String) : LedgerChange
    data class SaveBudget(val budget: Budget) : LedgerChange
    data class DeleteBudget(val id: String) : LedgerChange
}
