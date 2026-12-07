package com.example.data.remote

import com.example.model.AnimeDetail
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

class JkAnimeScraper {
    private val baseUrl = "https://jkanime.net"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchLatestAndTrending(): List<AnimeItem> {
        val html = HttpClientProvider.fetchText(baseUrl)
        val doc = Jsoup.parse(html, baseUrl)
        val results = mutableListOf<AnimeItem>()

        // 1. Recent episodes grid on JKAnime homepage
        doc.select("div.anime_programacion a.bloqq, div.maximo a.bloqq, div.listadoanime-home a.bloqq, a.bloqq")
            .forEach { el ->
                val href = el.attr("href").trim()
                val title = el.selectFirst("h5")?.text()?.trim()
                    ?: el.selectFirst(".anime__sidebar__comment__item__text h5")?.text()?.trim()
                    ?: el.attr("title").trim()
                val epText = el.selectFirst("h6")?.text()?.trim()
                    ?: el.selectFirst("span")?.text()?.trim().orEmpty()
                val img = resolveUrl(
                    el.selectFirst("img")?.attr("src")?.ifBlank { el.selectFirst("img")?.attr("data-src").orEmpty() }
                        ?: el.selectFirst("[data-setbg]")?.attr("data-setbg").orEmpty()
                )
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

        // 2. Standard anime cards on homepage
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

        if (results.isEmpty()) {
            return searchAnime("")
        }
        return results
    }

    suspend fun searchAnime(query: String): List<AnimeItem> {
        val clean = query.trim()
        val url = if (clean.isBlank()) {
            "$baseUrl/directorio/"
        } else {
            val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            "$baseUrl/buscar/$encoded/1/"
        }
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)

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
            val type = card.selectFirst("li.anime, ul li")?.text()?.trim() ?: "JKAnime"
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

    suspend fun fetchAnimeDetail(slug: String): AnimeDetail {
        val safeSlug = slug.trim('/')
        val url = "$baseUrl/$safeSlug/"
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)

        val title = doc.selectFirst("div.anime__details__title h3, h1")?.text()?.trim().orEmpty().ifBlank { safeSlug }
        val pic = doc.selectFirst("div.anime__details__pic")
        val cover = resolveUrl(
            pic?.attr("data-setbg")?.ifBlank { null }
                ?: doc.selectFirst("div.anime__details__pic img")?.attr("src").orEmpty()
        )
        val synopsis = doc.selectFirst("div.anime__details__text p")?.text()?.trim().orEmpty()
        val status = doc.select("div.anime__details__widget ul li")
            .firstOrNull { it.text().contains("Estado", ignoreCase = true) }
            ?.text()?.substringAfter(":")?.trim() ?: "Emisión"
        val genres = doc.select("div.anime__details__widget ul li a[href*=/genero/]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val adult = genres.any { it.equals("Ecchi", true) || it.equals("Hentai", true) || it.contains("18") }

        var maxEp = 0
        doc.select("a.numbers").forEach { tab ->
            val rangeEnd = Regex("-\\s*(\\d+)").find(tab.text())?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: tab.text().trim().toIntOrNull()
            if (rangeEnd != null && rangeEnd > maxEp) maxEp = rangeEnd
        }

        if (maxEp == 0) {
            doc.select("div.anime__details__widget ul li").forEach { li ->
                if (li.text().contains("Episodios", ignoreCase = true)) {
                    val parsed = Regex("(\\d+)").find(li.text())?.groupValues?.getOrNull(1)?.toIntOrNull()
                    if (parsed != null && parsed > maxEp) maxEp = parsed
                }
            }
        }

        if (maxEp == 0) {
            val animeIdMatch = Regex("""ajax/pagination_episodes/(\d+)/""").find(html)
            val internalId = animeIdMatch?.groupValues?.getOrNull(1)
            if (internalId != null) {
                runCatching {
                    val jsonRaw = HttpClientProvider.fetchText("$baseUrl/ajax/pagination_episodes/$internalId/1/", referer = url)
                    val arr = json.parseToJsonElement(jsonRaw).jsonArray
                    for (entry in arr) {
                        val num = entry.jsonObject["number"]?.jsonPrimitive?.content?.toIntOrNull()
                        if (num != null && num > maxEp) maxEp = num
                    }
                }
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

    private fun parseEpisodeHref(href: String, epText: String): Pair<String, Int> {
        val cleanPath = href.removePrefix(baseUrl).trim('/')
        val parts = cleanPath.split('/').filter { it.isNotBlank() }
        val slug = parts.firstOrNull().orEmpty()
        val epFromUrl = parts.getOrNull(1)?.toIntOrNull()
        val epFromText = Regex("(\\d+)").find(epText)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return slug to (epFromUrl ?: epFromText ?: 1)
    }

    private fun extractSeriesSlug(href: String): String {
        val cleanPath = href.removePrefix(baseUrl).trim('/')
        return cleanPath.split('/').firstOrNull().orEmpty()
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
}
