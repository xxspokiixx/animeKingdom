package com.example.data.remote

import com.example.data.local.CachedCatalogEntity
import com.example.data.local.CatalogCacheDao
import com.example.model.AnimeCatalogFilters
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
    private val manhwaWebClient: ManhwaWebClient = ManhwaWebClient(),
    private val lectorMangasClient: LectorMangasClient = LectorMangasClient(),
    private val kyudenzoneClient: KyudenzoneClient = KyudenzoneClient(),
    private val mangaKatanaClient: MangaKatanaClient = MangaKatanaClient(),
    private val xtreamClient: XtreamClient = XtreamClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun loadAnimeFeed(
        source: AnimeSource,
        offlineMode: Boolean,
        page: Int = 1,
        category: String? = null,
        genre: String? = null,
        status: String? = null,
        sort: String? = null,
    ): Result<List<AnimeItem>> {
        val cacheKey =
            "anime_feed_${source.name}_${page}_${category.orEmpty()}_${genre.orEmpty()}_${status.orEmpty()}_${sort.orEmpty()}"
        if (offlineMode) {
            return loadCachedAnime(cacheKey)
        }
        return runCatching {
            val fresh = fetchAnimeCatalog(source, page, category, genre, status, sort)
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

    private suspend fun fetchAnimeCatalog(
        source: AnimeSource,
        page: Int,
        category: String?,
        genre: String?,
        status: String?,
        sort: String?,
    ): List<AnimeItem> = when (source) {
        AnimeSource.TIOANIME -> tioAnimeScraper.fetchCatalog(page, category, genre, status, sort)
        AnimeSource.JKANIME -> jkAnimeScraper.fetchCatalog(page, category, genre, status, sort)
        AnimeSource.EXPERIMENTAL -> xtreamClient.fetchCatalog(page, category, genre, status, sort)
        else -> animeFlvScraper.fetchCatalog(page, category, genre, status, sort)
    }

    suspend fun loadAnimeFilters(source: AnimeSource): AnimeCatalogFilters = runCatching {
        when (source) {
            AnimeSource.TIOANIME -> tioAnimeScraper.fetchFilters()
            AnimeSource.JKANIME -> jkAnimeScraper.fetchFilters()
            AnimeSource.EXPERIMENTAL -> xtreamClient.fetchFilters()
            else -> animeFlvScraper.fetchFilters()
        }
    }.getOrDefault(AnimeCatalogFilters())

    suspend fun searchAnime(source: AnimeSource, query: String): Result<List<AnimeItem>> = runCatching {
        when (source) {
            AnimeSource.TIOANIME -> tioAnimeScraper.searchAnime(query)
            AnimeSource.JKANIME -> jkAnimeScraper.searchAnime(query)
            AnimeSource.EXPERIMENTAL -> xtreamClient.searchAnime(query)
            else -> animeFlvScraper.searchAnime(query)
        }
    }

    suspend fun fetchAnimeDetail(source: AnimeSource, slug: String): Result<AnimeDetail> {
        val cacheKey = "anime_detail_${source.name}_$slug"
        return runCatching {
            val detail = when (source) {
                AnimeSource.TIOANIME -> tioAnimeScraper.fetchAnimeDetail(slug)
                AnimeSource.JKANIME -> jkAnimeScraper.fetchAnimeDetail(slug)
                AnimeSource.EXPERIMENTAL -> xtreamClient.fetchDetail(slug)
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
                AnimeSource.EXPERIMENTAL -> xtreamClient.fetchEpisodeServers(episodeSlug)
                else -> animeFlvScraper.fetchEpisodeServers(episodeSlug)
            }
        }

    suspend fun loadManhwaFeed(
        source: AnimeSource,
        allowMature: Boolean,
        offlineMode: Boolean,
        page: Int = 1,
        category: String? = null,
    ): Result<List<ManhwaItem>> {
        val cacheKey = "manhwa_feed_${source.name}_${allowMature}_${page}_${category.orEmpty()}"
        if (offlineMode) {
            return loadCachedManhwa(cacheKey)
        }
        return runCatching {
            val fresh = fetchManhwaCatalog(source, allowMature, page, category)
            if (fresh.isNotEmpty()) {
                cacheDao.putCached(
                    CachedCatalogEntity(
                        cacheKey = cacheKey,
                        mediaType = MediaType.MANHWA.name,
                        source = source.name,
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

    suspend fun searchManhwa(source: AnimeSource, query: String, allowMature: Boolean): Result<List<ManhwaItem>> =
        runCatching { searchManhwaCatalog(source, query, allowMature) }

    private suspend fun fetchManhwaCatalog(
        source: AnimeSource,
        allowMature: Boolean,
        page: Int,
        category: String?,
    ): List<ManhwaItem> {
        val items = when (source) {
            AnimeSource.MANHWAWEB -> manhwaWebClient.fetchCatalog(page)
            AnimeSource.LECTORMANGAS -> lectorMangasClient.fetchCatalog(page)
            AnimeSource.KYUDENZONE -> if (category.isNullOrBlank()) {
                kyudenzoneClient.fetchCatalog(page)
            } else {
                kyudenzoneClient.fetchCategory(category, page)
            }
            AnimeSource.MANGAKATANA -> mangaKatanaClient.fetchCatalog(page, category)
            else -> mangaDexClient.fetchTrendingManhwa(allowMature)
        }
        return if (allowMature) items else items.filterNot { it.adultRated }
    }

    suspend fun loadManhwaSections(source: AnimeSource): List<Pair<String, String>> =
        when (source) {
            AnimeSource.KYUDENZONE -> runCatching { kyudenzoneClient.fetchSections() }.getOrDefault(emptyList())
            AnimeSource.MANGAKATANA -> runCatching { mangaKatanaClient.fetchSections() }.getOrDefault(emptyList())
            else -> emptyList()
        }

    private suspend fun searchManhwaCatalog(
        source: AnimeSource,
        query: String,
        allowMature: Boolean,
    ): List<ManhwaItem> {
        val items = when (source) {
            AnimeSource.MANHWAWEB -> manhwaWebClient.search(query)
            AnimeSource.LECTORMANGAS -> lectorMangasClient.search(query)
            AnimeSource.KYUDENZONE -> kyudenzoneClient.search(query)
            AnimeSource.MANGAKATANA -> mangaKatanaClient.search(query)
            else -> mangaDexClient.searchManhwa(query, allowMature)
        }
        return if (allowMature) items else items.filterNot { it.adultRated }
    }

    suspend fun fetchManhwaDetail(manhwaId: String): Result<ManhwaDetail> {
        val cacheKey = "manhwa_detail_$manhwaId"
        val source = AnimeSource.fromManhwaId(manhwaId)
        return runCatching {
            val detail = when (source) {
                AnimeSource.MANHWAWEB -> manhwaWebClient.fetchDetail(manhwaId)
                AnimeSource.LECTORMANGAS -> lectorMangasClient.fetchDetail(manhwaId)
                AnimeSource.KYUDENZONE -> kyudenzoneClient.fetchDetail(manhwaId)
                AnimeSource.MANGAKATANA -> mangaKatanaClient.fetchDetail(manhwaId)
                else -> mangaDexClient.fetchManhwaDetail(manhwaId)
            }
            cacheDao.putCached(
                CachedCatalogEntity(
                    cacheKey = cacheKey,
                    mediaType = MediaType.MANHWA.name,
                    source = source.name,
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
        runCatching {
            when (AnimeSource.fromManhwaId(chapterId)) {
                AnimeSource.MANHWAWEB -> manhwaWebClient.fetchChapterPages(chapterId)
                AnimeSource.LECTORMANGAS -> lectorMangasClient.fetchChapterPages(chapterId)
                AnimeSource.KYUDENZONE -> kyudenzoneClient.fetchChapterPages(chapterId)
                AnimeSource.MANGAKATANA -> mangaKatanaClient.fetchChapterPages(chapterId)
                else -> mangaDexClient.fetchChapterPages(chapterId)
            }
        }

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
