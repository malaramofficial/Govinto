package com.example.data

/**
 * Indian mobile validation (round-3, R3-12). Pure Kotlin so it is unit
 * tested; used by both the checkout UI/ViewModel and ShopService so a dead
 * number can never reach a COD order.
 */
object PhoneValidation {
    private val INDIAN_MOBILE = Regex("^[6-9]\\d{9}$")
    private val ANY_TEN_DIGITS = Regex("^\\d{10}$")

    /** Strips spaces/dashes, a leading +91 / 91 country code, or a leading 0. */
    private fun bareDigits(raw: String): String {
        var digits = raw.filter { it.isDigit() }
        when {
            digits.length == 12 && digits.startsWith("91") -> digits = digits.substring(2)
            digits.length == 11 && digits.startsWith("0") -> digits = digits.substring(1)
        }
        return digits
    }

    /**
     * Normalises user input to a bare 10-digit number: strips spaces/dashes,
     * a leading +91 / 91 country code, or a leading 0 trunk prefix.
     * Returns null when what remains is not a valid Indian mobile.
     */
    fun normalize(raw: String): String? =
        bareDigits(raw).takeIf { INDIAN_MOBILE.matches(it) }

    fun isValid(raw: String): Boolean = normalize(raw) != null

    /**
     * Reviewer/demo checkout only: any 10 digits (the 6-9 start rule is
     * dropped, because a store reviewer may not have an Indian mobile).
     * Still exactly 10 digits — firestore.rules requires that for orders.
     * Real customers on real shops always go through [normalize].
     */
    fun normalizeRelaxed(raw: String): String? =
        bareDigits(raw).takeIf { ANY_TEN_DIGITS.matches(it) }

    fun isValidRelaxed(raw: String): Boolean = normalizeRelaxed(raw) != null
}
