package com.ddi.platform

import com.ddi.platform.core.data.OutboxRepository
import com.ddi.platform.core.data.local.CachedAssignmentDao
import com.ddi.platform.core.data.local.CachedAssignmentEntity
import com.ddi.platform.core.data.local.PendingOperationDao
import com.ddi.platform.core.data.local.PendingOperationEntity
import com.ddi.platform.core.domain.MutationResult
import com.ddi.platform.core.domain.PendingOperationStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Outbox contract (§13.2/§13.3): every enqueue is Queued (never Confirmed),
 * carries a unique client_operation_id (the idempotency key), and stores the
 * exact payload that will be uploaded.
 */
class OutboxRepositoryTest {

    private class FakePendingOperationDao : PendingOperationDao {
        val inserted = mutableListOf<PendingOperationEntity>()
        override fun observeAll(): Flow<List<PendingOperationEntity>> = flowOf(inserted)
        override fun observePendingCount(): Flow<Int> = flowOf(inserted.size)
        override fun observeConflictCount(): Flow<Int> = flowOf(0)
        override suspend fun nextUploadable(limit: Int) = inserted.take(limit)
        override suspend fun insert(operation: PendingOperationEntity) { inserted += operation }
        override suspend fun update(operation: PendingOperationEntity) = Unit
        override suspend fun markStatus(id: String, status: String, errorCode: String?) = Unit
        override suspend fun purgeAckedBefore(beforeEpochMillis: Long) = Unit
    }

    private class FakeCachedAssignmentDao : CachedAssignmentDao {
        override fun observeAll(): Flow<List<CachedAssignmentEntity>> = flowOf(emptyList())
        override fun observeById(id: String): Flow<CachedAssignmentEntity?> = flowOf(null)
        override suspend fun upsertAll(assignments: List<CachedAssignmentEntity>) = Unit
        override suspend fun clearAll() = Unit
    }

    private fun repository(dao: FakePendingOperationDao): OutboxRepository {
        var counter = 0
        return OutboxRepository(
            pendingOperationDao = dao,
            cachedAssignmentDao = FakeCachedAssignmentDao(),
            deviceId = "test-device",
            nowEpochMillis = { 1_700_000_000_000L },
            newId = { "op-${counter++}" },
        )
    }

    @Test
    fun `pickup confirmation queues with spec payload shape`() = runBlocking {
        val dao = FakePendingOperationDao()
        val result = repository(dao).enqueuePickupConfirmation(
            deliveryJobId = "job-1",
            packageCountReceived = 4,
            conditionCode = "NO_VISIBLE_DAMAGE",
        )
        assertEquals(MutationResult.Queued, result)
        val op = dao.inserted.single()
        assertEquals("PICKUP_CONFIRMATION", op.operationType)
        assertEquals("delivery_job", op.aggregateType)
        assertEquals("job-1", op.aggregateId)
        assertEquals(PendingOperationStatus.PENDING.name, op.status)
        assertTrue(op.payloadJson.contains("\"package_count_received\":4"))
        assertTrue(op.payloadJson.contains("\"condition_code\":\"NO_VISIBLE_DAMAGE\""))
        assertTrue(op.payloadJson.contains("\"evidence_document_ids\":[]"))
    }

    @Test
    fun `each operation gets a unique idempotency key`() = runBlocking {
        val dao = FakePendingOperationDao()
        val repo = repository(dao)
        repo.enqueueAssignmentDecision("a-1", accept = true)
        repo.enqueueAssignmentDecision("a-1", accept = true)
        assertEquals(2, dao.inserted.size)
        assertNotEquals(dao.inserted[0].clientOperationId, dao.inserted[1].clientOperationId)
    }
}
