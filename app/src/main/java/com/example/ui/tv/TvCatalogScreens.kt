package com.example.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Carousel
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.example.model.AnimeFilterOption
import com.example.data.remote.hasXtreamCredentials
import com.example.data.remote.isXtreamVisible
import com.example.model.AnimeSource
import com.example.model.AppLanguage
import com.example.ui.components.TvCatalogFilterPanel
import com.example.ui.components.XtreamCredentialsDialog
import com.example.model.MediaType
import com.example.ui.screens.CloudflareVerificationDialog
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCrimson
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.InkWhite
import com.example.ui.theme.KuroStreamTheme
import com.example.ui.theme.MutedSlateText
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvAnimeCatalogScreen(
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
    val netStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val isOffline by viewModel.isEffectiveOffline.collectAsStateWithLifecycle()
    val cloudflareUrl by viewModel.cloudflarePromptUrl.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var activeVerifyUrl by remember { mutableStateOf<String?>(null) }
    var showXtreamDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            AnimeSource.ANIMEFLV,
                            AnimeSource.TIOANIME,
                            AnimeSource.JKANIME,
                        ).let { if (isXtreamVisible(context)) it + AnimeSource.EXPERIMENTAL else it }
                            .forEach { source ->
                            TvPillButton(
                                label = source.label,
                                selected = selectedSource == source,
                                onClick = {
                                    if (source == AnimeSource.EXPERIMENTAL && !hasXtreamCredentials(context)) {
                                        showXtreamDialog = true
                                    } else {
                                        viewModel.selectAnimeSource(source)
                                    }
                                },
                                modifier = Modifier.testTag("tv_source_${source.name}"),
                            )
                        }
                    }

                    if (isXtreamVisible(context) && selectedSource == AnimeSource.EXPERIMENTAL) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("Live", "Movies", "Series").forEach { tab ->
                                TvPillButton(
                                    label = tab,
                                    selected = selectedAnimeCategory == tab,
                                    onClick = { viewModel.selectAnimeCategory(tab) },
                                    modifier = Modifier.testTag("tv_xtream_tab_$tab"),
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TvSearchInput(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = "${strings.searchSourcePrefix} ${selectedSource.label}...",
                            onSearch = { viewModel.refreshAnimeFeed(searchQuery) },
                            modifier = Modifier.width(260.dp),
                        )
                        TvActionSurface(
                            label = strings.retry,
                            icon = Icons.Filled.Refresh,
                            onClick = { viewModel.refreshAnimeFeed(searchQuery) },
                            accent = CyberCyan,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (isOffline) Icons.Filled.CloudOff else Icons.Filled.Wifi,
                        contentDescription = null,
                        tint = if (isOffline) ElectricCrimson else CyberCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isOffline) strings.offlineDataSaver else netStatus.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOffline) ElectricCrimson else CyberCyan,
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TvCatalogFilterPanel(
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
            is UiState.Loading -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = ElectricCrimson)
                }
            }

            is UiState.Error -> item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ElevatedSlate)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(state.message, color = ErrorRose, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvActionSurface(
                            label = "${strings.retry} ${selectedSource.label}",
                            icon = Icons.Filled.Refresh,
                            onClick = { viewModel.refreshAnimeFeed(searchQuery) },
                        )
                        if (state.message.contains("Cloudflare", ignoreCase = true) || cloudflareUrl != null) {
                            TvActionSurface(
                                label = strings.verifySource,
                                icon = Icons.Filled.VerifiedUser,
                                accent = CyberCyan,
                                onClick = { activeVerifyUrl = cloudflareUrl ?: selectedSource.baseUrl },
                            )
                        }
                    }
                }
            }

            is UiState.Success -> {
                val itemsList = state.data
                if (itemsList.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(ElevatedSlate)
                                .padding(28.dp),
                        ) {
                            Text(
                                text = "No results on ${selectedSource.label}.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MutedSlateText,
                            )
                        }
                    }
                } else {
                    val featured = itemsList.take(5)
                    item {
                        Text(
                            text = strings.tvFeatured,
                            style = MaterialTheme.typography.headlineSmall,
                            color = InkWhite,
                        )
                        Spacer(Modifier.height(10.dp))
                        Carousel(
                            itemCount = featured.size,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(18.dp)),
                        ) { index ->
                            val item = featured[index]
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = item.coverUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xF20B0D12), Color(0xB30B0D12), Color(0x330B0D12))
                                            )
                                        )
                                )
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = AnimeSource.fromRaw(item.source).label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CyberCyan,
                                    )
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = InkWhite,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TvActionSurface(
                                        label = strings.tvPlayEpisode,
                                        icon = Icons.Filled.PlayArrow,
                                        onClick = { onOpenAnime(item.source, item.id) },
                                    )
                                }
                            }
                        }
                    }

                    val rows = itemsList.chunked(4)
                    items(rows) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            rowItems.forEach { anime ->
                                TvPosterCard(
                                    title = anime.title,
                                    badge = anime.typeLabel,
                                    subtitle = AnimeSource.fromRaw(anime.source).label,
                                    coverUrl = anime.coverUrl,
                                    onClick = { onOpenAnime(anime.source, anime.id) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(4 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    if (animeHasMore) {
                        item {
                            TvActionSurface(
                                label = "Load more",
                                icon = Icons.Filled.Refresh,
                                accent = CyberCyan,
                                onClick = { viewModel.loadMoreAnime() },
                                modifier = Modifier.testTag("tv_anime_load_more"),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showXtreamDialog) {
        KuroStreamTheme {
            XtreamCredentialsDialog(
                onDismiss = { showXtreamDialog = false },
                onSaved = { viewModel.selectAnimeSource(AnimeSource.EXPERIMENTAL) },
            )
        }
    }

    activeVerifyUrl?.let { targetUrl ->
        KuroStreamTheme {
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
}

@Composable
fun TvManhwaCatalogScreen(
    viewModel: KuroStreamViewModel,
    onOpenManhwa: (manhwaId: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val manhwaFeed by viewModel.manhwaFeed.collectAsStateWithLifecycle()
    val manhwaHasMore by viewModel.manhwaHasMore.collectAsStateWithLifecycle()
    val manhwaSections by viewModel.manhwaSections.collectAsStateWithLifecycle()
    val selectedManhwaCategory by viewModel.selectedManhwaCategory.collectAsStateWithLifecycle()
    val selectedManhwaSource by viewModel.selectedManhwaSource.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.AutoStories, contentDescription = null, tint = CyberCyan)
                    Text(strings.manhwaLibrary, style = MaterialTheme.typography.headlineMedium, color = InkWhite)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvSearchInput(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search ${selectedManhwaSource.label}...",
                        onSearch = { viewModel.refreshManhwaFeed(searchQuery) },
                        modifier = Modifier.width(260.dp),
                    )
                    TvActionSurface(
                        label = strings.retry,
                        icon = Icons.Filled.Refresh,
                        accent = CyberCyan,
                        onClick = { viewModel.refreshManhwaFeed(searchQuery) },
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnimeSource.manhwaSources.forEach { source ->
                    TvPillButton(
                        label = source.label,
                        selected = selectedManhwaSource == source,
                        onClick = { viewModel.selectManhwaSource(source) },
                        modifier = Modifier.testTag("tv_manhwa_source_${source.name}"),
                    )
                }
            }
        }

        item {
            TvCatalogFilterPanel(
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

        when (val state = manhwaFeed) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CyberCyan)
                }
            }
            is UiState.Error -> item {
                Text(state.message, color = ErrorRose, style = MaterialTheme.typography.bodyLarge)
            }
            is UiState.Success -> {
                val rows = state.data.chunked(4)
                items(rows) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        rowItems.forEach { manhwa ->
                            TvPosterCard(
                                title = manhwa.title,
                                badge = if (manhwa.latestChapter.isNotBlank()) "Ch. ${manhwa.latestChapter}" else "Manhwa",
                                subtitle = manhwa.tags.firstOrNull().orEmpty(),
                                coverUrl = manhwa.coverUrl,
                                onClick = { onOpenManhwa(manhwa.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(4 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (manhwaHasMore) {
                    item {
                        TvActionSurface(
                            label = "Load more",
                            icon = Icons.Filled.Refresh,
                            accent = CyberCyan,
                            onClick = { viewModel.loadMoreManhwa() },
                            modifier = Modifier.testTag("tv_manhwa_load_more"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TvWatchlistScreen(
    viewModel: KuroStreamViewModel,
    onOpenAnime: (source: String, slug: String) -> Unit,
    onOpenManhwa: (manhwaId: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("ALL") }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("ALL" to strings.filterAll, "ANIME" to strings.filterAnime, "MANHWA" to strings.filterManhwa)
                        .forEach { (k, label) ->
                            TvPillButton(label = label, selected = filter == k, onClick = { filter = k })
                        }
                }
                TvActionSurface(
                    label = strings.checkReleases,
                    icon = Icons.Filled.Refresh,
                    accent = CyberCyan,
                    onClick = { viewModel.checkWatchlistReleasesNow() },
                )
            }
        }

        when (val state = watchlistState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCrimson)
                }
            }
            is UiState.Error -> item {
                Text(state.message, color = ErrorRose)
            }
            is UiState.Success -> {
                val filtered = state.data.filter {
                    when (filter) {
                        "ANIME" -> it.parsedMediaType == MediaType.ANIME
                        "MANHWA" -> it.parsedMediaType == MediaType.MANHWA
                        else -> true
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(ElevatedSlate)
                                .padding(24.dp),
                        ) {
                            Text(strings.emptyWatchlistBody, color = MutedSlateText)
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ElevatedSlate)
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            AsyncImage(
                                model = item.coverUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(64.dp)
                                    .height(88.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                                Text(
                                    "${item.parsedSource.label} · ${item.parsedStatus.displayLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyberCyan,
                                )
                            }
                            TvActionSurface(
                                label = strings.tvPlayEpisode,
                                icon = Icons.Filled.PlayCircle,
                                onClick = {
                                    if (item.parsedMediaType == MediaType.ANIME) {
                                        onOpenAnime(item.source, item.mediaId)
                                    } else {
                                        onOpenManhwa(item.mediaId)
                                    }
                                },
                            )
                            TvActionSurface(
                                label = if (item.notifyNewReleases) "Alerts On" else "Alerts Off",
                                icon = if (item.notifyNewReleases) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                                accent = CyberCyan,
                                onClick = { viewModel.toggleWatchlistReleaseAlert(item) },
                            )
                            TvActionSurface(
                                label = "Remove",
                                icon = Icons.Filled.DeleteOutline,
                                accent = ErrorRose,
                                onClick = { viewModel.removeFromWatchlist(item.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TvOfflineVaultScreen(
    viewModel: KuroStreamViewModel,
    onPlayOfflineEpisode: (animeId: String, title: String, source: String, episodeNum: Int, coverUrl: String) -> Unit,
    onReadOfflineChapter: (
        manhwaId: String,
        manhwaTitle: String,
        chapterId: String,
        chapterNumber: String,
        chapterTitle: String,
        coverUrl: String,
    ) -> Unit,
) {
    val strings = LocalAppStrings.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val episodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle()
    val chapters by viewModel.downloadedChapters.collectAsStateWithLifecycle()

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ElevatedSlate)
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(strings.offlineViewingMode, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                    Text(strings.offlineViewingDesc, style = MaterialTheme.typography.bodyMedium, color = MutedSlateText)
                }
                TvPillButton(
                    label = if (prefs.offlineModeEnabled) "ON" else "OFF",
                    selected = prefs.offlineModeEnabled,
                    icon = Icons.Filled.CloudOff,
                    onClick = { viewModel.toggleOfflineMode(!prefs.offlineModeEnabled) },
                )
            }
        }

        if (episodes.isEmpty() && chapters.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ElevatedSlate)
                        .padding(24.dp),
                ) {
                    Text(strings.noOfflineMediaBody, color = MutedSlateText)
                }
            }
        } else {
            items(episodes, key = { it.id }) { ep ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ElevatedSlate)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ep.animeTitle, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                        Text("Episode ${ep.episodeNumber} · ${ep.source}", color = CyberCyan)
                    }
                    if (ep.status == "COMPLETED") {
                        TvActionSurface(
                            label = strings.tvPlayEpisode,
                            icon = Icons.Filled.PlayArrow,
                            onClick = {
                                onPlayOfflineEpisode(ep.animeId, ep.animeTitle, ep.source, ep.episodeNumber, ep.coverUrl)
                            },
                        )
                    }
                }
            }
            items(chapters, key = { it.id }) { ch ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ElevatedSlate)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ch.manhwaTitle, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                        Text("Ch. ${ch.chapterNumber} · ${ch.pageCount} pages", color = CyberCyan)
                    }
                    if (ch.status == "COMPLETED") {
                        TvActionSurface(
                            label = strings.chaptersTitle,
                            icon = Icons.Filled.AutoStories,
                            accent = CyberCyan,
                            onClick = {
                                onReadOfflineChapter(ch.manhwaId, ch.manhwaTitle, ch.id, ch.chapterNumber, ch.chapterTitle, ch.coverUrl)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TvSettingsScreen(
    viewModel: KuroStreamViewModel,
    onSignedOut: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    var showXtreamDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ElevatedSlate)
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Filled.Devices, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(28.dp))
                    Column {
                        Text(profile?.displayName ?: "KuroStream TV", style = MaterialTheme.typography.titleLarge, color = InkWhite)
                        Text(profile?.email.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MutedSlateText)
                    }
                }
                TvActionSurface(
                    label = strings.signOut,
                    icon = Icons.AutoMirrored.Filled.Logout,
                    accent = ErrorRose,
                    onClick = onSignedOut,
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ElevatedSlate)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Translate, contentDescription = null, tint = CyberCyan)
                    Text(strings.appLanguageTitle, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        TvPillButton(
                            label = lang.label,
                            selected = prefs.parsedAppLanguage == lang,
                            onClick = { viewModel.setAppLanguage(lang) },
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ElevatedSlate)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(strings.defaultPlaybackSpeed, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(0.75, 1.0, 1.25, 1.5, 2.0).forEach { spd ->
                        TvPillButton(
                            label = "${spd}x",
                            selected = kotlin.math.abs(prefs.playbackSpeed - spd) < 0.01,
                            onClick = {
                                viewModel.updatePlaybackSettings(
                                    speed = spd,
                                    subtitleLang = prefs.defaultSubtitleLang,
                                    subtitleScale = prefs.subtitleFontScale,
                                    readerDirection = prefs.parsedReaderDirection,
                                )
                            },
                        )
                    }
                }
                Text(strings.defaultSubtitleLang, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("ES" to "Español", "EN" to "English", "OFF" to "Off").forEach { (code, label) ->
                        TvPillButton(
                            label = label,
                            selected = prefs.defaultSubtitleLang == code,
                            onClick = {
                                viewModel.updatePlaybackSettings(
                                    speed = prefs.playbackSpeed,
                                    subtitleLang = code,
                                    subtitleScale = prefs.subtitleFontScale,
                                    readerDirection = prefs.parsedReaderDirection,
                                )
                            },
                        )
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ElevatedSlate)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Xtream Experimental", style = MaterialTheme.typography.titleLarge, color = InkWhite)
                Text(
                    "Enter Xtream URL, user and password for this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSlateText,
                )
                TvPillButton(
                    label = "Xtream Experimental",
                    selected = false,
                    onClick = { showXtreamDialog = true },
                    modifier = Modifier.testTag("tv_xtream_settings_button"),
                )
            }
        }
    }

    if (showXtreamDialog) {
        KuroStreamTheme {
            XtreamCredentialsDialog(onDismiss = { showXtreamDialog = false })
        }
    }
}

@Composable
private fun TvSearchInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(ElevatedSlate)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MutedSlateText, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = InkWhite, fontSize = 14.sp),
                cursorBrush = SolidColor(CyberCyan),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
