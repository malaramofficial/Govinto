package com.example

import com.example.data.Cart
import com.example.data.CartItem
import com.example.data.OrderItem
import com.example.data.OrderStatus
import com.example.data.ShopProduct
import com.example.data.deliveryFeeFor
import com.example.data.generateOtp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for shop ordering: cart totals in paise and order status transitions. */
class ShopOrderingTest {

    private fun product(id: String, pricePaise: Long, shopId: String = "shop1"): ShopProduct =
        ShopProduct(productId = id, shopId = shopId, nameEn = "Item $id", pricePaise = pricePaise, stock = 10)

    @Test
    fun cartTotalInPaise() {
        // 2 x Rs 99.50 + 1 x Rs 250 = Rs 449 subtotal; delivery Rs 30 below Rs 499.
        val cart = Cart().add(product("p1", 9_950L), 2).add(product("p2", 25_000L), 1)
        assertEquals(44_900L, cart.subtotalPaise())
        assertEquals(3_000L, cart.deliveryFeePaise())
        assertEquals(47_900L, cart.totalPaise())
    }

    @Test
    fun freeDeliveryAtOrAbove499() {
        assertEquals(0L, deliveryFeeFor(49_900L))
        assertEquals(0L, deliveryFeeFor(60_000L))
        assertEquals(3_000L, deliveryFeeFor(49_899L))
        assertEquals(3_000L, deliveryFeeFor(0L))
    }

    @Test
    fun cartQuantityChangesAndRemoval() {
        val cart = Cart().add(product("p1", 10_000L), 1).add(product("p1", 10_000L), 2)
        assertEquals(3, cart.totalQty)
        assertEquals(30_000L, cart.subtotalPaise())
        val reduced = cart.setQty("p1", 1)
        assertEquals(1, reduced.totalQty)
        assertEquals(10_000L, reduced.subtotalPaise())
        assertTrue(reduced.setQty("p1", 0).isEmpty)
        assertTrue(cart.remove("p1").isEmpty)
    }

    @Test
    fun cartFromAnotherShopStartsFresh() {
        val cart = Cart().add(product("p1", 10_000L, "shop1"), 2)
        val switched = cart.add(product("p9", 5_000L, "shop2"), 1)
        assertEquals("shop2", switched.shopId)
        assertEquals(1, switched.items.size)
        assertEquals(5_000L, switched.subtotalPaise())
    }

    @Test
    fun cartLineTotalsBecomeOrderItems() {
        val cart = Cart().add(product("p1", 9_950L), 2)
        val items: List<OrderItem> = cart.toOrderItems()
        assertEquals(1, items.size)
        assertEquals(2, items[0].qty)
        assertEquals(19_900L, items[0].lineTotalPaise)
        assertEquals(CartItem(product("p1", 9_950L), 2).lineTotalPaise, 19_900L)
    }

    @Test
    fun orderStatusMovesForwardOnly() {
        assertTrue(OrderStatus.PLACED.canTransitionTo(OrderStatus.ACCEPTED))
        assertTrue(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.PACKED))
        assertTrue(OrderStatus.PACKED.canTransitionTo(OrderStatus.OUT_FOR_DELIVERY))
        assertTrue(OrderStatus.OUT_FOR_DELIVERY.canTransitionTo(OrderStatus.DELIVERED))
        assertFalse(OrderStatus.PLACED.canTransitionTo(OrderStatus.DELIVERED))
        assertFalse(OrderStatus.PLACED.canTransitionTo(OrderStatus.PACKED))
        assertFalse(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.PLACED))
        assertFalse(OrderStatus.DELIVERED.canTransitionTo(OrderStatus.PLACED))
        assertFalse(OrderStatus.DELIVERED.canTransitionTo(OrderStatus.CANCELLED))
    }

    @Test
    fun customerCanCancelOnlyBeforePacking() {
        assertTrue(OrderStatus.PLACED.canTransitionTo(OrderStatus.CANCELLED))
        assertTrue(OrderStatus.ACCEPTED.canTransitionTo(OrderStatus.CANCELLED))
        assertFalse(OrderStatus.PACKED.canTransitionTo(OrderStatus.CANCELLED))
        assertFalse(OrderStatus.OUT_FOR_DELIVERY.canTransitionTo(OrderStatus.CANCELLED))
        assertTrue(OrderStatus.DELIVERED.isTerminal)
        assertTrue(OrderStatus.CANCELLED.isTerminal)
        assertFalse(OrderStatus.PLACED.isTerminal)
    }

    @Test
    fun otpIsAlwaysFourDigits() {
        repeat(100) {
            val otp = generateOtp()
            assertEquals(4, otp.length)
            assertTrue(otp.all { it.isDigit() })
        }
    }
}
