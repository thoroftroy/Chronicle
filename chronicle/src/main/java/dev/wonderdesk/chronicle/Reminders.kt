package dev.wonderdesk.chronicle

import android.Manifest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import dev.wonderdesk.shared.applyLook

object Notify {
    const val EVENTS = "chronicle-events"
    const val TASKS = "chronicle-tasks"

    fun channels(c: Context) {
        val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel(EVENTS, "Event reminders", NotificationManager.IMPORTANCE_HIGH).apply { description = "Reminders for calendar events" })
        m.createNotificationChannel(NotificationChannel(TASKS, "Task due dates", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "When a task is due" })
    }

    fun enabled(c: Context) = c.getSharedPreferences("chronicle", Context.MODE_PRIVATE).getBoolean("reminders", true)

    fun openApp(c: Context, code: Int, eventId: Long = -1, begin: Long = -1) = PendingIntent.getActivity(c, code,
        Intent(c, MainActivity::class.java).putExtra("event", eventId).putExtra("begin", begin).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Schedules a due-time notification for every open task with a time. */
    fun scheduleTasks(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        TaskStore(c).all().forEach { t ->
            am.cancel(PendingIntent.getBroadcast(c, t.id.hashCode(), Intent(c, TaskDueReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            val r = TaskLogic.nextReminder(t) ?: return@forEach
            val at = r.at
            val pi = PendingIntent.getBroadcast(c, t.id.hashCode(), Intent(c, TaskDueReceiver::class.java).putExtra("id", t.id).putExtra("day", r.day.toEpochDay())
                .putExtra("kind", r.kind).putExtra("minutes", r.minutes), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (at > System.currentTimeMillis()) {
                // On time to the minute when Alarms & reminders is on; otherwise Android may hold it back a few minutes in battery saving.
                if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }
}

/** The calendar provider broadcasts this when an event reminder is due. */
class EventReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (!Notify.enabled(c)) return
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return
        val alarmTime = intent.data?.lastPathSegment?.toLongOrNull() ?: return
        Notify.channels(c)
        val m = c.getSystemService(NotificationManager::class.java)
        runCatching {
            c.contentResolver.query(CalendarContract.CalendarAlerts.CONTENT_URI_BY_INSTANCE,
                arrayOf(CalendarContract.CalendarAlerts.EVENT_ID, CalendarContract.CalendarAlerts.TITLE, CalendarContract.CalendarAlerts.BEGIN,
                    CalendarContract.CalendarAlerts.EVENT_LOCATION, CalendarContract.CalendarAlerts.ALL_DAY, CalendarContract.CalendarAlerts._ID, CalendarContract.CalendarAlerts.STATE),
                "${CalendarContract.CalendarAlerts.ALARM_TIME} = ?", arrayOf(alarmTime.toString()), null)?.use { cur ->
                val fired = c.getSharedPreferences("chronicle-fired", Context.MODE_PRIVATE)
                while (cur.moveToNext()) {
                    val id = cur.getLong(0); val begin = cur.getLong(2)
                    // Android re-sends reminders after restarts and time changes until they're marked delivered: show each one once.
                    val key = "$id:$begin:$alarmTime"
                    if (fired.contains(key) || cur.getInt(6) == CalendarContract.CalendarAlerts.STATE_DISMISSED) continue
                    fired.edit().putLong(key, System.currentTimeMillis()).apply()
                    runCatching { c.contentResolver.update(android.content.ContentUris.withAppendedId(CalendarContract.CalendarAlerts.CONTENT_URI, cur.getLong(5)),
                        android.content.ContentValues().apply { put(CalendarContract.CalendarAlerts.STATE, CalendarContract.CalendarAlerts.STATE_FIRED) }, null, null) }
                    // A reminder that arrives long after its event ended (phone was off) isn't useful any more.
                    if (begin + 3_600_000L < System.currentTimeMillis() && cur.getInt(4) == 0) continue
                    val title = cur.getString(1)?.ifBlank { null } ?: "Event"
                    val whenText = if (cur.getInt(4) == 1) "Today" else DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(begin)) + " · " + countdown(System.currentTimeMillis(), begin, begin + 1)
                    val where = cur.getString(3).orEmpty()
                    m.notify((id * 31 + begin).toInt(), Notification.Builder(c, Notify.EVENTS).setSmallIcon(android.R.drawable.ic_menu_my_calendar)
                        .setContentTitle(title).setContentText(listOf(whenText, where).filter { it.isNotBlank() }.joinToString(" · "))
                        .setCategory(Notification.CATEGORY_EVENT).setWhen(begin).setShowWhen(true)
                        .setContentIntent(Notify.openApp(c, id.toInt(), id, begin)).setAutoCancel(true).build())
                }
            }
        }
        // Forget delivered reminders after two weeks.
        runCatching { val f = c.getSharedPreferences("chronicle-fired", Context.MODE_PRIVATE); val old = System.currentTimeMillis() - 14 * 86_400_000L
            f.edit().apply { f.all.forEach { (k, v) -> if ((v as? Long ?: 0L) < old) remove(k) } }.apply() }
        ChronicleWidget.refresh(c)
    }
}

class TaskDueReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val store = TaskStore(c)
        var t = store.all().find { it.id == id && !(it.done && !TaskLogic.repeats(it)) } ?: return
        val day = intent.getLongExtra("day", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let { java.time.LocalDate.ofEpochDay(it) } ?: java.time.LocalDate.now()
        val kind = intent.getStringExtra("kind") ?: "due"; val minutes = intent.getIntExtra("minutes", 0)
        if (kind == "later") { t = t.copy(later = 0L); store.save(store.all().map { if (it.id == id) t else it }) }
        // A round that is already finished stays quiet, and the next reminder is booked.
        if (TaskLogic.doneOn(t, day)) { Notify.scheduleTasks(c); return }
        Notify.channels(c)
        val dueClock = TaskLogic.dueTime(t)?.let { java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT).format(it) }
        val whenText = when (kind) {
            "before" -> "Due in " + TaskLogic.span(minutes) + (dueClock?.let { " (at $it)" } ?: "")
            "nag" -> "Overdue by " + TaskLogic.span(minutes) + " · still to do"
            "later" -> "Reminder" + (dueClock?.let { " · was due at $it" } ?: "")
            else -> if (dueClock != null) "Due now · $dueClock" else "Due today"
        }
        val text = listOf(whenText, t.notes.lineSequence().firstOrNull().orEmpty()).filter { it.isNotBlank() }.joinToString("\n")
        fun act(a: String, code: Int) = PendingIntent.getBroadcast(c, id.hashCode() + code, Intent(c, TaskActionReceiver::class.java).setAction(a).putExtra("id", id).putExtra("day", day.toEpochDay()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        c.getSystemService(NotificationManager::class.java).notify(id.hashCode(), Notification.Builder(c, Notify.TASKS)
            .setSmallIcon(android.R.drawable.checkbox_on_background).setContentTitle(t.title).setContentText(whenText)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .addAction(Notification.Action.Builder(null, "Done", act(TaskActionReceiver.DONE, 1)).build())
            .addAction(Notification.Action.Builder(null, "Later (1 hour)", act(TaskActionReceiver.LATER, 2)).build())
            .setContentIntent(Notify.openApp(c, id.hashCode())).setAutoCancel(true).build())
        Notify.scheduleTasks(c)
        ChronicleWidget.refresh(c)
    }
}

/** Done and Later on a task notification. */
class TaskActionReceiver : BroadcastReceiver() {
    companion object { const val DONE = "dev.wonderdesk.chronicle.TASK_DONE"; const val LATER = "dev.wonderdesk.chronicle.TASK_LATER" }
    override fun onReceive(c: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val day = java.time.LocalDate.ofEpochDay(intent.getLongExtra("day", java.time.LocalDate.now().toEpochDay()))
        val store = TaskStore(c)
        store.save(store.all().map { t -> if (t.id != id) t else when (intent.action) {
            DONE -> TaskLogic.setDone(t, day, true)
            LATER -> t.copy(later = System.currentTimeMillis() + 3_600_000L)
            else -> t
        } })
        c.getSystemService(NotificationManager::class.java).cancel(id.hashCode())
        Notify.scheduleTasks(c)
        ChronicleWidget.refresh(c)
        TaskStoreEvents.changed()
    }
}

/** Lets an open Tasks screen reload when a notification button changes a task. */
object TaskStoreEvents {
    var rev by androidx.compose.runtime.mutableIntStateOf(0)
    fun changed() { android.os.Handler(android.os.Looper.getMainLooper()).post { rev++ } }
}

class ChronicleBootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) { Notify.scheduleTasks(c); ChronicleWidget.refresh(c); dev.wonderdesk.shared.refreshWidgets(c, CountdownWidget::class.java) }
}

/** Home-screen widget: today's date, then the next events and tasks with countdowns. */
private fun RemoteViews.applyLookSafe(look: dev.wonderdesk.shared.WidgetLook, primary: List<Int>, secondary: List<Int>) = runCatching {
    applyLook(look, R.id.w_root, Triple(R.drawable.wd_widget_bg, R.drawable.wd_widget_bg_dark, R.drawable.wd_widget_bg_clear), primary, secondary)
}

class ChronicleWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        val p = goAsync(); val app = c.applicationContext
        Thread { try { ids.forEach { runCatching { mgr.updateAppWidget(it, build(app, it)) } }; scheduleNext(app) } finally { p.finish() } }.start()
    }
    override fun onDeleted(c: Context, ids: IntArray) { ids.forEach { dev.wonderdesk.shared.WidgetPrefs(c, it).clear() } }

    override fun onReceive(c: Context, intent: Intent) {
        super.onReceive(c, intent)
        if (intent.action == TICK || intent.action == Intent.ACTION_PROVIDER_CHANGED || intent.action == Intent.ACTION_DATE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED) {
            val p = if (intent.action == TICK) goAsync() else null
            refresh(c) { p?.finish() }
        }
    }

    companion object {
        const val TICK = "dev.wonderdesk.chronicle.WIDGET_TICK"

        /**
         * Android no longer tells widgets when the day changes or the calendar is edited, and only redraws them every half hour,
         * so "in 5 min", "Today" and finished events went stale and the widget looked frozen. After every redraw this books the next
         * one for the moment the widget would change: an event starting or ending, the countdown's next step (every minute inside the
         * last hour, every 15 minutes inside a day) and midnight. The alarm never wakes the phone: it waits for the screen to come on.
         */
        fun scheduleNext(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val any = mgr.getAppWidgetIds(ComponentName(c, ChronicleWidget::class.java)).isNotEmpty() || mgr.getAppWidgetIds(ComponentName(c, CountdownWidget::class.java)).isNotEmpty()
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(c, 9_400, Intent(c, ChronicleWidget::class.java).setAction(TICK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (!any) { am.cancel(pi); return }
            val now = System.currentTimeMillis()
            val midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            var next = minOf(midnight, now + 60 * 60_000L)
            if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
                runCatching {
                    CalendarRepo(c).occurrences(now, now + 2 * 86_400_000L).filter { it.end > now }.take(20).forEach { o ->
                        if (o.begin > now) next = minOf(next, o.begin)
                        next = minOf(next, o.end)
                        val until = o.begin - now
                        next = minOf(next, now + when { until in 0..3_600_000L -> 60_000L; until in 0..86_400_000L -> 15 * 60_000L; else -> 60 * 60_000L })
                    }
                }
            }
            next = next.coerceAtLeast(now + 30_000L)
            runCatching { am.setWindow(AlarmManager.RTC, next, 30_000L, pi) }
        }


        private val ROWS = listOf(R.id.w_row1, R.id.w_row2, R.id.w_row3, R.id.w_row4, R.id.w_row5)
        private val TITLES = listOf(R.id.w_t1, R.id.w_t2, R.id.w_t3, R.id.w_t4, R.id.w_t5)
        private val TIMES = listOf(R.id.w_s1, R.id.w_s2, R.id.w_s3, R.id.w_s4, R.id.w_s5)
        private val DOTS = listOf(R.id.w_d1, R.id.w_d2, R.id.w_d3, R.id.w_d4, R.id.w_d5)

        fun refresh(c: Context, done: (() -> Unit)? = null) {
            runCatching { CountdownWidget.refresh(c) }
            val app = c.applicationContext
            // Off the main thread: calendar queries must never make the app stutter.
            Thread {
                try {
                    val mgr = AppWidgetManager.getInstance(app)
                    mgr.getAppWidgetIds(ComponentName(app, ChronicleWidget::class.java)).forEach { runCatching { mgr.updateAppWidget(it, build(app, it)) } }
                    scheduleNext(app)
                } finally { done?.invoke() }
            }.start()
        }

        fun build(c: Context, id: Int = 0): RemoteViews = dev.wonderdesk.shared.responsiveWidget(R.layout.widget_upcoming_small, null, R.layout.widget_upcoming) { fill(c, id, it) }
        private fun fill(c: Context, id: Int, layout: Int): RemoteViews {
            val s = dev.wonderdesk.shared.WidgetPrefs(c, id)
            val days = s.int("days", 14); val withTasks = s.bool("tasks", true)
            val v = RemoteViews(c.packageName, layout)
            val look = runCatching { dev.wonderdesk.shared.WidgetLook.valueOf(s.str("look", "GLASS")) }.getOrDefault(dev.wonderdesk.shared.WidgetLook.GLASS)
            v.applyLookSafe(look, TITLES + R.id.w_month, TIMES + R.id.w_empty)
            val today = LocalDate.now()
            v.setTextViewText(R.id.w_day, today.dayOfMonth.toString())
            v.setTextViewText(R.id.w_month, today.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM")))
            val now = System.currentTimeMillis()
            data class Item(val title: String, val sub: String, val color: Int, val at: Long)
            val items = mutableListOf<Item>()
            if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED) {
                val hiddenTitles = s.str("hiddenTitles", "").split('\u0001').filter { it.isNotBlank() }.map { it.lowercase() }.toSet()
                val hiddenCals = s.str("hiddenCals", "").split(',').mapNotNull { it.toLongOrNull() }.toSet()
                val noRepeats = s.bool("noRepeats", false)
                CalendarRepo(c).occurrences(now, now + days * 86_400_000L).filter { it.end > now }
                    .filter { o -> o.title.trim().lowercase() !in hiddenTitles && o.calendarId !in hiddenCals && !(noRepeats && o.recurring) }.take(5).forEach { o ->
                    val time = if (o.allDay) "All day" else DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(o.begin))
                    val d = o.startsOn(ZoneId.systemDefault())
                    val dayText = when (d) { today -> "Today"; today.plusDays(1) -> "Tomorrow"; else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM")) }
                    items += Item(o.title, "$dayText $time · ${countdown(now, o.begin, o.end)}", o.color, o.begin)
                }
            }
            if (withTasks) TaskStore(c).all().filter { it.title.isNotBlank() }.mapNotNull { t -> TaskLogic.nextDay(t, today)?.let { d -> t to d } }.sortedBy { it.second }.take(3).forEach { (t, d) ->
                val at = d.atTime(TaskLogic.dueTime(t) ?: java.time.LocalTime.MIDNIGHT).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val dayText = when (d) { today -> "Today"; today.plusDays(1) -> "Tomorrow"; else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM")) }
                items += Item("☐ " + t.title, "Task · " + dayText + (if (t.checklist.isNotEmpty()) " · ${t.checklist.size} items" else ""), 0xFF2E9E44.toInt(), at)
            }
            val shown = items.sortedBy { it.at }.take(5)
            ROWS.forEachIndexed { i, row ->
                val it = shown.getOrNull(i)
                v.setViewVisibility(row, if (it == null) android.view.View.GONE else android.view.View.VISIBLE)
                if (it != null) { v.setTextViewText(TITLES[i], it.title); v.setTextViewText(TIMES[i], it.sub); v.setInt(DOTS[i], "setColorFilter", it.color) }
            }
            v.setViewVisibility(R.id.w_empty, if (shown.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE)
            v.setOnClickPendingIntent(R.id.w_root, Notify.openApp(c, 9))
            v.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(c, 10, Intent(c, MainActivity::class.java).putExtra("new", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            if (layout != R.layout.widget_upcoming) ROWS.drop(2).forEach { v.setViewVisibility(it, android.view.View.GONE) }
            return v
        }
    }
}


class UpcomingWidgetSetup : dev.wonderdesk.shared.WidgetSetupActivity() {
    override fun redraw() { AppWidgetManager.getInstance(this).updateAppWidget(widgetId, ChronicleWidget.build(this, widgetId)) }
    @androidx.compose.runtime.Composable override fun Content() {
        val c = androidx.compose.ui.platform.LocalContext.current
        val s = androidx.compose.runtime.remember { dev.wonderdesk.shared.WidgetPrefs(c, widgetId) }
        var look by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(runCatching { dev.wonderdesk.shared.WidgetLook.valueOf(s.str("look", "GLASS")) }.getOrDefault(dev.wonderdesk.shared.WidgetLook.GLASS)) }
        var days by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(s.int("days", 14)) }
        var tasks by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(s.bool("tasks", true)) }
        var noRepeats by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(s.bool("noRepeats", false)) }
        var hidden by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(s.str("hiddenTitles", "").split('\u0001').filter { it.isNotBlank() }.toSet()) }
        var hiddenCals by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(s.str("hiddenCals", "").split(',').mapNotNull { it.toLongOrNull() }.toSet()) }
        // What's coming up in the next month, most frequent first, so daily things like work are at the top.
        val titles = androidx.compose.runtime.remember { runCatching {
            if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) emptyList()
            else CalendarRepo(c).occurrences(System.currentTimeMillis(), System.currentTimeMillis() + 31 * 86_400_000L)
                .groupBy { it.title.trim() }.filter { it.key.isNotBlank() }.map { (t, l) -> Triple(t, l.size, l.any { it.recurring }) }.sortedByDescending { it.second }.take(40)
        }.getOrDefault(emptyList()) }
        val cals = androidx.compose.runtime.remember { runCatching { CalendarRepo(c).calendars().filter { it.visible } }.getOrDefault(emptyList()) }
        dev.wonderdesk.shared.WidgetSetup("Chronicle", "Up next widget", onCancel = { finish() }, onSave = {
            s.put("look" to look.name, "days" to days, "tasks" to tasks, "noRepeats" to noRepeats, "hiddenTitles" to hidden.joinToString("\u0001"), "hiddenCals" to hiddenCals.joinToString(",")); save() }) {
            dev.wonderdesk.shared.Panel(title = "Shows") {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(12.dp)) {
                    androidx.compose.material3.Text("Look ahead", style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), modifier = androidx.compose.ui.Modifier.padding(top = 6.dp)) {
                        listOf(1 to "Today", 7 to "A week", 14 to "2 weeks", 31 to "A month", 365 to "A year").forEach { (d, n) -> dev.wonderdesk.shared.Chip(n, days == d, { days = d }) }
                    }
                }
                dev.wonderdesk.shared.PanelDivider()
                dev.wonderdesk.shared.SwitchRow("Include tasks", tasks, { tasks = it }, help = "Tasks with a due date count as events here too, so they show up in this list and get the same reminders.")
                dev.wonderdesk.shared.PanelDivider()
                dev.wonderdesk.shared.SwitchRow("Hide all repeating events", noRepeats, { noRepeats = it }, subtitle = "Only one-off plans, like appointments and trips", help = "Leaves out birthdays, weekly classes and other things that come back on their own, so only one-off plans are left.")
            }
            if (titles.isNotEmpty()) dev.wonderdesk.shared.Panel(title = "Events to show", footer = "Switch off the ones you don't need reminding of, like work every day. They still show in Chronicle itself.") {
                titles.forEachIndexed { i, (t, n, rep) ->
                    if (i > 0) dev.wonderdesk.shared.PanelDivider(16.dp)
                    val on = t !in hidden
                    dev.wonderdesk.shared.ListRow(t, subtitle = (if (n == 1) "Once" else "$n times") + " in the next month" + if (rep) " · repeats" else "",
                        trailing = { androidx.compose.material3.Switch(on, { v -> hidden = if (v) hidden - t else hidden + t }) }, onClick = { hidden = if (on) hidden + t else hidden - t })
                }
            }
            if (cals.size > 1) dev.wonderdesk.shared.Panel(title = "Calendars") {
                cals.forEachIndexed { i, cal ->
                    if (i > 0) dev.wonderdesk.shared.PanelDivider(16.dp)
                    val on = cal.id !in hiddenCals
                    dev.wonderdesk.shared.ListRow(cal.name, subtitle = cal.account, leading = { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(14.dp).clip(androidx.compose.foundation.shape.CircleShape).background(androidx.compose.ui.graphics.Color(cal.color))) },
                        trailing = { androidx.compose.material3.Switch(on, { v -> hiddenCals = if (v) hiddenCals - cal.id else hiddenCals + cal.id }) })
                }
            }
            dev.wonderdesk.shared.WidgetLookPicker(look) { look = it }
        }
    }
}

