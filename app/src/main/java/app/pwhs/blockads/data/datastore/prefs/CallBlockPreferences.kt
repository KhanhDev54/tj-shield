package app.pwhs.blockads.data.datastore.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Call blocking switches. The rules and the blocked-call log live in the call block database. */
class CallBlockPreferences(private val dataStore: DataStore<Preferences>) {

    companion object {
        val KEY_CALL_BLOCK_ENABLED = booleanPreferencesKey("call_block_enabled")
        val KEY_CALL_BLOCK_UNKNOWN = booleanPreferencesKey("call_block_unknown_numbers")

        fun reset(prefs: MutablePreferences) {
            prefs.remove(KEY_CALL_BLOCK_ENABLED)
            prefs.remove(KEY_CALL_BLOCK_UNKNOWN)
        }
    }

    val enabled: Flow<Boolean> = dataStore.data.map { it[KEY_CALL_BLOCK_ENABLED] ?: true }

    val blockUnknownNumbers: Flow<Boolean> = dataStore.data.map { it[KEY_CALL_BLOCK_UNKNOWN] ?: false }

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_CALL_BLOCK_ENABLED] = enabled }
    }

    suspend fun setBlockUnknownNumbers(block: Boolean) {
        dataStore.edit { it[KEY_CALL_BLOCK_UNKNOWN] = block }
    }

    suspend fun isEnabledSnapshot(): Boolean = enabled.first()

    suspend fun blockUnknownNumbersSnapshot(): Boolean = blockUnknownNumbers.first()
}
