package com.ddi.platform.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedAssignmentDao {
    @Query("SELECT * FROM cached_assignments ORDER BY fetchedAtEpochMillis DESC")
    fun observeAll(): Flow<List<CachedAssignmentEntity>>

    @Query("SELECT * FROM cached_assignments WHERE id = :id")
    fun observeById(id: String): Flow<CachedAssignmentEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(assignments: List<CachedAssignmentEntity>)

    /** Workspace switch / sign-out / AUTHORIZATION_REVOKED wipe (§31.5 rule 3). */
    @Query("DELETE FROM cached_assignments")
    suspend fun clearAll()
}

@Dao
interface PendingOperationDao {
    @Query("SELECT * FROM pending_operations ORDER BY createdAtEpochMillis ASC")
    fun observeAll(): Flow<List<PendingOperationEntity>>

    @Query(
        "SELECT COUNT(*) FROM pending_operations " +
            "WHERE status IN ('PENDING', 'UPLOADING')",
    )
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_operations WHERE status = 'CONFLICT'")
    fun observeConflictCount(): Flow<Int>

    /**
     * Next uploadable batch: FIFO (§31.6), skipping operations whose
     * dependency has not been ACKED yet (§13.3 dependency order).
     */
    @Query(
        """
        SELECT * FROM pending_operations
        WHERE status = 'PENDING'
          AND (dependsOnClientOperationId IS NULL OR dependsOnClientOperationId IN (
              SELECT clientOperationId FROM pending_operations WHERE status = 'ACKED'
          ))
        ORDER BY createdAtEpochMillis ASC
        LIMIT :limit
        """,
    )
    suspend fun nextUploadable(limit: Int): List<PendingOperationEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(operation: PendingOperationEntity)

    @Update
    suspend fun update(operation: PendingOperationEntity)

    @Query(
        "UPDATE pending_operations SET status = :status, attemptCount = attemptCount + 1, " +
            "lastErrorCode = :errorCode WHERE clientOperationId = :id",
    )
    suspend fun markStatus(id: String, status: String, errorCode: String?)

    /** ACKED rows are kept briefly for DR-013 visibility, then purged. */
    @Query("DELETE FROM pending_operations WHERE status = 'ACKED' AND createdAtEpochMillis < :beforeEpochMillis")
    suspend fun purgeAckedBefore(beforeEpochMillis: Long)
}

@Dao
interface PendingEvidenceDao {
    @Query("SELECT * FROM pending_evidence WHERE uploadState != 'COMPLETE' ORDER BY id ASC")
    fun observeIncomplete(): Flow<List<PendingEvidenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(evidence: PendingEvidenceEntity)

    @Update
    suspend fun update(evidence: PendingEvidenceEntity)
}

@Dao
interface TrackingBufferDao {
    @Query("SELECT * FROM tracking_buffer ORDER BY recordedAtEpochMillis ASC LIMIT :limit")
    suspend fun oldest(limit: Int): List<TrackingBufferEntity>

    @Insert
    suspend fun insert(point: TrackingBufferEntity)

    @Query("DELETE FROM tracking_buffer WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state WHERE id = 1")
    fun observe(): Flow<SyncStateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: SyncStateEntity)
}
