@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.allinus.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import app.allinus.data.SourceToggleEntity
import app.allinus.data.TxEntity
import app.allinus.data.TxType
import app.allinus.domain.Money
import app.allinus.domain.WorkMath
import app.allinus.notify.ReminderScheduler
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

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
                Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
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
            containerColor = Color.Black,
            topBar = {
                TopAppBar(
                    title = { Text("$$ all in us") },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black, titleContentColor = Color.White),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF121212)) {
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
                    0 -> CalendarScreen(repository)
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
private fun CalendarScreen(repository: LedgerRepository) {
    val shifts by repository.shifts.collectAsState(emptyList())
    val events by repository.events.collectAsState(emptyList())
    val employers by repository.employers.collectAsState(emptyList())
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    var drag by remember { mutableFloatStateOf(0f) }
    var shiftForm by remember { mutableStateOf<ShiftEntity?>(null) }
    var showShift by remember { mutableStateOf(false) }
    var eventForm by remember { mutableStateOf<EventEntity?>(null) }
    var showEvent by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val marked = remember(shifts, events) {
        shifts.map { it.date }.toSet() + events.map { it.dateTime.take(10) }.toSet()
    }
    val dayShifts = shifts.filter { it.date == selected.toString() }.sortedBy { it.startHour }
    val dayEvents = events.filter { it.dateTime.startsWith(selected.toString()) }.sortedBy { it.dateTime }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            month.format(DateTimeFormatter.ofPattern("MMM yyyy", java.util.Locale.ENGLISH)),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1C1C1C))
                .pointerInput(month) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                drag > 80f -> {
                                    month = month.minusMonths(1)
                                    selected = month.atDay(1)
                                }
                                drag < -80f -> {
                                    month = month.plusMonths(1)
                                    selected = month.atDay(1)
                                }
                            }
                            drag = 0f
                        },
                        onHorizontalDrag = { _, amount -> drag += amount },
                    )
                }
                .padding(12.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                listOf("日", "一", "二", "三", "四", "五", "六").forEach { label ->
                    Text(label, Modifier.weight(1f), textAlign = TextAlign.Center, color = Color(0xFFBDBDBD))
                }
            }
            Spacer(Modifier.height(8.dp))
            val first = month.atDay(1)
            val lead = first.dayOfWeek.value % 7
            val days = month.lengthOfMonth()
            val cells = lead + days
            val rows = (cells + 6) / 7
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val index = row * 7 + col
                        val day = index - lead + 1
                        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                            if (day in 1..days) {
                                val date = month.atDay(day)
                                val isSelected = date == selected
                                val isToday = date == LocalDate.now()
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else Color.Transparent)
                                        .clickable { selected = date },
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        day.toString(),
                                        color = when {
                                            isSelected -> Color.Black
                                            isToday -> Color.White
                                            else -> Color(0xFFE0E0E0)
                                        },
                                        fontWeight = if (isToday || isSelected) FontWeight.Medium else FontWeight.Normal,
                                    )
                                    Box(
                                        Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (date.toString() in marked) {
                                                    if (isSelected) Color.Black else Color.White
                                                } else {
                                                    Color.Transparent
                                                },
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(dayOrdinal(selected.dayOfMonth), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { shiftForm = null; showShift = true }) { Text("新增更份") }
                Button(onClick = { eventForm = null; showEvent = true }) { Text("新增事件") }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            items(dayShifts) { shift ->
                AgendaCard(
                    time = "${shift.startHour}:00-${shift.endHour}:00",
                    title = shift.title,
                    detail = "返工",
                    onClick = { shiftForm = shift; showShift = true },
                )
            }
            items(dayEvents) { event ->
                AgendaCard(
                    time = event.dateTime.substringAfter("T").take(5),
                    title = event.title,
                    detail = event.category,
                    onClick = { eventForm = event; showEvent = true },
                )
            }
        }
    }

    if (showShift) {
        ShiftDialog(
            employers = employers,
            initial = shiftForm,
            defaultDate = selected,
            onDismiss = { showShift = false },
            onSave = { shift ->
                scope.launch { repository.saveShift(shift) }
                showShift = false
            },
        )
    }
    if (showEvent) {
        EventDialog(
            initial = eventForm,
            defaultDate = selected,
            onDismiss = { showEvent = false },
        ) { event ->
            scope.launch {
                repository.saveEvent(event)
                ReminderScheduler.rescheduleAll(context)
            }
            showEvent = false
        }
    }
}

@Composable
private fun AgendaCard(time: String, title: String, detail: String, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(time, color = Color(0xFFBDBDBD), modifier = Modifier.padding(top = 2.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(detail, color = Color(0xFFBDBDBD))
            }
        }
    }
}

@Composable
private fun WorkScreen(repository: LedgerRepository) {
    val shifts by repository.shifts.collectAsState(emptyList())
    val employers by repository.employers.collectAsState(emptyList())
    var editing by remember { mutableStateOf<ShiftEntity?>(null) }
    var showForm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = LocalDate.now().toString()
    val ordered = shifts.filter { it.date >= today }.sortedWith(compareBy({ it.date }, { it.startHour })) +
        shifts.filter { it.date < today }.sortedWith(compareByDescending<ShiftEntity> { it.date }.thenByDescending { it.startHour })
    Column(Modifier.padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("返工", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = { editing = null; showForm = true }) { Text("新增更份") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ordered) { shift ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${shift.date}  ${shift.title}", style = MaterialTheme.typography.titleMedium)
                        val paid = WorkMath.paidHours(shift.startHour, shift.endHour, shift.mealPaid)
                        Text("${shift.startHour}:00-${shift.endHour}:00  有薪 ${paid} 小時  時薪 ${Money.format(shift.hourlyRateCents)}", color = Color(0xFFBDBDBD))
                        Text(if (shift.mealPaid) "有飯鐘錢" else "冇飯鐘錢", color = Color(0xFFBDBDBD))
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
            defaultDate = LocalDate.now(),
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
    val today = LocalDate.now().toString()
    val ordered = events.filter { it.dateTime.take(10) >= today }.sortedBy { it.dateTime } +
        events.filter { it.dateTime.take(10) < today }.sortedByDescending { it.dateTime }
    Column(Modifier.padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("事件", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = { editing = null; showForm = true }) { Text("新增事件") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ordered) { event ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(event.title, style = MaterialTheme.typography.titleMedium)
                        Text(event.dateTime.replace("T", "  ").take(16), color = Color(0xFFBDBDBD))
                        Text("${event.category}${if (event.yearlyRepeat) " · 每年重複" else ""}", color = Color(0xFFBDBDBD))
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
        EventDialog(editing, LocalDate.now(), onDismiss = { showForm = false }) { event ->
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
    var showSources by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val month = YearMonth.now()
    val monthTx = txs.filter {
        val date = Instant.ofEpochMilli(it.occurredAt).atZone(java.time.ZoneId.of("Asia/Hong_Kong")).toLocalDate()
        YearMonth.from(date) == month
    }
    val income = monthTx.filter { it.type == TxType.INCOME }.sumOf { it.amountCents }
    val expense = monthTx.filter { it.type == TxType.EXPENSE }.sumOf { it.amountCents }
    LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("帳目", style = MaterialTheme.typography.headlineSmall)
                Box {
                    TextButton(onClick = { moreOpen = true }) { Text("更多") }
                    DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                        DropdownMenuItem(text = { Text("新增戶口") }, onClick = { moreOpen = false; showAccount = true })
                        DropdownMenuItem(text = { Text("通知存取") }, onClick = { moreOpen = false; onOpenNotificationAccess() })
                        DropdownMenuItem(text = { Text("通知來源") }, onClick = { moreOpen = false; showSources = true })
                        DropdownMenuItem(text = { Text("匯出 CSV") }, onClick = {
                            moreOpen = false
                            scope.launch { shareText(context, "allinus-ledger.csv", repository.exportCsv()) }
                        })
                        DropdownMenuItem(text = { Text("匯出備份") }, onClick = {
                            moreOpen = false
                            scope.launch { shareText(context, "allinus-backup.json", repository.exportBackup()) }
                        })
                        DropdownMenuItem(text = { Text("匯入備份") }, onClick = { moreOpen = false; showImport = true })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("本月收入", Money.format(income), Modifier.weight(1f))
                SummaryCard("本月支出", Money.format(expense), Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { showTx = true }) { Text("手動記帳") }
        }
        item { SectionTitle("待確認") }
        items(pending) { PendingRow(repository, it, accounts) }
        item { SectionTitle("戶口") }
        items(accounts) { account ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AccountLine(account)
                    if (account.kind == AccountKind.CREDIT_CARD) {
                        Text("額度 ${Money.format(account.creditLimitCents ?: 0)}  可用 ${Money.format(account.availableCreditCents ?: 0)}", color = Color(0xFFBDBDBD))
                        Text("待入賬 ${Money.format(account.pendingCents)}  應繳 ${Money.format(account.statementDueCents ?: 0)}  ${account.statementDueDate ?: ""}", color = Color(0xFFBDBDBD))
                        installments.filter { it.accountId == account.id }.forEach {
                            Text("${it.name}  剩餘 ${it.totalPeriods - it.paidPeriods} 期  ${Money.format(it.remainingCents)}", color = Color(0xFFBDBDBD))
                        }
                    }
                }
            }
        }
        item { SectionTitle("最近交易") }
        items(txs.take(30)) { tx ->
            val account = accounts.firstOrNull { it.id == tx.accountId }?.name ?: ""
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)), shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("${tx.category}  ${tx.merchant}")
                        val whenText = Instant.ofEpochMilli(tx.occurredAt)
                            .atZone(java.time.ZoneId.of("Asia/Hong_Kong"))
                            .format(DateTimeFormatter.ofPattern("d MMM yyyy  HH:mm", java.util.Locale.ENGLISH))
                        Text("$account  ${tx.type}", color = Color(0xFFBDBDBD))
                        Text(whenText, color = Color(0xFFBDBDBD))
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Money.format(tx.amountCents, tx.currency))
                        TextButton(onClick = { scope.launch { repository.deleteTransaction(tx.id) } }) { Text("刪除") }
                    }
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
    if (showSources) {
        SourcesDialog(sources, onDismiss = { showSources = false }) { source, enabled ->
            scope.launch { repository.setSourceEnabled(source.packageName, enabled) }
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
private fun SummaryCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, color = Color(0xFFBDBDBD))
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun SourcesDialog(
    sources: List<SourceToggleEntity>,
    onDismiss: () -> Unit,
    onToggle: (SourceToggleEntity, Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("通知來源") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sources.forEach { source ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(source.label)
                        Switch(checked = source.enabled, onCheckedChange = { onToggle(source, it) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("人工", style = MaterialTheme.typography.headlineSmall)
            Row {
                TextButton(onClick = { showEmployer = true }) { Text("新增僱主") }
                Button(onClick = { showPayslip = true }, enabled = employers.isNotEmpty()) { Text("新增糧單") }
            }
        }
        employers.forEach { employer ->
            var expected by remember(employer.id, month) { mutableStateOf("計算中") }
            LaunchedEffect(employer.id, month) {
                val result = repository.monthExpected(employer.id, month)
                expected = "預期工時 ${result.hours}  收入 ${Money.format(result.hourlyIncomeCents + result.allowanceCents)}  MPF ${Money.format(result.mpfCents)}  估計實收 ${Money.format(result.netEstimateCents)}"
            }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(employer.name, style = MaterialTheme.typography.titleMedium)
                    Text(expected, color = Color(0xFFBDBDBD))
                }
            }
        }
        payslips.forEach { slip ->
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${slip.periodStart} 至 ${slip.periodEnd}", style = MaterialTheme.typography.titleMedium)
                    Text("實收 ${Money.format(slip.netCents)}  MPF ${Money.format(slip.mpfEmployeeCents)}  稅 ${Money.format(slip.taxCents)}", color = Color(0xFFBDBDBD))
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
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(capture.title)
            Text(capture.text, color = Color(0xFFBDBDBD))
            Text(capture.amountCents?.let { Money.format(it, capture.currency) } ?: "金額未明")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(account.name, style = MaterialTheme.typography.titleMedium)
        Text("$label ${Money.format(account.balanceCents, account.currency)}")
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun ShiftDialog(
    employers: List<EmployerEntity>,
    initial: ShiftEntity?,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (ShiftEntity) -> Unit,
) {
    var date by remember { mutableStateOf(initial?.date?.let(LocalDate::parse) ?: defaultDate) }
    var start by remember { mutableIntStateOf(initial?.startHour ?: 10) }
    var end by remember { mutableIntStateOf(initial?.endHour ?: 19) }
    var title by remember { mutableStateOf(initial?.title ?: "返工") }
    var mealPaid by remember { mutableStateOf(initial?.mealPaid ?: false) }
    var rate by remember { mutableStateOf(initial?.hourlyRateCents?.let { Money.centsToPlain(it) } ?: employers.firstOrNull()?.lastHourlyRateCents?.takeIf { it > 0 }?.let { Money.centsToPlain(it) } ?: "") }
    var allowance by remember { mutableStateOf(initial?.allowanceCents?.let { Money.centsToPlain(it) } ?: "0") }
    val employerId = initial?.employerId ?: employers.firstOrNull()?.id ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新增更份" else "修改更份") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(date) { date = it }
                HourField("返工", start) { start = it }
                HourField("收工", end) { end = it }
                OutlinedTextField(title, { title = it }, label = { Text("標題") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(rate, { rate = it }, label = { Text("時薪") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(allowance, { allowance = it }, label = { Text("其他津貼") }, modifier = Modifier.fillMaxWidth())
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
                        date = date.toString(),
                        startHour = start,
                        endHour = end,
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
private fun EventDialog(
    initial: EventEntity?,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (EventEntity) -> Unit,
) {
    val initialDateTime = initial?.dateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        ?: defaultDate.atTime(LocalTime.now().withMinute(0).withSecond(0).withNano(0))
    var date by remember { mutableStateOf(initialDateTime.toLocalDate()) }
    var time by remember { mutableStateOf(initialDateTime.toLocalTime().withSecond(0).withNano(0)) }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "聚會") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var yearly by remember { mutableStateOf(initial?.yearlyRepeat ?: false) }
    var remind by remember { mutableStateOf(initial?.remind ?: (category == "生日")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新增事件" else "修改事件") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(date) { date = it }
                TimeField(time) { time = it }
                OutlinedTextField(title, { title = it }, label = { Text("標題") }, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LedgerRepository.eventCategories.forEach {
                        FilterChip(category == it, {
                            category = it
                            if (it == "生日") {
                                yearly = true
                                remind = true
                            }
                        }, label = { Text(it) })
                    }
                }
                OutlinedTextField(notes, { notes = it }, label = { Text("備註") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(yearly, { yearly = it }); Text("每年重複") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(remind, { remind = it }); Text("提醒") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    EventEntity(
                        id = initial?.id ?: 0,
                        dateTime = LocalDateTime.of(date, time).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                        title = title,
                        category = category,
                        notes = notes,
                        yearlyRepeat = yearly,
                        remind = remind,
                    ),
                )
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun TxDialog(accounts: List<AccountEntity>, onDismiss: () -> Unit, onSave: (TxEntity) -> Unit) {
    val zone = java.time.ZoneId.of("Asia/Hong_Kong")
    val now = LocalDateTime.now(zone)
    var amount by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TxType.EXPENSE) }
    var accountId by remember { mutableStateOf(accounts.firstOrNull()?.id ?: 0L) }
    var counterId by remember { mutableStateOf(accounts.getOrNull(1)?.id ?: accounts.firstOrNull()?.id) }
    var category by remember { mutableStateOf("其他") }
    var merchant by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(now.toLocalDate()) }
    var time by remember { mutableStateOf(now.toLocalTime().withSecond(0).withNano(0)) }
    val accountName = accounts.firstOrNull { it.id == accountId }?.name.orEmpty()
    val counterName = accounts.firstOrNull { it.id == counterId }?.name.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手動記帳") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TxType.EXPENSE, TxType.INCOME, TxType.TRANSFER).forEach { option ->
                        val selected = type == option
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color.White else Color(0xFF2A2A2A))
                                .clickable { type = option }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(option.name, color = if (selected) Color.Black else Color.White)
                        }
                    }
                }
                OutlinedTextField(amount, { amount = it }, label = { Text("金額") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(merchant, { merchant = it }, label = { Text("商戶／備註") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                DateField(date) { date = it }
                TimeField(time) { time = it }
                SelectField("戶口", accountName, accounts.map { it.name }) { name ->
                    accountId = accounts.first { it.name == name }.id
                }
                if (type == TxType.TRANSFER) {
                    SelectField("轉入戶口", counterName, accounts.map { it.name }) { name ->
                        counterId = accounts.first { it.name == name }.id
                    }
                } else {
                    SelectField("類別", category, LedgerRepository.categories) { category = it }
                }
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
                        occurredAt = LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli(),
                    ),
                )
            }) { Text("入帳") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun SelectField(label: String, value: String, options: List<String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text("$label  $value")
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    options.forEach { option ->
                        val selected = option == value
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color.White else Color(0xFF2A2A2A))
                                .clickable {
                                    onSelect(option)
                                    open = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(option, color = if (selected) Color.Black else Color.White)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("取消") } },
        )
    }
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
                OutlinedTextField(name, { name = it }, label = { Text("名稱") }, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountKind.entries.forEach { FilterChip(kind == it, { kind = it }, label = { Text(it.name) }) }
                }
                OutlinedTextField(balance, { balance = it }, label = { Text("起始結餘／欠款") }, modifier = Modifier.fillMaxWidth())
                if (kind == AccountKind.CREDIT_CARD) {
                    Text("發卡機構")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LedgerRepository.cardIssuers.forEach { FilterChip(issuer == it, { issuer = it }, label = { Text(it) }) }
                    }
                    OutlinedTextField(last4, { last4 = it }, label = { Text("尾數") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(limit, { limit = it }, label = { Text("信用額") }, modifier = Modifier.fillMaxWidth())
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("名稱") }, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PayCycle.entries.forEach { FilterChip(cycle == it, { cycle = it }, label = { Text(it.name) }) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.filter { it.kind == AccountKind.BANK }.forEach {
                        FilterChip(accountId == it.id, { accountId = it.id }, label = { Text(it.name) })
                    }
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
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    employers.forEach { FilterChip(employerId == it.id, { employerId = it.id }, label = { Text(it.name) }) }
                }
                OutlinedTextField(hours, { hours = it }, label = { Text("總工時") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(income, { income = it }, label = { Text("時薪收入") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(allowance, { allowance = it }, label = { Text("津貼") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(otherIncome, { otherIncome = it }, label = { Text("其他收入") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(mpf, { mpf = it }, label = { Text("強積金") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tax, { tax = it }, label = { Text("稅") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(otherDeduction, { otherDeduction = it }, label = { Text("其他扣減") }, modifier = Modifier.fillMaxWidth())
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

@Composable
private fun DateField(value: LocalDate, onChange: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text("日期  ${value.format(DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH))}")
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = value.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text("確定") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("取消") } },
        ) {
            DatePicker(state)
        }
    }
}

@Composable
private fun HourField(label: String, value: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text("$label  ${value}:00")
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (0..23).forEach { hour ->
                        FilterChip(value == hour, {
                            onChange(hour)
                            open = false
                        }, label = { Text("$hour:00") })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun TimeField(value: LocalTime, onChange: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text("時間  ${value.format(DateTimeFormatter.ofPattern("HH:mm"))}")
    }
    if (open) {
        val state = rememberTimePickerState(initialHour = value.hour, initialMinute = value.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("時間") },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(LocalTime.of(state.hour, state.minute))
                    open = false
                }) { Text("確定") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("取消") } },
        )
    }
}

private fun dayOrdinal(day: Int): String {
    val suffix = when {
        day % 100 in 11..13 -> "th"
        day % 10 == 1 -> "st"
        day % 10 == 2 -> "nd"
        day % 10 == 3 -> "rd"
        else -> "th"
    }
    return "$day$suffix"
}

private fun shareText(context: android.content.Context, filename: String, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, filename)
        putExtra(Intent.EXTRA_TEXT, content)
    }
    context.startActivity(Intent.createChooser(intent, filename))
}
