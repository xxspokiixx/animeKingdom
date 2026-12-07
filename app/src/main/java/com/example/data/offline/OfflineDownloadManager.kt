package com.example.data.offline

import android.content.Context
import com.example.data.firebase.CloudSyncRepository
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadedEpisodeEntity
import com.example.data.local.DownloadedManhwaChapterEntity
import com.example.data.remote.HttpClientProvider
import com.example.data.remote.MediaRepository
import com.example.model.NotificationCategory
import com.example.model.SubtitleTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

class OfflineDownloadManager(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val mediaRepository: MediaRepository,
    private val cloudSyncRepository: CloudSyncRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val downloadedEpisodes: Flow<List<DownloadedEpisodeEntity>> = downloadDao.observeDownloadedEpisodes()
    val downloadedChapters: Flow<List<DownloadedManhwaChapterEntity>> = downloadDao.observeDownloadedChapters()

    suspend fun downloadManhwaChapter(
        manhwaId: String,
        manhwaTitle: String,
        chapterId: String,
        chapterNumber: String,
        chapterTitle: String,
        coverUrl: String,
        notifyOffline: Boolean,
    ): Result<DownloadedManhwaChapterEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "downloads/manhwa/${sanitize(chapterId)}").apply { mkdirs() }
            val initial = DownloadedManhwaChapterEntity(
                id = chapterId,
                manhwaId = manhwaId,
                manhwaTitle = manhwaTitle,
                chapterNumber = chapterNumber,
                chapterTitle = chapterTitle,
                coverUrl = coverUrl,
                localDirPath = dir.absolutePath,
                pagePathsJson = "[]",
                pageCount = 0,
                status = "DOWNLOADING",
                progressPercent = 5,
            )
            downloadDao.upsertChapter(initial)

            val pageUrls = mediaRepository.fetchManhwaChapterPages(chapterId).getOrThrow()
            if (pageUrls.isEmpty()) error("No readable pages found for chapter $chapterNumber")

            val savedPaths = mutableListOf<String>()
            var totalBytes = 0L

            pageUrls.forEachIndexed { idx, pageUrl ->
                val ext = pageUrl.substringAfterLast('.', "jpg").substringBefore('?').take(5)
                val outFile = File(dir, "page_%03d.%s".format(idx + 1, ext))
                val bytes = downloadFile(pageUrl, outFile)
                totalBytes += bytes
                savedPaths += outFile.absolutePath

                val pct = (((idx + 1).toFloat() / pageUrls.size) * 100).toInt().coerceIn(5, 99)
                downloadDao.upsertChapter(
                    initial.copy(
                        pagePathsJson = json.encodeToString(savedPaths),
                        pageCount = savedPaths.size,
                        totalSizeBytes = totalBytes,
                        progressPercent = pct,
                    )
                )
            }

            val completed = initial.copy(
                pagePathsJson = json.encodeToString(savedPaths),
                pageCount = savedPaths.size,
                totalSizeBytes = totalBytes,
                status = "COMPLETED",
                progressPercent = 100,
                downloadedAt = System.currentTimeMillis(),
            )
            downloadDao.upsertChapter(completed)

            if (notifyOffline) {
                val msg = "$manhwaTitle · Ch. $chapterNumber (${savedPaths.size} pages) saved for offline reading."
                NotificationHelper.showLocalNotification(
                    context,
                    NotificationCategory.OFFLINE_STATUS,
                    "Manhwa Chapter Downloaded",
                    msg,
                )
                cloudSyncRepository.logNotification(
                    type = NotificationCategory.OFFLINE_STATUS,
                    title = "Offline Chapter Ready",
                    message = msg,
                    mediaId = manhwaId,
                )
            }
            completed
        }.onFailure { err ->
            downloadDao.upsertChapter(
                DownloadedManhwaChapterEntity(
                    id = chapterId,
                    manhwaId = manhwaId,
                    manhwaTitle = manhwaTitle,
                    chapterNumber = chapterNumber,
                    chapterTitle = chapterTitle,
                    coverUrl = coverUrl,
                    localDirPath = "",
                    pagePathsJson = "[]",
                    pageCount = 0,
                    status = "FAILED",
                    progressPercent = 0,
                )
            )
            if (notifyOffline) {
                NotificationHelper.showLocalNotification(
                    context,
                    NotificationCategory.OFFLINE_STATUS,
                    "Download Failed",
                    "${manhwaTitle} Ch. $chapterNumber: ${err.message ?: "Network error"}",
                )
            }
        }
    }

    suspend fun downloadAnimeEpisode(
        animeId: String,
        animeTitle: String,
        source: String,
        episodeNumber: Int,
        coverUrl: String,
        streamUrl: String,
        streamReferer: String? = null,
        subtitleTrack: SubtitleTrack?,
        notifyOffline: Boolean,
    ): Result<DownloadedEpisodeEntity> = withContext(Dispatchers.IO) {
        val epId = "${source}_${animeId}_ep$episodeNumber"
        runCatching {
            require(HttpClientProvider.isSafeHttpUrl(streamUrl)) {
                "Direct MP4/stream URL required for offline download."
            }
            val dir = File(context.filesDir, "downloads/anime/${sanitize(epId)}").apply { mkdirs() }
            val videoFile = File(dir, "episode.mp4")

            val initial = DownloadedEpisodeEntity(
                id = epId,
                animeId = animeId,
                animeTitle = animeTitle,
                source = source,
                episodeNumber = episodeNumber,
                coverUrl = coverUrl,
                localVideoPath = videoFile.absolutePath,
                subtitleLang = subtitleTrack?.languageCode?.uppercase() ?: "ES",
                status = "DOWNLOADING",
                progressPercent = 5,
            )
            downloadDao.upsertEpisode(initial)

            val videoBytes = downloadFileWithProgress(streamUrl, videoFile, streamReferer) { pct ->
                downloadDao.upsertEpisode(initial.copy(progressPercent = pct))
            }

            var subPath: String? = null
            if (subtitleTrack != null && HttpClientProvider.isSafeHttpUrl(subtitleTrack.url)) {
                val subExt = if (subtitleTrack.url.contains(".srt", true)) "srt" else "vtt"
                val subFile = File(dir, "subtitles.$subExt")
                runCatching {
                    downloadFile(subtitleTrack.url, subFile)
                    subPath = subFile.absolutePath
                }
            }

            val completed = initial.copy(
                localSubtitlePath = subPath,
                fileSizeBytes = videoBytes,
                status = "COMPLETED",
                progressPercent = 100,
                downloadedAt = System.currentTimeMillis(),
            )
            downloadDao.upsertEpisode(completed)

            if (notifyOffline) {
                val msg = "$animeTitle · Ep. $episodeNumber cached for offline viewing."
                NotificationHelper.showLocalNotification(
                    context,
                    NotificationCategory.OFFLINE_STATUS,
                    "Episode Ready Offline",
                    msg,
                )
                cloudSyncRepository.logNotification(
                    type = NotificationCategory.OFFLINE_STATUS,
                    title = "Offline Episode Ready",
                    message = msg,
                    mediaId = animeId,
                )
            }
            completed
        }.onFailure { err ->
            downloadDao.upsertEpisode(
                DownloadedEpisodeEntity(
                    id = epId,
                    animeId = animeId,
                    animeTitle = animeTitle,
                    source = source,
                    episodeNumber = episodeNumber,
                    coverUrl = coverUrl,
                    localVideoPath = "",
                    status = "FAILED",
                    progressPercent = 0,
                )
            )
            if (notifyOffline) {
                NotificationHelper.showLocalNotification(
                    context,
                    NotificationCategory.OFFLINE_STATUS,
                    "Episode Download Failed",
                    "$animeTitle Ep. $episodeNumber: ${err.message ?: "Stream unavailable"}",
                )
            }
        }
    }

    suspend fun deleteEpisode(entity: DownloadedEpisodeEntity) = withContext(Dispatchers.IO) {
        if (entity.localVideoPath.isNotBlank()) {
            File(entity.localVideoPath).parentFile?.deleteRecursively()
        }
        downloadDao.deleteEpisode(entity.id)
    }

    suspend fun deleteChapter(entity: DownloadedManhwaChapterEntity) = withContext(Dispatchers.IO) {
        if (entity.localDirPath.isNotBlank()) {
            File(entity.localDirPath).deleteRecursively()
        }
        downloadDao.deleteChapter(entity.id)
    }

    fun decodeChapterPagePaths(entity: DownloadedManhwaChapterEntity): List<String> {
        return runCatching { json.decodeFromString<List<String>>(entity.pagePathsJson) }.getOrDefault(emptyList())
    }

    private fun downloadFile(url: String, dest: File): Long {
        val req = Request.Builder().url(url).get().build()
        HttpClientProvider.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("Empty body")
            var total = 0L
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(8192)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        total += read
                    }
                }
            }
            return total
        }
    }

    private suspend fun downloadFileWithProgress(
        url: String,
        dest: File,
        referer: String? = null,
        onProgress: suspend (Int) -> Unit,
    ): Long {
        val reqBuilder = Request.Builder().url(url).get()
        if (!referer.isNullOrBlank() && HttpClientProvider.isSafeHttpUrl(referer)) {
            reqBuilder.header("Referer", referer)
        }
        HttpClientProvider.client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val ct = resp.header("Content-Type").orEmpty().lowercase()
            if (ct.contains("text/html") || ct.contains("mpegurl")) {
                throw IllegalStateException("Select a direct MP4 server (e.g. YourUpload/MP4Upload) to download offline.")
            }
            val body = resp.body ?: throw IllegalStateException("Empty body")
            val contentLength = body.contentLength()
            var total = 0L
            var lastReported = 5
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(16384)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        total += read
                        if (contentLength > 0) {
                            val pct = ((total * 100) / contentLength).toInt().coerceIn(5, 99)
                            if (pct - lastReported >= 10) {
                                lastReported = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
            return total
        }
    }

    private fun sanitize(value: String): String =
        value.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
}
