package io.github.filipbe.besave.banks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KindsOfShopsTest {
    @Test
    fun `knows what a code means`() {
        val meanings = mapOf(
            "5411" to "supermarkety i sklepy spożywcze",
            "5912" to "apteki i drogerie",
            "0742" to "weterynarze",
            "3750" to "hotele i noclegi", // One hotel chain.
            "3001" to "linie lotnicze",
        )
        assertEquals(meanings, meanings.mapValues { (code) -> kindOfShop(code) })
    }

    @Test
    fun `says nothing about a code that says nothing`() {
        for (code in listOf("5999", "0000", "", null)) assertNull(kindOfShop(code))
    }
}
