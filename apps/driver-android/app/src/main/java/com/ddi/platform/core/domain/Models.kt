package com.ddi.platform.core.domain

/**
 * Capability model for the one multi-role app proposed in ADR-001 (§26.4).
 *
 * The server grants capabilities (Section 7 permission matrix); the client
 * only uses them to decide which modules to show. Hiding a module is never
 * an authorization decision — every API call is re-authorized server-side.
 */
enum class Capability {
    DRIVER,
    CUSTOMER,
    SERVICES_OWNER,
    PLATFORM_OWNER,
}

/** A locally cached assignment projection (§31.5 `cached_assignment`). */
data class Assignment(
    val id: String,
    val deliveryJobId: String,
    val status: AssignmentStatus,
    val pickupArea: String,
    val dropoffArea: String,
    val cargoSummary: String,
    val deadlineEpochMillis: Long?,
    /** Minor units + ISO currency; never a float. Null when not authorized to show. */
    val compensationMinor: Long?,
    val compensationCurrency: String?,
    val serverVersion: Long,
    val fetchedAtEpochMillis: Long,
)

enum class Availability { ONLINE, OFFLINE, ON_BREAK }

/**
 * Operation types that may enter the offline outbox (§13.2).
 * The wire value is the contract; do not rename without an API version bump.
 */
enum class OperationType(val wireValue: String) {
    AVAILABILITY_UPDATE("AVAILABILITY_UPDATE"),
    ASSIGNMENT_ACCEPT("ASSIGNMENT_ACCEPT"),
    ASSIGNMENT_REJECT("ASSIGNMENT_REJECT"),
    VEHICLE_INSPECTION("VEHICLE_INSPECTION"),
    ARRIVAL("ARRIVAL"),
    PICKUP_CONFIRMATION("PICKUP_CONFIRMATION"),
    TRIP_START("TRIP_START"),
    PROOF_OF_DELIVERY("PROOF_OF_DELIVERY"),
    DELIVERY_FAILURE("DELIVERY_FAILURE"),
    INCIDENT_REPORT("INCIDENT_REPORT"),
    CARGO_REQUEST_CREATE("CARGO_REQUEST_CREATE"),
    DISPATCH_OFFER_CREATE("DISPATCH_OFFER_CREATE"),
    // v1.2 Part III commands (Sec. 42.4 / 43.4); same sync contract.
    CHECKOUT_CREATE("CHECKOUT_CREATE"),
    SUPPORT_CASE_CREATE("SUPPORT_CASE_CREATE"),
    CATALOG_ITEM_PUBLISH("CATALOG_ITEM_PUBLISH"),
    CATALOG_ITEM_PAUSE("CATALOG_ITEM_PAUSE"),
    MERCHANT_ORDER_ACCEPT("MERCHANT_ORDER_ACCEPT"),
    MERCHANT_ORDER_READY("MERCHANT_ORDER_READY"),
    MERCHANT_ORDER_FULFILL("MERCHANT_ORDER_FULFILL"),
}

/** Local outbox lifecycle (§31.5 `pending_operation.status`). */
enum class PendingOperationStatus { PENDING, UPLOADING, ACKED, CONFLICT, FAILED }

/** Conflict categories from §13.4 — each maps to a defined client state (§31.6). */
enum class SyncConflictCode {
    RESOURCE_NOT_FOUND,
    ASSIGNMENT_NO_LONGER_ACTIVE,
    STATE_TRANSITION_CONFLICT,
    DOCUMENT_UPLOAD_INCOMPLETE,
    DUPLICATE_OPERATION,
    AUTHORIZATION_REVOKED,
    POLICY_CHANGED,
    REQUIRES_MANUAL_REVIEW,
    UNKNOWN,
    ;

    companion object {
        fun fromWire(value: String?): SyncConflictCode =
            entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

/** Typed mutation outcome (§31.4). [Queued] is first-class and user-visible. */
sealed interface MutationResult {
    data object Queued : MutationResult
    data object Confirmed : MutationResult
    data class Conflict(val code: SyncConflictCode) : MutationResult
    data class Failure(val message: String) : MutationResult
}
