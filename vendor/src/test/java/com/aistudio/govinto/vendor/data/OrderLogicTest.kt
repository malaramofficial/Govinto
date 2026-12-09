package com.aistudio.govinto.vendor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderLogicTest {

    private fun item(nameEn: String, pricePaise: Long, quantity: Int) =
        OrderItem(nameEn = nameEn, pricePaise = pricePaise, quantity = quantity)

    @Test
    fun orderTotal_sumsItems() {
        val items = listOf(
            item("Rice", 5000, 2), // ₹50 x 2 = ₹100
            item("Oil", 9950, 1) // ₹99.50 x 1
        )
        assertEquals(19950L, OrderLogic.orderTotal(items))
    }

    @Test
    fun orderTotal_emptyIsZero() {
        assertEquals(0L, OrderLogic.orderTotal(emptyList()))
    }

    @Test
    fun transitions_followTheFlow() {
        assertTrue(OrderLogic.canTransition(OrderStatus.PLACED, OrderStatus.ACCEPTED))
        assertTrue(OrderLogic.canTransition(OrderStatus.ACCEPTED, OrderStatus.PACKED))
        assertTrue(OrderLogic.canTransition(OrderStatus.PACKED, OrderStatus.OUT_FOR_DELIVERY))
        assertTrue(OrderLogic.canTransition(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED))
    }

    @Test
    fun transitions_rejectSkipsAndBackwards() {
        assertFalse(OrderLogic.canTransition(OrderStatus.PLACED, OrderStatus.DELIVERED))
        assertFalse(OrderLogic.canTransition(OrderStatus.PLACED, OrderStatus.PACKED))
        assertFalse(OrderLogic.canTransition(OrderStatus.ACCEPTED, OrderStatus.PLACED))
        assertFalse(OrderLogic.canTransition(OrderStatus.PACKED, OrderStatus.ACCEPTED))
        assertFalse(OrderLogic.canTransition(OrderStatus.DELIVERED, OrderStatus.CANCELLED))
        assertFalse(OrderLogic.canTransition(OrderStatus.CANCELLED, OrderStatus.PLACED))
    }

    @Test
    fun transitions_allowCancelBeforeDelivery() {
        assertTrue(OrderLogic.canTransition(OrderStatus.PLACED, OrderStatus.CANCELLED))
        assertTrue(OrderLogic.canTransition(OrderStatus.ACCEPTED, OrderStatus.CANCELLED))
        assertTrue(OrderLogic.canTransition(OrderStatus.PACKED, OrderStatus.CANCELLED))
        assertFalse(OrderLogic.canTransition(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.CANCELLED))
    }

    @Test
    fun generateOtp_isFourDigits() {
        repeat(20) {
            val otp = OrderLogic.generateOtp()
            assertEquals(4, otp.length)
            assertTrue(otp.all { it.isDigit() })
        }
    }

    @Test
    fun whatsAppLink_containsPhoneAndMessage() {
        val link = OrderLogic.whatsAppLink("98765 43210", "Hello order")
        assertTrue(link.startsWith("https://wa.me/9876543210?text="))
        assertTrue(link.contains("Hello"))
    }

    @Test
    fun orderSummary_containsItemsAndTotal_butNoOtp() {
        val order = VendorOrder(
            customerName = "Ramesh",
            itemsJson = OrderItemsJson.encode(listOf(item("Rice", 5000, 2))),
            totalPaise = 10000,
            pickupOtp = "1234",
            deliveryOtp = "5678"
        )
        val text = OrderLogic.orderSummaryMessage(order, Shop(nameEn = "Sharma Store"), "en")
        assertTrue(text.contains("Rice"))
        assertTrue(text.contains("₹100"))
        assertTrue(text.contains("Ramesh"))
        assertFalse(text.contains("1234"))
        assertFalse(text.contains("5678"))
    }

    @Test
    fun orderSummary_hindiUsesHindiNames() {
        val order = VendorOrder(
            customerName = "रमेश",
            itemsJson = OrderItemsJson.encode(
                listOf(OrderItem(nameEn = "Rice", nameHi = "चावल", pricePaise = 5000, quantity = 1))
            ),
            totalPaise = 5000
        )
        val text = OrderLogic.orderSummaryMessage(order, Shop(nameEn = "Sharma Store", nameHi = "शर्मा स्टोर"), "hi")
        assertTrue(text.contains("चावल"))
        assertTrue(text.contains("शर्मा स्टोर"))
        assertTrue(text.contains("₹50"))
    }
}
