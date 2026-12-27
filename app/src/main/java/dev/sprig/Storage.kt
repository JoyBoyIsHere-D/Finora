package dev.sprig

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction

@Dao
interface LedgerDao {
    @Query("SELECT * FROM Account ORDER BY rowid") suspend fun accounts(): List<Account>
    @Query("SELECT * FROM Category ORDER BY rowid") suspend fun categories(): List<Category>
    @Query("SELECT * FROM Entry ORDER BY day DESC, created DESC") suspend fun entries(): List<Entry>
    @Query("SELECT * FROM Budget ORDER BY rowid") suspend fun budgets(): List<Budget>

    @Upsert suspend fun saveAccounts(items: List<Account>)
    @Upsert suspend fun saveCategories(items: List<Category>)
    @Upsert suspend fun saveEntries(items: List<Entry>)
    @Upsert suspend fun saveBudgets(items: List<Budget>)

    @Query("DELETE FROM Entry WHERE id = :id") suspend fun deleteEntry(id: String)
    @Query("DELETE FROM Budget WHERE scope = :scope") suspend fun deleteBudget(scope: String)

    @Query("DELETE FROM Entry") suspend fun clearEntries()
    @Query("DELETE FROM Budget") suspend fun clearBudgets()
    @Query("DELETE FROM Category") suspend fun clearCategories()
    @Query("DELETE FROM Account") suspend fun clearAccounts()
}

@Database(
    entities = [Account::class, Category::class, Entry::class, Budget::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)]
)
abstract class SprigDatabase : RoomDatabase() {
    abstract fun dao(): LedgerDao

    companion object {
        @Volatile private var instance: SprigDatabase? = null

        fun get(context: Context): SprigDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, SprigDatabase::class.java, "sprig.db"
            ).build().also { instance = it }
        }
    }
}

class LedgerStore(private val database: SprigDatabase) {
    private val dao = database.dao()

    suspend fun load(): Ledger = database.withTransaction {
        if (dao.accounts().isEmpty()) insert(Ledger.initial())
        snapshot()
    }

    private suspend fun snapshot() =
        Ledger(1, dao.accounts(), dao.categories(), dao.entries(), dao.budgets())

    private suspend fun insert(data: Ledger) {
        dao.saveAccounts(data.accounts)
        dao.saveCategories(data.categories)
        dao.saveEntries(data.entries)
        dao.saveBudgets(data.budgets)
    }

    suspend fun edit(change: suspend LedgerDao.() -> Unit): Ledger = database.withTransaction {
        dao.change()
        snapshot().also { it.validate() }
    }

    suspend fun restore(data: Ledger) = edit {
        clearEntries()
        clearBudgets()
        clearCategories()
        clearAccounts()
        insert(data)
    }

    suspend fun importCashew(batch: CashewImport) = edit {
        saveAccounts(batch.accounts)
        saveCategories(batch.categories)
        saveEntries(batch.entries)
    }
}
