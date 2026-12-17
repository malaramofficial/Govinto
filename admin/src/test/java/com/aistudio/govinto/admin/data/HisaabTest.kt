package com.aistudio.govinto.admin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HisaabTest {

    private fun order(
        id: String = "o1",
        shopId: String = "shop1",
        riderId: String = "rider1",
        status: String = OrderStatus.DELIVERED.name,
        subtotal: Long = 30000, // ₹300
        fee: Long = 2000, // ₹20
        distanceKm: Double? = 2.0,
        updatedAt: Long = 1_000_000L,
        createdAt: Long = 900_000L
    ) = AdminOrder(
        cloudId = id,
        shopId = shopId,
        shopNameEn = "Mahadev Electronic",
        subtotalPaise = subtotal,
        deliveryFeePaise = fee,
        totalPaise = subtotal + fee,
        deliveryDistanceKm = distanceKm,
        status = status,
        riderId = riderId,
        riderName = "Ramesh",
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    @Test
    fun commissionByCategoryLaunchHalf() {
        // Launch me aadha: Kirana 7->3.5%, Dawakhana 10->5%, Anya 8->4%.
        assertEquals(1050L, ProfitModel.commissionPaise(30000, "Grocery"))
        assertEquals(1500L, ProfitModel.commissionPaise(30000, "Pharmacy"))
        assertEquals(1200L, ProfitModel.commissionPaise(30000, "Electronics"))
        assertEquals(1200L, ProfitModel.commissionPaise(30000))
        assertEquals(0L, ProfitModel.commissionPaise(0, "Grocery"))
    }

    @Test
    fun riderPayBaseCoversThreeKm() {
        assertEquals(2500L, ProfitModel.riderPayPaise(null))
        assertEquals(2500L, ProfitModel.riderPayPaise(1.0))
        assertEquals(2500L, ProfitModel.riderPayPaise(3.0))
        assertEquals(3300L, ProfitModel.riderPayPaise(4.0)) // 25 + 8
        assertEquals(6500L, ProfitModel.riderPayPaise(8.0)) // 25 + 5*8
    }

    @Test
    fun profitMatchesDecidedModel() {
        // AOV ₹300, fee by slab: 0-3km ₹20, 3-5km ₹30, 5-8km ₹45.
        // 2 km: commission 12 (Anya 4% launch) + 20 - 25 = +₹7
        assertEquals(700L, ProfitModel.profitPaise(order(fee = 2000, distanceKm = 2.0), null))
        // 4 km: 12 + 30 - 33 = +₹9
        assertEquals(900L, ProfitModel.profitPaise(order(fee = 3000, distanceKm = 4.0), null))
        // 5 km: 12 + 30 - 41 = +₹1
        assertEquals(100L, ProfitModel.profitPaise(order(fee = 3000, distanceKm = 5.0), null))
        // 8 km: 12 + 45 - 65 = -₹8
        assertEquals(-800L, ProfitModel.profitPaise(order(fee = 4500, distanceKm = 8.0), null))
    }

    @Test
    fun distanceFallsBackToHaversineThenFlat() {
        val shop = AdminShop(cloudId = "shop1", shopLat = 25.4089, shopLng = 71.6025)
        val near = order(distanceKm = null).copy(deliveryLat = 25.4189, deliveryLng = 71.6025)
        val d = ProfitModel.distanceKm(near, shop)
        assertTrue(d != null && d in 1.0..1.25) // ~1.11 km for 0.01° latitude
        assertEquals(2500L, ProfitModel.riderPayPaise(near, shop))
        // No coords anywhere -> flat base.
        assertEquals(null, ProfitModel.distanceKm(order(distanceKm = null), null))
        assertEquals(2500L, ProfitModel.riderPayPaise(order(distanceKm = null), null))
    }

    @Test
    fun zeroDistanceIsUnknownNotZeroKm() {
        // Legacy orders can carry deliveryDistanceKm = 0.0; that is NOT
        // a real distance (rider app treats it the same way).
        val shop = AdminShop(cloudId = "shop1", shopLat = 25.4089, shopLng = 71.6025)
        val legacy = order(distanceKm = 0.0).copy(deliveryLat = 25.4189, deliveryLng = 71.6025)
        val d = ProfitModel.distanceKm(legacy, shop)
        assertTrue(d != null && d in 1.0..1.25) // Haversine fallback, not 0.0
        // 0.0 with no coords anywhere -> unknown -> flat base.
        assertEquals(null, ProfitModel.distanceKm(order(distanceKm = 0.0), null))
        assertEquals(2500L, ProfitModel.riderPayPaise(order(distanceKm = 0.0), null))
    }

    @Test
    fun profitReconcilesWithRiderKamayi() {
        // Rohit's 2026-12-11 order: ₹100 item + ₹20 fee.
        // At 3.49 km rider pay = 25 + 0.49*8 = ₹28.92;
        // fayda = commission ₹4 (Anya 4% launch) + fee ₹20 − rider ₹28.92 = -₹4.92.
        val far = order(subtotal = 10000, fee = 2000, distanceKm = 3.49)
        assertEquals(400L, ProfitModel.commissionPaise(far.subtotalPaise))
        assertEquals(2892L, ProfitModel.riderPayPaise(far, null))
        assertEquals(-492L, ProfitModel.profitPaise(far, null))
        // Unknown distance -> flat ₹25 rider pay, fayda -₹1.
        val unknown = order(subtotal = 10000, fee = 2000, distanceKm = null)
        assertEquals(2500L, ProfitModel.riderPayPaise(unknown, null))
        assertEquals(-100L, ProfitModel.profitPaise(unknown, null))
        // The actual screenshot order was ~1.49 km (inside the base
        // 3 km): rider ₹25 flat, fayda -₹1 — both apps must show this.
        val near = order(subtotal = 10000, fee = 2000, distanceKm = 1.49)
        assertEquals(2500L, ProfitModel.riderPayPaise(near, null))
        assertEquals(-100L, ProfitModel.profitPaise(near, null))
    }

    @Test
    fun summaryCountsOnlyDeliveredInPeriod() {
        val now = Hisaab.startOfDayMs(1_800_000_000_000L) + 12 * 3600_000L // today noon
        val today = order(id = "a", updatedAt = now - 3600_000)
        val yesterday = order(id = "b", updatedAt = now - 30 * 3600_000L)
        val cancelled = order(
            id = "c",
            status = OrderStatus.CANCELLED.name,
            updatedAt = now - 3600_000
        )
        val active = order(
            id = "d",
            status = OrderStatus.PACKED.name,
            updatedAt = now - 3600_000
        )
        val orders = listOf(today, yesterday, cancelled, active)

        val todaySummary = Hisaab.summary(orders, emptyMap(), HisaabPeriod.TODAY, now)
        assertEquals(1, todaySummary.deliveredOrders)
        assertEquals(30000L, todaySummary.salesPaise)
        assertEquals(700L, todaySummary.profitPaise)

        val allSummary = Hisaab.summary(orders, emptyMap(), HisaabPeriod.ALL, now)
        assertEquals(2, allSummary.deliveredOrders)
        assertEquals(1400L, allSummary.profitPaise)
    }

    @Test
    fun perShopAndPerRiderAggregation() {
        val now = Hisaab.startOfDayMs(1_800_000_000_000L) + 12 * 3600_000L
        val orders = listOf(
            order(id = "a", shopId = "s1", riderId = "r1", updatedAt = now),
            order(id = "b", shopId = "s1", riderId = "r2", updatedAt = now),
            order(id = "c", shopId = "s2", riderId = "r1", subtotal = 10000, fee = 2000, updatedAt = now)
        )
        val shops = Hisaab.perShop(orders, HisaabPeriod.TODAY, now)
        assertEquals(2, shops.size)
        val s1 = shops.first { it.shopId == "s1" }
        assertEquals(2, s1.deliveredOrders)
        assertEquals(60000L, s1.salesPaise)
        assertEquals(2400L, s1.commissionPaise)
        assertEquals(57600L, s1.payableToShopPaise)

        val riders = Hisaab.perRider(orders, emptyMap(), HisaabPeriod.TODAY, now)
        val r1 = riders.first { it.riderId == "r1" }
        assertEquals(2, r1.deliveries)
        assertEquals(5000L, r1.earningsPaise) // 2 × ₹25
        assertEquals(32000L + 12000L, r1.cashCollectedPaise)
        assertEquals(44000L - 5000L, r1.cashToDepositPaise)
    }

    @Test
    fun potentialProfitFromActiveOrders() {
        val orders = listOf(
            order(id = "a", status = OrderStatus.PACKED.name),
            order(id = "b", status = OrderStatus.DELIVERED.name),
            order(id = "c", status = OrderStatus.CANCELLED.name)
        )
        assertEquals(700L, Hisaab.potentialProfitPaise(orders, emptyMap()))
    }
}
