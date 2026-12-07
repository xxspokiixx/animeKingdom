package com.example.data.remote

import com.example.model.AnimeDetail
import com.example.model.AnimeItem
import com.example.model.AnimeSource
import com.example.model.EpisodeSummary
import com.example.model.VideoServerOption
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.net.URLEncoder

class TioAnimeScraper {
    private val baseUrl = "https://tioanime.com"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchLatestAndTrending(): List<AnimeItem> {
        val html = HttpClientProvider.fetchText(baseUrl)
        val doc = Jsoup.parse(html, baseUrl)
        val results = mutableListOf<AnimeItem>()

        doc.select("ul.episodes li article.episode").forEach { article ->
            val href = article.selectFirst("a")?.attr("href").orEmpty()
            val title = article.selectFirst("h3.title")?.text()?.trim().orEmpty()
            val img = resolveUrl(article.selectFirst("figure img")?.attr("src").orEmpty())
            val verSlug = href.substringAfter("/ver/", "").trim('/')
            val epNum = Regex("-(\\d+)$").find(verSlug)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
            val animeSlug = verSlug.replace(Regex("-\\d+$"), "")
            val cleanTitle = title.replace(Regex("\\s+\\d+$"), "").trim()
            if (animeSlug.isNotBlank() && cleanTitle.isNotBlank()) {
                results += AnimeItem(
                    id = animeSlug,
                    title = cleanTitle,
                    coverUrl = img,
                    source = AnimeSource.TIOANIME.name,
                    latestEpisode = epNum,
                    typeLabel = "New Ep $epNum",
                )
            }
        }

        doc.select("ul.animes li article.anime").forEach { article ->
            val href = article.selectFirst("a")?.attr("href").orEmpty()
            val slug = href.substringAfter("/anime/", "").trim('/')
            val title = article.selectFirst("h3.title")?.text()?.trim().orEmpty()
            val img = resolveUrl(article.selectFirst("figure img")?.attr("src").orEmpty())
            if (slug.isNotBlank() && title.isNotBlank() && results.none { it.id == slug }) {
                results += AnimeItem(
                    id = slug,
                    title = title,
                    coverUrl = img,
                    source = AnimeSource.TIOANIME.name,
                    typeLabel = "Anime",
                )
            }
        }
        return results
    }

    suspend fun searchAnime(query: String): List<AnimeItem> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = if (encoded.isBlank()) "$baseUrl/directorio" else "$baseUrl/directorio?q=$encoded"
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)
        return doc.select("ul.animes li article.anime").mapNotNull { article ->
            val href = article.selectFirst("a")?.attr("href").orEmpty()
            val slug = href.substringAfter("/anime/", "").trim('/')
            val title = article.selectFirst("h3.title")?.text()?.trim().orEmpty()
            val img = resolveUrl(article.selectFirst("figure img")?.attr("src").orEmpty())
            if (slug.isBlank() || title.isBlank()) null
            else AnimeItem(
                id = slug,
                title = title,
                coverUrl = img,
                source = AnimeSource.TIOANIME.name,
                typeLabel = "TioAnime",
            )
        }
    }

    suspend fun fetchAnimeDetail(slug: String): AnimeDetail {
        val safeSlug = slug.trim('/')
        val url = "$baseUrl/anime/$safeSlug"
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val doc = Jsoup.parse(html, baseUrl)

        val title = doc.selectFirst("h1.title")?.text()?.trim().orEmpty().ifBlank { safeSlug }
        val cover = resolveUrl(doc.selectFirst("aside figure.poster img")?.attr("src").orEmpty())
        val synopsis = doc.selectFirst("p.sinopsis")?.text()?.trim().orEmpty()
        val status = doc.selectFirst("a.status")?.text()?.trim().orEmpty().ifBlank { "Emisión" }
        val genres = doc.select("p.genres span.btn a").map { it.text().trim() }.filter { it.isNotBlank() }
        val adult = genres.any { it.equals("Ecchi", true) || it.equals("Hentai", true) || it.contains("18") }

        val episodes = mutableListOf<EpisodeSummary>()
        val epRegex = Regex("""var\s+episodes\s*=\s*(\[.*?\])\s*;""", RegexOption.DOT_MATCHES_ALL)
        val match = epRegex.find(html)
        if (match != null) {
            runCatching {
                val arr = json.parseToJsonElement(match.groupValues[1]).jsonArray
                for (el in arr) {
                    val epNum = el.jsonPrimitive.content.toIntOrNull() ?: continue
                    episodes += EpisodeSummary(
                        episodeNumber = epNum,
                        episodeSlug = "$safeSlug-$epNum",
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
            status = status,
            genres = genres,
            source = AnimeSource.TIOANIME.name,
            adultRated = adult,
            episodes = episodes.sortedByDescending { it.episodeNumber },
        )
    }

    suspend fun fetchEpisodeServers(episodeSlug: String): List<VideoServerOption> {
        val url = "$baseUrl/ver/${episodeSlug.trim('/')}"
        val html = HttpClientProvider.fetchText(url, referer = baseUrl)
        val servers = mutableListOf<VideoServerOption>()

        val videosRegex = Regex("""var\s+videos\s*=\s*(\[\[.*?\]\])\s*;""", RegexOption.DOT_MATCHES_ALL)
        val match = videosRegex.find(html)
        if (match != null) {
            runCatching {
                val arr = json.parseToJsonElement(match.groupValues[1]).jsonArray
                for (entry in arr) {
                    val inner = entry.jsonArray
                    val serverName = inner.getOrNull(0)?.jsonPrimitive?.content ?: "Server"
                    val embedUrl = inner.getOrNull(1)?.jsonPrimitive?.content.orEmpty()
                    if (HttpClientProvider.isSafeHttpUrl(embedUrl)) {
                        val extracted = StreamExtractor.extractDirectStream(embedUrl, url)
                        servers += VideoServerOption(
                            serverName = serverName,
                            audioLang = "SUB",
                            embedUrl = embedUrl,
                            directStreamUrl = extracted.directUrl,
                            streamReferer = extracted.referer,
                            streamMimeType = extracted.mimeType,
                            subtitles = extracted.subtitles,
                        )
                    }
                }
            }
        }
        return StreamExtractor.prioritizeServers(servers)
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
