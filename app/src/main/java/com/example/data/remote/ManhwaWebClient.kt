package com.example.data.remote

import com.example.model.ManhwaChapter
import com.example.model.ManhwaDetail
import com.example.model.ManhwaItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder

private val json = Json { ignoreUnknownKeys = true; isLenient = true }

class ManhwaWebClient {
    companion object { const val ID_PREFIX = "MANHWAWEB|" }

    private val apiBase = "https://api.manhwaweb.com"

    suspend fun fetchCatalog(page: Int = 1): List<ManhwaItem> =
        parseCatalog(HttpClientProvider.fetchText("$apiBase/manhwa/library?buscar=&page=$page"))

    suspend fun search(query: String): List<ManhwaItem> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return parseCatalog(HttpClientProvider.fetchText("$apiBase/manhwa/library?buscar=$encoded"))
    }

    suspend fun fetchDetail(id: String): ManhwaDetail =
        parseDetail(HttpClientProvider.fetchText("$apiBase/manhwa/see/${id.removePrefix(ID_PREFIX)}"))

    suspend fun fetchChapterPages(chapterId: String): List<String> {
        val ref = chapterId.removePrefix(ID_PREFIX)
        for (candidate in seeNewIdCandidates(ref)) {
            val pages = runCatching {
                parseChapterPages(HttpClientProvider.fetchText("$apiBase/chapters/see_new/$candidate"))
            }.getOrDefault(emptyList())
            if (pages.isNotEmpty()) return pages
        }
        return emptyList()
    }
}

// Chapter versions differ per series: newer uploads use _01 (img1mw/img2mw CDN), older
// ones have no suffix (legacy imageshack URLs). Try the live CDN first.
fun seeNewIdCandidates(ref: String): List<String> {
    val parts = ref.split("|")
    if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return emptyList()
    val base = "${parts[0]}-${parts[1]}"
    return listOf("${base}_01", base, "${base}_1")
}

// Pure parsers: single String in, model(s) out, no Android/network calls so they are JVM-testable.

fun parseCatalog(raw: String): List<ManhwaItem> {
    val root = json.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
    val data = root["data"] as? JsonArray ?: return emptyList()
    return data.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        val id = firstText(obj, "real_id", "_id")
        if (id.isEmpty()) return@mapNotNull null
        ManhwaItem(
            id = ManhwaWebClient.ID_PREFIX + id,
            title = firstText(obj, "name_esp", "the_real_name", "name_raw").ifEmpty { id },
            coverUrl = text(obj["_imagen"]) ?: "",
            status = mapStatus(text(obj["_status"])),
            contentRating = mapRating(text(obj["_erotico"])),
            latestChapter = text(obj["_numero_cap"]) ?: "",
        )
    }
}

fun parseDetail(raw: String): ManhwaDetail {
    val obj = json.parseToJsonElement(raw) as? JsonObject
        ?: throw IllegalStateException("Manhwa not found")
    val manhwaId = firstText(obj, "real_id", "_id")
    if (manhwaId.isEmpty()) throw IllegalStateException("Manhwa not found")
    val detailId = ManhwaWebClient.ID_PREFIX + manhwaId
    val count = text(obj["_numero_cap"])?.toIntOrNull()
        ?: (obj["chapters"] as? JsonArray)?.size
        ?: 0
    // shortcut: pageCount is unknown without a per-chapter reader request; real pages come from fetchChapterPages.
    val chapters = (1..count).map { n ->
        ManhwaChapter(
            id = "$detailId|$n",
            manhwaId = detailId,
            chapterNumber = n.toString(),
            title = "Chapter $n",
            language = "ES",
            pageCount = 1,
        )
    }
    val extras = obj["_extras"] as? JsonObject
    val author = (extras?.get("autores") as? JsonArray)
        ?.firstOrNull()?.let { text(it) } ?: "Unknown"
    return ManhwaDetail(
        id = detailId,
        title = firstText(obj, "name_esp", "the_real_name", "_name", "name_raw").ifEmpty { manhwaId },
        coverUrl = text(obj["_imagen"]) ?: "",
        author = author,
        synopsis = text(obj["_sinopsis"]) ?: "",
        status = mapStatus(text(obj["_status"])),
        contentRating = mapRating(text(obj["_erotico"])),
        tags = extractTags(obj["_categoris"]),
        chapters = chapters,
    )
}

fun parseChapterPages(raw: String): List<String> {
    val root = json.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
    val dataObj = root["data"] as? JsonObject
    val img = (root["img"] ?: dataObj?.get("img")) as? JsonArray ?: return emptyList()
    return img.mapNotNull { el ->
        val url = text(el)?.trim()
        if (url != null && HttpClientProvider.isSafeHttpUrl(url)) url else null
    }
}

private fun text(el: JsonElement?): String? =
    (el as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

private fun firstText(obj: JsonObject, vararg keys: String): String {
    for (key in keys) {
        val value = text(obj[key])
        if (value != null) return value
    }
    return ""
}

private fun mapStatus(raw: String?): String {
    val s = raw?.lowercase().orEmpty()
    return if (s.contains("final") || s.contains("complet") || s.contains("termin")) {
        "completed"
    } else {
        "ongoing"
    }
}

private fun mapRating(raw: String?): String = when (raw?.lowercase()) {
    "si", "yes", "true", "1", "erotico", "erotica", "pornographic" -> "erotica"
    else -> "safe"
}

private fun extractTags(el: JsonElement?): List<String> {
    val arr = el as? JsonArray ?: return emptyList()
    return arr.mapNotNull { item ->
        val obj = item as? JsonObject ?: return@mapNotNull null
        text(obj.values.firstOrNull())
    }
}
