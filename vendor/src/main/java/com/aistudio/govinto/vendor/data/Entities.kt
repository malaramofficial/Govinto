package com.aistudio.govinto.vendor.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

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
    val cloudId: String = "",
    /**
     * Service-area gate: GPS point where this shop was registered.
     * Null for shops registered before the gate — the customer app cannot
     * judge distance for them until a location is saved here.
     */
    val shopLat: Double? = null,
    val shopLng: Double? = null,
    /** Delivery radius in km from [shopLat]/[shopLng]. Default 8 km. */
    val deliveryRadiusKm: Double = 8.0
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

/**
 * JSON encode/decode for the order-items list cached in Room (itemsJson).
 *
 * Pure Kotlin — deliberately NOT org.json: org.json is part of the Android
 * framework, so in plain JVM unit tests its methods are stubs that throw
 * RuntimeException("Stub!"). That broke the order-summary tests (encode
 * threw at the test's encode call) and made decode silently return an
 * empty list on the JVM. This implementation behaves identically on device
 * and on the JVM; decode stays lenient (malformed JSON -> empty list).
 */
object OrderItemsJson {
    fun encode(items: List<OrderItem>): String {
        val sb = StringBuilder()
        sb.append('[')
        for ((index, item) in items.withIndex()) {
            if (index > 0) sb.append(',')
            sb.append('{')
            sb.append("\"nameEn\":").append(jsonString(item.nameEn)).append(',')
            sb.append("\"nameHi\":").append(jsonString(item.nameHi)).append(',')
            sb.append("\"pricePaise\":").append(item.pricePaise).append(',')
            sb.append("\"quantity\":").append(item.quantity).append(',')
            sb.append("\"unit\":").append(jsonString(item.unit))
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decode(json: String): List<OrderItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val parsed = JsonParser(json).parseValue()
            val arr = parsed as? List<*> ?: return emptyList()
            arr.mapNotNull { element ->
                val o = element as? Map<*, *> ?: return@mapNotNull null
                OrderItem(
                    nameEn = o["nameEn"] as? String ?: "",
                    nameHi = o["nameHi"] as? String ?: "",
                    pricePaise = (o["pricePaise"] as? Number)?.toLong() ?: 0L,
                    quantity = (o["quantity"] as? Number)?.toInt() ?: 1,
                    unit = o["unit"] as? String ?: ""
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun jsonString(value: String): String {
        val sb = StringBuilder()
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> {
                    if (ch < ' ') {
                        sb.append("\\u")
                        sb.append(HEX_DIGITS[(ch.code shr 12) and 0xF])
                        sb.append(HEX_DIGITS[(ch.code shr 8) and 0xF])
                        sb.append(HEX_DIGITS[(ch.code shr 4) and 0xF])
                        sb.append(HEX_DIGITS[ch.code and 0xF])
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private const val HEX_DIGITS = "0123456789abcdef"

    /** Minimal JSON parser: objects, arrays, strings, numbers, true/false/null. */
    private class JsonParser(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            return when (peek()) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> {
                    expect("true")
                    true
                }
                'f' -> {
                    expect("false")
                    false
                }
                'n' -> {
                    expect("null")
                    null
                }
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expectChar('{')
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expectChar(':')
                map[key] = parseValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' in object")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expectChar('[')
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' in array")
                }
            }
        }

        private fun parseString(): String {
            expectChar('"')
            val sb = StringBuilder()
            while (true) {
                if (pos >= input.length) error("Unterminated string")
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) error("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) error("Bad unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                pos += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> error("Bad escape sequence")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
        }

        private fun parseNumber(): Number {
            val start = pos
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '-' || input[pos] == '+' || input[pos] == '.' || input[pos] == 'e' || input[pos] == 'E')) pos++
            val text = input.substring(start, pos)
            return text.toLongOrNull() ?: text.toDoubleOrNull() ?: error("Bad number: $text")
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < input.length) input[pos] else '\u0000'

        private fun expect(literal: String) {
            if (!input.startsWith(literal, pos)) error("Expected '$literal'")
            pos += literal.length
        }

        private fun expectChar(ch: Char) {
            skipWhitespace()
            if (peek() != ch) error("Expected '$ch'")
            pos++
        }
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
    /** One of OrderStatus.name — PLACED, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED. */
    val status: String = OrderStatus.PLACED.name,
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
        // Legacy "NEW" (pre-CR-1 vendor builds) maps to PLACED.
        get() = runCatching { OrderStatus.valueOf(if (status == "NEW") "PLACED" else status) }
            .getOrDefault(OrderStatus.PLACED)
}
