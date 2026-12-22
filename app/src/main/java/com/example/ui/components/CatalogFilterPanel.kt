package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AnimeFilterOption
import com.example.ui.theme.AnimatedOverlay
import com.example.ui.theme.KuroMotion
import com.example.ui.theme.rememberReducedMotion

private data class FilterGroup(
    val label: String,
    val options: List<AnimeFilterOption>,
    val selected: String,
    val onSelect: (String) -> Unit,
    val tag: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogFilterPanel(
    categories: List<AnimeFilterOption>,
    genres: List<AnimeFilterOption>,
    statuses: List<AnimeFilterOption>,
    sorts: List<AnimeFilterOption>,
    selectedCategory: String,
    selectedGenre: String,
    selectedStatus: String,
    selectedSort: String,
    onCategoryChange: (String) -> Unit,
    onGenreChange: (String) -> Unit,
    onStatusChange: (String) -> Unit,
    onSortChange: (String) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val groups = listOf(
        FilterGroup("Category", categories, selectedCategory, onCategoryChange, "category"),
        FilterGroup("Genre", genres, selectedGenre, onGenreChange, "genre"),
        FilterGroup("Status", statuses, selectedStatus, onStatusChange, "status"),
        FilterGroup("Sort", sorts, selectedSort, onSortChange, "sort"),
    ).filter { it.options.isNotEmpty() }
    if (groups.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val activeCount = listOf(selectedCategory, selectedGenre, selectedStatus, selectedSort)
        .count { it.isNotBlank() }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(KuroMotion.DurationMs),
        label = "filter_chevron",
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = expanded || activeCount > 0,
                onClick = { expanded = !expanded },
                label = { Text(if (activeCount > 0) "Filters ($activeCount)" else "Filters") },
                leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null) },
                trailingIcon = {
                    Icon(
                        Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.rotate(chevronRotation),
                    )
                },
                modifier = Modifier.testTag("catalog_filters_toggle"),
            )
            if (activeCount > 0) {
                TextButton(
                    onClick = onClearFilters,
                    modifier = Modifier.testTag("catalog_filters_clear"),
                ) {
                    Text("Clear")
                }
            }
        }
        AnimatedOverlay(visible = expanded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { group ->
                    FilterDropdown(group = group, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDropdown(group: FilterGroup, modifier: Modifier = Modifier) {
    var dropdownExpanded by remember { mutableStateOf(false) }
    val currentLabel = group.options.firstOrNull { it.value == group.selected }?.label ?: "All"

    ExposedDropdownMenuBox(
        expanded = dropdownExpanded,
        onExpandedChange = { dropdownExpanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = currentLabel,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(group.label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
                .testTag("catalog_filter_${group.tag}"),
        )
        ExposedDropdownMenu(
            expanded = dropdownExpanded,
            onDismissRequest = { dropdownExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("All") },
                onClick = {
                    group.onSelect("")
                    dropdownExpanded = false
                },
            )
            group.options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = {
                        group.onSelect(option.value)
                        dropdownExpanded = false
                    },
                )
            }
        }
    }
}

@Composable
fun TvCatalogFilterPanel(
    categories: List<AnimeFilterOption>,
    genres: List<AnimeFilterOption>,
    statuses: List<AnimeFilterOption>,
    sorts: List<AnimeFilterOption>,
    selectedCategory: String,
    selectedGenre: String,
    selectedStatus: String,
    selectedSort: String,
    onCategoryChange: (String) -> Unit,
    onGenreChange: (String) -> Unit,
    onStatusChange: (String) -> Unit,
    onSortChange: (String) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val groups = listOf(
        FilterGroup("Category", categories, selectedCategory, onCategoryChange, "category"),
        FilterGroup("Genre", genres, selectedGenre, onGenreChange, "genre"),
        FilterGroup("Status", statuses, selectedStatus, onStatusChange, "status"),
        FilterGroup("Sort", sorts, selectedSort, onSortChange, "sort"),
    ).filter { it.options.isNotEmpty() }
    if (groups.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val activeCount = listOf(selectedCategory, selectedGenre, selectedStatus, selectedSort)
        .count { it.isNotBlank() }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            com.example.ui.tv.TvActionSurface(
                label = if (activeCount > 0) "Filters ($activeCount)" else "Filters",
                icon = Icons.Filled.FilterList,
                onClick = { expanded = !expanded },
                modifier = Modifier.testTag("tv_catalog_filters_toggle"),
            )
            if (activeCount > 0) {
                com.example.ui.tv.TvActionSurface(
                    label = "Clear",
                    icon = Icons.Filled.FilterList,
                    onClick = onClearFilters,
                    modifier = Modifier.testTag("tv_catalog_filters_clear"),
                )
            }
        }
        // Instant exit keeps collapsed TvPillButtons from holding D-pad focus.
        val reducedMotion = rememberReducedMotion()
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(if (reducedMotion) 0 else KuroMotion.DurationMs)),
            exit = fadeOut(tween(0)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                groups.forEach { group ->
                    TvFilterGroup(group = group)
                }
            }
        }
    }
}

@Composable
private fun TvFilterGroup(group: FilterGroup) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = group.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.example.ui.tv.TvPillButton(
                label = "All",
                selected = group.selected.isBlank(),
                onClick = { group.onSelect("") },
                modifier = Modifier.testTag("tv_catalog_filter_${group.tag}_all"),
            )
            group.options.take(20).forEach { option ->
                com.example.ui.tv.TvPillButton(
                    label = option.label,
                    selected = group.selected == option.value,
                    onClick = { group.onSelect(option.value) },
                    modifier = Modifier.testTag("tv_catalog_filter_${group.tag}_${option.value}"),
                )
            }
        }
    }
}
