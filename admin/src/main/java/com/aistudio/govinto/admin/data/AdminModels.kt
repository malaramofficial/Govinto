package com.aistudio.govinto.admin.data

/**
 * Order status flow — ONE canonical contract, shared with the customer,
 * vendor and rider apps, UPPERCASE:
 * PLACED -> ACCEPTED -> PACKED -> OUT_FOR_DELIVERY -> DELIVERED.
 * A PACKED order can never be cancelled (Rohit, 2026-12-11) — the admin
 * cancel button follows the same rule.
 */
enum class OrderStatus {
    PLACED, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED;

    /** Hindi label used across the admin UI. */
    val labelHi: String
        get() = when (this) {
            PLACED -> "नया"
            ACCEPTED -> "स्वीकार"
            PACKED -> "पैक"
            OUT_FOR_DELIVERY -> "रास्ते में"
            DELIVERED -> "डिलीवर"
            CANCELLED -> "कैंसल"
        }

    val isActive: Boolean
        get() = this == PLACED || this == ACCEPTED ||
            this == PACKED || this == OUT_FOR_DELIVERY

    companion object {
        /** Legacy "NEW" (pre-CR-1 builds) reads as PLACED; unknown -> PLACED. */
        fun parse(raw: String): OrderStatus =
            runCatching { valueOf(if (raw == "NEW") "PLACED" else raw) }
                .getOrDefault(PLACED)
    }
}

data class OrderItem(
    val productId: String = "",
    val nameEn: String = "",
    val nameHi: String = "",
    val pricePaise: Long = 0,
    val quantity: Int = 1,
    val unit: String = ""
) {
    val totalPaise: Long get() = pricePaise * quantity
    val displayName: String get() = nameHi.ifBlank { nameEn }.ifBlank { "आइटम" }
}

/**
 * An order as the admin sees it — Firestore collection "orders", shared
 * with the other three apps. Unlike the vendor/rider models, the admin
 * model DOES carry deliveryOtp: the company owner may see both OTPs
 * (support/dispute resolution).
 */
data class AdminOrder(
    val cloudId: String = "",
    val shopId: String = "",
    val shopNameEn: String = "",
    val shopNameHi: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val items: List<OrderItem> = emptyList(),
    val subtotalPaise: Long = 0,
    val deliveryFeePaise: Long = 0,
    val totalPaise: Long = 0,
    /** e.g. "COD"; empty on legacy orders. */
    val paymentMethod: String = "",
    /** Shop->customer distance computed by the customer app; else null. */
    val deliveryDistanceKm: Double? = null,
    val deliveryLat: Double? = null,
    val deliveryLng: Double? = null,
    val status: String = OrderStatus.PLACED.name,
    val pickupOtp: String = "",
    val deliveryOtp: String = "",
    val riderId: String = "",
    val riderName: String = "",
    val riderAcceptedAt: Long = 0,
    /** CR-2 restock marker epoch-ms; 0 = not restocked (yet). */
    val stockRestoredAt: Long = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    val orderStatus: OrderStatus get() = OrderStatus.parse(status)
    val shopName: String get() = shopNameHi.ifBlank { shopNameEn }.ifBlank { "दुकान" }
    val itemCount: Int get() = items.sumOf { it.quantity }
    val isCod: Boolean get() = paymentMethod.equals("COD", ignoreCase = true)
    val hasRider: Boolean get() = riderId.isNotBlank()
}

/**
 * A shop — Firestore collection "shops", document id == owner uid.
 * shopLat/shopLng is the registered shop point (service-area gate);
 * null for shops registered before the gate.
 */
data class AdminShop(
    val cloudId: String = "",
    val ownerUid: String = "",
    val nameEn: String = "",
    val nameHi: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val area: String = "",
    val address: String = "",
    val category: String = "",
    val isOpen: Boolean = false,
    val shopLat: Double? = null,
    val shopLng: Double? = null,
    val deliveryRadiusKm: Double = 8.0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    val displayName: String get() = nameHi.ifBlank { nameEn }.ifBlank { "दुकान" }
}

/**
 * A rider — Firestore collection "riders", document id == Firebase uid.
 * "approved" is the launch gate only Rohit can flip (from this app, once
 * the admin rules are deployed; the rider app itself can never change it).
 */
data class AdminRider(
    val uid: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val approved: Boolean = false,
    val isOnline: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    val displayName: String get() = name.ifBlank { "राइडर" }
}

/** Live rider state derived from their orders (dashboard chips). */
enum class RiderLiveState(val labelHi: String) {
    ON_RIDE("राइड पर"),
    ONLINE("ऑनलाइन"),
    OFFLINE("ऑफ़लाइन"),
    PENDING("approval बाकी")
}
