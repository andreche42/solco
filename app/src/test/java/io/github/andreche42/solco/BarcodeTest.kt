package io.github.andreche42.solco

import io.github.andreche42.solco.data.Barcode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarcodeTest {
    @Test fun acceptsGoodCodes() {
        assertEquals("5099902987613", Barcode.clean("5099902987613"))
        assertEquals("602537154234", Barcode.clean("6 02537 15423 4"))
    }

    @Test fun refusesMisreads() {
        assertNull(Barcode.clean("5099902987614"))
        assertNull(Barcode.clean("12345"))
        assertNull(Barcode.clean("https://example.com"))
    }

    @Test fun americanCodesAreLookedUpBothWays() {
        assertEquals(listOf("602537154234", "0602537154234"), Barcode.variants("602537154234"))
        assertEquals(listOf("0602537154234", "602537154234"), Barcode.variants("0602537154234"))
        assertEquals(listOf("5099902987613"), Barcode.variants("5099902987613"))
    }
}
