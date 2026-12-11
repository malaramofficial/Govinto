package com.aistudio.govinto.rider.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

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

    // ---- Round-3: approval / profile merge ----

    @Test
    fun profileCreateWritesApprovedFalse() {
        val fields = RiderProfileLogic.createFields("uid1", "  Ram  ", 1000L)
        assertEquals(false, fields["approved"])
        assertEquals("uid1", fields["uid"])
        assertEquals("Ram", fields["name"])
        assertEquals("", fields["phone"])
        assertEquals(1000L, fields["createdAt"])
    }

    @Test
    fun profileResaveNeverOverwritesApprovedPhoneCreatedAt() {
        val fields = RiderProfileLogic.updateFields("uid1", "Ram Kumar", 2000L)
        // Only uid/name/updatedAt — approved, phone, createdAt, isOnline
        // and fcmToken must survive a re-save untouched.
        assertEquals(setOf("uid", "name", "updatedAt"), fields.keys)
        assertFalse(fields.containsKey("approved"))
        assertFalse(fields.containsKey("phone"))
        assertFalse(fields.containsKey("createdAt"))
    }

    @Test
    fun profileDefaultsToNotApproved() {
        assertFalse(RiderProfile().approved)
        assertTrue(RiderProfile(approved = true).approved)
    }

    // ---- Round-3: OTP attempt limiter ----

    @Test
    fun otpLimiterLocksAfterFiveWrongTries() {
        val limiter = OtpAttemptLimiter()
        assertEquals(5, limiter.attemptsLeft("o1"))
        assertFalse(limiter.isLocked("o1"))
        repeat(4) { limiter.recordWrong("o1") }
        assertEquals(1, limiter.attemptsLeft("o1"))
        assertFalse(limiter.isLocked("o1"))
        assertEquals(0, limiter.recordWrong("o1"))
        assertTrue(limiter.isLocked("o1"))
        // Other orders are unaffected; success/reset unlocks.
        assertFalse(limiter.isLocked("o2"))
        limiter.reset("o1")
        assertFalse(limiter.isLocked("o1"))
        assertEquals(5, limiter.attemptsLeft("o1"))
    }

    // ---- Round-3: earnings with distance bonus ----

    @Test
    fun feeEstimateBasePlusDistanceBonus() {
        assertEquals(2500L, RiderOrderLogic.feeEstimatePaise(null))
        assertEquals(2500L, RiderOrderLogic.feeEstimatePaise(0.5))
        assertEquals(2500L, RiderOrderLogic.feeEstimatePaise(1.0))
        // 3 km: Rs25 + 2 extra km x Rs8 = Rs41
        assertEquals(4100L, RiderOrderLogic.feeEstimatePaise(3.0))
        // 8 km: Rs25 + 7 x Rs8 = Rs81
        assertEquals(8100L, RiderOrderLogic.feeEstimatePaise(8.0))
        assertEquals(0L, RiderOrderLogic.distanceBonusPaise(null))
        assertEquals(1600L, RiderOrderLogic.distanceBonusPaise(3.0))
    }

    @Test
    fun earningsEstimateTodayVsTotal() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        // Midday IST on some day, and exactly 24h before it (epoch-ms).
        val todayMs = 1765434600000L
        val yesterdayMs = todayMs - 24L * 60 * 60 * 1000
        val startToday = RiderOrderLogic.startOfDayMs(todayMs, ist)
        assertTrue(startToday <= todayMs && todayMs - startToday < 24L * 60 * 60 * 1000)
        assertTrue(yesterdayMs < startToday)

        val orders = listOf(
            RiderOrder(status = "DELIVERED", updatedAt = todayMs, deliveryDistanceKm = 3.0),
            RiderOrder(status = "DELIVERED", updatedAt = yesterdayMs, deliveryDistanceKm = null),
            RiderOrder(status = "OUT_FOR_DELIVERY", updatedAt = todayMs, deliveryDistanceKm = 8.0),
            RiderOrder(status = "CANCELLED", updatedAt = todayMs)
        )
        assertEquals(1, RiderOrderLogic.deliveredCountIn(orders, startToday))
        assertEquals(4100L, RiderOrderLogic.earningsEstimatePaise(orders, startToday))
        assertEquals(2, RiderOrderLogic.deliveredCountIn(orders))
        assertEquals(4100L + 2500L, RiderOrderLogic.earningsEstimatePaise(orders))
    }

    // ---- Round-3: concurrent-order cap ----

    @Test
    fun concurrentCapAtThreeActiveOrders() {
        fun order(status: String) = RiderOrder(status = status)
        assertTrue(RiderOrderLogic.canAcceptMore(emptyList()))
        assertTrue(
            RiderOrderLogic.canAcceptMore(
                listOf(order("PACKED"), order("OUT_FOR_DELIVERY"))
            )
        )
        assertFalse(
            RiderOrderLogic.canAcceptMore(
                listOf(order("PACKED"), order("PACKED"), order("OUT_FOR_DELIVERY"))
            )
        )
        // Delivered/cancelled history does not count against the cap.
        assertTrue(
            RiderOrderLogic.canAcceptMore(
                listOf(
                    order("DELIVERED"), order("DELIVERED"), order("CANCELLED"),
                    order("PACKED"), order("OUT_FOR_DELIVERY")
                )
            )
        )
    }
}
