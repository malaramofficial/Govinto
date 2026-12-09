package com.example.vendor.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** Prices are stored as paise (minor units) so decimal prices such as Rs 99.50 stay exact. */
object PriceFormat {
    private val indianGrouping: NumberFormat = NumberFormat.getIntegerInstance(Locale("en", "IN"))

    /** 75000 paise -> "₹750"; 9950 paise -> "₹99.50". */
    fun formatPaise(paise: Long): String {
        val rupees = paise / 100
        val remainder = (paise % 100).toInt()
        val grouped = indianGrouping.format(rupees)
        return if (remainder == 0) "₹$grouped" else "₹$grouped.${remainder.toString().padStart(2, '0')}"
    }

    /** Parses user input such as "750" or "99.50" into paise. Returns null when invalid. */
    fun parseRupeesToPaise(input: String): Long? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val value = runCatching { BigDecimal(trimmed) }.getOrNull() ?: return null
        if (value.scale() > 2 || value <= BigDecimal.ZERO) return null
        if (value > BigDecimal("10000000")) return null // Rs 1 crore cap, avoids absurd prices
        return value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /** Accepts legacy Firestore values: Long paise, Double rupees, or a String price. */
    fun legacyToPaise(value: Any?): Long {
        return when (value) {
            is Long -> value
            is Double -> (value * 100).toLong()
            is String -> parseRupeesToPaise(value) ?: 0L
            else -> 0L
        }
    }
}
