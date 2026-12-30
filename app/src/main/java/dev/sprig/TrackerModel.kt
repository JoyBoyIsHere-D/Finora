package dev.sprig

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class EditStatus { IDLE, SAVING, SAVED, FAILED }

class TrackerModel(application: Application) : AndroidViewModel(application) {
    private val appName = application.getString(R.string.app_name)
    private val store = LedgerStore(SprigDatabase.get(application))
    private val resolver = application.contentResolver
    private val settings = application.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _preferences = MutableStateFlow(
        try {
            Json.decodeFromString<Preferences>(settings.getString("preferences", null) ?: "{}")
        } catch (_: IllegalArgumentException) {
            Preferences()
        }
    )
    val preferences = _preferences.asStateFlow()

    fun updatePreferences(value: Preferences) {
        settings.edit().putString("preferences", Json.encodeToString(value)).apply()
        _preferences.value = value
    }

    private val _data = MutableStateFlow<Ledger?>(null)
    val data = _data.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _editStatus = MutableStateFlow(EditStatus.IDLE)
    val editStatus = _editStatus.asStateFlow()
    private val _restorePreview = MutableStateFlow<Ledger?>(null)
    val restorePreview = _restorePreview.asStateFlow()
    private val _cashewPreview = MutableStateFlow<CashewImport?>(null)
    val cashewPreview = _cashewPreview.asStateFlow()
    private val notices = Channel<String>(Channel.BUFFERED)
    val messages = notices.receiveAsFlow()

    init { load() }

    fun load() = runTask("Couldn’t open your data.") {
        val merge = !settings.getBoolean("mergedCategoryAliases", false)
        _data.value = store.load(mergeCategories = merge)
        if (merge) settings.edit().putBoolean("mergedCategoryAliases", true).apply()
    }

    private fun runTask(error: String, editing: Boolean = false, task: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        if (editing) _editStatus.value = EditStatus.SAVING
        viewModelScope.launch {
            try {
                task()
                if (editing) _editStatus.value = EditStatus.SAVED
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                android.util.Log.e(appName, "$error (${failure.javaClass.simpleName})")
                when {
                    editing -> _editStatus.value = EditStatus.FAILED
                    failure is CsvIssue || failure is TransactionDateIssue -> notices.send(failure.message ?: error)
                    else -> notices.send(error)
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun acknowledgeEdit() {
        _editStatus.value = EditStatus.IDLE
    }

    fun edit(change: LedgerChange) = runTask("Couldn’t save changes.", editing = true) {
        _data.value = store.edit(change)
        if (change is LedgerChange.SaveSchedule && change.previous == null) {
            notices.send("Schedule saved. Review due entries in Activity → Recurring.")
        }
    }

    fun collectDue(today: java.time.LocalDate) = runTask("Couldn’t load recurring transactions. Reopen Finora to retry.") {
        _data.value = store.collectDue(today)
    }

    fun export(uri: Uri) = runTask("Couldn’t write the backup.") {
        val snapshot = requireNotNull(_data.value)
        withContext(Dispatchers.IO) {
            requireNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter().use {
                it.write(Json.encodeToString(snapshot))
            }
        }
        notices.send("Backup saved")
    }

    fun preview(uri: Uri) = runTask("Couldn’t read a valid $appName backup.") {
        _restorePreview.value = withContext(Dispatchers.IO) {
            val text = requireNotNull(resolver.openInputStream(uri)).bufferedReader().use { it.readText() }
            decodeLedgerBackup(text)
        }
    }

    fun cancelRestore() { _restorePreview.value = null }

    fun previewCashew(uri: Uri) = runTask("Couldn’t read the Cashew CSV.") {
        val ledger = requireNotNull(_data.value)
        _cashewPreview.value = withContext(Dispatchers.IO) {
            requireNotNull(resolver.openInputStream(uri)).bufferedReader().use {
                CashewCsv.preview(it, ledger)
            }
        }
    }

    fun cancelImport() { _cashewPreview.value = null }

    fun importCashew() = runTask("Import failed. No changes were saved.") {
        val batch = requireNotNull(_cashewPreview.value)
        _data.value = store.importCashew(batch)
        cancelImport()
        notices.send("Imported ${batch.entries.size} records from Cashew")
    }

    fun restore() = runTask("Restore failed. Your existing data is intact.") {
        _data.value = store.restore(requireNotNull(_restorePreview.value))
        cancelRestore()
        notices.send("Backup restored")
    }
}
