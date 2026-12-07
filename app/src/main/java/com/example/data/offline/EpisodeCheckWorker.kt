package com.example.data.offline

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.firebase.CloudSyncRepository
import com.example.data.local.AppDatabase
import com.example.data.remote.MediaRepository
import com.example.model.AnimeSource
import com.example.model.MediaType
import com.example.model.NotificationCategory
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class EpisodeCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success()
        val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
        val cloudRepo = CloudSyncRepository(db)
        val mediaRepo = MediaRepository(AppDatabase.getInstance(applicationContext).catalogCacheDao())

        return runCatching {
            val prefsSnap = db.collection("users").document(uid)
                .collection("preferences").document("settings").get().await()
            val notifyEpisodes = prefsSnap.getBoolean("notifyNewEpisodes") ?: true
            if (!notifyEpisodes) return Result.success()

            val watchlistSnap = db.collection("users").document(uid)
                .collection("watchlist").get().await()

            for (doc in watchlistSnap.documents) {
                val notifyItem = doc.getBoolean("notifyNewReleases") ?: false
                if (!notifyItem) continue

                val mediaId = doc.getString("mediaId") ?: continue
                val title = doc.getString("title") ?: mediaId
                val mediaType = doc.getString("mediaType") ?: MediaType.ANIME.name
                val source = AnimeSource.fromRaw(doc.getString("source") ?: AnimeSource.ANIMEFLV.name)
                val knownCount = doc.getLong("latestKnownCount") ?: 0L

                val latestCount: Long = if (mediaType == MediaType.ANIME.name) {
                    val detail = mediaRepo.fetchAnimeDetail(source, mediaId).getOrNull()
                    (detail?.episodes?.maxOfOrNull { it.episodeNumber } ?: 0).toLong()
                } else {
                    val detail = mediaRepo.fetchManhwaDetail(mediaId).getOrNull()
                    detail?.chapters?.mapNotNull { it.chapterNumber.toDoubleOrNull()?.toLong() }?.maxOrNull() ?: 0L
                }

                if (latestCount > knownCount) {
                    cloudRepo.updateLatestKnownCount(doc.id, latestCount)
                    val label = if (mediaType == MediaType.ANIME.name) "Episode $latestCount" else "Chapter $latestCount"
                    val msg = "$title released $label on ${source.label}!"
                    NotificationHelper.showLocalNotification(
                        applicationContext,
                        NotificationCategory.NEW_EPISODE,
                        "New Release Available",
                        msg,
                    )
                    cloudRepo.logNotification(
                        type = NotificationCategory.NEW_EPISODE,
                        title = "New Release: $title",
                        message = msg,
                        mediaId = mediaId,
                    )
                }
            }
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "kurostream_episode_release_check"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<EpisodeCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
