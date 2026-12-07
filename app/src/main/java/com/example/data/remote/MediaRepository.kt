package com.example.data.remote

import com.example.data.local.CachedCatalogEntity
import com.example.data.local.CatalogCacheDao
import com.example.model.AnimeDetail
import com.example.model.AnimeItem
import com.example.model.AnimeSource
import com.example.model.ManhwaDetail
import com.example.model.ManhwaItem
import com.example.model.MediaType
import com.example.model.VideoServerOption
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MediaRepository(
    private val cacheDao: CatalogCacheDao,
    private val animeFlvScraper: AnimeFlvScraper = AnimeFlvScraper(),
    private val tioAnimeScraper: TioAnimeScraper = TioAnimeScraper(),
    private val jkAnimeScraper: JkAnimeScraper = JkAnimeScraper(),
    private val mangaDexClient: MangaDexManhwaClient = MangaDexManhwaClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun loadAnimeFeed(source: AnimeSource, offlineMode: Boolean): Result<List<AnimeItem>> {
        val cacheKey = "anime_feed_${source.name}"
        if (offlineMode) {
            return loadCachedAnime(cacheKey)
        }
        return runCatching {
            val fresh = when (source) {
                AnimeSource.TIOANIME -> tioAnimeScraper.fetchLatestAndTrending()
                AnimeSource.JKANIME -> jkAnimeScraper.fetchLatestAndTrending()
                else -> animeFlvScraper.fetchLatestAndTrending()
            }
            if (fresh.isNotEmpty()) {
                cacheDao.putCached(
                    CachedCatalogEntity(
                        cacheKey = cacheKey,
                        mediaType = MediaType.ANIME.name,
                        source = source.name,
                        jsonPayload = json.encodeToString(fresh),
                    )
                )
            }
            fresh
        }.recoverCatching { err ->
            val cached = loadCachedAnime(cacheKey).getOrNull()
            if (!cached.isNullOrEmpty()) cached else throw err
        }
    }

    suspend fun searchAnime(source: AnimeSource, query: String): Result<List<AnimeItem>> = runCatching {
        when (source) {
            AnimeSource.TIOANIME -> tioAnimeScraper.searchAnime(query)
            AnimeSource.JKANIME -> jkAnimeScraper.searchAnime(query)
            else -> animeFlvScraper.searchAnime(query)
        }
    }

    suspend fun fetchAnimeDetail(source: AnimeSource, slug: String): Result<AnimeDetail> {
        val cacheKey = "anime_detail_${source.name}_$slug"
        return runCatching {
            val detail = when (source) {
                AnimeSource.TIOANIME -> tioAnimeScraper.fetchAnimeDetail(slug)
                AnimeSource.JKANIME -> jkAnimeScraper.fetchAnimeDetail(slug)
                else -> animeFlvScraper.fetchAnimeDetail(slug)
            }
            cacheDao.putCached(
                CachedCatalogEntity(
                    cacheKey = cacheKey,
                    mediaType = MediaType.ANIME.name,
                    source = source.name,
                    jsonPayload = json.encodeToString(detail),
                )
            )
            detail
        }.recoverCatching { err ->
            val cached = cacheDao.getCached(cacheKey)
                ?.let { json.decodeFromString<AnimeDetail>(it.jsonPayload) }
            cached ?: throw err
        }
    }

    suspend fun fetchEpisodeServers(source: AnimeSource, episodeSlug: String): Result<List<VideoServerOption>> =
        runCatching {
            when (source) {
                AnimeSource.TIOANIME -> tioAnimeScraper.fetchEpisodeServers(episodeSlug)
                AnimeSource.JKANIME -> jkAnimeScraper.fetchEpisodeServers(episodeSlug)
                else -> animeFlvScraper.fetchEpisodeServers(episodeSlug)
            }
        }

    suspend fun loadManhwaFeed(allowMature: Boolean, offlineMode: Boolean): Result<List<ManhwaItem>> {
        val cacheKey = "manhwa_feed_$allowMature"
        if (offlineMode) {
            return loadCachedManhwa(cacheKey)
        }
        return runCatching {
            val fresh = mangaDexClient.fetchTrendingManhwa(allowMature)
            if (fresh.isNotEmpty()) {
                cacheDao.putCached(
                    CachedCatalogEntity(
                        cacheKey = cacheKey,
                        mediaType = MediaType.MANHWA.name,
                        source = AnimeSource.MANGADEX.name,
                        jsonPayload = json.encodeToString(fresh),
                    )
                )
            }
            fresh
        }.recoverCatching { err ->
            val cached = loadCachedManhwa(cacheKey).getOrNull()
            if (!cached.isNullOrEmpty()) cached else throw err
        }
    }

    suspend fun searchManhwa(query: String, allowMature: Boolean): Result<List<ManhwaItem>> =
        runCatching { mangaDexClient.searchManhwa(query, allowMature) }

    suspend fun fetchManhwaDetail(manhwaId: String): Result<ManhwaDetail> {
        val cacheKey = "manhwa_detail_$manhwaId"
        return runCatching {
            val detail = mangaDexClient.fetchManhwaDetail(manhwaId)
            cacheDao.putCached(
                CachedCatalogEntity(
                    cacheKey = cacheKey,
                    mediaType = MediaType.MANHWA.name,
                    source = AnimeSource.MANGADEX.name,
                    jsonPayload = json.encodeToString(detail),
                )
            )
            detail
        }.recoverCatching { err ->
            val cached = cacheDao.getCached(cacheKey)
                ?.let { json.decodeFromString<ManhwaDetail>(it.jsonPayload) }
            cached ?: throw err
        }
    }

    suspend fun fetchManhwaChapterPages(chapterId: String): Result<List<String>> =
        runCatching { mangaDexClient.fetchChapterPages(chapterId) }

    private suspend fun loadCachedAnime(cacheKey: String): Result<List<AnimeItem>> = runCatching {
        val cached = cacheDao.getCached(cacheKey)
            ?: return@runCatching emptyList()
        json.decodeFromString<List<AnimeItem>>(cached.jsonPayload)
    }

    private suspend fun loadCachedManhwa(cacheKey: String): Result<List<ManhwaItem>> = runCatching {
        val cached = cacheDao.getCached(cacheKey)
            ?: return@runCatching emptyList()
        json.decodeFromString<List<ManhwaItem>>(cached.jsonPayload)
    }
}
