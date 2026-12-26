package com.example.ui.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import com.example.data.remote.HttpClientProvider
import com.example.data.remote.StreamExtractor
import com.example.model.AnimeSource
import com.example.model.VideoServerOption
import com.example.model.WatchStatus
import com.example.ui.theme.AnimatedOverlay
import com.example.ui.theme.KuroMotion
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import java.io.File

enum class PlayerEngineMode {
    MPVRX,
    EXOPLAYER,
    WEB_EMBED,
}

@Composable
internal fun PlayerFullscreenEffect(enabled: Boolean) {
    val context = LocalContext.current
    DisposableEffect(enabled, context) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        if (activity == null) {
            onDispose { }
        } else {
            val originalOrientation = activity.requestedOrientation
            val window = activity.window
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            if (enabled) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                activity.requestedOrientation = originalOrientation
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

internal fun Activity.setPlayerKeepScreenOn(enabled: Boolean) {
    val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
    if (enabled) window.addFlags(flag) else window.clearFlags(flag)
}

@Composable
internal fun PlayerKeepScreenOnEffect() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        activity?.setPlayerKeepScreenOn(true)
        onDispose {
            activity?.setPlayerKeepScreenOn(false)
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@OptIn(UnstableApi::class)
@Composable
fun AnimePlayerScreen(
    animeId: String,
    animeTitle: String,
    sourceName: String,
    episodeNumber: Int,
    coverUrl: String,
    viewModel: KuroStreamViewModel,
    onBack: () -> Unit,
    onPlayNextEpisode: (Int) -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val source = AnimeSource.fromRaw(sourceName)
    val episodeSlug = "$animeId-$episodeNumber"

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val serversState by viewModel.episodeServers.collectAsStateWithLifecycle()
    val downloadedEpisodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle()
    val isOffline by viewModel.isEffectiveOffline.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()

    val localEpisode = remember(downloadedEpisodes, animeId, sourceName, episodeNumber) {
        downloadedEpisodes.firstOrNull {
            it.animeId == animeId && it.source == sourceName && it.episodeNumber == episodeNumber && it.status == "COMPLETED"
        }
    }

    var selectedServerIdx by remember(episodeSlug) { mutableIntStateOf(0) }
    var preferredNativeEngine by remember { mutableStateOf(PlayerEngineMode.MPVRX) }
    var activeEngine by remember(episodeSlug) { mutableStateOf(PlayerEngineMode.MPVRX) }
    var filterConfig by remember { mutableStateOf(Anime4KFilterConfig()) }
    var playbackSpeed by remember(prefs.playbackSpeed) { mutableFloatStateOf(prefs.playbackSpeed.toFloat()) }
    var subtitleLang by remember(prefs.defaultSubtitleLang) { mutableStateOf(prefs.defaultSubtitleLang) }
    var subtitleScale by remember(prefs.subtitleFontScale) { mutableFloatStateOf(prefs.subtitleFontScale.toFloat()) }
    var isFullscreen by remember(episodeSlug) { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var backHintVisible by remember { mutableStateOf(false) }

    LaunchedEffect(backHintVisible) {
        if (backHintVisible) {
            delay(KuroMotion.HiddenHintMs)
            backHintVisible = false
        }
    }
    val videoFocusRequester = remember { FocusRequester() }

    val watchlistDocId = remember(animeId, sourceName) {
        "ANIME_${sourceName}_$animeId".replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
    }
    val existingWatchItem = (watchlistState as? UiState.Success)?.data?.firstOrNull { it.id == watchlistDocId }
    val animeDetailState by viewModel.selectedAnimeDetail.collectAsStateWithLifecycle()
    val animeDetail = (animeDetailState as? UiState.Success)?.data
        ?.takeIf { it.id == animeId && it.source == sourceName }
    val nextEpisodeNumber = NextEpisodeSupport.nextEpisodeNumber(animeDetail, episodeNumber)
    val playNext = rememberUpdatedState {
        nextEpisodeNumber?.let(onPlayNextEpisode)
    }

    LaunchedEffect(animeId, sourceName) {
        val loaded = (viewModel.selectedAnimeDetail.value as? UiState.Success)?.data
        if (loaded?.id != animeId || loaded.source != sourceName) {
            viewModel.loadAnimeDetail(source, animeId)
        }
    }

    LaunchedEffect(episodeSlug, source, localEpisode, isOffline) {
        selectedServerIdx = 0
        activeEngine = preferredNativeEngine
        if (localEpisode == null && !isOffline) {
            viewModel.loadEpisodeServers(source, episodeSlug)
        }
    }

    LaunchedEffect(episodeSlug) {
        videoFocusRequester.requestFocus()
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
        if (fromMpvError && activeServer?.directStreamUrl != null && preferredNativeEngine == PlayerEngineMode.MPVRX) {
            preferredNativeEngine = PlayerEngineMode.EXOPLAYER
            activeEngine = PlayerEngineMode.EXOPLAYER
        } else if (htmlEmbedIdx >= 0) {
            selectedServerIdx = htmlEmbedIdx
            activeEngine = PlayerEngineMode.WEB_EMBED
        } else if (activeServer != null && !StreamExtractor.isDirectMediaPlaylistOrFile(activeServer.embedUrl)) {
            activeEngine = PlayerEngineMode.WEB_EMBED
        }
    }

    val mpvController = remember(context) {
        MpvPlayerController(
            context = context,
            onEngineError = { switchToFallbackServerOrEmbed(fromMpvError = true) },
            onPlaybackEnded = { playNext.value() },
        )
    }
    val mpvUiState by mpvController.uiState.collectAsStateWithLifecycle()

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

    // Auto-fallback to next playable server or safe HTML WebView embed if ExoPlayer hits a stream error
    DisposableEffect(exoPlayer, servers, selectedServerIdx, activeEngine) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && activeEngine == PlayerEngineMode.EXOPLAYER) {
                    playNext.value()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                if (activeEngine == PlayerEngineMode.EXOPLAYER) {
                    switchToFallbackServerOrEmbed(fromMpvError = false)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        onDispose {
            val pos = if (activeEngine == PlayerEngineMode.MPVRX) {
                mpvUiState.positionMs
            } else {
                exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            if (existingWatchItem != null && pos > 0L) {
                viewModel.syncPlaybackProgress(
                    itemId = existingWatchItem.id,
                    progress = episodeNumber.toLong(),
                    positionMs = pos,
                    status = WatchStatus.WATCHING,
                )
            }
            mpvController.release()
            exoPlayer.release()
        }
    }

    // Load stream into active player (mpvRx or ExoPlayer)
    LaunchedEffect(localEpisode, activeServer, activeEngine, subtitleLang) {
        if (activeEngine == PlayerEngineMode.WEB_EMBED && localEpisode == null) {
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
                activeEngine = PlayerEngineMode.WEB_EMBED
            }
        }

        if (resolvedUrl == null) return@LaunchedEffect

        val savedPos = if (existingWatchItem?.progress == episodeNumber.toLong()) {
            existingWatchItem.playbackPositionMs.coerceAtLeast(0L)
        } else 0L

        if (activeEngine == PlayerEngineMode.MPVRX) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            val mpvUri = if (localEpisode != null) resolvedUrl else resolvedUrl
            mpvController.loadMedia(
                url = mpvUri,
                referer = resolvedReferer,
                subtitles = tracks,
                startPositionMs = savedPos,
                speed = playbackSpeed,
                subtitleLang = subtitleLang,
                subtitleScale = subtitleScale,
                filterConfig = filterConfig,
            )
        } else if (activeEngine == PlayerEngineMode.EXOPLAYER) {
            mpvController.stopPlayback()
            val mediaUri = if (localEpisode != null) Uri.fromFile(File(resolvedUrl)) else Uri.parse(resolvedUrl)
            val subConfigs = mutableListOf<MediaItem.SubtitleConfiguration>()

            if (localEpisode != null) {
                val subPath = localEpisode.localSubtitlePath
                if (!subPath.isNullOrBlank() && File(subPath).exists() && subtitleLang != "OFF") {
                    val mime = if (subPath.endsWith(".srt", true)) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT
                    subConfigs += MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(File(subPath)))
                        .setMimeType(mime)
                        .setLanguage(localEpisode.subtitleLang.lowercase())
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                }
            } else {
                httpDataSourceFactory.setDefaultRequestProperties(
                    buildMap {
                        if (HttpClientProvider.isSafeHttpUrl(resolvedReferer)) {
                            put("Referer", resolvedReferer!!)
                        }
                        put("User-Agent", HttpClientProvider.userAgent)
                    }
                )
                if (subtitleLang != "OFF") {
                    tracks.forEach { track ->
                        val mime = if (track.mimeType.contains("subrip")) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT
                        subConfigs += MediaItem.SubtitleConfiguration.Builder(Uri.parse(track.url))
                            .setMimeType(mime)
                            .setLanguage(track.languageCode)
                            .setLabel(track.label)
                            .setSelectionFlags(
                                if (track.languageCode.equals(subtitleLang, true)) C.SELECTION_FLAG_DEFAULT else 0
                            )
                            .build()
                    }
                }
            }

            val itemBuilder = MediaItem.Builder()
                .setUri(mediaUri)
                .setSubtitleConfigurations(subConfigs)
            if (localEpisode == null && !resolvedMime.isNullOrBlank()) {
                itemBuilder.setMimeType(resolvedMime)
            }
            exoPlayer.setMediaItem(itemBuilder.build())
            exoPlayer.prepare()
            if (savedPos > 0L) exoPlayer.seekTo(savedPos)
            exoPlayer.setPlaybackSpeed(playbackSpeed)
            exoPlayer.playWhenReady = true
        }
    }

    // Live apply Anime4K shader filters, playback speed, and subtitle scale
    LaunchedEffect(filterConfig) {
        mpvController.applyAnime4K(filterConfig)
    }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
        mpvController.applySpeed(playbackSpeed)
    }

    LaunchedEffect(subtitleLang, subtitleScale) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        if (subtitleLang == "OFF") {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            builder.setPreferredTextLanguage(subtitleLang.lowercase())
        }
        exoPlayer.trackSelectionParameters = builder.build()
        mpvController.applySubtitles(subtitleLang, subtitleScale)
    }

    LaunchedEffect(existingWatchItem?.id, activeEngine) {
        while (true) {
            delay(15_000L)
            val isActivelyPlaying = if (activeEngine == PlayerEngineMode.MPVRX) {
                mpvUiState.isPlaying
            } else {
                exoPlayer.isPlaying
            }
            val pos = if (activeEngine == PlayerEngineMode.MPVRX) {
                mpvUiState.positionMs
            } else {
                exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            if (existingWatchItem != null && isActivelyPlaying && pos > 0L) {
                viewModel.syncPlaybackProgress(
                    itemId = existingWatchItem.id,
                    progress = episodeNumber.toLong(),
                    positionMs = pos,
                    status = WatchStatus.WATCHING,
                )
            }
        }
    }

    PlayerFullscreenEffect(isFullscreen)
    PlayerKeepScreenOnEffect()

    Scaffold(
        topBar = {
            if (!isFullscreen) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = animeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                            )
                            Text(
                                text = "${source.label} · Episode $episodeNumber",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (localEpisode != null) {
                            AssistChip(
                                onClick = {},
                                label = { Text("OFFLINE") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.CloudOff,
                                        contentDescription = "Playing from offline vault",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
        }
    ) { padding ->
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (isFullscreen) Modifier else Modifier.padding(padding))
                .then(if (isFullscreen) Modifier else Modifier.verticalScroll(scrollState)),
        ) {
            // Video Viewport (with D-Pad support for TV / Remote controls)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isFullscreen) Modifier.fillMaxSize() else Modifier.aspectRatio(16f / 9f))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        showControls = !showControls
                        backHintVisible = false
                    }
                    .focusRequester(videoFocusRequester)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) {
                            false
                        } else if (event.key == Key.Back) {
                            if (showControls) {
                                showControls = false
                                backHintVisible = true
                            } else {
                                backHintVisible = false
                                onBack()
                            }
                            true
                        } else if (event.key == Key.MediaNext && nextEpisodeNumber != null) {
                            playNext.value()
                            true
                        } else if (activeEngine != PlayerEngineMode.WEB_EMBED) {
                            when (event.key) {
                                Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar -> {
                                    if (activeEngine == PlayerEngineMode.MPVRX) {
                                        mpvController.togglePlayPause()
                                    } else {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    }
                                    true
                                }
                                Key.DirectionLeft, Key.MediaRewind -> {
                                    if (activeEngine == PlayerEngineMode.MPVRX) {
                                        mpvController.seekBy(-10_000L)
                                    } else {
                                        exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                    }
                                    true
                                }
                                Key.DirectionRight, Key.MediaFastForward -> {
                                    if (activeEngine == PlayerEngineMode.MPVRX) {
                                        mpvController.seekBy(10_000L)
                                    } else {
                                        val dur = exoPlayer.duration.coerceAtLeast(0L)
                                        exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(dur))
                                    }
                                    true
                                }
                                else -> false
                            }
                        } else false
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    localEpisode == null && isOffline -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                Icons.Filled.CloudOff,
                                contentDescription = "Offline unavailable",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                strings.offlineViewingDesc,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    localEpisode == null && serversState is UiState.Loading -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${source.label}...",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }

                    localEpisode == null && serversState is UiState.Error -> {
                        val msg = (serversState as UiState.Error).message
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { viewModel.loadEpisodeServers(source, episodeSlug) }) {
                                Text(strings.retryStream)
                            }
                        }
                    }

                    localEpisode == null && servers.isEmpty() -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(20.dp)
                        ) {
                            Text("No video servers found for this episode.", color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { viewModel.loadEpisodeServers(source, episodeSlug) }) {
                                Text(strings.retryStream)
                            }
                        }
                    }

                    activeEngine == PlayerEngineMode.WEB_EMBED && activeServer != null && localEpisode == null -> {
                        SandboxedStreamWebView(
                            embedUrl = activeServer.embedUrl,
                            referer = activeServer.streamReferer ?: source.baseUrl,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    activeEngine == PlayerEngineMode.MPVRX -> {
                        MpvVideoViewport(
                            controller = mpvController,
                            filterConfig = filterConfig,
                            controlsVisible = showControls,
                            onControlsVisibilityChange = { showControls = it },
                            showTouchControls = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    else -> {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = true
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                }
                            },
                            update = { playerView ->
                                playerView.subtitleView?.apply {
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
                                    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * subtitleScale)
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("exoplayer_view"),
                        )
                    }
                }

                AnimatedOverlay(
                    visible = showControls && !isFullscreen,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                ) {
                    Button(
                        onClick = { isFullscreen = !isFullscreen },
                        modifier = Modifier.testTag("player_fullscreen_toggle"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text("Fullscreen")
                    }
                }
                AnimatedOverlay(
                    visible = showControls && nextEpisodeNumber != null,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp),
                ) {
                    Button(
                        onClick = { playNext.value() },
                        modifier = Modifier.testTag("player_play_next_overlay"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(Icons.Filled.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.playNext)
                    }
                }
                AnimatedOverlay(
                    visible = backHintVisible && !showControls,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                ) {
                    Text(
                        text = "Press Back again to exit",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .background(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("player_back_hint"),
                    )
                }
            }

            if (!isFullscreen) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (nextEpisodeNumber != null) {
                    Button(
                        onClick = { playNext.value() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_play_next_button"),
                    ) {
                        Icon(Icons.Filled.SkipNext, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("${strings.playNext} · Ep. $nextEpisodeNumber")
                    }
                }

                // Player Engine & Anime4K Quality Filters (mpvRx)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = strings.playerEngineTitle,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.playerEngineTitle, style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = activeEngine == PlayerEngineMode.MPVRX,
                                onClick = {
                                    if (localEpisode != null || activeServer?.directStreamUrl != null) {
                                        preferredNativeEngine = PlayerEngineMode.MPVRX
                                        activeEngine = PlayerEngineMode.MPVRX
                                    }
                                },
                                enabled = localEpisode != null || activeServer?.directStreamUrl != null,
                                label = { Text(strings.engineMpvRx) },
                                modifier = Modifier.testTag("engine_mpvrx_chip"),
                            )
                            FilterChip(
                                selected = activeEngine == PlayerEngineMode.EXOPLAYER,
                                onClick = {
                                    if (localEpisode != null || activeServer?.directStreamUrl != null) {
                                        preferredNativeEngine = PlayerEngineMode.EXOPLAYER
                                        activeEngine = PlayerEngineMode.EXOPLAYER
                                    }
                                },
                                enabled = localEpisode != null || activeServer?.directStreamUrl != null,
                                label = { Text(strings.engineExoPlayer) },
                                modifier = Modifier.testTag("engine_exoplayer_chip"),
                            )
                            if (localEpisode == null && activeServer != null && !StreamExtractor.isDirectMediaPlaylistOrFile(activeServer.embedUrl)) {
                                FilterChip(
                                    selected = activeEngine == PlayerEngineMode.WEB_EMBED,
                                    onClick = { activeEngine = PlayerEngineMode.WEB_EMBED },
                                    label = { Text(strings.engineWebEmbed) },
                                    modifier = Modifier.testTag("engine_web_chip"),
                                )
                            }
                        }

                        if (activeEngine == PlayerEngineMode.MPVRX) {
                            Spacer(Modifier.height(14.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Tune,
                                    contentDescription = strings.anime4kFiltersTitle,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.anime4kFiltersTitle, style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Anime4KMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = filterConfig.mode == mode,
                                        onClick = { filterConfig = filterConfig.copy(mode = mode) },
                                        label = { Text(mode.shortLabel) },
                                        modifier = Modifier.testTag("anime4k_mode_${mode.name}"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    )
                                }
                            }

                            if (filterConfig.mode != Anime4KMode.OFF && filterConfig.mode != Anime4KMode.ARTCNN) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = strings.anime4kQualityLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Anime4KQuality.entries.forEach { q ->
                                        FilterChip(
                                            selected = filterConfig.quality == q,
                                            onClick = { filterConfig = filterConfig.copy(quality = q) },
                                            label = { Text("${q.name.lowercase().replaceFirstChar { it.uppercase() }} (${q.suffix})") },
                                            modifier = Modifier.testTag("anime4k_quality_${q.suffix}"),
                                        )
                                    }
                                    FilterChip(
                                        selected = filterConfig.darken,
                                        onClick = { filterConfig = filterConfig.copy(darken = !filterConfig.darken) },
                                        label = { Text(strings.filterDarken) },
                                        modifier = Modifier.testTag("anime4k_darken_chip"),
                                    )
                                    FilterChip(
                                        selected = filterConfig.thin,
                                        onClick = { filterConfig = filterConfig.copy(thin = !filterConfig.thin) },
                                        label = { Text(strings.filterThin) },
                                        modifier = Modifier.testTag("anime4k_thin_chip"),
                                    )
                                    FilterChip(
                                        selected = filterConfig.deblur,
                                        onClick = { filterConfig = filterConfig.copy(deblur = !filterConfig.deblur) },
                                        label = { Text(strings.filterDeblur) },
                                        modifier = Modifier.testTag("anime4k_deblur_chip"),
                                    )
                                }
                            }
                        }
                    }
                }

                // Playback Speed Control Card (Accessibility)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Speed,
                                contentDescription = "Playback speed",
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.playbackSpeed, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = "%.2fx".format(playbackSpeed),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val speedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            speedOptions.forEach { spd ->
                                val selected = kotlin.math.abs(playbackSpeed - spd) < 0.01f
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        playbackSpeed = spd
                                        viewModel.updatePlaybackSettings(
                                            speed = spd.toDouble(),
                                            subtitleLang = subtitleLang,
                                            subtitleScale = subtitleScale.toDouble(),
                                            readerDirection = prefs.parsedReaderDirection,
                                        )
                                    },
                                    label = { Text("${spd}x") },
                                    modifier = Modifier.testTag("speed_chip_${spd}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                    )
                                )
                            }
                        }
                    }
                }

                // Integrated Subtitles Control Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (subtitleLang == "OFF") Icons.Filled.SubtitlesOff else Icons.Filled.ClosedCaption,
                                contentDescription = "Subtitles",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.integratedSubtitles, style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ES" to "Español", "EN" to "English", "OFF" to "Off").forEach { (code, label) ->
                                FilterChip(
                                    selected = subtitleLang == code,
                                    onClick = {
                                        subtitleLang = code
                                        viewModel.updatePlaybackSettings(
                                            speed = playbackSpeed.toDouble(),
                                            subtitleLang = code,
                                            subtitleScale = subtitleScale.toDouble(),
                                            readerDirection = prefs.parsedReaderDirection,
                                        )
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("subtitle_chip_$code"),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "${strings.subtitleSize}: ${(subtitleScale * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = subtitleScale,
                            onValueChange = { subtitleScale = it },
                            onValueChangeFinished = {
                                viewModel.updatePlaybackSettings(
                                    speed = playbackSpeed.toDouble(),
                                    subtitleLang = subtitleLang,
                                    subtitleScale = subtitleScale.toDouble(),
                                    readerDirection = prefs.parsedReaderDirection,
                                )
                            },
                            valueRange = 0.75f..1.75f,
                        )
                    }
                }

                // Source Servers & Offline Download Actions
                if (servers.isNotEmpty() && localEpisode == null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Language,
                                    contentDescription = "Stream servers",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("${source.label} Servers", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                servers.forEachIndexed { idx, srv ->
                                    FilterChip(
                                        selected = idx == selectedServerIdx,
                                        onClick = {
                                            selectedServerIdx = idx
                                            activeEngine = if (srv.directStreamUrl != null) {
                                                preferredNativeEngine
                                            } else {
                                                PlayerEngineMode.WEB_EMBED
                                            }
                                        },
                                        label = {
                                            Text("${srv.serverName} (${srv.audioLang})")
                                        }
                                    )
                                }
                            }

                            val downloadableUrl = activeServer?.directStreamUrl
                            if (downloadableUrl != null) {
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        viewModel.downloadAnimeEpisode(
                                            animeId = animeId,
                                            animeTitle = animeTitle,
                                            source = sourceName,
                                            episodeNumber = episodeNumber,
                                            coverUrl = coverUrl,
                                            streamUrl = downloadableUrl,
                                            streamReferer = activeServer.streamReferer ?: activeServer.embedUrl,
                                            subtitleTrack = activeServer.subtitles.firstOrNull(),
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("download_episode_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.secondary,
                                    )
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.downloadEpisodeOffline)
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SandboxedStreamWebView(
    embedUrl: String,
    referer: String? = null,
    modifier: Modifier = Modifier,
) {
    if (!HttpClientProvider.isSafeHttpUrl(embedUrl)) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("Blocked unsafe stream URL", color = MaterialTheme.colorScheme.error)
        }
        return
    }
    val embedHost = remember(embedUrl) { Uri.parse(embedUrl).host?.lowercase().orEmpty() }
    val headers = remember(referer) {
        buildMap {
            if (!referer.isNullOrBlank() && HttpClientProvider.isSafeHttpUrl(referer)) {
                put("Referer", referer)
            }
        }
    }
    var lastRequestedUrl by remember { mutableStateOf("") }
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(this, true)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.userAgentString = HttpClientProvider.userAgent
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val url = request?.url?.toString() ?: return true
                        if (!HttpClientProvider.isSafeHttpUrl(url)) return true
                        // Block user-tapped ad overlay redirects leaving the embed host, while allowing 302 CDN redirects
                        val reqHost = request.url?.host?.lowercase().orEmpty()
                        if (request.isForMainFrame && request.hasGesture() && embedHost.isNotBlank() && !reqHost.endsWith(embedHost)) {
                            return true
                        }
                        return false
                    }
                }
                lastRequestedUrl = embedUrl
                loadUrl(embedUrl, headers)
            }
        },
        update = { webView ->
            if (lastRequestedUrl != embedUrl) {
                lastRequestedUrl = embedUrl
                webView.loadUrl(embedUrl, headers)
            }
        },
        modifier = modifier,
    )
}
