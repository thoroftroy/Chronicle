@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package dev.wonderdesk.chronicle

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.wonderdesk.shared.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale

class MainActivity : WonderActivity() {
    @Composable override fun Content() = ChronicleApp()
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); incoming.value = intent }
    companion object { val incoming = mutableStateOf<Intent?>(null) }
}

/** What Android must allow for this app to work fully; shown as a banner when off and in Settings. */
private val APP_NEEDS by lazy { listOf(
    WonderNeed("Calendar", "Shows and edits the calendars on your phone, including Google ones", permissions = listOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR)),
    WonderNeed.notifications("Event and task reminders"),
    WonderNeed("Alarms & reminders", "Task reminders ring on the exact minute, even when the phone is idle in battery saving", required = false, access = SpecialAccess.Kind.EXACT_ALARMS),
    WonderNeed("Reminders from one app only", "Google Calendar is also on, so you get every reminder twice. Turn it off (Disable) or switch off its notifications", alert = "Every reminder arrives twice",
        check = { c -> runCatching { !c.packageManager.getApplicationInfo("com.google.android.calendar", 0).enabled }.getOrDefault(true) },
        fix = { c -> c.launchSafely(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:com.google.android.calendar")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) {} }),
) }

private const val ABOUT = "Chronicle is your calendar. It shows and edits the calendars already on your phone, including Google and other synced accounts, " +
    "so changes sync back to them. It also keeps tasks with due dates, sends reminders, imports and exports .ics files, and has a home-screen widget."

private val zone: ZoneId get() = ZoneId.systemDefault()
private fun LocalDate.startMs() = atStartOfDay(zone).toInstant().toEpochMilli()
private fun timeText(ms: Long) = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ms))

/** Bumped whenever the calendar changes so every view re-reads. */
private val revision = mutableIntStateOf(0)

internal val TASK_DONE_GLYPHS = listOf("✓", "✦", "★", "✓")

/**
 * The feel of each month in the scene behind Chronicle: icy blue and snowflakes in January, pink hearts in February, fresh greens and
 * flowers through spring, sunshine and fireworks in summer, falling leaves in autumn and red with stars in December.
 */
internal fun monthMood(m: YearMonth, now: YearMonth): SceneMood {
    data class Season(val hue: Float, val glyphs: List<String>, val tint: Int, val energy: Float)
    val s = when (m.monthValue) {
        1 -> Season(205f, listOf("❄", "❅", "✧", "*", "❆"), android.graphics.Color.argb(138, 190, 225, 255), .7f)
        2 -> Season(335f, listOf("♥", "❤", "✿", "♡"), android.graphics.Color.argb(120, 255, 150, 190), .9f)
        3 -> Season(118f, listOf("☘", "✿", "❀", "•"), android.graphics.Color.argb(110, 150, 230, 140), 1f)
        4 -> Season(150f, listOf("☂", "✿", "❀", "💧", "•"), android.graphics.Color.argb(110, 140, 220, 200), 1.1f)
        5 -> Season(92f, listOf("❀", "✿", "✾", "❁", "•"), android.graphics.Color.argb(110, 200, 240, 120), 1.15f)
        6 -> Season(52f, listOf("☀", "✦", "✿", "•"), android.graphics.Color.argb(102, 255, 230, 120), 1.2f)
        7 -> Season(30f, listOf("☀", "✸", "★", "✦", "✺"), android.graphics.Color.argb(114, 255, 180, 90), 1.3f)
        8 -> Season(42f, listOf("☀", "≈", "✦", "⛱"), android.graphics.Color.argb(102, 255, 200, 110), 1.15f)
        9 -> Season(36f, listOf("❦", "✎", "✦", "•"), android.graphics.Color.argb(110, 240, 180, 90), 1f)
        10 -> Season(22f, listOf("❦", "☾", "✦", "🍂", "✧"), android.graphics.Color.argb(120, 255, 140, 50), 1f)
        11 -> Season(14f, listOf("❦", "🍂", "☁", "•"), android.graphics.Color.argb(108, 190, 110, 60), .85f)
        else -> Season(355f, listOf("❄", "★", "✦", "❅", "✧"), android.graphics.Color.argb(108, 220, 40, 50), .9f)
    }
    val past = m.isBefore(now)
    return SceneMood(hue = s.hue, tint = s.tint, energy = if (past) s.energy * .6f else s.energy, glyphs = s.glyphs, hush = if (past) .35f else 0f)
}

@Composable
fun ChronicleApp() {
    val context = LocalContext.current
    val repo = remember { CalendarRepo(context) }
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(hasCalendar(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasCalendar(context); revision.intValue++
    }
    var tab by rememberSaveable { mutableStateOf(context.prefs("chronicle").getString("tab", "month") ?: "month") }
    var selected by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val day = LocalDate.ofEpochDay(selected)
    var editing by remember { mutableStateOf<EventDraft?>(null) }
    var quick by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf<List<EventDraft>?>(null) }
    val tasks = remember { mutableStateListOf<Task>().apply { addAll(TaskStore(context).all()) } }
    fun saveTasks() { TaskStore(context).save(tasks.toList()); Notify.scheduleTasks(context); ChronicleWidget.refresh(context) }
    // Done or Later pressed on a task notification while Chronicle is open: pick up the change instead of saving over it.
    val taskRev = TaskStoreEvents.rev
    LaunchedEffect(taskRev) { if (taskRev > 0) { val fresh = withContext(Dispatchers.IO) { TaskStore(context).all() }; tasks.clear(); tasks.addAll(fresh) } }
    val toastHolder = remember { mutableStateOf<(String) -> Unit>({}) }
    val taskToEdit = remember { mutableStateOf<Task?>(null) }
    fun toggleTaskOn(o: TaskOcc) {
        val i = tasks.indexOfFirst { it.id == o.task.id }
        if (i >= 0) { tasks[i] = TaskLogic.setDone(tasks[i], o.day, !o.done); saveTasks(); if (!o.done) { WonderMood.celebrate(TASK_DONE_GLYPHS); SceneFeed.beat() } }
    }
    // The scene takes on the season of the month you are looking at; past months look faded, like a memory.
    val shownMonth = YearMonth.from(day)
    SceneMoodEffect(remember(shownMonth) { monthMood(shownMonth, YearMonth.now()) })

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { Ics.parse(context.contentResolver.openInputStream(uri)!!.bufferedReader().readText()) }.getOrDefault(emptyList()) }
            if (list.isEmpty()) toastHolder.value("No events found in that file") else importing = list
        }
    }
    // Widget "+", reminder taps and .ics files opened from other apps.
    val incoming by MainActivity.incoming
    LaunchedEffect(incoming) {
        val intent = incoming ?: (context as ComponentActivity).intent
        MainActivity.incoming.value = null
        (context as ComponentActivity).intent = Intent()
        if (intent?.getBooleanExtra("new", false) == true) editing = newDraft(LocalDate.now(), repo)
        intent?.getLongExtra("event", -1L)?.takeIf { it > 0 }?.let { id ->
            // Which round of a repeating event: the one that was tapped, or else the next one.
            val begin = intent.getLongExtra("begin", -1L).takeIf { it > 0 }
            editing = withContext(Dispatchers.IO) { repo.load(id)?.let { d -> if (d.rrule.isBlank()) d else d.copy(occurrence = begin ?: System.currentTimeMillis().let { now -> repo.occurrences(now, now + 366 * 86_400_000L).filter { it.eventId == id }.minByOrNull { it.begin }?.begin }) } }
        }
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            val list = withContext(Dispatchers.IO) { runCatching { Ics.parse(context.contentResolver.openInputStream(intent.data!!)!!.bufferedReader().readText()) }.getOrDefault(emptyList()) }
            if (list.isNotEmpty()) importing = list
        }
    }
    LaunchedEffect(granted) { if (granted) { Notify.channels(context); ChronicleWidget.refresh(context) } }

    if (quick) QuickAddDialog(repo, onDismiss = { quick = false }, onDetails = { d -> quick = false; editing = d },
        onAdded = { quick = false; revision.intValue++; ChronicleWidget.refresh(context) })
    val edit = editing
    if (edit != null) {
        EventEditor(edit, repo, onClose = { editing = null }, onSaved = { revision.intValue++; ChronicleWidget.refresh(context); editing = null })
        return
    }
    WonderApp(needs = APP_NEEDS, 
        appName = "Chronicle", about = ABOUT,
        tabs = listOf(
            WonderTab("month", "Month", WonderIcons.CalendarMonth),
            WonderTab("day", "Day", WonderIcons.Today),
            WonderTab("agenda", "Agenda", WonderIcons.ViewList),
            WonderTab("tasks", "Tasks", WonderIcons.CheckCircle),
        ),
        selectedTab = tab, onTab = { tab = it; context.prefs("chronicle").edit().putString("tab", it).apply() },
        title = when (tab) {
            "day" -> day.format(DateTimeFormatter.ofPattern("EEE d MMM"))
            "agenda" -> "Agenda"; "tasks" -> "Tasks"
            else -> day.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
        },
        actions = {
            if (tab != "tasks") {
                ToolbarButton(WonderIcons.Today, "Today", { selected = LocalDate.now().toEpochDay() })
                ToolbarButton(WonderIcons.Event, "Go to date", { jump = true })
            }
            if (tab == "agenda") ToolbarButton(WonderIcons.Search, "Search events", { searching = !searching })
            ToolbarButton(WonderIcons.Add, if (tab == "tasks") "New task" else "New event", {
                if (tab == "tasks") { tasks.add(0, Task(title = "")); } else editing = newDraft(day, repo)
            })
        },
        menu = listOf(
            WonderMenuItem("Import .ics file", WonderIcons.UploadFile) { importer.launch(arrayOf("text/calendar", "text/*", "application/octet-stream")) },
            WonderMenuItem("Export this month", WonderIcons.Download) {
                scope.launch {
                    val ym = YearMonth.from(day)
                    val drafts = withContext(Dispatchers.IO) {
                        repo.occurrences(ym.atDay(1).startMs(), ym.plusMonths(1).atDay(1).startMs()).mapNotNull { repo.load(it.eventId) }.distinctBy { it.id }
                    }
                    val f = java.io.File(context.cacheDir, "share").apply { mkdirs() }.let { java.io.File(it, "Chronicle-${ym}.ics") }
                    f.writeText(Ics.export(drafts))
                    context.share(androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", f), "text/calendar") {}
                }
            },
        ),
        settings = { CalendarSettings(repo, granted) },
    ) {
        toastHolder.value = LocalToast.current
        if (!granted && tab != "tasks") {
            EmptyState("Connect your calendars", "Chronicle shows and edits the calendars on this phone, including Google Calendar, so everything stays in sync.",
                action = { WButton("Allow calendar access", { ask.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR) + if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()) },
                    icon = WonderIcons.CalendarMonth, kind = ButtonKind.Primary) })
            return@WonderApp
        }
        val rev = revision.intValue
        when (tab) {
            "day" -> DayView(repo, day, rev, tasks.toList(), onTask = ::toggleTaskOn, onDay = { selected = it.toEpochDay() }, onOpen = { o -> repo.load(o.eventId)?.let { editing = it.copy(occurrence = o.begin) } },
                onNewAt = { t -> editing = newDraft(day, repo, t) })
            "agenda" -> AgendaView(repo, day, rev, searching, tasks, onOpen = { o -> repo.load(o.eventId)?.let { editing = it.copy(occurrence = o.begin) } })
            "tasks" -> TasksView(tasks, ::saveTasks, taskToEdit)
            else -> MonthView(repo, day, rev, tasks, onTask = ::toggleTaskOn, onOpenTask = { t -> tab = "tasks"; taskToEdit.value = t }, onSelect = { selected = it.toEpochDay() }, onOpenDay = { selected = it.toEpochDay(); tab = "day" },
                onOpen = { o -> repo.load(o.eventId)?.let { editing = it.copy(occurrence = o.begin) } }, onNew = { editing = newDraft(day, repo) })
        }
    }
    if (jump) JumpDialog(day, onDismiss = { jump = false }) { selected = it.toEpochDay(); jump = false }
    importing?.let { list ->
        ConfirmDialog("Import ${list.size} event${if (list.size == 1) "" else "s"}?", list.take(5).joinToString("\n") { "• " + it.title } + if (list.size > 5) "\n…" else "",
            "Import", onConfirm = {
                scope.launch(Dispatchers.IO) {
                    val cal = repo.calendars().firstOrNull { it.writable && it.visible }?.id ?: -1
                    list.forEach { runCatching { repo.save(it.copy(calendarId = cal)) } }
                    withContext(Dispatchers.Main) { revision.intValue++; toastHolder.value("Imported ${list.size} events") }
                }
            }, onDismiss = { importing = null })
    }
}

private fun hasCalendar(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

/** First day of the week: automatic, or Monday, Sunday or Saturday from settings. */
private fun weekStart(c: Context): DayOfWeek = when (c.prefs("chronicle").getInt("weekStart", 0)) { 1 -> DayOfWeek.MONDAY; 7 -> DayOfWeek.SUNDAY; 6 -> DayOfWeek.SATURDAY; else -> WeekFields.of(Locale.getDefault()).firstDayOfWeek }
/** 24 hour clock: follows the phone, or forced on or off from settings. */
private fun use24(c: Context): Boolean = when (c.prefs("chronicle").getInt("hours", 0)) { 24 -> true; 12 -> false; else -> android.text.format.DateFormat.is24HourFormat(c) }

private fun newDraft(day: LocalDate, repo: CalendarRepo, time: LocalTime? = null): EventDraft {
    val now = LocalTime.now()
    val t = time ?: LocalTime.of((now.hour + 1).coerceAtMost(23), 0)
    val start = day.atTime(t).atZone(zone).toInstant().toEpochMilli()
    val defaultCal = repo.calendars().filter { it.writable && it.visible }.let { cals -> cals.firstOrNull { it.id.toInt() == repo.setting("defCal", -1) }
        ?: repo.lastCalendar().let { last -> cals.firstOrNull { it.id == last } } ?: cals.firstOrNull { it.account.contains("@") } ?: cals.firstOrNull() }
    return EventDraft(calendarId = defaultCal?.id ?: -1, start = start, end = start + repo.setting("defLen", 60) * 60_000L, reminders = repo.setting("defRem", 15).let { if (it < 0) emptyList() else listOf(it) })
}

/** Months already read, so swiping back and forth shows events instantly instead of blinking empty first. */
private object OccCache {
    val map = object : android.util.LruCache<String, List<Occurrence>>(36) {}
}

@Composable
private fun rememberOccurrences(repo: CalendarRepo, from: Long, to: Long, rev: Int, query: String? = null): List<Occurrence> {
    val context = androidx.compose.ui.platform.LocalContext.current
    val holidays = Holidays.country(context)
    val key = "$from:$to:${query.orEmpty()}:$holidays"
    // Start from what we already know for this range (even from before the last change) and refresh in place.
    var list by remember(key) { mutableStateOf(OccCache.map.get(key) ?: emptyList()) }
    LaunchedEffect(key, rev) {
        val fresh = withContext(Dispatchers.IO) { (repo.occurrences(from, to, query) + Holidays.between(holidays, from, to, query)).sortedWith(compareBy({ !it.allDay }, { it.begin })) }
        OccCache.map.put(key, fresh)
        if (fresh != list) list = fresh
    }
    return list
}

/* ------------------------------------------------ month ------------------------------------------- */

/** How the month looks: a full-height calendar, or the calendar with the chosen day's list under it (beside it in landscape). */
object MonthPrefs {
    var full by mutableStateOf(false)
    var times by mutableStateOf(true)
    fun load(c: Context) { val p = c.prefs("chronicle"); full = p.getBoolean("monthFull", false); times = p.getBoolean("monthTimes", true) }
    fun save(c: Context) { c.prefs("chronicle").edit().putBoolean("monthFull", full).putBoolean("monthTimes", times).apply() }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun MonthView(repo: CalendarRepo, selected: LocalDate, rev: Int, tasks: List<Task>, onTask: (TaskOcc) -> Unit, onOpenTask: (Task) -> Unit, onSelect: (LocalDate) -> Unit, onOpenDay: (LocalDate) -> Unit, onOpen: (Occurrence) -> Unit, onNew: () -> Unit) {
    val p = wonderPalette()
    val context = LocalContext.current
    LaunchedEffect(Unit) { MonthPrefs.load(context) }
    val ym = YearMonth.from(selected)
    val firstDow = weekStart(context)
    val gridStart = ym.atDay(1).let { d -> d.minusDays(((d.dayOfWeek.value - firstDow.value + 7) % 7).toLong()) }
    // Only the weeks this month touches (4 to 6), so every day gets as much room as possible.
    val weeks = ((java.time.temporal.ChronoUnit.DAYS.between(gridStart, ym.atEndOfMonth()) / 7) + 1).toInt()
    val cells = (0 until weeks * 7).map { gridStart.plusDays(it.toLong()) }
    val occ = rememberOccurrences(repo, cells.first().startMs(), cells.last().plusDays(1).startMs(), rev)
    val today = LocalDate.now()
    val now = rememberNow(60_000)
    var sheet by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val showList = !MonthPrefs.full
        // Months live on a pager: they slide under your finger with momentum, and nearby months are ready before you get there.
        val base = remember { YearMonth.now() }
        fun pageOf(m: YearMonth) = 1200 + ((m.year - base.year) * 12 + (m.monthValue - base.monthValue))
        val pager = androidx.compose.foundation.pager.rememberPagerState(pageOf(ym)) { 2400 }
        val scope = rememberCoroutineScope()
        LaunchedEffect(ym) { if (pager.currentPage != pageOf(ym) && !pager.isScrollInProgress) pager.animateScrollToPage(pageOf(ym)) }
        LaunchedEffect(pager.settledPage) {
            val m = base.plusMonths((pager.settledPage - 1200).toLong())
            if (m != ym) onSelect(if (m == YearMonth.from(today)) today else m.atDay(selected.dayOfMonth.coerceAtMost(m.lengthOfMonth())))
        }
        val grid: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                MonthHeader(selected, firstDow, onSelect = { d -> val t = pageOf(YearMonth.from(d)); scope.launch { pager.animateScrollToPage(t) } })
                androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.weight(1f).pagerKeys(pager, scope), beyondBoundsPageCount = 1, key = { it }) { page ->
                    val pm = base.plusMonths((page - 1200).toLong())
                    val pStart = pm.atDay(1).let { d -> d.minusDays(((d.dayOfWeek.value - firstDow.value + 7) % 7).toLong()) }
                    val pWeeks = ((java.time.temporal.ChronoUnit.DAYS.between(pStart, pm.atEndOfMonth()) / 7) + 1).toInt()
                    val pCells = remember(pm) { (0 until pWeeks * 7).map { pStart.plusDays(it.toLong()) } }
                    val pOcc = if (pm == ym) occ else rememberOccurrences(repo, pCells.first().startMs(), pCells.last().plusDays(1).startMs(), rev)
                    MonthGrid(pCells, pWeeks, pm, selected, today, pOcc, tasks, Modifier.fillMaxSize().padding(horizontal = 6.dp),
                        onTap = { d -> if (d == selected) { if (showList) onOpenDay(d) else sheet = true } else { onSelect(d); if (!showList) sheet = true } }, onDouble = onOpenDay)
                }
            }
        }
        when {
            !showList -> grid(Modifier.fillMaxSize())
            landscape -> Row(Modifier.fillMaxSize()) {
                grid(Modifier.weight(.6f).fillMaxHeight())
                DayList(selected, today, now, occ, tasks, onTask, onOpenTask, onOpenDay, onOpen, onNew, Modifier.weight(.4f).fillMaxHeight())
            }
            else -> Column(Modifier.fillMaxSize()) {
                grid(Modifier.weight(.7f).fillMaxWidth())
                DayList(selected, today, now, occ, tasks, onTask, onOpenTask, onOpenDay, onOpen, onNew, Modifier.weight(.3f).fillMaxWidth())
            }
        }
    }
    if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }, containerColor = p.window) {
        DayList(selected, today, now, occ, tasks, onTask, { sheet = false; onOpenTask(it) }, { sheet = false; onOpenDay(it) }, { sheet = false; onOpen(it) }, { sheet = false; onNew() }, Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 520.dp))
    }
}

@Composable
private fun MonthHeader(selected: LocalDate, firstDow: DayOfWeek, onSelect: (LocalDate) -> Unit) {
    val p = wonderPalette()
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onSelect(selected.minusMonths(1)) }) { Icon(WonderIcons.NavigateBefore, "Previous month", tint = p.accent) }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = { onSelect(selected.plusMonths(1)) }) { Icon(WonderIcons.NavigateNext, "Next month", tint = p.accent) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
        (0 until 7).map { firstDow.plus(it.toLong()) }.forEach { d ->
            Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault()), Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = if ((d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY) && LocalContext.current.prefs("chronicle").getBoolean("dimWeekend", true)) p.secondaryText.copy(alpha = .7f) else p.secondaryText)
        }
    }
}

@Composable
private fun MonthGrid(cells: List<LocalDate>, weeks: Int, ym: YearMonth, selected: LocalDate, today: LocalDate, occ: List<Occurrence>, tasks: List<Task>, modifier: Modifier, onTap: (LocalDate) -> Unit, onDouble: (LocalDate) -> Unit) {
    val p = wonderPalette()
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val lineDp = with(density) { 15.sp.toDp() }
    BoxWithConstraints(modifier) {
        val cellH = maxHeight / weeks
        val roomy = maxWidth / 7 >= 84.dp
        Column(Modifier.fillMaxSize()) {
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth().height(cellH)) {
                    week.forEach { d ->
                        val inMonth = d.month == ym.month
                        val isSel = d == selected
                        val isToday = d == today
                        val dayOcc = remember(occ, d) { occ.filter { it.covers(d, zone) }.sortedWith(compareByDescending<Occurrence> { it.allDay }.thenBy { it.begin }) }
                        val dayTasks = remember(tasks.toList(), d) { TaskLogic.on(tasks, d).filter { !it.done && (it.task.asEvent || !TaskLogic.repeats(it.task)) }.map { it.task } }
                        val mark = remember(tasks.toList(), d, DayMarks.rev) { DayMarks.iconFor(ctx, DayMarks.manual(ctx), tasks, d, DayMarks.rewardOn(ctx), DayMarks.rewardIcon(ctx)) }
                        val fit = ((cellH - 26.dp) / (lineDp + 2.dp)).toInt().coerceIn(1, 8)
                        val total = dayOcc.size + dayTasks.size
                        val room = if (total > fit) fit - 1 else fit
                        Column(Modifier.weight(1f).fillMaxHeight().padding(1.5.dp).clip(RoundedCornerShape(7.dp))
                            .background(when { isSel -> p.accent.copy(alpha = .16f); inMonth -> p.panel.copy(alpha = .6f); else -> p.panel.copy(alpha = .18f) })
                            .then(if (isSel) Modifier.border(1.5.dp, p.accent.copy(alpha = .6f), RoundedCornerShape(7.dp)) else Modifier)
                            .clickableWithDouble(d to isSel, onClick = { onTap(d) }, onDouble = { onDouble(d) }).padding(horizontal = 2.dp, vertical = 2.dp)) {
                            Box(Modifier.fillMaxWidth()) {
                                Box(Modifier.align(Alignment.Center).size(22.dp).clip(CircleShape).background(if (isToday) Color(0xFFE5483C) else Color.Transparent), contentAlignment = Alignment.Center) {
                                    Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isToday || isSel) FontWeight.Bold else FontWeight.Medium),
                                        color = when { isToday -> Color.White; !inMonth -> p.secondaryText.copy(alpha = .45f); else -> p.text })
                                }
                                if (mark != null) Text(mark, Modifier.align(Alignment.TopEnd), fontSize = 12.sp, lineHeight = 14.sp)
                            }
                            var used = 0
                            for (o in dayOcc) {
                                if (used >= room) break
                                EventChip(o, d, alpha = if (inMonth) 1f else .55f, times = roomy && MonthPrefs.times); used++
                            }
                            for (t in dayTasks) {
                                if (used >= room) break
                                Text("☐ " + t.title.ifBlank { "Task" }, Modifier.fillMaxWidth().padding(top = 2.dp), color = p.success, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false); used++
                            }
                            if (total > used) Text("+${total - used}", Modifier.fillMaxWidth().padding(top = 1.dp), color = p.secondaryText, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/** One event in a month cell: solid for all-day, a coloured bar for timed events (with the time if there's room). */
@Composable
private fun EventChip(o: Occurrence, day: LocalDate, alpha: Float, times: Boolean) {
    val p = wonderPalette()
    val c = Color(o.color)
    val title = o.title.ifBlank { "Event" }
    if (o.allDay) {
        Text(title, Modifier.fillMaxWidth().padding(top = 2.dp).clip(RoundedCornerShape(4.dp)).background(c.copy(alpha = .9f * alpha)).padding(horizontal = 3.dp),
            color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
    } else {
        val startsToday = Instant.ofEpochMilli(o.begin).atZone(zone).toLocalDate() == day
        val time = if (times && startsToday) java.time.format.DateTimeFormatter.ofPattern(if (use24(LocalContext.current)) "H:mm" else "h:mma")
            .format(Instant.ofEpochMilli(o.begin).atZone(zone)).lowercase().replace(":00", "").removeSuffix("m") + " " else ""
        Row(Modifier.fillMaxWidth().padding(top = 2.dp).clip(RoundedCornerShape(4.dp)).background(c.copy(alpha = .18f * alpha)).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(c.copy(alpha = alpha)))
            Text(androidx.compose.ui.text.buildAnnotatedString {
                if (time.isNotEmpty()) withStyle(androidx.compose.ui.text.SpanStyle(color = p.secondaryText, fontWeight = FontWeight.Normal)) { append(time) }
                append(title)
            }, Modifier.padding(start = 2.dp, end = 1.dp), color = p.text.copy(alpha = alpha), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)
        }
    }
}

@Composable
private fun DayList(selected: LocalDate, today: LocalDate, now: Long, occ: List<Occurrence>, tasks: List<Task>, onTask: (TaskOcc) -> Unit, onOpenTask: (Task) -> Unit, onOpenDay: (LocalDate) -> Unit, onOpen: (Occurrence) -> Unit, onNew: () -> Unit, modifier: Modifier) {
    val p = wonderPalette()
    val ctx = LocalContext.current
    var iconDialog by remember { mutableStateOf(false) }
    val dayOcc = occ.filter { it.covers(selected, zone) }.sortedWith(compareByDescending<Occurrence> { it.allDay }.thenBy { it.begin })
    val dayTasks = TaskLogic.on(tasks, selected).sortedWith(compareBy({ it.done }, { TaskLogic.dueTime(it.task)?.toSecondOfDay() ?: -1 }))
    val mark = DayMarks.iconFor(ctx, DayMarks.manual(ctx), tasks, selected, DayMarks.rewardOn(ctx), DayMarks.rewardIcon(ctx))
    @Suppress("UNUSED_EXPRESSION") DayMarks.rev
    val (doneN, totalN) = TaskLogic.progress(tasks, selected)
    LazyColumn(modifier, state = rememberTabTopList(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                Column(Modifier.weight(1f)) {
                    SectionLabel(when (selected) { today -> "Today"; today.plusDays(1) -> "Tomorrow"; today.minusDays(1) -> "Yesterday"; else -> selected.format(DateTimeFormatter.ofPattern("EEEE d MMMM")) })
                    listOfNotNull(daysAwayText(selected, today).takeIf { it.isNotEmpty() }, if (totalN > 0) "$doneN of $totalN tasks done" else null).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = p.secondaryText) }
                }
                TextButton(onClick = { iconDialog = true }) { Text(mark ?: "☆") }
                TextButton(onClick = { onOpenDay(selected) }) { Text("Open day") }
                TextButton(onClick = onNew) { Text("Add") }
            }
        }
        if (dayOcc.isEmpty() && dayTasks.isEmpty()) item {
            Panel { ListRow("Nothing planned", subtitle = "Tap Add for an event. Tap the date again to open its timeline.", icon = WonderIcons.EventNote, tint = Color(0xFF7A7F87), onClick = onNew) }
        }
        itemsIndexed(dayOcc, key = { i, o -> "o${o.eventId}-${o.begin}-$i" }) { i, o -> OccurrenceRow(o, now, Modifier.panelItem(i, dayOcc.size + dayTasks.size)) { onOpen(o) } }
        itemsIndexed(dayTasks, key = { i, o -> "t${o.task.id}-$i" }) { i, o ->
            Row(Modifier.panelItem(dayOcc.size + i, dayOcc.size + dayTasks.size).clickable { onOpenTask(o.task) }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, if (o.done) p.success else p.panelBorder, CircleShape).background(if (o.done) p.success else Color.Transparent).clickable { onTask(o) }, contentAlignment = Alignment.Center) {
                    if (o.done) Icon(WonderIcons.Check, "Done", tint = Color.White, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(o.task.title.ifBlank { "Untitled task" }, style = MaterialTheme.typography.bodyLarge, color = if (o.done) p.secondaryText else p.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (o.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                    val sub = listOfNotNull(if (o.task.dueHasTime) timeText(o.task.due) else null, TaskLogic.repeatLabel(o.task).takeIf { it.isNotEmpty() }?.let { "↻ $it" }, o.task.list.takeIf { it.isNotBlank() },
                        o.task.checklist.takeIf { it.isNotEmpty() }?.let { c -> "${c.count { x -> x.id in o.checked }}/${c.size} checked" }).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = p.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("Task", style = MaterialTheme.typography.labelSmall, color = p.success)
            }
        }
    }
    if (iconDialog) DayIconDialog(selected) { iconDialog = false }
}

private fun daysAwayText(d: LocalDate, today: LocalDate): String {
    val n = java.time.temporal.ChronoUnit.DAYS.between(today, d)
    return when { n == 0L -> ""; n == 1L -> "in 1 day"; n == -1L -> "1 day ago"; n > 0 -> "in $n days"; else -> "${-n} days ago" }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.clickableWithDouble(key: Any, onClick: () -> Unit, onDouble: () -> Unit) = this.then(
    // Keyed on the date: without it a cell kept the tap handler of the month it first showed.
    Modifier.pointerInput(key) { detectTapGestures(onTap = { onClick() }, onDoubleTap = { onDouble() }) })

@Composable
private fun OccurrenceRow(o: Occurrence, now: Long, modifier: Modifier, onClick: () -> Unit) {
    val p = wonderPalette()
    Row(modifier.clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(Color(o.color)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(o.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (o.end < now) p.secondaryText else p.text)
            Text(listOf(if (o.allDay) "All day" else "${timeText(o.begin)} to ${timeText(o.end)}", o.location).filter { it.isNotBlank() }.joinToString(" · ") + if (o.recurring) "  ↻" else "",
                style = MaterialTheme.typography.bodySmall, color = p.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(countdown(now, o.begin, o.end), style = MaterialTheme.typography.labelMedium, color = if (now in o.begin until o.end) p.success else p.accent)
    }
}

/* -------------------------------------------------- day ------------------------------------------- */

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayView(repo: CalendarRepo, day: LocalDate, rev: Int, tasks: List<Task>, onTask: (TaskOcc) -> Unit, onDay: (LocalDate) -> Unit, onOpen: (Occurrence) -> Unit, onNewAt: (LocalTime) -> Unit) {
    val p = wonderPalette()
    val hour = 56.dp
    val density = LocalDensity.current
    // Days live on a pager, so they slide under your finger; every day opens scrolled to the same hour.
    val base = remember { LocalDate.now() }
    fun pageOf(d: LocalDate) = 20_000 + java.time.temporal.ChronoUnit.DAYS.between(base, d).toInt()
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageOf(day)) { 40_000 }
    val scope = rememberCoroutineScope()
    val sharedScroll = remember { mutableIntStateOf(with(density) { (hour * (if (day == LocalDate.now()) (LocalTime.now().hour - 1).coerceAtLeast(0) else 7)).roundToPx() }) }
    LaunchedEffect(day) { if (pager.currentPage != pageOf(day) && !pager.isScrollInProgress) pager.animateScrollToPage(pageOf(day)) }
    LaunchedEffect(pager.settledPage) { val d = base.plusDays((pager.settledPage - 20_000).toLong()); if (d != day) onDay(d) }
    fun go(d: LocalDate) { scope.launch { pager.animateScrollToPage(pageOf(d)) } }
    Column(Modifier.fillMaxSize()) {
        // week strip
        val weekStart = day.minusDays(((day.dayOfWeek.value - weekStart(LocalContext.current).value + 7) % 7).toLong())
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { go(day.minusWeeks(1)) }) { Icon(WonderIcons.NavigateBefore, "Previous week", tint = p.accent) }
            (0 until 7).map { weekStart.plusDays(it.toLong()) }.forEach { d ->
                val on = d == day; val today = d == LocalDate.now()
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) p.accent else Color.Transparent).clickable { go(d) }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = MaterialTheme.typography.labelSmall, color = if (on) p.onAccent else p.secondaryText)
                    Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (today) FontWeight.Bold else FontWeight.Normal),
                        color = if (on) p.onAccent else if (today) Color(0xFFE5483C) else p.text)
                }
            }
            IconButton(onClick = { go(day.plusWeeks(1)) }) { Icon(WonderIcons.NavigateNext, "Next week", tint = p.accent) }
        }
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize().pagerKeys(pager, scope), beyondBoundsPageCount = 1, key = { it }) { page ->
            DayPage(repo, base.plusDays((page - 20_000).toLong()), rev, tasks, onTask, hour, sharedScroll, onOpen, onNewAt)
        }
    }
}

@Composable
private fun DayPage(repo: CalendarRepo, day: LocalDate, rev: Int, tasksNow: List<Task>, onTask: (TaskOcc) -> Unit, hour: androidx.compose.ui.unit.Dp, sharedScroll: MutableIntState, onOpen: (Occurrence) -> Unit, onNewAt: (LocalTime) -> Unit) {
    val p = wonderPalette()
    val occ = rememberOccurrences(repo, day.startMs(), day.plusDays(1).startMs(), rev)
    val allDay = occ.filter { it.allDay || (it.begin < day.startMs() && it.end > day.plusDays(1).startMs()) }
    val timed = occ - allDay.toSet()
    val taskBlocks = TaskLogic.on(tasksNow, day).filter { it.task.asEvent && it.task.dueHasTime }
    val scroll = rememberScrollState(sharedScroll.intValue)
    LaunchedEffect(scroll.value) { sharedScroll.intValue = scroll.value }
    val now = rememberNow(60_000)
    Column(Modifier.fillMaxSize()) {
        if (allDay.isNotEmpty()) Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            allDay.forEach { o -> Text(o.title, Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(o.color).copy(alpha = .85f)).clickable { onOpen(o) }.padding(8.dp, 4.dp),
                color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Column {
                (0 until 24).forEach { h ->
                    Row(Modifier.fillMaxWidth().height(hour).clickable { onNewAt(LocalTime.of(h, 0)) }) {
                        Text(LocalTime.of(h, 0).format(DateTimeFormatter.ofPattern(if (use24(LocalContext.current)) "HH:mm" else "h a")),
                            Modifier.width(56.dp).padding(start = 8.dp), style = MaterialTheme.typography.labelSmall, color = p.secondaryText)
                        HorizontalDivider(Modifier.padding(top = 7.dp), color = p.separator)
                    }
                }
            }
            // events laid out in columns when they overlap
            val sorted = timed.sortedBy { it.begin }
            val columns = mutableListOf<MutableList<Occurrence>>()
            sorted.forEach { o -> (columns.firstOrNull { it.last().end <= o.begin } ?: mutableListOf<Occurrence>().also { columns += it }).add(o) }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 60.dp, end = 8.dp)) {
                val colW = maxWidth / columns.size.coerceAtLeast(1)
                columns.forEachIndexed { ci, col ->
                    col.forEach { o ->
                        val startMin = ((o.begin - day.startMs()) / 60_000f).coerceAtLeast(0f)
                        val endMin = ((o.end - day.startMs()) / 60_000f).coerceAtMost(1440f)
                        Column(Modifier.offset(x = colW * ci, y = hour * (startMin / 60f) + 8.dp).width(colW - 2.dp).height((hour * ((endMin - startMin) / 60f)).coerceAtLeast(24.dp))
                            .clip(RoundedCornerShape(6.dp)).background(Color(o.color).copy(alpha = .88f)).clickable { onOpen(o) }.padding(6.dp, 3.dp)) {
                            Text(o.title, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${timeText(o.begin)} to ${timeText(o.end)}", color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
                // Tasks that are shown as events sit on the timeline too; tap the box to tick them off.
                taskBlocks.forEach { o ->
                    val st = TaskLogic.dueTime(o.task)!!.let { it.hour * 60 + it.minute }.toFloat()
                    val en = (st + o.task.minutes).coerceAtMost(1440f)
                    Row(Modifier.offset(x = 0.dp, y = hour * (st / 60f) + 8.dp).fillMaxWidth(.5f).height((hour * ((en - st) / 60f)).coerceAtLeast(26.dp)).padding(end = 2.dp)
                        .clip(RoundedCornerShape(6.dp)).background(p.success.copy(alpha = if (o.done) .45f else .9f)).clickable { onTask(o) }.padding(6.dp, 3.dp), verticalAlignment = Alignment.Top) {
                        Text(if (o.done) "☑" else "☐", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(4.dp))
                        Text(o.task.title, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            textDecoration = if (o.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                    }
                }
                if (day == LocalDate.now()) {
                    val m = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }
                    Box(Modifier.offset(y = hour * (m / 60f) + 8.dp).fillMaxWidth().height(2.dp).background(Color(0xFFE5483C)))
                }
            }
        }
    }
}

/* ------------------------------------------------ agenda ------------------------------------------ */

@Composable
private fun AgendaView(repo: CalendarRepo, from: LocalDate, rev: Int, searching: Boolean, tasks: List<Task>, onOpen: (Occurrence) -> Unit) {
    val p = wonderPalette()
    var query by rememberSaveable { mutableStateOf("") }
    var past by rememberSaveable { mutableStateOf(false) }
    val start = if (past) from.minusDays(90) else from
    val end = if (past) from.plusDays(1) else from.plusDays(120)
    val occ = rememberOccurrences(repo, start.startMs(), end.startMs(), rev, query.takeIf { searching && it.isNotBlank() })
    val now = System.currentTimeMillis()
    val byDay = occ.groupBy { it.startsOn(zone) }.toSortedMap(if (past) compareByDescending { it } else compareBy { it })
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (searching) SearchField(query, { query = it }, "Search titles, places and notes")
            Segmented(listOf("Upcoming", "Past"), if (past) 1 else 0) { past = it == 1 }
        }
        if (byDay.isEmpty()) EmptyState(if (query.isNotBlank()) "No matches" else "Nothing here", if (past) "No events in the last 90 days." else "No events in the next four months.", icon = WonderIcons.EventNote)
        else LazyColumn(Modifier.fillMaxSize(), state = rememberTabTopList(), contentPadding = PaddingValues(16.dp)) {
            byDay.forEach { (d, list) ->
                item(key = "h$d") {
                    Row(Modifier.padding(start = 6.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
                        Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = if (d == LocalDate.now()) Color(0xFFE5483C) else p.text)
                        Spacer(Modifier.width(8.dp))
                        Text(d.format(DateTimeFormatter.ofPattern("EEEE, MMMM yyyy")), style = MaterialTheme.typography.labelLarge, color = p.secondaryText, modifier = Modifier.padding(bottom = 4.dp))
                    }
                }
                itemsIndexed(list, key = { j, o -> "$d-${o.eventId}-${o.begin}-$j" }) { i, o -> OccurrenceRow(o, now, Modifier.panelItem(i, list.size)) { onOpen(o) } }
            }
        }
    }
}

/** "Mon 4 Jan", with the year when it is another one: short enough to stand next to its label with large text. */
private fun shortDay(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern(if (d.year == LocalDate.now().year) "EEE d MMM" else "d MMM yyyy"))

/* ------------------------------------------------ editor ------------------------------------------ */

@Composable
private fun EventEditor(initial: EventDraft, repo: CalendarRepo, onClose: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val p = wonderPalette()
    var d by remember { mutableStateOf(initial) }
    val cals = remember { repo.calendars().filter { it.writable } }
    var pick by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val toastRef = remember { mutableStateOf<(String) -> Unit>({}) }
    val scope = rememberCoroutineScope()
    val startDt = if (d.allDay) Instant.ofEpochMilli(d.start).atZone(ZoneOffset.UTC).toLocalDateTime() else LocalDateTime.ofInstant(Instant.ofEpochMilli(d.start), zone)
    val endDt = if (d.allDay) Instant.ofEpochMilli(d.end - 1).atZone(ZoneOffset.UTC).toLocalDateTime() else LocalDateTime.ofInstant(Instant.ofEpochMilli(d.end), zone)
    fun ms(dt: LocalDateTime, allDay: Boolean) = if (allDay) dt.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() else dt.atZone(zone).toInstant().toEpochMilli()
    WonderApp(appName = "Chronicle", about = ABOUT, title = if (initial.id == null) "New event" else "Edit event", onBack = onClose,
        actions = {
            TextButton(onClick = {
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { repo.save(d) } }
                    if (r.isSuccess) onSaved()
                }
            }) { Text("Save", color = p.toolbarText, style = MaterialTheme.typography.titleMedium) }
        },
        menu = if (initial.id != null) listOf(
            WonderMenuItem("Share as .ics", WonderIcons.Share) {
                val f = java.io.File(context.cacheDir, "share").apply { mkdirs() }.let { java.io.File(it, "${d.title.ifBlank { "Event" }.replace(Regex("[^A-Za-z0-9 _-]"), "_")}.ics") }
                f.writeText(Ics.export(listOf(d)))
                context.share(androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", f), "text/calendar") {}
            },
            WonderMenuItem("Countdown on home screen", WonderIcons.Timer) { if (!CountdownWidget.pin(context, d.id!!, d.title)) toastRef.value("Your home screen doesn't support adding widgets from apps. Add the Chronicle countdown widget, then pick this event") },
            WonderMenuItem("Delete event", WonderIcons.Delete, danger = true) { confirmDelete = true },
        ) else emptyList()
    ) {
        toastRef.value = LocalToast.current
        Page {
            if (initial.id != null) Panel {
                ListRow("Count down to this on your home screen", subtitle = "Adds a countdown widget for “${d.title.ifBlank { "this event" }}”", icon = WonderIcons.Timer, tint = Color(0xFFE5483C), chevron = true,
                    onClick = { if (!CountdownWidget.pin(context, d.id!!, d.title)) toastRef.value("Your home screen doesn't support adding widgets from apps. Add the Chronicle countdown widget, then pick this event") })
            }
            Panel {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(d.title, { d = d.copy(title = it) }, "Title")
                    Field(d.location, { d = d.copy(location = it) }, "Location")
                }
            }
            Panel {
                SwitchRow("All day", d.allDay, { on ->
                    val s = startDt; val e = endDt
                    d = if (on) d.copy(allDay = true, start = ms(s.toLocalDate().atStartOfDay(), true), end = ms(e.toLocalDate().plusDays(1).atStartOfDay(), true))
                        else d.copy(allDay = false, start = ms(s.toLocalDate().atTime(9, 0), false), end = ms(s.toLocalDate().atTime(10, 0), false))
                }, icon = WonderIcons.WbSunny, tint = Color(0xFFF2A516))
                PanelDivider()
                ListRow("Starts", icon = WonderIcons.Schedule, tint = Color(0xFF2E9E44), trailing = {
                    Row { TextButton(onClick = { pick = "startDate" }) { Text(shortDay(startDt.toLocalDate())) }
                        if (!d.allDay) TextButton(onClick = { pick = "startTime" }) { Text(timeText(d.start)) } }
                })
                PanelDivider()
                ListRow("Ends", icon = WonderIcons.HourglassBottom, tint = Color(0xFFE5483C), trailing = {
                    Row { TextButton(onClick = { pick = "endDate" }) { Text(shortDay(endDt.toLocalDate())) }
                        if (!d.allDay) TextButton(onClick = { pick = "endTime" }) { Text(timeText(d.end)) } }
                })
                PanelDivider()
                var repeatMenu by remember { mutableStateOf(false) }
                Box {
                    ListRow("Repeat", subtitle = rruleEnd(d.rrule), icon = WonderIcons.Repeat, tint = Color(0xFF8E44AD), trailing = { Text(rruleLabel(d.rrule), color = p.secondaryText) }, chevron = true, onClick = { repeatMenu = true })
                    DropdownMenu(repeatMenu, { repeatMenu = false }, Modifier.background(p.panel)) {
                        listOf("" to "Does not repeat", "FREQ=DAILY" to "Every day", "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR" to "Every weekday", "FREQ=WEEKLY" to "Every week",
                            "FREQ=WEEKLY;INTERVAL=2" to "Every two weeks", "FREQ=MONTHLY" to "Every month", "FREQ=YEARLY" to "Every year").forEach { (r, l) ->
                            DropdownMenuItem({ Text(l) }, { d = d.copy(rrule = r); repeatMenu = false })
                        }
                    }
                }
            }
            Panel(title = "Reminders") {
                Row(Modifier.fillMaxWidth().scrollRow().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 5, 10, 15, 30, 60, 120, 1440, 2880, 10080).forEach { m ->
                        Chip(reminderLabel(m).replace(" before", ""), m in d.reminders, { d = d.copy(reminders = if (m in d.reminders) d.reminders - m else (d.reminders + m).sorted()) })
                    }
                }
            }
            if (cals.isNotEmpty()) Panel(title = "Calendar") {
                cals.forEachIndexed { i, c ->
                    if (i > 0) PanelDivider()
                    ListRow(c.name, subtitle = c.account.takeIf { it != CalendarRepo.LOCAL_ACCOUNT }, leading = { Box(Modifier.size(16.dp).clip(CircleShape).background(Color(c.color))) },
                        selected = c.id == d.calendarId, trailing = { if (c.id == d.calendarId) Icon(WonderIcons.Check, null, tint = p.accent) }, onClick = { d = d.copy(calendarId = c.id) })
                }
            } else Panel { ListRow("Saved on this phone", subtitle = "Add a Google account in Android settings to sync events", icon = WonderIcons.PhoneAndroid, tint = Color(0xFF7A7F87)) }
            Panel { Column(Modifier.padding(12.dp)) { Field(d.notes, { d = d.copy(notes = it) }, "Notes", singleLine = false, minLines = 3) } }
            if (d.start > System.currentTimeMillis()) Text("Starts ${countdown(System.currentTimeMillis(), d.start, d.end)}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = p.secondaryText)
        }
    }
    @OptIn(ExperimentalMaterial3Api::class)
    when (pick) {
        "startDate", "endDate" -> {
            val base = if (pick == "startDate") startDt else endDt
            val ds = rememberDatePickerState(initialSelectedDateMillis = base.toLocalDate().toEpochDay() * 86_400_000L)
            DatePickerDialog(onDismissRequest = { pick = null }, confirmButton = {
                TextButton(onClick = {
                    ds.selectedDateMillis?.let { sel ->
                        val nd = LocalDate.ofEpochDay(sel / 86_400_000L)
                        d = if (pick == "startDate") {
                            val len = d.end - d.start
                            val ns = ms(nd.atTime(base.toLocalTime()), d.allDay); d.copy(start = ns, end = ns + len)
                        } else d.copy(end = if (d.allDay) ms(nd.plusDays(1).atStartOfDay(), true) else ms(nd.atTime(base.toLocalTime()), false).coerceAtLeast(d.start))
                    }
                    pick = null
                }) { Text("OK") }
            }) { DatePicker(ds) }
        }
        "startTime", "endTime" -> {
            val base = if (pick == "startTime") startDt else endDt
            val ts = rememberTimePickerState(base.hour, base.minute)
            WonderDialog(onDismissRequest = { pick = null }, title = { Text(if (pick == "startTime") "Start time" else "End time") }, text = { TimePicker(ts) }, confirmButton = {
                TextButton(onClick = {
                    val nt = base.toLocalDate().atTime(ts.hour, ts.minute)
                    d = if (pick == "startTime") { val len = d.end - d.start; val ns = ms(nt, false); d.copy(start = ns, end = ns + len) }
                        else d.copy(end = ms(nt, false).let { if (it <= d.start) it + 86_400_000L else it })
                    pick = null
                }) { Text("OK") }
            })
        }
    }
    fun remove(what: () -> Unit) { scope.launch { val r = withContext(Dispatchers.IO) { runCatching(what) }; if (r.isSuccess) onSaved() else toastRef.value("The calendar didn't allow that. Check that you can change this calendar") } }
    if (confirmDelete && initial.rrule.isNotBlank()) {
        val begin = initial.occurrence ?: initial.start
        DeleteRepeating("Delete repeating event?", Instant.ofEpochMilli(begin).atZone(if (initial.allDay) ZoneOffset.UTC else zone).toLocalDate(), onDismiss = { confirmDelete = false },
            onOne = { remove { repo.deleteOccurrence(initial.id!!, begin) } }, onLater = { remove { repo.deleteFollowing(initial.id!!, begin) } }, onAll = { remove { repo.delete(initial.id!!) } })
    } else if (confirmDelete) ConfirmDialog("Delete event?", "This removes it from ${cals.find { it.id == d.calendarId }?.name ?: "the calendar"}.",
        "Delete", onConfirm = { remove { repo.delete(d.id!!) } }, onDismiss = { confirmDelete = false }, danger = true)
}

/* ----------------------------------------------- jump to date -------------------------------------- */

@Composable
private fun JumpDialog(current: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val p = wonderPalette()
    var year by remember { mutableIntStateOf(current.year) }
    var text by remember { mutableStateOf("") }
    val parsed = remember(text) { parseDateText(text) }
    WonderDialog(onDismissRequest = onDismiss, title = { Text("Go to date") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(text, { text = it }, "Type a date", supporting = parsed?.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy")) ?: "e.g. 3/14/2021, 2019-07-04, next friday, in 3 weeks", onDone = { parsed?.let(onPick) })
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { year-- }) { Icon(WonderIcons.NavigateBefore, "Previous year", tint = p.accent) }
                Text("$year", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = { year++ }) { Icon(WonderIcons.NavigateNext, "Next year", tint = p.accent) }
            }
            Row(Modifier.scrollRow(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-10, -5, -1, 1, 5).forEach { n -> Chip(if (n > 0) "+$n y" else "$n y", false, { year += n }) }
            }
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.height(170.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items((1..12).toList()) { m ->
                    val on = year == current.year && m == current.monthValue
                    Box(Modifier.height(38.dp).clip(RoundedCornerShape(8.dp)).background(if (on) p.accent else p.window).border(1.dp, p.panelBorder, RoundedCornerShape(8.dp))
                        .clickable { onPick(LocalDate.of(year, m, 1.coerceAtLeast(if (year == current.year && m == current.monthValue) current.dayOfMonth else 1))) }, contentAlignment = Alignment.Center) {
                        Text(java.time.Month.of(m).getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = if (on) p.onAccent else p.text)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(enabled = parsed != null, onClick = { parsed?.let(onPick) }) { Text("Go") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

/** Understands common written dates and simple phrases. Pure for testing. */
fun parseDateText(s: String, today: LocalDate = LocalDate.now()): LocalDate? {
    val t = s.trim().lowercase()
    if (t.isEmpty()) return null
    when (t) { "today" -> return today; "tomorrow" -> return today.plusDays(1); "yesterday" -> return today.minusDays(1) }
    Regex("^in (\\d+) (day|days|week|weeks|month|months|year|years)$").find(t)?.let { m ->
        val n = m.groupValues[1].toLong()
        return when (m.groupValues[2].trimEnd('s')) { "day" -> today.plusDays(n); "week" -> today.plusWeeks(n); "month" -> today.plusMonths(n); else -> today.plusYears(n) }
    }
    Regex("^(\\d+) (day|days|week|weeks|month|months|year|years) ago$").find(t)?.let { m ->
        val n = m.groupValues[1].toLong()
        return when (m.groupValues[2].trimEnd('s')) { "day" -> today.minusDays(n); "week" -> today.minusWeeks(n); "month" -> today.minusMonths(n); else -> today.minusYears(n) }
    }
    Regex("^(next|last) (monday|tuesday|wednesday|thursday|friday|saturday|sunday)$").find(t)?.let { m ->
        val dow = DayOfWeek.valueOf(m.groupValues[2].uppercase())
        return if (m.groupValues[1] == "next") today.with(java.time.temporal.TemporalAdjusters.next(dow)) else today.with(java.time.temporal.TemporalAdjusters.previous(dow))
    }
    val patterns = listOf("yyyy-M-d", "M/d/yyyy", "M/d/yy", "d.M.yyyy", "MMMM d yyyy", "MMM d yyyy", "d MMMM yyyy", "d MMM yyyy", "MMMM d", "MMM d", "d MMMM", "MMMM yyyy", "yyyy")
    val cleaned = t.replace(",", "").replace(Regex("(\\d)(st|nd|rd|th)"), "$1")
    for (pat in patterns) {
        runCatching {
            val f = java.time.format.DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pat)
                .parseDefaulting(java.time.temporal.ChronoField.YEAR_OF_ERA, today.year.toLong())
                .parseDefaulting(java.time.temporal.ChronoField.DAY_OF_MONTH, 1).parseDefaulting(java.time.temporal.ChronoField.MONTH_OF_YEAR, 1)
                .toFormatter(Locale.ENGLISH)
            return LocalDate.parse(cleaned, f)
        }
    }
    return null
}

/* ------------------------------------------------ settings ----------------------------------------- */

@Composable
private fun CalendarSettings(repo: CalendarRepo, granted: Boolean) {
    val context = LocalContext.current
    val prefs = remember { context.prefs("chronicle") }
    var reminders by remember { mutableStateOf(prefs.getBoolean("reminders", true)) }
    var cals by remember { mutableStateOf(if (granted) repo.calendars() else emptyList()) }
    LaunchedEffect(Unit) { MonthPrefs.load(context) }
    TaskSettings()
    if (granted) Panel(title = "Calendars", footer = "Calendars come from the accounts on this phone. To add Google Calendar, add your Google account in Android settings; Chronicle syncs through it.") {
        if (cals.isEmpty()) ListRow("No calendars yet", subtitle = "Events you create are saved on this phone")
        cals.forEachIndexed { i, c ->
            if (i > 0) PanelDivider()
            SwitchRow(c.name, c.visible, { on -> repo.setVisible(c.id, on); cals = repo.calendars(); revision.intValue++ }, subtitle = c.account)
        }
        PanelDivider()
        ListRow("Add an account", icon = WonderIcons.Person, tint = Color(0xFF1E7FE8), chevron = true, onClick = {
            context.launchSafely(Intent(android.provider.Settings.ACTION_ADD_ACCOUNT).putExtra(android.provider.Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google"))) {}
        })
    }
    Panel(title = "Holidays", footer = "Public holidays and well-known days like Mother's Day, worked out on this phone. They show in every view, can't be edited, and don't send reminders.") {
        var hol by remember { mutableStateOf(Holidays.country(context)) }
        Row(Modifier.fillMaxWidth().scrollRow().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf("" to "None") + Holidays.COUNTRIES).forEach { (code, name) -> Chip(name, hol == code, { hol = code; Holidays.setCountry(context, code); OccCache.map.evictAll(); revision.intValue++ }) }
        }
    }
    Panel(title = "Month view") {
        SwitchRow("Calendar fills the screen", MonthPrefs.full, { MonthPrefs.full = it; MonthPrefs.save(context) },
            subtitle = "Bigger days with more events. Tap a day to see its list", icon = WonderIcons.CalendarMonth, tint = Color(0xFF1E7FE8), help = "The month stretches to fill the whole screen instead of leaving room for the list of the day underneath.")
        PanelDivider()
        SwitchRow("Show start times", MonthPrefs.times, { MonthPrefs.times = it; MonthPrefs.save(context) }, subtitle = "Like “9 Dentist”, when the days are wide enough (tablets, landscape)", icon = WonderIcons.Schedule, tint = Color(0xFF16A085), help = "Shows when each event starts inside the month boxes. Turn it off to fit more event names.")
    }
    Panel(title = "Time and dates") {
        var ws by remember { mutableIntStateOf(prefs.getInt("weekStart", 0)) }
        Column(Modifier.padding(16.dp, 10.dp)) { Text("The week starts on", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.scrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0 to "Automatic", 1 to "Monday", 7 to "Sunday", 6 to "Saturday").forEach { (v, n) -> Chip(n, ws == v, { ws = v; prefs.edit().putInt("weekStart", v).apply(); revision.intValue++ }) } } }
        PanelDivider()
        var hrs by remember { mutableIntStateOf(prefs.getInt("hours", 0)) }
        Column(Modifier.padding(16.dp, 10.dp)) { Text("Clock", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0 to "Follow phone", 12 to "12 hour", 24 to "24 hour").forEach { (v, n) -> Chip(n, hrs == v, { hrs = v; prefs.edit().putInt("hours", v).apply(); revision.intValue++ }) } } }
    }
    Panel(title = "Look") {
        var dw by remember { mutableStateOf(prefs.getBoolean("dimWeekend", true)) }
        SwitchRow("Dim weekend names", dw, { dw = it; prefs.edit().putBoolean("dimWeekend", it).apply(); revision.intValue++ }, icon = WonderIcons.CalendarMonth, tint = Color(0xFF1E7FE8), help = "Saturday and Sunday are greyed in the header so working days stand out.")
        PanelDivider()
        var vt by remember { mutableStateOf(prefs.getString("tab", "month") ?: "month") }
        Column(Modifier.padding(16.dp, 10.dp)) { Text("Open on", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.scrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("month" to "Month", "day" to "Day", "agenda" to "Agenda", "tasks" to "Tasks").forEach { (v, n) -> Chip(n, vt == v, { vt = v; prefs.edit().putString("tab", v).apply() }) } } }
    }
    Panel(title = "New events") {
        if (granted) {
            var dc by remember { mutableIntStateOf(prefs.getInt("defCal", -1)) }
            val writable = remember(cals) { cals.filter { it.writable } }
            if (writable.isNotEmpty()) { Column(Modifier.padding(16.dp, 10.dp)) { Text("Calendar for new events", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.scrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Last used", dc == -1, { dc = -1; prefs.edit().putInt("defCal", -1).apply() })
                    writable.forEach { c -> Chip(c.name, dc == c.id.toInt(), { dc = c.id.toInt(); prefs.edit().putInt("defCal", c.id.toInt()).apply() }) } } }
                PanelDivider() }
        }
        var len by remember { mutableIntStateOf(prefs.getInt("defLen", 60)) }
        Column(Modifier.padding(16.dp, 10.dp)) { Text("Length", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.scrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(15 to "15 min", 30 to "30 min", 60 to "1 hour", 90 to "90 min", 120 to "2 hours").forEach { (v, n) -> Chip(n, len == v, { len = v; prefs.edit().putInt("defLen", v).apply() }) } } }
        PanelDivider()
        var rem by remember { mutableIntStateOf(prefs.getInt("defRem", 15)) }
        Column(Modifier.padding(16.dp, 10.dp)) { Text("Reminder", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.scrollRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(-1 to "None", 0 to "At the time", 5 to "5 min", 15 to "15 min", 30 to "30 min", 60 to "1 hour", 1440 to "1 day").forEach { (v, n) -> Chip(n, rem == v, { rem = v; prefs.edit().putInt("defRem", v).apply() }) } } }
    }
    Panel(title = "Notifications") {
        SwitchRow("Event reminders", reminders, { reminders = it; prefs.edit().putBoolean("reminders", it).apply() },
            subtitle = "Chronicle notifies you at each event's reminder time", icon = WonderIcons.Notifications, tint = Color(0xFFE5483C), help = "Chronicle sends its own notification before each event, using the time set on the event. Turn it off if your calendar app already reminds you.")
    }
}


/** Type an event in plain words; Chronicle shows what it understood before adding it. */
@Composable
private fun QuickAddDialog(repo: CalendarRepo, onDismiss: () -> Unit, onDetails: (EventDraft) -> Unit, onAdded: () -> Unit) {
    val p = wonderPalette()
    val toast = LocalToast.current
    var text by remember { mutableStateOf("") }
    val parsed = remember(text) { QuickAdd.parse(text) }
    fun draft(): EventDraft {
        val base = newDraft(parsed.day, repo, parsed.time ?: LocalTime.of(9, 0))
        val zone = ZoneId.systemDefault()
        return if (parsed.allDay || parsed.time == null) base.copy(title = parsed.title, allDay = true,
            start = parsed.day.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), end = parsed.day.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli())
        else base.copy(title = parsed.title, start = parsed.day.atTime(parsed.time).atZone(zone).toInstant().toEpochMilli(),
            end = parsed.day.atTime(parsed.time).atZone(zone).toInstant().toEpochMilli() + parsed.minutes * 60_000L)
    }
    WonderDialog(onDismissRequest = onDismiss, title = { Text("Quick add") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(text, { text = it }, "Lunch with Sam tomorrow at 1pm", supporting = "Say when in plain words: today, friday, 12 Dec, at 3pm, 2-4pm, for 45 min, all day")
            if (text.isNotBlank()) Panel {
                val t = parsed.time
                ListRow(parsed.title, subtitle = parsed.day.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM")) + " · " +
                    (if (t == null) "All day" else t.format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)) + " to " +
                        t.plusMinutes(parsed.minutes.toLong()).format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))),
                    icon = WonderIcons.Event, tint = p.accent)
            }
        }
    }, confirmButton = {
        TextButton(enabled = text.isNotBlank(), onClick = {
            val r = runCatching { repo.save(draft()) }
            if (r.isSuccess) { toast("Added “${parsed.title}”"); onAdded() } else toast("Couldn't add it: ${r.exceptionOrNull()?.message}")
        }) { Text("Add") }
    }, dismissButton = { TextButton(enabled = text.isNotBlank(), onClick = { onDetails(draft()) }) { Text("More details") } })
}

/**
 * Left and right arrow keys flip the page. Without this, Compose searches page after page for something to focus
 * and, with thousands of months or days to go through, runs the phone out of memory.
 */
private fun Modifier.pagerKeys(pager: androidx.compose.foundation.pager.PagerState, scope: kotlinx.coroutines.CoroutineScope): Modifier = this.onPreviewKeyEvent { e ->
    if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && (e.key == androidx.compose.ui.input.key.Key.DirectionRight || e.key == androidx.compose.ui.input.key.Key.DirectionLeft)) {
        val t = pager.currentPage + if (e.key == androidx.compose.ui.input.key.Key.DirectionRight) 1 else -1
        if (t in 0 until pager.pageCount) scope.launch { pager.animateScrollToPage(t) }
        true
    } else false
}
