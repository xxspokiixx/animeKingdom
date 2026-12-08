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
        val url = "$apiBase/manga/$manhwaId/feed?order[chapter]=desc&limit=100"
        val raw = HttpClientProvider.fetchText(url)
        val data = json.parseToJsonElement(raw).jsonObject["data"]?.jsonArray.orEmpty()
        return data.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val attrs = obj["attributes"]?.jsonObject ?: return@mapNotNull null
            val ch = attrs["chapter"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val title = attrs["title"]?.jsonPrimitive?.content ?: ""
            val lang = attrs["translatedLanguage"]?.jsonPrimitive?.content ?: "en"
            // Pages are often absent for external chapters; keep the chapter anyway.
            val pages = attrs["pages"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            ManhwaChapter(
                id = id,
                manhwaId = manhwaId,
                chapterNumber = ch,
                title = title.ifBlank { "Chapter $ch" },
                language = lang.uppercase(),
                pageCount = pages,
            )
        }.sortedWith(
            compareBy<ManhwaChapter> { languageRank(it.language) }
                .thenByDescending { it.chapterNumber.toDoubleOrNull() ?: 0.0 }
        ).distinctBy { it.chapterNumber }
    }

    private fun languageRank(language: String): Int = when (language.lowercase()) {
        "es", "es-la" -> 0
        "en" -> 1
        else -> 2
    }

    suspend fun fetchChapterPages(chapterId: String): List<String> {
        val raw = HttpClientProvider.fetchText("$apiBase/at-home/server/$chapterId")
        val root = json.parseToJsonElement(raw).jsonObject
        val baseUrl = root["baseUrl"]?.jsonPrimitive?.content ?: return emptyList()
        val chapterObj = root["chapter"]?.jsonObject ?: return emptyList()
        val hash = chapterObj["hash"]?.jsonPrimitive?.content ?: return emptyList()
        val pages = chapterObj["data"]?.jsonArray.orEmpty()
        return pages.mapNotNull { fileEl ->
            val fileName = fileEl.jsonPrimitive.content
            val url = "$baseUrl/data/$hash/$fileName"
            if (HttpClientProvider.isSafeHttpUrl(url)) url else null
        }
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
