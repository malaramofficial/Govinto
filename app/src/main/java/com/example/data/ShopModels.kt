package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.security.SecureRandom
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

/**
 * Order lifecycle, shared by the customer app and the vendor app
 * (CR-1 fix — one canonical contract, UPPERCASE):
 * PLACED -> ACCEPTED -> PACKED -> OUT_FOR_DELIVERY -> DELIVERED,
 * or PLACED / ACCEPTED -> CANCELLED.
 * The vendor app's OrderStatus must stay identical to this enum.
 */
enum class OrderStatus {
    PLACED, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED;

    /** Forward-only transitions; a customer may cancel only before packing starts. */
    fun canTransitionTo(next: OrderStatus): Boolean = when (this) {
        PLACED -> next == ACCEPTED || next == CANCELLED
        ACCEPTED -> next == PACKED || next == CANCELLED
        PACKED -> next == OUT_FOR_DELIVERY
        OUT_FOR_DELIVERY -> next == DELIVERED
        DELIVERED, CANCELLED -> false
    }

    val isTerminal: Boolean get() = this == DELIVERED || this == CANCELLED
}

val SHOP_CATEGORIES: List<String> =
    listOf("All", "Grocery", "Vegetables", "General Store", "Pharmacy", "Bakery", "Electronics", "Other")

/**
 * Normalises a shop category string for filtering/display (MJ-3 fix).
 * The live shop was stored with the typo "eloctronic"; without this the
 * Electronics chip could never match it.
 */
fun canonicalCategory(raw: String): String = when (raw.trim().lowercase()) {
    "eloctronic", "electronic", "electronics" -> "Electronics"
    "grocery" -> "Grocery"
    "vegetables", "vegetable" -> "Vegetables"
    "general store" -> "General Store"
    "pharmacy" -> "Pharmacy"
    "bakery" -> "Bakery"
    "other" -> "Other"
    else -> raw.trim()
}

/**
 * Delivery fee — see [DeliveryPolicy] for the one source of truth.
 * Slabs: 0-3 km Rs 30, 3-5 km Rs 40, 5-8 km Rs 60; Rs 99 se chhota
 * order +Rs 10; Rs 499+ delivery aadhi; Rs 699+ 5 km ke andar muft.
 * Minimum order nahi hai.
 */
const val DELIVERY_FEE_PAISE: Long = 4_000L // Rs 40 (pre-location estimate)
const val FREE_DELIVERY_ABOVE_PAISE: Long = 69_900L // Rs 699

fun deliveryFeeFor(subtotalPaise: Long, distanceKm: Double? = null): Long =
    DeliveryPolicy.deliveryFeePaise(subtotalPaise, distanceKm)

/** Max qty of one product per order — matches the firestore.rules stock-decrement cap (<=20/write). */
const val MAX_QTY_PER_PRODUCT: Int = 20

private val secureRandom = SecureRandom()

/**
 * 4-digit OTP the customer shows at pickup / delivery. The CUSTOMER app is
 * the single OTP generator (round-3 talmel): vendor/rider must never
 * regenerate these, or the customer's card goes stale.
 */
fun generateOtp(): String = (1000 + secureRandom.nextInt(9000)).toString()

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
    val nameHi: String = "",
    /** Missing isOpen in Firestore is treated as CLOSED (round-3) — never assume open. */
    val isOpen: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    /**
     * Service-area gate: GPS point where the vendor registered this shop.
     * Null for shops registered before the gate — such shops are NOT
     * orderable until the vendor app saves a location (round-3, no bypass).
     */
    val shopLat: Double? = null,
    val shopLng: Double? = null,
    /** Delivery radius in km from [shopLat]/[shopLng]. Default 8 km. */
    val deliveryRadiusKm: Double = DeliveryPolicy.SERVICE_RADIUS_KM,
    /**
     * Whether the shop has any orderable product (available, stock > 0,
     * price > 0), probed cheaply at shop sync: 1 = yes, 0 = empty/test shop
     * (hidden from Home), -1 = probe failed, shop stays visible rather than
     * vanishing on a transient error. Not an exact count — Home only needs
     * existence, and counting cost a full catalogue read per shop.
     */
    val productCount: Int = 0,
    /**
     * Demo shop (Firestore `isDemoShop=true`, set only from the console):
     * shown first on Home and orderable from any location so store
     * reviewers can test the full order flow. Clearly labelled in the UI.
     */
    val isDemoShop: Boolean = false,
    /**
     * Approval gate: hidden from Home only when Firestore explicitly says
     * `isApproved=false` (or `approved=false`). Missing field = approved,
     * because existing vendor shops carry no such flag.
     */
    val isApproved: Boolean = true,
    /** Dukaan ki photo (Firestore `photoUrl`), khali = icon dikhega. */
    val photoUrl: String = ""
)

/**
 * Home visibility (store-review fix): only shops a customer can actually
 * order from — open, not explicitly unapproved, with at least one orderable
 * product. productCount -1 means the count fetch failed; the shop stays
 * visible rather than vanishing on a transient error.
 *
 * The demo shop is ALWAYS visible (PhonePe reviewer fix): if its isOpen /
 * isApproved flag or stock ever drifts in Firestore, the reviewer must
 * still see it first instead of only out-of-range real shops. Visibility
 * alone does not fix an empty demo catalogue — it still needs products
 * with stock > 0 (see PHONEPE-REVIEWER-SETUP.md checklist).
 */
fun isShopVisibleOnHome(shop: Shop): Boolean =
    shop.isDemoShop || (shop.isOpen && shop.isApproved && shop.productCount != 0)

/**
 * Area name for the Home top bar (Rohit, 2026-12-17): the market area of
 * the NEAREST registered shop within the 8 km service radius — e.g. the
 * customer near बूढ़ानाडा sees "बूढ़ानाडा" (the area the nearest shop was
 * registered in), never a far-away town a reverse geocoder happens to
 * pick (it showed नोखरा, 12 km away). The demo shop never counts (its
 * area is "Demo"), nor do unapproved shops or shops without a GPS point.
 * Returns "" when no shop is within range — the UI then shows the plain
 * "मेरी location" instead of any possibly-wrong place name.
 */
fun nearestShopAreaName(shops: List<Shop>, location: DeliveryLocation?): String {
    val loc = location ?: return ""
    return shops.asSequence()
        .filter { !it.isDemoShop && it.isApproved }
        .mapNotNull { shop ->
            val lat = shop.shopLat ?: return@mapNotNull null
            val lng = shop.shopLng ?: return@mapNotNull null
            // Shop's own area first; else the first part of its address.
            val area = shop.area.substringBefore(',').trim()
                .ifBlank { shop.address.substringBefore(',').trim() }
            if (area.isBlank()) return@mapNotNull null
            val distanceKm = DeliveryPolicy.haversineKm(lat, lng, loc.lat, loc.lng)
            if (distanceKm > DeliveryPolicy.SERVICE_RADIUS_KM) null
            else distanceKm to area
        }
        .minByOrNull { it.first }
        ?.second
        .orEmpty()
}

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
    /**
     * MRP in paise, vendor/Firestore `mrpPaise` se. 0 = MRP set nahi —
     * UI kata MRP / % off tabhi dikhata hai jab mrpPaise > pricePaise
     * (jhootha discount kabhi nahi).
     */
    val mrpPaise: Long = 0,
    /** Asal rating (Firestore `rating`), 0 = rating nahi hai, goli nahi dikhegi. */
    val rating: Float = 0f,
    val ratingCount: Int = 0,
    /** e.g. "1 kg", "1 pc", "1 litre". */
    val unit: String = "",
    val stock: Int = 0,
    val imageUrl: String = "",
    val available: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    /**
     * "packet" (default, purane product) ya "per_kg" — kilo-bhaav.
     * per_kg par pricePaise = 1 kilo ka daam, stock = 250g ki ikai
     * (1 kg = 4), taaki rules ka 20-wala stock cap na toote.
     */
    val priceType: String = "packet"
) {
    val isPerKg: Boolean get() = priceType == "per_kg"
    /** Chune hue wazan ka daam, paise me gol karke. */
    fun priceForGrams(grams: Int): Long =
        if (!isPerKg || grams <= 0) pricePaise
        else (pricePaise * grams + 500) / 1000
}

fun weightLabel(grams: Int): String = when {
    grams <= 0 -> ""
    grams < 1000 -> "${grams}g"
    grams % 1000 == 0 -> "${grams / 1000}kg"
    else -> "${grams / 1000}.${(grams % 1000) / 100}kg"
}

/**
 * One line of an order. Stored in Firestore as a map and in Room as JSON.
 * Canonical Firestore keys (CR-3 fix — the vendor app reads exactly these):
 * productId, nameEn, nameHi, quantity, unit, pricePaise.
 * [name] and [qty] are aliases kept so the existing UI code keeps working.
 */
data class OrderItem(
    val productId: String = "",
    val nameEn: String = "",
    val nameHi: String = "",
    val quantity: Int = 0,
    val unit: String = "",
    val pricePaise: Long = 0,
    /** Kilo-bhaav order me chuna wazan (gram); 0 = packet. */
    val weightGrams: Int = 0
) {
    /** Display name: English first (Hindi shown by the UI when hi is on). */
    val name: String get() = nameEn.ifBlank { nameHi }
    val qty: Int get() = quantity
    val lineTotalPaise: Long get() = pricePaise * quantity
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
    /** Chhota-order shulk alag se (checkout jaisa breakup order card par
     *  bhi). Purane order me 0 — UI tab niyam se nikaal leta hai. */
    val smallOrderFeePaise: Long = 0,
    val totalPaise: Long = 0,
    /** "COD" only — UPI was removed (MJ-1): it collected no payment. */
    val paymentMethod: String = "COD",
    val status: String = OrderStatus.PLACED.name,
    /** Shown to the customer: share with the rider/shop at pickup. */
    val pickupOtp: String = "",
    /** Shown to the customer: share with the rider at delivery. */
    val deliveryOtp: String = "",
    /** Assigned rider's display name (written by rider accept); blank until then. */
    val riderName: String = "",
    /**
     * Assigned rider's mobile number, when the rider side writes it on the
     * order as `riderPhone`. Blank until then — the customer UI shows the
     * call button only for a real number, never a dead/fake button.
     */
    val riderPhone: String = "",
    /**
     * Epoch-ms when the rider picked the order up from the shop (pickup OTP
     * entered in the rider app), 0 = not picked up / not recorded. The
     * customer countdown (30 minutes) runs from this moment only; without
     * it the UI shows status without any time — never a guessed ETA.
     * Written by the rider/vendor side as `pickedUpAt` on the order doc.
     */
    val pickedUpAt: Long = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    val statusEnum: OrderStatus
        get() = runCatching { OrderStatus.valueOf(status) }.getOrDefault(OrderStatus.PLACED)
    val items: List<OrderItem> get() = itemsJson.toOrderItems()
}

/** The customer's cart: items from a single shop only. Pure Kotlin, unit-testable. */
data class CartItem(val product: ShopProduct, val qty: Int, val weightGrams: Int = 0) {
    /** Ek pack/chune-wazan ka daam. */
    val unitPricePaise: Long get() = product.priceForGrams(weightGrams)
    val lineTotalPaise: Long get() = unitPricePaise * qty
    /** Stock ki ikai: packet=1, kilo me 250g=1 (1kg=4). */
    val stockUnitsPerPack: Int get() = if (product.isPerKg && weightGrams > 0) weightGrams / 250 else 1
}

data class Cart(val shopId: String = "", val items: List<CartItem> = emptyList()) {
    val isEmpty: Boolean get() = items.isEmpty()
    val totalQty: Int get() = items.sumOf { it.qty }

    fun subtotalPaise(): Long = items.sumOf { it.lineTotalPaise }
    /** Distance-aware fee (see [DeliveryPolicy]); null distance = pre-location estimate. */
    fun deliveryFeePaise(distanceKm: Double? = null): Long = deliveryFeeFor(subtotalPaise(), distanceKm)
    fun totalPaise(distanceKm: Double? = null): Long = subtotalPaise() + deliveryFeePaise(distanceKm)

    /** Adds to the cart; adding from a different shop starts a fresh cart for that shop. */
    fun add(product: ShopProduct, qty: Int = 1, weightGrams: Int = 0): Cart {
        require(qty > 0) { "Quantity must be positive" }
        require(product.stock > 0) { "Product is out of stock" }
        require(product.pricePaise > 0) { "Product price is not set" }
        val grams = if (product.isPerKg) (if (weightGrams > 0) weightGrams else 500) else 0
        val unitsPerPack = if (grams > 0) grams / 250 else 1
        // Cap at stock AND at MAX_QTY_PER_PRODUCT (rules decrement cap, R3-03):
        // qty 21+ would fail the whole placeOrder transaction.
        val cap = minOf(product.stock / unitsPerPack, MAX_QTY_PER_PRODUCT)
        val cappedQty = minOf(qty, cap)
        if (shopId.isNotBlank() && shopId != product.shopId) return Cart(product.shopId, listOf(CartItem(product, cappedQty, grams)))
        val existing = items.find { it.product.productId == product.productId && it.weightGrams == grams }
        val updated = if (existing == null) {
            items + CartItem(product, cappedQty, grams)
        } else {
            val cappedTotal = minOf(existing.qty + cappedQty, cap)
            items.map { if (it.product.productId == product.productId && it.weightGrams == grams) it.copy(product = product, qty = cappedTotal) else it }
        }
        return Cart(product.shopId, updated)
    }

    fun setQty(productId: String, qty: Int, weightGrams: Int = 0): Cart {
        if (qty <= 0) return remove(productId, weightGrams)
        return copy(items = items.map {
            if (it.product.productId == productId && it.weightGrams == weightGrams) {
                val cap = if (it.product.stock > 0) minOf(it.product.stock / it.stockUnitsPerPack, MAX_QTY_PER_PRODUCT) else MAX_QTY_PER_PRODUCT
                it.copy(qty = minOf(qty, cap))
            } else it
        })
    }

    fun remove(productId: String, weightGrams: Int = 0): Cart =
        copy(items = items.filter { !(it.product.productId == productId && it.weightGrams == weightGrams) })

    fun toOrderItems(): List<OrderItem> = items.map {
        OrderItem(
            productId = it.product.productId,
            nameEn = it.product.nameEn,
            nameHi = it.product.nameHi,
            quantity = it.qty,
            unit = if (it.weightGrams > 0) weightLabel(it.weightGrams) else it.product.unit,
            pricePaise = it.unitPricePaise,
            weightGrams = it.weightGrams
        )
    }
}

fun List<OrderItem>.toItemsJson(): String {
    val array = JSONArray()
    forEach { item ->
        array.put(
            JSONObject().apply {
                put("productId", item.productId)
                put("nameEn", item.nameEn)
                put("nameHi", item.nameHi)
                put("quantity", item.quantity)
                put("unit", item.unit)
                put("pricePaise", item.pricePaise)
                put("weightGrams", item.weightGrams)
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
            // Legacy fallback: orders cached before the CR-3 fix used name/qty.
            nameEn = obj.optString("nameEn").ifBlank { obj.optString("name") },
            nameHi = obj.optString("nameHi"),
            quantity = if (obj.has("quantity")) obj.optInt("quantity") else obj.optInt("qty"),
            unit = obj.optString("unit"),
            pricePaise = obj.optLong("pricePaise"),
            weightGrams = obj.optInt("weightGrams")
        )
    }
}.getOrDefault(emptyList())
