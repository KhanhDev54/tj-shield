package app.pwhs.blockads.ui.callblock

import app.pwhs.blockads.data.callblock.BlockedCall
import app.pwhs.blockads.data.callblock.CallRule
import app.pwhs.blockads.data.callblock.CallRuleAction
import app.pwhs.blockads.data.callblock.CallRuleError
import app.pwhs.blockads.data.callblock.CallRuleType

data class CallBlockUiState(
    val isSupported: Boolean = true,
    val hasRole: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val enabled: Boolean = true,
    val blockUnknownNumbers: Boolean = false,
    val blockRules: List<CallRule> = emptyList(),
    val allowRules: List<CallRule> = emptyList(),
    val blockedCalls: List<BlockedCall> = emptyList(),
    /** Numbers that an allow rule already lets through, to hide the "allow" action in the log. */
    val allowedNumbers: Set<String> = emptySet(),
)

sealed interface CallBlockIntent {
    data object RefreshSystemState : CallBlockIntent
    data class SetEnabled(val enabled: Boolean) : CallBlockIntent
    data class SetBlockUnknownNumbers(val block: Boolean) : CallBlockIntent
    data class AddRule(val input: String, val action: CallRuleAction) : CallBlockIntent
    data class DeleteRule(val id: Long) : CallBlockIntent
    data class AlwaysAllow(val number: String) : CallBlockIntent
    data object ClearBlockedCalls : CallBlockIntent
}

sealed interface CallBlockEffect {
    data class RuleRejected(val error: CallRuleError) : CallBlockEffect
    data class RuleAdded(val pattern: String, val type: CallRuleType) : CallBlockEffect
    data class NumberAllowed(val number: String) : CallBlockEffect
}
