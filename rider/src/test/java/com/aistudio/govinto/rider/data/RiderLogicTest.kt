package com.aistudio.govinto.rider.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiderLogicTest {

    @Test
    fun riderCanOnlyDeliverFromOutForDelivery() {
        assertTrue(
            RiderOrderLogic.canRiderTransition(
                OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED
            )
        )
    }

    @Test
    fun riderCannotDriveOtherTransitions() {
        // Pickup is PACKED -> OUT_FOR_DELIVERY, driven by the VENDOR's
        // handover — never by this app.
        assertFalse(
            RiderOrderLogic.canRiderTransition(
                OrderStatus.PACKED, OrderStatus.OUT_FOR_DELIVERY
            )
        )
        assertFalse(
            RiderOrderLogic.canRiderTransition(
                OrderStatus.PACKED, OrderStatus.DELIVERED
            )
        )
        assertFalse(
            RiderOrderLogic.canRiderTransition(
                OrderStatus.DELIVERED, OrderStatus.DELIVERED
            )
        )
    }

    @Test
    fun earningsCountsBaseFeeOnly() {
        assertEquals(0L, RiderOrderLogic.earningsPaise(0))
        assertEquals(2500L, RiderOrderLogic.earningsPaise(1))
        assertEquals(25000L, RiderOrderLogic.earningsPaise(10))
    }

    @Test
    fun priceFormatIndianGrouping() {
        assertEquals("₹25", PriceFormat.formatPaise(2500))
        assertEquals("₹1,00,000", PriceFormat.formatPaise(10000000))
    }

    @Test
    fun orderStatusLegacyNewMapsToPlaced() {
        val order = RiderOrder(status = "NEW")
        assertEquals(OrderStatus.PLACED, order.orderStatus)
    }
}
