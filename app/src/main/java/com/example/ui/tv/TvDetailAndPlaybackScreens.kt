package com.example.ui.tv

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.util.TypedValue
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.remote.HttpClientProvider
import com.example.data.remote.StreamExtractor
import com.example.model.AnimeSource
import com.example.model.MediaType
import com.example.model.ReaderDirection
import com.example.model.VideoServerOption
import com.example.model.WatchStatus
import com.example.ui.player.PlayerFullscreenEffect
import com.example.ui.player.SandboxedStreamWebView
import com.example.ui.screens.ParentalPinDialog
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCrimson
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.InkWhite
import com.example.ui.theme.KuroStreamTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.MutedSlateText
import com.example.ui.theme.ObsidianBg
import com.example.ui.viewmodel.KuroStreamViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun TvAnimeDetailScreen(
    sourceName: String,
    slug: String,
    viewModel: KuroStreamViewModel,
    onBack: () -> Unit,
    onPlayEpisode: (animeId: String, title: String, source: String, episodeNum: Int, coverUrl: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val source = AnimeSource.fromRaw(sourceName)
    val detailState by viewModel.selectedAnimeDetail.collectAsStateWithLifecycle()
    var showPinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(sourceName, slug) {
        viewModel.loadAnimeDetail(source, slug)
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        when (val state = detailState) {
            null, is UiState.Loading -> CircularProgressIndicator(
                color = ElectricCrimson,
                modifier = Modifier.align(Alignment.Center),
            )
            is UiState.Error -> Column(
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(state.message, color = ErrorRose)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvActionSurface(label = strings.retry, icon = Icons.Filled.Refresh, onClick = { viewModel.loadAnimeDetail(source, slug) })
                    TvActionSurface(label = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack, accent = CyberCyan, onClick = onBack)
                }
            }
            is UiState.Success -> {
                val detail = state.data
                if (viewModel.isContentRestricted(detail.adultRated)) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = ElectricCrimson, modifier = Modifier.size(48.dp))
                        Text(strings.restrictedTitle, style = MaterialTheme.typography.headlineSmall, color = InkWhite)
                        TvActionSurface(label = strings.enterParentalPin, onClick = { showPinDialog = true })
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(28.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                AsyncImage(
                                    model = detail.coverUrl,
                                    contentDescription = detail.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(190.dp)
                                        .height(270.dp)
                                        .clip(RoundedCornerShape(16.dp)),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(source.label, style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                                    Text(detail.title, style = MaterialTheme.typography.headlineMedium, color = InkWhite)
                                    Text(
                                        "${detail.status} · ${detail.episodes.size} ${strings.episodesTitle}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = CyberCyan,
                                    )
                                    if (detail.synopsis.isNotBlank()) {
                                        Text(
                                            text = detail.synopsis,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MutedSlateText,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        detail.episodes.firstOrNull()?.let { ep ->
                                            TvActionSurface(
                                                label = strings.tvPlayEpisode,
                                                icon = Icons.Filled.PlayArrow,
                                                onClick = {
                                                    onPlayEpisode(detail.id, detail.title, detail.source, ep.episodeNumber, detail.coverUrl)
                                                },
                                            )
                                        }
                                        TvActionSurface(
                                            label = strings.trackAndNotify,
                                            icon = Icons.Filled.BookmarkAdd,
                                            accent = CyberCyan,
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
                                                )
                                            },
                                        )
                                        TvActionSurface(
                                            label = "Back",
                                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                                            accent = ElevatedSlate,
                                            onClick = onBack,
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Text(strings.episodesTitle, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                        }

                        items(detail.episodes.chunked(5)) { rowEps ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                rowEps.forEach { ep ->
                                    TvPillButton(
                                        label = "Ep. ${ep.episodeNumber}",
                                        selected = false,
                                        icon = Icons.Filled.PlayArrow,
                                        onClick = {
                                            onPlayEpisode(detail.id, detail.title, detail.source, ep.episodeNumber, detail.coverUrl)
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(5 - rowEps.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        KuroStreamTheme {
            ParentalPinDialog(
                title = strings.restrictedTitle,
                subtitle = strings.restrictedMessage,
                onDismiss = { showPinDialog = false },
                onVerify = { pin -> viewModel.unlockParentalTemporarily(pin) },
                onSuccess = { showPinDialog = false },
            )
        }
    }
}

@Composable
fun TvManhwaDetailScreen(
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

    LaunchedEffect(manhwaId) {
        viewModel.loadManhwaDetail(manhwaId)
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        when (val state = detailState) {
            null, is UiState.Loading -> CircularProgressIndicator(color = CyberCyan, modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.message, color = ErrorRose)
                Spacer(Modifier.height(10.dp))
                TvActionSurface(label = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack, onClick = onBack)
            }
            is UiState.Success -> {
                val detail = state.data
                LazyColumn(
                    contentPadding = PaddingValues(28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            AsyncImage(
                                model = detail.coverUrl,
                                contentDescription = detail.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(190.dp)
                                    .height(270.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(detail.title, style = MaterialTheme.typography.headlineMedium, color = InkWhite)
                                Text("By ${detail.author} · ${detail.chapters.size} ${strings.chaptersTitle}", color = CyberCyan)
                                if (detail.synopsis.isNotBlank()) {
                                    Text(detail.synopsis, style = MaterialTheme.typography.bodyMedium, color = MutedSlateText, maxLines = 4)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TvActionSurface(
                                        label = strings.trackAndNotify,
                                        icon = Icons.Filled.BookmarkAdd,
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
                                            )
                                        },
                                    )
                                    TvActionSurface(label = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack, accent = ElevatedSlate, onClick = onBack)
                                }
                            }
                        }
                    }

                    items(detail.chapters.chunked(4)) { rowChapters ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rowChapters.forEach { ch ->
                                TvPillButton(
                                    label = "Ch. ${ch.chapterNumber}",
                                    selected = false,
                                    onClick = {
                                        onReadChapter(detail.id, detail.title, ch.id, ch.chapterNumber, ch.title, detail.coverUrl)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(4 - rowChapters.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun TvAnimePlayerScreen(
    animeId: String,
    animeTitle: String,
    sourceName: String,
    episodeNumber: Int,
    coverUrl: String,
    viewModel: KuroStreamViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val source = AnimeSource.fromRaw(sourceName)
    val episodeSlug = "$animeId-$episodeNumber"

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val serversState by viewModel.episodeServers.collectAsStateWithLifecycle()
    val downloadedEpisodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle()
    val isOffline by viewModel.isEffectiveOffline.collectAsStateWithLifecycle()

    val localEpisode = remember(downloadedEpisodes, animeId, sourceName, episodeNumber) {
        downloadedEpisodes.firstOrNull {
            it.animeId == animeId && it.source == sourceName && it.episodeNumber == episodeNumber && it.status == "COMPLETED"
        }
    }

    var selectedServerIdx by remember(episodeSlug) { mutableIntStateOf(0) }
    var preferredNativeEngine by remember { mutableStateOf(com.example.ui.player.PlayerEngineMode.MPVRX) }
    var activeEngine by remember(episodeSlug) { mutableStateOf(com.example.ui.player.PlayerEngineMode.MPVRX) }
    var filterConfig by remember { mutableStateOf(com.example.ui.player.Anime4KFilterConfig()) }
    var showOverlay by remember(episodeSlug) { mutableStateOf(true) }
    var isFullscreen by remember(episodeSlug) { mutableStateOf(false) }
    var exoIsPlaying by remember { mutableStateOf(true) }
    var exoPositionMs by remember { mutableLongStateOf(0L) }
    var exoDurationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember(prefs.playbackSpeed) { mutableFloatStateOf(prefs.playbackSpeed.toFloat()) }
    var subtitleLang by remember(prefs.defaultSubtitleLang) { mutableStateOf(prefs.defaultSubtitleLang) }

    LaunchedEffect(episodeSlug, source, localEpisode, isOffline) {
        selectedServerIdx = 0
        activeEngine = preferredNativeEngine
        if (localEpisode == null && !isOffline) {
            viewModel.loadEpisodeServers(source, episodeSlug)
        }
    }

    val servers = (serversState as? UiState.Success)?.data.orEmpty()
    val activeServer: VideoServerOption? = servers.getOrNull(selectedServerIdx)

    fun switchToFallbackServerOrEmbed(fromMpvError: Boolean = false) {
        val nextDirectIdx = servers.indices.firstOrNull { idx ->
            idx > selectedServerIdx && !servers[idx].directStreamUrl.isNullOrBlank()
        }
        if (nextDirectIdx != null) {
            selectedServerIdx = nextDirectIdx
            activeEngine = preferredNativeEngine
            return
        }
        val htmlEmbedIdx = servers.indexOfFirst { srv ->
            !StreamExtractor.isDirectMediaPlaylistOrFile(srv.embedUrl)
        }
        if (fromMpvError && activeServer?.directStreamUrl != null && preferredNativeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
            preferredNativeEngine = com.example.ui.player.PlayerEngineMode.EXOPLAYER
            activeEngine = com.example.ui.player.PlayerEngineMode.EXOPLAYER
        } else if (htmlEmbedIdx >= 0) {
            selectedServerIdx = htmlEmbedIdx
            activeEngine = com.example.ui.player.PlayerEngineMode.WEB_EMBED
        } else if (activeServer != null && !StreamExtractor.isDirectMediaPlaylistOrFile(activeServer.embedUrl)) {
            activeEngine = com.example.ui.player.PlayerEngineMode.WEB_EMBED
        }
    }

    val mpvController = remember(context) {
        com.example.ui.player.MpvPlayerController(
            context = context,
            onEngineError = { switchToFallbackServerOrEmbed(fromMpvError = true) },
        )
    }
    val mpvUiState by mpvController.uiState.collectAsStateWithLifecycle()

    val isPlaying = if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) mpvUiState.isPlaying else exoIsPlaying
    val positionMs = if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) mpvUiState.positionMs else exoPositionMs
    val durationMs = if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) mpvUiState.durationMs else exoDurationMs

    val httpDataSourceFactory = remember {
        DefaultHttpDataSource.Factory()
            .setUserAgent(HttpClientProvider.userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
    }

    val exoPlayer = remember {
        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
    }

    DisposableEffect(exoPlayer, servers, selectedServerIdx, activeEngine) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                exoIsPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                if (activeEngine == com.example.ui.player.PlayerEngineMode.EXOPLAYER) {
                    switchToFallbackServerOrEmbed(fromMpvError = false)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        onDispose {
            mpvController.release()
            exoPlayer.release()
        }
    }

    LaunchedEffect(localEpisode, activeServer, activeEngine, subtitleLang) {
        if (activeEngine == com.example.ui.player.PlayerEngineMode.WEB_EMBED && localEpisode == null) {
            mpvController.stopPlayback()
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            return@LaunchedEffect
        }

        val resolvedUrl: String?
        val resolvedReferer: String?
        val resolvedMime: String?
        val tracks = if (localEpisode != null) emptyList() else activeServer?.subtitles.orEmpty()

        if (localEpisode != null && File(localEpisode.localVideoPath).exists()) {
            resolvedUrl = File(localEpisode.localVideoPath).absolutePath
            resolvedReferer = null
            resolvedMime = null
        } else if (activeServer?.directStreamUrl != null) {
            resolvedUrl = activeServer.directStreamUrl
            resolvedReferer = activeServer.streamReferer ?: activeServer.embedUrl
            resolvedMime = activeServer.streamMimeType ?: StreamExtractor.inferMimeType(resolvedUrl)
        } else {
            resolvedUrl = null
            resolvedReferer = null
            resolvedMime = null
            if (activeServer != null) {
                val htmlIdx = servers.indexOfFirst { !StreamExtractor.isDirectMediaPlaylistOrFile(it.embedUrl) }
                if (htmlIdx >= 0 && StreamExtractor.isDirectMediaPlaylistOrFile(activeServer.embedUrl)) {
                    selectedServerIdx = htmlIdx
                }
                activeEngine = com.example.ui.player.PlayerEngineMode.WEB_EMBED
            }
        }

        if (resolvedUrl == null) return@LaunchedEffect

        if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            mpvController.loadMedia(
                url = resolvedUrl,
                referer = resolvedReferer,
                subtitles = tracks,
                startPositionMs = 0L,
                speed = playbackSpeed,
                subtitleLang = subtitleLang,
                subtitleScale = 1.2f,
                filterConfig = filterConfig,
            )
        } else if (activeEngine == com.example.ui.player.PlayerEngineMode.EXOPLAYER) {
            mpvController.stopPlayback()
            val mediaUri = if (localEpisode != null) Uri.fromFile(File(resolvedUrl)) else Uri.parse(resolvedUrl)
            val subConfigs = mutableListOf<MediaItem.SubtitleConfiguration>()
            if (localEpisode == null) {
                httpDataSourceFactory.setDefaultRequestProperties(
                    buildMap {
                        if (HttpClientProvider.isSafeHttpUrl(resolvedReferer)) put("Referer", resolvedReferer!!)
                        put("User-Agent", HttpClientProvider.userAgent)
                    }
                )
                if (subtitleLang != "OFF") {
                    tracks.forEach { track ->
                        val mime = if (track.mimeType.contains("subrip")) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT
                        subConfigs += MediaItem.SubtitleConfiguration.Builder(Uri.parse(track.url))
                            .setMimeType(mime)
                            .setLanguage(track.languageCode)
                            .build()
                    }
                }
            }
            val itemBuilder = MediaItem.Builder().setUri(mediaUri).setSubtitleConfigurations(subConfigs)
            if (localEpisode == null && !resolvedMime.isNullOrBlank()) {
                itemBuilder.setMimeType(resolvedMime)
            }
            exoPlayer.setMediaItem(itemBuilder.build())
            exoPlayer.prepare()
            exoPlayer.setPlaybackSpeed(playbackSpeed)
            exoPlayer.playWhenReady = true
        }
    }

    LaunchedEffect(filterConfig) { mpvController.applyAnime4K(filterConfig) }
    LaunchedEffect(playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        mpvController.applySpeed(playbackSpeed)
    }
    LaunchedEffect(subtitleLang) { mpvController.applySubtitles(subtitleLang, 1.2f) }

    LaunchedEffect(exoPlayer) {
        while (true) {
            exoPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            exoDurationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(1000L)
        }
    }

    PlayerFullscreenEffect(isFullscreen)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionUp, Key.DirectionDown, Key.Menu -> {
                            showOverlay = !showOverlay
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar -> {
                            if (!showOverlay && activeEngine != com.example.ui.player.PlayerEngineMode.WEB_EMBED) {
                                if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
                                    mpvController.togglePlayPause()
                                } else {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                                true
                            } else false
                        }
                        Key.DirectionLeft, Key.MediaRewind -> {
                            if (!showOverlay && activeEngine != com.example.ui.player.PlayerEngineMode.WEB_EMBED) {
                                if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
                                    mpvController.seekBy(-10_000L)
                                } else {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                }
                                true
                            } else false
                        }
                        Key.DirectionRight, Key.MediaFastForward -> {
                            if (!showOverlay && activeEngine != com.example.ui.player.PlayerEngineMode.WEB_EMBED) {
                                if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
                                    mpvController.seekBy(10_000L)
                                } else {
                                    val dur = exoPlayer.duration.coerceAtLeast(0L)
                                    exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(dur))
                                }
                                true
                            } else false
                        }
                        else -> false
                    }
                } else false
            },
    ) {
        when {
            localEpisode == null && serversState is UiState.Loading -> {
                CircularProgressIndicator(color = ElectricCrimson, modifier = Modifier.align(Alignment.Center))
            }
            activeEngine == com.example.ui.player.PlayerEngineMode.WEB_EMBED && activeServer != null && localEpisode == null -> {
                SandboxedStreamWebView(
                    embedUrl = activeServer.embedUrl,
                    referer = activeServer.streamReferer ?: source.baseUrl,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX -> {
                com.example.ui.player.MpvVideoViewport(
                    controller = mpvController,
                    filterConfig = filterConfig,
                    controlsVisible = showOverlay,
                    onControlsVisibilityChange = { showOverlay = it },
                    showTouchControls = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            subtitleView?.apply {
                                setApplyEmbeddedStyles(false)
                                setStyle(
                                    CaptionStyleCompat(
                                        AndroidColor.WHITE,
                                        AndroidColor.argb(170, 11, 13, 18),
                                        AndroidColor.TRANSPARENT,
                                        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                                        AndroidColor.BLACK,
                                        null,
                                    )
                                )
                                setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (showOverlay && !isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xCC0B0D12), Color.Transparent, Color(0xE60B0D12))
                        )
                    )
                    .padding(28.dp),
            ) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(animeTitle, style = MaterialTheme.typography.headlineSmall, color = InkWhite)
                        Text("${source.label} · Ep. $episodeNumber · ${strings.tvControlsHint}", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        TvPillButton(
                            label = strings.engineMpvRx,
                            selected = activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX,
                            onClick = {
                                if (localEpisode != null || activeServer?.directStreamUrl != null) {
                                    preferredNativeEngine = com.example.ui.player.PlayerEngineMode.MPVRX
                                    activeEngine = com.example.ui.player.PlayerEngineMode.MPVRX
                                }
                            },
                        )
                        TvPillButton(
                            label = strings.engineExoPlayer,
                            selected = activeEngine == com.example.ui.player.PlayerEngineMode.EXOPLAYER,
                            onClick = {
                                if (localEpisode != null || activeServer?.directStreamUrl != null) {
                                    preferredNativeEngine = com.example.ui.player.PlayerEngineMode.EXOPLAYER
                                    activeEngine = com.example.ui.player.PlayerEngineMode.EXOPLAYER
                                }
                            },
                        )
                        TvActionSurface(
                            label = "Fullscreen",
                            icon = Icons.Filled.Fullscreen,
                            accent = CyberCyan,
                            onClick = {
                                isFullscreen = true
                                showOverlay = false
                            },
                            modifier = Modifier.testTag("tv_player_fullscreen_toggle"),
                        )
                        TvActionSurface(label = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack, accent = ElevatedSlate, onClick = onBack)
                    }
                }

                Column(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (activeEngine != com.example.ui.player.PlayerEngineMode.WEB_EMBED && durationMs > 0L) {
                        val fraction = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(ElevatedSlate),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .height(6.dp)
                                    .background(ElectricCrimson),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TvActionSurface(
                            label = "-10s",
                            icon = Icons.Filled.Replay10,
                            accent = ElevatedSlate,
                            onClick = {
                                if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
                                    mpvController.seekBy(-10_000L)
                                } else {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                }
                            },
                        )
                        TvActionSurface(
                            label = if (isPlaying) "Pause" else "Play",
                            icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            onClick = {
                                if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
                                    mpvController.togglePlayPause()
                                } else {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            },
                        )
                        TvActionSurface(
                            label = "+10s",
                            icon = Icons.Filled.Forward10,
                            accent = ElevatedSlate,
                            onClick = {
                                if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
                                    mpvController.seekBy(10_000L)
                                } else {
                                    exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs))
                                }
                            },
                        )

                        listOf(1.0f, 1.25f, 1.5f).forEach { spd ->
                            TvPillButton(
                                label = "${spd}x",
                                selected = kotlin.math.abs(playbackSpeed - spd) < 0.01f,
                                onClick = { playbackSpeed = spd },
                            )
                        }

                        listOf("ES", "EN", "OFF").forEach { code ->
                            TvPillButton(
                                label = code,
                                selected = subtitleLang == code,
                                onClick = { subtitleLang = code },
                            )
                        }

                        if (activeServer?.directStreamUrl != null && localEpisode == null) {
                            TvActionSurface(
                                label = "Download",
                                icon = Icons.Filled.CloudDownload,
                                accent = CyberCyan,
                                onClick = {
                                    viewModel.downloadAnimeEpisode(
                                        animeId = animeId,
                                        animeTitle = animeTitle,
                                        source = sourceName,
                                        episodeNumber = episodeNumber,
                                        coverUrl = coverUrl,
                                        streamUrl = activeServer.directStreamUrl,
                                        streamReferer = activeServer.streamReferer ?: activeServer.embedUrl,
                                        subtitleTrack = activeServer.subtitles.firstOrNull(),
                                    )
                                },
                            )
                        }
                    }

                    if (activeEngine == com.example.ui.player.PlayerEngineMode.MPVRX) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Anime4K:", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
                            listOf(
                                com.example.ui.player.Anime4KMode.OFF,
                                com.example.ui.player.Anime4KMode.A,
                                com.example.ui.player.Anime4KMode.B,
                                com.example.ui.player.Anime4KMode.C,
                                com.example.ui.player.Anime4KMode.A_PLUS,
                                com.example.ui.player.Anime4KMode.B_PLUS,
                                com.example.ui.player.Anime4KMode.ARTCNN,
                            ).forEach { mode ->
                                TvPillButton(
                                    label = mode.shortLabel,
                                    selected = filterConfig.mode == mode,
                                    onClick = { filterConfig = filterConfig.copy(mode = mode) },
                                )
                            }
                            if (filterConfig.mode != com.example.ui.player.Anime4KMode.OFF &&
                                filterConfig.mode != com.example.ui.player.Anime4KMode.ARTCNN
                            ) {
                                com.example.ui.player.Anime4KQuality.entries.forEach { q ->
                                    TvPillButton(
                                        label = q.suffix,
                                        selected = filterConfig.quality == q,
                                        onClick = { filterConfig = filterConfig.copy(quality = q) },
                                    )
                                }
                            }
                        }
                    }

                    if (servers.isNotEmpty() && localEpisode == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            servers.forEachIndexed { idx, srv ->
                                TvPillButton(
                                    label = srv.serverName,
                                    selected = idx == selectedServerIdx,
                                    onClick = {
                                        selectedServerIdx = idx
                                        activeEngine = if (srv.directStreamUrl != null) {
                                            preferredNativeEngine
                                        } else {
                                            com.example.ui.player.PlayerEngineMode.WEB_EMBED
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isFullscreen && showOverlay) {
            TvActionSurface(
                label = "Exit fullscreen",
                icon = Icons.Filled.FullscreenExit,
                accent = CyberCyan,
                onClick = {
                    isFullscreen = false
                    showOverlay = true
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(28.dp)
                    .testTag("tv_player_fullscreen_toggle"),
            )
        }
    }
}

@Composable
fun TvManhwaReaderScreen(
    manhwaTitle: String,
    chapterId: String,
    chapterNumber: String,
    viewModel: KuroStreamViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagesState by viewModel.readerPages.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    LaunchedEffect(chapterId) {
        viewModel.loadManhwaChapterPages(chapterId)
    }

    val pages = (pagesState as? UiState.Success)?.data.orEmpty()
    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && pages.isNotEmpty()) {
                    when (event.key) {
                        Key.DirectionRight -> {
                            if (prefs.parsedReaderDirection == ReaderDirection.PAGED && pagerState.currentPage < pages.lastIndex) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                true
                            } else false
                        }
                        Key.DirectionLeft -> {
                            if (prefs.parsedReaderDirection == ReaderDirection.PAGED && pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                true
                            } else false
                        }
                        else -> false
                    }
                } else false
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ElevatedSlate)
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(manhwaTitle, style = MaterialTheme.typography.titleLarge, color = InkWhite)
                Text("Ch. $chapterNumber · ${pages.size} pages", style = MaterialTheme.typography.labelMedium, color = CyberCyan)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvActionSurface(
                    label = prefs.parsedReaderDirection.name,
                    icon = Icons.Filled.SwapHoriz,
                    accent = CyberCyan,
                    onClick = {
                        val next = if (prefs.parsedReaderDirection == ReaderDirection.VERTICAL) ReaderDirection.PAGED else ReaderDirection.VERTICAL
                        viewModel.updatePlaybackSettings(prefs.playbackSpeed, prefs.defaultSubtitleLang, prefs.subtitleFontScale, next)
                    },
                )
                TvActionSurface(label = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack, accent = ObsidianBg, onClick = onBack)
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (val state = pagesState) {
                is UiState.Loading -> CircularProgressIndicator(color = CyberCyan)
                is UiState.Error -> Text(state.message, color = ErrorRose)
                is UiState.Success -> {
                    if (prefs.parsedReaderDirection == ReaderDirection.VERTICAL) {
                        LazyColumn(
                            state = listState,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(state.data, key = { idx, p -> "${idx}_$p" }) { idx, src ->
                                val model: Any = if (src.startsWith("/")) File(src) else src
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(model).crossfade(true).build(),
                                    contentDescription = "Page ${idx + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.width(680.dp),
                                )
                            }
                        }
                    } else {
                        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { idx ->
                            val src = state.data[idx]
                            val model: Any = if (src.startsWith("/")) File(src) else src
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(model).crossfade(true).build(),
                                    contentDescription = "Page ${idx + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
