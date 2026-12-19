package com.example

import com.example.data.CustomerOrder
import com.example.data.OrderStatus
import com.example.ui.OrderStatusChangeDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Green order popup ke dedupe niyam: pehle load ke purane status par
 * popup nahi, ek status par sirf ek popup, asli badlav par popup.
 */
class OrderPopupTest {

    private fun order(id: String, status: OrderStatus) =
        CustomerOrder(orderId = id, status = status.name)

    @Test
    fun firstLoadOldStatusNoPopup() {
        val detector = OrderStatusChangeDetector()
        // App khulte hi purani list — kisi par popup nahi.
        assertNull(
            detector.onOrders(
                listOf(
                    order("o1", OrderStatus.ACCEPTED),
                    order("o2", OrderStatus.DELIVERED)
                )
            )
        )
    }

    @Test
    fun sameStatusAgainNoPopup() {
        val detector = OrderStatusChangeDetector()
        detector.onOrders(listOf(order("o1", OrderStatus.PLACED)))
        assertNull(detector.onOrders(listOf(order("o1", OrderStatus.PLACED))))
        // Badlav par ek popup, wahi status dobara aaye to phir nahi.
        assertEquals(
            "o1",
            detector.onOrders(listOf(order("o1", OrderStatus.ACCEPTED)))?.orderId
        )
        assertNull(detector.onOrders(listOf(order("o1", OrderStatus.ACCEPTED))))
    }

    @Test
    fun everyStatusChangePopsOnce() {
        val detector = OrderStatusChangeDetector()
        detector.seed("o1", OrderStatus.PLACED)
        for (status in listOf(
            OrderStatus.ACCEPTED,
            OrderStatus.PACKED,
            OrderStatus.OUT_FOR_DELIVERY,
            OrderStatus.DELIVERED
        )) {
            assertEquals(status, detector.onOrders(listOf(order("o1", status)))?.statusEnum)
        }
        // Cancel bhi badlav hai.
        detector.seed("o2", OrderStatus.ACCEPTED)
        assertEquals(
            OrderStatus.CANCELLED,
            detector.onOrders(listOf(order("o2", OrderStatus.CANCELLED)))?.statusEnum
        )
    }

    @Test
    fun manyChangesAtOnceOnlyLatestPops() {
        val detector = OrderStatusChangeDetector()
        detector.onOrders(
            listOf(
                order("o1", OrderStatus.PLACED),
                order("o2", OrderStatus.PLACED)
            )
        )
        val changed = detector.onOrders(
            listOf(
                order("o1", OrderStatus.ACCEPTED),
                order("o2", OrderStatus.PACKED)
            )
        )
        assertEquals("o2", changed?.orderId)
    }
}
