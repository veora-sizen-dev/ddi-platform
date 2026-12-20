package com.ddi.platform.feature.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddi.platform.R
import com.ddi.platform.core.designsystem.DdiTokens
import com.ddi.platform.core.designsystem.EmptyState
import com.ddi.platform.core.designsystem.OfflineBanner
import com.ddi.platform.core.designsystem.PlaceholderScreen
import com.ddi.platform.core.designsystem.ScreenTitle
import com.ddi.platform.core.designsystem.StatusChip
import com.ddi.platform.core.domain.Assignment

/**
 * Services Owner / dispatcher companion (SO- subset, §26.4 Phases 8–9).
 * Implemented: SO-008 dispatch queue (read view over the shared cached
 * projections). Creating offers stays server-authoritative (§5.4: one active
 * assignment per job, concurrency-safe reservation) and is not faked locally.
 */

@Composable
fun OwnerDispatchScreen(
    assignments: List<Assignment>,
    pendingCount: Int,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        ScreenTitle(stringResource(R.string.owner_dispatch_title))
        OfflineBanner(pendingCount = pendingCount)
        Text(
            text = stringResource(R.string.owner_dispatch_body),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        if (assignments.isEmpty()) {
            EmptyState(stringResource(R.string.owner_empty))
        } else {
            LazyColumn(
                modifier = Modifier.padding(DdiTokens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
            ) {
                items(assignments, key = { it.id }) { assignment ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(DdiTokens.SpaceMd),
                            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                        ) {
                            StatusChip(label = assignment.status.name)
                            Text(stringResource(R.string.assignment_pickup_area, assignment.pickupArea))
                            Text(stringResource(R.string.assignment_dropoff_area, assignment.dropoffArea))
                            Text(stringResource(R.string.assignment_cargo, assignment.cargoSummary))
                        }
                    }
                }
            }
        }
    }
}

object OwnerPlaceholders {
    val screens: List<Pair<String, String>> = listOf(
        "SO-001" to "Business Overview Dashboard",
        "SO-002" to "Organization Profile and Verification",
        "SO-003" to "Branches, Locations, and Teams",
        "SO-004" to "Members, Roles, and Permissions",
        "SO-006" to "Cargo and Shipment Registry",
        "SO-009" to "Driver Registry and Qualification",
        "SO-010" to "Fleet and Vehicle Registry",
        "SO-011" to "Warehouse and Handling Operations",
        "SO-012" to "Pricing and Quotations",
        "SO-014" to "Customer Relationship and Support",
        "SO-015" to "Analytics and Reports",
    )
}

@Composable
fun OwnerPlaceholderScreen(specId: String, modifier: Modifier = Modifier) {
    val title = OwnerPlaceholders.screens.firstOrNull { it.first == specId }?.second ?: specId
    PlaceholderScreen(specId = specId, title = title, modifier = modifier)
}
