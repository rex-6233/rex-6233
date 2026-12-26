package app.allinus.data

import android.content.Context
import app.allinus.domain.InstallmentMath
import app.allinus.domain.MpfCalculator
import app.allinus.domain.NotificationParser
import app.allinus.domain.TxDirection
import app.allinus.domain.WorkMath
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class LedgerRepository(private val db: AppDatabase) {
    private val dao = db.dao()
    private val zone = ZoneId.of("Asia/Hong_Kong")

    val accounts: Flow<List<AccountEntity>> = dao.observeAccounts()
    val employers: Flow<List<EmployerEntity>> = dao.observeEmployers()
    val shifts: Flow<List<ShiftEntity>> = dao.observeShifts()
    val events: Flow<List<EventEntity>> = dao.observeEvents()
    val payslips: Flow<List<PayslipEntity>> = dao.observePayslips()
    val transactions: Flow<List<TxEntity>> = dao.observeTx()
    val installments: Flow<List<InstallmentEntity>> = dao.observeInstallments()
    val pendingCaptures: Flow<List<CaptureEntity>> = dao.observePendingCaptures()
    val sources: Flow<List<SourceToggleEntity>> = dao.observeSources()

    suspend fun ensureSeeded() {
        if (dao.meta("seeded")?.value == "1") return
        seed()
    }

    private suspend fun seed() {
        val cash = dao.insertAccount(AccountEntity(name = "現金", kind = AccountKind.CASH, balanceCents = 320_000, sortOrder = 1))
        val payme = dao.insertAccount(AccountEntity(name = "PayMe", kind = AccountKind.WALLET, balanceCents = 27_720, sortOrder = 2))
        dao.insertAccount(AccountEntity(name = "Mox", kind = AccountKind.BANK, balanceCents = 0, sortOrder = 3))
        val hsbc = dao.insertAccount(AccountEntity(name = "HSBC", kind = AccountKind.BANK, balanceCents = 500, sortOrder = 4))
        val scBank = dao.insertAccount(AccountEntity(name = "渣打", kind = AccountKind.BANK, balanceCents = 152_694, sortOrder = 5))
        dao.insertAccount(AccountEntity(name = "八達通", kind = AccountKind.OCTOPUS, balanceCents = 8_150, sortOrder = 6))
        val scCard = dao.insertAccount(
            AccountEntity(
                name = "渣打 Smart",
                kind = AccountKind.CREDIT_CARD,
                balanceCents = 721_830,
                last4 = "6024",
                issuer = "渣打銀行",
                creditLimitCents = 2_000_000,
                pendingCents = 15_873,
                availableCreditCents = 517_200,
                statementDueCents = 696_830,
                statementDueDate = "2027-01-15",
                defaultRepayAccountId = scBank,
                sortOrder = 7,
            ),
        )
        dao.insertAccount(
            AccountEntity(
                name = "恒生 MMPOWER",
                kind = AccountKind.CREDIT_CARD,
                balanceCents = 683_979,
                last4 = "9173",
                issuer = "恒生銀行",
                creditLimitCents = 1_000_000,
                pendingCents = 0,
                availableCreditCents = 316_021,
                statementDueCents = 494_946,
                statementDueDate = "2027-01-13",
                defaultRepayAccountId = scBank,
                sortOrder = 8,
            ),
        )
        dao.insertEmployer(
            EmployerEntity(
                name = "Office Finance",
                payCycle = PayCycle.MONTHLY,
                salaryAccountId = hsbc,
                mpfEnabled = true,
                lastHourlyRateCents = 0,
            ),
        )
        val visaLast = InstallmentMath.lastInstallmentCents(663_400, 36, 18_427)
        dao.insertInstallment(
            InstallmentEntity(
                accountId = scCard,
                name = "簽賬分期",
                principalCents = 663_400,
                totalPeriods = 36,
                paidPeriods = 14,
                monthlyAmountCents = 18_427,
                lastAmountCents = visaLast,
                remainingCents = InstallmentMath.remainingAmountCents(663_400, 36, 14, 18_427, visaLast),
            ),
        )
        dao.insertInstallment(
            InstallmentEntity(
                accountId = scCard,
                name = "套現分期",
                principalCents = 400_000,
                totalPeriods = 12,
                paidPeriods = 1,
                monthlyAmountCents = 37_813,
                lastAmountCents = 37_813,
                remainingCents = 11 * 37_813L,
            ),
        )
        defaultSources().forEach { dao.upsertSource(it) }
        dao.upsertMeta(MetaEntity("seeded", "1"))
        dao.upsertMeta(MetaEntity("openingDate", "2026-12-25"))
        // silence unused locals kept for readability of seed ids
        cash; payme
    }

    suspend fun saveAccount(account: AccountEntity) {
        if (account.id == 0L) dao.insertAccount(account) else dao.updateAccount(account)
    }

    suspend fun saveEmployer(employer: EmployerEntity) {
        if (employer.id == 0L) dao.insertEmployer(employer) else dao.updateEmployer(employer)
    }

    suspend fun saveShift(shift: ShiftEntity) {
        if (shift.id == 0L) dao.insertShift(shift) else dao.updateShift(shift)
        val employer = dao.employers().firstOrNull { it.id == shift.employerId } ?: return
        dao.updateEmployer(employer.copy(lastHourlyRateCents = shift.hourlyRateCents))
    }

    suspend fun deleteShift(id: Long) = dao.deleteShift(id)

    suspend fun saveEvent(event: EventEntity) {
        if (event.id == 0L) dao.insertEvent(event) else dao.updateEvent(event)
    }

    suspend fun deleteEvent(id: Long) = dao.deleteEvent(id)

    suspend fun monthExpected(employerId: Long, month: YearMonth): ExpectedPay {
        val start = month.atDay(1).toString()
        val end = month.atEndOfMonth().toString()
        val shifts = dao.shiftsBetween(start, end).filter { it.employerId == employerId }
        var hours = 0
        var income = 0L
        var allowance = 0L
        shifts.forEach { shift ->
            val paid = WorkMath.paidHours(shift.startHour, shift.endHour, shift.mealPaid)
            hours += paid
            income += WorkMath.shiftPayCents(paid, shift.hourlyRateCents)
            allowance += shift.allowanceCents
        }
        val employer = dao.employers().first { it.id == employerId }
        val relevant = income + allowance
        val mpf = if (employer.mpfEnabled) {
            MpfCalculator.employeeContributionCents(
                relevantIncomeCents = relevant,
                monthlyPaid = employer.payCycle == PayCycle.MONTHLY,
                oneOffShortJob = employer.payCycle == PayCycle.ONE_OFF,
            )
        } else {
            0L
        }
        return ExpectedPay(hours, income, allowance, relevant, mpf, relevant - mpf)
    }

    suspend fun savePayslip(payslip: PayslipEntity, postToAccount: Boolean) {
        val id = if (payslip.id == 0L) dao.insertPayslip(payslip) else {
            dao.updatePayslip(payslip)
            payslip.id
        }
        if (postToAccount && payslip.postedAccountId != null && payslip.postedTxId == null) {
            val txId = postTransaction(
                TxEntity(
                    type = TxType.INCOME,
                    amountCents = payslip.netCents,
                    accountId = payslip.postedAccountId,
                    category = "人工",
                    merchant = "人工",
                    note = "糧單實收",
                    occurredAt = LocalDate.parse(payslip.payDate).atStartOfDay(zone).toInstant().toEpochMilli(),
                    payslipId = id,
                ),
            )
            dao.updatePayslip(payslip.copy(id = id, postedTxId = txId))
        }
    }

    suspend fun postTransaction(tx: TxEntity): Long {
        val id = dao.insertTx(tx)
        applyTx(tx, reverse = false)
        return id
    }

    suspend fun deleteTransaction(id: Long) {
        val tx = dao.allTx().firstOrNull { it.id == id } ?: return
        applyTx(tx, reverse = true)
        dao.deleteTx(id)
    }

    suspend fun updateTransaction(tx: TxEntity) {
        val old = dao.allTx().firstOrNull { it.id == tx.id } ?: return
        applyTx(old, reverse = true)
        dao.updateTx(tx)
        applyTx(tx, reverse = false)
    }

    suspend fun reconcileBalance(accountId: Long, actualCents: Long, note: String) {
        val account = dao.account(accountId) ?: return
        val delta = actualCents - account.balanceCents
        if (delta == 0L) return
        postTransaction(
            TxEntity(
                type = TxType.ADJUSTMENT,
                amountCents = delta,
                accountId = accountId,
                category = "其他",
                note = note.ifBlank { "餘額校正" },
                occurredAt = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun applyTx(tx: TxEntity, reverse: Boolean) {
        val sign = if (reverse) -1 else 1
        val account = dao.account(tx.accountId) ?: return
        when (tx.type) {
            TxType.EXPENSE -> applyDelta(account, cashDelta = -tx.amountCents * sign, cardDebtDelta = tx.amountCents * sign)
            TxType.INCOME -> applyDelta(account, cashDelta = tx.amountCents * sign, cardDebtDelta = -tx.amountCents * sign)
            TxType.ADJUSTMENT -> applyDelta(account, cashDelta = tx.amountCents * sign, cardDebtDelta = tx.amountCents * sign)
            TxType.TRANSFER -> {
                applyDelta(account, cashDelta = -tx.amountCents * sign, cardDebtDelta = tx.amountCents * sign)
                tx.counterAccountId?.let { otherId ->
                    dao.account(otherId)?.let { other ->
                        applyDelta(other, cashDelta = tx.amountCents * sign, cardDebtDelta = -tx.amountCents * sign)
                    }
                }
            }
        }
    }

    private suspend fun applyDelta(account: AccountEntity, cashDelta: Long, cardDebtDelta: Long) {
        if (account.kind == AccountKind.CREDIT_CARD) {
            val newDebt = account.balanceCents + cardDebtDelta
            val available = account.availableCreditCents?.minus(cardDebtDelta)
            dao.updateAccount(account.copy(balanceCents = newDebt, availableCreditCents = available))
        } else {
            dao.updateAccount(account.copy(balanceCents = account.balanceCents + cashDelta))
        }
    }

    suspend fun handleNotification(packageName: String, title: String, text: String, postedAt: Long, rawKey: String) {
        val latest = dao.latestCaptureForKey(rawKey)
        if (latest != null && latest.title == title && latest.text == text) return
        val captureKey = if (latest == null) rawKey else "$rawKey#$postedAt#${(title + text).hashCode()}"
        dao.captureByKey(captureKey)?.let { return }
        dao.txBySourceKey(captureKey)?.let { return }
        val enabled = dao.sources().firstOrNull { it.packageName == packageName }?.enabled ?: false
        if (!enabled) return
        val parsed = NotificationParser.parse(title, text)
        val account = suggestAccount(packageName, parsed.last4)
        val duplicate = parsed.amountCents?.let { amount ->
            dao.txNear(amount, postedAt - 180_000, postedAt + 180_000).isNotEmpty()
        } ?: false
        val capture = CaptureEntity(
            packageName = packageName,
            title = title,
            text = text,
            postedAt = postedAt,
            amountCents = parsed.amountCents,
            currency = parsed.currency,
            direction = parsed.direction?.name,
            suggestedAccountId = account?.id,
            status = CaptureStatus.PENDING,
            rawKey = captureKey,
        )
        if (parsed.confident && account != null && !duplicate && parsed.currency == "HKD") {
            val posted = postParsed(capture, parsed.direction!!, account, parsed.looksLikeTransfer, parsed.looksLikeSalary, parsed.looksLikeRepayment)
            dao.insertCapture(capture.copy(status = if (posted) CaptureStatus.POSTED else CaptureStatus.PENDING))
        } else {
            dao.insertCapture(capture)
        }
    }

    suspend fun confirmCapture(capture: CaptureEntity, accountId: Long, category: String) {
        val direction = capture.direction?.let { TxDirection.valueOf(it) } ?: TxDirection.OUT
        val account = dao.account(accountId) ?: return
        postParsed(
            capture.copy(suggestedAccountId = accountId),
            direction,
            account,
            looksLikeTransfer = false,
            looksLikeSalary = category == "人工",
            looksLikeRepayment = false,
            categoryOverride = category,
        )
        dao.updateCapture(capture.copy(status = CaptureStatus.POSTED, suggestedAccountId = accountId))
    }

    suspend fun ignoreCapture(capture: CaptureEntity) {
        dao.updateCapture(capture.copy(status = CaptureStatus.IGNORED))
    }

    private suspend fun postParsed(
        capture: CaptureEntity,
        direction: TxDirection,
        account: AccountEntity,
        looksLikeTransfer: Boolean,
        looksLikeSalary: Boolean,
        looksLikeRepayment: Boolean,
        categoryOverride: String? = null,
    ): Boolean {
        val amount = capture.amountCents ?: return false
        if (looksLikeSalary) {
            val matched = dao.allTx().firstOrNull {
                it.category == "人工" && it.amountCents == amount && it.accountId == account.id
            }
            if (matched != null) return true
        }
        val type = when {
            looksLikeRepayment || looksLikeTransfer -> TxType.TRANSFER
            direction == TxDirection.IN -> TxType.INCOME
            else -> TxType.EXPENSE
        }
        if (type == TxType.TRANSFER) {
            // One-sided transfer stays pending unless user confirms both sides.
            return false
        }
        val category = categoryOverride ?: if (looksLikeSalary) "人工" else "其他"
        postTransaction(
            TxEntity(
                type = type,
                amountCents = amount,
                currency = capture.currency,
                accountId = account.id,
                category = category,
                merchant = capture.title,
                note = capture.text,
                occurredAt = capture.postedAt,
                sourcePackage = capture.packageName,
                sourceKey = capture.rawKey,
            ),
        )
        return true
    }

    private fun textMentionsOctopus(last4: String?): Boolean = last4 == null

    private suspend fun suggestAccount(packageName: String, last4: String?): AccountEntity? {
        val accounts = dao.accounts()
        if (last4 != null) {
            accounts.firstOrNull { it.last4 == last4 }?.let { return it }
        }
        return when (packageName) {
            "hk.com.hsbc.paymefromhsbc" -> accounts.firstOrNull { it.name == "PayMe" }
            "hk.com.hsbc.hsbchkmobilebanking" -> accounts.firstOrNull { it.name == "HSBC" }
            "com.mox.app" -> accounts.firstOrNull { it.name == "Mox" }
            "com.hangseng.rbmobile" -> accounts.firstOrNull { it.last4 == "9173" }
            "com.scb.breezebanking.hk" -> null
            "com.samsung.android.spay" -> if (textMentionsOctopus(last4)) accounts.firstOrNull { it.kind == AccountKind.OCTOPUS } else null
            "com.octopuscards.nfc_reader" -> accounts.firstOrNull { it.kind == AccountKind.OCTOPUS }
            else -> null
        }
    }

    suspend fun setSourceEnabled(packageName: String, enabled: Boolean) {
        val current = dao.sources().firstOrNull { it.packageName == packageName } ?: return
        dao.upsertSource(current.copy(enabled = enabled))
    }

    suspend fun exportBackup(): String {
        val root = JSONObject()
        root.put("accounts", JSONArray(dao.accounts().map { accountJson(it) }))
        root.put("employers", JSONArray(dao.employers().map { employerJson(it) }))
        root.put("shifts", JSONArray(dao.shiftsBetween("0000-01-01", "9999-12-31").map { shiftJson(it) }))
        root.put("events", JSONArray(dao.events().map { eventJson(it) }))
        root.put("payslips", JSONArray(dao.payslips().map { payslipJson(it) }))
        root.put("transactions", JSONArray(dao.allTx().map { txJson(it) }))
        root.put("installments", JSONArray(dao.installments().map { installmentJson(it) }))
        return root.toString(2)
    }

    suspend fun exportCsv(): String {
        val header = "id,type,amount,currency,accountId,counterAccountId,category,merchant,note,occurredAt"
        val rows = dao.allTx().joinToString("\n") { tx ->
            listOf(
                tx.id, tx.type, tx.amountCents, tx.currency, tx.accountId, tx.counterAccountId ?: "",
                csv(tx.category), csv(tx.merchant), csv(tx.note), tx.occurredAt,
            ).joinToString(",")
        }
        return "$header\n$rows"
    }

    suspend fun importBackup(json: String) {
        val root = JSONObject(json)
        dao.clearTx(); dao.clearShifts(); dao.clearEvents(); dao.clearPayslips()
        dao.clearInstallments(); dao.clearCaptures(); dao.clearEmployers(); dao.clearAccounts()
        val accountIds = mutableMapOf<Long, Long>()
        val accountsJson = root.getJSONArray("accounts")
        for (i in 0 until accountsJson.length()) {
            val obj = accountsJson.getJSONObject(i)
            val oldId = obj.getLong("id")
            val newId = dao.insertAccount(accountFrom(obj).copy(id = 0))
            accountIds[oldId] = newId
        }
        root.optJSONArray("employers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                dao.insertEmployer(employerFrom(obj).copy(id = 0, salaryAccountId = obj.optLongOrNull("salaryAccountId")?.let { accountIds[it] }))
            }
        }
        root.optJSONArray("shifts")?.let { arr ->
            for (i in 0 until arr.length()) dao.insertShift(shiftFrom(arr.getJSONObject(i)).copy(id = 0))
        }
        root.optJSONArray("events")?.let { arr ->
            for (i in 0 until arr.length()) dao.insertEvent(eventFrom(arr.getJSONObject(i)).copy(id = 0))
        }
        root.optJSONArray("payslips")?.let { arr ->
            for (i in 0 until arr.length()) dao.insertPayslip(payslipFrom(arr.getJSONObject(i)).copy(id = 0))
        }
        root.optJSONArray("installments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val item = installmentFrom(arr.getJSONObject(i))
                dao.insertInstallment(item.copy(id = 0, accountId = accountIds[item.accountId] ?: item.accountId))
            }
        }
        root.optJSONArray("transactions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val tx = txFrom(arr.getJSONObject(i))
                dao.insertTx(
                    tx.copy(
                        id = 0,
                        accountId = accountIds[tx.accountId] ?: tx.accountId,
                        counterAccountId = tx.counterAccountId?.let { accountIds[it] },
                    ),
                )
            }
        }
        dao.upsertMeta(MetaEntity("seeded", "1"))
    }

    companion object {
        fun defaultSources() = listOf(
            SourceToggleEntity("hk.com.hsbc.paymefromhsbc", "PayMe", true),
            SourceToggleEntity("hk.com.hsbc.hsbchkmobilebanking", "HSBC", true),
            SourceToggleEntity("com.scb.breezebanking.hk", "SC Mobile", true),
            SourceToggleEntity("com.hangseng.rbmobile", "恒生", true),
            SourceToggleEntity("com.mox.app", "Mox", true),
            SourceToggleEntity("com.samsung.android.spay", "Samsung Wallet", true),
            SourceToggleEntity("com.octopuscards.nfc_reader", "八達通", true),
            SourceToggleEntity("hk.alipay.wallet", "AlipayHK", false),
            SourceToggleEntity("com.google.android.gm", "Gmail 預覽", false),
        )

        val cardIssuers = listOf(
            "滙豐", "恒生", "渣打", "中銀信用卡", "花旗", "星展", "美國運通", "東亞", "大新", "AEON",
            "Mox", "ZA Bank", "WeLab", "富邦", "PrimeCredit", "華僑銀行", "中信銀行（國際）", "上海商業銀行",
            "創興", "建行（亞洲）", "交通銀行（香港）", "招商永隆", "工銀亞洲", "大眾銀行", "集友", "南洋商業銀行", "大華銀行",
        )

        val categories = listOf("飲食", "交通", "購物", "娛樂", "生活繳費", "轉帳", "人工", "其他")
        val eventCategories = listOf("聚會", "生日", "其他")
    }
}

data class ExpectedPay(
    val hours: Int,
    val hourlyIncomeCents: Long,
    val allowanceCents: Long,
    val relevantIncomeCents: Long,
    val mpfCents: Long,
    val netEstimateCents: Long,
)

private fun csv(value: String) = "\"${value.replace("\"", "\"\"")}\""

private fun JSONObject.optLongOrNull(key: String): Long? =
    if (!has(key) || isNull(key)) null else getLong(key)

private fun accountJson(a: AccountEntity) = JSONObject()
    .put("id", a.id).put("name", a.name).put("kind", a.kind.name).put("balanceCents", a.balanceCents)
    .put("currency", a.currency).put("last4", a.last4).put("issuer", a.issuer)
    .put("creditLimitCents", a.creditLimitCents).put("pendingCents", a.pendingCents)
    .put("availableCreditCents", a.availableCreditCents).put("statementDueCents", a.statementDueCents)
    .put("statementDueDate", a.statementDueDate).put("defaultRepayAccountId", a.defaultRepayAccountId)
    .put("archived", a.archived).put("sortOrder", a.sortOrder)

private fun accountFrom(o: JSONObject) = AccountEntity(
    id = o.getLong("id"), name = o.getString("name"), kind = AccountKind.valueOf(o.getString("kind")),
    balanceCents = o.getLong("balanceCents"), currency = o.optString("currency", "HKD"),
    last4 = o.optString("last4").ifBlank { null }, issuer = o.optString("issuer").ifBlank { null },
    creditLimitCents = o.optLongOrNull("creditLimitCents"), pendingCents = o.optLong("pendingCents"),
    availableCreditCents = o.optLongOrNull("availableCreditCents"), statementDueCents = o.optLongOrNull("statementDueCents"),
    statementDueDate = o.optString("statementDueDate").ifBlank { null },
    defaultRepayAccountId = o.optLongOrNull("defaultRepayAccountId"), archived = o.optBoolean("archived"),
    sortOrder = o.optInt("sortOrder"),
)

private fun employerJson(e: EmployerEntity) = JSONObject()
    .put("id", e.id).put("name", e.name).put("payCycle", e.payCycle.name)
    .put("salaryAccountId", e.salaryAccountId).put("mpfEnabled", e.mpfEnabled)
    .put("lastHourlyRateCents", e.lastHourlyRateCents)

private fun employerFrom(o: JSONObject) = EmployerEntity(
    id = o.getLong("id"), name = o.getString("name"), payCycle = PayCycle.valueOf(o.getString("payCycle")),
    salaryAccountId = o.optLongOrNull("salaryAccountId"), mpfEnabled = o.optBoolean("mpfEnabled", true),
    lastHourlyRateCents = o.optLong("lastHourlyRateCents"),
)

private fun shiftJson(s: ShiftEntity) = JSONObject()
    .put("id", s.id).put("employerId", s.employerId).put("date", s.date).put("startHour", s.startHour)
    .put("endHour", s.endHour).put("title", s.title).put("mealPaid", s.mealPaid)
    .put("hourlyRateCents", s.hourlyRateCents).put("allowanceCents", s.allowanceCents).put("notes", s.notes)

private fun shiftFrom(o: JSONObject) = ShiftEntity(
    id = o.getLong("id"), employerId = o.getLong("employerId"), date = o.getString("date"),
    startHour = o.getInt("startHour"), endHour = o.getInt("endHour"), title = o.getString("title"),
    mealPaid = o.getBoolean("mealPaid"), hourlyRateCents = o.getLong("hourlyRateCents"),
    allowanceCents = o.optLong("allowanceCents"), notes = o.optString("notes"),
)

private fun eventJson(e: EventEntity) = JSONObject()
    .put("id", e.id).put("dateTime", e.dateTime).put("title", e.title).put("category", e.category)
    .put("notes", e.notes).put("yearlyRepeat", e.yearlyRepeat).put("remind", e.remind).put("linkedTxId", e.linkedTxId)

private fun eventFrom(o: JSONObject) = EventEntity(
    id = o.getLong("id"), dateTime = o.getString("dateTime"), title = o.getString("title"),
    category = o.getString("category"), notes = o.optString("notes"), yearlyRepeat = o.optBoolean("yearlyRepeat"),
    remind = o.optBoolean("remind"), linkedTxId = o.optLongOrNull("linkedTxId"),
)

private fun txJson(t: TxEntity) = JSONObject()
    .put("id", t.id).put("type", t.type.name).put("amountCents", t.amountCents).put("currency", t.currency)
    .put("accountId", t.accountId).put("counterAccountId", t.counterAccountId).put("category", t.category)
    .put("merchant", t.merchant).put("note", t.note).put("occurredAt", t.occurredAt)
    .put("sourcePackage", t.sourcePackage).put("sourceKey", t.sourceKey).put("payslipId", t.payslipId)

private fun txFrom(o: JSONObject) = TxEntity(
    id = o.getLong("id"), type = TxType.valueOf(o.getString("type")), amountCents = o.getLong("amountCents"),
    currency = o.optString("currency", "HKD"), accountId = o.getLong("accountId"),
    counterAccountId = o.optLongOrNull("counterAccountId"), category = o.getString("category"),
    merchant = o.optString("merchant"), note = o.optString("note"), occurredAt = o.getLong("occurredAt"),
    sourcePackage = o.optString("sourcePackage").ifBlank { null }, sourceKey = o.optString("sourceKey").ifBlank { null },
    payslipId = o.optLongOrNull("payslipId"),
)

private fun payslipJson(p: PayslipEntity) = JSONObject()
    .put("id", p.id).put("employerId", p.employerId).put("periodStart", p.periodStart).put("periodEnd", p.periodEnd)
    .put("payDate", p.payDate).put("hours", p.hours).put("hourlyIncomeCents", p.hourlyIncomeCents)
    .put("allowanceCents", p.allowanceCents).put("otherIncomeCents", p.otherIncomeCents)
    .put("mpfEmployeeCents", p.mpfEmployeeCents).put("taxCents", p.taxCents)
    .put("otherDeductionCents", p.otherDeductionCents).put("netCents", p.netCents).put("notes", p.notes)
    .put("postedAccountId", p.postedAccountId).put("postedTxId", p.postedTxId)

private fun payslipFrom(o: JSONObject) = PayslipEntity(
    id = o.getLong("id"), employerId = o.getLong("employerId"), periodStart = o.getString("periodStart"),
    periodEnd = o.getString("periodEnd"), payDate = o.getString("payDate"), hours = o.getInt("hours"),
    hourlyIncomeCents = o.getLong("hourlyIncomeCents"), allowanceCents = o.getLong("allowanceCents"),
    otherIncomeCents = o.getLong("otherIncomeCents"), mpfEmployeeCents = o.getLong("mpfEmployeeCents"),
    taxCents = o.getLong("taxCents"), otherDeductionCents = o.getLong("otherDeductionCents"),
    netCents = o.getLong("netCents"), notes = o.optString("notes"),
    postedAccountId = o.optLongOrNull("postedAccountId"), postedTxId = o.optLongOrNull("postedTxId"),
)

private fun installmentJson(i: InstallmentEntity) = JSONObject()
    .put("id", i.id).put("accountId", i.accountId).put("name", i.name).put("principalCents", i.principalCents)
    .put("totalPeriods", i.totalPeriods).put("paidPeriods", i.paidPeriods).put("monthlyAmountCents", i.monthlyAmountCents)
    .put("lastAmountCents", i.lastAmountCents).put("remainingCents", i.remainingCents)

private fun installmentFrom(o: JSONObject) = InstallmentEntity(
    id = o.getLong("id"), accountId = o.getLong("accountId"), name = o.getString("name"),
    principalCents = o.getLong("principalCents"), totalPeriods = o.getInt("totalPeriods"),
    paidPeriods = o.getInt("paidPeriods"), monthlyAmountCents = o.getLong("monthlyAmountCents"),
    lastAmountCents = o.getLong("lastAmountCents"), remainingCents = o.getLong("remainingCents"),
)
