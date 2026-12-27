package app.allinus.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class AccountKind { CASH, WALLET, BANK, OCTOPUS, CREDIT_CARD }

enum class TxType { EXPENSE, INCOME, TRANSFER, ADJUSTMENT }

enum class CaptureStatus { PENDING, POSTED, IGNORED }

enum class PayCycle { MONTHLY, ONE_OFF, OTHER }

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: AccountKind,
    val balanceCents: Long,
    val currency: String = "HKD",
    val last4: String? = null,
    val issuer: String? = null,
    val creditLimitCents: Long? = null,
    val pendingCents: Long = 0,
    val availableCreditCents: Long? = null,
    val statementDueCents: Long? = null,
    val statementDueDate: String? = null,
    val defaultRepayAccountId: Long? = null,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(tableName = "employers")
data class EmployerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val payCycle: PayCycle = PayCycle.MONTHLY,
    val salaryAccountId: Long? = null,
    val mpfEnabled: Boolean = true,
    val lastHourlyRateCents: Long = 0,
)

@Entity(tableName = "shifts")
data class ShiftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val employerId: Long,
    val date: String,
    val startHour: Int,
    val endHour: Int,
    val title: String,
    val mealPaid: Boolean,
    val hourlyRateCents: Long,
    val allowanceCents: Long = 0,
    val notes: String = "",
)

@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateTime: String,
    val title: String,
    val category: String,
    val notes: String = "",
    val yearlyRepeat: Boolean = false,
    val remind: Boolean = false,
    val linkedTxId: Long? = null,
)

@Entity(tableName = "payslips")
data class PayslipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val employerId: Long,
    val periodStart: String,
    val periodEnd: String,
    val payDate: String,
    val hours: Int,
    val hourlyIncomeCents: Long,
    val allowanceCents: Long,
    val otherIncomeCents: Long,
    val mpfEmployeeCents: Long,
    val taxCents: Long,
    val otherDeductionCents: Long,
    val netCents: Long,
    val notes: String = "",
    val postedAccountId: Long? = null,
    val postedTxId: Long? = null,
)

@Entity(tableName = "transactions")
data class TxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    val amountCents: Long,
    val currency: String = "HKD",
    val accountId: Long,
    val counterAccountId: Long? = null,
    val category: String,
    val merchant: String = "",
    val note: String = "",
    val occurredAt: Long,
    val sourcePackage: String? = null,
    val sourceKey: String? = null,
    val payslipId: Long? = null,
)

@Entity(tableName = "installments")
data class InstallmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val name: String,
    val principalCents: Long,
    val totalPeriods: Int,
    val paidPeriods: Int,
    val monthlyAmountCents: Long,
    val lastAmountCents: Long,
    val remainingCents: Long,
)

@Entity(tableName = "captures")
data class CaptureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val amountCents: Long?,
    val currency: String,
    val direction: String?,
    val suggestedAccountId: Long?,
    val status: CaptureStatus,
    val rawKey: String,
)

@Entity(tableName = "source_toggles")
data class SourceToggleEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val enabled: Boolean,
)

@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)
