package com.ddi.platform.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ddi.platform.DdiApplication
import com.ddi.platform.core.data.local.PendingOperationEntity
import com.ddi.platform.core.data.local.SyncStateEntity
import com.ddi.platform.core.data.remote.SyncOperationDto
import com.ddi.platform.core.data.remote.SyncOperationsRequest
import com.ddi.platform.core.domain.PendingOperationStatus
import com.ddi.platform.core.domain.SyncConflictCode
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import retrofit2.HttpException

/**
 * Offline sync engine (§31.6): uploads the `pending_operations` outbox in
 * dependency order to POST /api/v1/sync/operations and applies per-operation
 * outcomes. Triggers: connectivity (network constraint), periodic
 * battery-aware work, and manual "Sync now" (DR-013) via [SyncScheduler].
 *
 * Backoff: exponential (WorkManager) for transient failures. Permanent
 * outcomes (conflict codes, §13.4) stop retrying and surface in DR-013.
 * DUPLICATE_OPERATION is success with the original outcome (§13.3).
 * AUTHORIZATION_REVOKED wipes cached operational data (§31.5 rule 3).
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as DdiApplication).container
        val operationDao = container.database.pendingOperationDao()
        val batch = operationDao.nextUploadable(limit = BATCH_LIMIT)
        if (batch.isEmpty()) return Result.success()

        batch.forEach {
            operationDao.markStatus(it.clientOperationId, PendingOperationStatus.UPLOADING.name, null)
        }

        val response = try {
            container.api.syncOperations(
                // Batch-level key; each operation's own idempotency key is its
                // client_operation_id inside the envelope (§9.8, §32.6).
                batchIdempotencyKey = UUID.randomUUID().toString(),
                request = SyncOperationsRequest(batch.map { it.toDto() }),
            )
        } catch (e: IOException) {
            return retryBatch(batch) // offline / transient network
        } catch (e: HttpException) {
            // 5xx and 429 are transient; other 4xx are permanent for this batch.
            return if (e.code() >= 500 || e.code() == 429) retryBatch(batch)
            else failBatch(batch, SyncConflictCode.UNKNOWN)
        }

        val results = response.data?.results.orEmpty()
        if (results.isEmpty()) return retryBatch(batch)

        var authorizationRevoked = false
        results.forEach { result ->
            when (result.status) {
                "ACKED", "DUPLICATE_OPERATION" -> operationDao.markStatus(
                    result.clientOperationId, PendingOperationStatus.ACKED.name, null,
                )
                else -> {
                    val code = SyncConflictCode.fromWire(result.code)
                    if (code == SyncConflictCode.AUTHORIZATION_REVOKED) {
                        authorizationRevoked = true
                    }
                    operationDao.markStatus(
                        result.clientOperationId,
                        PendingOperationStatus.CONFLICT.name,
                        code.name,
                    )
                }
            }
        }
        // Operations the server did not mention stay retryable, not lost.
        val answered = results.map { it.clientOperationId }.toSet()
        batch.filter { it.clientOperationId !in answered }.forEach {
            operationDao.markStatus(it.clientOperationId, PendingOperationStatus.PENDING.name, null)
        }

        if (authorizationRevoked) {
            container.database.cachedAssignmentDao().clearAll()
        }
        container.database.syncStateDao().upsert(
            SyncStateEntity(lastSuccessfulSyncEpochMillis = System.currentTimeMillis()),
        )
        operationDao.purgeAckedBefore(
            System.currentTimeMillis() - ACKED_RETENTION_MILLIS,
        )
        return Result.success()
    }

    private suspend fun retryBatch(batch: List<PendingOperationEntity>): Result {
        val dao = (applicationContext as DdiApplication).container.database.pendingOperationDao()
        batch.forEach {
            dao.markStatus(it.clientOperationId, PendingOperationStatus.PENDING.name, null)
        }
        return Result.retry()
    }

    private suspend fun failBatch(
        batch: List<PendingOperationEntity>,
        code: SyncConflictCode,
    ): Result {
        val dao = (applicationContext as DdiApplication).container.database.pendingOperationDao()
        batch.forEach {
            dao.markStatus(it.clientOperationId, PendingOperationStatus.CONFLICT.name, code.name)
        }
        return Result.success() // surfaced to the user in DR-013; retrying cannot help
    }

    private fun PendingOperationEntity.toDto(): SyncOperationDto = SyncOperationDto(
        clientOperationId = clientOperationId,
        operationType = operationType,
        aggregateType = aggregateType,
        aggregateId = aggregateId,
        clientRecordedAt = Instant.ofEpochMilli(clientRecordedAtEpochMillis).toString(),
        deviceId = deviceId,
        payload = Json.parseToJsonElement(payloadJson),
    )

    companion object {
        private const val BATCH_LIMIT = 50
        private const val ACKED_RETENTION_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}

object SyncScheduler {
    private const val UNIQUE_ONE_TIME = "ddi-sync-now"
    private const val UNIQUE_PERIODIC = "ddi-sync-periodic"

    private val networkConstraints: Constraints
        get() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

    /** Manual "Sync now" (DR-013) and post-enqueue kick. */
    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.KEEP, request)
    }

    /** Battery-aware periodic safety net (§31.6); WorkManager enforces the floor. */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request,
        )
    }
}
