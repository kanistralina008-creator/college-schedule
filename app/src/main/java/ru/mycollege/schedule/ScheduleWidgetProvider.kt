package ru.mycollege.schedule

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.app.PendingIntent
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScheduleWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val prefs = context.getSharedPreferences("schedule_cache", Context.MODE_PRIVATE)
        val json = prefs.getString("schedule_json", null)
        val today = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())
        val now = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val days = try {
            json?.let { ScheduleParser.fromJson(it) }.orEmpty()
        } catch (_: Exception) { emptyList() }

        // First prefer the next lesson today; if today's classes are over or
        // the timetable starts on a later date, show the nearest upcoming day.
        val todaySchedule = days.firstOrNull { it.date == today }
        val todayNext = todaySchedule?.lessons?.firstOrNull { lesson ->
            val start = BellSchedule.start(lesson.number)
            start != null && start > now
        }
        val upcoming = if (todayNext != null) {
            todaySchedule to todayNext
        } else {
            val parser = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).apply { isLenient = false }
            val todayDate = runCatching { parser.parse(today) }.getOrNull()
            days.asSequence()
                .filter { it.lessons.isNotEmpty() && it.date.isNotBlank() }
                .mapNotNull { day ->
                    val date = runCatching { parser.parse(day.date) }.getOrNull()
                    if (date != null && todayDate != null && !date.before(todayDate)) day to date else null
                }
                .sortedBy { it.second }
                .mapNotNull { (day, _) ->
                    val lesson = if (day.date == today) null else day.lessons.firstOrNull()
                    if (lesson != null) day to lesson else null
                }
                .firstOrNull()
        }

        val views = RemoteViews(context.packageName, R.layout.widget_schedule)
        views.setTextViewText(R.id.widget_title, "МОЁ РАСПИСАНИЕ")
        views.setTextViewText(R.id.widget_subtitle, "КПиАС • группа 28")
        views.setTextViewText(R.id.widget_lesson, when {
            json.isNullOrBlank() || days.isEmpty() -> "Открой приложение и обнови расписание"
            upcoming != null -> {
                val (day, lesson) = upcoming
                val prefix = if (day.date == today) "Следующая" else "${day.title} • ${day.date}"
                "$prefix: пара ${lesson.number} • ${BellSchedule.time(lesson.number) ?: ""}"
            }
            todaySchedule != null -> "На сегодня пары закончились"
            else -> "Нет ближайших занятий"
        })
        val subject = upcoming?.second?.details ?: "Нажми, чтобы открыть расписание"
        views.setTextViewText(R.id.widget_subject, subject)
        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_title, openApp)
        views.setOnClickPendingIntent(R.id.widget_lesson, openApp)
        views.setOnClickPendingIntent(R.id.widget_subject, openApp)
        manager.updateAppWidget(ids, views)
    }
}
