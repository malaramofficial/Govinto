package com.aistudio.govinto.admin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminLogicTest {

    private val now = Hisaab.startOfDayMs(1_800_000_000_000L) + 12 * 3600_000L

    private fun order(
        id: String,
        shopId: String = "s1",
        riderId: String = "",
        status: OrderStatus = OrderStatus.PLACED,
        total: Long = 32000,
        createdAt: Long = now - 3600_000,
        updatedAt: Long = now - 1800_000
    ) = AdminOrder(
        cloudId = id,
        shopId = shopId,
        shopNameEn = "Shop",
        totalPaise = total,
        status = status.name,
        riderId = riderId,
        riderName = if (riderId.isBlank()) "" else "Ramesh",
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    @Test
    fun todayCountsAndSales() {
        val orders = listOf(
            order("a", status = OrderStatus.DELIVERED),
            order("b", status = OrderStatus.PACKED),
            order("c", status = OrderStatus.PLACED, createdAt = now - 30 * 3600_000L)
        )
        assertEquals(2, AdminLogic.ordersCreatedToday(orders, now).size)
        assertEquals(32000L, AdminLogic.salesTodayPaise(orders, now))
        val counts = AdminLogic.statusCountsToday(orders, now)
        assertEquals(1, counts[OrderStatus.DELIVERED])
        assertEquals(1, counts[OrderStatus.PACKED])
        assertEquals(null, counts[OrderStatus.PLACED])
    }

    @Test
    fun shopsOpenFirst() {
        val shops = listOf(
            AdminShop(cloudId = "1", nameEn = "Zeta", isOpen = false),
            AdminShop(cloudId = "2", nameEn = "Beta", isOpen = true),
            AdminShop(cloudId = "3", nameEn = "Alpha", isOpen = true)
        )
        assertEquals(listOf("3", "2", "1"), AdminLogic.shopsOpenFirst(shops).map { it.cloudId })
        assertEquals(2, AdminLogic.openShops(shops).size)
    }

    @Test
    fun riderLiveStates() {
        val onRide = AdminRider(uid = "r1", name = "A", approved = true, isOnline = true)
        val online = AdminRider(uid = "r2", name = "B", approved = true, isOnline = true)
        val offline = AdminRider(uid = "r3", name = "C", approved = true, isOnline = false)
        val pending = AdminRider(uid = "r4", name = "D", approved = false, isOnline = true)
        val orders = listOf(
            order("o1", riderId = "r1", status = OrderStatus.OUT_FOR_DELIVERY),
            order("o2", riderId = "r4", status = OrderStatus.PACKED)
        )
        assertEquals(RiderLiveState.ON_RIDE, AdminLogic.riderLiveState(onRide, orders))
        assertEquals(RiderLiveState.ONLINE, AdminLogic.riderLiveState(online, orders))
        assertEquals(RiderLiveState.OFFLINE, AdminLogic.riderLiveState(offline, orders))
        // Pending wins even if holding an order.
        assertEquals(RiderLiveState.PENDING, AdminLogic.riderLiveState(pending, orders))
        assertEquals(1, AdminLogic.onRideRiderCount(listOf(onRide, online, offline, pending), orders))
        assertEquals(listOf("r4"), AdminLogic.pendingRiders(listOf(onRide, pending)).map { it.uid })
    }

    @Test
    fun adminCancelOnlyPlacedAccepted() {
        assertTrue(AdminLogic.canAdminCancel(order("a", status = OrderStatus.PLACED)))
        assertTrue(AdminLogic.canAdminCancel(order("a", status = OrderStatus.ACCEPTED)))
        assertFalse(AdminLogic.canAdminCancel(order("a", status = OrderStatus.PACKED)))
        assertFalse(AdminLogic.canAdminCancel(order("a", status = OrderStatus.OUT_FOR_DELIVERY)))
        assertFalse(AdminLogic.canAdminCancel(order("a", status = OrderStatus.DELIVERED)))
        assertFalse(AdminLogic.canAdminCancel(order("a", status = OrderStatus.CANCELLED)))
    }

    @Test
    fun restockQuantitiesAggregatePerProduct() {
        val items = listOf(
            OrderItem(productId = "p1", quantity = 2),
            OrderItem(productId = "p1", quantity = 3),
            OrderItem(productId = "p2", quantity = 1),
            OrderItem(productId = "", quantity = 5)
        )
        assertEquals(mapOf("p1" to 5, "p2" to 1), AdminLogic.restockQuantities(items))
    }

    @Test
    fun activeOrdersNewestFirst() {
        val orders = listOf(
            order("old", status = OrderStatus.PLACED, createdAt = now - 7200_000),
            order("new", status = OrderStatus.PACKED, createdAt = now - 600_000),
            order("done", status = OrderStatus.DELIVERED, createdAt = now - 300_000)
        )
        assertEquals(listOf("new", "old"), AdminLogic.activeOrders(orders).map { it.cloudId })
    }
}
