package com.example.model

import kotlinx.serialization.Serializable

@Serializable
data class AnimeItem(
    val id: String,
    val title: String,
    val coverUrl: String,
    val source: String,
    val latestEpisode: Int = 0,
    val typeLabel: String = "Anime",
    val adultRated: Boolean = false,
)

@Serializable
data class EpisodeSummary(
    val episodeNumber: Int,
    val episodeSlug: String,
    val animeId: String,
    val title: String = "Episode $episodeNumber",
)

@Serializable
data class SubtitleTrack(
    val languageCode: String,
    val label: String,
    val url: String,
    val mimeType: String = "text/vtt",
)

@Serializable
data class VideoServerOption(
    val serverName: String,
    val audioLang: String,
    val embedUrl: String,
    val directStreamUrl: String? = null,
    val streamReferer: String? = null,
    val streamMimeType: String? = null,
    val subtitles: List<SubtitleTrack> = emptyList(),
)

@Serializable
data class AnimeDetail(
    val id: String,
    val title: String,
    val coverUrl: String,
    val synopsis: String,
    val status: String,
    val genres: List<String>,
    val source: String,
    val adultRated: Boolean,
    val episodes: List<EpisodeSummary>,
    val tags: List<String> = emptyList(),
)

@Serializable
data class ManhwaItem(
    val id: String,
    val title: String,
    val coverUrl: String,
    val status: String,
    val contentRating: String,
    val tags: List<String> = emptyList(),
    val latestChapter: String = "",
) {
    val adultRated: Boolean
        get() = contentRating.equals("erotica", ignoreCase = true) ||
            contentRating.equals("pornographic", ignoreCase = true)
}

@Serializable
data class ManhwaChapter(
    val id: String,
    val manhwaId: String,
    val chapterNumber: String,
    val title: String,
    val language: String,
    val pageCount: Int,
)

@Serializable
data class ManhwaDetail(
    val id: String,
    val title: String,
    val coverUrl: String,
    val author: String,
    val synopsis: String,
    val status: String,
    val contentRating: String,
    val tags: List<String>,
    val chapters: List<ManhwaChapter>,
) {
    val adultRated: Boolean
        get() = contentRating.equals("erotica", ignoreCase = true) ||
            contentRating.equals("pornographic", ignoreCase = true)
}

@Serializable
data class AnimeFilterOption(val value: String, val label: String)

@Serializable
data class AnimeCatalogFilters(
    val categories: List<AnimeFilterOption> = emptyList(),
    val genres: List<AnimeFilterOption> = emptyList(),
    val statuses: List<AnimeFilterOption> = emptyList(),
    val sorts: List<AnimeFilterOption> = emptyList(),
)
