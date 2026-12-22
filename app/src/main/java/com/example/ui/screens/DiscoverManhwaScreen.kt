package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.model.AnimeFilterOption
import com.example.model.AnimeSource
import com.example.model.ManhwaItem
import com.example.model.MediaType
import com.example.model.WatchStatus
import com.example.ui.components.CatalogFilterPanel
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun DiscoverManhwaScreen(
    viewModel: KuroStreamViewModel,
    onOpenManhwa: (manhwaId: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val manhwaFeed by viewModel.manhwaFeed.collectAsStateWithLifecycle()
    val manhwaHasMore by viewModel.manhwaHasMore.collectAsStateWithLifecycle()
    val manhwaSections by viewModel.manhwaSections.collectAsStateWithLifecycle()
    val selectedManhwaCategory by viewModel.selectedManhwaCategory.collectAsStateWithLifecycle()
    val selectedManhwaSource by viewModel.selectedManhwaSource.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isOffline by viewModel.isEffectiveOffline.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()

    val bookmarkedIds = remember(watchlistState) {
        (watchlistState as? UiState.Success)?.data
            ?.filter { it.parsedMediaType == MediaType.MANHWA }
            ?.map { it.mediaId }
            ?.toSet() ?: emptySet()
    }

    var searchQuery by remember { mutableStateOf("") }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.AutoStories,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.size(8.dp))
                        Column {
                            Text(strings.manhwaLibrary, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                strings.manhwaSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (prefs.parentalControlEnabled) {
                            AssistChip(
                                onClick = {},
                                label = { Text(prefs.parsedMaxRating.name) },
                                leadingIcon = { Icon(Icons.Filled.Shield, null, Modifier.size(16.dp)) },
                            )
                        }
                        IconButton(
                            onClick = { viewModel.refreshManhwaFeed(searchQuery) },
                            modifier = Modifier.testTag("refresh_manhwa_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh manhwa catalog")
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search ${selectedManhwaSource.label}...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = {
                                    searchQuery = ""
                                    viewModel.refreshManhwaFeed()
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear manhwa search")
                                }
                                IconButton(onClick = { viewModel.refreshManhwaFeed(searchQuery) }) {
                                    Icon(Icons.Filled.Search, contentDescription = "Run manhwa search")
                                }
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.refreshManhwaFeed(searchQuery) }),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manhwa_search_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnimeSource.manhwaSources.forEach { source ->
                        FilterChip(
                            selected = selectedManhwaSource == source,
                            onClick = { viewModel.selectManhwaSource(source) },
                            label = { Text(source.label) },
                            modifier = Modifier.testTag("manhwa_source_chip_${source.name}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }

                CatalogFilterPanel(
                    categories = manhwaSections.map { AnimeFilterOption(it.second, it.first) },
                    genres = emptyList(),
                    statuses = emptyList(),
                    sorts = emptyList(),
                    selectedCategory = selectedManhwaCategory,
                    selectedGenre = "",
                    selectedStatus = "",
                    selectedSort = "",
                    onCategoryChange = { viewModel.selectManhwaCategory(it) },
                    onGenreChange = {},
                    onStatusChange = {},
                    onSortChange = {},
                    onClearFilters = viewModel::clearManhwaFilters,
                )
            }
        }

        when (val state = manhwaFeed) {
            is UiState.Loading -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }

            is UiState.Error -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(state.message, color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { viewModel.refreshManhwaFeed(searchQuery) }) {
                                Text(strings.retry)
                            }
                        }
                    }
                }
            }

            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (isOffline) {
                                    "Offline Mode active. Open the Offline tab to read your downloaded manhwa chapters."
                                } else {
                                    "No manhwas found for your current search or parental filter."
                                },
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                } else {
                    items(state.data, key = { it.id }) { manhwa ->
                        ManhwaCard(
                            manhwa = manhwa,
                            isSaved = manhwa.id in bookmarkedIds,
                            onClick = { onOpenManhwa(manhwa.id) },
                            onToggleBookmark = {
                                viewModel.addOrUpdateWatchlist(
                                    mediaId = manhwa.id,
                                    mediaType = MediaType.MANHWA,
                                    source = AnimeSource.fromManhwaId(manhwa.id).name,
                                    title = manhwa.title,
                                    coverUrl = manhwa.coverUrl,
                                    status = WatchStatus.READING,
                                    progress = 0L,
                                    totalCount = manhwa.latestChapter.toDoubleOrNull()?.toLong() ?: 0L,
                                    adultRated = manhwa.adultRated,
                                )
                            },
                        )
                    }
                    if (manhwaHasMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Button(
                                    onClick = { viewModel.loadMoreManhwa() },
                                    modifier = Modifier.testTag("manhwa_load_more"),
                                ) {
                                    Text("Load more")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManhwaCard(
    manhwa: ManhwaItem,
    isSaved: Boolean,
    onClick: () -> Unit,
    onToggleBookmark: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("manhwa_card_${manhwa.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(MaterialTheme.colorScheme.surface),
            ) {
                AsyncImage(
                    model = manhwa.coverUrl,
                    contentDescription = manhwa.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xCC0B0D12)),
                                startY = 180f,
                            )
                        )
                )
                if (manhwa.latestChapter.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = "Ch. ${manhwa.latestChapter}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp),
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = "Save manhwa",
                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = manhwa.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (manhwa.tags.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = manhwa.tags.take(2).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
