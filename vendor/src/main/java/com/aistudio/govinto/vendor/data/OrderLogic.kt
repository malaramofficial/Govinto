package com.aistudio.govinto.vendor.data

/**
 * Order status flow (CR-1 fix — ONE canonical contract, shared with the
 * customer app, UPPERCASE):
 * PLACED -> ACCEPTED -> PACKED -> OUT_FOR_DELIVERY -> DELIVERED.
 * The customer app's OrderStatus must stay identical to this enum.
 */
enum class OrderStatus {
    PLACED, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED
}

object OrderLogic {
    private val allowed: Map<OrderStatus, Set<OrderStatus>> = mapOf(
        OrderStatus.PLACED to setOf(OrderStatus.ACCEPTED, OrderStatus.CANCELLED),
        OrderStatus.ACCEPTED to setOf(OrderStatus.PACKED, OrderStatus.CANCELLED),
        OrderStatus.PACKED to setOf(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.CANCELLED),
        OrderStatus.OUT_FOR_DELIVERY to setOf(OrderStatus.DELIVERED),
        OrderStatus.DELIVERED to emptySet(),
        OrderStatus.CANCELLED to emptySet()
    )

    fun canTransition(from: OrderStatus, to: OrderStatus): Boolean =
        allowed[from]?.contains(to) == true

    fun orderTotal(items: List<OrderItem>): Long = items.sumOf { it.totalPaise }

    /** 4-digit OTP, "1000".."9999". */
    fun generateOtp(): String = (1000..9999).random().toString()

    /** wa.me link for the shopkeeper to share an order summary on WhatsApp. */
    fun whatsAppLink(phoneDigits: String, message: String): String {
        val digits = phoneDigits.filter { it.isDigit() }
        val encoded = java.net.URLEncoder.encode(message, "UTF-8")
        return "https://wa.me/$digits?text=$encoded"
    }

    /**
     * Order summary text for WhatsApp. OTPs are deliberately NOT included —
     * the pickup OTP verifies the rider in person and the delivery OTP
     * verifies the customer in person; forwarding them would defeat that.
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
        sb.append(if (hi) "कुल: " else "Total: ")
        sb.append(PriceFormat.formatPaise(order.totalPaise))
        return sb.toString()
    }
}
