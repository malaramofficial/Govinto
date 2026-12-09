package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shop ordering (customer app): the old pre-loved marketplace is gone from
 * the UI, but its Firestore `listings` data is untouched — old listings are
 * simply hidden from the new Home, never deleted. Shops, their catalogues
 * and customer orders live in Firestore collections `shops` (with a
 * `products` sub-collection per shop) and `orders`; Room mirrors them for
 * offline reading. Prices stay Long paise, like the old listings.
 */

/** Order lifecycle shown to the customer: placed -> accepted -> packed -> picked_up -> delivered. */
enum class OrderStatus {
    PLACED, ACCEPTED, PACKED, PICKED_UP, DELIVERED, CANCELLED;

    /** Forward-only transitions; a customer may cancel only before packing starts. */
    fun canTransitionTo(next: OrderStatus): Boolean = when (this) {
        PLACED -> next == ACCEPTED || next == CANCELLED
        ACCEPTED -> next == PACKED || next == CANCELLED
        PACKED -> next == PICKED_UP
        PICKED_UP -> next == DELIVERED
        DELIVERED, CANCELLED -> false
    }

    val isTerminal: Boolean get() = this == DELIVERED || this == CANCELLED
}

val SHOP_CATEGORIES: List<String> =
    listOf("All", "Grocery", "Vegetables", "General Store", "Pharmacy", "Bakery", "Other")

/** Flat delivery fee; free once the subtotal reaches [FREE_DELIVERY_ABOVE_PAISE]. */
const val DELIVERY_FEE_PAISE: Long = 3_000L // ₹30
const val FREE_DELIVERY_ABOVE_PAISE: Long = 49_900L // ₹499

fun deliveryFeeFor(subtotalPaise: Long): Long =
    if (subtotalPaise >= FREE_DELIVERY_ABOVE_PAISE) 0L else DELIVERY_FEE_PAISE

/** 4-digit OTP the customer shows at pickup / delivery. */
fun generateOtp(): String = (1000..9999).random().toString()

@Entity(tableName = "shops")
data class Shop(
    @PrimaryKey val shopId: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val ownerName: String = "",
    val ownerPhone: String = "",
    val area: String = "",
    val address: String = "",
    val category: String = "General Store",
    val isOpen: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "shop_products",
    indices = [Index(value = ["shopId"])]
)
data class ShopProduct(
    @PrimaryKey val productId: String = "",
    val shopId: String = "",
    val nameEn: String = "",
    val nameHi: String = "",
    /** Price in paise (minor units): Rs 99.50 = 9950. See PriceFormat. */
    val pricePaise: Long = 0,
    /** e.g. "1 kg", "1 pc", "1 litre". */
    val unit: String = "",
    val stock: Int = 0,
    val imageUrl: String = "",
    val available: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

/** One line of an order. Stored in Firestore as a map and in Room as JSON. */
data class OrderItem(
    val productId: String = "",
    val name: String = "",
    val qty: Int = 0,
    val pricePaise: Long = 0
) {
    val lineTotalPaise: Long get() = pricePaise * qty
}

@Entity(tableName = "customer_orders")
data class CustomerOrder(
    @PrimaryKey val orderId: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val customerAddress: String = "",
    /** Order items encoded as JSON (see [List.toItemsJson]). */
    val itemsJson: String = "[]",
    val subtotalPaise: Long = 0,
    val deliveryFeePaise: Long = 0,
    val totalPaise: Long = 0,
    /** "COD" or "UPI". */
    val paymentMethod: String = "COD",
    val status: String = OrderStatus.PLACED.name,
    /** Shown to the customer: share with the rider/shop at pickup. */
    val pickupOtp: String = "",
    /** Shown to the customer: share with the rider at delivery. */
    val deliveryOtp: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val statusEnum: OrderStatus
        get() = runCatching { OrderStatus.valueOf(status) }.getOrDefault(OrderStatus.PLACED)
    val items: List<OrderItem> get() = itemsJson.toOrderItems()
}

/** The customer's cart: items from a single shop only. Pure Kotlin, unit-testable. */
data class CartItem(val product: ShopProduct, val qty: Int) {
    val lineTotalPaise: Long get() = product.pricePaise * qty
}

data class Cart(val shopId: String = "", val items: List<CartItem> = emptyList()) {
    val isEmpty: Boolean get() = items.isEmpty()
    val totalQty: Int get() = items.sumOf { it.qty }

    fun subtotalPaise(): Long = items.sumOf { it.lineTotalPaise }
    fun deliveryFeePaise(): Long = deliveryFeeFor(subtotalPaise())
    fun totalPaise(): Long = subtotalPaise() + deliveryFeePaise()

    /** Adds to the cart; adding from a different shop starts a fresh cart for that shop. */
    fun add(product: ShopProduct, qty: Int = 1): Cart {
        require(qty > 0) { "Quantity must be positive" }
        if (shopId.isNotBlank() && shopId != product.shopId) return Cart(product.shopId, listOf(CartItem(product, qty)))
        val existing = items.find { it.product.productId == product.productId }
        val updated = if (existing == null) {
            items + CartItem(product, qty)
        } else {
            items.map { if (it.product.productId == product.productId) it.copy(qty = it.qty + qty) else it }
        }
        return Cart(product.shopId, updated)
    }

    fun setQty(productId: String, qty: Int): Cart {
        if (qty <= 0) return remove(productId)
        return copy(items = items.map { if (it.product.productId == productId) it.copy(qty = qty) else it })
    }

    fun remove(productId: String): Cart =
        copy(items = items.filter { it.product.productId != productId })

    fun toOrderItems(): List<OrderItem> = items.map {
        OrderItem(
            productId = it.product.productId,
            name = it.product.nameEn.ifBlank { it.product.nameHi },
            qty = it.qty,
            pricePaise = it.product.pricePaise
        )
    }
}

fun List<OrderItem>.toItemsJson(): String {
    val array = JSONArray()
    forEach { item ->
        array.put(
            JSONObject().apply {
                put("productId", item.productId)
                put("name", item.name)
                put("qty", item.qty)
                put("pricePaise", item.pricePaise)
            }
        )
    }
    return array.toString()
}

fun String.toOrderItems(): List<OrderItem> = runCatching {
    val array = JSONArray(this)
    List(array.length()) { i ->
        val obj = array.getJSONObject(i)
        OrderItem(
            productId = obj.optString("productId"),
            name = obj.optString("name"),
            qty = obj.optInt("qty"),
            pricePaise = obj.optLong("pricePaise")
        )
    }
}.getOrDefault(emptyList())
