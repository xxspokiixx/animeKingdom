package com.example.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.ReaderDirection
import com.example.ui.theme.LocalAppStrings
import com.example.ui.tv.isTvDevice
import com.example.ui.viewmodel.KuroStreamViewModel
import com.example.ui.viewmodel.UiState
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManhwaReaderScreen(
    manhwaId: String,
    manhwaTitle: String,
    chapterId: String,
    chapterNumber: String,
    chapterTitle: String,
    coverUrl: String,
    viewModel: KuroStreamViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val isTv = remember(context) { isTvDevice(context) }
    val strings = LocalAppStrings.current
    val pagesState by viewModel.readerPages.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val downloadedChapters by viewModel.downloadedChapters.collectAsStateWithLifecycle()

    val isDownloaded = remember(downloadedChapters, chapterId) {
        downloadedChapters.any { it.id == chapterId && it.status == "COMPLETED" }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var showControls by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val transformState = rememberTransformableState { zoomChange, _, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 3f)
    }

    LaunchedEffect(chapterId) {
        viewModel.loadManhwaChapterPages(chapterId)
        if (isTv) focusRequester.requestFocus()
    }

    val listState = rememberLazyListState()
    val pages = (pagesState as? UiState.Success)?.data.orEmpty()
    val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })

    val currentPageIndex by remember(prefs.parsedReaderDirection, pages.size) {
        derivedStateOf {
            if (prefs.parsedReaderDirection == ReaderDirection.VERTICAL) {
                listState.firstVisibleItemIndex + 1
            } else {
                pagerState.currentPage + 1
            }
        }
    }

    val density = LocalDensity.current
    val scrollStepPx = with(density) { (LocalConfiguration.current.screenHeightDp * 0.28f).dp.toPx() }

    val movePage: (Int) -> Boolean = { delta ->
        if (pages.isEmpty()) {
            false
        } else if (prefs.parsedReaderDirection == ReaderDirection.VERTICAL) {
            // Short scroll increments keep the remote comfortable for reading.
            if (delta > 0 && !listState.canScrollForward) {
                false
            } else if (delta < 0 && !listState.canScrollBackward) {
                false
            } else {
                scope.launch { listState.scroll { scrollBy(delta * scrollStepPx) } }
                true
            }
        } else {
            val target = pagerState.currentPage + delta
            if (target in 0..pages.lastIndex) {
                scope.launch { pagerState.scrollToPage(target) }
                true
            } else {
                false
            }
        }
    }

    Scaffold(
        topBar = {
            if (showControls) TopAppBar(
                title = {
                    Column {
                        Text(manhwaTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(
                            text = "Ch. $chapterNumber · ${if (pages.isNotEmpty()) "$currentPageIndex/${pages.size}" else chapterTitle}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("reader_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val nextDir = if (prefs.parsedReaderDirection == ReaderDirection.VERTICAL) {
                                ReaderDirection.PAGED
                            } else {
                                ReaderDirection.VERTICAL
                            }
                            viewModel.updatePlaybackSettings(
                                speed = prefs.playbackSpeed,
                                subtitleLang = prefs.defaultSubtitleLang,
                                subtitleScale = prefs.subtitleFontScale,
                                readerDirection = nextDir,
                            )
                        },
                        modifier = Modifier.testTag("toggle_reader_direction")
                    ) {
                        Icon(
                            if (prefs.parsedReaderDirection == ReaderDirection.VERTICAL) {
                                Icons.Filled.SwapVert
                            } else {
                                Icons.Filled.SwapHoriz
                            },
                            contentDescription = "Switch reading layout",
                        )
                    }
                    if (isDownloaded) {
                        Icon(
                            Icons.Filled.CloudOff,
                            contentDescription = "Available offline",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .size(22.dp)
                        )
                    } else {
                        IconButton(
                            onClick = {
                                viewModel.downloadManhwaChapter(
                                    manhwaId = manhwaId,
                                    manhwaTitle = manhwaTitle,
                                    chapterId = chapterId,
                                    chapterNumber = chapterNumber,
                                    chapterTitle = chapterTitle,
                                    coverUrl = coverUrl,
                                )
                            },
                            modifier = Modifier.testTag("download_chapter_button")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = "Download chapter offline")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (showControls && pages.isNotEmpty()) {
                LinearProgressIndicator(
                    progress = { (currentPageIndex.toFloat() / pages.size.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .transformable(state = transformState)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                scale = if (scale > 1.2f) 1f else 2f
                            }
                        )
                    }
                    .focusRequester(focusRequester)
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when (event.key) {
                                Key.DirectionUp -> movePage(-1)
                                Key.DirectionDown -> movePage(1)
                                Key.DirectionLeft ->
                                    if (prefs.parsedReaderDirection == ReaderDirection.PAGED) movePage(-1) else false
                                Key.DirectionRight ->
                                    if (prefs.parsedReaderDirection == ReaderDirection.PAGED) movePage(1) else false
                                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                    showControls = !showControls
                                    true
                                }
                                Key.Back -> {
                                    onBack()
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    }
                    .testTag("manhwa_reader_page_container")
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                when (val state = pagesState) {
                    is UiState.Loading -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(10.dp))
                            Text("Loading manhwa panels...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    is UiState.Error -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Text(
                                text = state.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { viewModel.loadManhwaChapterPages(chapterId) }) {
                                Text(strings.retry)
                            }
                        }
                    }

                    is UiState.Success -> {
                        if (prefs.parsedReaderDirection == ReaderDirection.VERTICAL) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("manhwa_vertical_list"),
                            ) {
                                itemsIndexed(state.data, key = { idx, path -> "${idx}_$path" }) { idx, source ->
                                    ManhwaPageImage(
                                        source = source,
                                        pageNumber = idx + 1,
                                        context = context,
                                    )
                                }
                            }
                        } else {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("manhwa_horizontal_pager"),
                            ) { idx ->
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ManhwaPageImage(
                                        source = state.data[idx],
                                        pageNumber = idx + 1,
                                        context = context,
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

@Composable
private fun ManhwaPageImage(
    source: String,
    pageNumber: Int,
    context: android.content.Context,
) {
    val modelData: Any = if (source.startsWith("/")) File(source) else source
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(modelData)
            .crossfade(true)
            .build(),
        contentDescription = "Manhwa page $pageNumber",
        contentScale = ContentScale.FillWidth,
        modifier = Modifier.fillMaxWidth(),
    )
}
