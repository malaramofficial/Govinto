package com.example.vendor.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "user_session")
data class UserSession(
    @PrimaryKey val id: Int = 0,
    val selectedLanguage: String = "", // "en" or "hi"
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val isLoggedIn: Boolean = false
)

/**
 * One shop per shopkeeper: the Firestore document id IS the owner's Firebase
 * uid, so a shopkeeper can only ever own (and edit) their own shop document.
 * See firestore.rules.
 */
@Entity(tableName = "shops", indices = [Index(value = ["cloudId"], unique = true)])
data class Shop(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val nameEn: String = "",
    val nameHi: String = "",
    val ownerName: String = "",
    val ownerUid: String = "",
    val phone: String = "",
    val area: String = "",
    val address: String = "",
    val category: String = "",
    val isOpen: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Firestore document id — equals ownerUid. */
    val cloudId: String = ""
)

/** A product sold by a shop. Firestore: shops/{shopId}/products/{productId}. */
@Entity(tableName = "shop_products", indices = [Index(value = ["cloudId"], unique = true)])
data class ShopProduct(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    /** Firestore shop document id this product belongs to. */
    val shopId: String = "",
    val nameEn: String = "",
    val nameHi: String = "",
    /** Price in paise (minor units): Rs 750 = 75000, Rs 99.50 = 9950. See PriceFormat. */
    val pricePaise: Long = 0,
    val unit: String = "",
    val stockQty: Int = 0,
    val imageUrl: String = "",
    val isAvailable: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Firestore document id. */
    val cloudId: String = ""
)

data class OrderItem(
    val nameEn: String = "",
    val nameHi: String = "",
    val pricePaise: Long = 0,
    val quantity: Int = 1,
    val unit: String = ""
) {
    val totalPaise: Long get() = pricePaise * quantity
}

/** JSON encode/decode for the order-items list cached in Room (itemsJson). */
object OrderItemsJson {
    fun encode(items: List<OrderItem>): String {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("nameEn", item.nameEn)
                    put("nameHi", item.nameHi)
                    put("pricePaise", item.pricePaise)
                    put("quantity", item.quantity)
                    put("unit", item.unit)
                }
            )
        }
        return arr.toString()
    }

    fun decode(json: String): List<OrderItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                OrderItem(
                    nameEn = o.optString("nameEn"),
                    nameHi = o.optString("nameHi"),
                    pricePaise = o.optLong("pricePaise"),
                    quantity = o.optInt("quantity", 1),
                    unit = o.optString("unit")
                )
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * An order placed from the customer app (Govinto). Firestore collection
 * "orders" — shared with the customer app. The shopkeeper never creates
 * orders, only moves them through the status flow (see OrderLogic).
 */
@Entity(tableName = "vendor_orders", indices = [Index(value = ["cloudId"], unique = true)])
data class VendorOrder(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val shopId: String = "",
    val shopNameEn: String = "",
    val shopNameHi: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    /** OrderItem list as JSON (see OrderItemsJson). */
    val itemsJson: String = "[]",
    val totalPaise: Long = 0,
    /** One of OrderStatus.name — NEW, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED. */
    val status: String = OrderStatus.NEW.name,
    /** 4-digit code generated on Accept; the rider states it at pickup. */
    val pickupOtp: String = "",
    /** 4-digit code generated on Pack; the customer states it at delivery. */
    val deliveryOtp: String = "",
    val riderName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Firestore document id. */
    val cloudId: String = ""
) {
    val items: List<OrderItem> get() = OrderItemsJson.decode(itemsJson)
    val orderStatus: OrderStatus
        get() = runCatching { OrderStatus.valueOf(status) }.getOrDefault(OrderStatus.NEW)
}
