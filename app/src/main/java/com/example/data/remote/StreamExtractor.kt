package com.example.data.remote

import android.util.Base64
import androidx.media3.common.MimeTypes
import com.example.model.SubtitleTrack
import com.example.model.VideoServerOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.jsoup.Jsoup

data class ExtractedStream(
    val directUrl: String?,
    val referer: String?,
    val mimeType: String? = null,
    val subtitles: List<SubtitleTrack> = emptyList(),
)

object StreamExtractor {

    fun inferMimeType(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val lower = url.lowercase()
        return when {
            lower.contains(".m3u8") || lower.contains("/m3u8/") || lower.contains("mime=hls") -> MimeTypes.APPLICATION_M3U8
            lower.contains(".mpd") -> MimeTypes.APPLICATION_MPD
            lower.contains(".mp4") -> MimeTypes.VIDEO_MP4
            else -> null
        }
    }

    suspend fun extractDirectStream(
        embedUrl: String,
        referer: String,
    ): ExtractedStream {
        val cleanEmbed = embedUrl.trim()
        if (cleanEmbed.contains("/m3u8/", ignoreCase = true) ||
            cleanEmbed.endsWith(".mp4", ignoreCase = true) ||
            cleanEmbed.endsWith(".m3u8", ignoreCase = true)
        ) {
            return verifyPlayableCandidate(cleanEmbed, referer, emptyList())
        }

        // Skip attempting HTTP scrape on hosts that strictly decrypt in-browser (e.g. Mega)
        if (cleanEmbed.contains("mega.nz", ignoreCase = true)) {
            return ExtractedStream(null, referer, null, emptyList())
        }

        return runCatching {
            val body = HttpClientProvider.fetchText(cleanEmbed, referer = referer)
            if (body.trimStart().startsWith("#EXTM3U")) {
                return@runCatching ExtractedStream(
                    directUrl = cleanEmbed,
                    referer = referer,
                    mimeType = MimeTypes.APPLICATION_M3U8,
                    subtitles = emptyList(),
                )
            }

            val subtitles = Regex(
                """(https?://[^"'\s\\<>]+\.(?:vtt|srt)(?:\?[^"'\s\\<>]*)?)""",
                RegexOption.IGNORE_CASE,
            ).findAll(body)
                .distinctBy { it.groupValues[1] }
                .mapIndexed { idx, m ->
                    val subUrl = m.groupValues[1]
                    SubtitleTrack(
                        languageCode = if (idx == 0) "es" else "en",
                        label = if (idx == 0) "Español" else "Track ${idx + 1}",
                        url = subUrl,
                        mimeType = if (subUrl.contains(".srt", true)) "application/x-subrip" else "text/vtt",
                    )
                }.toList()

            // 1. YourUpload: <meta property="og:video" ...> or jwplayerOptions { file: '...' }
            if (cleanEmbed.contains("yourupload.com", ignoreCase = true)) {
                val doc = Jsoup.parse(body, cleanEmbed)
                val ogVideo = doc.selectFirst("meta[property=og:video]")?.absUrl("content")?.trim()
                    ?: doc.selectFirst("meta[property=og:video]")?.attr("content")?.trim()
                val jwFile = Regex("""file\s*:\s*['"](https?://[^'"]+\.mp4[^'"]*)['"]""", RegexOption.IGNORE_CASE)
                    .find(body)?.groupValues?.getOrNull(1)
                val resolved = jwFile ?: ogVideo
                if (HttpClientProvider.isSafeHttpUrl(resolved)) {
                    return@runCatching verifyPlayableCandidate(resolved!!, "https://www.yourupload.com/", subtitles)
                }
            }

            // 2. MP4Upload: <video src="...">, <video><source src="..."></video>, or player.src("...")
            if (cleanEmbed.contains("mp4upload.com", ignoreCase = true)) {
                val doc = Jsoup.parse(body, cleanEmbed)
                val videoTagSrc = doc.selectFirst("video[src]")?.absUrl("src")?.trim()?.takeIf { it.isNotBlank() }
                    ?: doc.selectFirst("video source[src]")?.absUrl("src")?.trim()?.takeIf { it.isNotBlank() }
                val mp4Match = videoTagSrc?.takeIf { HttpClientProvider.isSafeHttpUrl(it) }
                    ?: Regex("""(?:src\s*[:=]\s*|player\.src\(\s*)['"](https?://[^'"]+\.mp4[^'"]*)['"]""", RegexOption.IGNORE_CASE)
                        .find(body)?.groupValues?.getOrNull(1)
                if (HttpClientProvider.isSafeHttpUrl(mp4Match)) {
                    return@runCatching verifyPlayableCandidate(mp4Match!!, "https://www.mp4upload.com/", subtitles)
                }
            }

            // 3. Generic HLS / MP4 URL extraction (StreamWish, Filemoon, Voe, JK player, etc.)
            val genericStream = Regex(
                """(https?://[^"'\s\\<>]+\.(?:m3u8|mp4)(?:\?[^"'\s\\<>]*)?)""",
                RegexOption.IGNORE_CASE,
            ).find(body)?.groupValues?.getOrNull(1)

            if (HttpClientProvider.isSafeHttpUrl(genericStream)) {
                return@runCatching verifyPlayableCandidate(genericStream!!, cleanEmbed, subtitles)
            }

            // 4. Base64-encoded HLS / MP4 fields inside JS scripts (e.g. Voe)
            val b64SourceMatch = Regex("""['"](?:hls|mp4|source)['"]\s*:\s*['"]([A-Za-z0-9+/=]{16,})['"]""")
                .find(body)?.groupValues?.getOrNull(1)
            if (!b64SourceMatch.isNullOrBlank()) {
                val decoded = runCatching {
                    String(Base64.decode(b64SourceMatch, Base64.DEFAULT), Charsets.UTF_8)
                }.getOrNull()
                if (HttpClientProvider.isSafeHttpUrl(decoded)) {
                    return@runCatching verifyPlayableCandidate(decoded!!, cleanEmbed, subtitles)
                }
            }

            ExtractedStream(null, cleanEmbed, null, subtitles)
        }.getOrElse { ExtractedStream(null, cleanEmbed, null, emptyList()) }
    }

    private val noRedirectClient by lazy {
        HttpClientProvider.client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /**
     * Probes the candidate direct media URL with proper Referer to confirm:
     * - Host resolves and responds 2xx/206 (prevents feeding dead hosts / UnknownHostException)
     * - Response is not an HTML error/challenge page (prevents UnrecognizedInputFormatException)
     * - For HLS playlists (.m3u8 or /m3u8/), probes the first media/init segment so broken
     *   Cloudflare-blocked segment CDNs (HTTP 403) are rejected before launching the player.
     */
    private suspend fun verifyPlayableCandidate(
        candidateUrl: String,
        referer: String,
        subtitles: List<SubtitleTrack>,
    ): ExtractedStream = withContext(Dispatchers.IO) {
        val buildRequest = { url: String ->
            Request.Builder()
                .url(url)
                .get()
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .apply {
                    if (inferMimeType(url) != MimeTypes.APPLICATION_M3U8) {
                        header("Range", "bytes=0-1023")
                    }
                    if (HttpClientProvider.isSafeHttpUrl(referer)) {
                        header("Referer", referer)
                    }
                }
                .build()
        }

        try {
            HttpClientProvider.client.newCall(buildRequest(candidateUrl)).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    return@withContext ExtractedStream(null, referer, null, subtitles)
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val sniffBytes = resp.body?.source()?.let { source ->
                    source.request(16_384)
                    val buf = source.buffer.clone()
                    val len = minOf(buf.size, 16_384L).toInt()
                    if (len > 0) buf.readByteArray(len.toLong()) else ByteArray(0)
                } ?: ByteArray(0)

                val sniffText = String(sniffBytes, Charsets.UTF_8).trimStart()
                val looksLikeHls = sniffText.startsWith("#EXTM3U") ||
                    contentType.contains("mpegurl") ||
                    inferMimeType(candidateUrl) == MimeTypes.APPLICATION_M3U8

                val looksLikeHtml = !looksLikeHls && (
                    contentType.contains("text/html") ||
                        sniffText.startsWith("<!doctype", ignoreCase = true) ||
                        sniffText.startsWith("<html", ignoreCase = true)
                    )

                if (looksLikeHtml) {
                    return@withContext ExtractedStream(null, referer, null, subtitles)
                }

                if (looksLikeHls) {
                    val playlistOk = verifyHlsFirstSegment(
                        playlistUrl = resp.request.url.toString(),
                        playlistText = sniffText,
                        referer = referer,
                        depth = 0,
                    )
                    if (!playlistOk) {
                        return@withContext ExtractedStream(null, referer, null, subtitles)
                    }
                }

                val resolvedMime = when {
                    looksLikeHls -> MimeTypes.APPLICATION_M3U8
                    contentType.contains("mp4") || contentType.contains("video/") -> MimeTypes.VIDEO_MP4
                    else -> inferMimeType(candidateUrl)
                }

                ExtractedStream(
                    directUrl = candidateUrl,
                    referer = referer,
                    mimeType = resolvedMime,
                    subtitles = subtitles,
                )
            }
        } catch (_: javax.net.ssl.SSLException) {
            // Valid initial host (e.g. vidcache.net:8161) may 302 to an edge CDN node with an expired cert;
            // allow mpvRx (libmpv) to play the verified redirect target directly.
            val redirectTarget = runCatching {
                noRedirectClient.newCall(buildRequest(candidateUrl)).execute().use { resp ->
                    if (resp.isRedirect) {
                        val loc = resp.header("Location")
                        if (HttpClientProvider.isSafeHttpUrl(loc) && inferMimeType(loc) != null) loc else null
                    } else null
                }
            }.getOrNull()

            if (redirectTarget != null) {
                ExtractedStream(
                    directUrl = redirectTarget,
                    referer = referer,
                    mimeType = inferMimeType(redirectTarget) ?: MimeTypes.VIDEO_MP4,
                    subtitles = subtitles,
                )
            } else {
                ExtractedStream(null, referer, null, subtitles)
            }
        } catch (_: Throwable) {
            ExtractedStream(null, referer, null, subtitles)
        }
    }

    private fun verifyHlsFirstSegment(
        playlistUrl: String,
        playlistText: String,
        referer: String,
        depth: Int,
    ): Boolean {
        if (depth > 2) return true
        val lines = playlistText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val baseHttpUrl = playlistUrl.toHttpUrlOrNull() ?: return true

        // Check master playlist variant first
        val variantLine = lines.firstOrNull { !it.startsWith("#") && it.contains(".m3u8", ignoreCase = true) }
        if (variantLine != null && lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            val variantUrl = baseHttpUrl.resolve(variantLine)?.toString() ?: return true
            val req = Request.Builder().url(variantUrl).get().header("Accept", "*/*").apply {
                if (HttpClientProvider.isSafeHttpUrl(referer)) header("Referer", referer)
            }.build()
            return HttpClientProvider.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val variantBody = resp.body?.string().orEmpty()
                verifyHlsFirstSegment(resp.request.url.toString(), variantBody, referer, depth + 1)
            }
        }

        // Check #EXT-X-MAP:URI="..." or first media segment URI
        val mapUri = lines.firstNotNullOfOrNull { line ->
            if (line.startsWith("#EXT-X-MAP:")) {
                Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
            } else null
        }
        val firstSegLine = mapUri ?: lines.firstOrNull { !it.startsWith("#") } ?: return true
        val segUrl = baseHttpUrl.resolve(firstSegLine)?.toString() ?: return true
        if (!HttpClientProvider.isSafeHttpUrl(segUrl)) return false

        val segReq = Request.Builder()
            .url(segUrl)
            .get()
            .header("Range", "bytes=0-127")
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .apply {
                if (HttpClientProvider.isSafeHttpUrl(referer)) header("Referer", referer)
            }
            .build()

        return runCatching {
            HttpClientProvider.client.newCall(segReq).execute().use { segResp ->
                if (!segResp.isSuccessful && segResp.code != 206) {
                    return@use false
                }
                val segSnippet = segResp.body?.source()?.let { src ->
                    src.request(128)
                    val clone = src.buffer.clone()
                    val len = minOf(clone.size, 128L).toInt()
                    if (len > 0) String(clone.readByteArray(len.toLong()), Charsets.UTF_8).trimStart() else ""
                }.orEmpty()
                val isChallengeHtml = segSnippet.startsWith("<!doctype", ignoreCase = true) ||
                    segSnippet.startsWith("<html", ignoreCase = true)
                !isChallengeHtml
            }
        }.getOrDefault(false)
    }

    fun isDirectMediaPlaylistOrFile(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains(".m3u8") || lower.contains("/m3u8/") || lower.endsWith(".mp4")
    }

    fun prioritizeServers(servers: List<VideoServerOption>): List<VideoServerOption> {
        return servers.sortedWith(
            compareByDescending<VideoServerOption> { !it.directStreamUrl.isNullOrBlank() }
                .thenByDescending { !isDirectMediaPlaylistOrFile(it.embedUrl) }
                .thenByDescending { !it.serverName.contains("mega", ignoreCase = true) }
        )
    }
}
