@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.allinus.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.allinus.data.AccountEntity
import app.allinus.data.AccountKind
import app.allinus.data.CaptureEntity
import app.allinus.data.EmployerEntity
import app.allinus.data.EventEntity
import app.allinus.data.InstallmentEntity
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
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HkZone: ZoneId = ZoneId.of("Asia/Hong_Kong")
private val MonthFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
private val DayMonthFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val FullDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val CardColor = Color(0xFF1C1C1C)
private val Muted = Color(0xFFBDBDBD)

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
                UiText("$$ all in us", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onUnlock) { UiText("解鎖") }
            }
            return@AllInUsTheme
        }

        var tab by remember { mutableIntStateOf(0) }
        val tabs = listOf("今日", "返工", "事件", "帳目", "人工")
        val icons = listOf(Icons.Outlined.Home, Icons.Outlined.Work, Icons.Outlined.Event, Icons.Outlined.AccountBalanceWallet, Icons.Outlined.Payments)
        Scaffold(
            containerColor = Color.Black,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF121212)) {
                    tabs.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icons[index], contentDescription = label, modifier = Modifier.size(26.dp)) },
                            label = { UiText(label) },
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
    var month by remember { mutableStateOf(YearMonth.now(HkZone)) }
    var selected by remember { mutableStateOf(LocalDate.now(HkZone)) }
    var drag by remember { mutableFloatStateOf(0f) }
    var shiftForm by remember { mutableStateOf<ShiftEntity?>(null) }
    var showShift by remember { mutableStateOf(false) }
    var eventForm by remember { mutableStateOf<EventEntity?>(null) }
    var showEvent by remember { mutableStateOf(false) }
    var pendingShiftDelete by remember { mutableStateOf<ShiftEntity?>(null) }
    var pendingEventDelete by remember { mutableStateOf<EventEntity?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val today = LocalDate.now(HkZone)
    val marked = remember(shifts, events) {
        shifts.map { it.date }.toSet() + events.map { it.dateTime.take(10) }.toSet()
    }
    val dayShifts = shifts.filter { it.date == selected.toString() }.sortedBy { it.startHour }
    val dayEvents = events.filter { it.dateTime.startsWith(selected.toString()) }.sortedBy { it.dateTime }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            UiText(month.format(MonthFormat), style = MaterialTheme.typography.headlineSmall)
            if (selected != today || month != YearMonth.from(today)) {
                TextButton(onClick = {
                    month = YearMonth.from(today)
                    selected = today
                }) { UiText("今日") }
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF141414))
                .pointerInput(month) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val next = when {
                                drag > 80f -> month.minusMonths(1)
                                drag < -80f -> month.plusMonths(1)
                                else -> null
                            }
                            if (next != null) {
                                month = next
                                selected = next.atDay(selected.dayOfMonth.coerceAtMost(next.lengthOfMonth()))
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
                    UiText(label, Modifier.weight(1f), textAlign = TextAlign.Center, color = Muted)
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
                        Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                            if (day in 1..days) {
                                val date = month.atDay(day)
                                val isSelected = date == selected
                                val isToday = date == today
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else Color.Transparent)
                                        .then(if (isToday && !isSelected) Modifier.border(1.dp, Color.White, CircleShape) else Modifier)
                                        .clickable { selected = date },
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    UiText(
                                        day.toString(),
                                        color = if (isSelected) Color.Black else Color.White,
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
            UiText(selected.format(DayMonthFormat), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { shiftForm = null; showShift = true }) { UiText("新增更份") }
                Button(onClick = { eventForm = null; showEvent = true }) { UiText("新增事件") }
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
            onDelete = shiftForm?.let { shift -> { pendingShiftDelete = shift; showShift = false } },
        ) { shift ->
            scope.launch { repository.saveShift(shift) }
            showShift = false
        }
    }
    if (showEvent) {
        EventDialog(
            initial = eventForm,
            defaultDate = selected,
            onDismiss = { showEvent = false },
            onDelete = eventForm?.let { event -> { pendingEventDelete = event; showEvent = false } },
        ) { event ->
            scope.launch {
                repository.saveEvent(event)
                ReminderScheduler.rescheduleAll(context)
            }
            showEvent = false
        }
    }
    pendingShiftDelete?.let { shift ->
        ConfirmDelete(
            message = "刪除呢更？",
            onDismiss = { pendingShiftDelete = null },
            onConfirm = {
                scope.launch { repository.deleteShift(shift.id) }
                pendingShiftDelete = null
            },
        )
    }
    pendingEventDelete?.let { event ->
        ConfirmDelete(
            message = "刪除呢個事件？",
            onDismiss = { pendingEventDelete = null },
            onConfirm = {
                scope.launch {
                    repository.deleteEvent(event.id)
                    ReminderScheduler.rescheduleAll(context)
                }
                pendingEventDelete = null
            },
        )
    }
}

@Composable
private fun AgendaCard(time: String, title: String, detail: String, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            UiText(time, color = Muted, modifier = Modifier.padding(top = 2.dp))
            Column {
                UiText(title, style = MaterialTheme.typography.titleMedium)
                UiText(detail, color = Muted)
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
    var pendingDelete by remember { mutableStateOf<ShiftEntity?>(null) }
    val scope = rememberCoroutineScope()
    val today = LocalDate.now(HkZone).toString()
    val upcoming = shifts.filter { it.date >= today }.sortedWith(compareBy({ it.date }, { it.startHour }))
    val past = shifts.filter { it.date < today }.sortedWith(compareByDescending<ShiftEntity> { it.date }.thenByDescending { it.startHour })
    Column(Modifier.padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            UiText("返工", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = { editing = null; showForm = true }) { UiText("新增更份") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            if (upcoming.isNotEmpty()) {
                item { SectionTitle("之後") }
                items(upcoming) { shift -> ShiftCard(shift, onOpen = { editing = shift; showForm = true }) }
            }
            if (past.isNotEmpty()) {
                item { SectionTitle("之前") }
                items(past) { shift -> ShiftCard(shift, onOpen = { editing = shift; showForm = true }) }
            }
        }
    }
    if (showForm) {
        ShiftDialog(
            employers = employers,
            initial = editing,
            defaultDate = LocalDate.now(HkZone),
            onDismiss = { showForm = false },
            onDelete = editing?.let { shift -> { pendingDelete = shift; showForm = false } },
        ) { shift ->
            scope.launch { repository.saveShift(shift) }
            showForm = false
        }
    }
    pendingDelete?.let { shift ->
        ConfirmDelete(
            message = "刪除呢更？",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                scope.launch { repository.deleteShift(shift.id) }
                pendingDelete = null
            },
        )
    }
}

@Composable
private fun ShiftCard(shift: ShiftEntity, onOpen: () -> Unit) {
    val paid = WorkMath.paidHours(shift.startHour, shift.endHour, shift.mealPaid)
    val pay = WorkMath.shiftPayCents(paid, shift.hourlyRateCents, shift.allowanceCents)
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                UiText(formatIsoDate(shift.date), style = MaterialTheme.typography.titleMedium)
                UiText(Money.format(pay), style = MaterialTheme.typography.titleMedium)
            }
            UiText(shift.title, color = Color.White)
            UiText("${shift.startHour}:00-${shift.endHour}:00  有薪 ${paid} 小時  時薪 ${Money.format(shift.hourlyRateCents)}", color = Muted)
            UiText(if (shift.mealPaid) "有飯鐘錢" else "冇飯鐘錢", color = Muted)
        }
    }
}

@Composable
private fun EventsScreen(repository: LedgerRepository) {
    val events by repository.events.collectAsState(emptyList())
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EventEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<EventEntity?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val today = LocalDate.now(HkZone).toString()
    val birthdays = events.filter { it.category == "生日" || it.yearlyRepeat }.sortedBy { it.dateTime.substring(5) }
    val others = events.filter { it.category != "生日" && !it.yearlyRepeat }
    val upcoming = others.filter { it.dateTime.take(10) >= today }.sortedBy { it.dateTime }
    val past = others.filter { it.dateTime.take(10) < today }.sortedByDescending { it.dateTime }
    Column(Modifier.padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            UiText("事件", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = { editing = null; showForm = true }) { UiText("新增事件") }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            if (birthdays.isNotEmpty()) {
                item { SectionTitle("生日") }
                items(birthdays) { event -> EventCard(event) { editing = event; showForm = true } }
            }
            if (upcoming.isNotEmpty()) {
                item { SectionTitle("之後") }
                items(upcoming) { event -> EventCard(event) { editing = event; showForm = true } }
            }
            if (past.isNotEmpty()) {
                item { SectionTitle("之前") }
                items(past) { event -> EventCard(event) { editing = event; showForm = true } }
            }
        }
    }
    if (showForm) {
        EventDialog(
            editing,
            LocalDate.now(HkZone),
            onDismiss = { showForm = false },
            onDelete = editing?.let { event -> { pendingDelete = event; showForm = false } },
        ) { event ->
            scope.launch {
                repository.saveEvent(event)
                ReminderScheduler.rescheduleAll(context)
            }
            showForm = false
        }
    }
    pendingDelete?.let { event ->
        ConfirmDelete(
            message = "刪除呢個事件？",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                scope.launch {
                    repository.deleteEvent(event.id)
                    ReminderScheduler.rescheduleAll(context)
                }
                pendingDelete = null
            },
        )
    }
}

@Composable
private fun EventCard(event: EventEntity, onOpen: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            UiText(event.title, style = MaterialTheme.typography.titleMedium)
            UiText(formatEventWhen(event.dateTime), color = Muted)
            UiText(event.category, color = Muted)
            if (event.notes.isNotBlank()) UiText(event.notes)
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
    var editingTx by remember { mutableStateOf<TxEntity?>(null) }
    var showAccount by remember { mutableStateOf(false) }
    var openedAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var showSources by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<TxEntity?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val month = YearMonth.now(HkZone)
    var listenerOn by remember { mutableStateOf(notificationAccessGranted(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) listenerOn = notificationAccessGranted(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (text.isNotBlank()) scope.launch { repository.importBackup(text) }
    }
    val monthTx = txs.filter {
        YearMonth.from(Instant.ofEpochMilli(it.occurredAt).atZone(HkZone).toLocalDate()) == month
    }
    val income = monthTx.filter { it.type == TxType.INCOME }.sumOf { it.amountCents }
    val expense = monthTx.filter { it.type == TxType.EXPENSE }.sumOf { it.amountCents }
    val recent = txs.take(30)
    val grouped = recent.groupBy { Instant.ofEpochMilli(it.occurredAt).atZone(HkZone).toLocalDate() }
    LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                UiText("帳目", style = MaterialTheme.typography.headlineSmall)
                OutlinedButton(onClick = { showMore = true }) { UiText("更多") }
            }
            Spacer(Modifier.height(8.dp))
            UiText(month.format(MonthFormat), color = Muted)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    UiText("本月收入", color = Muted)
                    UiText(Money.format(income), style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f)) {
                    UiText("本月支出", color = Muted)
                    UiText(Money.format(expense), style = MaterialTheme.typography.titleLarge)
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { editingTx = null; showTx = true }) { UiText("手動記帳") }
        }
        if (pending.isNotEmpty()) {
            item { SectionTitle("待確認") }
            items(pending) { PendingRow(repository, it, accounts) }
        }
        item { SectionTitle("戶口") }
        items(accounts.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { account ->
                    AccountTile(account, Modifier.weight(1f)) { openedAccount = account }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (recent.isNotEmpty()) {
            item { SectionTitle("最近交易") }
            grouped.forEach { (date, dayTx) ->
                item { UiText(date.format(FullDateFormat), color = Muted, modifier = Modifier.padding(top = 4.dp)) }
                items(dayTx) { tx ->
                    TxCard(tx, accounts) { editingTx = tx; showTx = true }
                }
            }
        }
    }
    if (showMore) {
        AppDialog(
            title = "更多",
            onDismiss = { showMore = false },
            confirmLabel = "關閉",
            onConfirm = { showMore = false },
            dismissLabel = null,
        ) {
            MoreTile("新增戶口") { showMore = false; showAccount = true }
            MoreTile(if (listenerOn) "通知存取" else "開啟通知存取") {
                showMore = false
                onOpenNotificationAccess()
            }
            MoreTile("通知來源") { showMore = false; showSources = true }
            MoreTile("匯出 CSV") {
                showMore = false
                scope.launch { shareText(context, "allinus-ledger.csv", repository.exportCsv()) }
            }
            MoreTile("匯出備份") {
                showMore = false
                scope.launch { shareText(context, "allinus-backup.json", repository.exportBackup()) }
            }
            MoreTile("匯入備份") {
                showMore = false
                importLauncher.launch("application/json")
            }
        }
    }
    if (showTx) {
        TxDialog(
            accounts = accounts,
            initial = editingTx,
            onDismiss = { showTx = false; editingTx = null },
            onDelete = editingTx?.let { tx -> { pendingDelete = tx } },
        ) { tx ->
            scope.launch {
                if (tx.id == 0L) repository.postTransaction(tx) else repository.updateTransaction(tx)
            }
            showTx = false
            editingTx = null
        }
    }
    if (showAccount) {
        AccountDialog(onDismiss = { showAccount = false }) { account ->
            scope.launch { repository.saveAccount(account) }
            showAccount = false
        }
    }
    openedAccount?.let { account ->
        val live = accounts.firstOrNull { it.id == account.id } ?: account
        AccountDetailDialog(
            account = live,
            transactions = txs.filter { it.accountId == live.id || it.counterAccountId == live.id },
            accounts = accounts,
            installments = installments.filter { it.accountId == live.id },
            onDismiss = { openedAccount = null },
            onSave = { name, balance ->
                scope.launch {
                    repository.saveAccount(live.copy(name = name))
                    repository.reconcileBalance(live.id, balance, "餘額校正")
                }
                openedAccount = null
            },
            onOpenTx = { tx ->
                openedAccount = null
                editingTx = tx
                showTx = true
            },
        )
    }
    if (showSources) {
        SourcesDialog(sources, onDismiss = { showSources = false }) { source, enabled ->
            scope.launch { repository.setSourceEnabled(source.packageName, enabled) }
        }
    }
    pendingDelete?.let { tx ->
        ConfirmDelete(
            message = "刪除呢筆交易？",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                scope.launch { repository.deleteTransaction(tx.id) }
                pendingDelete = null
                showTx = false
                editingTx = null
            },
        )
    }
}

@Composable
private fun AccountTile(account: AccountEntity, modifier: Modifier, onOpen: () -> Unit) {
    val credit = account.kind == AccountKind.CREDIT_CARD
    Card(
        modifier.clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            UiText(account.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            UiText(if (credit) "欠款" else "結餘", color = Muted, style = MaterialTheme.typography.bodySmall)
            UiText(
                Money.format(account.balanceCents, account.currency),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun TxCard(tx: TxEntity, accounts: List<AccountEntity>, onOpen: () -> Unit) {
    val account = accounts.firstOrNull { it.id == tx.accountId }?.name ?: ""
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                UiText("${tx.category}  ${tx.merchant}".trim())
                UiText("$account  ${tx.type}", color = Muted)
                UiText(formatInstant(tx.occurredAt), color = Muted)
            }
            UiText(displayAmount(tx), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun PendingRow(repository: LedgerRepository, capture: CaptureEntity, accounts: List<AccountEntity>) {
    val scope = rememberCoroutineScope()
    var accountName by remember(capture.id) {
        mutableStateOf(accounts.firstOrNull { it.id == capture.suggestedAccountId }?.name ?: accounts.firstOrNull()?.name.orEmpty())
    }
    var category by remember(capture.id) { mutableStateOf("其他") }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = CardColor), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            UiText(capture.title)
            UiText(capture.text, color = Muted)
            UiText(capture.amountCents?.let { Money.format(it, capture.currency) } ?: "金額未明")
            SelectField("戶口", accountName, accounts.map { it.name }) { accountName = it }
            SelectField("類別", category, LedgerRepository.categories) { category = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val accountId = accounts.firstOrNull { it.name == accountName }?.id ?: return@Button
                    scope.launch { repository.confirmCapture(capture, accountId, category) }
                }) { UiText("入帳") }
                TextButton(onClick = { scope.launch { repository.ignoreCapture(capture) } }) { UiText("忽略") }
            }
        }
    }
}

@Composable
private fun AccountDetailDialog(
    account: AccountEntity,
    transactions: List<TxEntity>,
    accounts: List<AccountEntity>,
    installments: List<InstallmentEntity>,
    onDismiss: () -> Unit,
    onSave: (String, Long) -> Unit,
    onOpenTx: (TxEntity) -> Unit,
) {
    var name by remember(account.id) { mutableStateOf(account.name) }
    var balance by remember(account.id) { mutableStateOf(Money.centsToPlain(account.balanceCents)) }
    val credit = account.kind == AccountKind.CREDIT_CARD
    AppDialog(
        title = account.name,
        onDismiss = onDismiss,
        confirmLabel = "儲存",
        onConfirm = {
            val cents = Money.parseToCents(balance) ?: return@AppDialog
            onSave(name.trim().ifBlank { account.name }, cents)
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF2A2A2A))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            UiText(if (credit) "欠款" else "結餘", color = Muted)
            UiText(Money.format(account.balanceCents, account.currency), style = MaterialTheme.typography.headlineSmall)
        }
        if (credit) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBlock("額度", Money.format(account.creditLimitCents ?: 0), Modifier.weight(1f))
                StatBlock("可用", Money.format(account.availableCreditCents ?: 0), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatBlock("待入賬", Money.format(account.pendingCents), Modifier.weight(1f))
                StatBlock("應繳", Money.format(account.statementDueCents ?: 0), Modifier.weight(1f))
            }
            account.statementDueDate?.let { StatBlock("到期", formatIsoDate(it), Modifier.fillMaxWidth()) }
            installments.forEach { plan ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF2A2A2A))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    UiText(plan.name, style = MaterialTheme.typography.titleMedium)
                    UiText("剩餘 ${plan.totalPeriods - plan.paidPeriods} 期", color = Muted)
                    UiText(Money.format(plan.remainingCents), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        PlainField(name, { name = it }, "名稱")
        NumberField(balance, { balance = it }, if (credit) "欠款" else "結餘")
        if (transactions.isNotEmpty()) {
            UiText("最近交易", color = Muted, modifier = Modifier.padding(top = 4.dp))
            transactions.take(20).forEach { tx ->
                TxCard(tx, accounts) { onOpenTx(tx) }
            }
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF2A2A2A))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        UiText(label, color = Muted, style = MaterialTheme.typography.bodySmall)
        UiText(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SectionTitle(text: String) {
    UiText(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun ShiftDialog(
    employers: List<EmployerEntity>,
    initial: ShiftEntity?,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (ShiftEntity) -> Unit,
) {
    var date by remember { mutableStateOf(initial?.date?.let(LocalDate::parse) ?: defaultDate) }
    var start by remember { mutableIntStateOf(initial?.startHour ?: 10) }
    var end by remember { mutableIntStateOf(initial?.endHour ?: 19) }
    var title by remember { mutableStateOf(initial?.title ?: "返工") }
    var mealPaid by remember { mutableStateOf(initial?.mealPaid ?: false) }
    var rate by remember { mutableStateOf(initial?.hourlyRateCents?.let { Money.centsToPlain(it) } ?: employers.firstOrNull()?.lastHourlyRateCents?.takeIf { it > 0 }?.let { Money.centsToPlain(it) } ?: "") }
    var allowance by remember { mutableStateOf(initial?.allowanceCents?.let { Money.centsToPlain(it) } ?: "0.00") }
    var employerId by remember { mutableStateOf(initial?.employerId ?: employers.firstOrNull()?.id ?: 0L) }
    val employerName = employers.firstOrNull { it.id == employerId }?.name.orEmpty()
    AppDialog(
        title = if (initial == null) "新增更份" else "修改更份",
        onDismiss = onDismiss,
        confirmLabel = "儲存",
        onConfirm = {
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
        },
    ) {
        if (employers.isNotEmpty()) {
            SelectField("僱主", employerName, employers.map { it.name }) { name ->
                employerId = employers.first { it.name == name }.id
            }
        }
        DateField(date) { date = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HourField("返工", start, Modifier.weight(1f)) { start = it }
            HourField("收工", end, Modifier.weight(1f)) { end = it }
        }
        PlainField(title, { title = it }, "標題")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(rate, { rate = it }, "時薪", Modifier.weight(1f))
            NumberField(allowance, { allowance = it }, "其他津貼", Modifier.weight(1f))
        }
        CheckRow("有飯鐘錢", mealPaid) { mealPaid = it }
        if (onDelete != null) TextButton(onClick = onDelete) { UiText("刪除") }
    }
}

@Composable
private fun EventDialog(
    initial: EventEntity?,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (EventEntity) -> Unit,
) {
    val initialDateTime = initial?.dateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        ?: defaultDate.atTime(LocalTime.now(HkZone).withSecond(0).withNano(0))
    var date by remember { mutableStateOf(initialDateTime.toLocalDate()) }
    var time by remember { mutableStateOf(initialDateTime.toLocalTime().withSecond(0).withNano(0)) }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "聚會") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var yearly by remember { mutableStateOf(initial?.yearlyRepeat ?: false) }
    var remind by remember { mutableStateOf(initial?.remind ?: (category == "生日")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { UiText(if (initial == null) "新增事件" else "修改事件") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField(date) { date = it }
                TimeField(time) { time = it }
                OutlinedTextField(title, { title = it }, label = { UiText("標題") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                SelectField("類別", category, LedgerRepository.eventCategories) {
                    category = it
                    if (it == "生日") {
                        yearly = true
                        remind = true
                    }
                }
                OutlinedTextField(notes, { notes = it }, label = { UiText("備註") }, modifier = Modifier.fillMaxWidth())
                CheckRow("每年重複", yearly) { yearly = it }
                CheckRow("提醒", remind) { remind = it }
                if (onDelete != null) TextButton(onClick = onDelete) { UiText("刪除") }
            }
        },
        confirmButton = {
            Button(onClick = {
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
            }) { UiText("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { UiText("取消") } },
    )
}

@Composable
private fun TxDialog(
    accounts: List<AccountEntity>,
    initial: TxEntity?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onSave: (TxEntity) -> Unit,
) {
    val now = LocalDateTime.now(HkZone)
    val initialWhen = initial?.occurredAt?.let { Instant.ofEpochMilli(it).atZone(HkZone).toLocalDateTime() } ?: now
    var amount by remember { mutableStateOf(initial?.amountCents?.let { Money.centsToPlain(kotlin.math.abs(it)) } ?: "") }
    var type by remember { mutableStateOf(initial?.type?.takeIf { it != TxType.ADJUSTMENT } ?: TxType.EXPENSE) }
    var accountId by remember { mutableStateOf(initial?.accountId ?: accounts.firstOrNull()?.id ?: 0L) }
    var counterId by remember { mutableStateOf(initial?.counterAccountId ?: accounts.getOrNull(1)?.id ?: accounts.firstOrNull()?.id) }
    var category by remember { mutableStateOf(initial?.category ?: "其他") }
    var merchant by remember { mutableStateOf(initial?.merchant ?: "") }
    var date by remember { mutableStateOf(initialWhen.toLocalDate()) }
    var time by remember { mutableStateOf(initialWhen.toLocalTime().withSecond(0).withNano(0)) }
    val accountName = accounts.firstOrNull { it.id == accountId }?.name.orEmpty()
    val counterName = accounts.firstOrNull { it.id == counterId }?.name.orEmpty()
    val editingAdjustment = initial?.type == TxType.ADJUSTMENT
    AppDialog(
        title = if (initial == null) "手動記帳" else "修改交易",
        onDismiss = onDismiss,
        confirmLabel = if (initial == null) "入帳" else "儲存",
        onConfirm = {
            val cents = Money.parseToCents(amount) ?: return@AppDialog
            val signed = if (editingAdjustment && (initial?.amountCents ?: 0) < 0) -kotlin.math.abs(cents) else cents
            onSave(
                TxEntity(
                    id = initial?.id ?: 0,
                    type = if (editingAdjustment) TxType.ADJUSTMENT else type,
                    amountCents = signed,
                    currency = initial?.currency ?: "HKD",
                    accountId = accountId,
                    counterAccountId = if (type == TxType.TRANSFER) counterId else null,
                    category = if (type == TxType.TRANSFER) "轉帳" else category,
                    merchant = merchant,
                    note = initial?.note ?: "",
                    occurredAt = LocalDateTime.of(date, time).atZone(HkZone).toInstant().toEpochMilli(),
                    sourcePackage = initial?.sourcePackage,
                    sourceKey = initial?.sourceKey,
                    payslipId = initial?.payslipId,
                ),
            )
        },
    ) {
        if (!editingAdjustment) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TxType.EXPENSE, TxType.INCOME, TxType.TRANSFER).forEach { option ->
                    val selected = type == option
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) Color.White else Color(0xFF2A2A2A))
                            .clickable { type = option }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        UiText(option.name, color = if (selected) Color.Black else Color.White)
                    }
                }
            }
        }
        NumberField(amount, { amount = it }, "金額")
        PlainField(merchant, { merchant = it }, "商戶／備註")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DateField(date, Modifier.weight(1f)) { date = it }
            TimeField(time, Modifier.weight(1f)) { time = it }
        }
        SelectField("戶口", accountName, accounts.map { it.name }) { name ->
            accountId = accounts.first { it.name == name }.id
        }
        if (type == TxType.TRANSFER) {
            SelectField("轉入戶口", counterName, accounts.map { it.name }) { name ->
                counterId = accounts.first { it.name == name }.id
            }
        } else if (!editingAdjustment) {
            SelectField("類別", category, LedgerRepository.categories) { category = it }
        }
        if (onDelete != null) TextButton(onClick = onDelete) { UiText("刪除") }
    }
}

@Composable
private fun SelectField(label: String, value: String, options: List<String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DialogField(label, value.ifBlank { "—" }, onClick = { open = true })
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { UiText(label) },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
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
                            UiText(option, color = if (selected) Color.Black else Color.White)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { UiText("取消") } },
        )
    }
}

@Composable
private fun AccountDialog(onDismiss: () -> Unit, onSave: (AccountEntity) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(AccountKind.BANK) }
    var balance by remember { mutableStateOf("0.00") }
    var issuer by remember { mutableStateOf(LedgerRepository.cardIssuers.first()) }
    var last4 by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { UiText("新增戶口") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { UiText("名稱") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                SelectField("種類", kindLabel(kind), AccountKind.entries.map { kindLabel(it) }) { label ->
                    kind = AccountKind.entries.first { kindLabel(it) == label }
                }
                OutlinedTextField(balance, { balance = it }, label = { UiText("起始結餘／欠款") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (kind == AccountKind.CREDIT_CARD) {
                    SelectField("發卡機構", issuer, LedgerRepository.cardIssuers) { issuer = it }
                    OutlinedTextField(last4, { last4 = it }, label = { UiText("尾數") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(limit, { limit = it }, label = { UiText("信用額") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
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
            }) { UiText("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { UiText("取消") } },
    )
}

@Composable
private fun PayScreen(repository: LedgerRepository) {
    val employers by repository.employers.collectAsState(emptyList())
    val payslips by repository.payslips.collectAsState(emptyList())
    val accounts by repository.accounts.collectAsState(emptyList())
    var showEmployer by remember { mutableStateOf(false) }
    var editingEmployer by remember { mutableStateOf<EmployerEntity?>(null) }
    var showPayslip by remember { mutableStateOf(false) }
    var openedSlip by remember { mutableStateOf<PayslipEntity?>(null) }
    val scope = rememberCoroutineScope()
    val month = YearMonth.now(HkZone)
    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            UiText("人工", style = MaterialTheme.typography.headlineSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { editingEmployer = null; showEmployer = true }) { UiText("新增僱主") }
                Button(onClick = { showPayslip = true }, enabled = employers.isNotEmpty()) { UiText("新增糧單") }
            }
        }
        employers.forEach { employer ->
            var expected by remember(employer.id, month) { mutableStateOf<List<String>>(emptyList()) }
            var net by remember(employer.id, month) { mutableStateOf("") }
            LaunchedEffect(employer.id, month) {
                val result = repository.monthExpected(employer.id, month)
                expected = listOf(
                    "預期工時 ${result.hours}",
                    "收入 ${Money.format(result.hourlyIncomeCents + result.allowanceCents)}",
                    "MPF ${Money.format(result.mpfCents)}",
                )
                net = Money.format(result.netEstimateCents)
            }
            Card(
                Modifier.fillMaxWidth().clickable { editingEmployer = employer; showEmployer = true },
                colors = CardDefaults.cardColors(containerColor = CardColor),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    UiText(employer.name, style = MaterialTheme.typography.titleMedium)
                    expected.forEach { UiText(it, color = Muted) }
                    UiText("估計實收", color = Muted)
                    UiText(net, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        payslips.forEach { slip ->
            Card(
                Modifier.fillMaxWidth().clickable { openedSlip = slip },
                colors = CardDefaults.cardColors(containerColor = CardColor),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    UiText("${formatIsoDate(slip.periodStart)} 至 ${formatIsoDate(slip.periodEnd)}", style = MaterialTheme.typography.titleMedium)
                    UiText("出糧 ${formatIsoDate(slip.payDate)}", color = Muted)
                    UiText("實收 ${Money.format(slip.netCents)}", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (showEmployer) {
        EmployerDialog(accounts, editingEmployer, onDismiss = { showEmployer = false }) {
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
    openedSlip?.let { slip ->
        val employer = employers.firstOrNull { it.id == slip.employerId }?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { openedSlip = null },
            title = { UiText("糧單") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    UiText(employer, style = MaterialTheme.typography.titleMedium)
                    UiText("${formatIsoDate(slip.periodStart)} 至 ${formatIsoDate(slip.periodEnd)}", color = Muted)
                    UiText("出糧 ${formatIsoDate(slip.payDate)}", color = Muted)
                    UiText("總工時 ${slip.hours}")
                    UiText("時薪收入 ${Money.format(slip.hourlyIncomeCents)}")
                    UiText("津貼 ${Money.format(slip.allowanceCents)}")
                    UiText("其他收入 ${Money.format(slip.otherIncomeCents)}")
                    UiText("強積金 ${Money.format(slip.mpfEmployeeCents)}")
                    UiText("稅 ${Money.format(slip.taxCents)}")
                    UiText("其他扣減 ${Money.format(slip.otherDeductionCents)}")
                    UiText("實收 ${Money.format(slip.netCents)}", style = MaterialTheme.typography.titleLarge)
                }
            },
            confirmButton = { TextButton(onClick = { openedSlip = null }) { UiText("關閉") } },
        )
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
        title = { UiText("通知來源") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sources.forEach { source ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        UiText(source.label)
                        Switch(checked = source.enabled, onCheckedChange = { onToggle(source, it) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { UiText("完成") } },
    )
}

@Composable
private fun EmployerDialog(
    accounts: List<AccountEntity>,
    initial: EmployerEntity?,
    onDismiss: () -> Unit,
    onSave: (EmployerEntity) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var cycle by remember { mutableStateOf(initial?.payCycle ?: PayCycle.MONTHLY) }
    var accountId by remember { mutableStateOf(initial?.salaryAccountId ?: accounts.firstOrNull { it.name == "HSBC" }?.id) }
    val banks = accounts.filter { it.kind == AccountKind.BANK }
    val accountName = banks.firstOrNull { it.id == accountId }?.name.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { UiText(if (initial == null) "新增僱主" else "修改僱主") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { UiText("名稱") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                SelectField("出糧週期", cycleLabel(cycle), PayCycle.entries.map { cycleLabel(it) }) { label ->
                    cycle = PayCycle.entries.first { cycleLabel(it) == label }
                }
                if (banks.isNotEmpty()) {
                    SelectField("出糧戶口", accountName, banks.map { it.name }) { chosen ->
                        accountId = banks.first { it.name == chosen }.id
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    EmployerEntity(
                        id = initial?.id ?: 0,
                        name = name,
                        payCycle = cycle,
                        salaryAccountId = accountId,
                        mpfEnabled = cycle != PayCycle.ONE_OFF,
                        lastHourlyRateCents = initial?.lastHourlyRateCents ?: 0,
                    ),
                )
            }) { UiText("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { UiText("取消") } },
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
    val month = YearMonth.now(HkZone)
    var employerId by remember { mutableStateOf(employers.first().id) }
    var hours by remember { mutableStateOf("0") }
    var income by remember { mutableStateOf("0.00") }
    var allowance by remember { mutableStateOf("0.00") }
    var otherIncome by remember { mutableStateOf("0.00") }
    var mpf by remember { mutableStateOf("0.00") }
    var tax by remember { mutableStateOf("0.00") }
    var otherDeduction by remember { mutableStateOf("0.00") }
    var payDate by remember { mutableStateOf(LocalDate.now(HkZone)) }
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
        title = { UiText("糧單") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectField("僱主", employer.name, employers.map { it.name }) { name ->
                    employerId = employers.first { it.name == name }.id
                }
                DateField(payDate) { payDate = it }
                OutlinedTextField(hours, { hours = it }, label = { UiText("總工時") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(income, { income = it }, label = { UiText("時薪收入") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(allowance, { allowance = it }, label = { UiText("津貼") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(otherIncome, { otherIncome = it }, label = { UiText("其他收入") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(mpf, { mpf = it }, label = { UiText("強積金") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(tax, { tax = it }, label = { UiText("稅") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(otherDeduction, { otherDeduction = it }, label = { UiText("其他扣減") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                UiText("實收 ${Money.format(net)}", style = MaterialTheme.typography.titleMedium)
                CheckRow("入帳到出糧戶口", post) { post = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    PayslipEntity(
                        employerId = employerId,
                        periodStart = month.atDay(1).toString(),
                        periodEnd = month.atEndOfMonth().toString(),
                        payDate = payDate.toString(),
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
            }) { UiText("儲存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { UiText("取消") } },
    )
}

@Composable
private fun DateField(value: LocalDate, modifier: Modifier = Modifier, onChange: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DialogField("日期", value.format(FullDateFormat), onClick = { open = true }, modifier = modifier)
    if (open) {
        var month by remember { mutableStateOf(YearMonth.from(value)) }
        var picked by remember { mutableStateOf(value) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { UiText("日期") },
            text = {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { month = month.minusMonths(1) }) { UiText("上月") }
                        UiText(month.format(MonthFormat), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { month = month.plusMonths(1) }) { UiText("下月") }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        listOf("日", "一", "二", "三", "四", "五", "六").forEach { label ->
                            UiText(label, Modifier.weight(1f), textAlign = TextAlign.Center, color = Muted)
                        }
                    }
                    val lead = month.atDay(1).dayOfWeek.value % 7
                    val days = month.lengthOfMonth()
                    val rows = (lead + days + 6) / 7
                    repeat(rows) { row ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(7) { col ->
                                val day = row * 7 + col - lead + 1
                                Box(Modifier.weight(1f).height(40.dp), contentAlignment = Alignment.Center) {
                                    if (day in 1..days) {
                                        val date = month.atDay(day)
                                        val selected = date == picked
                                        Box(
                                            Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) Color.White else Color.Transparent)
                                                .clickable { picked = date },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            UiText(day.toString(), color = if (selected) Color.Black else Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onChange(picked)
                    open = false
                }) { UiText("確定") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { UiText("取消") } },
        )
    }
}

@Composable
private fun HourField(label: String, value: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DialogField(label, "$value:00", onClick = { open = true }, modifier = modifier)
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { UiText(label) },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    (0..23).forEach { hour ->
                        val option = "$hour:00"
                        val selected = hour == value
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color.White else Color(0xFF2A2A2A))
                                .clickable {
                                    onChange(hour)
                                    open = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            UiText(option, color = if (selected) Color.Black else Color.White)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { UiText("取消") } },
        )
    }
}

@Composable
private fun TimeField(value: LocalTime, modifier: Modifier = Modifier, onChange: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DialogField("時間", value.format(TimeFormat), onClick = { open = true }, modifier = modifier)
    if (open) {
        val state = rememberTimePickerState(initialHour = value.hour, initialMinute = value.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { UiText("時間") },
            text = { TimePicker(state) },
            confirmButton = {
                Button(onClick = {
                    onChange(LocalTime.of(state.hour, state.minute))
                    open = false
                }) { UiText("確定") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { UiText("取消") } },
        )
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onChange)
        UiText(label)
    }
}

@Composable
private fun ConfirmDelete(message: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { UiText(message) },
        confirmButton = { Button(onClick = onConfirm) { UiText("刪除") } },
        dismissButton = { TextButton(onClick = onDismiss) { UiText("取消") } },
    )
}

private fun displayAmount(tx: TxEntity): String {
    val formatted = Money.format(kotlin.math.abs(tx.amountCents), tx.currency)
    return if (tx.type == TxType.EXPENSE || tx.amountCents < 0) "-$formatted" else formatted
}

private fun formatIsoDate(raw: String): String =
    runCatching { LocalDate.parse(raw).format(FullDateFormat) }.getOrDefault(raw)

private fun formatEventWhen(raw: String): String {
    val parsed = runCatching { LocalDateTime.parse(raw) }.getOrNull() ?: return raw
    return "${parsed.toLocalDate().format(FullDateFormat)}  ${parsed.toLocalTime().format(TimeFormat)}"
}

private fun formatInstant(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(HkZone).format(DateTimeFormatter.ofPattern("d MMM yyyy  HH:mm", Locale.ENGLISH))

private fun kindLabel(kind: AccountKind): String = when (kind) {
    AccountKind.CASH -> "現金"
    AccountKind.WALLET -> "錢包"
    AccountKind.BANK -> "銀行"
    AccountKind.OCTOPUS -> "八達通"
    AccountKind.CREDIT_CARD -> "信用卡"
}

private fun cycleLabel(cycle: PayCycle): String = when (cycle) {
    PayCycle.MONTHLY -> "每月"
    PayCycle.ONE_OFF -> "一次過"
    PayCycle.OTHER -> "其他"
}

private fun notificationAccessGranted(context: android.content.Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
    return enabled.split(":").any { it.contains(context.packageName) }
}

private fun shareText(context: android.content.Context, filename: String, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, filename)
        putExtra(Intent.EXTRA_TEXT, content)
    }
    context.startActivity(Intent.createChooser(intent, filename))
}
