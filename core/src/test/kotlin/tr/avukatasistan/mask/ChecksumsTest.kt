package tr.avukatasistan.mask

import tr.avukatasistan.TestData
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChecksumsTest {
    @Test fun tckn() {
        assertTrue(Checksums.isValidTckn("12345678950"))
        assertTrue(Checksums.isValidTckn(TestData.tckn("555444333")))
        assertFalse(Checksums.isValidTckn("12345678951"))
        assertFalse(Checksums.isValidTckn("02345678950"))
        assertFalse(Checksums.isValidTckn("1234567895"))
    }

    @Test fun vkn() {
        assertTrue(Checksums.isValidVkn("9876543217"))
        assertTrue(Checksums.isValidVkn("1234567890"))
        assertFalse(Checksums.isValidVkn("9876543218"))
    }

    @Test fun iban() {
        assertTrue(Checksums.isValidIban("TR18 0006 2001 1900 0006 6723 15"))
        assertFalse(Checksums.isValidIban("TR19 0006 2001 1900 0006 6723 15"))
        assertTrue(Checksums.isValidIban("DE89 3704 0044 0532 0130 00"))
    }

    @Test fun luhn() {
        assertTrue(Checksums.isValidLuhn("4532015112830366"))
        assertFalse(Checksums.isValidLuhn("4532015112830367"))
    }
}
