package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AnimeSource
import com.example.model.MediaType
import com.example.model.WatchStatus
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnimeDetailScreen(
    sourceName: String,
    slug: String,
    viewModel: KuroStreamViewModel,
    onBack: () -> Unit,
    onPlayEpisode: (animeId: String, title: String, source: String, episodeNum: Int, coverUrl: String) -> Unit,
    onTagSelected: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val source = AnimeSource.fromRaw(sourceName)
    val detailState by viewModel.selectedAnimeDetail.collectAsStateWithLifecycle()
    val downloadedEpisodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle()
    var showPinDialog by remember { mutableStateOf(false) }
    var selectedTag by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sourceName, slug) {
        viewModel.loadAnimeDetail(source, slug)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(source.label, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("anime_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            when (val state = detailState) {
                null, is UiState.Loading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                is UiState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { viewModel.loadAnimeDetail(source, slug) }) { Text(strings.retry) }
                }

                is UiState.Success -> {
                    val detail = state.data
                    if (viewModel.isContentRestricted(detail.adultRated)) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(28.dp),
                        ) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = "Restricted content",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(strings.restrictedTitle, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                strings.restrictedMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { showPinDialog = true }) {
                                Text(strings.enterParentalPin)
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    AsyncImage(
                                        model = detail.coverUrl,
                                        contentDescription = detail.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(124.dp)
                                            .height(176.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surface),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(detail.title, style = MaterialTheme.typography.headlineSmall)
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "${detail.status} · ${detail.episodes.size} Episodes",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = {
                                                viewModel.addOrUpdateWatchlist(
                                                    mediaId = detail.id,
                                                    mediaType = MediaType.ANIME,
                                                    source = detail.source,
                                                    title = detail.title,
                                                    coverUrl = detail.coverUrl,
                                                    status = WatchStatus.WATCHING,
                                                    progress = 0L,
                                                    totalCount = detail.episodes.size.toLong(),
                                                    adultRated = detail.adultRated,
                                                    notifyNewReleases = true,
                                                )
                                            },
                                            modifier = Modifier.testTag("watchlist_add_anime"),
                                        ) {
                                            Icon(Icons.Filled.BookmarkAdd, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.trackAndNotify)
                                        }
                                    }
                                }
                            }

                            if (detail.tags.isNotEmpty() || detail.genres.isNotEmpty()) {
                                item {
                                    val tags = (detail.tags + detail.genres).distinct().take(8)
                                    Text("Tags", style = MaterialTheme.typography.labelMedium)
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        tags.forEach { tag ->
                                            FilterChip(
                                                selected = selectedTag == tag,
                                                onClick = {
                                                    selectedTag = tag
                                                    onTagSelected(tag)
                                                },
                                                label = { Text(tag) },
                                                modifier = Modifier.testTag("anime_detail_tag_$tag"),
                                            )
                                        }
                                    }
                                }
                            }

                            if (detail.synopsis.isNotBlank()) {
                                item {
                                    Text(
                                        detail.synopsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            item {
                                Text(strings.episodesTitle, style = MaterialTheme.typography.titleLarge)
                            }

                            items(detail.episodes, key = { it.episodeSlug }) { ep ->
                                val isOfflineReady = downloadedEpisodes.any {
                                    it.animeId == detail.id &&
                                        it.source == detail.source &&
                                        it.episodeNumber == ep.episodeNumber &&
                                        it.status == "COMPLETED"
                                }
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onPlayEpisode(
                                                detail.id,
                                                detail.title,
                                                detail.source,
                                                ep.episodeNumber,
                                                detail.coverUrl,
                                            )
                                        }
                                        .testTag("episode_row_${ep.episodeNumber}"),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Filled.PlayArrow,
                                            contentDescription = "Play episode",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = ep.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (isOfflineReady) {
                                            Icon(
                                                Icons.Filled.CloudDone,
                                                contentDescription = "Available offline",
                                                tint = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        ParentalPinDialog(
            title = strings.restrictedTitle,
            subtitle = strings.restrictedMessage,
            onDismiss = { showPinDialog = false },
            onVerify = { pin -> viewModel.unlockParentalTemporarily(pin) },
            onSuccess = { showPinDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManhwaDetailScreen(
    manhwaId: String,
    viewModel: KuroStreamViewModel,
    onBack: () -> Unit,
    onReadChapter: (
        manhwaId: String,
        manhwaTitle: String,
        chapterId: String,
        chapterNumber: String,
        chapterTitle: String,
        coverUrl: String,
    ) -> Unit,
) {
    val strings = LocalAppStrings.current
    val detailState by viewModel.selectedManhwaDetail.collectAsStateWithLifecycle()
    val downloadedChapters by viewModel.downloadedChapters.collectAsStateWithLifecycle()
    var showPinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(manhwaId) {
        viewModel.loadManhwaDetail(manhwaId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Manhwa Details", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("manhwa_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            when (val state = detailState) {
                null, is UiState.Loading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                is UiState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { viewModel.loadManhwaDetail(manhwaId) }) { Text(strings.retry) }
                }

                is UiState.Success -> {
                    val detail = state.data
                    if (viewModel.isContentRestricted(detail.adultRated)) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(28.dp),
                        ) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = "Restricted content",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(strings.restrictedTitle, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                strings.restrictedMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { showPinDialog = true }) {
                                Text(strings.enterParentalPin)
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    AsyncImage(
                                        model = detail.coverUrl,
                                        contentDescription = detail.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(124.dp)
                                            .height(176.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surface),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(detail.title, style = MaterialTheme.typography.headlineSmall)
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "By ${detail.author}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "${detail.status.replaceFirstChar { it.uppercase() }} · ${detail.chapters.size} Chapters",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = {
                                                viewModel.addOrUpdateWatchlist(
                                                    mediaId = detail.id,
                                                    mediaType = MediaType.MANHWA,
                                                    source = AnimeSource.fromManhwaId(detail.id).name,
                                                    title = detail.title,
                                                    coverUrl = detail.coverUrl,
                                                    status = WatchStatus.READING,
                                                    progress = 0L,
                                                    totalCount = detail.chapters.size.toLong(),
                                                    adultRated = detail.adultRated,
                                                    notifyNewReleases = true,
                                                )
                                            },
                                            modifier = Modifier.testTag("watchlist_add_manhwa"),
                                        ) {
                                            Icon(Icons.Filled.BookmarkAdd, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.trackAndNotify)
                                        }
                                    }
                                }
                            }

                            if (detail.tags.isNotEmpty()) {
                                item {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        detail.tags.take(8).forEach { tag ->
                                            AssistChip(onClick = {}, label = { Text(tag) })
                                        }
                                    }
                                }
                            }

                            if (detail.synopsis.isNotBlank()) {
                                item {
                                    Text(
                                        detail.synopsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            item {
                                Text(strings.chaptersTitle, style = MaterialTheme.typography.titleLarge)
                            }

                            items(detail.chapters, key = { it.id }) { ch ->
                                val downloaded = downloadedChapters.firstOrNull { it.id == ch.id }
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onReadChapter(
                                                detail.id,
                                                detail.title,
                                                ch.id,
                                                ch.chapterNumber,
                                                ch.title,
                                                detail.coverUrl,
                                            )
                                        }
                                        .testTag("chapter_row_${ch.chapterNumber}"),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Chapter ${ch.chapterNumber}",
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            Text(
                                                text = "${ch.title} · ${ch.language} · ${ch.pageCount} pages",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        when (downloaded?.status) {
                                            "DOWNLOADING" -> CircularProgressIndicator(
                                                progress = { downloaded.progressPercent / 100f },
                                                modifier = Modifier.size(26.dp),
                                                strokeWidth = 2.5.dp,
                                            )
                                            "COMPLETED" -> Icon(
                                                Icons.Filled.CheckCircle,
                                                contentDescription = "Downloaded offline",
                                                tint = MaterialTheme.colorScheme.secondary,
                                            )
                                            else -> IconButton(
                                                onClick = {
                                                    viewModel.downloadManhwaChapter(
                                                        manhwaId = detail.id,
                                                        manhwaTitle = detail.title,
                                                        chapterId = ch.id,
                                                        chapterNumber = ch.chapterNumber,
                                                        chapterTitle = ch.title,
                                                        coverUrl = detail.coverUrl,
                                                    )
                                                },
                                                modifier = Modifier.testTag("download_ch_${ch.chapterNumber}"),
                                            ) {
                                                Icon(
                                                    Icons.Filled.CloudDownload,
                                                    contentDescription = "Download chapter",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        ParentalPinDialog(
            title = strings.restrictedTitle,
            subtitle = strings.restrictedMessage,
            onDismiss = { showPinDialog = false },
            onVerify = { pin -> viewModel.unlockParentalTemporarily(pin) },
            onSuccess = { showPinDialog = false },
        )
    }
}
