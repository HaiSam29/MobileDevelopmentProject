package com.example.mobiledevelopmentproject.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressRulesTest {

    @Test
    fun validPostcodes() {
        assertTrue(isValidBelgianPostcode("2800"))
        assertTrue(isValidBelgianPostcode("1000"))
        assertTrue(isValidBelgianPostcode("9999"))
        assertTrue(isValidBelgianPostcode(" 2000 "))
    }

    @Test
    fun invalidPostcodes() {
        assertFalse(isValidBelgianPostcode("02934"))
        assertFalse(isValidBelgianPostcode("123"))
        assertFalse(isValidBelgianPostcode("28000"))
        assertFalse(isValidBelgianPostcode("0999"))
        assertFalse(isValidBelgianPostcode("abcd"))
        assertFalse(isValidBelgianPostcode("28a0"))
        assertFalse(isValidBelgianPostcode(""))
    }

    @Test
    fun cleanStreetRemovesLeadingZeros() {
        assertEquals("Ringlaan 39", cleanStreet("Ringlaan 039"))
        assertEquals("Ringlaan 39B", cleanStreet("Ringlaan 039B"))
        assertEquals("Ringlaan 0", cleanStreet("Ringlaan 0"))
        assertEquals("Ringlaan 39", cleanStreet("  Ringlaan   39 "))
        assertEquals("Ringlaan 10", cleanStreet("Ringlaan 10"))
    }
}
