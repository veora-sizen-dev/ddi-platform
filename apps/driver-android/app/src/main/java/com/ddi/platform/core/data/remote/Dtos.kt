package com.ddi.platform.core.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Wire DTOs for the Section 9 API. Field names are snake_case on the wire.
 * These are hand-written for the scaffold; §31.1 expects generated DTOs from
 * the versioned OpenAPI document (§9.9) once it exists — regenerate, don't
 * hand-edit, at that point.
 */

/** Standard response envelope (§9.3). */
@Serializable
data class ApiEnvelope<T>(
    val data: T? = null,
    val error: ApiError? = null,
    @SerialName("request_id") val requestId: String? = null,
)

@Serializable
data class ApiError(
    val code: String,
    val message: String? = null,
)

/** §13.2 operation envelope, exactly as uploaded in a sync batch. */
@Serializable
data class SyncOperationDto(
    @SerialName("client_operation_id") val clientOperationId: String,
    @SerialName("operation_type") val operationType: String,
    @SerialName("aggregate_type") val aggregateType: String,
    @SerialName("aggregate_id") val aggregateId: String,
    /** ISO-8601 UTC; advisory only (§31.6). */
    @SerialName("client_recorded_at") val clientRecordedAt: String,
    @SerialName("device_id") val deviceId: String,
    val payload: JsonElement,
)

@Serializable
data class SyncOperationsRequest(
    val operations: List<SyncOperationDto>,
)

/**
 * Per-operation sync outcome (§31.6): ACKED, DUPLICATE_OPERATION (treated as
 * success with the original outcome), or a §13.4 conflict code in [code].
 */
@Serializable
data class SyncOperationResultDto(
    @SerialName("client_operation_id") val clientOperationId: String,
    /** ACKED | DUPLICATE_OPERATION | CONFLICT | REJECTED */
    val status: String,
    val code: String? = null,
)

@Serializable
data class SyncOperationsResponse(
    val results: List<SyncOperationResultDto>,
)

@Serializable
data class AssignmentDto(
    val id: String,
    @SerialName("delivery_job_id") val deliveryJobId: String,
    val status: String,
    @SerialName("pickup_area") val pickupArea: String,
    @SerialName("dropoff_area") val dropoffArea: String,
    @SerialName("cargo_summary") val cargoSummary: String,
    @SerialName("deadline") val deadlineIso8601: String? = null,
    @SerialName("compensation_minor") val compensationMinor: Long? = null,
    @SerialName("compensation_currency") val compensationCurrency: String? = null,
    val version: Long = 0,
)

@Serializable
data class AvailabilityRequest(
    /** ONLINE | OFFLINE | ON_BREAK */
    val availability: String,
)
