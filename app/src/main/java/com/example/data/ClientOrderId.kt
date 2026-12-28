package com.example.data

import java.util.UUID

/**
 * Duplicate-order rok (idempotency): ek checkout koshish ki ek hi
 * client order ID hoti hai. Net atakne par customer dobara "order"
 * dabaye to WAHI ID phir jaati hai — Firestore me us ID ka order pehle
 * se hai to dusra order banta hi nahi (ShopService transaction me
 * pehle check hota hai). Cart, dukaan ya mobile badal jaye to ye nayi
 * koshish hai, nayi ID banti hai. Safal order ke baad ID saaf ho jati
 * hai taaki agla asal order nayi ID se bane.
 *
 * Pure Kotlin hai taaki unit test ho sake; asal ID UUID hai (Firestore
 * document ID ke roop me surakshit).
 */
class ClientOrderIdHolder(
    private val newId: () -> String = { UUID.randomUUID().toString() }
) {
    private var pendingId: String? = null
    private var pendingFingerprint: String? = null

    /** Is checkout ke liye ID — wahi cart dobara aaye to wahi ID. */
    fun idFor(fingerprint: String): String {
        val existing = pendingId
        if (existing != null && pendingFingerprint == fingerprint) return existing
        val fresh = newId()
        pendingId = fresh
        pendingFingerprint = fingerprint
        return fresh
    }

    /** Order pakka ho gaya — agli koshish nayi ID se hogi. */
    fun clear() {
        pendingId = null
        pendingFingerprint = null
    }

    companion object {
        /**
         * Checkout ki pehchan: dukaan + saaman (id:qty, kram se pare) +
         * mobile. Inme se kuch badla to nayi koshish, nayi ID.
         */
        fun fingerprint(cart: Cart, customerPhone: String): String {
            val items = cart.items
                .sortedBy { it.product.productId }
                .joinToString(",") { "${it.product.productId}:${it.qty}" }
            return "${cart.shopId}|$items|$customerPhone"
        }
    }
}
