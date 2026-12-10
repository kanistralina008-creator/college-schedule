package ru.mycollege.schedule

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScheduleWidgetProvider : AppWidgetProvider() {
    companion object {
        private const val ACTION_PREVIOUS = "ru.mycollege.schedule.WIDGET_PREVIOUS"
        private const val ACTION_NEXT = "ru.mycollege.schedule.WIDGET_NEXT"
        private const val PREFS = "schedule_cache"
        private const val OFFSET_KEY = "widget_day_offset"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_PREVIOUS || intent.action == ACTION_NEXT) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val offset = prefs.getInt(OFFSET_KEY, 0)
            prefs.edit().putInt(OFFSET_KEY, offset + if (intent.action == ACTION_NEXT) 1 else -1).apply()
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            onUpdate(context, manager, ids)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = prefs.getString("schedule_json", null)
        val days = try {
            json?.let { ScheduleParser.fromJson(it) }.orEmpty()
        } catch (_: Exception) { emptyList() }

        val dateParser = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).apply { isLenient = false }
        val todayText = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())
        val today = runCatching { dateParser.parse(todayText) }.getOrNull()
        val baseIndex = days.indexOfFirst { it.date == todayText }.takeIf { it >= 0 }
            ?: days.indexOfFirst { day ->
                val date = runCatching { dateParser.parse(day.date) }.getOrNull()
                date != null && today != null && !date.before(today)
            }.takeIf { it >= 0 }
            ?: 0

        val requestedOffset = prefs.getInt(OFFSET_KEY, 0)
        val selectedIndex = (baseIndex + requestedOffset).coerceIn(0, (days.size - 1).coerceAtLeast(0))
        val selectedDay = days.getOrNull(selectedIndex)
        // Keep the stored offset in range if the timetable changed.
        prefs.edit().putInt(OFFSET_KEY, selectedIndex - baseIndex).apply()

        val views = RemoteViews(context.packageName, R.layout.widget_schedule)
        views.setTextViewText(R.id.widget_title, "МОЁ РАСПИСАНИЕ")
        views.setTextViewText(R.id.widget_subtitle, "КПиАС • группа 28")

        if (selectedDay == null) {
            views.setTextViewText(R.id.widget_day_label, "Расписание")
            views.setTextViewText(R.id.widget_lessons, "Открой приложение и обнови расписание")
        } else {
            views.setTextViewText(R.id.widget_day_label, "${selectedDay.title} • ${selectedDay.date}")
            val lessonLines = selectedDay.lessons.map { lesson ->
                val time = lesson.time.ifBlank { BellSchedule.time(lesson.number).orEmpty() }
                val detail = lesson.details.replace(Regex("\\s+"), " ").trim()
                "Пара ${lesson.number}  •  ${time}\n${detail}"
            }
            views.setTextViewText(R.id.widget_lessons, lessonLines.joinToString("\n\n"))
        }

        val previous = PendingIntent.getBroadcast(
            context, 101, Intent(context, ScheduleWidgetProvider::class.java).setAction(ACTION_PREVIOUS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val next = PendingIntent.getBroadcast(
            context, 102, Intent(context, ScheduleWidgetProvider::class.java).setAction(ACTION_NEXT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_prev, previous)
        views.setOnClickPendingIntent(R.id.widget_next, next)

        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_title, openApp)
        views.setOnClickPendingIntent(R.id.widget_lessons, openApp)
        views.setOnClickPendingIntent(R.id.widget_day_label, openApp)
        manager.updateAppWidget(ids, views)
    }
}
