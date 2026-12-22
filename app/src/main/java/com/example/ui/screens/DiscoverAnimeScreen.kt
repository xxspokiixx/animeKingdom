package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AnimeItem
import com.example.model.AnimeSource
import com.example.model.MediaType
import com.example.model.WatchStatus
import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.remote.HttpClientProvider
import com.example.data.remote.hasXtreamCredentials
import com.example.data.remote.isXtreamVisible
import com.example.ui.components.CatalogFilterPanel
import com.example.ui.components.XtreamCredentialsDialog
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverAnimeScreen(
    viewModel: KuroStreamViewModel,
    onOpenAnime: (source: String, slug: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val selectedSource by viewModel.selectedAnimeSource.collectAsStateWithLifecycle()
    val animeFilters by viewModel.animeFilters.collectAsStateWithLifecycle()
    val selectedAnimeCategory by viewModel.selectedAnimeCategory.collectAsStateWithLifecycle()
    val selectedAnimeGenre by viewModel.selectedAnimeGenre.collectAsStateWithLifecycle()
    val selectedAnimeStatus by viewModel.selectedAnimeStatus.collectAsStateWithLifecycle()
    val selectedAnimeSort by viewModel.selectedAnimeSort.collectAsStateWithLifecycle()
    val animeHasMore by viewModel.animeHasMore.collectAsStateWithLifecycle()
    val animeFeed by viewModel.animeFeed.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val netStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val isOffline by viewModel.isEffectiveOffline.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val cloudflareUrl by viewModel.cloudflarePromptUrl.collectAsStateWithLifecycle()

    val bookmarkedIds = remember(watchlistState) {
        (watchlistState as? UiState.Success)?.data
            ?.filter { it.parsedMediaType == MediaType.ANIME }
            ?.map { "${it.source}:${it.mediaId}" }
            ?.toSet() ?: emptySet()
    }

    var searchQuery by remember { mutableStateOf("") }
    var activeVerifyUrl by remember { mutableStateOf<String?>(null) }
    var showXtreamDialog by remember { mutableStateOf(false) }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Hero Showcase Banner & Live Offline Toggle
        item(span = { GridItemSpan(maxLineSpan) }) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_showcase),
                        contentDescription = "KuroStream showcase banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xEE0B0D12),
                                        Color(0x990B0D12),
                                        Color(0x330B0D12),
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AssistChip(
                                onClick = {},
                                label = {
                                    Text(
                                        if (isOffline) strings.offlineDataSaver else netStatus.label,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (isOffline) Icons.Filled.CloudOff else Icons.Filled.Wifi,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                    labelColor = if (isOffline) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                                ),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    strings.offlineMode,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Spacer(Modifier.width(6.dp))
                                Switch(
                                    checked = prefs.offlineModeEnabled,
                                    onCheckedChange = { viewModel.toggleOfflineMode(it) },
                                    modifier = Modifier.testTag("quick_offline_switch"),
                                )
                            }
                        }

                        Column {
                            Text(
                                text = strings.heroTitle,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "${strings.heroSubtitle} ${prefs.playbackSpeed}x",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Source Switcher & Search Bar
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            AnimeSource.ANIMEFLV,
                            AnimeSource.TIOANIME,
                            AnimeSource.JKANIME,
                        ).let { if (isXtreamVisible(context)) it + AnimeSource.EXPERIMENTAL else it }
                            .forEach { source ->
                            FilterChip(
                                selected = selectedSource == source,
                                onClick = {
                                    if (source == AnimeSource.EXPERIMENTAL && !hasXtreamCredentials(context)) {
                                        showXtreamDialog = true
                                    } else {
                                        viewModel.selectAnimeSource(source)
                                    }
                                },
                                label = { Text(source.label) },
                                modifier = Modifier.testTag("source_chip_${source.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.refreshAnimeFeed(searchQuery) },
                        modifier = Modifier.testTag("refresh_anime_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh anime feed")
                    }
                }

                if (isXtreamVisible(context) && selectedSource == AnimeSource.EXPERIMENTAL) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Live", "Movies", "Series").forEach { tab ->
                            FilterChip(
                                selected = selectedAnimeCategory == tab,
                                onClick = { viewModel.selectAnimeCategory(tab) },
                                label = { Text(tab) },
                                modifier = Modifier.testTag("xtream_tab_$tab"),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("${strings.searchSourcePrefix} ${selectedSource.label}...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.refreshAnimeFeed(searchQuery) }) {
                                Icon(Icons.Filled.Search, contentDescription = "Run search")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.refreshAnimeFeed(searchQuery) }),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("anime_search_input"),
                )

                CatalogFilterPanel(
                    categories = animeFilters.categories,
                    genres = animeFilters.genres,
                    statuses = animeFilters.statuses,
                    sorts = animeFilters.sorts,
                    selectedCategory = selectedAnimeCategory,
                    selectedGenre = selectedAnimeGenre,
                    selectedStatus = selectedAnimeStatus,
                    selectedSort = selectedAnimeSort,
                    onCategoryChange = { viewModel.selectAnimeCategory(it) },
                    onGenreChange = { viewModel.selectAnimeGenre(it) },
                    onStatusChange = { viewModel.selectAnimeStatus(it) },
                    onSortChange = { viewModel.selectAnimeSort(it) },
                    onClearFilters = viewModel::clearAnimeFilters,
                )
            }
        }

        when (val state = animeFeed) {
            is UiState.Loading -> {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Loading ${selectedSource.label} catalog...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { viewModel.refreshAnimeFeed(searchQuery) }) {
                                    Text("${strings.retry} ${selectedSource.label}")
                                }
                                val challengeUrl = cloudflareUrl ?: selectedSource.baseUrl
                                if (state.message.contains("Cloudflare", ignoreCase = true) || cloudflareUrl != null) {
                                    OutlinedButton(
                                        onClick = { activeVerifyUrl = challengeUrl },
                                        modifier = Modifier.testTag("verify_source_button"),
                                    ) {
                                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.verifySource)
                                    }
                                }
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
                                    "No cached anime feed for ${selectedSource.label}. Visit the Offline tab for downloaded episodes."
                                } else {
                                    "No anime titles matched your query on ${selectedSource.label}."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                } else {
                    items(state.data, key = { "${it.source}_${it.id}" }) { anime ->
                        val isSaved = "${anime.source}:${anime.id}" in bookmarkedIds
                        AnimeCard(
                            anime = anime,
                            isSaved = isSaved,
                            onClick = { onOpenAnime(anime.source, anime.id) },
                            onToggleBookmark = {
                                viewModel.addOrUpdateWatchlist(
                                    mediaId = anime.id,
                                    mediaType = MediaType.ANIME,
                                    source = anime.source,
                                    title = anime.title,
                                    coverUrl = anime.coverUrl,
                                    status = WatchStatus.WATCHING,
                                    progress = 0L,
                                    totalCount = anime.latestEpisode.toLong(),
                                    adultRated = anime.adultRated,
                                )
                            },
                        )
                    }
                    if (animeHasMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Button(
                                    onClick = { viewModel.loadMoreAnime() },
                                    modifier = Modifier.testTag("anime_load_more"),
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

    if (showXtreamDialog) {
        XtreamCredentialsDialog(
            onDismiss = { showXtreamDialog = false },
            onSaved = { viewModel.selectAnimeSource(AnimeSource.EXPERIMENTAL) },
        )
    }

    activeVerifyUrl?.let { targetUrl ->
        CloudflareVerificationDialog(
            url = targetUrl,
            onDismiss = {
                activeVerifyUrl = null
                viewModel.clearCloudflarePrompt()
            },
            onCompleted = {
                activeVerifyUrl = null
                viewModel.clearCloudflarePrompt()
                viewModel.refreshAnimeFeed(searchQuery)
            },
        )
    }
}

@Composable
private fun AnimeCard(
    anime: AnimeItem,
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
            .testTag("anime_card_${anime.id}"),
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
                    model = anime.coverUrl,
                    contentDescription = anime.title,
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
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = anime.typeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
                IconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp),
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = "Save to watchlist",
                        tint = if (isSaved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onBackground,
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = AnimeSource.fromRaw(anime.source).label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Text(
                text = anime.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CloudflareVerificationDialog(
    url: String,
    onDismiss: () -> Unit,
    onCompleted: () -> Unit,
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.verifySource) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.verifySourceHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                val cm = CookieManager.getInstance()
                                cm.setAcceptCookie(true)
                                cm.setAcceptThirdPartyCookies(this, true)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.userAgentString = HttpClientProvider.userAgent
                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                        CookieManager.getInstance().flush()
                                    }
                                }
                                loadUrl(url)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    CookieManager.getInstance().flush()
                    onCompleted()
                },
                modifier = Modifier.testTag("cloudflare_done_button"),
            ) {
                Text(strings.verifySourceDone)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}
