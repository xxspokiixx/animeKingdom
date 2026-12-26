package com.example.ui.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.HttpClientProvider
import com.example.model.SubtitleTrack
import com.example.ui.theme.AnimatedOverlay
import `is`.xyz.mpv.MPVLib
import `is`.xyz.mpv.MPVNode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

data class MpvUiState(
    val isReady: Boolean = false,
    val isPlaying: Boolean = true,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
)

class MpvPlayerController(
    context: Context,
    private val onEngineError: (String) -> Unit,
    private val onPlaybackEnded: () -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val anime4kManager = Anime4KManager(appContext)

    private val _uiState = MutableStateFlow(MpvUiState())
    val uiState: StateFlow<MpvUiState> = _uiState.asStateFlow()

    @Volatile
    private var coreInitialized = false

    @Volatile
    private var released = false

    private var pendingUrl: String? = null
    private var pendingReferer: String? = null
    private var pendingSubtitles: List<SubtitleTrack> = emptyList()
    private var pendingStartPosMs: Long = 0L
    private var pendingSpeed: Float = 1f
    private var pendingSubLang: String = "ES"
    private var pendingSubScale: Float = 1f
    private var pendingFilterConfig: Anime4KFilterConfig = Anime4KFilterConfig()

    private val observer = object : MPVLib.EventObserver {
        override fun eventProperty(property: String) = Unit

        override fun eventProperty(property: String, value: Long) {
            when (property) {
                "video-params/w" -> _uiState.update { it.copy(videoWidth = value.toInt()) }
                "video-params/h" -> _uiState.update { it.copy(videoHeight = value.toInt()) }
            }
        }

        override fun eventProperty(property: String, value: Boolean) {
            when (property) {
                "pause" -> _uiState.update { it.copy(isPlaying = !value) }
                "paused-for-cache" -> _uiState.update { it.copy(isBuffering = value) }
            }
        }

        override fun eventProperty(property: String, value: String) = Unit

        override fun eventProperty(property: String, value: Double) {
            when (property) {
                "time-pos" -> _uiState.update {
                    it.copy(positionMs = (value * 1000.0).toLong().coerceAtLeast(0L))
                }
                "duration" -> _uiState.update {
                    it.copy(durationMs = (value * 1000.0).toLong().coerceAtLeast(0L))
                }
            }
        }

        override fun eventProperty(property: String, value: MPVNode) = Unit

        override fun event(eventId: Int, data: MPVNode) {
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    mainHandler.post {
                        _uiState.update { it.copy(isReady = true, isBuffering = false) }
                        if (pendingStartPosMs > 1500L) {
                            runCatching {
                                MPVLib.setPropertyDouble("time-pos", pendingStartPosMs / 1000.0)
                            }
                            pendingStartPosMs = 0L
                        }
                        pendingSubtitles.forEach { track ->
                            runCatching {
                                MPVLib.command("sub-add", track.url, "auto", track.label, track.languageCode)
                            }
                        }
                    }
                }
                MPVLib.MpvEvent.MPV_EVENT_END_FILE -> {
                    val reason = runCatching { data.get("reason")?.asString() }.getOrNull()
                    if (reason.equals("eof", ignoreCase = true)) {
                        mainHandler.post { if (!released) onPlaybackEnded() }
                        return
                    }
                    val isExplicitStop = reason.equals("stop", ignoreCase = true) ||
                        reason.equals("quit", ignoreCase = true) ||
                        reason.equals("redirect", ignoreCase = true) ||
                        reason.equals("eof", ignoreCase = true)
                    if (!isExplicitStop && (
                            reason.equals("error", ignoreCase = true) ||
                                reason.equals("4", ignoreCase = true) ||
                                !_uiState.value.isReady
                            )
                    ) {
                        mainHandler.post {
                            if (!released) {
                                onEngineError("mpv playback error ($reason)")
                            }
                        }
                    }
                }
            }
        }
    }

    @Synchronized
    fun ensureInitialized(): Boolean {
        if (released) return false
        if (coreInitialized) return true
        return try {
            val cacheDir = File(appContext.cacheDir, "mpv_cache").apply { mkdirs() }.absolutePath
            MPVLib.create(appContext)
            MPVLib.setOptionString("config", "no")
            MPVLib.setOptionString("config-dir", cacheDir)
            MPVLib.setOptionString("gpu-shader-cache-dir", cacheDir)
            MPVLib.setOptionString("icc-cache-dir", cacheDir)
            MPVLib.setOptionString("ytdl", "no")
            MPVLib.setOptionString("load-scripts", "no")
            MPVLib.setOptionString("profile", "fast")
            MPVLib.setOptionString("vo", "null")
            MPVLib.setOptionString("gpu-api", "opengl")
            MPVLib.setOptionString("gpu-context", "android")
            MPVLib.setOptionString("opengl-es", "yes")
            MPVLib.setOptionString("gpu-debug", "no")
            MPVLib.setOptionString("opengl-pbo", "no")
            MPVLib.setOptionString("hwdec", "mediacodec-copy")
            MPVLib.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
            MPVLib.setOptionString("vd-lavc-dr", "auto")
            MPVLib.setOptionString("framedrop", "vo")
            MPVLib.setOptionString("video-sync", "audio")
            MPVLib.setOptionString("force-window", "no")
            MPVLib.setOptionString("idle", "yes")
            MPVLib.setOptionString("cache", "yes")
            MPVLib.setOptionString("demuxer-max-bytes", "67108864")
            MPVLib.setOptionString("demuxer-max-back-bytes", "33554432")
            MPVLib.setOptionString("user-agent", HttpClientProvider.userAgent)
            MPVLib.setOptionString("tls-verify", "no")
            MPVLib.setOptionString("network-timeout", "20")
            MPVLib.setOptionString("slang", "es,spa,en,eng")
            MPVLib.setOptionString("alang", "jpn,ja,es,spa,en,eng")
            MPVLib.setOptionString("sub-auto", "fuzzy")
            MPVLib.setOptionString("sub-border-size", "2.5")
            MPVLib.setOptionString("sub-shadow-offset", "1")
            MPVLib.setOptionString("keep-open", "yes")
            MPVLib.init()

            MPVLib.addObserver(observer)
            MPVLib.observeProperty("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            MPVLib.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            MPVLib.observeProperty("video-params/w", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            MPVLib.observeProperty("video-params/h", MPVLib.MpvFormat.MPV_FORMAT_INT64)

            coreInitialized = true
            applyAnime4K(pendingFilterConfig)
            applySpeed(pendingSpeed)
            applySubtitles(pendingSubLang, pendingSubScale)
            true
        } catch (t: Throwable) {
            mainHandler.post { onEngineError(t.message ?: "libmpv initialization failed") }
            false
        }
    }

    fun attachSurface(surface: Surface, width: Int, height: Int) {
        if (!ensureInitialized()) return
        runCatching {
            MPVLib.attachSurface(surface)
            MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
            MPVLib.setPropertyString("vo", "gpu")
            MPVLib.setPropertyString("vid", "auto")
            pendingUrl?.let { url ->
                loadInternal(url, pendingReferer)
            }
        }.onFailure { err ->
            onEngineError(err.message ?: "mpv surface bind failed")
        }
    }

    fun resizeSurface(width: Int, height: Int) {
        if (!coreInitialized || released) return
        runCatching {
            MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
        }
    }

    fun detachSurface() {
        if (!coreInitialized) return
        runCatching {
            MPVLib.setPropertyBoolean("pause", true)
            MPVLib.setPropertyString("vo", "null")
            MPVLib.detachSurface()
        }
    }

    fun loadMedia(
        url: String,
        referer: String?,
        subtitles: List<SubtitleTrack>,
        startPositionMs: Long,
        speed: Float,
        subtitleLang: String,
        subtitleScale: Float,
        filterConfig: Anime4KFilterConfig,
    ) {
        pendingUrl = url
        pendingReferer = referer
        pendingSubtitles = subtitles
        pendingStartPosMs = startPositionMs
        pendingSpeed = speed
        pendingSubLang = subtitleLang
        pendingSubScale = subtitleScale
        pendingFilterConfig = filterConfig

        if (!coreInitialized) {
            return
        }
        applyAnime4K(filterConfig)
        applySpeed(speed)
        applySubtitles(subtitleLang, subtitleScale)
        loadInternal(url, referer)
    }

    private fun loadInternal(url: String, referer: String?) {
        if (!coreInitialized || released) return
        _uiState.update { it.copy(isReady = false, isBuffering = true, positionMs = 0L, durationMs = 0L) }
        runCatching {
            if (!referer.isNullOrBlank() && HttpClientProvider.isSafeHttpUrl(referer)) {
                MPVLib.setPropertyString("referrer", referer)
            } else {
                MPVLib.setPropertyString("referrer", "")
            }
            MPVLib.setPropertyBoolean("pause", false)
            MPVLib.command("loadfile", url, "replace")
        }.onFailure { err ->
            onEngineError(err.message ?: "mpv loadfile failed")
        }
    }

    fun stopPlayback() {
        if (!coreInitialized || released) return
        pendingUrl = null
        runCatching { MPVLib.command("stop") }
    }

    fun applyAnime4K(config: Anime4KFilterConfig) {
        pendingFilterConfig = config
        if (!coreInitialized || released) return
        val shaderPaths = anime4kManager.buildShaderChain(config)
        runCatching {
            MPVLib.setPropertyString("glsl-shaders", shaderPaths.joinToString(":"))
        }
    }

    fun applySpeed(speed: Float) {
        pendingSpeed = speed
        if (!coreInitialized || released) return
        runCatching {
            MPVLib.setPropertyDouble("speed", speed.toDouble().coerceIn(0.25, 4.0))
        }
    }

    fun applySubtitles(langCode: String, scale: Float) {
        pendingSubLang = langCode
        pendingSubScale = scale
        if (!coreInitialized || released) return
        runCatching {
            if (langCode.equals("OFF", ignoreCase = true)) {
                MPVLib.setPropertyBoolean("sub-visibility", false)
            } else {
                MPVLib.setPropertyBoolean("sub-visibility", true)
                MPVLib.setPropertyString(
                    "slang",
                    if (langCode.equals("ES", true)) "es,spa,en,eng" else "en,eng,es,spa"
                )
            }
            MPVLib.setPropertyDouble("sub-scale", scale.toDouble().coerceIn(0.5, 2.5))
        }
    }

    fun togglePlayPause() {
        if (!coreInitialized || released) return
        runCatching {
            val currentlyPaused = MPVLib.getPropertyBoolean("pause") ?: false
            MPVLib.setPropertyBoolean("pause", !currentlyPaused)
        }
    }

    fun play() {
        if (!coreInitialized || released) return
        runCatching { MPVLib.setPropertyBoolean("pause", false) }
    }

    fun pause() {
        if (!coreInitialized || released) return
        runCatching { MPVLib.setPropertyBoolean("pause", true) }
    }

    fun seekTo(positionMs: Long) {
        if (!coreInitialized || released) return
        runCatching {
            MPVLib.command("seek", "%.2f".format(positionMs.coerceAtLeast(0L) / 1000.0), "absolute")
        }
    }

    fun seekBy(deltaMs: Long) {
        if (!coreInitialized || released) return
        runCatching {
            MPVLib.command("seek", "%.2f".format(deltaMs / 1000.0), "relative")
        }
    }

    @Synchronized
    fun release() {
        if (released) return
        released = true
        if (coreInitialized) {
            coreInitialized = false
            runCatching {
                MPVLib.removeObserver(observer)
                MPVLib.detachSurface()
                MPVLib.destroy()
            }
        }
    }
}

@Composable
fun MpvVideoViewport(
    controller: MpvPlayerController,
    filterConfig: Anime4KFilterConfig,
    controlsVisible: Boolean,
    onControlsVisibilityChange: (Boolean) -> Unit,
    showTouchControls: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val state by controller.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(controlsVisible, state.isPlaying) {
        if (showTouchControls && controlsVisible && state.isPlaying) {
            delay(4000L)
            onControlsVisibilityChange(false)
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            controller.attachSurface(holder.surface, width.coerceAtLeast(1), height.coerceAtLeast(1))
                        }

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                            controller.resizeSurface(width, height)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            controller.detachSurface()
                        }
                    })
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("mpvrx_surface_view"),
        )

        if (state.isBuffering) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Top badge showing active mpvRx + Anime4K shader pipeline; hidden with the player controls
        AnimatedOverlay(
            visible = controlsVisible,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
        ) {
            Surface(
                color = Color(0x990B0D12),
                shape = RoundedCornerShape(8.dp),
            ) {
                val badge = if (filterConfig.mode == Anime4KMode.OFF) {
                    "mpvRx · Original"
                } else {
                    "mpvRx · Anime4K ${filterConfig.mode.shortLabel} (${filterConfig.quality.suffix})"
                }
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        AnimatedOverlay(
            visible = showTouchControls && controlsVisible,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xCC0B0D12))
                        )
                    )
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { controller.seekBy(-10_000L) },
                        modifier = Modifier
                            .background(Color(0x880B0D12), CircleShape)
                            .testTag("mpv_rewind_button"),
                    ) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10s", tint = Color.White)
                    }
                    IconButton(
                        onClick = { controller.togglePlayPause() },
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                            .testTag("mpv_play_pause_button"),
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    IconButton(
                        onClick = { controller.seekBy(10_000L) },
                        modifier = Modifier
                            .background(Color(0x880B0D12), CircleShape)
                            .testTag("mpv_forward_button"),
                    ) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s", tint = Color.White)
                    }
                }

                if (state.durationMs > 0L) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                    ) {
                        val posFloat = state.positionMs.toFloat().coerceIn(0f, state.durationMs.toFloat())
                        Slider(
                            value = posFloat,
                            onValueChange = { controller.seekTo(it.toLong()) },
                            valueRange = 0f..state.durationMs.toFloat().coerceAtLeast(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatPlaybackTime(state.positionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                            Text(
                                text = formatPlaybackTime(state.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatPlaybackTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
