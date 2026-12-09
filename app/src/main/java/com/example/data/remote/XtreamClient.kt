package com.example.data.remote

import com.example.BuildConfig
import com.example.model.AnimeCatalogFilters
import com.example.model.AnimeDetail
import com.example.model.AnimeItem
import com.example.model.AnimeSource
import com.example.model.EpisodeSummary
import com.example.model.VideoServerOption
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

val isXtreamConfigured: Boolean
    get() = listOf(BuildConfig.XTREAM_URL, BuildConfig.XTREAM_USER, BuildConfig.XTREAM_PASSWORD)
        .all { it.isNotBlank() }

class XtreamClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val isConfigured: Boolean get() = resolvedCredentials() != null

    private fun resolvedCredentials(): XtreamCredentials? {
        val stored = XtreamConfigStore.load()
        if (stored != null && listOf(stored.url, stored.user, stored.password).all { it.isNotBlank() }) {
            return stored
        }
        val fromBuild = XtreamCredentials(
            BuildConfig.XTREAM_URL,
            BuildConfig.XTREAM_USER,
            BuildConfig.XTREAM_PASSWORD,
        )
        return fromBuild.takeIf { c -> listOf(c.url, c.user, c.password).all { it.isNotBlank() } }
    }

    private val credentials: XtreamCredentials
        get() = resolvedCredentials()
            ?: error("Xtream credentials are not configured in this local build")

    private val baseUrl: String
        get() = credentials.url.trim().trimEnd('/')

    private fun api(action: String, vararg extra: Pair<String, String>): String {
        val creds = credentials
        val query = buildList {
            add("username" to creds.user.trim())
            add("password" to creds.password.trim())
            add("action" to action)
            addAll(extra)
        }.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        return "$baseUrl/player_api.php?$query"
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun requireConfig() {
        check(isConfigured) { "Xtream credentials are not configured in this local build" }
    }

    suspend fun fetchCatalog(
        page: Int,
        category: String?,
        genre: String?,
        status: String?,
        sort: String?,
    ): List<AnimeItem> {
        requireConfig()
        val categories = fetchCategories()
        val kind = kindForCategory(category)
        val live = if (kind == null || kind == STREAM_LIVE) {
            parseStreamItems(fetchArray("get_live_streams"), categories, STREAM_LIVE)
        } else emptyList()
        val movies = if (kind == null || kind == STREAM_VOD) {
            parseStreamItems(fetchArray("get_vod_streams"), categories, STREAM_VOD)
        } else emptyList()
        val series = if (kind == null || kind == STREAM_SERIES) {
            parseStreamItems(fetchArray("get_series"), categories, STREAM_SERIES)
        } else emptyList()
        return (live + movies + series).let { items ->
            if (genre.isNullOrBlank()) items else items.filter {
                it.title.contains(genre, ignoreCase = true)
            }
        }
    }

    suspend fun searchAnime(query: String): List<AnimeItem> {
        requireConfig()
        return fetchCatalog(1, null, null, null, null)
            .filter { it.title.contains(query.trim(), ignoreCase = true) }
    }

    // The three Xtream sections are tabs, not filter-panel options.
    fun fetchFilters(): AnimeCatalogFilters = AnimeCatalogFilters()

    internal fun kindForCategory(value: String?): String? = when (value?.trim()?.lowercase()) {
        "live" -> STREAM_LIVE
        "movies", "movie" -> STREAM_VOD
        "series" -> STREAM_SERIES
        else -> null
    }

    suspend fun fetchDetail(slug: String): AnimeDetail {
        requireConfig()
        val parts = slug.split('|')
        val item = fetchCatalog(1, null, null, null, null).firstOrNull { it.id == slug }
        val episodes = when (parts.getOrNull(1)) {
            STREAM_LIVE -> listOf(EpisodeSummary(1, slug, slug, "Live channel"))
            STREAM_VOD -> listOf(EpisodeSummary(1, slug, slug, "Movie"))
            STREAM_SERIES -> parseSeriesEpisodes(
                fetchObject("get_series_info", "series_id" to parts.getOrNull(2).orEmpty()),
                parts.getOrNull(2).orEmpty(),
            )
            else -> emptyList()
        }
        return AnimeDetail(
            id = slug,
            title = item?.title ?: slug,
            coverUrl = item?.coverUrl.orEmpty(),
            synopsis = "",
            status = "",
            genres = listOfNotNull(item?.typeLabel),
            source = AnimeSource.EXPERIMENTAL.name,
            adultRated = false,
            episodes = episodes,
            tags = listOf("Experimental"),
        )
    }

    suspend fun fetchEpisodeServers(episodeSlug: String): List<VideoServerOption> {
        requireConfig()
        val creds = credentials
        val root = creds.url.trim().trimEnd('/')
        // get_vod_streams often omits the container extension; get_vod_info has it.
        val parts = episodeSlug.split('|')
        val resolvedSlug = when {
            episodeSlug.startsWith("$XTREAM|$STREAM_VOD|") -> {
                val extension = fetchVodExtension(parts.getOrNull(2).orEmpty())
                "$XTREAM|$STREAM_VOD|${parts.getOrNull(2).orEmpty()}|${safeExtension(extension)}"
            }
            // The player recreates a slug as "<animeId>-<episodeNumber>".
            episodeSlug.startsWith("$XTREAM|$STREAM_SERIES|") && parts.size == 3 -> {
                val (seriesId, number) = splitSeriesSlug(parts[2]) ?: parts[2] to null
                resolveSeriesEpisode(seriesId, number) ?: episodeSlug
            }
            else -> episodeSlug
        }
        val streamUrl = buildStreamUrl(
            root,
            creds.user.trim(),
            creds.password.trim(),
            resolvedSlug,
        ) ?: throw IllegalArgumentException("Unsupported Xtream episode: $episodeSlug")
        return listOf(
            VideoServerOption(
                serverName = "Xtream",
                audioLang = "Original",
                embedUrl = root,
                directStreamUrl = streamUrl,
                streamReferer = root,
                streamMimeType = mimeTypeFor(streamUrl),
            ),
        )
    }

    internal fun splitSeriesSlug(raw: String): Pair<String, Int?>? {
        val separator = raw.lastIndexOf('-')
        if (separator <= 0 || separator == raw.lastIndex) return null
        return raw.substring(0, separator) to raw.substring(separator + 1).toIntOrNull()
    }

    private suspend fun resolveSeriesEpisode(seriesId: String, number: Int?): String? {
        if (number == null) return null
        val info = fetchObject("get_series_info", "series_id" to seriesId)
        return parseSeriesEpisodes(info, seriesId).firstOrNull { it.episodeNumber == number }?.episodeSlug
    }

    private suspend fun fetchVodExtension(vodId: String): String? =
        fetchObject("get_vod_info", "vod_id" to vodId)
            .jsonObject["movie_data"]?.jsonObject?.get("container_extension")
            ?.jsonPrimitive?.content?.trim()

    private suspend fun fetchCategories(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        listOf("get_live_categories", "get_vod_categories", "get_series_categories").forEach { action ->
            parseCategories(fetchArray(action)).forEach { (id, name) -> result[id] = name }
        }
        return result
    }

    private suspend fun fetchArray(action: String): JsonArray =
        json.parseToJsonElement(HttpClientProvider.fetchText(api(action))).jsonArray

    private suspend fun fetchObject(action: String, vararg extra: Pair<String, String>): JsonObject =
        json.parseToJsonElement(HttpClientProvider.fetchText(api(action, *extra))).jsonObject

    internal fun parseCategories(raw: JsonArray): List<Pair<String, String>> = raw.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val id = obj["category_id"]?.jsonPrimitive?.content?.trim() ?: return@mapNotNull null
        val name = obj["category_name"]?.jsonPrimitive?.content?.trim() ?: return@mapNotNull null
        id to name
    }

    internal fun parseStreamItems(
        raw: JsonArray,
        categories: Map<String, String>,
        kind: String,
        categoryFilter: String? = null,
    ): List<AnimeItem> = raw.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val id = obj["stream_id"]?.jsonPrimitive?.content?.trim()
            ?: obj["series_id"]?.jsonPrimitive?.content?.trim()
            ?: return@mapNotNull null
        val title = obj["name"]?.jsonPrimitive?.content?.trim() ?: return@mapNotNull null
        val categoryName = categories[obj["category_id"]?.jsonPrimitive?.content].orEmpty()
        if (!categoryFilter.isNullOrBlank() && !categoryName.equals(categoryFilter, ignoreCase = true)) {
            return@mapNotNull null
        }
        if (!isAnime(title, categoryName)) return@mapNotNull null
        val cover = (obj["stream_icon"]?.jsonPrimitive?.content ?: obj["cover"]?.jsonPrimitive?.content)
            ?.trim().orEmpty()
        val slug = when (kind) {
            STREAM_LIVE -> "$XTREAM|$kind|$id"
            STREAM_VOD -> "$XTREAM|$kind|$id|${safeExtension(obj["extension"]?.jsonPrimitive?.content)}"
            else -> "$XTREAM|$kind|$id"
        }
        AnimeItem(
            id = slug,
            title = title,
            coverUrl = cover,
            source = AnimeSource.EXPERIMENTAL.name,
            typeLabel = when (kind) {
                STREAM_LIVE -> "Live"
                STREAM_VOD -> "Movie"
                else -> "Series"
            },
        )
    }

    internal fun parseSeriesEpisodes(raw: JsonObject, seriesId: String): List<EpisodeSummary> {
        val episodes = raw["episodes"]?.jsonObject ?: return emptyList()
        return episodes.values.flatMap { seasonElement ->
            val seasonArray = seasonElement as? JsonArray ?: return@flatMap emptyList()
            seasonArray.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val number = obj["episode_num"]?.jsonPrimitive?.content?.toIntOrNull()
                    ?: return@mapNotNull null
                // Xtream serves an episode by its own id, not by series/season/number.
                val episodeId = obj["id"]?.jsonPrimitive?.content?.trim()
                    ?: return@mapNotNull null
                val ext = safeExtension(obj["container_extension"]?.jsonPrimitive?.content)
                val slug = "$XTREAM|$STREAM_SERIES|$episodeId|$ext"
                EpisodeSummary(
                    episodeNumber = number,
                    episodeSlug = slug,
                    animeId = "$XTREAM|$STREAM_SERIES|$seriesId",
                    title = obj["title"]?.jsonPrimitive?.content?.trim()
                        ?.takeIf { it.isNotBlank() } ?: "Episode $number",
                )
            }
        }.sortedBy { it.episodeNumber }
    }

    internal fun buildStreamUrl(base: String, user: String, password: String, slug: String): String? {
        val parts = slug.split('|')
        if (parts.size < 3 || parts[0] != XTREAM) return null
        val root = base.trim().trimEnd('/')
        val credentials = "${encode(user)}/${encode(password)}"
        return when (parts[1]) {
            STREAM_LIVE -> {
                // Some providers publish duplicated live ids like "203934-1" whose
                // "-1" variant returns 404; the base id is the playable stream.
                val streamId = parts[2].let {
                    if (it.matches(Regex("\\d+-\\d+"))) it.substringBefore('-') else it
                }
                "$root/live/$credentials/$streamId.ts"
            }
            STREAM_VOD -> if (parts.size >= 4) {
                "$root/movie/$credentials/${parts[2]}.${safeExtension(parts[3])}"
            } else null
            STREAM_SERIES -> if (parts.size >= 4) {
                "$root/series/$credentials/${parts[2]}.${safeExtension(parts[3])}"
            } else null
            else -> null
        }
    }

    internal fun isAnime(title: String, categoryName: String): Boolean {
        val text = "$title $categoryName".lowercase()
        return ANIME_KEYWORDS.any { text.contains(it) }
    }

    private fun safeExtension(raw: String?): String {
        val value = raw?.trim()?.lowercase().orEmpty().ifBlank { "mp4" }
        return if (value.all { it in 'a'..'z' || it in '0'..'9' }) value else "mp4"
    }

    private fun mimeTypeFor(url: String): String = when {
        url.contains(".m3u8", ignoreCase = true) -> "application/x-mpegURL"
        url.contains(".ts", ignoreCase = true) -> "video/mp2t"
        else -> "video/mp4"
    }

    companion object {
        const val XTREAM = "xtream"
        const val STREAM_LIVE = "live"
        const val STREAM_VOD = "vod"
        const val STREAM_SERIES = "series"
        private val ANIME_KEYWORDS = listOf(
            "anime", "manga", "donghua", "japon", "japanese", "animado", "animation", "korean",
        )
    }
}
