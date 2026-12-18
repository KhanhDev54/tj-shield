package app.pwhs.blockads.data.callblock

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeCallBlockDao : CallBlockDao {

    val rulesState = MutableStateFlow<List<CallRule>>(emptyList())
    val callsState = MutableStateFlow<List<BlockedCall>>(emptyList())
    private var nextId = 1L

    override fun observeRules(): Flow<List<CallRule>> = rulesState.map { list -> list.sortedByDescending { it.createdAt } }

    override suspend fun getRules(): List<CallRule> = rulesState.value

    override suspend fun insertRule(rule: CallRule): Long {
        if (rulesState.value.any { it.pattern == rule.pattern && it.action == rule.action }) return -1
        val saved = rule.copy(id = nextId++)
        rulesState.value = rulesState.value + saved
        return saved.id
    }

    override suspend fun deleteRule(id: Long) {
        rulesState.value = rulesState.value.filterNot { it.id == id }
    }

    override fun observeBlockedCalls(limit: Int): Flow<List<BlockedCall>> =
        callsState.map { list -> list.sortedByDescending { it.timestamp }.take(limit) }

    override suspend fun insertBlockedCall(call: BlockedCall) {
        callsState.value = callsState.value + call.copy(id = nextId++)
    }

    override suspend fun trimBlockedCalls(keep: Int) {
        callsState.value = callsState.value.sortedByDescending { it.timestamp }.take(keep)
    }

    override suspend fun clearBlockedCalls() {
        callsState.value = emptyList()
    }
}
