package com.example.data.remote

import com.example.model.ManhwaChapter
import com.example.model.ManhwaDetail
import com.example.model.ManhwaItem
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URLEncoder

class MangaKatanaClient {

    companion object {
        const val ID_PREFIX = "MANGAKATANA|"

        private const val SITE_BASE = "https://mangakatana.com"
        private val ADULT_GENRE_IDS = listOf("18", "34")

        private val chapterCodeRegex = Regex("/c([^/?#]+)\\z")
        private val imageArrayRegex = Regex("""var\s+\w+\s*=\s*\[([^\]]*)\]\s*;""")
        private val quotedUrlRegex = Regex("""['"](https?://[^'"]+)['"]""")

        fun catalogUrl(page: Int = 1, category: String? = null): String {
            val safePage = page.coerceAtLeast(1)
            val slug = category?.trim()?.trim('/')?.lowercase()
            val path = if (slug.isNullOrBlank()) {
                if (safePage == 1) "$SITE_BASE/manga" else "$SITE_BASE/manga/page/$safePage"
            } else {
                if (safePage == 1) "$SITE_BASE/genre/$slug" else "$SITE_BASE/genre/$slug/page/$safePage"
            }
            return path
        }

        fun searchUrl(query: String): String =
            "$SITE_BASE/?search=" + URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")

        fun chapterPageUrl(chapterId: String): String? {
            val parts = stripPrefix(chapterId).split("|")
            val slug = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
            val code = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            return "$SITE_BASE/manga/$slug/$code"
        }

        fun parseCatalog(raw: String): List<ManhwaItem> =
            Jsoup.parse(raw, SITE_BASE)
                .select("#book_list > .item")
                .mapNotNull { toItem(it) }

        fun parseSections(raw: String): List<Pair<String, String>> =
            Jsoup.parse(raw, SITE_BASE)
                .select("#filter_form input[name=include_genre_chk]")
                .mapNotNull { input ->
                    val value = input.attr("value").trim()
                    val label = input.closest(".item")?.selectFirst(".name")?.text()?.trim().orEmpty()
                    if (value.isBlank() || label.isBlank()) null else label to value
                }

        fun parseDetail(raw: String, id: String): ManhwaDetail {
            val slug = stripPrefix(id)
            val doc = Jsoup.parse(raw, SITE_BASE)
            val title = doc.selectFirst("h1.heading")?.text()?.trim().orEmpty().ifBlank { slug }
            val cover = resolveUrl(pickCover(doc))
            val author = doc.selectFirst("ul.meta .authors .author")?.text()?.trim()
                .orEmpty().ifBlank { "Unknown" }
            val synopsis = doc.selectFirst("div.summary p")?.text()?.trim().orEmpty()
            val status = mapStatus(doc.selectFirst("ul.meta .status")?.text())
            val tags = doc.select("ul.meta .genres a")
                .map { it.text().trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val adult = tags.any {
                it.equals("adult", ignoreCase = true) ||
                    it.equals("erotica", ignoreCase = true) ||
                    it.equals("hentai", ignoreCase = true)
            }
            val manhwaId = ID_PREFIX + slug
            val chapters = doc.select("div.chapters tbody tr")
                .mapNotNull { row ->
                    val link = row.selectFirst(".chapter a[href]") ?: return@mapNotNull null
                    val number = chapterCodeRegex.find(link.attr("href").trim())
                        ?.groupValues?.getOrNull(1) ?: return@mapNotNull null
                    ManhwaChapter(
                        id = "$manhwaId|c$number",
                        manhwaId = manhwaId,
                        chapterNumber = number,
                        title = link.text().trim().ifBlank { "Chapter $number" },
                        language = "EN",
                        pageCount = 1,
                    )
                }
            return ManhwaDetail(
                id = manhwaId,
                title = title,
                coverUrl = cover,
                author = author,
                synopsis = synopsis,
                status = status,
                contentRating = if (adult) "erotica" else "safe",
                tags = tags,
                chapters = chapters,
            )
        }

        /** Reader pages embed their page URLs in a JS array such as `var thzq=[...];`. */
        fun parseChapterPages(html: String): List<String> =
            imageArrayRegex.findAll(html)
                .map { match ->
                    quotedUrlRegex.findAll(match.groupValues[1])
                        .map { it.groupValues[1].trim() }
                        .filter { HttpClientProvider.isSafeHttpUrl(it) }
                        .toList()
                }
                .maxByOrNull { it.size }
                .orEmpty()
                .distinct()

        private fun toItem(element: Element): ManhwaItem? {
            val link = element.selectFirst("h3.title > a[href]")
                ?: element.selectFirst("div.media a[href]") ?: return null
            val href = link.attr("href").trim()
            val slug = href.substringAfter("/manga/", "").trim('/')
            if (slug.isBlank()) return null
            val cover = resolveUrl(
                element.selectFirst("div.media img[src]")?.attr("src")
                    ?: element.selectFirst("div.media picture source[srcset]")?.attr("srcset")
                        ?.substringBefore(' ')
                    ?: element.selectFirst("div.media img[lazy-src]")?.attr("lazy-src")
                    ?: element.selectFirst("div.media img[data-src]")?.attr("data-src").orEmpty()
            )
            val status = mapStatus(element.selectFirst(".status")?.text())
            val genres = element.attr("data-genre")
            val adult = ADULT_GENRE_IDS.any { ",$it," in genres }
            return ManhwaItem(
                id = ID_PREFIX + slug,
                title = link.text().trim().ifBlank { slug },
                coverUrl = cover,
                status = status,
                contentRating = if (adult) "erotica" else "safe",
                latestChapter = element.selectFirst(".chapter a")?.text()?.trim().orEmpty(),
            )
        }

        private fun pickCover(doc: org.jsoup.nodes.Document): String {
            val sources = doc.select("div.cover picture source[srcset]")
            val preferred = sources.firstOrNull { it.attr("type").contains("webp", ignoreCase = true) }
                ?: sources.firstOrNull { it.attr("type").contains("jpeg", ignoreCase = true) }
            return preferred?.attr("srcset")?.substringBefore(' ')
                ?: doc.selectFirst("div.cover img[src]")?.attr("src").orEmpty()
        }

        private fun resolveUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return ""
            return when {
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("/") -> SITE_BASE + trimmed
                else -> "$SITE_BASE/$trimmed"
            }
        }

        private fun mapStatus(raw: String?): String {
            val value = raw.orEmpty()
            return if (value.contains("completed", ignoreCase = true) ||
                value.contains("cancelled", ignoreCase = true)
            ) "completed" else "ongoing"
        }

        private fun stripPrefix(id: String): String =
            if (id.startsWith(ID_PREFIX)) id.removePrefix(ID_PREFIX) else id
    }

    suspend fun fetchCatalog(page: Int = 1, category: String? = null): List<ManhwaItem> =
        parseCatalog(HttpClientProvider.fetchText(catalogUrl(page, category), referer = SITE_BASE))

    suspend fun fetchSections(): List<Pair<String, String>> =
        parseSections(HttpClientProvider.fetchText("$SITE_BASE/manga", referer = SITE_BASE))

    suspend fun search(query: String): List<ManhwaItem> {
        if (query.isBlank()) return emptyList()
        return parseCatalog(HttpClientProvider.fetchText(searchUrl(query), referer = SITE_BASE))
    }

    suspend fun fetchDetail(id: String): ManhwaDetail {
        val slug = stripPrefix(id)
        val raw = HttpClientProvider.fetchText("$SITE_BASE/manga/$slug", referer = SITE_BASE)
        return parseDetail(raw, id)
    }

    suspend fun fetchChapterPages(chapterId: String): List<String> {
        val url = chapterPageUrl(chapterId) ?: return emptyList()
        val raw = HttpClientProvider.fetchText(url, referer = SITE_BASE)
        return parseChapterPages(raw)
    }
}
