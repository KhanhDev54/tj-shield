package app.pwhs.blockads.ui.callblock

import android.content.Context
import app.pwhs.blockads.R
import app.pwhs.blockads.data.callblock.CallRuleError
import app.pwhs.blockads.ui.callblock.component.ruleTypeLabel

internal object CallBlockMessages {

    fun textOf(context: Context, effect: CallBlockEffect): String = when (effect) {
        is CallBlockEffect.RuleAdded -> context.getString(
            R.string.call_block_rule_added,
            effect.pattern,
            context.getString(ruleTypeLabel(effect.type)),
        )
        is CallBlockEffect.NumberAllowed -> context.getString(R.string.call_block_number_allowed, effect.pattern)
        is CallBlockEffect.RuleRejected -> context.getString(errorText(effect.error))
    }

    private fun errorText(error: CallRuleError): Int = when (error) {
        CallRuleError.EMPTY -> R.string.call_block_error_empty
        CallRuleError.INVALID_CHARACTERS -> R.string.call_block_error_invalid
        CallRuleError.TOO_FEW_FIXED_DIGITS -> R.string.call_block_error_too_few
    }
}
