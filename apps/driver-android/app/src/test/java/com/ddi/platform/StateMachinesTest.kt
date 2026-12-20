package com.ddi.platform

import com.ddi.platform.core.domain.AssignmentStatus
import com.ddi.platform.core.domain.StateMachines
import com.ddi.platform.core.domain.SyncConflictCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Section 5 lifecycle guards + §13.4 conflict-code parsing. */
class StateMachinesTest {

    @Test
    fun `assignment happy path transitions are allowed`() {
        assertTrue(StateMachines.canTransition(AssignmentStatus.PROPOSED, AssignmentStatus.RESERVED))
        assertTrue(StateMachines.canTransition(AssignmentStatus.RESERVED, AssignmentStatus.ACCEPTED))
        assertTrue(StateMachines.canTransition(AssignmentStatus.ACCEPTED, AssignmentStatus.ACTIVE))
        assertTrue(StateMachines.canTransition(AssignmentStatus.ACTIVE, AssignmentStatus.COMPLETED))
    }

    @Test
    fun `terminal states have no outgoing transitions`() {
        AssignmentStatus.entries.filter { it.isTerminal }.forEach { terminal ->
            AssignmentStatus.entries.forEach { target ->
                assertFalse(
                    "$terminal -> $target must be forbidden",
                    StateMachines.canTransition(terminal, target),
                )
            }
        }
    }

    @Test
    fun `skipping states is forbidden`() {
        assertFalse(StateMachines.canTransition(AssignmentStatus.PROPOSED, AssignmentStatus.ACTIVE))
        assertFalse(StateMachines.canTransition(AssignmentStatus.PROPOSED, AssignmentStatus.COMPLETED))
    }

    @Test
    fun `unknown conflict codes degrade to UNKNOWN, known codes parse`() {
        assertEquals(
            SyncConflictCode.ASSIGNMENT_NO_LONGER_ACTIVE,
            SyncConflictCode.fromWire("ASSIGNMENT_NO_LONGER_ACTIVE"),
        )
        assertEquals(SyncConflictCode.UNKNOWN, SyncConflictCode.fromWire("SOMETHING_NEW"))
        assertEquals(SyncConflictCode.UNKNOWN, SyncConflictCode.fromWire(null))
    }

    @Test
    fun `unknown assignment status from wire degrades safely`() {
        assertEquals(AssignmentStatus.PROPOSED, AssignmentStatus.fromWire("FUTURE_STATE"))
        assertEquals(AssignmentStatus.ACTIVE, AssignmentStatus.fromWire("ACTIVE"))
    }
}
