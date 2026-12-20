package com.ddi.platform.core.domain

/**
 * Client mirrors of the Section 5 state machines.
 *
 * Purpose: status-chip vocabulary (§31.2: chips map 1:1 to API states) and
 * guarding which actions a screen offers. The server is authoritative for
 * every transition (§13.3); a locally-allowed transition can still conflict
 * at sync time, and that conflict is surfaced, never silently overwritten.
 */

enum class OrderStatus {
    DRAFT, SUBMITTED, AWAITING_QUOTE, QUOTED, AWAITING_CUSTOMER_CONFIRMATION,
    CONFIRMED, IN_PROGRESS, COMPLETED, CANCELLED, EXPIRED, DISPUTED, REJECTED,
}

enum class ShipmentStatus {
    CREATED, VALIDATED, READY_FOR_ASSIGNMENT, ASSIGNED, PICKUP_EN_ROUTE,
    PICKED_UP, IN_TRANSIT, DELIVERY_EN_ROUTE, DELIVERED, ON_HOLD, DELAYED,
    DELIVERY_FAILED, PARTIALLY_DELIVERED, RETURN_REQUESTED, RETURN_IN_TRANSIT,
    RETURNED, CANCELLED, DISPUTED,
}

enum class DeliveryJobStatus {
    CREATED, OFFERED, ACCEPTED, IN_PROGRESS, COMPLETED,
    REJECTED, EXPIRED, CANCELLED, FAILED, REASSIGNMENT_REQUIRED,
}

enum class AssignmentStatus {
    PROPOSED, RESERVED, ACCEPTED, ACTIVE, COMPLETED,
    DECLINED, EXPIRED, RELEASED, CANCELLED, SUPERSEDED,
    ;

    val isTerminal: Boolean
        get() = this in setOf(COMPLETED, DECLINED, EXPIRED, RELEASED, CANCELLED, SUPERSEDED)

    /** Actions the driver UI may offer from this state (server re-validates). */
    val canAcceptOrReject: Boolean get() = this == PROPOSED || this == RESERVED
    val canExecutePickup: Boolean get() = this == ACCEPTED || this == ACTIVE

    companion object {
        fun fromWire(value: String): AssignmentStatus =
            entries.firstOrNull { it.name == value } ?: PROPOSED
    }
}

enum class QuoteStatus { DRAFT, ISSUED, ACCEPTED, REJECTED, EXPIRED, SUPERSEDED }

enum class PaymentStatus {
    CREATED, REQUIRES_ACTION, AUTHORIZED, CAPTURED, SETTLED,
    FAILED, VOIDED, PARTIALLY_REFUNDED, REFUNDED,
}

enum class PodStatus { DRAFT, SUBMITTED, VALIDATING, ACCEPTED, REJECTED, REQUIRES_REVIEW }

/**
 * Allowed forward transitions, transcribed from Section 5. Used by tests and
 * by screens deciding whether to enable an action; never used to mutate a
 * cached status locally before server acknowledgement (§31.5 rule 1).
 */
object StateMachines {
    val assignmentTransitions: Map<AssignmentStatus, Set<AssignmentStatus>> = mapOf(
        AssignmentStatus.PROPOSED to setOf(
            AssignmentStatus.RESERVED, AssignmentStatus.DECLINED,
            AssignmentStatus.EXPIRED, AssignmentStatus.CANCELLED,
        ),
        AssignmentStatus.RESERVED to setOf(
            AssignmentStatus.ACCEPTED, AssignmentStatus.DECLINED,
            AssignmentStatus.EXPIRED, AssignmentStatus.RELEASED,
            AssignmentStatus.CANCELLED, AssignmentStatus.SUPERSEDED,
        ),
        AssignmentStatus.ACCEPTED to setOf(
            AssignmentStatus.ACTIVE, AssignmentStatus.RELEASED,
            AssignmentStatus.CANCELLED, AssignmentStatus.SUPERSEDED,
        ),
        AssignmentStatus.ACTIVE to setOf(
            AssignmentStatus.COMPLETED, AssignmentStatus.CANCELLED,
        ),
    )

    fun canTransition(from: AssignmentStatus, to: AssignmentStatus): Boolean =
        assignmentTransitions[from]?.contains(to) == true
}
