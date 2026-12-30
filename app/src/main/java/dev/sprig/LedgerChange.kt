package dev.sprig

sealed interface LedgerChange {
    data class SaveAccount(val account: Account) : LedgerChange
    data class ArchiveAccount(val id: String) : LedgerChange
    data class RestoreAccount(val id: String) : LedgerChange
    data class DeleteUnusedAccount(val id: String) : LedgerChange
    data class SaveCategory(val category: Category) : LedgerChange
    data class SaveEntry(val entry: Entry) : LedgerChange
    data class SaveSchedule(val schedule: RecurringSchedule, val previous: RecurringSchedule?) : LedgerChange
    data class StopSchedule(val id: String) : LedgerChange
    data class DeleteEntry(val id: String) : LedgerChange
    data class SaveBudget(val budget: Budget) : LedgerChange
    data class DeleteBudget(val id: String) : LedgerChange
}
