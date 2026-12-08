package com.example.data.remote

import com.example.model.ManhwaChapter
import com.example.model.ManhwaDetail
import com.example.model.ManhwaItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import java.net.URLEncoder

class KyudenzoneClient {
    companion object {
        const val ID_PREFIX = "KYUDENZONE|"

        private const val API_BASE = "https://api.kyudenzone.com/api"
        private const val SITE_BASE = "https://kyudenzone.com"
        private const val PAGE_SIZE = 20

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        fun parseCatalog(raw: String): List<ManhwaItem> = dataArray(raw).mapNotNull(::toItem)

        fun parseDetail(raw: String, chaptersRaw: String, id: String): ManhwaDetail {
            val slug = stripPrefix(id)
            val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            val data = root?.get("data") as? JsonObject
                ?: throw IllegalStateException("Novel not found: $slug")
            val canonicalSlug = str(data, "id")?.takeIf { it.isNotBlank() } ?: slug
            val manhwaId = ID_PREFIX + canonicalSlug
            val genres = strList(data, "genres")
            return ManhwaDetail(
                id = manhwaId,
                title = str(data, "title")?.takeIf { it.isNotBlank() } ?: canonicalSlug,
                coverUrl = resolveUrl(str(data, "coverUrl").orEmpty()),
                author = str(data, "author")?.takeIf { it.isNotBlank() } ?: "Unknown",
                synopsis = str(data, "synopsis")?.takeIf { it.isNotBlank() }
                    ?: str(data, "description").orEmpty(),
                status = mapStatus(str(data, "status")),
                contentRating = mapRating(str(data, "classification"), genres),
                tags = genres,
                chapters = parseChapters(chaptersRaw, manhwaId),
            )
        }

        fun parseChapters(raw: String, manhwaId: String): List<ManhwaChapter> =
            dataArray(raw).mapNotNull { chapter ->
                val ref = str(chapter, "id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val number = str(chapter, "number")?.takeIf { it.isNotBlank() }
                    ?: str(chapter, "label")?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                ManhwaChapter(
                    id = "$manhwaId|$ref",
                    manhwaId = manhwaId,
                    chapterNumber = number,
                    title = str(chapter, "title")?.takeIf { it.isNotBlank() }
                        ?: str(chapter, "label").orEmpty().ifBlank { "Chapter $number" },
                    language = "ES",
                    // shortcut: the chapters list has no page count; the reader content is only fetched on demand.
                    pageCount = 1,
                )
            }

        fun parseChapterPages(raw: String): List<String> {
            val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            val content = str(root?.get("data") as? JsonObject ?: return emptyList(), "content").orEmpty()
            return Jsoup.parse(content, SITE_BASE)
                .select("img[src]")
                .map { it.absUrl("src").ifBlank { it.attr("src").trim() }.trim() }
                .filter { HttpClientProvider.isSafeHttpUrl(it) }
                .distinct()
        }

        fun parseSections(raw: String): List<Pair<String, String>> {
            val genres = dataArray(raw).mapNotNull { obj ->
                str(obj, "name")?.trim()?.takeIf { it.isNotBlank() }
            }.map { it to it }
            return genres + listOf(
                "Completadas" to "completed",
                "Recientes" to "new",
                "Ranking" to "ranking",
            )
        }

        fun catalogUrl(page: Int): String =
            "$API_BASE/novels?page=${page.coerceAtLeast(1)}&limit=$PAGE_SIZE&sortBy=popular"

        fun searchUrl(query: String): String =
            "$API_BASE/novels?page=1&limit=$PAGE_SIZE&search=${encode(query.trim())}"

        fun detailUrl(id: String): String = "$API_BASE/novels/${encode(stripPrefix(id))}"

        fun chapterUrl(chapterId: String): String? {
            val parts = stripPrefix(chapterId).split("|", limit = 2)
            parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
            val ref = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            return "$API_BASE/chapters/${encode(ref)}"
        }

        fun sectionsUrl(): String = "$API_BASE/taxonomy/genres"

        fun categoryUrl(slug: String, page: Int): String? {
            val p = page.coerceAtLeast(1)
            return when (slug) {
                "completed" -> "$API_BASE/novels?status=Completada&page=$p&limit=$PAGE_SIZE&sortBy=popular"
                "new" -> "$API_BASE/novels?sortBy=recent&page=$p&limit=$PAGE_SIZE"
                "ranking" -> "$API_BASE/novels/ranking?period=semana&page=$p&limit=$PAGE_SIZE"
                else -> slug.takeIf { it.isNotBlank() }?.let { genre ->
                    "$API_BASE/novels?genres=${encode(genre)}&page=$p&limit=$PAGE_SIZE&sortBy=popular"
                }
            }
        }

        fun stripPrefix(id: String): String = id.removePrefix(ID_PREFIX)

        private fun chaptersUrl(id: String): String =
            "$API_BASE/chapters?novelId=${encode(stripPrefix(id))}"

        private fun dataArray(raw: String): List<JsonObject> {
            val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                ?: return emptyList()
            return when (val data = root["data"]) {
                is JsonArray -> data.mapNotNull { it as? JsonObject }
                is JsonObject -> (data["items"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
                else -> emptyList()
            }
        }

        private fun toItem(obj: JsonObject): ManhwaItem? {
            val slug = str(obj, "id")?.takeIf { it.isNotBlank() } ?: return null
            val genres = strList(obj, "genres")
            return ManhwaItem(
                id = ID_PREFIX + slug,
                title = str(obj, "title")?.takeIf { it.isNotBlank() } ?: slug,
                coverUrl = resolveUrl(str(obj, "coverUrl").orEmpty()),
                status = mapStatus(str(obj, "status")),
                contentRating = mapRating(str(obj, "classification"), genres),
                tags = genres,
                latestChapter = str(obj, "latestChapter")?.takeIf { it.isNotBlank() }
                    ?: str(obj, "chapterCount").orEmpty(),
            )
        }

        private fun str(obj: JsonObject?, key: String): String? {
            val element = obj?.get(key) ?: return null
            if (element == JsonNull) return null
            return (element as? JsonPrimitive)?.content
        }

        private fun strList(obj: JsonObject, key: String): List<String> =
            (obj[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()

        private fun mapStatus(status: String?): String =
            if (status.orEmpty().contains("complet", ignoreCase = true) ||
                status.orEmpty().contains("finaliz", ignoreCase = true)
            ) "completed" else "ongoing"

        private fun mapRating(classification: String?, genres: List<String>): String {
            val value = classification.orEmpty()
            return when {
                value.contains("explícit", ignoreCase = true) ||
                    value.contains("erot", ignoreCase = true) ||
                    value.contains("adulto", ignoreCase = true) ||
                    genres.any { it.equals("R-18", ignoreCase = true) } -> "erotica"
                value.contains("sugestiv", ignoreCase = true) ||
                    value.contains("ecchi", ignoreCase = true) -> "suggestive"
                else -> "safe"
            }
        }

        private fun resolveUrl(raw: String): String {
            val trimmed = raw.trim()
            return when {
                trimmed.startsWith("https://", ignoreCase = true) ||
                    trimmed.startsWith("http://", ignoreCase = true) -> trimmed
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("/") -> "$SITE_BASE$trimmed"
                else -> trimmed
            }
        }

        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }

    suspend fun fetchCatalog(page: Int = 1): List<ManhwaItem> =
        parseCatalog(HttpClientProvider.fetchText(catalogUrl(page), referer = SITE_BASE))

    suspend fun search(query: String): List<ManhwaItem> {
        if (query.isBlank()) return emptyList()
        return parseCatalog(HttpClientProvider.fetchText(searchUrl(query), referer = SITE_BASE))
    }

    suspend fun fetchDetail(id: String): ManhwaDetail {
        val raw = HttpClientProvider.fetchText(detailUrl(id), referer = SITE_BASE)
        val chaptersRaw = runCatching {
            HttpClientProvider.fetchText(chaptersUrl(id), referer = SITE_BASE)
        }.getOrDefault("")
        return parseDetail(raw, chaptersRaw, id)
    }

    suspend fun fetchChapterPages(chapterId: String): List<String> {
        val url = chapterUrl(chapterId) ?: return emptyList()
        return parseChapterPages(HttpClientProvider.fetchText(url, referer = SITE_BASE))
    }

    suspend fun fetchSections(): List<Pair<String, String>> =
        parseSections(HttpClientProvider.fetchText(sectionsUrl(), referer = SITE_BASE))

    suspend fun fetchCategory(slug: String, page: Int = 1): List<ManhwaItem> {
        val url = categoryUrl(slug, page) ?: return emptyList()
        return parseCatalog(HttpClientProvider.fetchText(url, referer = SITE_BASE))
    }
}
