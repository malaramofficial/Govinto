package com.example

import com.example.data.Shop
import com.example.data.ShopProduct
import com.example.data.foldSearchText
import com.example.data.searchMatchScore
import com.example.data.searchProducts
import com.example.data.searchSuggestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item search: Hindi, Roman and wrong-spelling queries must all find items. */
class ProductSearchTest {

    private val shop = Shop(shopId = "s1", name = "Shivam Kirana", isOpen = true, productCount = 5)
    private val closedShop = Shop(shopId = "s2", name = "Band Dukaan", isOpen = false, productCount = 5)
    private val products = listOf(
        ShopProduct(productId = "p1", shopId = "s1", nameEn = "Mobile Charger", nameHi = "मोबाइल चार्जर", pricePaise = 29900, stock = 10),
        ShopProduct(productId = "p2", shopId = "s1", nameEn = "Rice 5 kg", nameHi = "चावल 5 किलो", pricePaise = 32000, stock = 10),
        ShopProduct(productId = "p3", shopId = "s1", nameEn = "Tea Leaves", nameHi = "चाय पत्ती", pricePaise = 14000, stock = 10),
        ShopProduct(productId = "p4", shopId = "s1", nameEn = "Sugar", nameHi = "चीनी", pricePaise = 4500, stock = 10),
        ShopProduct(productId = "p5", shopId = "s2", nameEn = "Charger Cable", nameHi = "चार्जर केबल", pricePaise = 14900, stock = 10)
    )
    private val shopsById = mapOf("s1" to shop, "s2" to closedShop)

    @Test
    fun hindiFirstLetterFindsAllChaItems() {
        val hits = searchProducts("च", products, shopsById)
        val ids = hits.map { it.product.productId }
        assertTrue(ids.containsAll(listOf("p1", "p2", "p3", "p4")))
    }

    @Test
    fun romanPrefixFindsCharger() {
        val hits = searchProducts("cha", products, shopsById)
        assertTrue(hits.any { it.product.productId == "p1" })
    }

    @Test
    fun englishWordFindsItem() {
        val hits = searchProducts("charger", products, shopsById)
        assertEquals("p1", hits.first().product.productId)
    }

    @Test
    fun romanHindiFindsRiceAndSugar() {
        assertTrue(searchProducts("chawal", products, shopsById).any { it.product.productId == "p2" })
        assertTrue(searchProducts("chini", products, shopsById).any { it.product.productId == "p4" })
    }

    @Test
    fun wrongSpellingStillMatches() {
        assertTrue(searchMatchScore("chargr", "Mobile Charger", "मोबाइल चार्जर") >= 0)
        assertTrue(searchMatchScore("chawl", "Rice", "चावल") >= 0)
    }

    @Test
    fun closedShopItemsAreHidden() {
        val hits = searchProducts("charger", products, shopsById)
        assertTrue(hits.none { it.shop.shopId == "s2" })
    }

    @Test
    fun suggestionsAreDistinctAndInHindi() {
        val suggestions = searchSuggestions("च", products, shopsById, hindi = true)
        assertTrue(suggestions.isNotEmpty())
        assertEquals(suggestions.size, suggestions.distinct().size)
        assertTrue(suggestions.any { it.contains("चार्जर") })
    }

    @Test
    fun foldingMergesSpellingVariants() {
        assertEquals(foldSearchText("चावल"), foldSearchText("chawal"))
        assertEquals(foldSearchText("चीनी"), foldSearchText("chini"))
    }
}
