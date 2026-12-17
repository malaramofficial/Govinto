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
    fun transitions_allowCancelOnlyBeforePacked() {
        // Rohit's decision (2026-12-11): packed order cancel NAHI hoga.
        assertTrue(OrderLogic.canTransition(OrderStatus.PLACED, OrderStatus.CANCELLED))
        assertTrue(OrderLogic.canTransition(OrderStatus.ACCEPTED, OrderStatus.CANCELLED))
        assertFalse(OrderLogic.canTransition(OrderStatus.PACKED, OrderStatus.CANCELLED))
        assertFalse(OrderLogic.canTransition(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.CANCELLED))
        assertFalse(OrderLogic.canTransition(OrderStatus.DELIVERED, OrderStatus.CANCELLED))
    }

    @Test
    fun transitions_unknownStatusIsNonActionable() {
        for (to in OrderStatus.values()) {
            assertFalse(OrderLogic.canTransition(OrderStatus.UNKNOWN, to))
        }
        assertEquals(OrderStatus.UNKNOWN, VendorOrder(status = "SOMETHING_NEW").orderStatus)
        assertEquals(OrderStatus.PLACED, VendorOrder(status = "NEW").orderStatus)
        assertEquals(OrderStatus.PACKED, VendorOrder(status = "PACKED").orderStatus)
    }

    @Test
    fun restockQuantities_aggregatesPerProductAndSkipsLegacy() {
        val items = listOf(
            OrderItem(productId = "p1", nameEn = "Rice", quantity = 2),
            OrderItem(productId = "p2", nameEn = "Oil", quantity = 1),
            OrderItem(productId = "p1", nameEn = "Rice", quantity = 3),
            OrderItem(productId = "", nameEn = "Legacy", quantity = 5),
            OrderItem(productId = "p3", nameEn = "Bad qty", quantity = 0)
        )
        assertEquals(mapOf("p1" to 5, "p2" to 1), OrderLogic.restockQuantities(items))
        assertTrue(OrderLogic.restockQuantities(emptyList()).isEmpty())
    }

    @Test
    fun orderItemsJson_roundTripsProductId() {
        val items = listOf(
            OrderItem(productId = "abc123", nameEn = "Rice", pricePaise = 5000, quantity = 2, unit = "kg")
        )
        val decoded = OrderItemsJson.decode(OrderItemsJson.encode(items))
        assertEquals(items, decoded)
    }

    @Test
    fun canonicalCategory_mapsLegacyAndUnknown() {
        assertEquals("Electronics", ShopLogic.canonicalCategory("eloctronic"))
        assertEquals("Electronics", ShopLogic.canonicalCategory(" ELECTRONICS "))
        assertEquals("Grocery", ShopLogic.canonicalCategory("grocery"))
        assertEquals("Vegetables", ShopLogic.canonicalCategory("vegetable"))
        assertEquals("General Store", ShopLogic.canonicalCategory("General Store"))
        assertEquals("Pharmacy", ShopLogic.canonicalCategory("pharmacy"))
        assertEquals("Bakery", ShopLogic.canonicalCategory("bakery"))
        assertEquals("Other", ShopLogic.canonicalCategory("kirana-xyz"))
        assertEquals("Other", ShopLogic.canonicalCategory(""))
        for (category in ShopLogic.CATEGORIES) {
            assertEquals(category, ShopLogic.canonicalCategory(category))
        }
    }

    @Test
    fun normalizeIndianMobile_acceptsPrefixesRejectsBad() {
        assertEquals("9876543210", ShopLogic.normalizeIndianMobile("9876543210"))
        assertEquals("9876543210", ShopLogic.normalizeIndianMobile("+91 98765 43210"))
        assertEquals("9876543210", ShopLogic.normalizeIndianMobile("09876543210"))
        assertEquals("6123456789", ShopLogic.normalizeIndianMobile("6123456789"))
        assertEquals(null, ShopLogic.normalizeIndianMobile("1234567890"))
        assertEquals(null, ShopLogic.normalizeIndianMobile("98765"))
        assertEquals(null, ShopLogic.normalizeIndianMobile(""))
        assertEquals(null, ShopLogic.normalizeIndianMobile("abcdefghij"))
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

    @Test
    fun orderSummary_showsFeeSplit() {
        val order = VendorOrder(
            customerName = "Ramesh",
            itemsJson = OrderItemsJson.encode(listOf(item("Rice", 10000, 1))),
            subtotalPaise = 10000,
            deliveryFeePaise = 2000,
            totalPaise = 12000
        )
        val text = OrderLogic.orderSummaryMessage(order, Shop(nameEn = "Sharma Store"), "en")
        assertTrue(text.contains("Items: ₹100"))
        assertTrue(text.contains("Delivery fee: ₹20"))
        assertTrue(text.contains("Total: ₹120"))
    }

    @Test
    fun handoverExtraFields_setsPickedUpAtWhenAbsent() {
        assertEquals(
            mapOf<String, Any>("pickedUpAt" to 1_700_000_000_000L),
            OrderLogic.handoverExtraFields(existingPickedUpAt = null, nowMs = 1_700_000_000_000L)
        )
        assertEquals(
            mapOf<String, Any>("pickedUpAt" to 1_700_000_000_000L),
            OrderLogic.handoverExtraFields(existingPickedUpAt = 0L, nowMs = 1_700_000_000_000L)
        )
    }

    @Test
    fun handoverExtraFields_neverOverwritesExistingPickedUpAt() {
        // Retry/double-tap must not move the customer countdown back.
        assertTrue(
            OrderLogic.handoverExtraFields(
                existingPickedUpAt = 1_699_999_000_000L,
                nowMs = 1_700_000_000_000L
            ).isEmpty()
        )
    }

    @Test
    fun shopOpenUpdate_onlyTouchesIsOpenAndUpdatedAt() {
        // The toggle must be a partial update: writing the whole form
        // (or dropping ownerUid) would fail the deployed rules and let
        // profile validation (e.g. empty legacy phone) block toggling.
        assertEquals(
            mapOf<String, Any>("isOpen" to false, "updatedAt" to 123L),
            ShopLogic.shopOpenUpdate(isOpen = false, nowMillis = 123L)
        )
        assertEquals(
            mapOf<String, Any>("isOpen" to true, "updatedAt" to 456L),
            ShopLogic.shopOpenUpdate(isOpen = true, nowMillis = 456L)
        )
    }
}
