package com.example.data.remote

import android.util.Base64
import com.example.model.AnimeCatalogFilters
import com.example.model.AnimeDetail
import com.example.model.AnimeFilterOption
import com.example.model.AnimeItem
import com.example.model.AnimeSource
import com.example.model.EpisodeSummary
import com.example.model.VideoServerOption
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

internal const val ANIMEFLV_BASE_URL = "https://animeflv.or.at"

private val catalogJson = Json { ignoreUnknownKeys = true; isLenient = true }
private val animeFlvSlugRegex = Regex("""/anime/([^/?#]+)""")

fun parseAnimeFlvCatalogHtml(
    html: String,
    baseUrl: String = ANIMEFLV_BASE_URL,
    genre: String? = null,
): List<AnimeItem> {
    val doc = Jsoup.parse(html, baseUrl)
    val genreSlug = genre?.trim()?.lowercase()
    return doc.select("div.List-Episodes.listCats div.ht_grid_1_4, div.List-Episodes.listCats div.ht_grid_1_5")
        .mapNotNull { card ->
            val href = card.selectFirst("a.thumbnail-link")?.attr("href").orEmpty().trim()
            val slug = animeFlvSlugRegex.find(href)?.groupValues?.getOrNull(1).orEmpty()
            val title = card.selectFirst("h2.entry-title")?.text()?.trim().orEmpty()
            if (slug.isBlank() || title.isBlank()) return@mapNotNull null
            val cover = card.selectFirst("img.anime-image, img")?.absUrl("src").orEmpty()
            val classes = card.className().lowercase()
            val adult = listOf("ecchi", "elenco-adulto", "hentai")
                .any { classes.contains("genre-$it") || it == genreSlug }
            AnimeItem(
                id = slug,
                title = title,
                coverUrl = cover,
                source = AnimeSource.ANIMEFLV.name,
                latestEpisode = 0,
                typeLabel = "Anime",
                adultRated = adult,
            )
        }
        .distinctBy { it.id }
}

fun parseAnimeFlvFilters(genreJson: String): AnimeCatalogFilters {
    val genres = runCatching {
        catalogJson.parseToJsonElement(genreJson).jsonArray.mapNotNull { element ->
            val obj = element.jsonObject
            val value = obj["slug"]?.jsonPrimitive?.content?.trim().orEmpty()
            val label = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
            val count = obj["count"]?.jsonPrimitive?.intOrNull ?: 0
            if (value.isBlank() || label.isBlank() || count <= 0) null
            else AnimeFilterOption(value, label)
        }.distinctBy { it.value }.sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())
    return AnimeCatalogFilters(
        categories = listOf(AnimeFilterOption("anime", "Anime")),
        genres = genres,
        // The site exposes no status taxonomy and no popularity ordering.
        statuses = emptyList(),
        sorts = listOf(AnimeFilterOption("recent", "Más recientes")),
    )
}

fun buildAnimeFlvCatalogUrl(
    page: Int,
    category: String? = null,
    genre: String? = null,
    status: String? = null,
    sort: String? = null,
): String {
    val genreSlug = genre?.trim()?.takeIf { it.matches(Regex("[a-z0-9-]+")) }
    val path = if (genreSlug != null) {
        "$ANIMEFLV_BASE_URL/genre/$genreSlug/"
    } else {
        "$ANIMEFLV_BASE_URL/anime/"
    }
    val paged = if (page > 1) "${path}page/$page/" else path
    // Category, status and sort tokens without a real endpoint are ignored.
    return paged
}

class AnimeFlvScraper {
    private val baseUrl = ANIMEFLV_BASE_URL
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val episodePermalinkCache = ConcurrentHashMap<String, String>()

    suspend fun fetchCatalog(
        page: Int = 1,
        category: String? = null,
        genre: String? = null,
        status: String? = null,
        sort: String? = null,
    ): List<AnimeItem> {
        val url = buildAnimeFlvCatalogUrl(page, category, genre, status, sort)
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        return parseAnimeFlvCatalogHtml(html, baseUrl, genre)
    }

    suspend fun fetchFilters(): AnimeCatalogFilters = runCatching {
        val url = "$baseUrl/wp-json/wp/v2/genre?per_page=100&orderby=name&order=asc&_fields=slug,name,count"
        parseAnimeFlvFilters(HttpClientProvider.fetchText(url, referer = baseUrl))
    }.getOrDefault(AnimeCatalogFilters())

    suspend fun fetchLatestAndTrending(): List<AnimeItem> {
        val html = HttpClientProvider.fetchText(baseUrl)
        val doc = Jsoup.parse(html, baseUrl)
        val results = mutableListOf<AnimeItem>()

        // 1. Series cards in "Lista completa de Animes" on homepage (best cover + direct /anime/ slug)
        doc.select("div.List-Episodes.listCatsHome div.ht_grid_1_5").forEach { card ->
            val link = card.selectFirst("a.thumbnail-link") ?: return@forEach
            val href = link.attr("href").trim()
            val slug = extractAnimeSlugFromSeriesHref(href)
            val title = card.selectFirst("h2.entry-title, div.Title strong")?.text()?.trim().orEmpty()
            val img = resolveUrl(card.selectFirst("img.anime-image, img")?.attr("src").orEmpty())
            if (slug.isNotBlank() && title.isNotBlank() && results.none { it.id == slug }) {
                results += AnimeItem(
                    id = slug,
                    title = title,
                    coverUrl = img,
                    source = AnimeSource.ANIMEFLV.name,
                    latestEpisode = 0,
                    typeLabel = "Anime",
                )
            }
        }

        // 2. Latest episodes strip on homepage (div.List-Episodes div.Episode)
        doc.select("div.List-Episodes div.Episode a").forEach { el ->
            val href = el.attr("href").trim()
            val rawTitle = el.selectFirst("h2.Title")?.text()?.trim().orEmpty()
            val epText = el.selectFirst("p span")?.text()?.trim().orEmpty()
            val img = resolveUrl(el.selectFirst("figure.Image img, img")?.attr("src").orEmpty())
            val slug = extractAnimeSlugFromEpisodeHref(href)
            val epNum = Regex("(\\d+)").find(epText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
            val cleanTitle = rawTitle.replace(Regex("\\s+Episodio\\s+\\d+$", RegexOption.IGNORE_CASE), "").trim()
            if (slug.isNotBlank() && cleanTitle.isNotBlank()) {
                episodePermalinkCache["$slug-$epNum"] = resolveUrl(href)
                val existingIdx = results.indexOfFirst { it.id == slug }
                if (existingIdx >= 0) {
                    val existing = results[existingIdx]
                    results[existingIdx] = existing.copy(
                        latestEpisode = maxOf(existing.latestEpisode, epNum),
                        typeLabel = "New Ep $epNum",
                    )
                } else {
                    results += AnimeItem(
                        id = slug,
                        title = cleanTitle,
                        coverUrl = img,
                        source = AnimeSource.ANIMEFLV.name,
                        latestEpisode = epNum,
                        typeLabel = "New Ep $epNum",
                    )
                }
            }
        }

        // 3. Fallback to /anime/ directory if homepage yielded nothing
        if (results.isEmpty()) {
            return fetchDirectory()
        }
        return results
    }

    private suspend fun fetchDirectory(): List<AnimeItem> {
        val html = HttpClientProvider.fetchText("$baseUrl/anime/", referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)
        return doc.select("div.List-Episodes.listCats div.ht_grid_1_4, div.ht_grid_1_5").mapNotNull { card ->
            val link = card.selectFirst("a.thumbnail-link, a") ?: return@mapNotNull null
            val slug = extractAnimeSlugFromSeriesHref(link.attr("href"))
            val title = card.selectFirst("h2.entry-title, h2.Title")?.text()?.trim().orEmpty()
            val img = resolveUrl(card.selectFirst("img.anime-image, img")?.attr("src").orEmpty())
            if (slug.isBlank() || title.isBlank()) null
            else AnimeItem(
                id = slug,
                title = title,
                coverUrl = img,
                source = AnimeSource.ANIMEFLV.name,
                typeLabel = "Anime",
            )
        }
    }

    suspend fun searchAnime(query: String): List<AnimeItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return fetchDirectory()

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "$baseUrl/?s=$encoded"
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)

        val parsed = doc.select("div.search-series-grid div.search-series-card, div.List-Episodes div.ht_grid_1_4, div.List-Episodes div.ht_grid_1_5")
            .mapNotNull { card ->
                val link = card.selectFirst("a.thumbnail-link, a") ?: return@mapNotNull null
                val href = link.attr("href").trim()
                val slug = if (href.contains("/anime/")) {
                    extractAnimeSlugFromSeriesHref(href)
                } else {
                    extractAnimeSlugFromEpisodeHref(href)
                }
                val title = card.selectFirst("h2.entry-title, h2.Title")?.text()?.trim().orEmpty()
                val img = resolveUrl(card.selectFirst("img.anime-image, img")?.attr("src").orEmpty())
                if (slug.isBlank() || title.isBlank()) null
                else AnimeItem(
                    id = slug,
                    title = title,
                    coverUrl = img,
                    source = AnimeSource.ANIMEFLV.name,
                    typeLabel = "AnimeFLV",
                )
            }
            .distinctBy { it.id }

        if (parsed.isNotEmpty()) return parsed

        // WordPress categories taxonomy search fallback
        return runCatching {
            val apiUrl = "$baseUrl/wp-json/wp/v2/categories?search=$encoded&per_page=20"
            val rawJson = HttpClientProvider.fetchText(apiUrl, referer = baseUrl)
            val arr = json.parseToJsonElement(rawJson).jsonArray
            arr.mapNotNull { el ->
                val obj = el.jsonObject
                val slug = obj["slug"]?.jsonPrimitive?.content.orEmpty()
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                val count = obj["count"]?.jsonPrimitive?.intOrNull ?: 0
                if (slug.isBlank() || slug == "anime" || slug == "sin-categoria" || name.isBlank()) null
                else AnimeItem(
                    id = slug,
                    title = name,
                    coverUrl = "",
                    source = AnimeSource.ANIMEFLV.name,
                    latestEpisode = count,
                    typeLabel = "Anime",
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchAnimeDetail(slug: String): AnimeDetail {
        val safeSlug = slug.trim('/')
        val url = "$baseUrl/anime/$safeSlug/"
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)

        val title = doc.selectFirst("h1.anime-title, h1.Title")?.text()?.trim().orEmpty().ifBlank { safeSlug }
        val cover = resolveUrl(
            doc.selectFirst("div.anime-poster img.poster-image")?.attr("src")
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content").orEmpty()
        )
        val synopsis = doc.selectFirst("div.anime-synopsis p, div.Description p")?.text()?.trim().orEmpty()
        val genres = doc.select("div.anime-genres span.genre-tag, nav.Nvgnrs a")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val adult = genres.any { it.equals("Ecchi", true) || it.equals("Hentai", true) || it.contains("18") }

        val episodes = mutableListOf<EpisodeSummary>()
        val epJsonEl = doc.selectFirst("script.animeflv-episodes-data")
        if (epJsonEl != null) {
            runCatching {
                val arr = json.parseToJsonElement(epJsonEl.data()).jsonArray
                for (entry in arr) {
                    val obj = entry.jsonObject
                    val epNum = obj["number"]?.jsonPrimitive?.intOrNull ?: continue
                    val permalink = obj["permalink"]?.jsonPrimitive?.content.orEmpty()
                    val epSlug = "$safeSlug-$epNum"
                    if (HttpClientProvider.isSafeHttpUrl(permalink)) {
                        episodePermalinkCache[epSlug] = permalink
                    }
                    episodes += EpisodeSummary(
                        episodeNumber = epNum,
                        episodeSlug = epSlug,
                        animeId = safeSlug,
                        title = "Episode $epNum",
                    )
                }
            }
        }

        return AnimeDetail(
            id = safeSlug,
            title = title,
            coverUrl = cover,
            synopsis = synopsis,
            status = if (episodes.isNotEmpty()) "${episodes.size} Ep" else "En emisión",
            genres = genres,
            source = AnimeSource.ANIMEFLV.name,
            adultRated = adult,
            episodes = episodes.sortedByDescending { it.episodeNumber },
        )
    }

    suspend fun fetchEpisodeServers(episodeSlug: String): List<VideoServerOption> {
        val cleanSlug = episodeSlug.trim('/')
        var episodeUrl = episodePermalinkCache[cleanSlug]

        if (episodeUrl.isNullOrBlank()) {
            val match = Regex("""^(.*)-(\d+)$""").find(cleanSlug)
            val animeSlug = match?.groupValues?.getOrNull(1) ?: cleanSlug
            runCatching { fetchAnimeDetail(animeSlug) }
            episodeUrl = episodePermalinkCache[cleanSlug] ?: "$baseUrl/ver/$cleanSlug"
        }

        val html = HttpClientProvider.fetchText(episodeUrl, referer = baseUrl)
        val doc = Jsoup.parse(html, episodeUrl)
        val servers = mutableListOf<VideoServerOption>()

        doc.select("div.iframe_btn_row.server-frames div.button-container").forEachIndexed { idx, container ->
            val tooltip = container.selectFirst("span.tooltip-text")?.text()?.trim().orEmpty()
            val btn = container.selectFirst("button[data-src]") ?: return@forEachIndexed
            val encoded = btn.attr("data-src").trim()
            val lang = btn.attr("app_type").trim().ifBlank { "SUB" }
            val decoded = decodeBase64Url(encoded)
            val serverName = tooltip.ifBlank { btn.text().trim().ifBlank { "Server ${idx + 1}" } }
            if (HttpClientProvider.isSafeHttpUrl(decoded)) {
                val extracted = StreamExtractor.extractDirectStream(decoded, episodeUrl)
                servers += VideoServerOption(
                    serverName = serverName,
                    audioLang = lang,
                    embedUrl = decoded,
                    directStreamUrl = extracted.directUrl,
                    streamReferer = extracted.referer,
                    streamMimeType = extracted.mimeType,
                    subtitles = extracted.subtitles,
                )
            }
        }

        if (servers.isEmpty()) {
            val defaultEncoded = doc.selectFirst("#iframeHolder")?.attr("data-default-src").orEmpty()
            val decoded = decodeBase64Url(defaultEncoded)
            if (HttpClientProvider.isSafeHttpUrl(decoded)) {
                val extracted = StreamExtractor.extractDirectStream(decoded, episodeUrl)
                servers += VideoServerOption(
                    serverName = "Default",
                    audioLang = "SUB",
                    embedUrl = decoded,
                    directStreamUrl = extracted.directUrl,
                    streamReferer = extracted.referer,
                    streamMimeType = extracted.mimeType,
                    subtitles = extracted.subtitles,
                )
            }
        }

        return StreamExtractor.prioritizeServers(servers)
    }

    private fun decodeBase64Url(encoded: String): String {
        if (encoded.isBlank()) return ""
        if (encoded.startsWith("http", ignoreCase = true)) return encoded
        return runCatching {
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            resolveUrl(String(bytes, Charsets.UTF_8))
        }.getOrDefault("")
    }

    private fun resolveUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("http") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "$baseUrl$trimmed"
            else -> trimmed
        }
    }

    private fun extractAnimeSlugFromSeriesHref(href: String): String {
        return href.substringAfter("/anime/", "").trim('/').substringBefore('/')
    }

    private fun extractAnimeSlugFromEpisodeHref(href: String): String {
        val clean = href.trim('/').substringAfterLast('/')
        return clean.replace(Regex("-episodio-\\d+$", RegexOption.IGNORE_CASE), "")
    }
}
