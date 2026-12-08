package com.example.data.remote

import com.example.model.AnimeCatalogFilters
import com.example.model.AnimeDetail
import com.example.model.AnimeFilterOption
import com.example.model.AnimeItem
import com.example.model.AnimeSource
import com.example.model.EpisodeSummary
import com.example.model.VideoServerOption
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.net.URLEncoder

private const val JK_BASE_URL = "https://jkanime.net"
private val jkJson = Json { ignoreUnknownKeys = true; isLenient = true }

fun parseJkHomeCatalog(html: String): List<AnimeItem> {
    val doc = Jsoup.parse(html, JK_BASE_URL)
    val results = mutableListOf<AnimeItem>()

    // Current home cards: div.dir1 > div.card > a[href] holds the recent episode grid.
    doc.select("div.dir1 div.card > a[href]").forEach { card ->
        val href = card.attr("href").trim()
        val title = card.selectFirst("h5.card-title")?.text()?.trim().orEmpty()
        val img = resolveUrl(
            card.selectFirst("img")?.attr("data-animepic")?.ifBlank { null }
                ?: card.selectFirst("img")?.attr("src").orEmpty()
        )
        val epText = card.selectFirst(".badges span.badge-primary")?.text()?.trim().orEmpty()
        val (slug, epNum) = parseEpisodeHref(href, epText)
        if (slug.isNotBlank() && title.isNotBlank() && results.none { it.id == slug }) {
            results += AnimeItem(
                id = slug,
                title = title,
                coverUrl = img,
                source = AnimeSource.JKANIME.name,
                latestEpisode = epNum,
                typeLabel = if (epNum > 0) "New Ep $epNum" else "JKAnime",
            )
        }
    }

    doc.select("div.hero__items[data-setbg]").forEach { hero ->
        val link = hero.selectFirst("a.slider-show[href]") ?: return@forEach
        val (slug) = parseEpisodeHref(link.attr("href"), "")
        val title = hero.selectFirst("h2")?.text()?.trim().orEmpty()
        val epNum = hero.select("a.slider-show[href]")
            .mapNotNull {
                Regex("""/(\d+)/?$""").find(it.attr("href").trim())
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
            .firstOrNull() ?: 0
        val img = resolveUrl(hero.attr("data-setbg"))
        if (slug.isNotBlank() && title.isNotBlank() && results.none { it.id == slug }) {
            results += AnimeItem(
                id = slug,
                title = title,
                coverUrl = img,
                source = AnimeSource.JKANIME.name,
                latestEpisode = epNum,
                typeLabel = if (epNum > 0) "New Ep $epNum" else "JKAnime",
            )
        }
    }

    // Legacy card markup, kept for older cached/region variants of the site.
    doc.select("div.anime__item, div.custom_item2").forEach { card ->
        val link = card.selectFirst("h5 a, div.anime__item__text h5 a, a") ?: return@forEach
        val href = link.attr("href").trim()
        val title = link.text().trim().ifBlank { card.selectFirst("h5, h4, .title")?.text()?.trim().orEmpty() }
        val slug = extractSeriesSlug(href)
        val pic = card.selectFirst("div.anime__item__pic, [data-setbg]")
        val img = resolveUrl(
            pic?.attr("data-setbg")?.ifBlank { null }
                ?: card.selectFirst("img")?.attr("src").orEmpty()
        )
        val epBadge = card.selectFirst("div.ep")?.text()?.trim().orEmpty()
        val epNum = Regex("(\\d+)").find(epBadge)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        if (slug.isNotBlank() && title.isNotBlank() && results.none { it.id == slug }) {
            results += AnimeItem(
                id = slug,
                title = title,
                coverUrl = img,
                source = AnimeSource.JKANIME.name,
                latestEpisode = epNum,
                typeLabel = epBadge.ifBlank { "JKAnime" },
            )
        }
    }

    return results
}

fun parseJkSearchHtml(html: String): List<AnimeItem> {
    val doc = Jsoup.parse(html, JK_BASE_URL)
    return doc.select("div.anime__item, div.custom_item2").mapNotNull { card ->
        val link = card.selectFirst("h5 a, div.anime__item__text a, a") ?: return@mapNotNull null
        val href = link.attr("href").trim()
        val slug = extractSeriesSlug(href)
        val title = link.text().trim().ifBlank { card.selectFirst("h5, h4")?.text()?.trim().orEmpty() }
        val pic = card.selectFirst("div.anime__item__pic, [data-setbg]")
        val img = resolveUrl(
            pic?.attr("data-setbg")?.ifBlank { null }
                ?: card.selectFirst("img")?.attr("src").orEmpty()
        )
        val type = card.selectFirst("li.anime")?.text()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: card.selectFirst("ul li")?.text()?.trim()
            ?: "JKAnime"
        if (slug.isBlank() || title.isBlank()) null
        else AnimeItem(
            id = slug,
            title = title,
            coverUrl = img,
            source = AnimeSource.JKANIME.name,
            typeLabel = type,
        )
    }
}

// /directorio/ renders its cards from an inline `var animes = {...}` JSON payload.
fun parseJkDirectoryHtml(html: String): List<AnimeItem> {
    val raw = Regex("""var\s+animes\s*=\s*(\{.*?\})\s*;\s*var mode""", RegexOption.DOT_MATCHES_ALL)
        .find(html)?.groupValues?.getOrNull(1) ?: return emptyList()
    val entries = runCatching {
        jkJson.parseToJsonElement(raw).jsonObject["data"]?.jsonArray
    }.getOrNull() ?: return emptyList()
    return entries.mapNotNull { entry ->
        val obj = entry.jsonObject
        val slug = obj["slug"]?.jsonPrimitive?.content?.trim().orEmpty()
        val title = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (slug.isBlank() || title.isBlank()) return@mapNotNull null
        AnimeItem(
            id = slug,
            title = title,
            coverUrl = resolveUrl(obj["image"]?.jsonPrimitive?.content.orEmpty()),
            source = AnimeSource.JKANIME.name,
            typeLabel = obj["tipo"]?.jsonPrimitive?.content?.trim()
                .takeUnless { it.isNullOrBlank() } ?: "JKAnime",
        )
    }
}

// Canonical UI tokens -> the real GET params of https://jkanime.net/directorio.
private val jkCategoryQueries = mapOf(
    "anime" to ("tipo" to "animes"),
    "donghua" to ("categoria" to "donghua"),
    "ova" to ("tipo" to "ovas"),
    "hentai" to ("genero" to "hentai"),
)
private val jkStatusValues = mapOf(
    "ongoing" to "emision",
    "completed" to "finalizados",
    "upcoming" to "estrenos",
)

fun buildJkCatalogUrl(
    page: Int,
    category: String?,
    genre: String?,
    status: String?,
    sort: String?,
): String {
    val params = mutableListOf<Pair<String, String>>("p" to page.coerceAtLeast(1).toString())
    val categoryKey = category?.trim()?.lowercase().orEmpty()
    jkCategoryQueries[categoryKey]?.let { params += it }
    // Hentai is a genre on JKAnime; skip a second `genero` param rather than send two values.
    if (categoryKey != "hentai") {
        genre?.trim()?.takeIf { it.isNotBlank() }?.let { params += "genero" to it }
    }
    status?.trim()?.lowercase()?.let { key -> jkStatusValues[key]?.let { params += "estado" to it } }
    if (sort?.trim()?.equals("popular", ignoreCase = true) == true) {
        params += "filtro" to "popularidad"
    }
    val query = params.joinToString("&") { (key, value) ->
        "$key=${URLEncoder.encode(value, "UTF-8").replace("+", "%20")}"
    }
    return "$JK_BASE_URL/directorio?$query"
}

// Options come from the live directorio form; only tokens we can actually send are advertised.
fun parseJkFilterOptions(html: String): AnimeCatalogFilters {
    val doc = Jsoup.parse(html, JK_BASE_URL)
    fun optionValues(name: String): List<Pair<String, String>> =
        doc.select("select[name=$name] option").map { option ->
            option.attr("value").trim() to option.text().trim()
        }

    val categories = mutableListOf<AnimeFilterOption>()
    val typeValues = optionValues("tipo").map { it.first }.toSet()
    val categoryValues = optionValues("categoria").map { it.first }.toSet()
    val genreValues = optionValues("genero").map { it.first }.toSet()
    if ("animes" in typeValues) categories += AnimeFilterOption("anime", "Animes")
    if ("donghua" in categoryValues) categories += AnimeFilterOption("donghua", "Donghuas")
    if ("ovas" in typeValues) categories += AnimeFilterOption("ova", "OVAs")
    if ("hentai" in genreValues) categories += AnimeFilterOption("hentai", "Hentai")

    val genres = optionValues("genero")
        .filter { it.first.isNotBlank() && it.second.isNotBlank() }
        .map { AnimeFilterOption(it.first, it.second) }

    val statusValues = optionValues("estado").map { it.first }.toSet()
    val statuses = listOf(
        Triple("ongoing", "emision", "En emisión"),
        Triple("completed", "finalizados", "Finalizado"),
        Triple("upcoming", "estrenos", "Por estrenar"),
    ).filter { it.second in statusValues }
        .map { AnimeFilterOption(it.first, it.third) }

    val sortValues = optionValues("filtro").map { it.first }.toSet()
    val sorts = mutableListOf<AnimeFilterOption>()
    if ("" in sortValues) sorts += AnimeFilterOption("recent", "Reciente")
    if ("popularidad" in sortValues) sorts += AnimeFilterOption("popular", "Popular")

    return AnimeCatalogFilters(categories, genres, statuses, sorts)
}

private fun parseEpisodeHref(href: String, epText: String): Pair<String, Int> {
    val cleanPath = href.removePrefix(JK_BASE_URL).trim('/')
    val parts = cleanPath.split('/').filter { it.isNotBlank() }
    val slug = parts.firstOrNull().orEmpty()
    val epFromUrl = parts.getOrNull(1)?.toIntOrNull()
    val epFromText = Regex("(\\d+)").find(epText)?.groupValues?.getOrNull(1)?.toIntOrNull()
    return slug to (epFromUrl ?: epFromText ?: 1)
}

private fun extractSeriesSlug(href: String): String {
    val cleanPath = href.removePrefix(JK_BASE_URL).trim('/')
    return cleanPath.split('/').firstOrNull().orEmpty()
}

private fun resolveUrl(raw: String): String {
    val trimmed = raw.trim()
    return when {
        trimmed.startsWith("http") -> trimmed
        trimmed.startsWith("//") -> "https:$trimmed"
        trimmed.startsWith("/") -> "$JK_BASE_URL$trimmed"
        else -> trimmed
    }
}

class JkAnimeScraper {
    private val baseUrl = JK_BASE_URL
    private val json = jkJson

    suspend fun fetchLatestAndTrending(): List<AnimeItem> {
        val html = HttpClientProvider.fetchText(baseUrl)
        return parseJkHomeCatalog(html).ifEmpty { searchAnime("") }
    }

    suspend fun searchAnime(query: String): List<AnimeItem> {
        val clean = query.trim()
        val url = if (clean.isBlank()) {
            "$baseUrl/directorio/"
        } else {
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            "$baseUrl/buscar/$encoded"
        }
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        return parseJkSearchHtml(html).ifEmpty { parseJkDirectoryHtml(html) }
    }

    suspend fun fetchCatalog(
        page: Int = 1,
        category: String? = null,
        genre: String? = null,
        status: String? = null,
        sort: String? = null,
    ): List<AnimeItem> {
        val url = buildJkCatalogUrl(page, category, genre, status, sort)
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        return parseJkDirectoryHtml(html)
    }

    suspend fun fetchFilters(): AnimeCatalogFilters {
        val html = runCatching {
            HttpClientProvider.fetchText("$baseUrl/directorio", referer = baseUrl)
        }.getOrNull() ?: return AnimeCatalogFilters()
        return runCatching { parseJkFilterOptions(html) }.getOrDefault(AnimeCatalogFilters())
    }

    suspend fun fetchAnimeDetail(slug: String): AnimeDetail {
        val safeSlug = slug.trim('/')
        val url = "$baseUrl/$safeSlug/"
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)

        val title = doc.selectFirst("div.anime_info h3, div.anime__details__title h3, h1")
            ?.text()?.trim().orEmpty().ifBlank { safeSlug }
        val cover = resolveUrl(
            doc.selectFirst("div.anime_pic img[src], div.movpic img[src], div.anime__details__pic img[src]")
                ?.attr("src").orEmpty()
                .ifBlank { doc.selectFirst("div.anime__details__pic[data-setbg]")?.attr("data-setbg").orEmpty() }
        )
        val synopsis = doc.selectFirst("div.anime_info p.scroll, div.anime__details__text p")
            ?.text()?.trim().orEmpty()
        val status = doc.select("div.card.anime_data li, div.anime__details__widget ul li")
            .firstOrNull { it.text().contains("Estado", ignoreCase = true) }
            ?.text()?.substringAfter(":")?.trim()
            ?.takeIf { it.isNotBlank() } ?: "Emisión"
        val genres = doc.select("a[href*=/genero/]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val adult = genres.any { it.equals("Ecchi", true) || it.equals("Hentai", true) || it.contains("18") }

        var maxEp = 0
        doc.select("a.numbers").forEach { tab ->
            val rangeEnd = Regex("-\\s*(\\d+)").find(tab.text())?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: tab.text().trim().toIntOrNull()
            if (rangeEnd != null && rangeEnd > maxEp) maxEp = rangeEnd
        }

        // Episodes are rendered client-side; the latest episode link is still in the static HTML.
        doc.select("#proxep a[href]").forEach { link ->
            val epNum = parseEpisodeHref(link.attr("href"), link.text()).second
            if (epNum > maxEp) maxEp = epNum
        }

        doc.select("div.card.anime_data li, div.anime__details__widget ul li").forEach { li ->
            if (li.text().contains("Episodios", ignoreCase = true)) {
                val parsed = Regex("(\\d+)").find(li.text())?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (parsed != null && parsed > maxEp) maxEp = parsed
            }
        }

        if (maxEp == 0) maxEp = 1

        val episodes = (maxEp downTo 1).map { epNum ->
            EpisodeSummary(
                episodeNumber = epNum,
                episodeSlug = "$safeSlug-$epNum",
                animeId = safeSlug,
                title = "Episode $epNum",
            )
        }

        return AnimeDetail(
            id = safeSlug,
            title = title,
            coverUrl = cover,
            synopsis = synopsis,
            status = status,
            genres = genres,
            source = AnimeSource.JKANIME.name,
            adultRated = adult,
            episodes = episodes,
        )
    }

    suspend fun fetchEpisodeServers(episodeSlug: String): List<VideoServerOption> {
        val epMatch = Regex("""^(.*)-(\d+)$""").find(episodeSlug.trim('/'))
        val animeSlug = epMatch?.groupValues?.getOrNull(1) ?: episodeSlug.trim('/')
        val epNum = epMatch?.groupValues?.getOrNull(2) ?: "1"
        val url = "$baseUrl/$animeSlug/$epNum/"
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)

        val servers = mutableListOf<VideoServerOption>()

        val jsIframeRegex = Regex("""video\[\d+\]\s*=\s*['"]<iframe[^>]+src=['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
        jsIframeRegex.findAll(html).forEachIndexed { idx, match ->
            val embed = resolveUrl(match.groupValues[1])
            if (HttpClientProvider.isSafeHttpUrl(embed)) {
                val extracted = StreamExtractor.extractDirectStream(embed, url)
                servers += VideoServerOption(
                    serverName = "JK Server ${idx + 1}",
                    audioLang = "SUB",
                    embedUrl = embed,
                    directStreamUrl = extracted.directUrl,
                    streamReferer = extracted.referer,
                    streamMimeType = extracted.mimeType,
                    subtitles = extracted.subtitles,
                )
            }
        }

        val serversJsonRegex = Regex("""var\s+servers\s*=\s*(\[.*?\])\s*;""", RegexOption.DOT_MATCHES_ALL)
        serversJsonRegex.find(html)?.let { match ->
            runCatching {
                val arr = json.parseToJsonElement(match.groupValues[1]).jsonArray
                for (el in arr) {
                    val obj = el.jsonObject
                    val name = obj["server"]?.jsonPrimitive?.content ?: "JK Stream"
                    val remote = obj["remote"]?.jsonPrimitive?.content.orEmpty()
                    val decoded = decodeBase64IfNeeded(remote)
                    val embed = resolveUrl(decoded)
                    if (HttpClientProvider.isSafeHttpUrl(embed) && servers.none { it.embedUrl == embed }) {
                        val extracted = StreamExtractor.extractDirectStream(embed, url)
                        servers += VideoServerOption(
                            serverName = name,
                            audioLang = "SUB",
                            embedUrl = embed,
                            directStreamUrl = extracted.directUrl,
                            streamReferer = extracted.referer,
                            streamMimeType = extracted.mimeType,
                            subtitles = extracted.subtitles,
                        )
                    }
                }
            }
        }

        doc.select("iframe[src]").forEachIndexed { idx, iframe ->
            val embed = resolveUrl(iframe.attr("src"))
            if (HttpClientProvider.isSafeHttpUrl(embed) && servers.none { it.embedUrl == embed }) {
                val extracted = StreamExtractor.extractDirectStream(embed, url)
                servers += VideoServerOption(
                    serverName = "Player ${idx + 1}",
                    audioLang = "SUB",
                    embedUrl = embed,
                    directStreamUrl = extracted.directUrl,
                    streamReferer = extracted.referer,
                    streamMimeType = extracted.mimeType,
                    subtitles = extracted.subtitles,
                )
            }
        }

        return StreamExtractor.prioritizeServers(servers)
    }

    private fun decodeBase64IfNeeded(raw: String): String {
        if (raw.startsWith("http", ignoreCase = true) || raw.startsWith("/")) return raw
        return runCatching {
            val bytes = android.util.Base64.decode(raw, android.util.Base64.DEFAULT)
            String(bytes, Charsets.UTF_8)
        }.getOrDefault(raw)
    }
}
