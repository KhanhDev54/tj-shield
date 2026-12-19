package app.pwhs.blockads.data.callblock

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneNumberNormalizerTest {

    @Test
    fun `vietnamese country code becomes a leading zero`() {
        assertEquals("02412345678", PhoneNumberNormalizer.normalize("+84 24 1234 5678"))
        assertEquals("0909123456", PhoneNumberNormalizer.normalize("+84909123456"))
        assertEquals("0909123456", PhoneNumberNormalizer.normalize("0084909123456"))
        assertEquals("0909123456", PhoneNumberNormalizer.normalize("84909123456"))
    }

    @Test
    fun `national numbers keep their form without separators`() {
        assertEquals("0909123456", PhoneNumberNormalizer.normalize("0909-123-456"))
        assertEquals("02412345678", PhoneNumberNormalizer.normalize("(024) 1234.5678"))
    }

    @Test
    fun `other countries keep a plus`() {
        assertEquals("+12025550123", PhoneNumberNormalizer.normalize("+1 202 555 0123"))
        assertEquals("+12025550123", PhoneNumberNormalizer.normalize("0012025550123"))
    }

    @Test
    fun `short codes are left alone`() {
        assertEquals("1900", PhoneNumberNormalizer.normalize("1900"))
        assertEquals("8400", PhoneNumberNormalizer.normalize("8400"))
    }

    @Test
    fun `missing or digitless numbers become empty`() {
        assertEquals("", PhoneNumberNormalizer.normalize(null))
        assertEquals("", PhoneNumberNormalizer.normalize("   "))
        assertEquals("", PhoneNumberNormalizer.normalize("Unknown"))
    }
}
