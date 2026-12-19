package app.pwhs.blockads.data.callblock

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_calls", indices = [Index(value = ["timestamp"])])
data class BlockedCall(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Normalized number, empty for a hidden caller. */
    val number: String,
    val reason: CallBlockReason,
    /** The block rule that matched, when [reason] is [CallBlockReason.RULE]. */
    val matchedPattern: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)
