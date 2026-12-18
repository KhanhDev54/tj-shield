package app.pwhs.blockads.data.callblock

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class CallRuleAction { BLOCK, ALLOW }

@Entity(
    tableName = "call_rules",
    indices = [Index(value = ["pattern", "action"], unique = true)],
)
data class CallRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Canonical form from [CallRulePattern.parse]. */
    val pattern: String,
    val type: CallRuleType,
    val action: CallRuleAction,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun toPattern(): CallRulePattern = CallRulePattern(pattern, type)
}
