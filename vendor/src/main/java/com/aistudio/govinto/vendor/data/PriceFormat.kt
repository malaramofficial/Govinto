package com.aistudio.govinto.vendor.data

import java.math.BigDecimal
import java.math.RoundingMode

/** Prices are stored as paise (minor units) so decimal prices such as Rs 99.50 stay exact. */
object PriceFormat {
    /** 75000 paise -> "₹750"; 9950 paise -> "₹99.50". */
    fun formatPaise(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val absPaise = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(paise)
        val rupees = absPaise / 100
        val remainder = (absPaise % 100).toInt()
        val grouped = indianGrouping(rupees)
        return if (remainder == 0) "₹$sign$grouped" else "₹$sign$grouped.${remainder.toString().padStart(2, '0')}"
    }

    /**
     * Indian digit grouping, done by hand so the result is identical on the
     * JVM (unit tests) and on Android: last 3 digits, then groups of 2.
     * 125000 -> "1,25,000"; 1000000 -> "10,00,000".
     * Do NOT use NumberFormat.getIntegerInstance(Locale("en", "IN")) here:
     * on the JVM it groups Western-style ("125,000"), which broke the
     * formatPaise_indianGrouping test. The customer app's PriceFormat has
     * the same latent issue, but its tests never format 6+ digit values.
     */
    private fun indianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        var remaining = digits.dropLast(3)
        val parts = mutableListOf<String>()
        while (remaining.length > 2) {
            parts.add(0, remaining.takeLast(2))
            remaining = remaining.dropLast(2)
        }
        if (remaining.isNotEmpty()) parts.add(0, remaining)
        parts.add(lastThree)
        return parts.joinToString(",")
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
