package dev.sprig

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

@Composable
fun SettingsHeader(title: String, back: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SettingsScreen(
    padding: PaddingValues,
    data: Ledger,
    onChange: (Preferences) -> Unit,
    onImport: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    openArchive: () -> Unit
) {
    val prefs = LocalPreferences.current
    val accounts = data.activeStandardAccounts
    val archived = data.archivedStandardAccounts
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Group("Appearance") {
                Row(
                    Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        ThemeTile(mode, prefs.theme == mode) { onChange(prefs.copy(theme = mode)) }
                    }
                }
                Toggle(Icons.Rounded.VisibilityOff, "Hide amounts", prefs.hideAmounts, "Show amounts only when editing") {
                    onChange(prefs.copy(hideAmounts = it))
                }
            }
        }
        item {
            Group("Home screen") {
                Toggle(Icons.Rounded.AccountBalanceWallet, "Budgets", prefs.showBudget) {
                    onChange(prefs.copy(showBudget = it))
                }
                Toggle(Icons.Rounded.DonutLarge, "Spending by category", prefs.showBreakdown) {
                    onChange(prefs.copy(showBreakdown = it))
                }
                Choice(
                    Icons.Rounded.History, "Recent activity", prefs.recentCount,
                    listOf(2, 4, 6, 10).map { it to "$it transactions" }
                ) { onChange(prefs.copy(recentCount = it)) }
            }
        }
        item {
            Group("New transactions") {
                Choice(
                    Icons.Rounded.AccountBalance, "Default account",
                    prefs.defaultAccount?.takeIf { id -> accounts.any { it.id == id } },
                    listOf(null to "Most recent account") + accounts.map { it.id to it.name }
                ) { onChange(prefs.copy(defaultAccount = it)) }
                Choice(
                    Icons.Rounded.SwapVert, "Transaction type", prefs.defaultKind,
                    Kind.entries.map { it to it.label }
                ) { onChange(prefs.copy(defaultKind = it)) }
                Toggle(Icons.Rounded.Dialpad, "Open keypad", prefs.focusAmount, "Start in the amount field") {
                    onChange(prefs.copy(focusAmount = it))
                }
            }
        }
        item {
            Group("Accounts") {
                Action(
                    Icons.Rounded.Archive, "Archived accounts",
                    if (archived.size == 1) "1 account" else "${archived.size} accounts",
                    openArchive
                )
            }
        }
        item {
            Group("Numbers and dates") {
                Choice(
                    Icons.Rounded.CurrencyRupee, "Digit grouping", prefs.indianGrouping,
                    listOf(false to "₹123,456.78", true to "₹1,23,456.78")
                ) { onChange(prefs.copy(indianGrouping = it)) }
                Toggle(Icons.Rounded.Paid, "Always show paise", prefs.alwaysShowPaise, "Display ₹100 as ₹100.00") {
                    onChange(prefs.copy(alwaysShowPaise = it))
                }
                Choice(
                    Icons.Rounded.DateRange, "Date format", prefs.dateStyle,
                    DateStyle.entries.map { it to it.format(LocalDate.of(2026, 12, 26)) }
                ) { onChange(prefs.copy(dateStyle = it)) }
            }
        }
        item {
            Group("Import and backup") {
                Action(Icons.Rounded.TableChart, "Import from Cashew", "Choose a transaction CSV", onImport)
                Action(Icons.Rounded.FileUpload, "Save backup", "Export financial records as JSON", onBackup)
                Action(Icons.Rounded.FileDownload, "Restore backup", "Choose a Finora backup", onRestore)
            }
            Text(
                "Backups contain your financial records in plain text. Store them somewhere private.",
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                color = Muted, style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
fun ArchivedAccountsScreen(
    modifier: Modifier,
    accounts: List<Account>,
    restoreAccount: (String) -> Unit,
    showAccountHistory: (String) -> Unit
) {
    if (accounts.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("No archived accounts", color = Muted)
        }
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)) {
        items(accounts, key = { it.id }) { account ->
            LabelAndValue(label = {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(account.name, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { showAccountHistory(account.id) }, contentPadding = PaddingValues(0.dp)) {
                        Text("View transactions")
                    }
                }
            }) {
                OutlinedButton(onClick = { restoreAccount(account.id) }) { Text("Restore") }
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface).padding(vertical = 8.dp)
    ) {
        Text(
            title, Modifier.padding(start = 18.dp, top = 8.dp, bottom = 5.dp),
            color = DetailAccent, fontWeight = FontWeight.SemiBold, fontSize = 15.sp
        )
        content()
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    modifier: Modifier,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = Muted)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        trailing()
    }
}

@Composable
private fun Toggle(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit
) {
    SettingRow(icon, title, subtitle, Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange)) {
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Action(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    SettingRow(icon, title, subtitle, Modifier.clickable(onClick = onClick)) {
        Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
    }
}

@Composable
private fun <T> Choice(
    icon: ImageVector,
    title: String,
    selected: T,
    options: List<Pair<T, String>>,
    change: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Action(icon, title, options.first { it.first == selected }.second) { expanded = true }
    if (expanded) {
        Sheet(title, { expanded = false }) {
            Column(Modifier.selectableGroup()) {
                options.forEach { (value, label) ->
                    val checked = value == selected
                    Row(
                        Modifier.fillMaxWidth().selectable(checked, role = Role.RadioButton) {
                            change(value)
                            expanded = false
                        }.padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(checked, onClick = null)
                        Text(label)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ThemeTile(mode: ThemeMode, selected: Boolean, select: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).clip(shape)
            .background(if (selected) colors.secondaryContainer else colors.surfaceContainerHigh)
            .border(2.dp, if (selected) colors.primary else Color.Transparent, shape)
            .selectable(selected, role = Role.RadioButton, onClick = select).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(11.dp))) {
            when (mode) {
                ThemeMode.LIGHT -> drawHills(false)
                ThemeMode.DARK -> drawHills(true)
                ThemeMode.SYSTEM -> {
                    clipRect(right = size.width / 2) { drawHills(false) }
                    clipRect(left = size.width / 2) { drawHills(true) }
                }
            }
        }
        Text(
            mode.label, Modifier.padding(bottom = 2.dp),
            color = if (selected) colors.onSecondaryContainer else colors.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

private fun DrawScope.drawHills(dark: Boolean) {
    val w = size.width
    val h = size.height
    val sky = if (dark) NightSky else Color(0xFFC5EBDC)
    drawRect(sky)
    val x = if (dark) .74f else .26f
    drawCircle(if (dark) Moonlight else Color(0xFFFFD275), h * .15f, Offset(w * x, h * .31f))
    if (dark) {
        drawCircle(sky, h * .14f, Offset(w * x + h * .065f, h * .25f))
        drawCircle(Color.White, 1.dp.toPx(), Offset(w * .56f, h * .21f))
        drawCircle(Color.White, 1.dp.toPx(), Offset(w * .88f, h * .48f))
    }
    val far = Path().apply {
        moveTo(0f, h * .66f)
        cubicTo(w * .36f, h * .29f, w * .58f, h * .88f, w, h * .53f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(far, if (dark) DistantHills else Color(0xFF75B899))
    val near = Path().apply {
        moveTo(0f, h * .90f)
        cubicTo(w * .36f, h * .95f, w * .6f, h * .47f, w, h * .76f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(near, if (dark) NearHills else Color(0xFF278569))
}
