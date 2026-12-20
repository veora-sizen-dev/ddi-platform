package com.ddi.platform

import com.ddi.platform.core.domain.CartLine
import com.ddi.platform.core.domain.CatalogItem
import com.ddi.platform.core.domain.DefaultInspectionChecks
import com.ddi.platform.core.domain.InspectionOutcome
import com.ddi.platform.core.domain.SupportedLanguages
import com.ddi.platform.core.domain.cartSubtotalMinor
import com.ddi.platform.core.domain.checkoutSummary
import com.ddi.platform.core.domain.decimalToMinor
import com.ddi.platform.core.domain.evaluateInspection
import com.ddi.platform.core.domain.minorToDecimal
import com.ddi.platform.core.domain.visibleLanguages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.2 pure-logic tests: cart money, inspection blocking, language policy. */
class CommerceTest {

    private val dates = CatalogItem("i1", "Dates", "850.00", "DZD", true, 50)
    private val oil = CatalogItem("i2", "Oil", "1200.50", "DZD", true, 20)

    @Test
    fun `decimal strings convert to minor units without floats`() {
        assertEquals(85_000L, decimalToMinor("850.00"))
        assertEquals(85_050L, decimalToMinor("850.5"))
        assertEquals(85_000L, decimalToMinor("850"))
        assertEquals("1700.00", minorToDecimal(170_000L))
        assertEquals("-1.05", minorToDecimal(-105L))
    }

    @Test
    fun `cart subtotal and checkout summary include tax and delivery`() {
        val lines = listOf(CartLine(dates, 2), CartLine(oil, 1))
        assertEquals(290_050L, cartSubtotalMinor(lines))
        val summary = checkoutSummary(lines)
        assertEquals(290_050L, summary.subtotalMinor)
        assertEquals(290_050L * 19 / 100, summary.taxMinor)
        assertEquals(50_000L, summary.deliveryFeeMinor) // below free threshold
        assertEquals(
            summary.subtotalMinor + summary.taxMinor + summary.deliveryFeeMinor,
            summary.totalMinor,
        )
        // Free delivery above threshold; empty cart totals zero delivery.
        assertEquals(0L, checkoutSummary(listOf(CartLine(dates, 10))).deliveryFeeMinor)
        assertEquals(0L, checkoutSummary(emptyList()).totalMinor)
    }

    @Test
    fun `critical inspection failure blocks, missing answers are incomplete`() {
        val allPass = DefaultInspectionChecks.associate { it.code to true }
        assertEquals(InspectionOutcome.PASSED, evaluateInspection(DefaultInspectionChecks, allPass))
        assertEquals(
            InspectionOutcome.BLOCKED_CRITICAL_DEFECT,
            evaluateInspection(DefaultInspectionChecks, allPass + ("BRAKES" to false)),
        )
        assertEquals(
            InspectionOutcome.PASSED_WITH_WARNINGS,
            evaluateInspection(DefaultInspectionChecks, allPass + ("HORN" to false)),
        )
        assertEquals(
            InspectionOutcome.INCOMPLETE,
            evaluateInspection(DefaultInspectionChecks, allPass - "TIRES"),
        )
    }

    @Test
    fun `language selector offers only supported languages`() {
        assertEquals(listOf("en", "ar", "fr"), SupportedLanguages.map { it.first })
        assertEquals(
            listOf("ar-DZ", "fr-DZ", "en"),
            visibleLanguages(listOf("ar-DZ", "fr-DZ", "en", "he-IL", "iw")),
        )
        assertTrue(SupportedLanguages.none { it.first in listOf("he", "iw") })
    }
}
