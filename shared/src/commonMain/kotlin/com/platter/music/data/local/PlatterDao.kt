package com.platter.music.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlatterDao {
    @Query("SELECT * FROM crates ORDER BY sortOrder ASC, title ASC")
    fun observeCrates(): Flow<List<CrateEntity>>

    @Query("SELECT sortOrder FROM crates WHERE id = :crateId LIMIT 1")
    suspend fun getCrateSortOrder(crateId: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCrates(crates: List<CrateEntity>)

    @Query("DELETE FROM crates WHERE type NOT IN ('MY_WAVE', 'OFFLINE', 'LOCAL_DEVICE', 'LOCAL_PLAYLIST')")
    suspend fun clearSyncedCrates()

    @Query("DELETE FROM crate_tracks WHERE crateId NOT IN (SELECT id FROM crates)")
    suspend fun deleteOrphanedCrateRefs()

    @Transaction
    suspend fun replaceSyncedCrates(crates: List<CrateEntity>) {
        clearSyncedCrates()
        if (crates.isNotEmpty()) upsertCrates(crates)
        deleteOrphanedCrateRefs()
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTracksIgnore(tracks: List<TrackEntity>)

    @Transaction
    suspend fun upsertTracksPreservingFlags(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        val existingById = tracks.map { it.id }.distinct().chunked(500)
            .flatMap { chunk -> getTracksByIds(chunk) }
            .associateBy { it.id }
        val merged = tracks.map { incoming ->
            val prev = existingById[incoming.id] ?: return@map incoming
            incoming.copy(
                playCount = maxOf(incoming.playCount, prev.playCount),
                isPopular = incoming.isPopular || prev.isPopular,
                isLiked = incoming.isLiked || prev.isLiked,
                isDisliked = incoming.isDisliked || prev.isDisliked,
                localUri = incoming.localUri ?: prev.localUri,
            )
        }
        upsertTracks(merged)
    }

    @Query("SELECT * FROM tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: String): TrackEntity?

    @Insert
    suspend fun insertPlayEvent(event: PlayEventEntity)

    data class TrackPlayCountRow(
        val trackId: String,
        val count: Int,
    )

    @Query("SELECT trackId, COUNT(*) AS count FROM play_events WHERE playedAtMs >= :sinceMs GROUP BY trackId")
    suspend fun getPlayCountsSince(sinceMs: Long): List<TrackPlayCountRow>

    @Query("SELECT trackId FROM play_events GROUP BY trackId ORDER BY MAX(playedAtMs) DESC LIMIT :limit")
    suspend fun getRecentLocalPlayedTrackIds(limit: Int = 50): List<String>

    @Query("SELECT * FROM play_events WHERE playedAtMs >= :sinceMs ORDER BY playedAtMs DESC")
    suspend fun getPlayEventsSince(sinceMs: Long): List<PlayEventEntity>

    @Query("SELECT * FROM play_events WHERE trackId = :trackId ORDER BY playedAtMs DESC")
    suspend fun getPlayEventsForTrack(trackId: String): List<PlayEventEntity>

    @Query("SELECT * FROM play_events WHERE syncedToCloud = 0 ORDER BY playedAtMs ASC LIMIT :limit")
    suspend fun getUnsyncedPlayEvents(limit: Int = 200): List<PlayEventEntity>

    @Query("UPDATE play_events SET syncedToCloud = 1 WHERE id IN (:ids)")
    suspend fun markPlayEventsSynced(ids: List<Long>)

    @Query("UPDATE play_events SET listenedMs = :listenedMs, syncedToCloud = 0 WHERE playId = :playId AND listenedMs < :listenedMs")
    suspend fun updatePlayEventListenedMs(playId: String, listenedMs: Long)

    @Query("DELETE FROM play_events WHERE syncedToCloud = 1 AND playedAtMs < :beforeMs")
    suspend fun pruneOldSyncedPlayEvents(beforeMs: Long)

    @Query("DELETE FROM play_events")
    suspend fun clearPlayEvents()

    @Query("DELETE FROM play_events WHERE trackId = :trackId")
    suspend fun deletePlayEventsForTrack(trackId: String)

    @Query("UPDATE tracks SET playCount = playCount + 1 WHERE id = :trackId")
    suspend fun incrementTrackPlayCount(trackId: String)

    @Query("UPDATE tracks SET playCount = 0 WHERE id = :trackId")
    suspend fun resetTrackPlayCount(trackId: String)

    @Query("DELETE FROM crate_tracks WHERE crateId = :crateId AND trackId = :trackId")
    suspend fun removeTrackFromCrate(crateId: String, trackId: String)

    @Query("UPDATE crates SET trackCount = :count WHERE id = :crateId")
    suspend fun updateCrateTrackCount(crateId: String, count: Int)

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun getTracksByIds(ids: List<String>): List<TrackEntity>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN crate_tracks ct ON t.id = ct.trackId
        WHERE ct.crateId = :crateId
        ORDER BY ct.position ASC
        """,
    )
    suspend fun getTracksForCrate(crateId: String): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrateRefs(refs: List<CrateTrackCrossRef>)

    @Query("DELETE FROM crate_tracks WHERE crateId = :crateId")
    suspend fun clearCrateRefs(crateId: String)

    @Transaction
    suspend fun replaceCrateTracks(crateId: String, tracks: List<TrackEntity>) {
        upsertTracksPreservingFlags(tracks)
        replaceCrateRefsOnly(crateId, tracks.map { it.id })
    }

    @Transaction
    suspend fun replaceCrateRefsOnly(crateId: String, trackIds: List<String>) {
        clearCrateRefs(crateId)
        if (trackIds.isNotEmpty()) {
            insertCrateRefs(
                trackIds.mapIndexed { idx, trackId ->
                    CrateTrackCrossRef(crateId = crateId, trackId = trackId, position = idx)
                },
            )
        }
    }

    @Query("UPDATE tracks SET isLiked = :liked WHERE id = :trackId")
    suspend fun updateLikeState(trackId: String, liked: Boolean)

    @Query("UPDATE tracks SET isDisliked = :disliked WHERE id = :trackId")
    suspend fun updateDislikeState(trackId: String, disliked: Boolean)

    @Query("UPDATE tracks SET isLiked = 0 WHERE isLiked = 1")
    suspend fun clearAllLikedTrackFlags()

    @Query("UPDATE tracks SET isLiked = 1 WHERE id IN (:ids)")
    suspend fun markTracksLiked(ids: List<String>)

    @Query("UPDATE tracks SET isDisliked = 0 WHERE isDisliked = 1")
    suspend fun clearAllDislikedTrackFlags()

    @Query("UPDATE tracks SET isDisliked = 1 WHERE id IN (:ids)")
    suspend fun markTracksDisliked(ids: List<String>)

    @Transaction
    suspend fun syncLikedAndDislikedFlags(likedIds: Set<String>?, dislikedIds: Set<String>?) {
        if (likedIds != null) {
            clearAllLikedTrackFlags()
            likedIds.chunked(500).forEach { markTracksLiked(it) }
        }
        if (dislikedIds != null) {
            clearAllDislikedTrackFlags()
            dislikedIds.chunked(500).forEach { markTracksDisliked(it) }
        }
    }

    @Transaction
    suspend fun recordPlayedInHistoryDb(
        entity: TrackEntity,
        playEvent: PlayEventEntity,
        historyCrateId: String,
    ) {
        upsertTracksPreservingFlags(listOf(entity))
        incrementTrackPlayCount(entity.id)
        insertPlayEvent(playEvent)
        val currentIds = getTrackIdsForCrate(historyCrateId)
            .toMutableList()
            .apply {
                removeAll { it == entity.id }
                add(0, entity.id)
            }
        val trimmedIds = currentIds.take(100)
        replaceCrateRefsOnly(historyCrateId, trimmedIds)
        updateCrateTrackCount(historyCrateId, trimmedIds.size)
    }

    @Query("SELECT id FROM tracks WHERE isLiked = 1")
    fun observeLikedTrackIds(): Flow<List<String>>

    @Query("SELECT id FROM tracks WHERE isDisliked = 1")
    fun observeDislikedTrackIds(): Flow<List<String>>

    @Query("SELECT id FROM tracks WHERE isPopular = 1")
    fun observePopularTrackIds(): Flow<List<String>>

    @Query("UPDATE crates SET isLiked = :liked WHERE id = :crateId")
    suspend fun updateCrateLikeState(crateId: String, liked: Boolean)

    @Query("SELECT id FROM crates WHERE type = 'ALBUM' AND isLiked = 1")
    fun observeLikedAlbumIds(): Flow<List<String>>

    @Query("DELETE FROM crates WHERE id = :crateId")
    suspend fun deleteCrateById(crateId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineFile(file: OfflineFileEntity)

    @Query("SELECT * FROM offline_files WHERE trackId = :trackId")
    suspend fun getOfflineFile(trackId: String): OfflineFileEntity?

    @Query("SELECT * FROM offline_files")
    suspend fun getAllOfflineFiles(): List<OfflineFileEntity>

    @Query("SELECT trackId FROM offline_files")
    fun observeOfflineTrackIds(): Flow<List<String>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN offline_files o ON t.id = o.trackId
        ORDER BY o.downloadedAtMs DESC
        """,
    )
    fun observeOfflineTracks(): Flow<List<TrackEntity>>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM offline_files")
    fun observeTotalOfflineBytes(): Flow<Long>

    @Query("DELETE FROM offline_files WHERE trackId = :trackId")
    suspend fun deleteOfflineFile(trackId: String)

    @Query("DELETE FROM offline_files")
    suspend fun clearOfflineFiles()

    @Query("SELECT * FROM track_lyrics WHERE trackId = :trackId")
    suspend fun getTrackLyrics(trackId: String): TrackLyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackLyrics(entity: TrackLyricsEntity)

    @Query("DELETE FROM track_lyrics WHERE trackId = :trackId")
    suspend fun deleteTrackLyrics(trackId: String)

    @Query(
        "DELETE FROM track_lyrics WHERE trackId NOT IN (SELECT trackId FROM offline_files) " +
            "AND COALESCE(source, '') != 'personal' AND COALESCE(source, '') NOT LIKE 'custom:%' " +
            "AND trackId NOT IN (SELECT trackId FROM track_lyrics ORDER BY updatedAtMs DESC LIMIT :keepLimit)",
    )
    suspend fun trimUncachedLyrics(keepLimit: Int = 200)

    @Query("DELETE FROM track_lyrics")
    suspend fun clearAllTrackLyrics()

    @Query("DELETE FROM crate_tracks")
    suspend fun clearAllCrateRefs()

    @Query("DELETE FROM crates")
    suspend fun clearAllCrates()

    @Query("DELETE FROM tracks")
    suspend fun clearAllTracks()

    @Query("SELECT trackId FROM crate_tracks WHERE crateId = :crateId ORDER BY position ASC")
    suspend fun getTrackIdsForCrate(crateId: String): List<String>

    @Query("SELECT COUNT(*) FROM crate_tracks WHERE crateId = :crateId")
    suspend fun getCrateTrackCount(crateId: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM tracks WHERE id = :trackId)")
    suspend fun trackExists(trackId: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM offline_files WHERE coverPath = :coverPath AND trackId != :excludeTrackId)")
    suspend fun hasOtherOfflineCover(coverPath: String, excludeTrackId: String): Boolean

    @Transaction
    suspend fun deleteCrateAndRefs(crateId: String) {
        clearCrateRefs(crateId)
        deleteCrateById(crateId)
    }

    @Transaction
    suspend fun clearAllUserData() {
        clearAllTrackLyrics()
        clearPlayEvents()
        clearAllCrateRefs()
        clearAllCrates()
        clearAllTracks()
    }

    @Transaction
    suspend fun clearHistoryData(historyCrateId: String) {
        clearPlayEvents()
        clearCrateRefs(historyCrateId)
        updateCrateTrackCount(historyCrateId, 0)
    }

    @Transaction
    suspend fun removeTrackFromHistoryDb(historyCrateId: String, trackId: String) {
        removeTrackFromCrate(historyCrateId, trackId)
        val remaining = getCrateTrackCount(historyCrateId)
        updateCrateTrackCount(historyCrateId, remaining)
        deletePlayEventsForTrack(trackId)
        resetTrackPlayCount(trackId)
    }
}
