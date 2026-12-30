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
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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
                MaterialTheme(
                    colorScheme = if (dark) FinoraDark else FinoraLight,
                    typography = FinoraTypography
                ) {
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

private enum class ActivityOrigin(val tab: Tab) {
    HOME(Tab.HOME), BUDGETS(Tab.BUDGETS), ACCOUNTS(Tab.ACCOUNTS), CARDS(Tab.ACCOUNTS), INVESTMENTS(Tab.ACCOUNTS)
}

enum class Editor {
    ENTRY, BUDGET, BUDGET_MANAGER, ACCOUNT, CARD, PAY_CARD, INVESTMENT, INVESTMENT_TRANSFER, SCHEDULE, CATEGORY,
    SETTINGS, ARCHIVED_ACCOUNTS
}

@Composable
private fun Finora(model: TrackerModel) {
    val preferences = LocalPreferences.current
    val appName = stringResource(R.string.app_name)
    val ledger by model.data.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val editStatus by model.editStatus.collectAsStateWithLifecycle()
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
    LaunchedEffect(today, ledger?.schedules) {
        if (ledger?.schedules?.any { it.nextDate <= today } == true) {
            model.busy.first { !it }
            model.collectDue(today)
        }
    }
    val currentMonth = YearMonth.from(today)
    val pager = rememberPagerState(initialPage = currentMonth.pageIndex()) { LAST_MONTH.pageIndex() + 1 }
    var lastCurrentPage by rememberSaveable { mutableIntStateOf(currentMonth.pageIndex()) }
    val scope = rememberCoroutineScope()
    val screenState = rememberSaveableStateHolder()
    var managingCards by rememberSaveable { mutableStateOf(false) }
    var managingInvestments by rememberSaveable { mutableStateOf(false) }
    var managingRecurring by rememberSaveable { mutableStateOf(false) }
    var managingCategories by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable { mutableStateOf<Editor?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var origin by rememberSaveable { mutableStateOf<ActivityOrigin?>(null) }
    var archiveReturnTab by rememberSaveable { mutableStateOf<Tab?>(null) }
    val activityFilter = rememberSaveable(saver = HistoryFilter.Saver) { HistoryFilter() }
    val linkedFilter = rememberSaveable(saver = HistoryFilter.Saver) { HistoryFilter() }
    val archivedAccountFilter = rememberSaveable(saver = HistoryFilter.Saver) { HistoryFilter() }
    LaunchedEffect(ledger?.accounts, ledger?.categories) {
        ledger?.let {
            activityFilter.reconcile(it)
            linkedFilter.reconcile(it)
            archivedAccountFilter.reconcile(it)
        }
    }
    fun leaveActivity() {
        archiveReturnTab?.let { previous ->
            tab = previous
            archiveReturnTab = null
            editor = Editor.ARCHIVED_ACCOUNTS
            return
        }
        managingCards = origin == ActivityOrigin.CARDS
        managingInvestments = origin == ActivityOrigin.INVESTMENTS
        tab = origin?.tab ?: Tab.HOME
        origin = null
    }
    BackHandler((tab != Tab.HOME || managingRecurring) && editor == null) {
        when {
            managingRecurring -> managingRecurring = false
            managingInvestments -> managingInvestments = false
            managingCards -> managingCards = false
            managingCategories -> managingCategories = false
            tab == Tab.HISTORY -> leaveActivity()
            else -> tab = Tab.HOME
        }
    }
    fun open(kind: Editor, id: String? = null) {
        if (busy || editStatus != EditStatus.IDLE) return
        editingId = id
        editor = kind
    }
    fun close() {
        if (model.editStatus.value == EditStatus.IDLE) editor = null
    }

    val archiveOpen = editor == Editor.ARCHIVED_ACCOUNTS
    val settingsOpen = editor == Editor.SETTINGS || archiveOpen
    fun backFromSettings() {
        if (model.editStatus.value != EditStatus.IDLE) return
        editor = if (editor == Editor.ARCHIVED_ACCOUNTS) Editor.SETTINGS else null
    }
    LaunchedEffect(editStatus) {
        if (editStatus == EditStatus.SAVED) {
            if (!settingsOpen) editor = null
            model.acknowledgeEdit()
        }
    }

    val pagerVisible = ledger != null && tab != Tab.ACCOUNTS && !settingsOpen
    LaunchedEffect(currentMonth, pagerVisible) {
        if (!pagerVisible) return@LaunchedEffect
        val current = currentMonth.pageIndex()
        val target = pageAfterMonthChange(pager.currentPage, lastCurrentPage, current)
        if (target != pager.currentPage) pager.scrollToPage(target)
        lastCurrentPage = current
    }
    BackHandler(settingsOpen) { backFromSettings() }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (managingRecurring) ManagementHeader("Recurring", "Add", { managingRecurring = false }) {
                open(Editor.SCHEDULE)
            }
            else if (managingInvestments) ManagementHeader("Manage investments", "Add", { managingInvestments = false }) {
                open(Editor.INVESTMENT)
            }
            else if (managingCards) ManagementHeader("Manage cards", "Add card", { managingCards = false }) {
                open(Editor.CARD)
            }
            else if (managingCategories) ManagementHeader(
                "Categories", "Add category", { managingCategories = false }
            ) { open(Editor.CATEGORY) }
            else if (settingsOpen) SettingsHeader(if (archiveOpen) "Archived accounts" else "Settings", ::backFromSettings)
            else Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 10.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (tab == Tab.HISTORY && (origin != null || archiveReturnTab != null)) {
                    IconButton(onClick = ::leaveActivity) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                } else if (tab == Tab.HOME) {
                    Surface(shape = MaterialTheme.shapes.medium) {
                        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                            Image(painterResource(R.drawable.finora_background), null, Modifier.fillMaxSize())
                            Image(painterResource(R.drawable.finora_mark), null, Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.width(9.dp))
                }
                Text(
                    if (tab == Tab.HOME) appName else tab.title,
                    Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.Bold
                )
                if (tab == Tab.HOME || (tab == Tab.HISTORY && archiveReturnTab == null)) {
                    val count = ledger?.pendingRecurring?.size ?: 0
                    if (tab == Tab.HISTORY && origin == null && LocalDensity.current.fontScale <= 1.2f) {
                        TextButton(onClick = { managingRecurring = true }, enabled = ledger != null && !busy) {
                            Text(if (count == 0) "Recurring" else "Recurring ($count)")
                        }
                    } else {
                        IconButton(onClick = { managingRecurring = true }, enabled = ledger != null && !busy) {
                            BadgedBox(badge = { if (count > 0) Badge { Text(count.toString()) } }) {
                                Icon(Icons.Rounded.Repeat, "Recurring transactions, $count pending", tint = DetailAccent)
                            }
                        }
                    }
                }
                if (archiveReturnTab == null) {
                    IconButton(onClick = { open(Editor.SETTINGS) }) {
                        Icon(Icons.Rounded.Settings, "Settings", tint = DetailAccent)
                    }
                }
            }
        },
        bottomBar = {
            if (!settingsOpen && !managingCards && !managingCategories && !managingInvestments && !managingRecurring) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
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
                            if (page != Tab.HISTORY) {
                                origin = null
                                archiveReturnTab = null
                            }
                            tab = page
                        },
                        icon = { Icon(page.icon, null) },
                        label = {
                            val width = LocalWindowInfo.current.containerSize.width
                            val size = with(LocalDensity.current) {
                                val cell = (width.toDp() - 56.dp) / Tab.entries.size
                                minOf(11.sp.toDp(), ((cell - 8.dp) / 5f).coerceAtLeast(9.dp)).toSp()
                            }
                            Text(page.title, fontSize = size, lineHeight = size * 1.25f, maxLines = 1)
                        }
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
            linkedFilter.reset(selectedCategory = category)
            origin = if (tab == Tab.BUDGETS) ActivityOrigin.BUDGETS else ActivityOrigin.HOME
            tab = Tab.HISTORY
        }
        val editEntry = { id: String -> open(Editor.ENTRY, id) }
        val editBudget = { id: String? -> open(Editor.BUDGET, id) }
        val contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
        val spacing = Arrangement.spacedBy(14.dp)
        val content = Modifier.fillMaxSize().padding(padding)
        fun showAccountHistory(id: String) {
            linkedFilter.reset(selectedAccount = id)
            origin = when {
                managingCards -> ActivityOrigin.CARDS
                managingInvestments -> ActivityOrigin.INVESTMENTS
                else -> ActivityOrigin.ACCOUNTS
            }
            managingInvestments = false
            managingCards = false
            tab = Tab.HISTORY
            close()
        }
        if (managingRecurring) {
            RecurringScreen(data, content, ::open, model::edit)
        } else if (managingInvestments) {
            screenState.SaveableStateProvider("investments") {
                ManageInvestmentsScreen(data, balances, content, ::open, ::showAccountHistory, model::edit)
            }
        } else if (managingCards) {
            screenState.SaveableStateProvider("cards") {
                ManageCardsScreen(data, balances, today, content, ::open, ::showAccountHistory, model::edit)
            }
        } else if (managingCategories) {
            ManageCategoriesScreen(data, content) { open(Editor.CATEGORY, it) }
        } else if (!settingsOpen && tab == Tab.ACCOUNTS) {
            LazyColumn(content, contentPadding = contentPadding, verticalArrangement = spacing) {
                accounts(
                    data, balances, today, { managingCards = true }, { managingInvestments = true },
                    { managingCategories = true }, ::open
                )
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
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = contentPadding,
                        verticalArrangement = if (tab == Tab.HISTORY) Arrangement.spacedBy(6.dp) else spacing
                    ) {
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
                            Tab.HISTORY -> {
                                val filter = when {
                                    archiveReturnTab != null -> archivedAccountFilter
                                    origin != null -> linkedFilter
                                    else -> activityFilter
                                }
                                history(data, summary, filter, editEntry)
                            }
                            Tab.BUDGETS -> budgets(data, summary, budgetProgress, editBudget, { open(Editor.BUDGET_MANAGER) }, ::showHistory)
                            Tab.ACCOUNTS -> Unit
                        }
                    }
                }
            }
        }

        val save: SaveChange = model::edit
        val selectedMonth = if (tab == Tab.ACCOUNTS) currentMonth else FIRST_MONTH.plusMonths(pager.currentPage.toLong())
        when (editor) {
            Editor.INVESTMENT -> InvestmentDetails(data, data.accountsById[editingId], ::close, save)
            Editor.INVESTMENT_TRANSFER -> data.accountsById[editingId]?.let {
                InvestmentEditor(data, it, null, today, ::close, save, ::showAccountHistory)
            }
            Editor.SCHEDULE -> {
                val schedule = data.schedules.find { it.id == editingId }
                EntryEditor(data, schedule?.occurrence(), today, ::close, save, schedule = schedule, startRepeating = true)
            }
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
            Editor.SETTINGS -> screenState.SaveableStateProvider("settings") {
                SettingsScreen(
                    padding = padding,
                    data = data,
                    onChange = model::updatePreferences,
                    onImport = {
                        importCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
                    },
                    onBackup = { backup.launch("$appName-$today.json") },
                    onRestore = { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    openArchive = { open(Editor.ARCHIVED_ACCOUNTS) }
                )
            }
            Editor.ARCHIVED_ACCOUNTS -> screenState.SaveableStateProvider("archivedAccounts") {
                ArchivedAccountsScreen(
                    modifier = content,
                    accounts = data.archivedStandardAccounts,
                    restoreAccount = { save(LedgerChange.RestoreAccount(it)) },
                    showAccountHistory = { id ->
                        archivedAccountFilter.reset(selectedAccount = id)
                        archiveReturnTab = tab
                        tab = Tab.HISTORY
                        close()
                    }
                )
            }
            null -> Unit
        }
        when (editStatus) {
            EditStatus.SAVING -> Dialog(onDismissRequest = {}) { CircularProgressIndicator() }
            EditStatus.FAILED -> AlertDialog(
                onDismissRequest = model::acknowledgeEdit,
                title = { Text("Couldn’t save changes") },
                text = { Text("No changes were saved. Please try again.") },
                confirmButton = { TextButton(onClick = model::acknowledgeEdit) { Text("OK") } }
            )
            else -> Unit
        }
        cashew?.let { batch ->
            CashewPreview(batch, busy, model::cancelImport, model::importCashew)
        }
        preview?.let { file ->
            Confirm(
                "Replace current data?",
                "Transactions in backup   ${file.entries.size}\nAccounts in backup   ${file.accounts.size - file.investments.size}\n" +
                    "Investments in backup   ${file.investments.size}\nRecurring schedules   ${file.schedules.size}\n\nRestoring replaces all current accounts, investments, transactions, schedules, categories and budgets.",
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
