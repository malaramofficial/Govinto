package com.example

import com.example.data.PriceFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Real unit tests for listing prices (stored as paise, see PriceFormat). */
class PriceFormatTest {
    @Test
    fun formatsWholeRupees() {
        assertEquals("₹750", PriceFormat.formatPaise(75_000))
    }

    @Test
    fun formatsPaise() {
        assertEquals("₹99.50", PriceFormat.formatPaise(9_950))
    }

    @Test
    fun formatsZero() {
        assertEquals("₹0", PriceFormat.formatPaise(0))
    }

    @Test
    fun parsesWholeRupees() {
        assertEquals(75_000L, PriceFormat.parseRupeesToPaise("750"))
    }

    @Test
    fun parsesDecimalRupees() {
        assertEquals(9_950L, PriceFormat.parseRupeesToPaise("99.50"))
    }

    @Test
    fun rejectsInvalidPrices() {
        assertNull(PriceFormat.parseRupeesToPaise(""))
        assertNull(PriceFormat.parseRupeesToPaise("0"))
        assertNull(PriceFormat.parseRupeesToPaise("-10"))
        assertNull(PriceFormat.parseRupeesToPaise("99.505"))
        assertNull(PriceFormat.parseRupeesToPaise("abc"))
    }

    @Test
    fun legacyStringPriceConvertsToPaise() {
        assertEquals(75_000L, PriceFormat.legacyToPaise("750"))
        assertEquals(9_950L, PriceFormat.legacyToPaise("99.50"))
    }
}
