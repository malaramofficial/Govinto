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
 * Delivery rate list (Rohit 2026-12-18): slabs 30/40/60, chhota order
 * +Rs 10, minimum nahi, Rs 499+ aadhi, Rs 699+ 5 km andar muft.
 * Saath me 8 km radius cap, cart qty cap aur mobile validation.
 */
class Round3CustomerTest {

    // ---- Delivery slabs: 0-3 km Rs30, 3-5 km Rs40, 5-8 km Rs60 ----

    @Test
    fun feeSlabBoundaries() {
        val subtotal = 20_000L // Rs 200
        assertEquals(3_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 0.0))
        assertEquals(3_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 3.0))
        assertEquals(4_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 3.01))
        assertEquals(4_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 5.0))
        assertEquals(6_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 5.01))
        assertEquals(6_000L, DeliveryPolicy.deliveryFeePaise(subtotal, 8.0))
    }

    @Test
    fun smallOrderCharge() {
        // Rs 99 se chhota: +Rs 10. Rs 20 ka order bhi hoga (minimum nahi).
        assertEquals(1_000L, DeliveryPolicy.smallOrderFeePaise(2_000L))
        assertEquals(1_000L, DeliveryPolicy.smallOrderFeePaise(9_899L))
        assertEquals(0L, DeliveryPolicy.smallOrderFeePaise(9_900L))
        assertEquals(0L, DeliveryPolicy.smallOrderFeePaise(0L))
        assertEquals(4_000L, DeliveryPolicy.deliveryFeePaise(2_000L, 2.0)) // 30+10
        assertEquals(7_000L, DeliveryPolicy.deliveryFeePaise(2_000L, 7.0)) // 60+10
    }

    @Test
    fun halfAndFreeDeliveryBoundaries() {
        // Rs 499+: aadhi (15/20/30). Rs 699+: 5 km andar muft, 5-8 km Rs 30.
        assertEquals(1_500L, DeliveryPolicy.deliveryFeePaise(49_900L, 2.0))
        assertEquals(2_000L, DeliveryPolicy.deliveryFeePaise(49_900L, 4.0))
        assertEquals(3_000L, DeliveryPolicy.deliveryFeePaise(49_900L, 7.0))
        assertEquals(4_000L, DeliveryPolicy.deliveryFeePaise(49_899L, 4.0))
        assertEquals(0L, DeliveryPolicy.deliveryFeePaise(69_900L, 5.0))
        assertEquals(0L, DeliveryPolicy.deliveryFeePaise(69_900L, 2.0))
        assertEquals(3_000L, DeliveryPolicy.deliveryFeePaise(69_900L, 5.01))
        assertEquals(3_000L, DeliveryPolicy.deliveryFeePaise(100_000L, 8.0))
        assertEquals(2_000L, DeliveryPolicy.deliveryFeePaise(69_899L, 4.0))
    }

    @Test
    fun noMinimumOrder() {
        assertEquals(0L, DeliveryPolicy.minimumOrderPaise(0.0))
        assertEquals(0L, DeliveryPolicy.minimumOrderPaise(8.0))
        assertEquals(0L, DeliveryPolicy.minimumOrderPaise(null))
    }

    @Test
    fun commissionFullRateNoLaunchHalf() {
        assertEquals(7.0, DeliveryPolicy.vendorCommissionPercent("Grocery"), 0.0)
        assertEquals(8.0, DeliveryPolicy.vendorCommissionPercent("Vegetables"), 0.0)
        assertEquals(10.0, DeliveryPolicy.vendorCommissionPercent("Pharmacy"), 0.0)
        assertEquals(10.0, DeliveryPolicy.vendorCommissionPercent("Bakery"), 0.0)
        assertEquals(8.0, DeliveryPolicy.vendorCommissionPercent("Electronics"), 0.0)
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

    @Test
    fun phoneRelaxedForReviewerAndDemoOnly() {
        // Reviewer/demo checkout: koi bhi 10 ank chalenge (6-9 niyam nahi),
        // lekin 10 ank phir bhi lazmi hain (firestore.rules).
        assertEquals("1234567890", PhoneValidation.normalizeRelaxed("1234567890"))
        assertEquals("1234567890", PhoneValidation.normalizeRelaxed("+91 12345 67890"))
        assertNull(PhoneValidation.normalizeRelaxed("123456789")) // 9 digits
        assertNull(PhoneValidation.normalizeRelaxed(""))
        assertTrue(PhoneValidation.isValidRelaxed("0000000000"))
        // Asli customer wala niyam waisa hi sakht hai.
        assertNull(PhoneValidation.normalize("1234567890"))
    }
}
