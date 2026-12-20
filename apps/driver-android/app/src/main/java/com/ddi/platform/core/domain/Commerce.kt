package com.ddi.platform.core.domain

/**
 * v1.2 Part III pure domain logic (Sections 41-43, 39.3).
 * Money is always a decimal string on the wire and integer minor units
 * locally — never a float (same rule as Assignment compensation).
 */

data class CatalogItem(
    val id: String,
    val name: String,
    /** Decimal string, e.g. "850.00". */
    val price: String,
    val currencyCode: String,
    val published: Boolean,
    val availableQuantity: Int,
    val lowStockThreshold: Int = 5,
) {
    val isLowStock: Boolean get() = availableQuantity <= lowStockThreshold
}

data class CartLine(val item: CatalogItem, val quantity: Int)

/** Parse a decimal string ("850", "850.5", "850.00") to minor units. */
fun decimalToMinor(value: String): Long {
    val trimmed = value.trim()
    require(trimmed.isNotEmpty()) { "empty money value" }
    val negative = trimmed.startsWith("-")
    val unsigned = trimmed.removePrefix("-").removePrefix("+")
    val parts = unsigned.split(".")
    require(parts.size <= 2 && parts.all { it.all(Char::isDigit) }) { "invalid money: $value" }
    val whole = parts[0].ifEmpty { "0" }.toLong()
    val fraction = (parts.getOrElse(1) { "" } + "00").substring(0, 2).toLong()
    val minor = whole * 100 + fraction
    return if (negative) -minor else minor
}

fun minorToDecimal(minor: Long): String {
    val sign = if (minor < 0) "-" else ""
    val abs = kotlin.math.abs(minor)
    return "$sign${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

fun cartSubtotalMinor(lines: List<CartLine>): Long =
    lines.sumOf { decimalToMinor(it.item.price) * it.quantity }

data class CheckoutSummary(
    val subtotalMinor: Long,
    val taxMinor: Long,
    val platformFeeMinor: Long,
    val deliveryFeeMinor: Long,
    val currencyCode: String,
) {
    val totalMinor: Long get() = subtotalMinor + taxMinor + platformFeeMinor + deliveryFeeMinor
}

/**
 * Checkout must show currency, taxes, fees and delivery before confirmation
 * (Sec. 43.6). Rates are parameters because they are market configuration,
 * not client constants; defaults are demo values only.
 */
fun checkoutSummary(
    lines: List<CartLine>,
    taxRatePercent: Int = 19,
    platformFeeMinor: Long = 0,
    deliveryFeeMinor: Long = 50_000, // 500.00 demo flat fee
    freeDeliveryThresholdMinor: Long = 500_000, // 5000.00
): CheckoutSummary {
    val subtotal = cartSubtotalMinor(lines)
    return CheckoutSummary(
        subtotalMinor = subtotal,
        taxMinor = subtotal * taxRatePercent / 100,
        platformFeeMinor = platformFeeMinor,
        deliveryFeeMinor = if (subtotal >= freeDeliveryThresholdMinor || lines.isEmpty()) 0 else deliveryFeeMinor,
        currencyCode = lines.firstOrNull()?.item?.currencyCode ?: "DZD",
    )
}

// ---- Vehicle pre-trip inspection (Sec. 41.1 vehicle operations) ----

data class InspectionCheck(val code: String, val critical: Boolean)

val DefaultInspectionChecks: List<InspectionCheck> = listOf(
    InspectionCheck("BRAKES", critical = true),
    InspectionCheck("LIGHTS", critical = true),
    InspectionCheck("TIRES", critical = true),
    InspectionCheck("STEERING", critical = true),
    InspectionCheck("MIRRORS", critical = false),
    InspectionCheck("HORN", critical = false),
    InspectionCheck("FLUIDS", critical = false),
    InspectionCheck("CARGO_RESTRAINTS", critical = false),
)

enum class InspectionOutcome { INCOMPLETE, BLOCKED_CRITICAL_DEFECT, PASSED_WITH_WARNINGS, PASSED }

/**
 * A failed critical check blocks the vehicle from going online / accepting
 * work. Unanswered checks are incomplete, never silently passed.
 */
fun evaluateInspection(
    checks: List<InspectionCheck>,
    answers: Map<String, Boolean>, // code -> passed
): InspectionOutcome {
    if (checks.any { it.code !in answers }) return InspectionOutcome.INCOMPLETE
    if (checks.any { it.critical && answers[it.code] == false }) {
        return InspectionOutcome.BLOCKED_CRITICAL_DEFECT
    }
    if (checks.any { answers[it.code] == false }) return InspectionOutcome.PASSED_WITH_WARNINGS
    return InspectionOutcome.PASSED
}

// ---- Language policy (Sec. 39.3 / 50.7) ----

/** Interface languages offered by this build, market-config driven. */
val SupportedLanguages: List<Pair<String, String>> = listOf(
    "en" to "English",
    "ar" to "العربية",
    "fr" to "Français",
)

/** Codes that must never be offered in any language selector (Sec. 39.3). */
private val ExcludedLanguageCodes = setOf("he", "iw")

fun visibleLanguages(locales: List<String>): List<String> =
    locales.filter { it.lowercase().substringBefore("-") !in ExcludedLanguageCodes }
