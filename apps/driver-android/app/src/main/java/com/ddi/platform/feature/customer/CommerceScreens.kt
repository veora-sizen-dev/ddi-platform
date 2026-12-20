package com.ddi.platform.feature.customer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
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
import com.ddi.platform.core.designsystem.EmptyState
import com.ddi.platform.core.designsystem.LabelValueRow
import com.ddi.platform.core.designsystem.OfflineBanner
import com.ddi.platform.core.designsystem.PrimaryAction
import com.ddi.platform.core.designsystem.ScreenTitle
import com.ddi.platform.core.designsystem.SecondaryAction
import com.ddi.platform.core.designsystem.StatusChip
import com.ddi.platform.core.domain.CartLine
import com.ddi.platform.core.domain.CatalogItem
import com.ddi.platform.core.domain.DemoData
import com.ddi.platform.core.domain.cartSubtotalMinor
import com.ddi.platform.core.domain.checkoutSummary
import com.ddi.platform.core.domain.minorToDecimal

/**
 * Customer Buyers commerce (v1.2 Sec. 43): discovery, product detail, cart,
 * checkout, orders, support. Catalog/orders are local demo projections
 * (labeled, never server-confirmed); checkout and support commands queue
 * through the offline outbox (Sec. 43.4/43.6).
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
fun DiscoveryScreen(
    pendingCount: Int,
    onOpenProduct: (String) -> Unit,
    onAddToCart: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.discovery_title))
        OfflineBanner(pendingCount = pendingCount)
        DemoNotice()
        DemoData.catalog.filter { it.published }.forEach { item ->
            Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
                Column(
                    Modifier.padding(DdiTokens.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                ) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.product_price, item.price, item.currencyCode))
                    Text(stringResource(R.string.product_available, item.availableQuantity))
                    SecondaryAction(
                        text = stringResource(R.string.view_product),
                        onClick = { onOpenProduct(item.id) },
                    )
                    PrimaryAction(
                        text = stringResource(R.string.add_to_cart),
                        onClick = { onAddToCart(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
fun ProductDetailScreen(
    item: CatalogItem?,
    onAddToCart: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.product_detail_title))
        DemoNotice()
        if (item == null) {
            EmptyState(stringResource(R.string.product_unpublished))
            return@Column
        }
        Column(
            Modifier.padding(horizontal = DdiTokens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
        ) {
            Text(item.name, style = MaterialTheme.typography.titleLarge)
            StatusChip(
                label = if (item.published) {
                    stringResource(R.string.catalog_published)
                } else {
                    stringResource(R.string.product_unpublished)
                },
            )
            Text(stringResource(R.string.product_price, item.price, item.currencyCode))
            Text(stringResource(R.string.product_available, item.availableQuantity))
            PrimaryAction(
                text = stringResource(R.string.add_to_cart),
                enabled = item.published && item.availableQuantity > 0,
                onClick = { onAddToCart(item.id) },
            )
        }
    }
}

fun cartLines(quantities: Map<String, Int>): List<CartLine> =
    DemoData.catalog.mapNotNull { item ->
        quantities[item.id]?.takeIf { it > 0 }?.let { CartLine(item, it) }
    }

@Composable
fun CartScreen(
    quantities: Map<String, Int>,
    onSetQuantity: (String, Int) -> Unit,
    onCheckout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = cartLines(quantities)
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.cart_title))
        DemoNotice()
        if (lines.isEmpty()) {
            EmptyState(stringResource(R.string.cart_empty))
            return@Column
        }
        lines.forEach { line ->
            Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
                Column(
                    Modifier.padding(DdiTokens.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                ) {
                    Text(line.item.name, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.product_price, line.item.price, line.item.currencyCode))
                    Text(stringResource(R.string.cart_quantity, line.quantity))
                    Row(horizontalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm)) {
                        SecondaryAction(
                            text = stringResource(R.string.action_decrease),
                            onClick = { onSetQuantity(line.item.id, line.quantity - 1) },
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryAction(
                            text = stringResource(R.string.action_increase),
                            onClick = { onSetQuantity(line.item.id, line.quantity + 1) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = DdiTokens.SpaceMd)) {
            LabelValueRow(
                label = stringResource(R.string.cart_subtotal),
                value = minorToDecimal(cartSubtotalMinor(lines)) + " " +
                    lines.first().item.currencyCode,
            )
            PrimaryAction(text = stringResource(R.string.go_checkout), onClick = onCheckout)
        }
    }
}

@Composable
fun CheckoutScreen(
    quantities: Map<String, Int>,
    onPlaceOrder: (lines: List<Pair<String, Int>>, total: String, currency: String, address: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = cartLines(quantities)
    val summary = checkoutSummary(lines)
    var address by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.checkout_title))
        DemoNotice()
        if (lines.isEmpty()) {
            EmptyState(stringResource(R.string.cart_empty))
            return@Column
        }
        Column(
            Modifier.padding(horizontal = DdiTokens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
        ) {
            lines.forEach { line ->
                LabelValueRow(
                    label = line.item.name + " x" + line.quantity,
                    value = minorToDecimal(
                        com.ddi.platform.core.domain.decimalToMinor(line.item.price) * line.quantity,
                    ) + " " + summary.currencyCode,
                )
            }
            // Sec. 43.6: taxes, fees, delivery and total before confirmation.
            LabelValueRow(stringResource(R.string.cart_subtotal),
                minorToDecimal(summary.subtotalMinor) + " " + summary.currencyCode)
            LabelValueRow(stringResource(R.string.checkout_tax),
                minorToDecimal(summary.taxMinor) + " " + summary.currencyCode)
            LabelValueRow(stringResource(R.string.checkout_fees),
                minorToDecimal(summary.platformFeeMinor) + " " + summary.currencyCode)
            LabelValueRow(stringResource(R.string.checkout_delivery),
                minorToDecimal(summary.deliveryFeeMinor) + " " + summary.currencyCode)
            LabelValueRow(stringResource(R.string.checkout_total),
                minorToDecimal(summary.totalMinor) + " " + summary.currencyCode)
            StatusChip(label = "REQUIRES_ACTION")
            Text(stringResource(R.string.checkout_payment_state))
            Text(stringResource(R.string.checkout_policy))
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(stringResource(R.string.checkout_address)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryAction(
                text = stringResource(R.string.checkout_place_order),
                enabled = address.isNotBlank(),
                onClick = {
                    onPlaceOrder(
                        lines.map { it.item.id to it.quantity },
                        minorToDecimal(summary.totalMinor),
                        summary.currencyCode,
                        address.trim(),
                    )
                },
            )
            Text(stringResource(R.string.not_server_confirmed))
        }
    }
}

@Composable
fun CustomerOrdersScreen(
    onOpenSupport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.customer_orders_title))
        DemoNotice()
        DemoData.customerOrders.forEach { order ->
            Card(Modifier.fillMaxWidth().padding(horizontal = DdiTokens.SpaceMd)) {
                Column(
                    Modifier.padding(DdiTokens.SpaceMd),
                    verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceXs),
                ) {
                    StatusChip(label = order.status)
                    Text(order.summary)
                    Text(stringResource(R.string.product_price, order.total, order.currencyCode))
                }
            }
        }
        SecondaryAction(
            text = stringResource(R.string.open_support),
            onClick = onOpenSupport,
            modifier = Modifier.padding(horizontal = DdiTokens.SpaceMd),
        )
    }
}

@Composable
fun SupportCaseScreen(
    onSubmit: (subject: String, message: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var subject by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
            .padding(bottom = DdiTokens.SpaceLg),
        verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
    ) {
        ScreenTitle(stringResource(R.string.support_title))
        Column(
            Modifier.padding(horizontal = DdiTokens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(DdiTokens.SpaceSm),
        ) {
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text(stringResource(R.string.support_subject)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text(stringResource(R.string.support_message)) },
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryAction(
                text = stringResource(R.string.support_submit),
                enabled = subject.isNotBlank() && message.isNotBlank(),
                onClick = { onSubmit(subject.trim(), message.trim()) },
            )
            Text(stringResource(R.string.not_server_confirmed))
        }
    }
}
