package com.ddi.platform.core.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room schema (§31.5, §32.6). Local primary keys are server UUIDs so deep
 * links and sync align; `pending_operations.client_operation_id` is the only
 * client-generated key and doubles as the idempotency key (§9.8).
 *
 * Encryption: §13.1/§31.5 require an encrypted database (SQLCipher-class,
 * key in Android Keystore). That dependency is NOT wired in this scaffold —
 * see README "What remains". Do not ship driver data in this plain database.
 */

@Entity(tableName = "cached_assignments")
data class CachedAssignmentEntity(
    @PrimaryKey val id: String,
    val deliveryJobId: String,
    /** AssignmentStatus name, verbatim from the API (§31.2). */
    val status: String,
    val pickupArea: String,
    val dropoffArea: String,
    val cargoSummary: String,
    val deadlineEpochMillis: Long?,
    val compensationMinor: Long?,
    val compensationCurrency: String?,
    val serverVersion: Long,
    val fetchedAtEpochMillis: Long,
)

/**
 * The offline outbox (§13.2 operation envelope + §31.5 lifecycle columns).
 * Rows are never destructively migrated away: losing one loses driver work.
 */
@Entity(
    tableName = "pending_operations",
    indices = [Index(value = ["status", "createdAtEpochMillis"]), Index(value = ["aggregateId"])],
)
data class PendingOperationEntity(
    /** UUID; also the idempotency key sent to the server (§9.8, §32.6). */
    @PrimaryKey val clientOperationId: String,
    /** OperationType.wireValue, e.g. PICKUP_CONFIRMATION. */
    val operationType: String,
    val aggregateType: String,
    val aggregateId: String,
    /** JSON payload, exactly as it will be sent; hash-bound server-side. */
    val payloadJson: String,
    /** Advisory only; server `received_at` is authoritative (§31.6). */
    val clientRecordedAtEpochMillis: Long,
    val deviceId: String,
    /** PendingOperationStatus name. */
    val status: String,
    val attemptCount: Int = 0,
    /** clientOperationId that must be ACKED before this one uploads (§13.3). */
    val dependsOnClientOperationId: String? = null,
    /** SyncConflictCode name when status = CONFLICT (§13.4). */
    val lastErrorCode: String? = null,
    val createdAtEpochMillis: Long,
)

/** Resumable evidence upload state (§31.5 `pending_evidence`, §31.6). */
@Entity(tableName = "pending_evidence", indices = [Index(value = ["uploadState"])])
data class PendingEvidenceEntity(
    @PrimaryKey val id: String,
    val clientOperationId: String?,
    /** App-private file URI; never a broad-storage path (§34.3). */
    val localUri: String,
    val checksumSha256: String,
    val sizeBytes: Long,
    /** PENDING, UPLOADING, COMPLETE, FAILED. */
    val uploadState: String,
    val bytesUploaded: Long = 0,
    val uploadSessionId: String? = null,
)

/** Batched location points awaiting upload (§31.5, §31.7). */
@Entity(tableName = "tracking_buffer")
data class TrackingBufferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordedAtEpochMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val deliveryJobId: String?,
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val lastSuccessfulSyncEpochMillis: Long? = null,
    val cursor: String? = null,
) {
    companion object { const val SINGLETON_ID = 1 }
}
