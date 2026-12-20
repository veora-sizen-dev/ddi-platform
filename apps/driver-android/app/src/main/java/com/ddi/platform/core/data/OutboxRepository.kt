package com.ddi.platform.core.data

import com.ddi.platform.core.data.local.CachedAssignmentDao
import com.ddi.platform.core.data.local.CachedAssignmentEntity
import com.ddi.platform.core.data.local.PendingOperationDao
import com.ddi.platform.core.data.local.PendingOperationEntity
import com.ddi.platform.core.domain.Assignment
import com.ddi.platform.core.domain.AssignmentStatus
import com.ddi.platform.core.domain.Availability
import com.ddi.platform.core.domain.MutationResult
import com.ddi.platform.core.domain.OperationType
import com.ddi.platform.core.domain.PendingOperationStatus
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Single write path for field mutations: enqueue into `pending_operations`,
 * return [MutationResult.Queued], and let the sync engine upload (§13, §31.6).
 * The UI must show "Saved, waiting to sync" — never a server-confirmed state
 * before acknowledgement (§31.5 rule 1, DR-013 acceptance).
 *
 * [deviceId] is a locally generated install identifier (registered with the
 * server per §30.8 once auth lands). It is not a secret.
 */
class OutboxRepository(
    private val pendingOperationDao: PendingOperationDao,
    private val cachedAssignmentDao: CachedAssignmentDao,
    private val deviceId: String,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    val assignments: Flow<List<Assignment>> =
        cachedAssignmentDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    val pendingOperations: Flow<List<PendingOperationEntity>> =
        pendingOperationDao.observeAll()

    val pendingCount: Flow<Int> = pendingOperationDao.observePendingCount()
    val conflictCount: Flow<Int> = pendingOperationDao.observeConflictCount()

    fun assignment(id: String): Flow<Assignment?> =
        cachedAssignmentDao.observeById(id).map { it?.toDomain() }

    suspend fun enqueueAvailability(availability: Availability): MutationResult = enqueue(
        type = OperationType.AVAILABILITY_UPDATE,
        aggregateType = "driver",
        aggregateId = "me",
        payload = buildJsonObject { put("availability", availability.name) },
    )

    suspend fun enqueueAssignmentDecision(
        assignmentId: String,
        accept: Boolean,
        reason: String? = null,
    ): MutationResult = enqueue(
        type = if (accept) OperationType.ASSIGNMENT_ACCEPT else OperationType.ASSIGNMENT_REJECT,
        aggregateType = "assignment",
        aggregateId = assignmentId,
        payload = buildJsonObject { reason?.let { put("reason", it) } },
    )

    /** DR-007. Idempotent: replaying the same client_operation_id is a no-op (§13.3). */
    suspend fun enqueuePickupConfirmation(
        deliveryJobId: String,
        packageCountReceived: Int,
        conditionCode: String,
        evidenceDocumentIds: List<String> = emptyList(),
        dependsOnClientOperationId: String? = null,
    ): MutationResult = enqueue(
        type = OperationType.PICKUP_CONFIRMATION,
        aggregateType = "delivery_job",
        aggregateId = deliveryJobId,
        payload = buildJsonObject {
            put("package_count_received", packageCountReceived)
            put("condition_code", conditionCode)
            putJsonArray("evidence_document_ids") {
                evidenceDocumentIds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            }
        },
        dependsOnClientOperationId = dependsOnClientOperationId,
    )

    /**
     * DR-009. OTP is forwarded for server-side validation only (§31.8);
     * it is never checked or stored beyond this queued payload.
     */
    suspend fun enqueueProofOfDelivery(
        deliveryJobId: String,
        recipientName: String,
        recipientOtp: String?,
        conditionNotes: String?,
        evidenceDocumentIds: List<String> = emptyList(),
        dependsOnClientOperationId: String? = null,
    ): MutationResult = enqueue(
        type = OperationType.PROOF_OF_DELIVERY,
        aggregateType = "delivery_job",
        aggregateId = deliveryJobId,
        payload = buildJsonObject {
            put("recipient_name", recipientName)
            recipientOtp?.takeIf { it.isNotBlank() }?.let { put("recipient_otp", it) }
            conditionNotes?.takeIf { it.isNotBlank() }?.let { put("condition_notes", it) }
            putJsonArray("evidence_document_ids") {
                evidenceDocumentIds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
            }
        },
        dependsOnClientOperationId = dependsOnClientOperationId,
    )

    /** CU-005 cargo request; queues offline exactly like driver operations. */
    suspend fun enqueueCargoRequest(
        categoryCode: String,
        pickupArea: String,
        dropoffArea: String,
        description: String,
    ): MutationResult = enqueue(
        type = OperationType.CARGO_REQUEST_CREATE,
        aggregateType = "cargo_request",
        // Client-generated aggregate id until the server assigns one;
        // the server maps it via client_operation_id on first sync.
        aggregateId = newId(),
        payload = buildJsonObject {
            put("category_code", categoryCode)
            put("pickup_area", pickupArea)
            put("dropoff_area", dropoffArea)
            put("description", description)
        },
    )

    /** v1.2 Sec. 43.4 checkout; payment stays REQUIRES_ACTION until provider confirms. */
    suspend fun enqueueCheckout(
        lines: List<Pair<String, Int>>,
        totalDecimal: String,
        currencyCode: String,
        deliveryAddress: String,
    ): MutationResult = enqueue(
        type = OperationType.CHECKOUT_CREATE,
        aggregateType = "checkout_session",
        aggregateId = newId(),
        payload = buildJsonObject {
            putJsonArray("items") {
                lines.forEach { (itemId, quantity) ->
                    add(buildJsonObject {
                        put("catalog_item_id", itemId)
                        put("quantity", quantity)
                    })
                }
            }
            put("total_amount", totalDecimal)
            put("currency_code", currencyCode)
            put("delivery_address", deliveryAddress)
        },
    )

    /** v1.2 Sec. 43.4 support case. */
    suspend fun enqueueSupportCase(subject: String, message: String): MutationResult = enqueue(
        type = OperationType.SUPPORT_CASE_CREATE,
        aggregateType = "support_case",
        aggregateId = newId(),
        payload = buildJsonObject {
            put("subject", subject)
            put("message", message)
        },
    )

    /** v1.2 Sec. 42.4 catalog publish/pause. */
    suspend fun enqueueCatalogToggle(itemId: String, publish: Boolean): MutationResult = enqueue(
        type = if (publish) OperationType.CATALOG_ITEM_PUBLISH else OperationType.CATALOG_ITEM_PAUSE,
        aggregateType = "catalog_item",
        aggregateId = itemId,
        payload = buildJsonObject { },
    )

    /** v1.2 Sec. 42.4 merchant order accept/ready/fulfill. */
    suspend fun enqueueMerchantOrderAction(orderId: String, action: String): MutationResult = enqueue(
        type = when (action) {
            "accept" -> OperationType.MERCHANT_ORDER_ACCEPT
            "ready" -> OperationType.MERCHANT_ORDER_READY
            else -> OperationType.MERCHANT_ORDER_FULFILL
        },
        aggregateType = "commerce_order",
        aggregateId = orderId,
        payload = buildJsonObject { put("action", action) },
    )

    /** Sec. 41.1 pre-trip inspection; critical defects block locally and server-side. */
    suspend fun enqueueVehicleInspection(
        answers: Map<String, Boolean>,
        outcome: String,
    ): MutationResult = enqueue(
        type = OperationType.VEHICLE_INSPECTION,
        aggregateType = "vehicle",
        aggregateId = "me",
        payload = buildJsonObject {
            put("outcome", outcome)
            putJsonArray("checks") {
                answers.forEach { (code, passed) ->
                    add(buildJsonObject {
                        put("code", code)
                        put("passed", passed)
                    })
                }
            }
        },
    )

    private suspend fun enqueue(
        type: OperationType,
        aggregateType: String,
        aggregateId: String,
        payload: JsonObject,
        dependsOnClientOperationId: String? = null,
    ): MutationResult {
        val now = nowEpochMillis()
        pendingOperationDao.insert(
            PendingOperationEntity(
                clientOperationId = newId(),
                operationType = type.wireValue,
                aggregateType = aggregateType,
                aggregateId = aggregateId,
                payloadJson = Json.encodeToString(JsonObject.serializer(), payload),
                clientRecordedAtEpochMillis = now,
                deviceId = deviceId,
                status = PendingOperationStatus.PENDING.name,
                dependsOnClientOperationId = dependsOnClientOperationId,
                createdAtEpochMillis = now,
            ),
        )
        return MutationResult.Queued
    }

    private fun CachedAssignmentEntity.toDomain(): Assignment = Assignment(
        id = id,
        deliveryJobId = deliveryJobId,
        status = AssignmentStatus.fromWire(status),
        pickupArea = pickupArea,
        dropoffArea = dropoffArea,
        cargoSummary = cargoSummary,
        deadlineEpochMillis = deadlineEpochMillis,
        compensationMinor = compensationMinor,
        compensationCurrency = compensationCurrency,
        serverVersion = serverVersion,
        fetchedAtEpochMillis = fetchedAtEpochMillis,
    )
}
