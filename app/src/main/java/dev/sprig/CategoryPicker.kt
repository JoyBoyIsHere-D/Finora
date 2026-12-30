package dev.sprig

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun CategoryPicker(
    selected: String,
    categories: List<Category>,
    modifier: Modifier = Modifier,
    label: String = "Category",
    extraOption: Pair<String, String>? = null,
    current: Category? = null,
    onSelect: (String) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    // Keep an existing entry readable after its category is restricted to a different kind.
    val category = categories.find { it.id == selected } ?: current?.takeIf { it.id == selected }
    PickerButton(
        label = label,
        value = category?.name ?: extraOption?.takeIf { it.first == selected }?.second ?: "Choose",
        enabled = categories.isNotEmpty() || extraOption != null,
        modifier = modifier,
        badge = category?.badge(),
        onClick = { open = true }
    )
    if (!open) return

    var query by rememberSaveable { mutableStateOf("") }
    val results = categories.filter { it.name.contains(query.trim(), ignoreCase = true) }
    fun select(id: String) {
        onSelect(id)
        open = false
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Choose category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (categories.isNotEmpty()) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Search categories") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        singleLine = true
                    )
                }
                if (extraOption != null && query.isBlank()) {
                    FilterChip(
                        selected = selected == extraOption.first,
                        onClick = { select(extraOption.first) },
                        label = { Text(extraOption.second) }
                    )
                }
                if (results.isNotEmpty()) {
                    val density = LocalDensity.current
                    val cellWidth = 84.dp * density.fontScale.coerceAtLeast(1f)
                    val cellPixels = with(density) { cellWidth.roundToPx() }
                    val measurer = rememberTextMeasurer()
                    val labelStyle = MaterialTheme.typography.labelLarge
                    val boldLabel = labelStyle.copy(fontWeight = FontWeight.Bold)
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(cellWidth),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(
                            results,
                            key = { it.id },
                            span = { item ->
                                // Reserve room for the selected weight so selection keeps the grid stable.
                                val width = measurer.measure(item.name, boldLabel, softWrap = false).size.width
                                GridItemSpan(if (width > cellPixels) minOf(2, maxLineSpan) else 1)
                            }
                        ) { item ->
                            val isSelected = selected == item.id
                            val colors = MaterialTheme.colorScheme
                            Column(
                                Modifier.selectable(isSelected, role = Role.RadioButton) { select(item.id) }
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CategoryChoiceIcon(item.badge(), selected = isSelected, diameter = 54.dp)
                                Text(
                                    item.name,
                                    color = if (isSelected) colors.primary else colors.onSurface,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    style = labelStyle,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else if (query.isNotBlank()) {
                    Text("No matching categories", color = Muted)
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}
