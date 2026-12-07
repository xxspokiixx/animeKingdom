package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloaded_episodes")
data class DownloadedEpisodeEntity(
    @PrimaryKey val id: String,
    val animeId: String,
    val animeTitle: String,
    val source: String,
    val episodeNumber: Int,
    val coverUrl: String,
    val localVideoPath: String,
    val localSubtitlePath: String? = null,
    val subtitleLang: String = "ES",
    val fileSizeBytes: Long = 0L,
    val status: String = "COMPLETED",
    val progressPercent: Int = 100,
    val downloadedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "downloaded_manhwa_chapters")
data class DownloadedManhwaChapterEntity(
    @PrimaryKey val id: String,
    val manhwaId: String,
    val manhwaTitle: String,
    val chapterNumber: String,
    val chapterTitle: String,
    val coverUrl: String,
    val localDirPath: String,
    val pagePathsJson: String,
    val pageCount: Int,
    val totalSizeBytes: Long = 0L,
    val status: String = "COMPLETED",
    val progressPercent: Int = 100,
    val downloadedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cached_catalog")
data class CachedCatalogEntity(
    @PrimaryKey val cacheKey: String,
    val mediaType: String,
    val source: String,
    val jsonPayload: String,
    val cachedAt: Long = System.currentTimeMillis(),
)
