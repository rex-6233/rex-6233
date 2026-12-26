package app.allinus.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM accounts WHERE archived = 0 ORDER BY sortOrder, id")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE archived = 0 ORDER BY sortOrder, id")
    suspend fun accounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun account(id: Long): AccountEntity?

    @Insert
    suspend fun insertAccount(account: AccountEntity): Long

    @Update
    suspend fun updateAccount(account: AccountEntity)

    @Query("SELECT * FROM employers ORDER BY id")
    fun observeEmployers(): Flow<List<EmployerEntity>>

    @Query("SELECT * FROM employers ORDER BY id")
    suspend fun employers(): List<EmployerEntity>

    @Insert
    suspend fun insertEmployer(employer: EmployerEntity): Long

    @Update
    suspend fun updateEmployer(employer: EmployerEntity)

    @Query("SELECT * FROM shifts ORDER BY date DESC, startHour DESC")
    fun observeShifts(): Flow<List<ShiftEntity>>

    @Query("SELECT * FROM shifts WHERE date BETWEEN :start AND :end ORDER BY date, startHour")
    suspend fun shiftsBetween(start: String, end: String): List<ShiftEntity>

    @Query("SELECT * FROM shifts WHERE date = :date ORDER BY startHour")
    suspend fun shiftsOn(date: String): List<ShiftEntity>

    @Insert
    suspend fun insertShift(shift: ShiftEntity): Long

    @Update
    suspend fun updateShift(shift: ShiftEntity)

    @Query("DELETE FROM shifts WHERE id = :id")
    suspend fun deleteShift(id: Long)

    @Query("SELECT * FROM events ORDER BY dateTime")
    fun observeEvents(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events ORDER BY dateTime")
    suspend fun events(): List<EventEntity>

    @Insert
    suspend fun insertEvent(event: EventEntity): Long

    @Update
    suspend fun updateEvent(event: EventEntity)

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteEvent(id: Long)

    @Query("SELECT * FROM payslips ORDER BY periodStart DESC")
    fun observePayslips(): Flow<List<PayslipEntity>>

    @Query("SELECT * FROM payslips ORDER BY periodStart DESC")
    suspend fun payslips(): List<PayslipEntity>

    @Insert
    suspend fun insertPayslip(payslip: PayslipEntity): Long

    @Update
    suspend fun updatePayslip(payslip: PayslipEntity)

    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC")
    fun observeTx(): Flow<List<TxEntity>>

    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC")
    suspend fun allTx(): List<TxEntity>

    @Query("SELECT * FROM transactions WHERE occurredAt BETWEEN :start AND :end ORDER BY occurredAt DESC")
    suspend fun txBetween(start: Long, end: Long): List<TxEntity>

    @Insert
    suspend fun insertTx(tx: TxEntity): Long

    @Update
    suspend fun updateTx(tx: TxEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTx(id: Long)

    @Query("SELECT * FROM transactions WHERE sourceKey = :key LIMIT 1")
    suspend fun txBySourceKey(key: String): TxEntity?

    @Query("SELECT * FROM transactions WHERE amountCents = :amount AND occurredAt BETWEEN :from AND :to")
    suspend fun txNear(amount: Long, from: Long, to: Long): List<TxEntity>

    @Query("SELECT * FROM installments ORDER BY id")
    fun observeInstallments(): Flow<List<InstallmentEntity>>

    @Query("SELECT * FROM installments")
    suspend fun installments(): List<InstallmentEntity>

    @Insert
    suspend fun insertInstallment(item: InstallmentEntity): Long

    @Update
    suspend fun updateInstallment(item: InstallmentEntity)

    @Query("SELECT * FROM captures WHERE status = 'PENDING' ORDER BY postedAt DESC")
    fun observePendingCaptures(): Flow<List<CaptureEntity>>

    @Query("SELECT * FROM captures WHERE rawKey = :key LIMIT 1")
    suspend fun captureByKey(key: String): CaptureEntity?

    @Query("SELECT * FROM captures WHERE rawKey = :key OR rawKey LIKE :key || '#%' ORDER BY id DESC LIMIT 1")
    suspend fun latestCaptureForKey(key: String): CaptureEntity?

    @Insert
    suspend fun insertCapture(capture: CaptureEntity): Long

    @Update
    suspend fun updateCapture(capture: CaptureEntity)

    @Query("SELECT * FROM source_toggles")
    fun observeSources(): Flow<List<SourceToggleEntity>>

    @Query("SELECT * FROM source_toggles")
    suspend fun sources(): List<SourceToggleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: SourceToggleEntity)

    @Query("SELECT * FROM meta WHERE key = :key")
    suspend fun meta(key: String): MetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(meta: MetaEntity)

    @Query("DELETE FROM accounts")
    suspend fun clearAccounts()

    @Query("DELETE FROM employers")
    suspend fun clearEmployers()

    @Query("DELETE FROM shifts")
    suspend fun clearShifts()

    @Query("DELETE FROM events")
    suspend fun clearEvents()

    @Query("DELETE FROM payslips")
    suspend fun clearPayslips()

    @Query("DELETE FROM transactions")
    suspend fun clearTx()

    @Query("DELETE FROM installments")
    suspend fun clearInstallments()

    @Query("DELETE FROM captures")
    suspend fun clearCaptures()

    @Query("DELETE FROM source_toggles")
    suspend fun clearSources()
}
