package com.example.data.remote

import com.example.model.ManhwaChapter
import com.example.model.ManhwaDetail
import com.example.model.ManhwaItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

class MangaDexManhwaClient {
    companion object {
        private const val DEFAULT_IMAGE_BASE = "https://uploads.mangadex.org"
    }

    private val apiBase = "https://api.mangadex.org"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchTrendingManhwa(allowMature: Boolean): List<ManhwaItem> {
        val ratingParams = buildRatingQuery(allowMature)
        val url =
            "$apiBase/manga?originalLanguage[]=ko&limit=24&includes[]=cover_art&order[followedCount]=desc&$ratingParams"
        return parseMangaList(HttpClientProvider.fetchText(url))
    }

    suspend fun searchManhwa(query: String, allowMature: Boolean): List<ManhwaItem> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val ratingParams = buildRatingQuery(allowMature)
        val url =
            "$apiBase/manga?originalLanguage[]=ko&title=$encoded&limit=24&includes[]=cover_art&$ratingParams"
        return parseMangaList(HttpClientProvider.fetchText(url))
    }

    suspend fun fetchManhwaDetail(manhwaId: String): ManhwaDetail {
        val detailRaw = HttpClientProvider.fetchText(
            "$apiBase/manga/$manhwaId?includes[]=cover_art&includes[]=author"
        )
        val root = json.parseToJsonElement(detailRaw).jsonObject
        val data = root["data"]?.jsonObject ?: throw IllegalStateException("Manhwa not found")
        val attrs = data["attributes"]?.jsonObject ?: JsonObject(emptyMap())
        val relationships = data["relationships"]?.jsonArray.orEmpty()

        val title = extractLocalizedText(attrs["title"]?.jsonObject) ?: manhwaId
        val synopsis = extractLocalizedText(attrs["description"]?.jsonObject) ?: ""
        val status = attrs["status"]?.jsonPrimitive?.content ?: "ongoing"
        val contentRating = attrs["contentRating"]?.jsonPrimitive?.content ?: "safe"
        val tags = attrs["tags"]?.jsonArray.orEmpty().mapNotNull { tagEl ->
            extractLocalizedText(tagEl.jsonObject["attributes"]?.jsonObject?.get("name")?.jsonObject)
        }

        val coverFile = relationships.firstOrNull {
            it.jsonObject["type"]?.jsonPrimitive?.content == "cover_art"
        }?.jsonObject?.get("attributes")?.jsonObject?.get("fileName")?.jsonPrimitive?.content
        val coverUrl = if (!coverFile.isNullOrBlank()) {
            "https://uploads.mangadex.org/covers/$manhwaId/$coverFile.512.jpg"
        } else ""

        val author = relationships.firstOrNull {
            it.jsonObject["type"]?.jsonPrimitive?.content == "author"
        }?.jsonObject?.get("attributes")?.jsonObject?.get("name")?.jsonPrimitive?.content ?: "Unknown"

        val chapters = fetchChapters(manhwaId)

        return ManhwaDetail(
            id = manhwaId,
            title = title,
            coverUrl = coverUrl,
            author = author,
            synopsis = synopsis,
            status = status,
            contentRating = contentRating,
            tags = tags,
            chapters = chapters,
        )
    }

    suspend fun fetchChapters(manhwaId: String): List<ManhwaChapter> {
        // Do not filter by translated language: many series only have raw/ja/ko chapters.
        // Explicitly exclude external and page-less chapters: those have no MangaDex
        // page hash and cannot be opened in the reader. Keep the default publish filter.
        val url =
            "$apiBase/manga/$manhwaId/feed?order[chapter]=desc&limit=100" +
                "&includeEmptyPages=0&includeExternalUrl=0&includeFuturePublishAt=0"
        val raw = HttpClientProvider.fetchText(url)
        return orderChapters(parseChapters(raw, manhwaId))
    }

    internal fun parseChapters(raw: String, manhwaId: String): List<ManhwaChapter> {
        val data = json.parseToJsonElement(raw).jsonObject["data"]?.jsonArray.orEmpty()
        return data.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val attrs = obj["attributes"]?.jsonObject ?: return@mapNotNull null
            val ch = attrs["chapter"]?.jsonPrimitive?.content ?: ""
            val title = attrs["title"]?.jsonPrimitive?.content ?: ""
            val lang = attrs["translatedLanguage"]?.jsonPrimitive?.content ?: "en"
            // External chapters and chapters with zero hosted pages have no at-home hash.
            if (attrs["externalUrl"]?.jsonPrimitive?.content?.isNotBlank() == true) return@mapNotNull null
            val pageCount = attrs["pages"]?.jsonPrimitive?.content?.toIntOrNull()
            if (pageCount != null && pageCount <= 0) return@mapNotNull null
            val pages = pageCount?.coerceAtLeast(1) ?: 1
            ManhwaChapter(
                id = id,
                manhwaId = manhwaId,
                chapterNumber = ch,
                title = title.ifBlank { "Chapter ${ch.ifBlank { "?" }}" },
                language = lang.uppercase(),
                pageCount = pages,
            )
        }
    }

    internal fun orderChapters(chapters: List<ManhwaChapter>): List<ManhwaChapter> {
        // Numeric values are the deduplication key, so "9", "09" and "9.0" are one chapter.
        // A nonnumeric chapter gets a unique key and keeps its original API position at the end.
        val selected = LinkedHashMap<String, Pair<Int, ManhwaChapter>>()
        chapters.forEachIndexed { index, chapter ->
            val key = chapter.chapterNumber.toDoubleOrNull()?.toString() ?: "raw:$index"
            val current = selected[key]
            if (current == null || languageRank(chapter.language) < languageRank(current.second.language)) {
                selected[key] = index to chapter
            }
        }
        return selected.values.sortedWith { a, b ->
            val aNumber = a.second.chapterNumber.toDoubleOrNull()
            val bNumber = b.second.chapterNumber.toDoubleOrNull()
            when {
                aNumber == null && bNumber == null -> a.first.compareTo(b.first)
                aNumber == null -> 1
                bNumber == null -> -1
                else -> {
                    val byNumber = bNumber.compareTo(aNumber)
                    if (byNumber != 0) byNumber else {
                        val byLanguage =
                            languageRank(a.second.language).compareTo(languageRank(b.second.language))
                        if (byLanguage != 0) byLanguage else a.first.compareTo(b.first)
                    }
                }
            }
        }.map { it.second }
    }

    private fun languageRank(language: String): Int = when (language.lowercase()) {
        "es", "es-la" -> 0
        "en" -> 1
        else -> 2
    }

    suspend fun fetchChapterPages(chapterId: String): List<String> =
        parseChapterPages(HttpClientProvider.fetchText("$apiBase/at-home/server/$chapterId"))

    internal fun parseChapterPages(raw: String): List<String> {
        val lower = raw.lowercase()
        if (lower.contains("<html") || lower.contains("<!doctype html") ||
            lower.contains("browser verification") || lower.contains("powblock")
        ) {
            throw IllegalStateException("MangaDex chapter pages response is a challenge page")
        }
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }
            .getOrElse { throw IllegalStateException("MangaDex chapter pages response is not JSON", it) }
        val chapter = root["chapter"]?.jsonObject
            ?: throw IllegalStateException("MangaDex chapter pages response has no chapter data")
        val hash = chapter["hash"]?.jsonPrimitive?.content?.trim()
        if (hash.isNullOrBlank() || hash.contains("/") || hash.contains("\\") || hash.contains("..")) {
            throw IllegalStateException("MangaDex chapter pages response has no usable page hash")
        }
        // MangaDex@Home may return a host or host:port without a URL scheme.
        val rawBaseUrl = root["baseUrl"]?.jsonPrimitive?.content?.trim()
        val baseUrl = when {
            rawBaseUrl.isNullOrBlank() -> DEFAULT_IMAGE_BASE
            rawBaseUrl.startsWith("http://", true) || rawBaseUrl.startsWith("https://", true) -> rawBaseUrl
            else -> "https://$rawBaseUrl"
        }
        val (folder, files) = listOf("data" to "data", "dataSaver" to "data-saver")
            .firstNotNullOfOrNull { (key, path) ->
                chapter[key]?.jsonArray?.takeIf { it.isNotEmpty() }?.let { path to it }
            } ?: throw IllegalStateException("MangaDex chapter pages response has no usable pages")
        val pages = files.mapNotNull { element ->
            val fileName = runCatching { element.jsonPrimitive.content }.getOrNull()?.trim()
            if (fileName.isNullOrBlank() || fileName.contains("/") || fileName.contains("\\") ||
                fileName.contains("..")
            ) return@mapNotNull null
            val url = "$baseUrl/$folder/$hash/$fileName"
            if (HttpClientProvider.isSafeHttpUrl(url)) url else null
        }
        if (pages.isEmpty()) {
            throw IllegalStateException("MangaDex chapter pages response has no usable pages")
        }
        return pages
    }

    private fun parseMangaList(raw: String): List<ManhwaItem> {
        val data = json.parseToJsonElement(raw).jsonObject["data"]?.jsonArray.orEmpty()
        return data.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val attrs = obj["attributes"]?.jsonObject ?: return@mapNotNull null
            val title = extractLocalizedText(attrs["title"]?.jsonObject) ?: return@mapNotNull null
            val status = attrs["status"]?.jsonPrimitive?.content ?: "ongoing"
            val contentRating = attrs["contentRating"]?.jsonPrimitive?.content ?: "safe"
            val lastChapter = attrs["lastChapter"]?.jsonPrimitive?.content ?: ""
            val tags = attrs["tags"]?.jsonArray.orEmpty().mapNotNull { tagEl ->
                extractLocalizedText(tagEl.jsonObject["attributes"]?.jsonObject?.get("name")?.jsonObject)
            }.take(4)

            val coverFile = obj["relationships"]?.jsonArray.orEmpty().firstOrNull {
                it.jsonObject["type"]?.jsonPrimitive?.content == "cover_art"
            }?.jsonObject?.get("attributes")?.jsonObject?.get("fileName")?.jsonPrimitive?.content
            val coverUrl = if (!coverFile.isNullOrBlank()) {
                "https://uploads.mangadex.org/covers/$id/$coverFile.256.jpg"
            } else ""

            ManhwaItem(
                id = id,
                title = title,
                coverUrl = coverUrl,
                status = status,
                contentRating = contentRating,
                tags = tags,
                latestChapter = lastChapter,
            )
        }
    }

    private fun buildRatingQuery(allowMature: Boolean): String {
        return if (allowMature) {
            "contentRating[]=safe&contentRating[]=suggestive&contentRating[]=erotica"
        } else {
            "contentRating[]=safe&contentRating[]=suggestive"
        }
    }

    private fun extractLocalizedText(obj: JsonObject?): String? {
        if (obj == null) return null
        return obj["en"]?.jsonPrimitive?.content
            ?: obj["es"]?.jsonPrimitive?.content
            ?: obj["es-la"]?.jsonPrimitive?.content
            ?: obj["ko-ro"]?.jsonPrimitive?.content
            ?: obj.values.firstOrNull()?.jsonPrimitive?.content
    }
}
