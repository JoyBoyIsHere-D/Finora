package dev.sprig

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {
    private val tracker by viewModels<TrackerModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val preferences by tracker.preferences.collectAsStateWithLifecycle()
            val dark = when (preferences.theme) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            // Material dialogs and sheets use the configuration for their own system bars.
            val configuration = LocalConfiguration.current
            val themedConfiguration = remember(configuration, dark) {
                Configuration(configuration).apply {
                    val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
                }
            }
            CompositionLocalProvider(
                LocalConfiguration provides themedConfiguration,
                LocalPreferences provides preferences
            ) {
                MaterialTheme(colorScheme = if (dark) FinoraDark else FinoraLight) {
                    Finora(tracker)
                }
            }
        }
    }
}

private enum class Tab(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    HISTORY("Activity", Icons.AutoMirrored.Rounded.ReceiptLong),
    BUDGETS("Budgets", Icons.Rounded.DonutLarge),
    ACCOUNTS("Accounts", Icons.Rounded.AccountBalanceWallet)
}

enum class Editor { ENTRY, BUDGET, BUDGET_MANAGER, ACCOUNT, CARD, PAY_CARD, CATEGORY, SETTINGS }

@Composable
private fun Finora(model: TrackerModel) {
    val preferences = LocalPreferences.current
    val appName = stringResource(R.string.app_name)
    val ledger by model.data.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val preview by model.restorePreview.collectAsStateWithLifecycle()
    val cashew by model.cashewPreview.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(model) { model.messages.collect { snackbar.showSnackbar(it) } }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(model::export)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::preview)
    }
    val importCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(model::previewCashew)
    }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }
    LaunchedEffect(today) {
        val midnight = today.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()
        delay((midnight.toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(1))
        today = LocalDate.now()
    }
    val currentMonth = YearMonth.from(today)
    val pager = rememberPagerState(initialPage = currentMonth.pageIndex()) { LAST_MONTH.pageIndex() + 1 }
    val scope = rememberCoroutineScope()
    var managingCards by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable { mutableStateOf<Editor?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val filter = rememberSaveable(saver = HistoryFilter.Saver) { HistoryFilter() }
    LaunchedEffect(ledger?.accounts, ledger?.categories) {
        ledger?.let(filter::reconcile)
    }
    BackHandler(tab != Tab.HOME && editor == null) {
        if (managingCards) managingCards = false else tab = Tab.HOME
    }
    fun open(kind: Editor, id: String? = null) {
        if (busy) return
        editingId = id
        editor = kind
    }
    fun close() { editor = null }

    val settingsOpen = editor == Editor.SETTINGS
    BackHandler(settingsOpen) { close() }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (managingCards) CardsHeader({ managingCards = false }, { open(Editor.CARD) })
            else if (settingsOpen) SettingsHeader(::close)
            else Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 10.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (tab == Tab.HOME) {
                    Icon(Icons.Rounded.Spa, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    if (tab == Tab.HOME) appName else tab.title,
                    Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { open(Editor.SETTINGS) }) {
                    Icon(Icons.Rounded.Settings, "Settings", tint = MaterialTheme.colorScheme.primary)
                }
            }
        },
        bottomBar = {
            if (!settingsOpen && !managingCards) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                Tab.entries.forEach { page ->
                    if (page == Tab.BUDGETS) {
                        FilledIconButton(
                            onClick = { open(Editor.ENTRY) },
                            enabled = ledger != null && !busy,
                            modifier = Modifier.size(56.dp),
                            shape = CircleShape
                        ) { Icon(Icons.Rounded.Add, "Add transaction", Modifier.size(30.dp)) }
                    }
                    NavigationBarItem(
                        selected = tab == page,
                        onClick = {
                            if (page == Tab.HISTORY) filter.reset()
                            tab = page
                        },
                        icon = { Icon(page.icon, null) },
                        label = { Text(page.title, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }
        }
    ) { padding ->
        val data = ledger
        if (data == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (busy) CircularProgressIndicator() else Button(model::load) { Text("Retry") }
            }
            return@Scaffold
        }
        val balances = remember(data) { data.balances() }
        fun showHistory(category: String?) {
            filter.reset(category)
            tab = Tab.HISTORY
        }
        val editEntry = { id: String -> open(Editor.ENTRY, id) }
        val editBudget = { id: String? -> open(Editor.BUDGET, id) }
        val contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
        val spacing = Arrangement.spacedBy(14.dp)
        val content = Modifier.fillMaxSize().padding(padding)
        fun showAccountHistory(id: String) {
            filter.reset(selectedAccount = id)
            managingCards = false
            tab = Tab.HISTORY
            close()
        }
        if (managingCards) {
            ManageCardsScreen(data, balances, today, content, ::open, ::showAccountHistory, model::edit)
        } else if (!settingsOpen && tab == Tab.ACCOUNTS) {
            LazyColumn(content, contentPadding = contentPadding, verticalArrangement = spacing) {
                accounts(data, balances, { managingCards = true }, ::open)
            }
        } else if (!settingsOpen) {
            HorizontalPager(pager, modifier = content, pageSpacing = 8.dp) { page ->
                val month = FIRST_MONTH.plusMonths(page.toLong())
                val summary = remember(data, month) { data.month(month) }
                key(tab) {
                    val spending = if (tab == Tab.HOME) {
                        remember(data, month, today) { data.spendingChart(month, today) }
                    } else null
                    val budgetProgress = if (tab == Tab.BUDGETS || (tab == Tab.HOME && preferences.showBudget)) {
                        remember(data, month, today) { data.budgetProgress(month, today) }
                    } else emptyList()
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = spacing) {
                        item {
                            MonthSelector(month, currentMonth) { target ->
                                scope.launch { pager.animateScrollToPage(target.pageIndex()) }
                            }
                        }
                        when (tab) {
                            Tab.HOME -> home(
                                data, summary, data.homeBalances(balances), preferences, spending, budgetProgress,
                                { open(Editor.ENTRY) }, editEntry, editBudget, { tab = Tab.BUDGETS }, ::showHistory
                            )
                            Tab.HISTORY -> history(data, summary, filter, editEntry)
                            Tab.BUDGETS -> budgets(data, summary, budgetProgress, editBudget, { open(Editor.BUDGET_MANAGER) }, ::showHistory)
                            Tab.ACCOUNTS -> Unit
                        }
                    }
                }
            }
        }

        val save: SaveChange = { change ->
            if (!busy) {
                model.edit(change)
                close()
            }
        }
        val selectedMonth = FIRST_MONTH.plusMonths(pager.currentPage.toLong())
        when (editor) {
            Editor.ENTRY -> EntryEditor(
                data, data.entries.find { it.id == editingId }, selectedMonth.defaultDate(today), ::close, save
            )
            Editor.PAY_CARD -> EntryEditor(data, null, today, ::close, save, paymentCard = editingId)
            Editor.ACCOUNT, Editor.CARD -> AccountEditor(
                data, data.accountsById[editingId], editor == Editor.CARD, ::close, save, ::showAccountHistory
            )
            Editor.CATEGORY -> CategoryEditor(data, data.categoriesById[editingId], ::close, save)
            Editor.BUDGET -> BudgetEditor(data, data.budgets.find { it.id == editingId }, selectedMonth, today, ::close, save)
            Editor.BUDGET_MANAGER -> BudgetManager(data.budgets, ::close) { editBudget(it) }
            Editor.SETTINGS -> SettingsScreen(
                padding = padding,
                accounts = data.standardAccounts,
                onChange = model::updatePreferences,
                onImport = {
                    importCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
                },
                onBackup = { backup.launch("$appName-$today.json") },
                onRestore = { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            )
            null -> Unit
        }
        cashew?.let { batch ->
            CashewPreview(batch, busy, model::cancelImport, model::importCashew)
        }
        preview?.let { file ->
            Confirm(
                "Replace current data?",
                "Transactions in backup   ${file.entries.size}\nAccounts in backup   ${file.accounts.size}\n\nRestoring replaces all current accounts, transactions, categories and budgets.",
                "Restore", model::cancelRestore, model::restore
            )
        }
    }
}

@Composable
private fun MonthSelector(month: YearMonth, currentMonth: YearMonth, change: (YearMonth) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, CircleShape),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { change(month.minusMonths(1)) }, enabled = month > FIRST_MONTH) {
            Icon(Icons.Rounded.ChevronLeft, "Previous month")
        }
        TextButton(onClick = { change(currentMonth) }) {
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), fontSize = 16.sp)
        }
        IconButton(onClick = { change(month.plusMonths(1)) }, enabled = month < LAST_MONTH) {
            Icon(Icons.Rounded.ChevronRight, "Next month")
        }
    }
}
