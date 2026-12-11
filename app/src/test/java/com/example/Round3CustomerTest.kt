package com.example

import com.example.data.Cart
import com.example.data.DeliveryPolicy
import com.example.data.MAX_QTY_PER_PRODUCT
import com.example.data.PhoneValidation
import com.example.data.ShopProduct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Round-3 tests: delivery slabs/minimums/free-delivery boundaries, the
 * 8 km radius cap, cart qty cap (20, matching firestore.rules) and Indian
 * mobile validation.
 */
class Round3CustomerTest {

    // ---- Delivery fee slabs: 0-3 km Rs20, 3-5 km Rs30, 5-8 km Rs45 ----

    @Test
    fun feeSlabBoundaries() {
        val subtotal = 20_000L // Rs 200, below free-delivery threshold
        assertEquals(2_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 0.0))
        assertEquals(2_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 3.0))
        assertEquals(3_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 3.01))
        assertEquals(3_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 5.0))
        assertEquals(4_500L, DeliveryPolicy.deliveryFeePaise(subtotal, 5.01))
        assertEquals(4_500L, DeliveryPolicy.deliveryFeePaise(subtotal, 8.0))
    }

    @Test
    fun freeDeliveryBoundaries() {
        // >= Rs 499 within 5 km: free. 5-8 km: flat Rs 20. Below Rs 499: slab fee.
        assertEquals(0L, DeliveryPolicy.deliveryFeePaise(49_900L, 5.0))
        assertEquals(0L, DeliveryPolicy.deliveryFeePaise(49_900L, 2.0))
        assertEquals(2_000L, DeliveryPolicy.deliveryFeePaise(49_900L, 5.01))
        assertEquals(2_000L, DeliveryPolicy.deliveryFeePaise(60_000L, 8.0))
        assertEquals(3_000L, DeliveryPolicy.deliveryFeePaise(49_899L, 4.0))
        assertEquals(4_500L, DeliveryPolicy.deliveryFeePaise(49_899L, 6.0))
    }

    @Test
    fun minimumOrderBoundaries() {
        assertEquals(9_900L, DeliveryPolicy.minimumOrderPaise(0.0))
        assertEquals(9_900L, DeliveryPolicy.minimumOrderPaise(3.0))
        assertEquals(14_900L, DeliveryPolicy.minimumOrderPaise(3.01))
        assertEquals(14_900L, DeliveryPolicy.minimumOrderPaise(5.0))
        assertEquals(19_900L, DeliveryPolicy.minimumOrderPaise(5.01))
        assertEquals(19_900L, DeliveryPolicy.minimumOrderPaise(8.0))
    }

    @Test
    fun radiusIsCappedAt8Km() {
        assertEquals(8.0, DeliveryPolicy.effectiveRadiusKm(100.0), 0.0)
        assertEquals(8.0, DeliveryPolicy.effectiveRadiusKm(10.0), 0.0)
        assertEquals(8.0, DeliveryPolicy.effectiveRadiusKm(null), 0.0)
        assertEquals(8.0, DeliveryPolicy.effectiveRadiusKm(0.0), 0.0)
        assertEquals(8.0, DeliveryPolicy.effectiveRadiusKm(-5.0), 0.0)
        assertEquals(5.0, DeliveryPolicy.effectiveRadiusKm(5.0), 0.0)
        // A shop claiming radius 100 still cannot serve 9 km.
        val quote = DeliveryPolicy.quote(20_000L, 9.0, radiusKm = 100.0)
        assertFalse(quote.withinRange)
        assertEquals(8.0, quote.radiusKm, 0.0)
        // Unknown distance is not within range (no legacy bypass).
        assertFalse(DeliveryPolicy.quote(20_000L, null).withinRange)
        assertTrue(DeliveryPolicy.quote(20_000L, 8.0).withinRange)
    }

    @Test
    fun haversineSanity() {
        assertEquals(0.0, DeliveryPolicy.haversineKm(25.75, 71.39, 25.75, 71.39), 0.001)
        // ~1 degree of latitude is ~111 km.
        val oneDegree = DeliveryPolicy.haversineKm(25.0, 71.0, 26.0, 71.0)
        assertTrue(oneDegree in 110.0..112.0)
    }

    // ---- Cart qty cap ----

    private fun product(stock: Int, pricePaise: Long = 10_000L) =
        ShopProduct(productId = "p1", shopId = "shop1", nameEn = "Item", pricePaise = pricePaise, stock = stock)

    @Test
    fun cartCapsQtyAt20() {
        val cart = Cart().add(product(stock = 100), qty = 25)
        assertEquals(MAX_QTY_PER_PRODUCT, cart.totalQty)
        val grown = Cart().add(product(stock = 100), qty = 15).add(product(stock = 100), qty = 15)
        assertEquals(MAX_QTY_PER_PRODUCT, grown.totalQty)
        assertEquals(MAX_QTY_PER_PRODUCT, cart.setQty("p1", 30).totalQty)
    }

    @Test
    fun cartCapsQtyAtStock() {
        val cart = Cart().add(product(stock = 3), qty = 10)
        assertEquals(3, cart.totalQty)
        assertEquals(3, cart.setQty("p1", 9).totalQty)
        assertEquals(2, cart.setQty("p1", 2).totalQty)
    }

    @Test
    fun cartRejectsOutOfStockAndZeroPrice() {
        try {
            Cart().add(product(stock = 0))
            fail("out-of-stock add must throw")
        } catch (expected: IllegalArgumentException) {
        }
        try {
            Cart().add(product(stock = 5, pricePaise = 0L))
            fail("zero-price add must throw")
        } catch (expected: IllegalArgumentException) {
        }
    }

    // ---- Phone validation ----

    @Test
    fun phoneNormalization() {
        assertEquals("9876543210", PhoneValidation.normalize("9876543210"))
        assertEquals("9876543210", PhoneValidation.normalize("+91 98765 43210"))
        assertEquals("9876543210", PhoneValidation.normalize("919876543210"))
        assertEquals("9876543210", PhoneValidation.normalize("09876543210"))
        assertEquals("6123456789", PhoneValidation.normalize("6123456789"))
    }

    @Test
    fun phoneRejection() {
        assertNull(PhoneValidation.normalize("1234567890")) // starts with 1
        assertNull(PhoneValidation.normalize("0000000000"))
        assertNull(PhoneValidation.normalize("5876543210")) // starts with 5
        assertNull(PhoneValidation.normalize("987654321")) // 9 digits
        assertNull(PhoneValidation.normalize("98765432109")) // 11 digits, no 0 prefix
        assertNull(PhoneValidation.normalize(""))
        assertFalse(PhoneValidation.isValid("abcdefghij"))
        assertTrue(PhoneValidation.isValid("+919876543210"))
    }
}
