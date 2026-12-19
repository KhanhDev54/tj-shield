package app.pwhs.blockads.data.callblock

import app.pwhs.blockads.data.datastore.prefs.CallBlockPreferences
import kotlinx.coroutines.flow.Flow

class CallBlockRepository(
    private val dao: CallBlockDao,
    private val prefs: CallBlockPreferences,
) {

    val rules: Flow<List<CallRule>> = dao.observeRules()

    val blockedCalls: Flow<List<BlockedCall>> = dao.observeBlockedCalls(LOG_SHOWN)

    /** Parses [input] and saves it; an identical existing rule counts as success. */
    suspend fun addRule(input: String, action: CallRuleAction): Result<CallRulePattern> =
        CallRulePattern.parse(input).onSuccess { parsed ->
            dao.insertRule(CallRule(pattern = parsed.pattern, type = parsed.type, action = action))
        }

    suspend fun deleteRule(id: Long) = dao.deleteRule(id)

    /** Lets one number through even when a block rule or "unknown numbers" would stop it. */
    suspend fun alwaysAllow(normalizedNumber: String): Result<CallRulePattern> =
        addRule(normalizedNumber, CallRuleAction.ALLOW)

    suspend fun clearBlockedCalls() = dao.clearBlockedCalls()

    /** Null when call blocking is switched off. */
    suspend fun decide(normalizedNumber: String, isContact: Boolean): CallBlockDecision? {
        if (!prefs.isEnabledSnapshot()) return null
        return CallBlockDecider.decide(
            normalizedNumber = normalizedNumber,
            isContact = isContact,
            rules = dao.getRules(),
            blockUnknownNumbers = prefs.blockUnknownNumbersSnapshot(),
        )
    }

    suspend fun recordBlocked(normalizedNumber: String, decision: CallBlockDecision.Block) {
        dao.insertBlockedCall(
            BlockedCall(
                number = normalizedNumber,
                reason = decision.reason,
                matchedPattern = decision.matchedPattern,
            )
        )
        dao.trimBlockedCalls(LOG_KEPT)
    }

    companion object {
        const val LOG_SHOWN = 200
        const val LOG_KEPT = 500
    }
}
