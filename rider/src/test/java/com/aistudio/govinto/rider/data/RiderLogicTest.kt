package com.aistudio.govinto.rider.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        // Pickup PACKED -> OUT_FOR_DELIVERY rider chalata hai (dukaan-daar
        // ka bataya pickup OTP dalke) — ye allowed hai.
        assertTrue(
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

    // ---- Earnings with distance bonus ----
    // Constants MUST match admin ProfitModel: Rs25 base covers first
    // 3 km, +Rs8/km beyond, so kamayi and company fayda reconcile.

    @Test
    fun feeEstimateBasePlusDistanceBonus() {
        assertEquals(2500L, RiderOrderLogic.feeEstimatePaise(null))
        assertEquals(2500L, RiderOrderLogic.feeEstimatePaise(0.5))
        assertEquals(2500L, RiderOrderLogic.feeEstimatePaise(1.0))
        // ~1.49 km (Rohit's 2026-12-11 order) is inside the base 3 km.
        assertEquals(2500L, RiderOrderLogic.feeEstimatePaise(1.49))
        assertEquals(2500L, RiderOrderLogic.feeEstimatePaise(3.0))
        // 3.49 km: Rs25 + 0.49 x Rs8 = Rs28.92
        assertEquals(2892L, RiderOrderLogic.feeEstimatePaise(3.49))
        // 8 km: Rs25 + 5 extra km x Rs8 = Rs65
        assertEquals(6500L, RiderOrderLogic.feeEstimatePaise(8.0))
        assertEquals(0L, RiderOrderLogic.distanceBonusPaise(null))
        assertEquals(0L, RiderOrderLogic.distanceBonusPaise(3.0))
        assertEquals(392L, RiderOrderLogic.distanceBonusPaise(3.49))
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
        // 3.0 km is inside the base cover -> flat Rs25.
        assertEquals(2500L, RiderOrderLogic.earningsEstimatePaise(orders, startToday))
        assertEquals(2, RiderOrderLogic.deliveredCountIn(orders))
        assertEquals(2500L + 2500L, RiderOrderLogic.earningsEstimatePaise(orders))
    }

    // ---- Batch delivery: kai order ek saath (Mala 2027-01-01) ----

    @Test
    fun manyActiveOrdersAtATime() {
        fun order(status: String) = RiderOrder(status = status)
        assertTrue(RiderOrderLogic.canAcceptMore(emptyList()))
        // Chal raha order ho tab bhi dusra/teesa accept ho sakta hai.
        assertTrue(RiderOrderLogic.canAcceptMore(listOf(order("PACKED"))))
        assertTrue(
            RiderOrderLogic.canAcceptMore(
                listOf(order("PACKED"), order("OUT_FOR_DELIVERY"), order("ACCEPTED"))
            )
        )
        // Upar ki seema (20) par rok lagti hai.
        assertFalse(
            RiderOrderLogic.canAcceptMore(
                List(RiderOrderLogic.MAX_ACTIVE_ORDERS) { order("PACKED") }
            )
        )
        // Delivered/cancelled history rok nahi lagati.
        assertTrue(
            RiderOrderLogic.canAcceptMore(
                listOf(order("DELIVERED"), order("DELIVERED"), order("CANCELLED"))
            )
        )
    }

    // ---- UI redesign: distance display (never a fake 0.0 km) ----

    @Test
    fun haversineOneDegreeAtEquator() {
        // 1 degree of longitude at the equator is ~111.19 km.
        val km = RiderOrderLogic.haversineKm(0.0, 0.0, 0.0, 1.0)
        assertTrue(km in 111.0..111.4)
        assertEquals(0.0, RiderOrderLogic.haversineKm(25.4, 71.6, 25.4, 71.6), 0.0001)
    }

    @Test
    fun effectiveDistancePrefersStoredPositive() {
        val order = RiderOrder(deliveryDistanceKm = 2.5, deliveryLat = 25.41, deliveryLng = 71.61)
        assertEquals(2.5, RiderOrderLogic.effectiveDistanceKm(order, 25.40, 71.60)!!, 0.0001)
    }

    @Test
    fun effectiveDistanceFallsBackToGpsWhenStoredZero() {
        // Legacy orders carry deliveryDistanceKm = 0.0 (Rohit's screenshot).
        val order = RiderOrder(deliveryDistanceKm = 0.0, deliveryLat = 25.41, deliveryLng = 71.61)
        val km = RiderOrderLogic.effectiveDistanceKm(order, 25.40, 71.60)
        assertNotNull(km)
        assertTrue(km!! > 0.5)
    }

    @Test
    fun effectiveDistanceNullWhenUnknown() {
        assertNull(RiderOrderLogic.effectiveDistanceKm(RiderOrder(deliveryDistanceKm = 0.0)))
        assertNull(RiderOrderLogic.effectiveDistanceKm(RiderOrder()))
        // 0,0 GPS is not a real place.
        val order = RiderOrder(deliveryLat = 0.0, deliveryLng = 0.0)
        assertNull(RiderOrderLogic.effectiveDistanceKm(order, 25.40, 71.60))
    }

    @Test
    fun formatDistanceNeverZeroKm() {
        assertNull(RiderOrderLogic.formatDistanceKm(null))
        assertNull(RiderOrderLogic.formatDistanceKm(0.0))
        assertNull(RiderOrderLogic.formatDistanceKm(Double.NaN))
        assertEquals("40 m", RiderOrderLogic.formatDistanceKm(0.04))
        assertEquals("0.4 km", RiderOrderLogic.formatDistanceKm(0.4))
        assertEquals("2.3 km", RiderOrderLogic.formatDistanceKm(2.34))
        assertEquals("8.0 km", RiderOrderLogic.formatDistanceKm(8.0))
    }

    // ---- UI redesign: Kamai per-day + COD cash ----

    @Test
    fun deliveredByDayAndCodCollected() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val todayMs = 1765434600000L
        val yesterdayMs = todayMs - 24L * 60 * 60 * 1000
        val orders = listOf(
            RiderOrder(status = "DELIVERED", updatedAt = todayMs, paymentMethod = "COD", totalPaise = 18000),
            RiderOrder(status = "DELIVERED", updatedAt = todayMs, paymentMethod = "COD", totalPaise = 22000),
            RiderOrder(status = "DELIVERED", updatedAt = yesterdayMs, paymentMethod = "UPI", totalPaise = 15000),
            RiderOrder(status = "OUT_FOR_DELIVERY", updatedAt = todayMs, paymentMethod = "COD", totalPaise = 9900)
        )
        val days = RiderOrderLogic.deliveredByDay(orders, timeZone = ist)
        assertEquals(2, days.size)
        assertEquals(2, days[0].deliveredCount) // today first
        assertEquals(5000L, days[0].earningsPaise) // 2 x Rs25 base, no distance
        assertEquals(40000L, days[0].codCollectedPaise)
        assertEquals(1, days[1].deliveredCount)
        assertEquals(0L, days[1].codCollectedPaise) // UPI, not cash
        assertEquals(40000L, RiderOrderLogic.codCollectedPaise(orders))
        val startToday = RiderOrderLogic.startOfDayMs(todayMs, ist)
        assertEquals(40000L, RiderOrderLogic.codCollectedPaise(orders, startToday))
    }

    // ---- Google Maps directions to the customer ----

    @Test
    fun directionsUrl_validPoint() {
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=25.41,71.61",
            RiderOrderLogic.directionsUrl(25.41, 71.61)
        )
    }

    @Test
    fun directionsUrl_rejectsMissingOrInvalidPoint() {
        assertNull(RiderOrderLogic.directionsUrl(null, 71.61))
        assertNull(RiderOrderLogic.directionsUrl(25.41, null))
        assertNull(RiderOrderLogic.directionsUrl(null, null))
        assertNull(RiderOrderLogic.directionsUrl(0.0, 0.0))
        assertNull(RiderOrderLogic.directionsUrl(91.0, 71.61))
        assertNull(RiderOrderLogic.directionsUrl(25.41, 181.0))
        assertNull(RiderOrderLogic.directionsUrl(Double.NaN, 71.61))
    }

    @Test
    fun customerDirectionsUrl_prefersDeliveryPair() {
        val order = RiderOrder(
            deliveryLat = 25.41, deliveryLng = 71.61,
            customerLat = 26.0, customerLng = 72.0
        )
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=25.41,71.61",
            RiderOrderLogic.customerDirectionsUrl(order)
        )
    }

    @Test
    fun customerDirectionsUrl_fallsBackToCustomerPair() {
        val aliasOnly = RiderOrder(customerLat = 25.41, customerLng = 71.61)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=25.41,71.61",
            RiderOrderLogic.customerDirectionsUrl(aliasOnly)
        )
        // Invalid canonical pair must not block a valid alias pair.
        val badCanonical = RiderOrder(
            deliveryLat = 0.0, deliveryLng = 0.0,
            customerLat = 25.41, customerLng = 71.61
        )
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=25.41,71.61",
            RiderOrderLogic.customerDirectionsUrl(badCanonical)
        )
    }

    @Test
    fun customerDirectionsUrl_nullWhenNoLocation() {
        // Purana/demo order: button band, koi galat map nahi.
        assertNull(RiderOrderLogic.customerDirectionsUrl(RiderOrder()))
        assertNull(RiderOrderLogic.customerLatLng(RiderOrder()))
    }

    @Test
    fun startOfDayDefaultsToIndiaTime() {
        // 2026-12-19 20:00 UTC = 2026-12-20 01:30 IST, isliye din
        // 2026-12-19 18:30 UTC se shuru hota hai.
        val now = java.time.Instant.parse("2026-12-19T20:00:00Z").toEpochMilli()
        val expected = java.time.Instant.parse("2026-12-19T18:30:00Z").toEpochMilli()
        assertEquals(expected, RiderOrderLogic.startOfDayMs(now))
    }
}
