package app.pwhs.blockads.data.callblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallRulePatternTest {

    private fun parse(input: String) = CallRulePattern.parse(input).getOrThrow()

    private fun errorOf(input: String): CallRuleError =
        (CallRulePattern.parse(input).exceptionOrNull() as InvalidCallRuleException).error

    @Test
    fun `single trailing star is a prefix`() {
        val rule = parse("024*")
        assertEquals(CallRulePattern("024*", CallRuleType.PREFIX), rule)
        assertTrue(rule.matches("02412345678"))
        assertTrue(rule.matches("0241"))
        assertFalse(rule.matches("02812345678"))
    }

    @Test
    fun `plus 84 prefix is the same rule as the national one`() {
        assertEquals(parse("024*"), parse("+8424*"))
        assertEquals(parse("024*"), parse("008424*"))
        assertEquals(parse("0909*"), parse("+84 909*"))
    }

    @Test
    fun `prefix written with the bare country code is not rewritten`() {
        assertEquals("8424*", parse("8424*").pattern)
    }

    @Test
    fun `x and several stars each match one digit`() {
        val rule = parse("0909xxx***")
        assertEquals(CallRulePattern("0909xxxxxx", CallRuleType.PATTERN), rule)
        assertEquals(rule, parse("0909******"))
        assertEquals(rule, parse("0909???xxx"))
        assertTrue(rule.matches("0909123456"))
        assertFalse(rule.matches("09091234567"))
        assertFalse(rule.matches("090912345"))
        assertFalse(rule.matches("0908123456"))
    }

    @Test
    fun `wildcard in the middle is a pattern`() {
        val rule = parse("0909x23456")
        assertEquals(CallRuleType.PATTERN, rule.type)
        assertTrue(rule.matches("0909123456"))
        assertFalse(rule.matches("0909124456"))
    }

    @Test
    fun `plus 84 pattern keeps its length after normalizing`() {
        val rule = parse("+84909xxxxxx")
        assertEquals("0909xxxxxx", rule.pattern)
        assertTrue(rule.matches(PhoneNumberNormalizer.normalize("+84909123456")))
    }

    @Test
    fun `full number is exact and ignores separators`() {
        val rule = parse("+84 909 123 456")
        assertEquals(CallRulePattern("0909123456", CallRuleType.EXACT), rule)
        assertTrue(rule.matches("0909123456"))
        assertFalse(rule.matches("09091234567"))
    }

    @Test
    fun `rules need at least three fixed leading digits`() {
        assertEquals(CallRuleError.TOO_FEW_FIXED_DIGITS, errorOf("0*"))
        assertEquals(CallRuleError.TOO_FEW_FIXED_DIGITS, errorOf("09*"))
        assertEquals(CallRuleError.TOO_FEW_FIXED_DIGITS, errorOf("*"))
        assertEquals(CallRuleError.TOO_FEW_FIXED_DIGITS, errorOf("xxx123"))
        assertEquals(CallRuleError.TOO_FEW_FIXED_DIGITS, errorOf("+1*"))
        assertTrue(CallRulePattern.parse("090*").isSuccess)
    }

    @Test
    fun `+84 counts as a fixed zero`() {
        assertEquals(CallRuleError.TOO_FEW_FIXED_DIGITS, errorOf("+849*"))
        assertTrue(CallRulePattern.parse("+8490*").isSuccess)
    }

    @Test
    fun `bad input is rejected`() {
        assertEquals(CallRuleError.EMPTY, errorOf("  "))
        assertEquals(CallRuleError.EMPTY, errorOf("+"))
        assertEquals(CallRuleError.INVALID_CHARACTERS, errorOf("0909abc"))
        assertEquals(CallRuleError.INVALID_CHARACTERS, errorOf("09+09"))
    }

    @Test
    fun `nothing matches an empty number`() {
        assertFalse(parse("024*").matches(""))
        assertFalse(parse("0909xxxxxx").matches(""))
    }
}
