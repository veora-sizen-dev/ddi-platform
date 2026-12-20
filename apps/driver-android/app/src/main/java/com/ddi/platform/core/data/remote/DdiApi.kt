package com.ddi.platform.core.data.remote

import kotlinx.serialization.json.JsonElement
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Retrofit interface for the driver-execution + sync slice of §9.6.
 *
 * Offline-first rule (§13): mutations the driver performs in the field go
 * through the outbox and [syncOperations], NOT through the direct endpoints.
 * The direct endpoints exist for online reads and for modules that are
 * online-only; every mutating call carries an idempotency key (§9.8) —
 * for outbox operations that key is `client_operation_id` itself (§32.6).
 */
interface DdiApi {

    /** POST /api/v1/sync/operations — offline operation batch (§13, §31.6). */
    @POST("api/v1/sync/operations")
    suspend fun syncOperations(
        @Header("Idempotency-Key") batchIdempotencyKey: String,
        @Body request: SyncOperationsRequest,
    ): ApiEnvelope<SyncOperationsResponse>

    /** GET /api/v1/drivers/me/assignments (DR-001/DR-004 read cache refresh). */
    @GET("api/v1/drivers/me/assignments")
    suspend fun myAssignments(): ApiEnvelope<List<AssignmentDto>>

    /** PATCH /api/v1/drivers/me/availability (DR-001/DR-003, online path). */
    @PATCH("api/v1/drivers/me/availability")
    suspend fun updateAvailability(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: AvailabilityRequest,
    ): ApiEnvelope<JsonElement>

    /** POST /api/v1/assignments/{id}/accept (online path; offline uses outbox). */
    @POST("api/v1/assignments/{id}/accept")
    suspend fun acceptAssignment(
        @Path("id") assignmentId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
    ): ApiEnvelope<JsonElement>

    /** POST /api/v1/assignments/{id}/reject (online path; offline uses outbox). */
    @POST("api/v1/assignments/{id}/reject")
    suspend fun rejectAssignment(
        @Path("id") assignmentId: String,
        @Header("Idempotency-Key") idempotencyKey: String,
    ): ApiEnvelope<JsonElement>
}
