package app.pwhs.blockads.data.callblock

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CallBlockDao {
    @Query("SELECT * FROM call_rules ORDER BY createdAt DESC")
    fun observeRules(): Flow<List<CallRule>>

    @Query("SELECT * FROM call_rules")
    suspend fun getRules(): List<CallRule>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRule(rule: CallRule): Long

    @Query("DELETE FROM call_rules WHERE id = :id")
    suspend fun deleteRule(id: Long)

    @Query("SELECT * FROM blocked_calls ORDER BY timestamp DESC LIMIT :limit")
    fun observeBlockedCalls(limit: Int): Flow<List<BlockedCall>>

    @Insert
    suspend fun insertBlockedCall(call: BlockedCall)

    @Query("DELETE FROM blocked_calls WHERE id NOT IN (SELECT id FROM blocked_calls ORDER BY timestamp DESC LIMIT :keep)")
    suspend fun trimBlockedCalls(keep: Int)

    @Query("DELETE FROM blocked_calls")
    suspend fun clearBlockedCalls()
}
