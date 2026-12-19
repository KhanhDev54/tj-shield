package app.pwhs.blockads.ui.callblock

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pwhs.blockads.data.callblock.CallBlockRepository
import app.pwhs.blockads.data.callblock.CallRule
import app.pwhs.blockads.data.callblock.CallRuleAction
import app.pwhs.blockads.data.callblock.CallRuleError
import app.pwhs.blockads.data.callblock.InvalidCallRuleException
import app.pwhs.blockads.data.datastore.prefs.CallBlockPreferences
import app.pwhs.blockads.service.callblock.CallScreeningRole
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CallBlockViewModel(
    private val repository: CallBlockRepository,
    private val prefs: CallBlockPreferences,
    application: Application,
    private val role: CallScreeningRole = CallScreeningRole(application),
) : AndroidViewModel(application) {

    private data class SystemState(val isSupported: Boolean, val hasRole: Boolean, val hasContacts: Boolean)

    private val systemState = MutableStateFlow(readSystemState())

    private val _effects = Channel<CallBlockEffect>(Channel.BUFFERED)
    val effects: Flow<CallBlockEffect> = _effects.receiveAsFlow()

    val uiState: StateFlow<CallBlockUiState> = combine(
        systemState,
        prefs.enabled,
        prefs.blockUnknownNumbers,
        repository.rules,
        repository.blockedCalls,
    ) { system, enabled, blockUnknown, rules, blocked ->
        val allowRules = rules.filter { it.action == CallRuleAction.ALLOW }
        CallBlockUiState(
            isSupported = system.isSupported,
            hasRole = system.hasRole,
            hasContactsPermission = system.hasContacts,
            enabled = enabled,
            blockUnknownNumbers = blockUnknown,
            blockRules = rules.filter { it.action == CallRuleAction.BLOCK },
            allowRules = allowRules,
            blockedCalls = blocked,
            allowedNumbers = allowedNumbers(allowRules, blocked.map { it.number }),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CallBlockUiState())

    fun processIntent(intent: CallBlockIntent) {
        when (intent) {
            CallBlockIntent.RefreshSystemState -> systemState.value = readSystemState()
            is CallBlockIntent.SetEnabled -> viewModelScope.launch { prefs.setEnabled(intent.enabled) }
            is CallBlockIntent.SetBlockUnknownNumbers ->
                viewModelScope.launch { prefs.setBlockUnknownNumbers(intent.block) }
            is CallBlockIntent.AddRule -> addRule(intent.input, intent.action)
            is CallBlockIntent.DeleteRule -> viewModelScope.launch { repository.deleteRule(intent.id) }
            is CallBlockIntent.AlwaysAllow -> alwaysAllow(intent.number)
            CallBlockIntent.ClearBlockedCalls -> viewModelScope.launch { repository.clearBlockedCalls() }
        }
    }

    private fun addRule(input: String, action: CallRuleAction) {
        viewModelScope.launch {
            repository.addRule(input, action)
                .onSuccess { _effects.send(CallBlockEffect.RuleAdded(it.pattern, it.type)) }
                .onFailure { _effects.send(CallBlockEffect.RuleRejected(errorOf(it))) }
        }
    }

    private fun alwaysAllow(number: String) {
        viewModelScope.launch {
            repository.alwaysAllow(number)
                .onSuccess { _effects.send(CallBlockEffect.NumberAllowed(it.pattern)) }
                .onFailure { _effects.send(CallBlockEffect.RuleRejected(errorOf(it))) }
        }
    }

    private fun readSystemState() = SystemState(
        isSupported = role.isSupported,
        hasRole = role.isHeld(),
        hasContacts = role.hasContactsPermission(),
    )

    companion object {
        fun errorOf(throwable: Throwable): CallRuleError =
            (throwable as? InvalidCallRuleException)?.error ?: CallRuleError.INVALID_CHARACTERS

        fun allowedNumbers(allowRules: List<CallRule>, numbers: List<String>): Set<String> =
            numbers.filter { number ->
                number.isNotEmpty() && allowRules.any { it.toPattern().matches(number) }
            }.toSet()
    }
}
