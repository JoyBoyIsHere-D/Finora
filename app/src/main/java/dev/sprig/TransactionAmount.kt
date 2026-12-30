package dev.sprig

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun TransactionAmount(
    amount: String,
    openInitially: Boolean,
    label: String = "Amount",
    onApply: (String) -> Unit
) {
    val prefs = LocalPreferences.current
    val focus = LocalFocusManager.current
    var open by rememberSaveable { mutableStateOf(openInitially) }
    var applied by rememberSaveable { mutableStateOf(amount) }
    OutlinedButton(
        onClick = {
            focus.clearFocus()
            open = true
        },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 12.sp, color = Muted)
            val value = parseAmount(amount) ?: 0L
            Text(
                money(value, prefs.indianGrouping, prefs.alwaysShowPaise),
                fontSize = 23.sp, color = MaterialTheme.colorScheme.onSurface
            )
        }
        Icon(Icons.Rounded.Calculate, "Open calculator")
    }
    if (open) {
        AmountKeypad(applied, dismiss = { open = false }) { expression, paise ->
            applied = expression
            onApply(editableAmount(paise))
            open = false
        }
    }
}

@Composable
private fun AmountKeypad(initial: String, dismiss: () -> Unit, apply: (String, Long) -> Unit) {
    val prefs = LocalPreferences.current
    var expression by rememberSaveable { mutableStateOf(initial) }
    var replace by rememberSaveable { mutableStateOf(initial.isNotEmpty()) }
    val calculation = remember(expression) { calculateAmount(expression) }
    val result = calculation.paise?.let { money(it, prefs.indianGrouping, true) }
        ?: if (expression.isEmpty()) "₹0" else "—"
    Sheet("Enter amount", dismiss) {
        val scroll = rememberScrollState()
        LaunchedEffect(expression, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Text(
                expression.map { if (it in OPERATORS) " $it " else it.toString() }.joinToString(""),
                modifier = Modifier.horizontalScroll(scroll),
                maxLines = 1, fontSize = 18.sp, color = Muted
            )
            Text(result, fontWeight = FontWeight.SemiBold, fontSize = if (result.length > 13) 24.sp else 32.sp)
            val warning = calculation.error ?: if (expression.length == MAX_EXPRESSION_LENGTH) "Input limit reached" else null
            Text(warning ?: " ", color = if (calculation.paise == null) Coral else Muted, fontSize = 13.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in listOf("123÷", "456×", "789−", ".0⌫+")) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (key in row) {
                        AmountKey(key, Modifier.weight(1f), clear = {
                            expression = ""
                            replace = false
                        }) {
                            val base = if (replace && key !in OPERATORS && key != '⌫') "" else expression
                            expression = if (key == '⌫') base.dropLast(1) else appendAmountKey(base, key)
                            replace = false
                        }
                    }
                }
            }
        }
        Button(
            onClick = { apply(expression, requireNotNull(calculation.paise)) },
            enabled = calculation.canApply,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) { Text("Set amount", fontSize = 16.sp) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AmountKey(key: Char, modifier: Modifier, clear: () -> Unit, press: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val operator = key in OPERATORS
    val label = when (key) {
        '⌫' -> "Backspace"
        '÷' -> "Divide"
        '×' -> "Multiply"
        '−' -> "Subtract"
        '+' -> "Add"
        '.' -> "Decimal point"
        else -> key.toString()
    }
    val shape = MaterialTheme.shapes.large
    Surface(
        color = if (operator) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (operator) colors.onPrimaryContainer else colors.onSurface,
        shape = shape,
        modifier = modifier.heightIn(min = 56.dp).clip(shape)
            .semantics { contentDescription = label }
            .combinedClickable(
                role = Role.Button, onClick = press,
                onLongClick = if (key == '⌫') clear else null,
                onLongClickLabel = if (key == '⌫') "Clear amount" else null
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (key == '⌫') Icon(Icons.AutoMirrored.Rounded.Backspace, null)
            else Text(key.toString(), fontSize = if (operator) 28.sp else 23.sp)
        }
    }
}
