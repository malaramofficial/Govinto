package com.example

import com.example.data.Cart
import com.example.data.CartItem
import com.example.data.ClientOrderIdHolder
import com.example.data.ShopProduct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Duplicate-order rok: net atakne par wahi checkout dobara dabane se
 * wahi client order ID jani chahiye, taaki Firestore me dusra order
 * bane hi nahi. Cart/mobile badle ya order safal ho jaye to nayi ID.
 */
class ClientOrderIdTest {

    private fun product(id: String) =
        ShopProduct(productId = id, shopId = "shop1", nameEn = "Item $id", pricePaise = 10_000L, stock = 10)

    private fun holder(): ClientOrderIdHolder {
        var n = 0
        return ClientOrderIdHolder { "order-id-${++n}" }
    }

    @Test
    fun sameCheckoutRetryKeepsSameId() {
        val cart = Cart("shop1", listOf(CartItem(product("p1"), 2)))
        val fp = ClientOrderIdHolder.fingerprint(cart, "9876543210")
        val holder = holder()
        assertEquals(holder.idFor(fp), holder.idFor(fp))
    }

    @Test
    fun itemOrderInCartDoesNotChangeFingerprint() {
        val a = Cart("shop1", listOf(CartItem(product("p1"), 1), CartItem(product("p2"), 3)))
        val b = Cart("shop1", listOf(CartItem(product("p2"), 3), CartItem(product("p1"), 1)))
        assertEquals(
            ClientOrderIdHolder.fingerprint(a, "9876543210"),
            ClientOrderIdHolder.fingerprint(b, "9876543210")
        )
    }

    @Test
    fun changedCartOrPhoneGetsNewId() {
        val holder = holder()
        val cart = Cart("shop1", listOf(CartItem(product("p1"), 2)))
        val first = holder.idFor(ClientOrderIdHolder.fingerprint(cart, "9876543210"))
        val moreQty = Cart("shop1", listOf(CartItem(product("p1"), 3)))
        assertNotEquals(first, holder.idFor(ClientOrderIdHolder.fingerprint(moreQty, "9876543210")))
        assertNotEquals(first, holder.idFor(ClientOrderIdHolder.fingerprint(cart, "9123456780")))
    }

    @Test
    fun clearAfterSuccessStartsFresh() {
        val holder = holder()
        val cart = Cart("shop1", listOf(CartItem(product("p1"), 2)))
        val fp = ClientOrderIdHolder.fingerprint(cart, "9876543210")
        val first = holder.idFor(fp)
        holder.clear()
        assertNotEquals(first, holder.idFor(fp))
    }
}
