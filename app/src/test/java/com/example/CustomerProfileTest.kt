package com.example

import com.example.data.CustomerProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saved profile: mobile number bina profile poori nahi hoti. */
class CustomerProfileTest {

    @Test
    fun completeProfileNeedsNameMobileAndAddress() {
        assertTrue(
            CustomerProfile(
                name = "Rohit Kumar",
                phone = "9876543210",
                address = "Amaliyala, Gudamalani, Balotra"
            ).isComplete
        )
    }

    @Test
    fun withoutMobileProfileIsIncomplete() {
        assertFalse(
            CustomerProfile(
                name = "Rohit Kumar",
                phone = "",
                address = "Amaliyala, Gudamalani, Balotra"
            ).isComplete
        )
        assertFalse(
            CustomerProfile(
                name = "Rohit Kumar",
                phone = "12345",
                address = "Amaliyala, Gudamalani, Balotra"
            ).isComplete
        )
    }

    @Test
    fun countryCodeMobileIsAccepted() {
        assertTrue(
            CustomerProfile(
                name = "Rohit Kumar",
                phone = "+91 98765 43210",
                address = "Amaliyala, Gudamalani, Balotra"
            ).isComplete
        )
    }
}
