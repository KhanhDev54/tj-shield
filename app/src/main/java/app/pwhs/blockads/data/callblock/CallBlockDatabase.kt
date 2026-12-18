package app.pwhs.blockads.data.callblock

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

/** Kept apart from [app.pwhs.blockads.data.AppDatabase] so call blocking needs no migration of the DNS data. */
@Database(entities = [CallRule::class, BlockedCall::class], version = 1, exportSchema = false)
@TypeConverters(CallBlockConverters::class)
abstract class CallBlockDatabase : RoomDatabase() {

    abstract fun callBlockDao(): CallBlockDao

    companion object {
        @Volatile
        private var INSTANCE: CallBlockDatabase? = null

        fun getInstance(context: Context): CallBlockDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CallBlockDatabase::class.java,
                    "call_block_database",
                ).build().also { INSTANCE = it }
            }
    }
}

class CallBlockConverters {
    @TypeConverter fun fromType(value: CallRuleType): String = value.name
    @TypeConverter fun toType(value: String): CallRuleType = CallRuleType.valueOf(value)
    @TypeConverter fun fromAction(value: CallRuleAction): String = value.name
    @TypeConverter fun toAction(value: String): CallRuleAction = CallRuleAction.valueOf(value)
    @TypeConverter fun fromReason(value: CallBlockReason): String = value.name
    @TypeConverter fun toReason(value: String): CallBlockReason = CallBlockReason.valueOf(value)
}
