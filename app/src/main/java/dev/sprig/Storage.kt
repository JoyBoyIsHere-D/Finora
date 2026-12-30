package dev.sprig

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private val budgetMigration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Budget RENAME TO LegacyBudget")
        db.execSQL(
            """
            CREATE TABLE Budget (
                id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, `limit` INTEGER NOT NULL,
                startDay INTEGER NOT NULL, endDay INTEGER, frequency TEXT NOT NULL,
                categoryMode TEXT NOT NULL, categoryIds TEXT NOT NULL
            )
            """.trimIndent()
        )
        val converter = BudgetCategoryConverter()
        db.query(
            "SELECT b.scope, b.`limit`, c.name FROM LegacyBudget b LEFT JOIN Category c ON c.id = b.scope ORDER BY b.rowid"
        ).use { rows ->
            while (rows.moveToNext()) {
                val scope = rows.getString(0)
                val budget = legacyBudget(scope, rows.getLong(1), if (rows.isNull(2)) null else rows.getString(2))
                db.execSQL(
                    "INSERT INTO Budget (id, name, `limit`, startDay, endDay, frequency, categoryMode, categoryIds) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    arrayOf<Any?>(
                        budget.id, budget.name, budget.limit, budget.startDay, budget.endDay,
                        budget.frequency.name, budget.categoryMode.name, converter.encode(budget.categoryIds)
                    )
                )
            }
        }
        db.execSQL("DROP TABLE LegacyBudget")
    }
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM RecurringSchedule ORDER BY nextDay, id")
    suspend fun schedules(): List<RecurringSchedule>
    @Upsert suspend fun saveSchedules(items: List<RecurringSchedule>)
    @Query("DELETE FROM RecurringSchedule WHERE id = :id") suspend fun stopSchedule(id: String)
    @Query("DELETE FROM RecurringSchedule") suspend fun clearSchedules()
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addOccurrences(items: List<Entry>)

    @Query("SELECT * FROM Account ORDER BY rowid") suspend fun accounts(): List<Account>
    @Query("SELECT * FROM Category ORDER BY rowid") suspend fun categories(): List<Category>
    @Query("SELECT * FROM Entry ORDER BY day DESC, created DESC") suspend fun entries(): List<Entry>
    @Query("SELECT * FROM Budget ORDER BY rowid") suspend fun budgets(): List<Budget>

    @Upsert suspend fun saveAccounts(items: List<Account>)
    @Upsert suspend fun saveCategories(items: List<Category>)
    @Upsert suspend fun saveEntries(items: List<Entry>)
    @Upsert suspend fun saveBudgets(items: List<Budget>)

    @Query("DELETE FROM Account WHERE id = :id") suspend fun deleteUnusedAccount(id: String)
    @Query("DELETE FROM Entry WHERE id = :id") suspend fun deleteEntry(id: String)

    @Query("""
        SELECT EXISTS(SELECT 1 FROM Entry e JOIN Account a
        ON a.id = e.account OR a.id = e.destination WHERE e.id = :id AND a.archived = 1)
    """)
    suspend fun involvesArchivedAccount(id: String): Boolean
    @Query("DELETE FROM Budget WHERE id = :id") suspend fun deleteBudget(id: String)

    @Query("DELETE FROM Entry") suspend fun clearEntries()
    @Query("DELETE FROM Budget") suspend fun clearBudgets()
    @Query("DELETE FROM Category WHERE id = :id") suspend fun deleteCategory(id: String)
    @Query("DELETE FROM Category") suspend fun clearCategories()
    @Query("DELETE FROM Account") suspend fun clearAccounts()
}

@Database(
    entities = [Account::class, Category::class, Entry::class, Budget::class, RecurringSchedule::class],
    version = 9,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9)
    ]
)
abstract class SprigDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao

    companion object {
        @Volatile private var instance: SprigDatabase? = null

        fun get(context: Context): SprigDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, SprigDatabase::class.java, "sprig.db"
            ).addMigrations(budgetMigration).build().also { instance = it }
        }
    }
}

class LedgerStore(private val database: SprigDatabase) {
    private val dao = database.dao()

    suspend fun load(mergeCategories: Boolean): Ledger = database.withTransaction {
        if (dao.accounts().isEmpty()) insert(Ledger.initial())
        val data = snapshot()
        val updated = data.normalizeCategories(mergeCategories)
        if (updated.categories == data.categories) return@withTransaction data
        updated.validate(allowLegacyEntryDates = true)
        dao.saveCategories(updated.categories.filter { it != data.categoriesById[it.id] })
        if (updated.categories.size < data.categories.size) {
            dao.saveEntries(updated.entries.filterIndexed { i, entry -> entry != data.entries[i] })
            dao.saveSchedules(updated.schedules)
            dao.saveBudgets(updated.budgets.filterIndexed { i, budget -> budget != data.budgets[i] })
            for (id in data.categoriesById.keys - updated.categoriesById.keys) dao.deleteCategory(id)
        }
        updated
    }

    private suspend fun snapshot() =
        Ledger(LEDGER_VERSION, dao.accounts(), dao.categories(), dao.entries(), dao.budgets(), dao.schedules())

    private suspend fun insert(data: Ledger) {
        dao.saveAccounts(data.accounts)
        dao.saveCategories(data.categories)
        dao.saveEntries(data.entries)
        dao.saveBudgets(data.budgets)
        dao.saveSchedules(data.schedules)
    }

    // Persist the cursor and its pending transactions in the same Room transaction.
    suspend fun collectDue(today: java.time.LocalDate) = transaction {
        for (rule in schedules().filter { it.nextDate <= today }) {
            val occurrences = mutableListOf<Entry>()
            val next = rule.advanceThrough(today) { occurrences.add(it) }
            addOccurrences(occurrences)
            if (next == null) stopSchedule(rule.id) else saveSchedules(listOf(next))
        }
    }

    suspend fun edit(change: LedgerChange) = transaction {
        when (change) {
            is LedgerChange.SaveAccount -> {
                val previous = accounts().find { it.id == change.account.id }
                require(previous?.archived != true && !change.account.archived)
                require(previous == null || previous.accountType == change.account.accountType ||
                    (previous.isInvestment && change.account.isInvestment))
                saveAccounts(listOf(change.account))
            }
            is LedgerChange.ArchiveAccount -> {
                val data = snapshot()
                val account = data.accountsById.getValue(change.id)
                require(!account.archived && data.accountRemoval(account.id, data.balances()) == AccountRemoval.ARCHIVE)
                saveAccounts(listOf(account.copy(archived = true)))
            }
            is LedgerChange.RestoreAccount -> {
                val account = accounts().single { it.id == change.id && it.archived }
                saveAccounts(listOf(account.copy(archived = false)))
            }
            is LedgerChange.DeleteUnusedAccount -> {
                val data = snapshot()
                require(!data.accountsById.getValue(change.id).archived)
                require(data.accountRemoval(change.id, data.balances()) == AccountRemoval.DELETE)
                deleteUnusedAccount(change.id)
            }
            is LedgerChange.SaveCategory -> saveCategories(listOf(change.category))
            is LedgerChange.SaveEntry -> {
                require(change.entry.date.year in CALENDAR_YEARS)
                require(!involvesArchivedAccount(change.entry.id))
                require(accounts().none { it.archived && change.entry.involves(it.id) })
                saveEntries(listOf(change.entry))
            }
            is LedgerChange.SaveSchedule -> {
                require(schedules().find { it.id == change.schedule.id } == change.previous)
                saveSchedules(listOf(change.schedule))
            }
            is LedgerChange.StopSchedule -> stopSchedule(change.id)
            is LedgerChange.DeleteEntry -> {
                require(!involvesArchivedAccount(change.id))
                deleteEntry(change.id)
            }
            is LedgerChange.SaveBudget -> saveBudgets(listOf(change.budget))
            is LedgerChange.DeleteBudget -> deleteBudget(change.id)
        }
    }

    // Old databases may contain dates beyond the pager. Check incoming rows separately
    // so an untouched legacy row cannot prevent unrelated edits.
    private suspend fun transaction(
        allowLegacyEntryDates: Boolean = true,
        change: suspend LedgerDao.() -> Unit
    ): Ledger = database.withTransaction {
        dao.change()
        snapshot().also { it.validate(allowLegacyEntryDates) }
    }

    suspend fun restore(data: Ledger) = transaction(allowLegacyEntryDates = false) {
        clearSchedules()
        clearEntries()
        clearBudgets()
        clearCategories()
        clearAccounts()
        insert(data)
    }

    suspend fun importCashew(batch: CashewImport) = transaction {
        require(batch.entries.all { it.date.year in CALENDAR_YEARS })
        val archived = accounts().filter { it.archived }
        require(batch.entries.none { entry -> archived.any { entry.involves(it.id) } })
        saveAccounts(batch.accounts)
        saveCategories(batch.categories)
        saveEntries(batch.entries)
    }
}
