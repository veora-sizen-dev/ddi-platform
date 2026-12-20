package com.ddi.platform.core.domain

/**
 * Local demo projections for v1.2 screens until the read APIs are wired
 * (discovery/catalog/inventory/merchant orders/earnings). Every screen that
 * shows these labels them as demo data — never as server-confirmed state
 * (Sec. 41.5 / 47.2). Values mirror the API seed data.
 */
object DemoData {
    val catalog: List<CatalogItem> = listOf(
        CatalogItem("item-dates-1kg", "Organic dates 1kg", "850.00", "DZD", true, 50),
        CatalogItem("item-olive-oil", "Olive oil 1L", "1200.00", "DZD", true, 20),
        CatalogItem("item-honey-500g", "Mountain honey 500g", "2400.00", "DZD", true, 3),
        CatalogItem("item-draft", "Seasonal gift box", "3000.00", "DZD", false, 0),
    )

    data class MerchantOrder(
        val id: String,
        val summary: String,
        val total: String,
        val currencyCode: String,
        val status: String, // ORDER_PENDING / ACCEPTED / READY_FOR_HANDOFF / HANDED_TO_CARRIER
    )

    val merchantOrders: List<MerchantOrder> = listOf(
        MerchantOrder("demo-order-1", "Organic dates 1kg x2", "1700.00", "DZD", "ORDER_PENDING"),
        MerchantOrder("demo-order-2", "Olive oil 1L x1", "1200.00", "DZD", "ACCEPTED"),
    )

    data class CustomerOrder(
        val id: String,
        val summary: String,
        val total: String,
        val currencyCode: String,
        val status: String,
    )

    val customerOrders: List<CustomerOrder> = listOf(
        CustomerOrder("demo-corder-1", "Organic dates 1kg x1", "850.00", "DZD", "DELIVERED"),
    )

    data class Earning(
        val jobReference: String,
        val amount: String,
        val currencyCode: String,
        val payoutState: String, // PENDING / PAID
    )

    val earnings: List<Earning> = listOf(
        Earning("JOB-DEMO-101", "1800.00", "DZD", "PAID"),
        Earning("JOB-DEMO-102", "2400.00", "DZD", "PENDING"),
    )

    const val settlementPending: String = "12500.00"
    const val settlementPaid: String = "98000.00"
    const val settlementCurrency: String = "DZD"
}
