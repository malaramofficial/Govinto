package com.example

import com.example.data.DeliveryLocation
import com.example.data.Shop
import com.example.data.isShopVisibleOnHome
import com.example.data.nearestShopAreaName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Store-review fix: Home shows only open, approved shops with products. */
class ShopVisibilityTest {

    private fun shop(
        isOpen: Boolean = true,
        isApproved: Boolean = true,
        productCount: Int = 5,
        isDemoShop: Boolean = false
    ): Shop = Shop(
        shopId = "s1", name = "Shop", isOpen = isOpen,
        isApproved = isApproved, productCount = productCount, isDemoShop = isDemoShop
    )

    @Test
    fun openShopWithProductsIsVisible() {
        assertTrue(isShopVisibleOnHome(shop()))
    }

    @Test
    fun closedShopIsHidden() {
        assertFalse(isShopVisibleOnHome(shop(isOpen = false)))
    }

    @Test
    fun emptyOrTestShopIsHidden() {
        assertFalse(isShopVisibleOnHome(shop(productCount = 0)))
    }

    @Test
    fun explicitlyUnapprovedShopIsHidden() {
        assertFalse(isShopVisibleOnHome(shop(isApproved = false)))
    }

    @Test
    fun failedProductCountKeepsShopVisible() {
        // productCount -1 = count fetch failed; do not hide a real shop.
        assertTrue(isShopVisibleOnHome(shop(productCount = -1)))
    }

    @Test
    fun demoShopAlwaysVisible() {
        // PhonePe reviewer fix: demo shop Home par hamesha dikhegi, chahe
        // isOpen/isApproved/productCount Firestore me drift ho jaye —
        // warna reviewer ko sirf out-of-range asli dukaanen dikhti hain.
        // (Products 0 hue to order phir bhi nahi hoga; stock console
        // checklist se pakka karna hai, PHONEPE-REVIEWER-SETUP.md.)
        assertTrue(isShopVisibleOnHome(shop(isDemoShop = true, productCount = 0)))
        assertTrue(isShopVisibleOnHome(shop(isDemoShop = true, isOpen = false)))
        assertTrue(isShopVisibleOnHome(shop(isDemoShop = true, isApproved = false)))
        assertTrue(isShopVisibleOnHome(shop(isDemoShop = true, productCount = 15)))
    }

    // ---- Home top-bar area name: nearest registered shop within 8 km ----

    private fun locatedShop(
        area: String, lat: Double, lng: Double,
        address: String = "", isDemoShop: Boolean = false, isApproved: Boolean = true
    ): Shop = Shop(
        shopId = area, name = area, area = area, address = address,
        shopLat = lat, shopLng = lng, isDemoShop = isDemoShop, isApproved = isApproved
    )

    @Test
    fun nearestShopAreaWinsOverFartherShop() {
        // Customer at (26.0, 72.0); बूढ़ानाडा shop ~1 km away, नोखरा ~12 km.
        val shops = listOf(
            locatedShop("नोखरा", 26.108, 72.0),
            locatedShop("बूढ़ानाडा", 26.009, 72.0)
        )
        assertEquals("बूढ़ानाडा", nearestShopAreaName(shops, DeliveryLocation(26.0, 72.0)))
    }

    @Test
    fun noShopWithin8KmGivesBlank() {
        val shops = listOf(locatedShop("नोखरा", 26.108, 72.0))
        assertEquals("", nearestShopAreaName(shops, DeliveryLocation(26.0, 72.0)))
    }

    @Test
    fun demoAndUnapprovedShopsNeverNameTheArea() {
        val shops = listOf(
            locatedShop("Demo", 26.001, 72.0, isDemoShop = true),
            locatedShop("Test", 26.002, 72.0, isApproved = false),
            locatedShop("बूढ़ानाडा", 26.009, 72.0)
        )
        assertEquals("बूढ़ानाडा", nearestShopAreaName(shops, DeliveryLocation(26.0, 72.0)))
    }

    @Test
    fun blankAreaFallsBackToAddressFirstPartAndNoLocationIsBlank() {
        val shops = listOf(locatedShop("", 26.009, 72.0, address = "budanada, naiband"))
        assertEquals("budanada", nearestShopAreaName(shops, DeliveryLocation(26.0, 72.0)))
        assertEquals("", nearestShopAreaName(shops, null))
    }
}
