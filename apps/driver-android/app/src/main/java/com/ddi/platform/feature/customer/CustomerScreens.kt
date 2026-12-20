package com.ddi.platform.feature.customer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddi.platform.R
import com.ddi.platform.core.designsystem.DdiTokens
import com.ddi.platform.core.designsystem.OfflineBanner
import com.ddi.platform.core.designsystem.PlaceholderScreen
import com.ddi.platform.core.designsystem.PrimaryAction
import com.ddi.platform.core.designsystem.ScreenTitle

/**
 * Customer/Buyer companion module (CU-001…CU-013, §26.4 Phase 8).
 * Implemented: CU-001 home shell + CU-005 cargo request (offline-queued
 * through the same outbox as driver operations). Rest: routed placeholders.
 */

@Composable
fun CustomerHomeScreen(
    pendingCount: Int,
    onSubmitCargoRequest: (
        categoryCode: String,
        pickupArea: String,
        dropoffArea: String,
        description: String,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    var category by rememberSaveable { mutableStateOf("") }
    var pickupArea by rememberSaveable { mutableStateOf("") }
    var dropoffArea by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.customer_home_title))
        OfflineBanner(pendingCount = pendingCount)
        Text(
            text = stringResource(R.string.customer_home_body),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
        Column(
            Modifier.padding(horizontal = DdiTokens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
        ) {
            Text(
                text = stringResource(R.string.cargo_title),
                style = MaterialTheme.typography.titleLarge,
            )
            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                label = { Text(stringResource(R.string.cargo_category)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = pickupArea,
                onValueChange = { pickupArea = it },
                label = { Text(stringResource(R.string.cargo_pickup_area)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = dropoffArea,
                onValueChange = { dropoffArea = it },
                label = { Text(stringResource(R.string.cargo_dropoff_area)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(stringResource(R.string.cargo_description)) },
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryAction(
                text = stringResource(R.string.cargo_submit),
                enabled = category.isNotBlank() && pickupArea.isNotBlank() &&
                    dropoffArea.isNotBlank(),
                onClick = {
                    onSubmitCargoRequest(
                        category.trim(), pickupArea.trim(),
                        dropoffArea.trim(), description.trim(),
                    )
                },
            )
        }
    }
}

object CustomerPlaceholders {
    val screens: List<Pair<String, String>> = listOf(
        "CU-002" to "Account and Organization Profile",
        "CU-006" to "Quotation Comparison",
        "CU-009" to "My Shipments and Timeline",
        "CU-010" to "Live Tracking",
        "CU-011" to "Payments, Invoices, and Refunds",
    )
}

@Composable
fun CustomerPlaceholderScreen(specId: String, modifier: Modifier = Modifier) {
    val title = CustomerPlaceholders.screens.firstOrNull { it.first == specId }?.second ?: specId
    PlaceholderScreen(specId = specId, title = title, modifier = modifier)
}
