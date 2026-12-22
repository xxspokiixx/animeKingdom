package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CloudSyncRepository
import com.example.data.local.DownloadedEpisodeEntity
import com.example.data.local.DownloadedManhwaChapterEntity
import com.example.data.local.LanguageStore
import com.example.data.offline.NetworkMonitor
import com.example.data.offline.NetworkStatus
import com.example.data.offline.NotificationHelper
import com.example.data.offline.OfflineDownloadManager
import com.example.data.remote.CloudflareChallengeException
import com.example.data.remote.MediaRepository
import com.example.model.AnimeCatalogFilters
import com.example.model.AnimeDetail
import com.example.model.AnimeItem
import com.example.model.AnimeSource
import com.example.model.AppLanguage
import com.example.model.AppNotification
import com.example.model.ContentRating
import com.example.model.ManhwaDetail
import com.example.model.ManhwaItem
import com.example.model.MediaType
import com.example.model.NotificationCategory
import com.example.model.ReaderDirection
import com.example.model.SubtitleTrack
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.VideoServerOption
import com.example.model.WatchStatus
import com.example.model.WatchlistItem
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class KuroStreamViewModel(
    private val appContext: Context,
    private val cloudRepo: CloudSyncRepository,
    private val mediaRepo: MediaRepository,
    private val downloadManager: OfflineDownloadManager,
    private val networkMonitor: NetworkMonitor,
    private val languageStore: LanguageStore,
    val currentUserId: String,
) : ViewModel() {

    val networkStatus: StateFlow<NetworkStatus> = networkMonitor.status

    val userProfile: StateFlow<UserProfile?> = cloudRepo.observeProfile(currentUserId)
        .catch { err ->
            unwrapFirestoreError(err, "profile")
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val preferences: StateFlow<UserPreferences> = cloudRepo.observePreferences(currentUserId)
        .catch { err ->
            unwrapFirestoreError(err, "preferences")
            emit(UserPreferences(userId = currentUserId))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserPreferences(userId = currentUserId))

    val watchlistState: StateFlow<UiState<List<WatchlistItem>>> = cloudRepo.observeWatchlist(currentUserId)
        .map<List<WatchlistItem>, UiState<List<WatchlistItem>>> { UiState.Success(it) }
        .catch { err ->
            val msg = unwrapFirestoreError(err, "watchlist")
            emit(UiState.Error(msg))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notifications: StateFlow<List<AppNotification>> = cloudRepo.observeNotifications(currentUserId)
        .catch { err ->
            unwrapFirestoreError(err, "notifications")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val downloadedEpisodes: StateFlow<List<DownloadedEpisodeEntity>> = downloadManager.downloadedEpisodes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val downloadedChapters: StateFlow<List<DownloadedManhwaChapterEntity>> = downloadManager.downloadedChapters
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedAnimeSource = MutableStateFlow(AnimeSource.ANIMEFLV)
    val selectedAnimeSource: StateFlow<AnimeSource> = _selectedAnimeSource.asStateFlow()

    private val _animeFilters = MutableStateFlow(AnimeCatalogFilters())
    val animeFilters: StateFlow<AnimeCatalogFilters> = _animeFilters.asStateFlow()

    private val _selectedAnimeCategory = MutableStateFlow("")
    val selectedAnimeCategory: StateFlow<String> = _selectedAnimeCategory.asStateFlow()

    private val _selectedAnimeGenre = MutableStateFlow("")
    val selectedAnimeGenre: StateFlow<String> = _selectedAnimeGenre.asStateFlow()

    private val _selectedAnimeStatus = MutableStateFlow("")
    val selectedAnimeStatus: StateFlow<String> = _selectedAnimeStatus.asStateFlow()

    private val _selectedAnimeSort = MutableStateFlow("")
    val selectedAnimeSort: StateFlow<String> = _selectedAnimeSort.asStateFlow()

    private val _animeHasMore = MutableStateFlow(true)
    val animeHasMore: StateFlow<Boolean> = _animeHasMore.asStateFlow()

    private val _animePage = MutableStateFlow(1)
    val animePage: StateFlow<Int> = _animePage.asStateFlow()

    private var animeQuery = ""

    private val _selectedManhwaSource = MutableStateFlow(AnimeSource.MANGADEX)
    val selectedManhwaSource: StateFlow<AnimeSource> = _selectedManhwaSource.asStateFlow()

    private val _manhwaPage = MutableStateFlow(1)
    val manhwaPage: StateFlow<Int> = _manhwaPage.asStateFlow()

    private val _manhwaHasMore = MutableStateFlow(true)
    val manhwaHasMore: StateFlow<Boolean> = _manhwaHasMore.asStateFlow()

    private val _manhwaSections = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val manhwaSections: StateFlow<List<Pair<String, String>>> = _manhwaSections.asStateFlow()

    private val _selectedManhwaCategory = MutableStateFlow("")
    val selectedManhwaCategory: StateFlow<String> = _selectedManhwaCategory.asStateFlow()

    private var manhwaQuery = ""

    private val _animeFeed = MutableStateFlow<UiState<List<AnimeItem>>>(UiState.Loading)
    val animeFeed: StateFlow<UiState<List<AnimeItem>>> = _animeFeed.asStateFlow()

    private val _manhwaFeed = MutableStateFlow<UiState<List<ManhwaItem>>>(UiState.Loading)
    val manhwaFeed: StateFlow<UiState<List<ManhwaItem>>> = _manhwaFeed.asStateFlow()

    private val _selectedAnimeDetail = MutableStateFlow<UiState<AnimeDetail>?>(null)
    val selectedAnimeDetail: StateFlow<UiState<AnimeDetail>?> = _selectedAnimeDetail.asStateFlow()

    private val _selectedManhwaDetail = MutableStateFlow<UiState<ManhwaDetail>?>(null)
    val selectedManhwaDetail: StateFlow<UiState<ManhwaDetail>?> = _selectedManhwaDetail.asStateFlow()

    private val _episodeServers = MutableStateFlow<UiState<List<VideoServerOption>>>(UiState.Loading)
    val episodeServers: StateFlow<UiState<List<VideoServerOption>>> = _episodeServers.asStateFlow()

    private val _readerPages = MutableStateFlow<UiState<List<String>>>(UiState.Loading)
    val readerPages: StateFlow<UiState<List<String>>> = _readerPages.asStateFlow()

    private val _biometricUnlocked = MutableStateFlow(false)
    val biometricUnlocked: StateFlow<Boolean> = _biometricUnlocked.asStateFlow()

    private val _parentalTempUnlocked = MutableStateFlow(false)
    val parentalTempUnlocked: StateFlow<Boolean> = _parentalTempUnlocked.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _cloudflarePromptUrl = MutableStateFlow<String?>(null)
    val cloudflarePromptUrl: StateFlow<String?> = _cloudflarePromptUrl.asStateFlow()

    private var previousNetworkConnected: Boolean? = null

    val isEffectiveOffline: StateFlow<Boolean> = combine(
        preferences,
        networkStatus
    ) { prefs, net ->
        prefs.offlineModeEnabled || !net.isConnected
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    init {
        viewModelScope.launch {
            cloudRepo.ensureUserSessionSynced()
            refreshAnimeFeed()
            refreshManhwaFeed()
        }
        viewModelScope.launch {
            networkStatus.collect { net ->
                val prev = previousNetworkConnected
                if (prev != null && prev != net.isConnected) {
                    val title = if (net.isConnected) "Back Online (${net.label})" else "Device Went Offline"
                    val msg = if (net.isConnected) {
                        "Live streaming and multi-device sync resumed."
                    } else {
                        "Switched to offline vault for downloaded episodes & manhwa chapters."
                    }
                    if (preferences.value.notifyOfflineStatus) {
                        NotificationHelper.showLocalNotification(
                            appContext,
                            NotificationCategory.OFFLINE_STATUS,
                            title,
                            msg,
                        )
                    }
                    _snackbarMessage.value = "$title — $msg"
                }
                previousNetworkConnected = net.isConnected
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearCloudflarePrompt() {
        _cloudflarePromptUrl.value = null
    }

    fun markBiometricUnlocked() {
        _biometricUnlocked.value = true
    }

    fun unlockParentalTemporarily(pin: String): Boolean {
        val prefs = preferences.value
        val expectedHash = prefs.parentalPinHash
        val enteredHash = CloudSyncRepository.hashPin(pin, currentUserId)
        val ok = !expectedHash.isNullOrBlank() && expectedHash == enteredHash
        if (ok) {
            _parentalTempUnlocked.value = true
        }
        return ok
    }

    fun isContentRestricted(adultRated: Boolean): Boolean {
        val prefs = preferences.value
        if (!prefs.parentalControlEnabled || _parentalTempUnlocked.value) return false
        return adultRated || prefs.parsedMaxRating == ContentRating.ALL && false
    }

    fun selectAnimeSource(source: AnimeSource) {
        _selectedAnimeSource.value = source
        // Xtream has its own tabs; Live is the default so only one section loads.
        _selectedAnimeCategory.value = if (source == AnimeSource.EXPERIMENTAL) "Live" else ""
        _selectedAnimeGenre.value = ""
        _selectedAnimeStatus.value = ""
        _selectedAnimeSort.value = ""
        viewModelScope.launch {
            _animeFilters.value = mediaRepo.loadAnimeFilters(source)
        }
        refreshAnimeFeed()
    }

    fun selectAnimeCategory(value: String) {
        _selectedAnimeCategory.value = value
        refreshAnimeFeed()
    }

    fun selectAnimeGenre(value: String) {
        _selectedAnimeGenre.value = value
        refreshAnimeFeed()
    }

    fun selectAnimeStatus(value: String) {
        _selectedAnimeStatus.value = value
        refreshAnimeFeed()
    }

    fun selectAnimeSort(value: String) {
        _selectedAnimeSort.value = value
        refreshAnimeFeed()
    }

    fun filterAnimeByTag(source: AnimeSource, tag: String) {
        _selectedAnimeSource.value = source
        _selectedAnimeCategory.value = if (source == AnimeSource.EXPERIMENTAL) "Live" else ""
        _selectedAnimeGenre.value = tag
        _selectedAnimeStatus.value = ""
        _selectedAnimeSort.value = ""
        viewModelScope.launch {
            _animeFilters.value = mediaRepo.loadAnimeFilters(source)
        }
        refreshAnimeFeed()
    }

    fun selectManhwaSource(source: AnimeSource) {
        _selectedManhwaSource.value = source
        _selectedManhwaCategory.value = ""
        viewModelScope.launch {
            _manhwaSections.value = mediaRepo.loadManhwaSections(source)
        }
        refreshManhwaFeed()
    }

    fun selectManhwaCategory(slug: String) {
        if (_selectedManhwaCategory.value == slug) return
        _selectedManhwaCategory.value = slug
        refreshManhwaFeed()
    }

    fun clearAnimeFilters() {
        _selectedAnimeCategory.value = if (_selectedAnimeSource.value == AnimeSource.EXPERIMENTAL) "Live" else ""
        _selectedAnimeGenre.value = ""
        _selectedAnimeStatus.value = ""
        _selectedAnimeSort.value = ""
        refreshAnimeFeed()
    }

    fun clearManhwaFilters() {
        _selectedManhwaCategory.value = ""
        refreshManhwaFeed()
    }

    fun refreshAnimeFeed(query: String = "") {
        viewModelScope.launch {
            _animeFeed.value = UiState.Loading
            _animePage.value = 1
            _animeHasMore.value = true
            animeQuery = query.trim()
            val offline = isEffectiveOffline.value
            val source = _selectedAnimeSource.value
            val res = if (animeQuery.isBlank()) {
                mediaRepo.loadAnimeFeed(
                    source,
                    offline,
                    page = 1,
                    category = _selectedAnimeCategory.value.ifBlank { null },
                    genre = _selectedAnimeGenre.value.ifBlank { null },
                    status = _selectedAnimeStatus.value.ifBlank { null },
                    sort = _selectedAnimeSort.value.ifBlank { null },
                )
            } else {
                mediaRepo.searchAnime(source, animeQuery)
            }
            res.onSuccess { list ->
                val filtered = if (preferences.value.parentalControlEnabled &&
                    preferences.value.parsedMaxRating != ContentRating.MATURE &&
                    !_parentalTempUnlocked.value
                ) {
                    list.filterNot { it.adultRated }
                } else list
                _animeFeed.value = UiState.Success(filtered)
                _animeHasMore.value = animeQuery.isBlank() && list.isNotEmpty()
            }.onFailure { err ->
                if (err is CloudflareChallengeException) {
                    _cloudflarePromptUrl.value = err.challengeUrl
                }
                _animeFeed.value = UiState.Error(err.message ?: "Unable to load ${source.label} feed")
                _animeHasMore.value = false
            }
        }
    }

    fun loadMoreAnime() {
        val current = _animeFeed.value as? UiState.Success ?: return
        if (!_animeHasMore.value || animeQuery.isNotBlank()) return
        if (isEffectiveOffline.value) {
            _snackbarMessage.value = "Offline Mode active. Load more requires a connection."
            return
        }
        viewModelScope.launch {
            val nextPage = _animePage.value + 1
            val source = _selectedAnimeSource.value
            mediaRepo.loadAnimeFeed(
                source,
                false,
                page = nextPage,
                category = _selectedAnimeCategory.value.ifBlank { null },
                genre = _selectedAnimeGenre.value.ifBlank { null },
                status = _selectedAnimeStatus.value.ifBlank { null },
                sort = _selectedAnimeSort.value.ifBlank { null },
            ).onSuccess { more ->
                val merged = (current.data + more).distinctBy { it.id }
                _animeFeed.value = UiState.Success(merged)
                _animePage.value = nextPage
                _animeHasMore.value = merged.size > current.data.size
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Unable to load more ${source.label} titles"
                _animeHasMore.value = false
            }
        }
    }

    fun refreshManhwaFeed(query: String = "") {
        viewModelScope.launch {
            _manhwaFeed.value = UiState.Loading
            _manhwaPage.value = 1
            _manhwaHasMore.value = true
            manhwaQuery = query.trim()
            val offline = isEffectiveOffline.value
            val allowMature = !preferences.value.parentalControlEnabled ||
                preferences.value.parsedMaxRating == ContentRating.MATURE ||
                _parentalTempUnlocked.value
            val source = _selectedManhwaSource.value
            val res = if (manhwaQuery.isBlank()) {
                mediaRepo.loadManhwaFeed(
                    source,
                    allowMature,
                    offline,
                    page = 1,
                    category = _selectedManhwaCategory.value.ifBlank { null },
                )
            } else {
                mediaRepo.searchManhwa(source, manhwaQuery, allowMature)
            }
            res.onSuccess { list ->
                _manhwaFeed.value = UiState.Success(list)
                _manhwaHasMore.value = manhwaQuery.isBlank() && list.isNotEmpty()
            }.onFailure { err ->
                _manhwaFeed.value = UiState.Error(err.message ?: "Unable to load ${source.label} catalog")
                _manhwaHasMore.value = false
            }
        }
    }

    fun loadMoreManhwa() {
        val current = _manhwaFeed.value as? UiState.Success ?: return
        if (!_manhwaHasMore.value || manhwaQuery.isNotBlank()) return
        if (isEffectiveOffline.value) {
            _snackbarMessage.value = "Offline Mode active. Load more requires a connection."
            return
        }
        viewModelScope.launch {
            val nextPage = _manhwaPage.value + 1
            val source = _selectedManhwaSource.value
            val allowMature = !preferences.value.parentalControlEnabled ||
                preferences.value.parsedMaxRating == ContentRating.MATURE ||
                _parentalTempUnlocked.value
            mediaRepo.loadManhwaFeed(
                source,
                allowMature,
                false,
                page = nextPage,
                category = _selectedManhwaCategory.value.ifBlank { null },
            ).onSuccess { more ->
                    val merged = (current.data + more).distinctBy { it.id }
                    _manhwaFeed.value = UiState.Success(merged)
                    _manhwaPage.value = nextPage
                    _manhwaHasMore.value = merged.size > current.data.size
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to load more ${source.label} titles"
                    _manhwaHasMore.value = false
                }
        }
    }

    fun loadAnimeDetail(source: AnimeSource, slug: String) {
        viewModelScope.launch {
            _selectedAnimeDetail.value = UiState.Loading
            mediaRepo.fetchAnimeDetail(source, slug)
                .onSuccess { detail ->
                    val covered = if (detail.coverUrl.isBlank()) {
                        val cached = (_animeFeed.value as? UiState.Success)?.data
                            ?.firstOrNull { it.id == detail.id && it.source == detail.source }
                        if (cached != null && cached.coverUrl.isNotBlank()) {
                            detail.copy(coverUrl = cached.coverUrl)
                        } else detail
                    } else detail
                    _selectedAnimeDetail.value = UiState.Success(covered)
                }
                .onFailure { _selectedAnimeDetail.value = UiState.Error(it.message ?: "Failed to load anime details") }
        }
    }

    fun loadManhwaDetail(manhwaId: String) {
        viewModelScope.launch {
            _selectedManhwaDetail.value = UiState.Loading
            mediaRepo.fetchManhwaDetail(manhwaId)
                .onSuccess { _selectedManhwaDetail.value = UiState.Success(it) }
                .onFailure { _selectedManhwaDetail.value = UiState.Error(it.message ?: "Failed to load manhwa details") }
        }
    }

    fun loadEpisodeServers(source: AnimeSource, episodeSlug: String) {
        viewModelScope.launch {
            _episodeServers.value = UiState.Loading
            mediaRepo.fetchEpisodeServers(source, episodeSlug)
                .onSuccess { _episodeServers.value = UiState.Success(it) }
                .onFailure { _episodeServers.value = UiState.Error(it.message ?: "Failed to load video servers") }
        }
    }

    fun loadManhwaChapterPages(chapterId: String) {
        viewModelScope.launch {
            _readerPages.value = UiState.Loading
            val downloaded = downloadedChapters.value.firstOrNull { it.id == chapterId && it.status == "COMPLETED" }
            if (downloaded != null) {
                val localPaths = downloadManager.decodeChapterPagePaths(downloaded)
                if (localPaths.isNotEmpty()) {
                    _readerPages.value = UiState.Success(localPaths)
                    return@launch
                }
            }
            if (isEffectiveOffline.value) {
                _readerPages.value = UiState.Error("Offline Mode active. Download this chapter to read without internet.")
                return@launch
            }
            mediaRepo.fetchManhwaChapterPages(chapterId)
                .onSuccess { _readerPages.value = UiState.Success(it) }
                .onFailure { _readerPages.value = UiState.Error(it.message ?: "Failed to load chapter pages") }
        }
    }

    fun downloadManhwaChapter(
        manhwaId: String,
        manhwaTitle: String,
        chapterId: String,
        chapterNumber: String,
        chapterTitle: String,
        coverUrl: String,
    ) {
        viewModelScope.launch {
            _snackbarMessage.value = "Downloading $manhwaTitle Ch. $chapterNumber for offline reading..."
            downloadManager.downloadManhwaChapter(
                manhwaId = manhwaId,
                manhwaTitle = manhwaTitle,
                chapterId = chapterId,
                chapterNumber = chapterNumber,
                chapterTitle = chapterTitle,
                coverUrl = coverUrl,
                notifyOffline = preferences.value.notifyOfflineStatus,
            ).onSuccess {
                _snackbarMessage.value = "Saved $manhwaTitle Ch. $chapterNumber offline!"
            }.onFailure { err ->
                _snackbarMessage.value = "Download failed: ${err.message}"
            }
        }
    }

    fun downloadAnimeEpisode(
        animeId: String,
        animeTitle: String,
        source: String,
        episodeNumber: Int,
        coverUrl: String,
        streamUrl: String,
        streamReferer: String? = null,
        subtitleTrack: SubtitleTrack?,
    ) {
        viewModelScope.launch {
            _snackbarMessage.value = "Downloading $animeTitle Ep. $episodeNumber..."
            downloadManager.downloadAnimeEpisode(
                animeId = animeId,
                animeTitle = animeTitle,
                source = source,
                episodeNumber = episodeNumber,
                coverUrl = coverUrl,
                streamUrl = streamUrl,
                streamReferer = streamReferer,
                subtitleTrack = subtitleTrack,
                notifyOffline = preferences.value.notifyOfflineStatus,
            ).onSuccess {
                _snackbarMessage.value = "Saved $animeTitle Ep. $episodeNumber for offline viewing!"
            }.onFailure { err ->
                _snackbarMessage.value = "Episode download failed: ${err.message}"
            }
        }
    }

    fun deleteDownloadedEpisode(entity: DownloadedEpisodeEntity) {
        viewModelScope.launch {
            downloadManager.deleteEpisode(entity)
            _snackbarMessage.value = "Removed ${entity.animeTitle} Ep. ${entity.episodeNumber} from offline storage."
        }
    }

    fun deleteDownloadedChapter(entity: DownloadedManhwaChapterEntity) {
        viewModelScope.launch {
            downloadManager.deleteChapter(entity)
            _snackbarMessage.value = "Removed ${entity.manhwaTitle} Ch. ${entity.chapterNumber} from offline storage."
        }
    }

    fun addOrUpdateWatchlist(
        mediaId: String,
        mediaType: MediaType,
        source: String,
        title: String,
        coverUrl: String?,
        status: WatchStatus,
        progress: Long,
        totalCount: Long,
        adultRated: Boolean,
        notifyNewReleases: Boolean = true,
    ) {
        viewModelScope.launch {
            cloudRepo.upsertWatchlistItem(
                mediaId = mediaId,
                mediaType = mediaType,
                source = source,
                title = title,
                coverUrl = coverUrl,
                status = status,
                progress = progress,
                totalCount = totalCount,
                adultRated = adultRated,
                notifyNewReleases = notifyNewReleases,
            ).onSuccess {
                _snackbarMessage.value = "Synced \"$title\" to cloud watchlist"
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Failed to sync watchlist"
            }
        }
    }

    fun syncPlaybackProgress(itemId: String, progress: Long, positionMs: Long, status: WatchStatus) {
        viewModelScope.launch {
            cloudRepo.updateWatchProgress(itemId, progress, positionMs, status)
        }
    }

    fun toggleWatchlistReleaseAlert(item: WatchlistItem) {
        viewModelScope.launch {
            cloudRepo.toggleWatchlistAlerts(item.id, !item.notifyNewReleases)
        }
    }

    fun removeFromWatchlist(itemId: String) {
        viewModelScope.launch {
            cloudRepo.removeFromWatchlist(itemId)
                .onSuccess { _snackbarMessage.value = "Removed from watchlist" }
        }
    }

    fun checkWatchlistReleasesNow() {
        viewModelScope.launch {
            val items = (watchlistState.value as? UiState.Success)?.data.orEmpty()
                .filter { it.notifyNewReleases }
            if (items.isEmpty()) {
                _snackbarMessage.value = "Add anime or manhwa with alerts enabled to check releases."
                return@launch
            }
            var updatesFound = 0
            for (item in items) {
                val latest: Long = if (item.parsedMediaType == MediaType.ANIME) {
                    val detail = mediaRepo.fetchAnimeDetail(item.parsedSource, item.mediaId).getOrNull()
                    (detail?.episodes?.maxOfOrNull { it.episodeNumber } ?: 0).toLong()
                } else {
                    val detail = mediaRepo.fetchManhwaDetail(item.mediaId).getOrNull()
                    detail?.chapters?.mapNotNull { it.chapterNumber.toDoubleOrNull()?.toLong() }?.maxOrNull() ?: 0L
                }
                if (latest > item.latestKnownCount) {
                    updatesFound++
                    cloudRepo.updateLatestKnownCount(item.id, latest)
                    val label = if (item.parsedMediaType == MediaType.ANIME) "Episode $latest" else "Chapter $latest"
                    val msg = "${item.title} released $label on ${item.parsedSource.label}!"
                    if (preferences.value.notifyNewEpisodes) {
                        NotificationHelper.showLocalNotification(
                            appContext,
                            NotificationCategory.NEW_EPISODE,
                            "New Release: ${item.title}",
                            msg,
                        )
                    }
                    cloudRepo.logNotification(
                        type = NotificationCategory.NEW_EPISODE,
                        title = "New Release: ${item.title}",
                        message = msg,
                        mediaId = item.mediaId,
                    )
                }
            }
            _snackbarMessage.value = if (updatesFound > 0) {
                "Found $updatesFound new release(s)!"
            } else {
                "All tracked titles are up to date."
            }
        }
    }

    fun updatePlaybackSettings(
        speed: Double,
        subtitleLang: String,
        subtitleScale: Double,
        readerDirection: ReaderDirection,
    ) {
        viewModelScope.launch {
            cloudRepo.updatePlaybackPreferences(speed, subtitleLang, subtitleScale, readerDirection)
        }
    }

    fun toggleOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            cloudRepo.updateOfflineMode(enabled)
            if (preferences.value.notifyOfflineStatus) {
                NotificationHelper.showLocalNotification(
                    appContext,
                    NotificationCategory.OFFLINE_STATUS,
                    if (enabled) "Offline Viewing Mode On" else "Online Streaming Restored",
                    if (enabled) "Data Saver enabled. Using local downloads only." else "Connected to live sources.",
                )
            }
        }
    }

    fun toggleBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            cloudRepo.updateBiometricLock(enabled)
            if (!enabled) _biometricUnlocked.value = true
            if (preferences.value.notifyAccountActivity) {
                NotificationHelper.showLocalNotification(
                    appContext,
                    NotificationCategory.ACCOUNT_ACTIVITY,
                    if (enabled) "Biometric Lock Enabled" else "Biometric Lock Disabled",
                    "Account security setting synced across your devices.",
                )
            }
        }
    }

    fun updateParentalControls(enabled: Boolean, rawPin: String?, maxRating: ContentRating) {
        viewModelScope.launch {
            val hash = if (!rawPin.isNullOrBlank()) CloudSyncRepository.hashPin(rawPin, currentUserId) else null
            cloudRepo.updateParentalControls(enabled, hash, maxRating)
            _parentalTempUnlocked.value = false
            refreshAnimeFeed()
            refreshManhwaFeed()
            if (preferences.value.notifyAccountActivity) {
                NotificationHelper.showLocalNotification(
                    appContext,
                    NotificationCategory.ACCOUNT_ACTIVITY,
                    "Parental Controls Updated",
                    "Content filter: ${maxRating.label} (Enabled: $enabled)",
                )
            }
            _snackbarMessage.value = "Parental controls synced"
        }
    }

    fun updateNotificationToggles(episodes: Boolean, account: Boolean, offline: Boolean) {
        viewModelScope.launch {
            cloudRepo.updateNotificationToggles(episodes, account, offline)
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            languageStore.setLanguage(language)
            cloudRepo.updateAppLanguage(language)
            _snackbarMessage.value = if (language == AppLanguage.ES) {
                "Idioma cambiado a Español"
            } else {
                "Language switched to English"
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { cloudRepo.markNotificationRead(id) }
    }

    fun deleteNotification(id: String) {
        viewModelScope.launch { cloudRepo.deleteNotification(id) }
    }

    private fun unwrapFirestoreError(error: Throwable, tag: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w("KuroStreamVM", "Error observing $tag", root)
        return root.message ?: "Failed to sync $tag"
    }

    override fun onCleared() {
        super.onCleared()
        networkMonitor.unregister()
    }
}
