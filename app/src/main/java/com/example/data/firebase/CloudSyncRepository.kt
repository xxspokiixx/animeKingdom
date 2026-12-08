package com.example.data.firebase

import android.content.Context
import android.os.Build
import com.example.R
import com.example.model.AppLanguage
import com.example.model.AppNotification
import com.example.model.ContentRating
import com.example.model.MediaType
import com.example.model.NotificationCategory
import com.example.model.ReaderDirection
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.WatchStatus
import com.example.model.WatchlistItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val guestUserId: String? = null,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid ?: guestUserId
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun currentDeviceName(): String {
        val manu = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        return "$manu $model".take(100).ifBlank { "Android Device" }
    }

    fun sanitizeDocId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "item" }
    }

    suspend fun ensureUserSessionSynced(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: guestUserId
            ?: return Result.failure(IllegalStateException("Unauthenticated"))
        if (auth.currentUser == null) return Result.success(Unit)
        val user = auth.currentUser!!
        val profilePath = "users/$uid"
        val prefsPath = "users/$uid/preferences/settings"
        return try {
            val device = currentDeviceName()
            val displayName = (user.displayName?.take(80)?.ifBlank { null }) ?: "KuroStream Member"
            val email = user.email.orEmpty().take(160)

            val profileRef = db.collection("users").document(uid)
            val existingProfile = profileRef.get().await()
            if (!existingProfile.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "lastActiveDevice" to device,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                profileRef.set(payload).await()
            } else {
                profileRef.update(
                    mapOf(
                        "displayName" to displayName,
                        "email" to email,
                        "lastActiveDevice" to device,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            val prefsRef = db.collection("users").document(uid)
                .collection("preferences").document("settings")
            val existingPrefs = prefsRef.get().await()
            if (!existingPrefs.exists()) {
                val defaultPrefs = mapOf(
                    "userId" to uid,
                    "playbackSpeed" to 1.0,
                    "defaultSubtitleLang" to "ES",
                    "subtitleFontScale" to 1.0,
                    "offlineModeEnabled" to false,
                    "biometricLockEnabled" to false,
                    "parentalControlEnabled" to false,
                    "maxAllowedRating" to ContentRating.MATURE.name,
                    "notifyNewEpisodes" to true,
                    "notifyAccountActivity" to true,
                    "notifyOfflineStatus" to true,
                    "readerDirection" to ReaderDirection.VERTICAL.name,
                    "appLanguage" to AppLanguage.EN.code,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                prefsRef.set(defaultPrefs).await()
            }

            logNotificationInternal(
                uid = uid,
                type = NotificationCategory.ACCOUNT_ACTIVITY,
                title = "Device Synced",
                message = "Signed in and synced watchlist & preferences on $device.",
                mediaId = null,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val path = if (e.message?.contains("preferences") == true) prefsPath else profilePath
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    unwrapAndHandleStreamError(error, OperationType.GET, path, uid)
                }
        )
    }

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/watchlist"
        emitAll(
            db.collection("users").document(uid).collection("watchlist")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WatchlistItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndHandleStreamError(error, OperationType.LIST, path, uid)
                }
        )
    }

    fun observePreferences(userId: String): Flow<UserPreferences> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/preferences/settings"
        emitAll(
            db.collection("users").document(uid).collection("preferences").document("settings")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserPreferences::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: UserPreferences(userId = uid)
                    } else {
                        UserPreferences(userId = uid)
                    }
                }
                .catch { error ->
                    unwrapAndHandleStreamError(error, OperationType.GET, path, uid)
                }
        )
    }

    fun observeNotifications(userId: String): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndHandleStreamError(error, OperationType.LIST, path, uid)
                }
        )
    }

    suspend fun upsertWatchlistItem(
        mediaId: String,
        mediaType: MediaType,
        source: String,
        title: String,
        coverUrl: String?,
        status: WatchStatus,
        progress: Long,
        totalCount: Long,
        adultRated: Boolean,
        notifyNewReleases: Boolean,
    ): Result<Unit> {
        val docId = sanitizeDocId("${mediaType.name}_${source}_$mediaId")
        var path = "users/unauthenticated/watchlist/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("watchlist").document(docId)
            path = ref.path

            val cleanTitle = title.trim().take(200).ifBlank { "Untitled" }
            val cleanMediaId = mediaId.trim().take(180).ifBlank { docId }
            val cleanCover = coverUrl?.trim()?.take(600)?.ifBlank { null }
            val safeProgress = progress.coerceIn(0L, 50_000L)
            val safeTotal = totalCount.coerceIn(0L, 50_000L)

            val existing = ref.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "mediaId" to cleanMediaId,
                    "mediaType" to mediaType.name,
                    "source" to source,
                    "title" to cleanTitle,
                    "coverUrl" to cleanCover,
                    "status" to status.name,
                    "progress" to safeProgress,
                    "totalCount" to safeTotal,
                    "latestKnownCount" to safeTotal,
                    "playbackPositionMs" to 0L,
                    "adultRated" to adultRated,
                    "notifyNewReleases" to notifyNewReleases,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                ref.set(payload).await()
            } else {
                val existingPos = existing.getLong("playbackPositionMs") ?: 0L
                val updateMap = buildMap<String, Any> {
                    put("title", cleanTitle)
                    if (cleanCover != null) put("coverUrl", cleanCover)
                    put("status", status.name)
                    put("progress", safeProgress)
                    put("totalCount", safeTotal)
                    put("latestKnownCount", safeTotal)
                    put("playbackPositionMs", existingPos.coerceIn(0L, 86_400_000L))
                    put("adultRated", adultRated)
                    put("notifyNewReleases", notifyNewReleases)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWatchProgress(
        itemId: String,
        progress: Long,
        playbackPositionMs: Long,
        status: WatchStatus,
    ): Result<Unit> {
        var path = "users/unauthenticated/watchlist/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank()) { "Item ID required" }
            val ref = db.collection("users").document(uid).collection("watchlist").document(itemId)
            path = ref.path
            ref.update(
                mapOf(
                    "progress" to progress.coerceIn(0L, 50_000L),
                    "playbackPositionMs" to playbackPositionMs.coerceIn(0L, 86_400_000L),
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLatestKnownCount(itemId: String, latestCount: Long): Result<Unit> {
        var path = "users/unauthenticated/watchlist/$itemId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("watchlist").document(itemId)
            path = ref.path
            val safeCount = latestCount.coerceIn(0L, 50_000L)
            ref.update(
                mapOf(
                    "totalCount" to safeCount,
                    "latestKnownCount" to safeCount,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleWatchlistAlerts(itemId: String, enabled: Boolean): Result<Unit> {
        var path = "users/unauthenticated/watchlist/$itemId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("watchlist").document(itemId)
            path = ref.path
            ref.update(
                mapOf(
                    "notifyNewReleases" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchlist(itemId: String): Result<Unit> {
        var path = "users/unauthenticated/watchlist/$itemId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("watchlist").document(itemId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePlaybackPreferences(
        playbackSpeed: Double,
        defaultSubtitleLang: String,
        subtitleFontScale: Double,
        readerDirection: ReaderDirection,
    ): Result<Unit> {
        var path = "users/unauthenticated/preferences/settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("preferences").document("settings")
            path = ref.path
            val lang = if (defaultSubtitleLang in listOf("ES", "EN", "OFF")) defaultSubtitleLang else "ES"
            ref.update(
                mapOf(
                    "playbackSpeed" to playbackSpeed.coerceIn(0.5, 2.0),
                    "defaultSubtitleLang" to lang,
                    "subtitleFontScale" to subtitleFontScale.coerceIn(0.75, 2.0),
                    "readerDirection" to readerDirection.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOfflineMode(enabled: Boolean): Result<Unit> {
        var path = "users/unauthenticated/preferences/settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("preferences").document("settings")
            path = ref.path
            ref.update(
                mapOf(
                    "offlineModeEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            logNotificationInternal(
                uid = uid,
                type = NotificationCategory.OFFLINE_STATUS,
                title = if (enabled) "Offline Viewing Mode Enabled" else "Online Streaming Restored",
                message = if (enabled) {
                    "Data Saver active on ${currentDeviceName()}. Playback uses downloaded media only."
                } else {
                    "Live streaming from AnimeFLV, TioAnime, and MangaDex resumed."
                },
                mediaId = null,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBiometricLock(enabled: Boolean): Result<Unit> {
        var path = "users/unauthenticated/preferences/settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("preferences").document("settings")
            path = ref.path
            ref.update(
                mapOf(
                    "biometricLockEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            logNotificationInternal(
                uid = uid,
                type = NotificationCategory.ACCOUNT_ACTIVITY,
                title = if (enabled) "Biometric Lock Enabled" else "Biometric Lock Disabled",
                message = "Security policy updated from ${currentDeviceName()} and synced across devices.",
                mediaId = null,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateParentalControls(
        enabled: Boolean,
        pinHash: String?,
        maxAllowedRating: ContentRating,
    ): Result<Unit> {
        var path = "users/unauthenticated/preferences/settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("preferences").document("settings")
            path = ref.path
            val map = buildMap<String, Any> {
                put("parentalControlEnabled", enabled)
                if (!pinHash.isNullOrBlank()) put("parentalPinHash", pinHash.take(128))
                put("maxAllowedRating", maxAllowedRating.name)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.update(map).await()
            logNotificationInternal(
                uid = uid,
                type = NotificationCategory.ACCOUNT_ACTIVITY,
                title = "Parental Controls Updated",
                message = "Filter set to ${maxAllowedRating.label} (Active: $enabled) on ${currentDeviceName()}.",
                mediaId = null,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateNotificationToggles(
        notifyNewEpisodes: Boolean,
        notifyAccountActivity: Boolean,
        notifyOfflineStatus: Boolean,
    ): Result<Unit> {
        var path = "users/unauthenticated/preferences/settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("preferences").document("settings")
            path = ref.path
            ref.update(
                mapOf(
                    "notifyNewEpisodes" to notifyNewEpisodes,
                    "notifyAccountActivity" to notifyAccountActivity,
                    "notifyOfflineStatus" to notifyOfflineStatus,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAppLanguage(language: AppLanguage): Result<Unit> {
        var path = "users/unauthenticated/preferences/settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("preferences").document("settings")
            path = ref.path
            ref.update(
                mapOf(
                    "appLanguage" to language.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun logNotification(
        type: NotificationCategory,
        title: String,
        message: String,
        mediaId: String? = null,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            logNotificationInternal(uid, type, title, message, mediaId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/notifications")
            Result.failure(e)
        }
    }

    private suspend fun logNotificationInternal(
        uid: String,
        type: NotificationCategory,
        title: String,
        message: String,
        mediaId: String?,
    ) {
        val docId = sanitizeDocId("notif_${UUID.randomUUID()}")
        val ref = db.collection("users").document(uid).collection("notifications").document(docId)
        val payload = mapOf(
            "userId" to uid,
            "type" to type.name,
            "title" to title.trim().take(140).ifBlank { "Notification" },
            "message" to message.trim().take(400).ifBlank { "Update received." },
            "mediaId" to mediaId?.trim()?.take(180)?.ifBlank { null },
            "read" to false,
            "deviceName" to currentDeviceName(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        ref.set(payload).await()
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        var path = "users/unauthenticated/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("notifications").document(notificationId)
            path = ref.path
            ref.update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> {
        var path = "users/unauthenticated/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("notifications").document(notificationId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun unwrapAndHandleStreamError(
        error: Throwable,
        opType: OperationType,
        path: String,
        uid: String,
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, opType, path)
        }
        throw error
    }

    companion object {
        fun hashPin(pin: String, salt: String): String {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest("$salt:$pin".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
