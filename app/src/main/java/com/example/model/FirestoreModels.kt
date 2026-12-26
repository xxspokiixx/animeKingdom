package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MediaType {
    ANIME,
    MANHWA;

    companion object {
        fun fromRaw(raw: String): MediaType =
            entries.firstOrNull { it.name == raw } ?: ANIME
    }
}

enum class AnimeSource(val label: String, val baseUrl: String) {
    ANIMEFLV("AnimeFLV", "https://animeflv.or.at"),
    TIOANIME("TioAnime", "https://tioanime.com"),
    JKANIME("JKAnime", "https://jkanime.net"),
    MANGADEX("MangaDex", "https://api.mangadex.org"),
    MANHWAWEB("ManhwaWeb", "https://manhwaweb.com"),
    LECTORMANGAS("LectorMangas", "https://lector-mangas.lat"),
    KYUDENZONE("Kyudenzone", "https://kyudenzone.com"),
    MANGAKATANA("MangaKatana", "https://mangakatana.com"),
    EXPERIMENTAL("Experimental", ""),
    LOCAL("Offline Vault", "");

    companion object {
        fun fromRaw(raw: String): AnimeSource =
            entries.firstOrNull { it.name == raw } ?: ANIMEFLV

        fun fromManhwaId(raw: String): AnimeSource =
            entries.firstOrNull { raw.startsWith("${it.name}|") } ?: MANGADEX

        val manhwaSources = listOf(MANGADEX, MANHWAWEB, LECTORMANGAS, KYUDENZONE, MANGAKATANA)
    }
}

enum class AppLanguage(val code: String, val label: String) {
    EN("EN", "English"),
    ES("ES", "Español");

    companion object {
        fun fromRaw(raw: String): AppLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: EN
    }
}

enum class WatchStatus(val displayLabel: String) {
    WATCHING("Watching"),
    READING("Reading"),
    PLAN_TO("Plan to Watch/Read"),
    COMPLETED("Completed");

    companion object {
        fun fromRaw(raw: String): WatchStatus =
            entries.firstOrNull { it.name == raw } ?: PLAN_TO
    }
}

enum class ContentRating(val label: String, val rank: Int) {
    ALL("Kids & All Ages", 0),
    TEEN("Teen (13+)", 1),
    MATURE("Mature (18+)", 2);

    companion object {
        fun fromRaw(raw: String): ContentRating =
            entries.firstOrNull { it.name == raw } ?: MATURE
    }
}

enum class NotificationCategory(val label: String) {
    NEW_EPISODE("New Release"),
    ACCOUNT_ACTIVITY("Account Activity"),
    OFFLINE_STATUS("Offline Status");

    companion object {
        fun fromRaw(raw: String): NotificationCategory =
            entries.firstOrNull { it.name == raw } ?: ACCOUNT_ACTIVITY
    }
}

enum class ReaderDirection(val label: String) {
    VERTICAL("Vertical Webtoon"),
    PAGED("Horizontal Paged");

    companion object {
        fun fromRaw(raw: String): ReaderDirection =
            entries.firstOrNull { it.name == raw } ?: VERTICAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val lastActiveDevice: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mediaId: String = "",
    val mediaType: String = MediaType.ANIME.name,
    val source: String = AnimeSource.ANIMEFLV.name,
    val title: String = "",
    val coverUrl: String? = null,
    val status: String = WatchStatus.WATCHING.name,
    val progress: Long = 0L,
    val totalCount: Long = 0L,
    val latestKnownCount: Long = 0L,
    val playbackPositionMs: Long = 0L,
    val adultRated: Boolean = false,
    val notifyNewReleases: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedMediaType: MediaType get() = MediaType.fromRaw(mediaType)
    val parsedSource: AnimeSource get() = AnimeSource.fromRaw(source)
    val parsedStatus: WatchStatus get() = WatchStatus.fromRaw(status)
    val hasNewRelease: Boolean get() = latestKnownCount > progress
}

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val playbackSpeed: Double = 1.0,
    val defaultSubtitleLang: String = "ES",
    val subtitleFontScale: Double = 1.0,
    val offlineModeEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val parentalControlEnabled: Boolean = false,
    val parentalPinHash: String? = null,
    val maxAllowedRating: String = ContentRating.MATURE.name,
    val notifyNewEpisodes: Boolean = true,
    val notifyAccountActivity: Boolean = true,
    val notifyOfflineStatus: Boolean = true,
    val readerDirection: String = ReaderDirection.VERTICAL.name,
    val appLanguage: String = AppLanguage.EN.code,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedMaxRating: ContentRating get() = ContentRating.fromRaw(maxAllowedRating)
    val parsedReaderDirection: ReaderDirection get() = ReaderDirection.fromRaw(readerDirection)
    val parsedAppLanguage: AppLanguage get() = AppLanguage.fromRaw(appLanguage)
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = NotificationCategory.ACCOUNT_ACTIVITY.name,
    val title: String = "",
    val message: String = "",
    val mediaId: String? = null,
    val read: Boolean = false,
    val deviceName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedType: NotificationCategory get() = NotificationCategory.fromRaw(type)
}
