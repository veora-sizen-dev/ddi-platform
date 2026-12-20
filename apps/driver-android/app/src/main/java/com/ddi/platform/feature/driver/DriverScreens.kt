package com.ddi.platform.feature.driver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.ddi.platform.R
import com.ddi.platform.core.data.local.PendingOperationEntity
import com.ddi.platform.core.designsystem.DdiTokens
import com.ddi.platform.core.designsystem.EmptyState
import com.ddi.platform.core.designsystem.OfflineBanner
import com.ddi.platform.core.designsystem.PlaceholderScreen
import com.ddi.platform.core.designsystem.PrimaryAction
import com.ddi.platform.core.designsystem.ScreenTitle
import com.ddi.platform.core.designsystem.SecondaryAction
import com.ddi.platform.core.designsystem.StatusChip
import com.ddi.platform.core.domain.Assignment
import com.ddi.platform.core.domain.Availability
import com.ddi.platform.core.domain.PendingOperationStatus

/**
 * Driver module (DR-001…DR-013) — the first-class native surface (§26.4).
 * Implemented: DR-001 home, DR-004 jobs, DR-005 detail, DR-007 pickup,
 * DR-009 POD, DR-013 offline queue. The rest are routed placeholders with
 * their spec IDs so navigation/capability gates are already correct.
 *
 * Every mutation goes through the outbox and shows as queued until the
 * server acknowledges it (§31.5 rule 1). Cached assignment status is never
 * optimistically rewritten here.
 */

@Composable
fun DriverHomeScreen(
    availability: Availability,
    assignments: List<Assignment>,
    pendingCount: Int,
    onSetAvailability: (Availability) -> Unit,
    onOpenJobs: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEarnings: () -> Unit = {},
    onOpenInspection: () -> Unit = {},
    onOpenSafety: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.driver_home_title))
        OfflineBanner(pendingCount = pendingCount)
        // DR-001 acceptance: availability is shown distinctly from account /
        // qualification / assignment status (those arrive with auth + profile).
        Text(
            text = stringResource(R.string.driver_availability),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        StatusChip(
            label = stringResource(
                if (availability == Availability.ONLINE) R.string.driver_online
                else R.string.driver_offline,
            ),
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        PrimaryAction(
            text = stringResource(
                if (availability == Availability.ONLINE) R.string.driver_go_offline
                else R.string.driver_go_online,
            ),
            onClick = {
                onSetAvailability(
                    if (availability == Availability.ONLINE) Availability.OFFLINE
                    else Availability.ONLINE,
                )
            },
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        SecondaryAction(
            text = stringResource(R.string.nav_jobs) + " (${assignments.size})",
            onClick = onOpenJobs,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        SecondaryAction(
            text = stringResource(R.string.nav_queue),
            onClick = onOpenQueue,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        SecondaryAction(
            text = stringResource(R.string.open_earnings),
            onClick = onOpenEarnings,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        SecondaryAction(
            text = stringResource(R.string.open_inspection),
            onClick = onOpenInspection,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        SecondaryAction(
            text = stringResource(R.string.open_safety),
            onClick = onOpenSafety,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
    }
}

@Composable
fun JobsScreen(
    assignments: List<Assignment>,
    onOpenAssignment: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        ScreenTitle(stringResource(R.string.jobs_title))
        if (assignments.isEmpty()) {
            EmptyState(stringResource(R.string.jobs_empty))
        } else {
            LazyColumn(
                modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
            ) {
                items(assignments, key = { it.id }) { assignment ->
                    AssignmentCard(assignment) { onOpenAssignment(assignment.id) }
                }
            }
        }
    }
}

@Composable
private fun AssignmentCard(assignment: Assignment, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(DdiTokens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
        ) {
            StatusChip(label = assignment.status.name)
            Text(stringResource(R.string.assignment_pickup_area, assignment.pickupArea))
            Text(stringResource(R.string.assignment_dropoff_area, assignment.dropoffArea))
            Text(stringResource(R.string.assignment_cargo, assignment.cargoSummary))
            // Compensation only when the server authorized showing it (DR-004).
            if (assignment.compensationMinor != null && assignment.compensationCurrency != null) {
                Text("${assignment.compensationMinor} ${assignment.compensationCurrency}")
            }
        }
    }
}

@Composable
fun AssignmentDetailScreen(
    assignment: Assignment?,
    onAccept: (String) -> Unit,
    onReject: (String) -> Unit,
    onOpenPickup: (String) -> Unit,
    onOpenPod: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.assignment_title))
        if (assignment == null) {
            EmptyState(stringResource(R.string.jobs_empty))
            return@Column
        }
        Column(
            Modifier.padding(horizontal = DdiTokens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
        ) {
            StatusChip(label = assignment.status.name)
            Text(stringResource(R.string.assignment_pickup_area, assignment.pickupArea))
            Text(stringResource(R.string.assignment_dropoff_area, assignment.dropoffArea))
            Text(stringResource(R.string.assignment_cargo, assignment.cargoSummary))
            // Sensitive recipient contacts are revealed only for an accepted
            // job under market policy (DR-005) — not modeled in this scaffold.
            if (assignment.status.canAcceptOrReject) {
                PrimaryAction(stringResource(R.string.action_accept)) { onAccept(assignment.id) }
                SecondaryAction(stringResource(R.string.action_reject)) { onReject(assignment.id) }
            }
            if (assignment.status.canExecutePickup) {
                PrimaryAction(stringResource(R.string.action_open_pickup)) {
                    onOpenPickup(assignment.deliveryJobId)
                }
                SecondaryAction(stringResource(R.string.action_open_pod)) {
                    onOpenPod(assignment.deliveryJobId)
                }
            }
        }
    }
}

@Composable
fun PickupScreen(
    deliveryJobId: String,
    onConfirm: (deliveryJobId: String, packageCount: Int, conditionCode: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // rememberSaveable: form survives process death (FE-AC-03 direction, §31.4).
    var packageCount by rememberSaveable { mutableStateOf("") }
    var conditionCode by rememberSaveable { mutableStateOf("NO_VISIBLE_DAMAGE") }
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DdiTokens.SpaceMd)
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.pickup_title))
        OutlinedTextField(
            value = packageCount,
            onValueChange = { packageCount = it.filter(Char::isDigit) },
            label = { Text(stringResource(R.string.pickup_package_count)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = conditionCode,
            onValueChange = { conditionCode = it },
            label = { Text(stringResource(R.string.pickup_condition)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.evidence_not_wired),
            style = MaterialTheme.typography.bodyMedium,
        )
        PrimaryAction(
            text = stringResource(R.string.pickup_confirm),
            enabled = packageCount.toIntOrNull() != null && conditionCode.isNotBlank(),
            onClick = {
                onConfirm(deliveryJobId, packageCount.toInt(), conditionCode.trim())
            },
        )
    }
}

@Composable
fun PodScreen(
    deliveryJobId: String,
    onSubmit: (deliveryJobId: String, recipientName: String, otp: String?, notes: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var recipientName by rememberSaveable { mutableStateOf("") }
    // OTP deliberately not saveable: it must not linger in saved state.
    var otp by remember { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DdiTokens.SpaceMd)
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.pod_title))
        OutlinedTextField(
            value = recipientName,
            onValueChange = { recipientName = it },
            label = { Text(stringResource(R.string.pod_recipient_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = otp,
            onValueChange = { otp = it.filter(Char::isDigit) },
            label = { Text(stringResource(R.string.pod_otp)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(R.string.pod_notes)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.evidence_not_wired),
            style = MaterialTheme.typography.bodyMedium,
        )
        PrimaryAction(
            text = stringResource(R.string.pod_confirm),
            enabled = recipientName.isNotBlank(),
            onClick = {
                onSubmit(deliveryJobId, recipientName.trim(), otp.ifBlank { null }, notes.ifBlank { null })
                otp = ""
            },
        )
    }
}

/** DR-013: the driver can always tell what has reached the server. */
@Composable
fun OfflineQueueScreen(
    operations: List<PendingOperationEntity>,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        ScreenTitle(stringResource(R.string.queue_title))
        PrimaryAction(
            text = stringResource(R.string.queue_sync_now),
            onClick = onSyncNow,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        if (operations.isEmpty()) {
            EmptyState(stringResource(R.string.queue_empty))
        } else {
            LazyColumn(
                modifier = Modifier.padding(DdiTokens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
            ) {
                items(operations, key = { it.clientOperationId }) { operation ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(DdiTokens.SpaceMd),
                            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                        ) {
                            Text(
                                stringResource(
                                    R.string.queue_operation,
                                    operation.operationType,
                                    operation.aggregateId,
                                ),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm)) {
                                StatusChip(label = operation.status)
                            }
                            Text(
                                text = when (operation.status) {
                                    PendingOperationStatus.ACKED.name ->
                                        stringResource(R.string.queue_confirmed)
                                    PendingOperationStatus.CONFLICT.name ->
                                        stringResource(
                                            R.string.queue_conflict,
                                            operation.lastErrorCode ?: "UNKNOWN",
                                        )
                                    else -> stringResource(R.string.queue_saved_waiting)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Routed placeholders for the remaining driver screens (spec §4.3). */
object DriverPlaceholders {
    val screens: List<Pair<String, String>> = listOf(
        "DR-002" to "Profile and Documents",
        "DR-003" to "Availability and Schedule",
        "DR-008" to "Active Trip and Navigation",
        "DR-010" to "Incident and Failed Delivery",
    )
}

@Composable
fun DriverPlaceholderScreen(specId: String, modifier: Modifier = Modifier) {
    val title = DriverPlaceholders.screens.firstOrNull { it.first == specId }?.second ?: specId
    PlaceholderScreen(specId = specId, title = title, modifier = modifier)
}
