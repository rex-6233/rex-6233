package app.allinus.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.allinus.data.AccountEntity
import app.allinus.data.AccountKind
import app.allinus.data.CaptureEntity
import app.allinus.data.EmployerEntity
import app.allinus.data.EventEntity
import app.allinus.data.LedgerRepository
import app.allinus.data.PayCycle
import app.allinus.data.PayslipEntity
import app.allinus.data.ShiftEntity
import app.allinus.data.TxEntity
import app.allinus.data.TxType
import app.allinus.domain.Money
import app.allinus.domain.WorkMath
import app.allinus.notify.ReminderScheduler
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllInUsRoot(
    repository: LedgerRepository,
    unlocked: Boolean,
    onUnlock: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
) {
    AllInUsTheme {
        if (!unlocked) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("$$ all in us", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onUnlock) { Text("解鎖") }
            }
            return@AllInUsTheme
        }

        var tab by remember { mutableIntStateOf(0) }
        val tabs = listOf("今日", "返工", "事件", "帳目", "人工")
        val icons = listOf(Icons.Outlined.Home, Icons.Outlined.Work, Icons.Outlined.Event, Icons.Outlined.AccountBalanceWallet, Icons.Outlined.Payments)
        Scaffold(
            topBar = { TopAppBar(title = { Text("$$ all in us") }) },
            bottomBar = {
                NavigationBar {
                    tabs.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icons[index], contentDescription = label) },
                            label = { Text(label) },
                        )
                    }
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                when (tab) {
                    0 -> TodayScreen(repository, onOpenNotificationAccess)
                    1 -> WorkScreen(repository)
                    2 -> EventsScreen(repository)
                    3 -> LedgerScreen(repository, onOpenNotificationAccess)
                    else -> PayScreen(repository)
                }
            }
        }
    }
}

@Composable
private fun TodayScreen(repository: LedgerRepository, onOpenNotificationAccess: () -> Unit) {
    val accounts by repository.accounts.collectAsState(emptyList())
    val shifts by repository.shifts.collectAsState(emptyList())
    val events by repository.events.collectAsState(emptyList())
    val pending by repository.pendingCaptures.collectAsState(emptyList())
    val today = LocalDate.now().toString()
    LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("今日", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onOpenNotificationAccess) { Text("開啟通知存取") }
        }
        item { SectionTitle("今日返工") }
        items(shifts.filter { it.date == today }) { shift ->
            Text("${shift.startHour}:00-${shift.endHour}:00  ${shift.title}")
        }
        item { SectionTitle("待確認交易") }
        items(pending) { capture -> PendingRow(repository, capture, accounts) }
        item { SectionTitle("即將到來") }
        items(events.take(5)) { event -> Text("${event.dateTime}  ${event.title}") }
        item { SectionTitle("戶口") }
        items(accounts) { account -> AccountLine(account) }
    }
}

@Composable
private fun WorkScreen(repository: LedgerRepository) {
    val shifts by repository.shifts.collectAsState(emptyList())
    val employers by repository.employers.collectAsState(emptyList())
    var editing by remember { mutableStateOf<ShiftEntity?>(null) }
    var showForm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("返工", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = { editing = null; showForm = true }) { Text("新增更份") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shifts) { shift ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${shift.date}  ${shift.title}")
                        val paid = WorkMath.paidHours(shift.startHour, shift.endHour, shift.mealPaid)
                        Text("${shift.startHour}:00-${shift.endHour}:00  有薪 ${paid} 小時  時薪 ${Money.format(shift.hourlyRateCents)}")
                        Text(if (shift.mealPaid) "有飯鐘錢" else "冇飯鐘錢")
                        Row {
                            TextButton(onClick = { editing = shift; showForm = true }) { Text("修改") }
                            TextButton(onClick = { scope.launch { repository.deleteShift(shift.id) } }) { Text("刪除") }
                        }
                    }
                }
            }
        }
    }
    if (showForm) {
        ShiftDialog(
            employers = employers,
            initial = editing,
            onDismiss = { showForm = false },
            onSave = { shift ->
                scope.launch { repository.saveShift(shift) }
                showForm = false
            },
        )
    }
}

@Composable
private fun EventsScreen(repository: LedgerRepository) {
    val events by repository.events.collectAsState(emptyList())
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EventEntity?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Column(Modifier.padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("事件", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = { editing = null; showForm = true }) { Text("新增事件") }
        }
        LazyColumn {
            items(events) { event ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${event.dateTime}  ${event.title}")
                        Text("${event.category}${if (event.yearlyRepeat) " · 每年重複" else ""}")
                        if (event.notes.isNotBlank()) Text(event.notes)
                        Row {
                            TextButton(onClick = { editing = event; showForm = true }) { Text("修改") }
                            TextButton(onClick = { scope.launch { repository.deleteEvent(event.id) } }) { Text("刪除") }
                        }
                    }
                }
            }
        }
    }
    if (showForm) {
        EventDialog(editing, onDismiss = { showForm = false }) { event ->
            scope.launch {
                repository.saveEvent(event)
                ReminderScheduler.rescheduleAll(context)
            }
            showForm = false
        }
    }
}

@Composable
private fun LedgerScreen(repository: LedgerRepository, onOpenNotificationAccess: () -> Unit) {
    val accounts by repository.accounts.collectAsState(emptyList())
    val txs by repository.transactions.collectAsState(emptyList())
    val pending by repository.pendingCaptures.collectAsState(emptyList())
    val sources by repository.sources.collectAsState(emptyList())
    val installments by repository.installments.collectAsState(emptyList())
    var showTx by remember { mutableStateOf(false) }
    var showAccount by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val month = YearMonth.now()
    val monthTx = txs.filter {
        val date = java.time.Instant.ofEpochMilli(it.occurredAt).atZone(java.time.ZoneId.of("Asia/Hong_Kong")).toLocalDate()
        YearMonth.from(date) == month
    }
    val income = monthTx.filter { it.type == TxType.INCOME }.sumOf { it.amountCents }
    val expense = monthTx.filter { it.type == TxType.EXPENSE }.sumOf { it.amountCents }
    LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("帳目", style = MaterialTheme.typography.headlineSmall)
            Text("本月收入 ${Money.format(income)}  支出 ${Money.format(expense)}")
            Row {
                Button(onClick = { showTx = true }) { Text("手動記帳") }
                TextButton(onClick = { showAccount = true }) { Text("新增戶口") }
                TextButton(onClick = onOpenNotificationAccess) { Text("通知存取") }
            }
            Row {
                TextButton(onClick = {
                    scope.launch {
                        shareText(context, "allinus-ledger.csv", repository.exportCsv())
                    }
                }) { Text("匯出 CSV") }
                TextButton(onClick = {
                    scope.launch {
                        shareText(context, "allinus-backup.json", repository.exportBackup())
                    }
                }) { Text("匯出備份") }
                TextButton(onClick = { showImport = true }) { Text("匯入備份") }
            }
        }
        item { SectionTitle("待確認") }
        items(pending) { PendingRow(repository, it, accounts) }
        item { SectionTitle("戶口") }
        items(accounts) { account ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    AccountLine(account)
                    if (account.kind == AccountKind.CREDIT_CARD) {
                        Text("額度 ${Money.format(account.creditLimitCents ?: 0)}  可用 ${Money.format(account.availableCreditCents ?: 0)}")
                        Text("待入賬 ${Money.format(account.pendingCents)}  應繳 ${Money.format(account.statementDueCents ?: 0)}  ${account.statementDueDate ?: ""}")
                        installments.filter { it.accountId == account.id }.forEach {
                            Text("${it.name}  剩餘 ${it.totalPeriods - it.paidPeriods} 期  ${Money.format(it.remainingCents)}")
                        }
                    }
                }
            }
        }
        item { SectionTitle("通知來源") }
        items(sources) { source ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(source.label)
                Switch(checked = source.enabled, onCheckedChange = {
                    scope.launch { repository.setSourceEnabled(source.packageName, it) }
                })
            }
        }
        item { SectionTitle("最近交易") }
        items(txs.take(30)) { tx ->
            val account = accounts.firstOrNull { it.id == tx.accountId }?.name ?: ""
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("${tx.category}  ${tx.merchant}")
                    Text("$account  ${tx.type}")
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(Money.format(tx.amountCents, tx.currency))
                    TextButton(onClick = { scope.launch { repository.deleteTransaction(tx.id) } }) { Text("刪除") }
                }
            }
        }
    }
    if (showTx) {
        TxDialog(accounts, onDismiss = { showTx = false }) { tx ->
            scope.launch { repository.postTransaction(tx) }
            showTx = false
        }
    }
    if (showAccount) {
        AccountDialog(onDismiss = { showAccount = false }) { account ->
            scope.launch { repository.saveAccount(account) }
            showAccount = false
        }
    }
    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("匯入備份") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    label = { Text("貼上備份 JSON") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repository.importBackup(importText) }
                    showImport = false
                }) { Text("匯入") }
            },
            dismissButton = { TextButton(onClick = { showImport = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun PayScreen(repository: LedgerRepository) {
    val employers by repository.employers.collectAsState(emptyList())
    val payslips by repository.payslips.collectAsState(emptyList())
    val accounts by repository.accounts.collectAsState(emptyList())
    var showEmployer by remember { mutableStateOf(false) }
    var showPayslip by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val month = YearMonth.now()
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("人工", style = MaterialTheme.typography.headlineSmall)
        Row {
            Button(onClick = { showPayslip = true }) { Text("新增糧單") }
            TextButton(onClick = { showEmployer = true }) { Text("新增僱主") }
        }
        employers.forEach { employer ->
            var expected by remember(employer.id, month) { mutableStateOf("計算中") }
            LaunchedEffect(employer.id, month) {
                val result = repository.monthExpected(employer.id, month)
                expected = "預期工時 ${result.hours}  收入 ${Money.format(result.hourlyIncomeCents + result.allowanceCents)}  MPF ${Money.format(result.mpfCents)}  估計實收 ${Money.format(result.netEstimateCents)}"
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(employer.name, style = MaterialTheme.typography.titleMedium)
                    Text(expected)
                }
            }
        }
        payslips.forEach { slip ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${slip.periodStart} 至 ${slip.periodEnd}")
                    Text("實收 ${Money.format(slip.netCents)}  MPF ${Money.format(slip.mpfEmployeeCents)}  稅 ${Money.format(slip.taxCents)}")
                }
            }
        }
    }
    if (showEmployer) {
        EmployerDialog(accounts, onDismiss = { showEmployer = false }) {
            scope.launch { repository.saveEmployer(it) }
            showEmployer = false
        }
    }
    if (showPayslip && employers.isNotEmpty()) {
        PayslipDialog(employers, accounts, repository, onDismiss = { showPayslip = false }) { slip, post ->
            scope.launch { repository.savePayslip(slip, post) }
            showPayslip = false
        }
    }
}

@Composable
private fun PendingRow(repository: LedgerRepository, capture: CaptureEntity, accounts: List<AccountEntity>) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(capture.title)
            Text(capture.text)
            Text(capture.amountCents?.let { Money.format(it, capture.currency) } ?: "金額未明")
            Row {
                accounts.take(4).forEach { account ->
                    TextButton(onClick = {
                        scope.launch { repository.confirmCapture(capture, account.id, "其他") }
                    }) { Text(account.name) }
                }
                TextButton(onClick = { scope.launch { repository.ignoreCapture(capture) } }) { Text("忽略") }
            }
        }
    }
}

@Composable
private fun AccountLine(account: AccountEntity) {
    val label = if (account.kind == AccountKind.CREDIT_CARD) "欠款" else "結餘"
    Text("${account.name}  $label ${Money.format(account.balanceCents, account.currency)}")
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun ShiftDialog(
    employers: List<EmployerEntity>,
    initial: ShiftEntity?,
    onDismiss: () -> Unit,
    onSave: (ShiftEntity) -> Unit,
) {
    var date by remember { mutableStateOf(initial?.date ?: LocalDate.now().toString()) }
    var start by remember { mutableStateOf((initial?.startHour ?: 10).toString()) }
    var end by remember { mutableStateOf((initial?.endHour ?: 19).toString()) }
    var title by remember { mutableStateOf(initial?.title ?: "返工") }
    var mealPaid by remember { mutableStateOf(initial?.mealPaid ?: false) }
    var rate by remember { mutableStateOf(initial?.hourlyRateCents?.let { Money.centsToPlain(it) } ?: employers.firstOrNull()?.lastHourlyRateCents?.takeIf { it > 0 }?.let { Money.centsToPlain(it) } ?: "") }
    var allowance by remember { mutableStateOf(initial?.allowanceCents?.let { Money.centsToPlain(it) } ?: "0") }
    val employerId = initial?.employerId ?: employers.firstOrNull()?.id ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新增更份" else "修改更份") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(date, { date = it }, label = { Text("日期 YYYY-MM-DD") })
                OutlinedTextField(start, { start = it }, label = { Text("返工鐘點 0-23") })
                OutlinedTextField(end, { end = it }, label = { Text("收工鐘點 0-23") })
                OutlinedTextField(title, { title = it }, label = { Text("標題") })
                OutlinedTextField(rate, { rate = it }, label = { Text("時薪") })
                OutlinedTextField(allowance, { allowance = it }, label = { Text("其他津貼") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(mealPaid, { mealPaid = it })
                    Text("有飯鐘錢")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    ShiftEntity(
                        id = initial?.id ?: 0,
                        employerId = employerId,
                        date = date,
                        startHour = start.toIntOrNull() ?: 10,
                        endHour = end.toIntOrNull() ?: 19,
                        title = title,
                        mealPaid = mealPaid,
                        hourlyRateCents = Money.parseToCents(rate) ?: 0,
                        allowanceCents = Money.parseToCents(allowance) ?: 0,
                    ),
                )
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun EventDialog(initial: EventEntity?, onDismiss: () -> Unit, onSave: (EventEntity) -> Unit) {
    var dateTime by remember { mutableStateOf(initial?.dateTime ?: LocalDateTime.now().withMinute(0).withSecond(0).withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)) }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "聚會") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var yearly by remember { mutableStateOf(initial?.yearlyRepeat ?: false) }
    var remind by remember { mutableStateOf(initial?.remind ?: (category == "生日")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("事件") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(dateTime, { dateTime = it }, label = { Text("日期時間") })
                OutlinedTextField(title, { title = it }, label = { Text("標題") })
                Row { LedgerRepository.eventCategories.forEach { FilterChip(category == it, { category = it; if (it == "生日") { yearly = true; remind = true } }, label = { Text(it) }) } }
                OutlinedTextField(notes, { notes = it }, label = { Text("備註") })
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(yearly, { yearly = it }); Text("每年重複") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(remind, { remind = it }); Text("提醒") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(EventEntity(id = initial?.id ?: 0, dateTime = dateTime, title = title, category = category, notes = notes, yearlyRepeat = yearly, remind = remind))
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun TxDialog(accounts: List<AccountEntity>, onDismiss: () -> Unit, onSave: (TxEntity) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TxType.EXPENSE) }
    var accountId by remember { mutableStateOf(accounts.firstOrNull()?.id ?: 0L) }
    var counterId by remember { mutableStateOf(accounts.getOrNull(1)?.id) }
    var category by remember { mutableStateOf("其他") }
    var merchant by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手動記帳") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row { listOf(TxType.EXPENSE, TxType.INCOME, TxType.TRANSFER).forEach { FilterChip(type == it, { type = it }, label = { Text(it.name) }) } }
                OutlinedTextField(amount, { amount = it }, label = { Text("金額") })
                OutlinedTextField(merchant, { merchant = it }, label = { Text("商戶／備註") })
                Text("戶口")
                accounts.forEach { FilterChip(accountId == it.id, { accountId = it.id }, label = { Text(it.name) }) }
                if (type == TxType.TRANSFER) {
                    Text("轉入戶口")
                    accounts.forEach { FilterChip(counterId == it.id, { counterId = it.id }, label = { Text(it.name) }) }
                }
                Row { LedgerRepository.categories.forEach { FilterChip(category == it, { category = it }, label = { Text(it) }) } }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = Money.parseToCents(amount) ?: return@TextButton
                onSave(
                    TxEntity(
                        type = type,
                        amountCents = cents,
                        accountId = accountId,
                        counterAccountId = if (type == TxType.TRANSFER) counterId else null,
                        category = if (type == TxType.TRANSFER) "轉帳" else category,
                        merchant = merchant,
                        occurredAt = System.currentTimeMillis(),
                    ),
                )
            }) { Text("入帳") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun AccountDialog(onDismiss: () -> Unit, onSave: (AccountEntity) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(AccountKind.BANK) }
    var balance by remember { mutableStateOf("0") }
    var issuer by remember { mutableStateOf(LedgerRepository.cardIssuers.first()) }
    var last4 by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新增戶口") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("名稱") })
                Row { AccountKind.entries.forEach { FilterChip(kind == it, { kind = it }, label = { Text(it.name) }) } }
                OutlinedTextField(balance, { balance = it }, label = { Text("起始結餘／欠款") })
                if (kind == AccountKind.CREDIT_CARD) {
                    Text("發卡機構")
                    LedgerRepository.cardIssuers.forEach { FilterChip(issuer == it, { issuer = it }, label = { Text(it) }) }
                    OutlinedTextField(last4, { last4 = it }, label = { Text("尾數") })
                    OutlinedTextField(limit, { limit = it }, label = { Text("信用額") })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = Money.parseToCents(balance) ?: 0
                val limitCents = Money.parseToCents(limit)
                onSave(
                    AccountEntity(
                        name = name,
                        kind = kind,
                        balanceCents = cents,
                        last4 = last4.ifBlank { null },
                        issuer = if (kind == AccountKind.CREDIT_CARD) issuer else null,
                        creditLimitCents = limitCents,
                        availableCreditCents = if (kind == AccountKind.CREDIT_CARD && limitCents != null) limitCents - cents else null,
                    ),
                )
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun EmployerDialog(accounts: List<AccountEntity>, onDismiss: () -> Unit, onSave: (EmployerEntity) -> Unit) {
    var name by remember { mutableStateOf("") }
    var cycle by remember { mutableStateOf(PayCycle.MONTHLY) }
    var accountId by remember { mutableStateOf(accounts.firstOrNull { it.name == "HSBC" }?.id) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("僱主") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("名稱") })
                Row { PayCycle.entries.forEach { FilterChip(cycle == it, { cycle = it }, label = { Text(it.name) }) } }
                accounts.filter { it.kind == AccountKind.BANK }.forEach {
                    FilterChip(accountId == it.id, { accountId = it.id }, label = { Text(it.name) })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(EmployerEntity(name = name, payCycle = cycle, salaryAccountId = accountId, mpfEnabled = cycle != PayCycle.ONE_OFF)) }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun PayslipDialog(
    employers: List<EmployerEntity>,
    accounts: List<AccountEntity>,
    repository: LedgerRepository,
    onDismiss: () -> Unit,
    onSave: (PayslipEntity, Boolean) -> Unit,
) {
    val month = YearMonth.now()
    var employerId by remember { mutableStateOf(employers.first().id) }
    var hours by remember { mutableStateOf("0") }
    var income by remember { mutableStateOf("0") }
    var allowance by remember { mutableStateOf("0") }
    var otherIncome by remember { mutableStateOf("0") }
    var mpf by remember { mutableStateOf("0") }
    var tax by remember { mutableStateOf("0") }
    var otherDeduction by remember { mutableStateOf("0") }
    var post by remember { mutableStateOf(true) }
    val employer = employers.first { it.id == employerId }
    LaunchedEffect(employerId) {
        val expected = repository.monthExpected(employerId, month)
        hours = expected.hours.toString()
        income = Money.centsToPlain(expected.hourlyIncomeCents)
        allowance = Money.centsToPlain(expected.allowanceCents)
        mpf = Money.centsToPlain(expected.mpfCents)
    }
    val net = (Money.parseToCents(income) ?: 0) + (Money.parseToCents(allowance) ?: 0) + (Money.parseToCents(otherIncome) ?: 0) -
        (Money.parseToCents(mpf) ?: 0) - (Money.parseToCents(tax) ?: 0) - (Money.parseToCents(otherDeduction) ?: 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("糧單") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                employers.forEach { FilterChip(employerId == it.id, { employerId = it.id }, label = { Text(it.name) }) }
                OutlinedTextField(hours, { hours = it }, label = { Text("總工時") })
                OutlinedTextField(income, { income = it }, label = { Text("時薪收入") })
                OutlinedTextField(allowance, { allowance = it }, label = { Text("津貼") })
                OutlinedTextField(otherIncome, { otherIncome = it }, label = { Text("其他收入") })
                OutlinedTextField(mpf, { mpf = it }, label = { Text("強積金") })
                OutlinedTextField(tax, { tax = it }, label = { Text("稅") })
                OutlinedTextField(otherDeduction, { otherDeduction = it }, label = { Text("其他扣減") })
                Text("實收 ${Money.format(net)}")
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(post, { post = it }); Text("入帳到出糧戶口") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    PayslipEntity(
                        employerId = employerId,
                        periodStart = month.atDay(1).toString(),
                        periodEnd = month.atEndOfMonth().toString(),
                        payDate = LocalDate.now().toString(),
                        hours = hours.toIntOrNull() ?: 0,
                        hourlyIncomeCents = Money.parseToCents(income) ?: 0,
                        allowanceCents = Money.parseToCents(allowance) ?: 0,
                        otherIncomeCents = Money.parseToCents(otherIncome) ?: 0,
                        mpfEmployeeCents = Money.parseToCents(mpf) ?: 0,
                        taxCents = Money.parseToCents(tax) ?: 0,
                        otherDeductionCents = Money.parseToCents(otherDeduction) ?: 0,
                        netCents = net,
                        postedAccountId = employer.salaryAccountId ?: accounts.firstOrNull { it.name == "HSBC" }?.id,
                    ),
                    post,
                )
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun shareText(context: android.content.Context, filename: String, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, filename)
        putExtra(Intent.EXTRA_TEXT, content)
    }
    context.startActivity(Intent.createChooser(intent, filename))
}
