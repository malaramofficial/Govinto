package com.aistudio.govinto.vendor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PriceFormatTest {

    @Test
    fun formatPaise_wholeRupees() {
        assertEquals("₹750", PriceFormat.formatPaise(75000))
    }

    @Test
    fun formatPaise_withPaise() {
        assertEquals("₹99.50", PriceFormat.formatPaise(9950))
    }

    @Test
    fun formatPaise_indianGrouping() {
        assertEquals("₹1,25,000", PriceFormat.formatPaise(12500000))
    }

    @Test
    fun parseRupeesToPaise_valid() {
        assertEquals(75000L, PriceFormat.parseRupeesToPaise("750"))
        assertEquals(9950L, PriceFormat.parseRupeesToPaise("99.50"))
        assertEquals(5000L, PriceFormat.parseRupeesToPaise(" 50 "))
    }

    @Test
    fun parseRupeesToPaise_invalid() {
        assertNull(PriceFormat.parseRupeesToPaise(""))
        assertNull(PriceFormat.parseRupeesToPaise("abc"))
        assertNull(PriceFormat.parseRupeesToPaise("0"))
        assertNull(PriceFormat.parseRupeesToPaise("-5"))
        assertNull(PriceFormat.parseRupeesToPaise("10.999"))
    }
}
