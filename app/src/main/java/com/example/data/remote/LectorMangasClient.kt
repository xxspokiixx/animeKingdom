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

class LectorMangasClient {

    companion object {
        const val ID_PREFIX = "LECTORMANGAS|"

        private const val API_BASE = "https://api.zerocomics.net/api/series"
        private const val SITE_BASE = "https://lector-mangas.lat"

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        fun parseCatalog(raw: String): List<ManhwaItem> =
            catalogObjects(raw).mapNotNull { toItem(it) }

        fun parseDetail(raw: String, id: String): ManhwaDetail {
            val slug = stripPrefix(id)
            val manhwaId = ID_PREFIX + slug
            val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            val data = (root?.get("data") as? JsonObject)
                ?: throw IllegalStateException("Series not found: $slug")

            val chapters = (data["capitulos"] as? JsonArray)
                ?.mapNotNull { el ->
                    val chapter = el as? JsonObject ?: return@mapNotNull null
                    val numero = str(chapter, "numero") ?: return@mapNotNull null
                    ManhwaChapter(
                        id = "$manhwaId|$numero",
                        manhwaId = manhwaId,
                        chapterNumber = numero,
                        title = str(chapter, "titulo")?.takeIf { it.isNotBlank() }
                            ?: "Chapter $numero",
                        language = "ES",
                        // shortcut: API omits per-chapter page count; raise to real count when exposed
                        pageCount = 1,
                    )
                } ?: emptyList()

            return ManhwaDetail(
                id = manhwaId,
                title = str(data, "titulo")?.takeIf { it.isNotBlank() } ?: slug,
                coverUrl = str(data, "portada").orEmpty(),
                author = "Unknown",
                synopsis = str(data, "sinopsis").orEmpty(),
                status = mapStatus(str(data, "estado")),
                contentRating = mapRating(isAdult(data)),
                tags = strList(data, "generos"),
                chapters = chapters,
            )
        }

        fun parseChapterPages(html: String): List<String> =
            Jsoup.parse(html)
                .select("img[src]")
                .map { it.attr("src").trim() }
                .filter { src ->
                    val path = src.substringBefore('?').substringBefore('#')
                    (src.startsWith("https://", ignoreCase = true) ||
                        src.startsWith("http://", ignoreCase = true)) &&
                        path.contains("/capitulos/") &&
                        (path.endsWith(".webp", ignoreCase = true) ||
                            path.endsWith(".jpg", ignoreCase = true) ||
                            path.endsWith(".png", ignoreCase = true))
                }
                .distinct()

        fun chapterPageUrl(chapterId: String): String? {
            val parts = stripPrefix(chapterId).split("|")
            val slug = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return null
            val numero = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            return "$SITE_BASE/comics/$slug/capitulo-$numero"
        }

        private fun catalogUrl(page: Int): String =
            if (page > 1) "$API_BASE?page=$page" else API_BASE

        private fun catalogObjects(raw: String): List<JsonObject> {
            val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
                ?: return emptyList()
            return (root["data"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
        }

        private fun toItem(obj: JsonObject): ManhwaItem? {
            val slug = str(obj, "slug")?.takeIf { it.isNotBlank() } ?: return null
            val latest = (obj["ultimo_capitulo"] as? JsonObject)
                ?.let { str(it, "numero") }
                .orEmpty()
            return ManhwaItem(
                id = ID_PREFIX + slug,
                title = str(obj, "titulo")?.takeIf { it.isNotBlank() } ?: slug,
                coverUrl = str(obj, "portada").orEmpty(),
                status = mapStatus(str(obj, "estado")),
                contentRating = mapRating(isAdult(obj)),
                tags = strList(obj, "generos"),
                latestChapter = latest,
            )
        }

        private fun str(obj: JsonObject, key: String): String? {
            val element = obj[key] ?: return null
            if (element == JsonNull) return null
            return (element as? JsonPrimitive)?.content
        }

        private fun strList(obj: JsonObject, key: String): List<String> =
            (obj[key] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.content }
                ?: emptyList()

        private fun isAdult(obj: JsonObject): Boolean =
            str(obj, "adulto")?.equals("true", ignoreCase = true) == true

        private fun mapStatus(estado: String?): String {
            val value = estado.orEmpty()
            return if (value.contains("finaliz", ignoreCase = true) ||
                value.contains("complet", ignoreCase = true)
            ) "completed" else "ongoing"
        }

        private fun mapRating(adult: Boolean): String = if (adult) "erotica" else "safe"

        private fun stripPrefix(id: String): String =
            if (id.startsWith(ID_PREFIX)) id.removePrefix(ID_PREFIX) else id
    }

    suspend fun fetchCatalog(page: Int = 1): List<ManhwaItem> =
        LectorMangasClient.parseCatalog(HttpClientProvider.fetchText(catalogUrl(page), referer = SITE_BASE))

    suspend fun search(query: String): List<ManhwaItem> {
        val needle = query.trim()
        if (needle.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(needle, "UTF-8")
        val raw = HttpClientProvider.fetchText("$API_BASE?q=$encoded", referer = SITE_BASE)
        return LectorMangasClient.parseCatalog(raw)
    }

    suspend fun fetchDetail(id: String): ManhwaDetail {
        val slug = stripPrefix(id)
        val raw = HttpClientProvider.fetchText("$API_BASE/$slug", referer = SITE_BASE)
        return LectorMangasClient.parseDetail(raw, id)
    }

    suspend fun fetchChapterPages(chapterId: String): List<String> {
        val url = chapterPageUrl(chapterId) ?: return emptyList()
        val html = HttpClientProvider.fetchText(url, referer = SITE_BASE)
        return LectorMangasClient.parseChapterPages(html)
            .filter { HttpClientProvider.isSafeHttpUrl(it) }
    }
}
