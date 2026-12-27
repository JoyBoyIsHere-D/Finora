package dev.sprig

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun CategoryPicker(
    selected: String,
    categories: List<Category>,
    modifier: Modifier = Modifier,
    label: String = "Category",
    extraOption: Pair<String, String>? = null,
    onSelect: (String) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val category = categories.find { it.id == selected }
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
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(84.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(results, key = { it.id }) { item ->
                            val isSelected = selected == item.id
                            val colors = MaterialTheme.colorScheme
                            Column(
                                Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) colors.secondaryContainer else colors.surface)
                                    .selectable(isSelected, role = Role.RadioButton) { select(item.id) }
                                    .defaultMinSize(minHeight = 90.dp)
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                BadgeIcon(item.badge())
                                Text(
                                    item.name,
                                    color = if (isSelected) colors.onSecondaryContainer else colors.onSurface,
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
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
