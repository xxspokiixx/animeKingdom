package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloaded_episodes ORDER BY downloadedAt DESC")
    fun observeDownloadedEpisodes(): Flow<List<DownloadedEpisodeEntity>>

    @Query("SELECT * FROM downloaded_episodes WHERE id = :id LIMIT 1")
    suspend fun getDownloadedEpisode(id: String): DownloadedEpisodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEpisode(entity: DownloadedEpisodeEntity)

    @Query("DELETE FROM downloaded_episodes WHERE id = :id")
    suspend fun deleteEpisode(id: String)

    @Query("SELECT * FROM downloaded_manhwa_chapters ORDER BY downloadedAt DESC")
    fun observeDownloadedChapters(): Flow<List<DownloadedManhwaChapterEntity>>

    @Query("SELECT * FROM downloaded_manhwa_chapters WHERE id = :id LIMIT 1")
    suspend fun getDownloadedChapter(id: String): DownloadedManhwaChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapter(entity: DownloadedManhwaChapterEntity)

    @Query("DELETE FROM downloaded_manhwa_chapters WHERE id = :id")
    suspend fun deleteChapter(id: String)
}

@Dao
interface CatalogCacheDao {
    @Query("SELECT * FROM cached_catalog WHERE cacheKey = :key LIMIT 1")
    suspend fun getCached(key: String): CachedCatalogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCached(entity: CachedCatalogEntity)
}
