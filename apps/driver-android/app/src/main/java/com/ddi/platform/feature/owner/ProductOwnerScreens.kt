package com.ddi.platform.feature.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddi.platform.R
import com.ddi.platform.core.designsystem.DdiTokens
import com.ddi.platform.core.designsystem.LabelValueRow
import com.ddi.platform.core.designsystem.OfflineBanner
import com.ddi.platform.core.designsystem.PrimaryAction
import com.ddi.platform.core.designsystem.ScreenTitle
import com.ddi.platform.core.designsystem.SecondaryAction
import com.ddi.platform.core.designsystem.StatusChip
import com.ddi.platform.core.domain.DemoData

/**
 * Product Owners workspace (v1.2 Sec. 42): catalog publish/pause, inventory
 * with low-stock indicator, merchant order queue (accept / ready / fulfill
 * queued via outbox), settlements summary. Lists are local demo projections,
 * labeled as not server-confirmed; actions queue as operations (Sec. 42.4).
 */

@Composable
private fun DemoNotice() {
    Text(
        text = stringResource(R.string.demo_data_notice),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
    )
}

@Composable
fun CatalogScreen(
    pendingCount: Int,
    onTogglePublish: (itemId: String, publish: Boolean) -> Unit,
    onOpenInventory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Local optimistic toggle, clearly queued-not-confirmed until ACK.
    var publishedById by remember {
        mutableStateOf(DemoData.catalog.associate { it.id to it.published })
    }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.owner_catalog_title))
        OfflineBanner(pendingCount = pendingCount)
        DemoNotice()
        DemoData.catalog.forEach { item ->
            val published = publishedById[item.id] == true
            Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
                Column(
                    Modifier.padding(DdiTokens.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                ) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    StatusChip(
                        label = if (published) {
                            stringResource(R.string.catalog_published)
                        } else {
                            stringResource(R.string.catalog_paused)
                        },
                    )
                    Text(stringResource(R.string.product_price, item.price, item.currencyCode))
                    SecondaryAction(
                        text = if (published) {
                            stringResource(R.string.catalog_pause)
                        } else {
                            stringResource(R.string.catalog_publish)
                        },
                        onClick = {
                            publishedById = publishedById + (item.id to !published)
                            onTogglePublish(item.id, !published)
                        },
                    )
                }
            }
        }
        SecondaryAction(
            text = stringResource(R.string.open_inventory),
            onClick = onOpenInventory,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
    }
}

@Composable
fun InventoryScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.inventory_title))
        DemoNotice()
        DemoData.catalog.forEach { item ->
            Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
                Column(
                    Modifier.padding(DdiTokens.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                ) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.inventory_on_hand, item.availableQuantity))
                    if (item.isLowStock) {
                        StatusChip(label = stringResource(R.string.inventory_low_stock))
                    }
                }
            }
        }
    }
}

@Composable
fun MerchantOrdersScreen(
    pendingCount: Int,
    onOrderAction: (orderId: String, action: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var statusById by remember {
        mutableStateOf(DemoData.merchantOrders.associate { it.id to it.status })
    }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.merchant_orders_title))
        OfflineBanner(pendingCount = pendingCount)
        DemoNotice()
        DemoData.merchantOrders.forEach { order ->
            val status = statusById[order.id] ?: order.status
            Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
                Column(
                    Modifier.padding(DdiTokens.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                ) {
                    StatusChip(label = status)
                    Text(order.summary)
                    Text(stringResource(R.string.product_price, order.total, order.currencyCode))
                    when (status) {
                        "ORDER_PENDING" -> PrimaryAction(
                            text = stringResource(R.string.merchant_accept),
                            onClick = {
                                statusById = statusById + (order.id to "ACCEPTED")
                                onOrderAction(order.id, "accept")
                            },
                        )
                        "ACCEPTED" -> PrimaryAction(
                            text = stringResource(R.string.merchant_ready),
                            onClick = {
                                statusById = statusById + (order.id to "READY_FOR_HANDOFF")
                                onOrderAction(order.id, "ready")
                            },
                        )
                        "READY_FOR_HANDOFF" -> PrimaryAction(
                            text = stringResource(R.string.merchant_fulfill),
                            onClick = {
                                statusById = statusById + (order.id to "HANDED_TO_CARRIER")
                                onOrderAction(order.id, "fulfill")
                            },
                        )
                    }
                    Text(stringResource(R.string.not_server_confirmed))
                }
            }
        }
        // Settlements summary (Sec. 42.1 finance).
        Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
            Column(
                Modifier.padding(DdiTokens.SpaceMd),
                verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
            ) {
                Text(
                    stringResource(R.string.settlements_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                LabelValueRow(
                    label = stringResource(R.string.settlement_pending),
                    value = DemoData.settlementPending + " " + DemoData.settlementCurrency,
                )
                LabelValueRow(
                    label = stringResource(R.string.settlement_paid),
                    value = DemoData.settlementPaid + " " + DemoData.settlementCurrency,
                )
            }
        }
    }
}
