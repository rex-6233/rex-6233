package app.allinus.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter fun fromAccountKind(value: AccountKind) = value.name
    @TypeConverter fun toAccountKind(value: String) = AccountKind.valueOf(value)
    @TypeConverter fun fromTxType(value: TxType) = value.name
    @TypeConverter fun toTxType(value: String) = TxType.valueOf(value)
    @TypeConverter fun fromCaptureStatus(value: CaptureStatus) = value.name
    @TypeConverter fun toCaptureStatus(value: String) = CaptureStatus.valueOf(value)
    @TypeConverter fun fromPayCycle(value: PayCycle) = value.name
    @TypeConverter fun toPayCycle(value: String) = PayCycle.valueOf(value)
}

@Database(
    entities = [
        AccountEntity::class,
        EmployerEntity::class,
        ShiftEntity::class,
        EventEntity::class,
        PayslipEntity::class,
        TxEntity::class,
        InstallmentEntity::class,
        CaptureEntity::class,
        SourceToggleEntity::class,
        MetaEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "allinus.db",
                ).build().also { instance = it }
            }
    }
}
