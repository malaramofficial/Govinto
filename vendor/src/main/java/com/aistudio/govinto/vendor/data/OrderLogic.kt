package com.aistudio.govinto.vendor.data

/**
 * Order status flow (ONE canonical contract, shared with the customer and
 * rider apps, UPPERCASE):
 * PLACED -> ACCEPTED -> PACKED -> OUT_FOR_DELIVERY -> DELIVERED.
 * Cancel is allowed ONLY from PLACED / ACCEPTED — a PACKED order can
 * never be cancelled (Rohit's decision, 2026-12-11: "Packed order cancel
 * NAHI hoga"). The customer app's OrderStatus must stay identical.
 *
 * UNKNOWN is a vendor-only display state for a status string this build
 * does not recognise (future/legacy value): it is non-actionable and is
 * never written to Firestore.
 */
enum class OrderStatus {
    PLACED, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED, UNKNOWN
}

object OrderLogic {
    private val allowed: Map<OrderStatus, Set<OrderStatus>> = mapOf(
        OrderStatus.PLACED to setOf(OrderStatus.ACCEPTED, OrderStatus.CANCELLED),
        OrderStatus.ACCEPTED to setOf(OrderStatus.PACKED, OrderStatus.CANCELLED),
        // PACKED -> CANCELLED is deliberately absent (see class comment).
        OrderStatus.PACKED to emptySet(), // OUT_FOR_DELIVERY rider karta hai (pickup OTP dalke)
        OrderStatus.OUT_FOR_DELIVERY to setOf(OrderStatus.DELIVERED),
        OrderStatus.DELIVERED to emptySet(),
        OrderStatus.CANCELLED to emptySet(),
        OrderStatus.UNKNOWN to emptySet()
    )

    fun canTransition(from: OrderStatus, to: OrderStatus): Boolean =
        allowed[from]?.contains(to) == true


    fun orderTotal(items: List<OrderItem>): Long = items.sumOf { it.totalPaise }

    /**
     * CR-2 restock aggregation: total quantity to put back per productId
     * when an order is cancelled. Items without a productId (legacy
     * orders) cannot be restocked automatically and are skipped; the
     * same product appearing twice is summed. Pure — unit-tested.
     */
    fun restockQuantities(items: List<OrderItem>): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        for (item in items) {
            val productId = item.productId.trim()
            if (productId.isEmpty() || item.quantity <= 0) continue
            result[productId] = (result[productId] ?: 0) + item.quantity * (if (item.weightGrams > 0) item.weightGrams / 250 else 1)
        }
        return result
    }

    // NOTE: OTPs are generated ONLY by the customer app at order
    // placement (single OTP owner). The vendor app never generates or
    // overwrites pickup/delivery OTPs — accept/pack only move status.

    /** wa.me link for the shopkeeper to share an order summary on WhatsApp. */
    fun whatsAppLink(phoneDigits: String, message: String): String {
        val digits = phoneDigits.filter { it.isDigit() }
        val encoded = java.net.URLEncoder.encode(message, "UTF-8")
        return "https://wa.me/$digits?text=$encoded"
    }

    /**
     * Order summary text for WhatsApp, with the fee split so the item
     * sum, delivery fee and total agree. OTPs are deliberately NOT
     * included — the pickup OTP verifies the rider in person and the
     * delivery OTP verifies the customer in person; forwarding them
     * would defeat that.
     */
    fun orderSummaryMessage(order: VendorOrder, shop: Shop?, lang: String): String {
        val hi = lang == "hi"
        val shopName = if (hi) {
            shop?.nameHi?.takeIf { it.isNotBlank() } ?: shop?.nameEn.orEmpty()
        } else {
            shop?.nameEn?.takeIf { it.isNotBlank() } ?: shop?.nameHi.orEmpty()
        }
        val sb = StringBuilder()
        if (hi) {
            sb.append("नमस्ते ${order.customerName}, आपकी ऑर्डर $shopName से:\n")
        } else {
            sb.append("Hello ${order.customerName}, your order from $shopName:\n")
        }
        for (item in order.items) {
            val name = if (hi) {
                item.nameHi.takeIf { it.isNotBlank() } ?: item.nameEn
            } else {
                item.nameEn.takeIf { it.isNotBlank() } ?: item.nameHi
            }
            sb.append("• $name x ${item.quantity} — ${PriceFormat.formatPaise(item.totalPaise)}\n")
        }
        val subtotal = if (order.subtotalPaise > 0) order.subtotalPaise else orderTotal(order.items)
        if (order.deliveryFeePaise > 0 || subtotal != order.totalPaise) {
            sb.append(if (hi) "सामान: " else "Items: ")
            sb.append(PriceFormat.formatPaise(subtotal)).append('\n')
            sb.append(if (hi) "डिलीवरी फीस: " else "Delivery fee: ")
            sb.append(PriceFormat.formatPaise(order.deliveryFeePaise)).append('\n')
        }
        sb.append(if (hi) "कुल: " else "Total: ")
        sb.append(PriceFormat.formatPaise(order.totalPaise))
        return sb.toString()
    }
}

/**
 * Shop category + field validation, shared by the UI and the service
 * layer. Category values are the customer app's canonical shop-filter
 * chips (ShopModels.SHOP_CATEGORIES minus "All") — the stored value
 * must match a chip exactly or the shop can never be filtered to.
 */
object ShopLogic {
    val CATEGORIES: List<String> = listOf(
        "Grocery", "Vegetables", "General Store", "Pharmacy",
        "Bakery", "Electronics", "Other"
    )

    /**
     * Normalises a stored/legacy category to a canonical chip value.
     * Mirrors the customer app's canonicalCategory(), including the
     * live "eloctronic" typo. Unknown values become "Other" so the
     * shop still appears under a chip instead of none.
     */
    fun canonicalCategory(raw: String): String = when (raw.trim().lowercase()) {
        "eloctronic", "electronic", "electronics" -> "Electronics"
        "grocery", "kirana" -> "Grocery"
        "vegetables", "vegetable", "sabzi" -> "Vegetables"
        "general store" -> "General Store"
        "pharmacy", "medical", "dawai" -> "Pharmacy"
        "bakery" -> "Bakery"
        "other" -> "Other"
        else -> "Other"
    }

    /** Launch aadha commission hata diya (Rohit 2026-12-18) — poori dar. */
    const val COMMISSION_LAUNCH_HALF: Boolean = false

    /** Category ke hisaab se commission percent, poori dar:
     *  Kirana 7, Sabzi 8, General Store 8, Dawakhana 10, Bakery 10,
     *  Electronics 8, Anya 8. */
    fun commissionPercent(category: String): Double {
        val base = when (canonicalCategory(category)) {
            "Grocery" -> 7.0
            "Vegetables" -> 8.0
            "General Store" -> 8.0
            "Pharmacy" -> 10.0
            "Bakery" -> 10.0
            "Electronics" -> 8.0
            else -> 8.0
        }
        return if (COMMISSION_LAUNCH_HALF) base / 2 else base
    }

    /** Dar dikhane ke liye saaf text, jaise "7%" ya "10%". */
    fun commissionPercentLabel(category: String): String {
        val pct = commissionPercent(category)
        return if (pct % 1.0 == 0.0) "${pct.toLong()}%" else "$pct%"
    }

    /** Asli dar (launch offer se pehle) dikhane ke liye. */
    fun commissionBasePercentLabel(category: String): String {
        val base = commissionPercent(category) * if (COMMISSION_LAUNCH_HALF) 2 else 1
        return if (base % 1.0 == 0.0) "${base.toLong()}%" else "$base%"
    }

    /**
     * Normalises an Indian mobile number to its 10-digit form, or null
     * when invalid. Accepts an optional +91 / 91 / 0 prefix and spaces
     * or dashes; the 10 digits must start with 6-9.
     */
    fun normalizeIndianMobile(raw: String): String? {
        var digits = raw.filter { it.isDigit() }
        if (digits.length == 12 && digits.startsWith("91")) digits = digits.drop(2)
        if (digits.length == 11 && digits.startsWith("0")) digits = digits.drop(1)
        return if (digits.length == 10 && digits[0] in '6'..'9') digits else null
    }

    /**
     * Partial Firestore update for the open/closed toggle. ONLY isOpen +
     * updatedAt: a full-form saveShop() here would re-validate the whole
     * profile (a legacy shop with an empty phone could never toggle) and
     * could overwrite fields with stale form state. A partial update()
     * preserves ownerUid/fcmToken/etc., which the deployed rules require
     * (request.resource.data.ownerUid must stay == uid).
     */
    fun shopOpenUpdate(isOpen: Boolean, nowMillis: Long): Map<String, Any> =
        mapOf("isOpen" to isOpen, "updatedAt" to nowMillis)
}
