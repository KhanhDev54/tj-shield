package app.pwhs.blockads.data.callblock

import org.junit.Assert.assertEquals
import org.junit.Test

class CallBlockDeciderTest {

    private fun rule(input: String, action: CallRuleAction): CallRule {
        val parsed = CallRulePattern.parse(input).getOrThrow()
        return CallRule(pattern = parsed.pattern, type = parsed.type, action = action)
    }

    private val rules = listOf(
        rule("024*", CallRuleAction.BLOCK),
        rule("0909xxxxxx", CallRuleAction.BLOCK),
        rule("02412345678", CallRuleAction.ALLOW),
    )

    private fun decide(number: String, isContact: Boolean = false, blockUnknown: Boolean = false) =
        CallBlockDecider.decide(number, isContact, rules, blockUnknown)

    @Test
    fun `matching block rule blocks and names the rule`() {
        assertEquals(CallBlockDecision.Block(CallBlockReason.RULE, "024*"), decide("02499998888"))
        assertEquals(CallBlockDecision.Block(CallBlockReason.RULE, "0909xxxxxx"), decide("0909123456"))
    }

    @Test
    fun `contacts always pass, even with a matching rule or unknown blocking`() {
        assertEquals(CallBlockDecision.Allow, decide("02499998888", isContact = true, blockUnknown = true))
    }

    @Test
    fun `allow rule wins over a block rule`() {
        assertEquals(CallBlockDecision.Allow, decide("02412345678", blockUnknown = true))
    }

    @Test
    fun `unmatched numbers pass unless unknown numbers are blocked`() {
        assertEquals(CallBlockDecision.Allow, decide("0981234567"))
        assertEquals(CallBlockDecision.Block(CallBlockReason.UNKNOWN_NUMBER), decide("0981234567", blockUnknown = true))
    }

    @Test
    fun `hidden numbers are blocked only with unknown blocking`() {
        assertEquals(CallBlockDecision.Allow, decide(""))
        assertEquals(CallBlockDecision.Block(CallBlockReason.HIDDEN_NUMBER), decide("", blockUnknown = true))
    }
}
