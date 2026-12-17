package com.example

import com.example.data.Shop
import com.example.data.isShopVisibleOnHome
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
    fun demoShopStillNeedsProducts() {
        assertFalse(isShopVisibleOnHome(shop(isDemoShop = true, productCount = 0)))
        assertTrue(isShopVisibleOnHome(shop(isDemoShop = true, productCount = 15)))
    }
}
