package dev.sprig

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class DateStyle(shortPattern: String, fullPattern: String) {
    WRITTEN("d MMM", "EEE, d MMM yyyy"),
    DAY_FIRST("dd/MM", "dd/MM/yyyy"),
    MONTH_FIRST("MM/dd", "MM/dd/yyyy"),
    ISO("MM-dd", "yyyy-MM-dd");

    private val shortFormat = DateTimeFormatter.ofPattern(shortPattern)
    private val fullFormat = DateTimeFormatter.ofPattern(fullPattern)

    fun format(date: LocalDate, short: Boolean = false): String =
        date.format(if (short) shortFormat else fullFormat)
}

@Serializable
data class Preferences(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val hideAmounts: Boolean = false,
    val showBudget: Boolean = true,
    val showBreakdown: Boolean = true,
    val recentCount: Int = 4,
    val defaultAccount: String? = null,
    val defaultKind: Kind = Kind.EXPENSE,
    val focusAmount: Boolean = false,
    val indianGrouping: Boolean = false,
    val alwaysShowPaise: Boolean = false,
    val dateStyle: DateStyle = DateStyle.WRITTEN
) {
    fun startingAccount(data: Ledger): String =
        data.accountsById[defaultAccount]?.takeIf { it.isStandard && !it.archived }?.id
            ?: data.entries.firstOrNull { entry ->
                !entry.pending && data.accountsById[entry.account]?.let { it.isStandard && !it.archived } == true
            }?.account
            ?: data.activeStandardAccounts.firstOrNull()?.id.orEmpty()
}

val LocalPreferences = compositionLocalOf { Preferences() }

@Composable
fun displayMoney(paise: Long): String {
    val preferences = LocalPreferences.current
    if (preferences.hideAmounts) return "₹••••"
    return money(paise, preferences.indianGrouping, preferences.alwaysShowPaise)
}
