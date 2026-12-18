package app.pwhs.blockads.data.callblock

enum class CallBlockReason {
    /** A block rule matched. */
    RULE,

    /** "Block unknown numbers" is on and the number is not in the contacts. */
    UNKNOWN_NUMBER,

    /** "Block unknown numbers" is on and the caller hid the number. */
    HIDDEN_NUMBER,
}

sealed interface CallBlockDecision {
    data object Allow : CallBlockDecision
    data class Block(val reason: CallBlockReason, val matchedPattern: String = "") : CallBlockDecision
}

/**
 * Pure decision for one incoming call. Contacts always pass, then allow
 * rules, then block rules, then the "unknown numbers" switch.
 */
object CallBlockDecider {

    fun decide(
        normalizedNumber: String,
        isContact: Boolean,
        rules: List<CallRule>,
        blockUnknownNumbers: Boolean,
    ): CallBlockDecision {
        if (normalizedNumber.isEmpty()) {
            return if (blockUnknownNumbers) CallBlockDecision.Block(CallBlockReason.HIDDEN_NUMBER) else CallBlockDecision.Allow
        }
        if (isContact) return CallBlockDecision.Allow
        if (rules.any { it.action == CallRuleAction.ALLOW && it.toPattern().matches(normalizedNumber) }) {
            return CallBlockDecision.Allow
        }
        val blockRule = rules.firstOrNull { it.action == CallRuleAction.BLOCK && it.toPattern().matches(normalizedNumber) }
        if (blockRule != null) return CallBlockDecision.Block(CallBlockReason.RULE, blockRule.pattern)
        return if (blockUnknownNumbers) CallBlockDecision.Block(CallBlockReason.UNKNOWN_NUMBER) else CallBlockDecision.Allow
    }
}
